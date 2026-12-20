package uz.ovoz.app;

import android.content.Context;
import android.media.*;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Locale;

/**
 * Ovozni videoga ulaydi. Videoni qayta kodlamaydi (sifat yo'qolmaydi, tez ishlaydi):
 * video kadrlari nusxalanadi, kerak bo'lsa vaqt belgilari cho'ziladi yoki takrorlanadi.
 */
public final class VideoMerger {
    private VideoMerger() {}

    public static final int MODE_AUTO = 0, MODE_STRETCH_AUDIO = 1, MODE_VIDEO_SPEED = 2,
            MODE_LOOP_VIDEO = 3, MODE_TRIM_VIDEO = 4, MODE_KEEP = 5;

    public static final String[] MODE_NAMES = {
            "Avtomatik (tavsiya)",
            "Ovoz tezligini videoga moslash",
            "Video tezligini ovozga moslash",
            "Videoni takrorlash (loop)",
            "Videoni ovoz tugagan joyda qirqish",
            "Hech narsani o'zgartirmaslik"
    };

    public static final class Opts {
        public int mode = MODE_AUTO;
        public double offsetSec = 0;     // >0: ovoz kechroq boshlanadi; <0: ovoz boshi kesiladi
        public boolean trimSilence = true;
        public float voiceVolume = 1f;
        public float origVolume = 0.2f;  // asl video ovozi (fon)
        public boolean duck = true;
        public boolean fadeEnd = true;
    }

    public static final class VideoInfo {
        public double durationSec;
        public int width, height, rotation;
        public String mime;
        public boolean hasAudio;
        public float fps;
    }

    public static final class Plan {
        public double audioTempo = 1;   // >1 — ovoz tezlashadi
        public double videoScale = 1;   // >1 — video sekinlashadi (vaqt cho'ziladi)
        public boolean loop = false;
        public double outSec;
        public double voiceSec;         // tayyor ovozning (offset bilan) yakuniy uzunligi
        public String report;
        public String warning;
    }

    public static VideoInfo probe(Context ctx, Uri uri) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(ctx, uri, null);
            int v = Codec.findTrack(ex, "video/");
            if (v < 0) throw new IOException("Faylda video topilmadi");
            MediaFormat f = ex.getTrackFormat(v);
            VideoInfo i = new VideoInfo();
            i.mime = f.getString(MediaFormat.KEY_MIME);
            i.width = f.containsKey(MediaFormat.KEY_WIDTH) ? f.getInteger(MediaFormat.KEY_WIDTH) : 0;
            i.height = f.containsKey(MediaFormat.KEY_HEIGHT) ? f.getInteger(MediaFormat.KEY_HEIGHT) : 0;
            i.rotation = f.containsKey("rotation-degrees") ? f.getInteger("rotation-degrees") : 0;
            i.fps = f.containsKey(MediaFormat.KEY_FRAME_RATE) ? safeFps(f) : 0;
            i.hasAudio = Codec.findTrack(ex, "audio/") >= 0;
            long d = f.containsKey(MediaFormat.KEY_DURATION) ? f.getLong(MediaFormat.KEY_DURATION) : 0;
            if (d <= 0) d = scanDuration(ex, v);
            i.durationSec = d / 1e6;
            if (i.rotation == 0) {
                MediaMetadataRetriever r = new MediaMetadataRetriever();
                try {
                    r.setDataSource(ctx, uri);
                    String rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
                    if (rot != null) i.rotation = Integer.parseInt(rot);
                } catch (Exception ignored) {
                } finally {
                    try { r.release(); } catch (Exception ignored) {}
                }
            }
            return i;
        } finally {
            ex.release();
        }
    }

    private static float safeFps(MediaFormat f) {
        try { return f.getInteger(MediaFormat.KEY_FRAME_RATE); } catch (Exception e) {
            try { return f.getFloat(MediaFormat.KEY_FRAME_RATE); } catch (Exception e2) { return 0; }
        }
    }

    private static long scanDuration(MediaExtractor ex, int v) {
        ex.selectTrack(v);
        long max = 0;
        while (ex.getSampleTime() >= 0) { max = Math.max(max, ex.getSampleTime()); ex.advance(); }
        ex.unselectTrack(v);
        return max;
    }

    /** Ovoz va video uzunligini tahlil qilib, qanday moslashni hal qiladi. */
    public static Plan plan(double voiceSec, double videoSec, Opts o) {
        Plan p = new Plan();
        double off = o.offsetSec;
        double voice = voiceSec;
        if (off < 0) { voice = Math.max(0, voiceSec + off); off = 0; }
        double need = off + voice;                 // ovoz tugaydigan vaqt
        double v = videoSec;
        double r = need / Math.max(0.01, v);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.US, "Ovoz: %s   •   Video: %s\n", Pcm.fmtTime(need), Pcm.fmtTime(v)));
        double diff = need - v;
        if (Math.abs(diff) < 0.05) sb.append("Uzunliklar deyarli teng.\n");
        else if (diff > 0) sb.append(String.format(Locale.US, "Ovoz videodan %.1f s uzun (ovoz oldinda, video orqada qoladi).\n", diff));
        else sb.append(String.format(Locale.US, "Video ovozdan %.1f s uzun.\n", -diff));

        int mode = o.mode;
        if (mode == MODE_AUTO) {
            if (Math.abs(r - 1) <= 0.02) {
                mode = MODE_KEEP;
                sb.append("→ O'zgartirish shart emas.");
            } else if (r > 1) {
                if (r <= 1.15) {
                    mode = MODE_STRETCH_AUDIO;
                    sb.append(String.format(Locale.US, "→ Ovoz %.2fx tezlashtiriladi (ovoz balandligi o'zgarmaydi).", tempoFor(voice, v - off)));
                } else if (r <= 1.8) {
                    // ovozni biroz tezlashtirib, qolganini video sekinlashtirish bilan yopamiz
                    double at = 1.1;
                    double vs = (off + voice / at) / v;
                    p.audioTempo = at;
                    p.videoScale = vs;
                    p.outSec = off + voice / at;
                    sb.append(String.format(Locale.US, "→ Ovoz 1.10x tezlashtiriladi va video %.0f%% sekinlashtiriladi.", (1 - 1 / vs) * 100));
                    return finish(p, sb, voice, off);
                } else {
                    p.audioTempo = 1.05;
                    p.loop = true;
                    p.outSec = off + voice / 1.05;
                    sb.append("→ Ovoz juda uzun: video takrorlanadi (loop), ovoz 1.05x tezlashtiriladi.");
                    return finish(p, sb, voice, off);
                }
            } else {
                if (r >= 0.88) {
                    mode = MODE_STRETCH_AUDIO;
                    sb.append(String.format(Locale.US, "→ Ovoz %.2fx sekinlashtiriladi va video bilan birga tugaydi.", tempoFor(voice, v - off)));
                } else {
                    mode = MODE_KEEP;
                    sb.append("→ Video to'liq qoladi, ovozdan keyin fon ovozi davom etadi. (Videoni qirqish uchun rejimni o'zgartiring.)");
                }
            }
        }

        switch (mode) {
            case MODE_STRETCH_AUDIO: {
                double room = v - off;
                if (room <= 0.2) {
                    p.warning = "Ovoz boshlanish vaqti videodan uzun!";
                    p.outSec = v;
                    break;
                }
                p.audioTempo = clamp(tempoFor(voice, room), 0.5, 2.0);
                p.outSec = v;
                if (o.mode != MODE_AUTO) sb.append(String.format(Locale.US, "→ Ovoz tezligi: %.2fx", p.audioTempo));
                if (p.audioTempo > 1.25 || p.audioTempo < 0.8)
                    p.warning = "Ovoz tezligi ancha o'zgaradi, tabiiyligi pasayishi mumkin.";
                break;
            }
            case MODE_VIDEO_SPEED:
                p.videoScale = clamp(need / v, 0.25, 4.0);
                p.outSec = v * p.videoScale;
                sb.append(String.format(Locale.US, "→ Video tezligi: %.2fx", 1 / p.videoScale));
                if (p.videoScale > 2 || p.videoScale < 0.5) p.warning = "Video tezligi juda ko'p o'zgaradi.";
                break;
            case MODE_LOOP_VIDEO:
                p.loop = need > v;
                p.outSec = Math.max(need, 0.5);
                if (o.mode != MODE_AUTO) sb.append(p.loop ? "→ Video ovoz tugaguncha takrorlanadi." : "→ Video ovoz uzunligida qirqiladi.");
                break;
            case MODE_TRIM_VIDEO:
                p.outSec = Math.min(v, Math.max(need + 0.3, 0.5));
                sb.append(need < v ? "→ Video ovoz tugaganidan 0.3 s keyin qirqiladi." : "→ Ovoz videodan uzun, oxiri kesiladi.");
                if (need > v) p.warning = "Ovozning oxirgi " + String.format(Locale.US, "%.1f", need - v) + " soniyasi kesiladi.";
                break;
            default:
                p.outSec = v;
                if (o.mode != MODE_AUTO) sb.append("→ Hech narsa o'zgartirilmaydi.");
                if (need > v + 0.05) p.warning = "Ovozning oxirgi " + String.format(Locale.US, "%.1f", need - v) + " soniyasi kesiladi.";
        }
        return finish(p, sb, voice, off);
    }

    private static Plan finish(Plan p, StringBuilder sb, double voice, double off) {
        p.voiceSec = off + voice / p.audioTempo;
        sb.append(String.format(Locale.US, "\nNatija videosi: %s", Pcm.fmtTime(p.outSec)));
        p.report = sb.toString();
        return p;
    }

    private static double tempoFor(double voice, double room) { return voice / Math.max(0.01, room); }

    private static double clamp(double x, double a, double b) { return Math.max(a, Math.min(b, x)); }

    public interface Listener { void step(String msg, float frac); }

    /** Asosiy jarayon. voice — mono 44100 float. */
    public static Plan merge(Context ctx, Uri videoUri, float[] voice, Opts o, File out, Listener l) throws IOException {
        l.step("Video tahlil qilinmoqda…", 0.02f);
        VideoInfo vi = probe(ctx, videoUri);

        float[] v = voice;
        if (o.trimSilence) v = Pcm.trimSilence(v, -45, 60);
        if (o.offsetSec < 0) {
            int cut = (int) Math.min(v.length, Math.round(-o.offsetSec * Pcm.SR));
            float[] t = new float[v.length - cut];
            System.arraycopy(v, cut, t, 0, t.length);
            v = t;
            Pcm.fadeIn(v, 15);
        }
        Opts po = copy(o);
        po.offsetSec = Math.max(0, o.offsetSec);
        Plan p = plan(Pcm.seconds(v), vi.durationSec, po);
        if (o.offsetSec < 0) p.voiceSec = Pcm.seconds(v) / p.audioTempo;

        // 1) Ovoz trekini tayyorlash
        l.step("Ovoz tayyorlanmoqda…", 0.08f);
        if (Math.abs(p.audioTempo - 1) > 0.002) v = Pcm.tempo(v, p.audioTempo);
        int outN = (int) Math.round(p.outSec * Pcm.SR);
        float[] voiceTrack = Pcm.fit(Pcm.concat(Pcm.silence(po.offsetSec), v), outN);
        if (o.voiceVolume != 1f) Pcm.gain(voiceTrack, o.voiceVolume);

        // 2) Asl video ovozi (fon)
        float[] mix = voiceTrack;
        if (o.origVolume > 0.001f && vi.hasAudio) {
            l.step("Videoning asl ovozi o'qilmoqda…", 0.15f);
            float[] bg = Codec.decodeAudio(ctx, videoUri, f -> l.step("Videoning asl ovozi o'qilmoqda…", 0.15f + 0.2f * f));
            if (bg != null && bg.length > 0) {
                if (Math.abs(p.videoScale - 1) > 0.002) {
                    l.step("Fon ovozi moslashtirilmoqda…", 0.36f);
                    bg = Pcm.tempo(bg, 1 / p.videoScale);
                }
                bg = p.loop ? Pcm.loop(bg, outN) : Pcm.fit(bg, outN);
                Pcm.gain(bg, o.origVolume);
                if (o.duck) Pcm.duck(bg, voiceTrack, 0.25f);
                mix = new float[outN];
                for (int i = 0; i < outN; i++) mix[i] = voiceTrack[i] + bg[i];
            }
        }
        Pcm.softLimit(mix);
        if (o.fadeEnd) Pcm.fadeOut(mix, 120);

        // 3) AAC kodlash
        l.step("Ovoz kodlanmoqda (AAC)…", 0.4f);
        Codec.Encoded enc = Codec.encodeAac(mix, f -> l.step("Ovoz kodlanmoqda (AAC)…", 0.4f + 0.3f * f));

        // 4) Video + ovozni birlashtirish
        l.step("Video yig'ilmoqda…", 0.72f);
        mux(ctx, videoUri, vi, enc, p, out, f -> l.step("Video yig'ilmoqda…", 0.72f + 0.27f * f));
        l.step("Tayyor!", 1f);
        return p;
    }

    private static Opts copy(Opts o) {
        Opts n = new Opts();
        n.mode = o.mode; n.offsetSec = o.offsetSec; n.trimSilence = o.trimSilence; n.voiceVolume = o.voiceVolume;
        n.origVolume = o.origVolume; n.duck = o.duck; n.fadeEnd = o.fadeEnd;
        return n;
    }

    private static void mux(Context ctx, Uri uri, VideoInfo vi, Codec.Encoded enc, Plan p, File out, Codec.Progress prog) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        MediaMuxer mx = null;
        boolean started = false;
        try {
            ex.setDataSource(ctx, uri, null);
            int vt = Codec.findTrack(ex, "video/");
            MediaFormat vf = ex.getTrackFormat(vt);
            mx = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int vIdx;
            try {
                vIdx = mx.addTrack(vf);
            } catch (Exception e) {
                throw new IOException("Bu video formati (" + vi.mime + ") MP4 ga mos emas. Iltimos, MP4 (H.264/H.265) video tanlang.");
            }
            int aIdx = mx.addTrack(enc.format);
            if (vi.rotation != 0) mx.setOrientationHint(vi.rotation);
            mx.start();
            started = true;

            ex.selectTrack(vt);
            ex.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
            int maxIn = vf.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE) ? vf.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) : 0;
            ByteBuffer buf = ByteBuffer.allocateDirect(Math.max(maxIn, 4 * 1024 * 1024));
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();

            long outUs = (long) (p.outSec * 1e6);
            long base = -1, loopLen = 0, maxPts = 0;
            int pass = 0, countPass0 = 0;
            int ai = 0;
            boolean videoDone = false;

            // Video namunasini oldindan o'qib turamiz, audio bilan vaqt bo'yicha aralashtiramiz
            long nextVUs = -1;
            int nextVSize = 0, nextVFlags = 0;

            while (true) {
                if (!videoDone && nextVUs < 0) {
                    buf.clear();
                    int n = ex.readSampleData(buf, 0);
                    if (n < 0) {
                        if (p.loop) {
                            if (pass == 0) {
                                long avg = countPass0 > 1 ? maxPts / (countPass0 - 1) : 33333;
                                loopLen = maxPts + avg;
                            }
                            pass++;
                            if ((long) ((pass * loopLen) * p.videoScale) >= outUs || loopLen <= 0) {
                                videoDone = true;
                            } else {
                                ex.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                                continue;
                            }
                        } else videoDone = true;
                    } else {
                        long t = ex.getSampleTime();
                        if (base < 0) base = t;
                        long rel = Math.max(0, t - base);
                        if (pass == 0) { maxPts = Math.max(maxPts, rel); countPass0++; }
                        long tt = (long) ((rel + pass * loopLen) * p.videoScale);
                        int sf = ex.getSampleFlags();
                        ex.advance();
                        if (tt > outUs) {
                            // Natija uzunligidan keyingi kadrlar tashlanadi. B-kadrlar tartibi sabab
                            // keyingi kalit kadrgacha o'qishda davom etamiz, so'ng to'xtaymiz.
                            if ((sf & MediaExtractor.SAMPLE_FLAG_SYNC) != 0) videoDone = true;
                            continue;
                        }
                        nextVUs = tt;
                        nextVSize = n;
                        nextVFlags = (sf & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                    }
                }
                boolean haveA = ai < enc.data.size();
                boolean haveV = nextVUs >= 0;
                if (!haveA && !haveV && videoDone) break;
                if (!haveA && !haveV) continue;
                if (haveV && (!haveA || nextVUs <= enc.pts.get(ai))) {
                    bi.set(0, nextVSize, nextVUs, nextVFlags);
                    buf.position(0);
                    buf.limit(nextVSize);
                    mx.writeSampleData(vIdx, buf, bi);
                    if (prog != null && outUs > 0) prog.on(Math.min(1f, nextVUs / (float) outUs));
                    nextVUs = -1;
                } else {
                    byte[] d = enc.data.get(ai);
                    long t = enc.pts.get(ai);
                    ai++;
                    if (t > outUs) continue;
                    bi.set(0, d.length, t, 0);
                    mx.writeSampleData(aIdx, ByteBuffer.wrap(d), bi);
                }
            }
        } finally {
            if (mx != null) {
                try { if (started) mx.stop(); } catch (Exception ignored) {}
                mx.release();
            }
            ex.release();
        }
    }
}
