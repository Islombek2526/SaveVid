package uz.ovoz.app;

import android.content.Context;
import android.media.*;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/** MediaCodec orqali AAC kodlash va istalgan audio/videodan ovozni dekodlash. */
public final class Codec {
    private Codec() {}

    public interface Progress { void on(float frac); }

    public static final class Encoded {
        public MediaFormat format;
        public final List<byte[]> data = new ArrayList<>();
        public final List<Long> pts = new ArrayList<>();
    }

    /** Mono 44100 float PCM -> AAC-LC paketlari. */
    public static Encoded encodeAac(float[] pcm, Progress p) throws IOException {
        int sr = Pcm.SR;
        MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, 1);
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 128000);
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
        MediaCodec c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        Encoded e = new Encoded();
        try {
            c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            c.start();
            short[] s = Pcm.toShorts(pcm);
            int pos = 0;
            boolean inDone = false, outDone = false;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long lastPts = -1;
            while (!outDone) {
                if (!inDone) {
                    int ii = c.dequeueInputBuffer(10000);
                    if (ii >= 0) {
                        ByteBuffer b = c.getInputBuffer(ii);
                        b.clear();
                        b.order(ByteOrder.LITTLE_ENDIAN);
                        int n = Math.min(Math.min(b.remaining() / 2, 4096), s.length - pos);
                        long ts = (long) pos * 1000000L / sr;
                        if (n <= 0) {
                            c.queueInputBuffer(ii, 0, 0, ts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            for (int i = 0; i < n; i++) b.putShort(s[pos + i]);
                            c.queueInputBuffer(ii, 0, n * 2, ts, 0);
                            pos += n;
                            if (p != null) p.on(pos / (float) s.length);
                        }
                    }
                }
                int oi = c.dequeueOutputBuffer(info, 10000);
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    e.format = c.getOutputFormat();
                } else if (oi >= 0) {
                    ByteBuffer ob = c.getOutputBuffer(oi);
                    boolean cfg = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    if (!cfg && info.size > 0) {
                        byte[] d = new byte[info.size];
                        ob.position(info.offset);
                        ob.get(d);
                        long t = info.presentationTimeUs;
                        if (t <= lastPts) t = lastPts + 1; // muxer uchun monoton vaqt
                        lastPts = t;
                        e.data.add(d);
                        e.pts.add(t);
                    }
                    c.releaseOutputBuffer(oi, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
                }
            }
        } finally {
            try { c.stop(); } catch (Exception ignored) {}
            c.release();
        }
        if (e.format == null) throw new IOException("AAC kodlovchi format bermadi");
        return e;
    }

    /** Audio-only .m4a fayl yozadi. */
    public static void writeM4a(float[] pcm, File out) throws IOException {
        Encoded e = encodeAac(pcm, null);
        MediaMuxer m = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        try {
            int t = m.addTrack(e.format);
            m.start();
            MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo();
            for (int i = 0; i < e.data.size(); i++) {
                byte[] d = e.data.get(i);
                bi.set(0, d.length, e.pts.get(i), 0);
                m.writeSampleData(t, ByteBuffer.wrap(d), bi);
            }
            m.stop();
        } finally {
            m.release();
        }
    }

    /** Fayldagi birinchi audio trekni topadi (-1 agar yo'q). */
    public static int findTrack(MediaExtractor ex, String prefix) {
        for (int i = 0; i < ex.getTrackCount(); i++) {
            String mime = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith(prefix)) return i;
        }
        return -1;
    }

    /** Uri dagi (audio yoki video) ovozni mono 44100 float ga dekodlaydi. null — audio trek yo'q. */
    public static float[] decodeAudio(Context ctx, Uri uri, Progress p) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(ctx, uri, null);
            int t = findTrack(ex, "audio/");
            if (t < 0) return null;
            return decodeTrack(ex, t, p);
        } finally {
            ex.release();
        }
    }

    public static float[] decodeTrack(MediaExtractor ex, int track, Progress p) throws IOException {
        MediaFormat f = ex.getTrackFormat(track);
        String mime = f.getString(MediaFormat.KEY_MIME);
        long dur = f.containsKey(MediaFormat.KEY_DURATION) ? f.getLong(MediaFormat.KEY_DURATION) : 0;
        int ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        int sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int enc = AudioFormat.ENCODING_PCM_16BIT;
        MediaCodec d = MediaCodec.createDecoderByType(mime);
        FloatList out = new FloatList(dur > 0 ? (int) Math.min(Integer.MAX_VALUE - 16, dur * sr / 1000000L + 4096) : 1 << 20);
        try {
            d.configure(f, null, null, 0);
            d.start();
            ex.selectTrack(track);
            ex.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inDone = false, outDone = false;
            while (!outDone) {
                if (!inDone) {
                    int ii = d.dequeueInputBuffer(10000);
                    if (ii >= 0) {
                        ByteBuffer b = d.getInputBuffer(ii);
                        int n = ex.readSampleData(b, 0);
                        if (n < 0) {
                            d.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            long ts = ex.getSampleTime();
                            d.queueInputBuffer(ii, 0, n, ts, 0);
                            if (p != null && dur > 0) p.on(Math.min(1f, ts / (float) dur));
                            ex.advance();
                        }
                    }
                }
                int oi = d.dequeueOutputBuffer(info, 10000);
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = d.getOutputFormat();
                    ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (of.containsKey("pcm-encoding")) enc = of.getInteger("pcm-encoding");
                } else if (oi >= 0) {
                    ByteBuffer ob = d.getOutputBuffer(oi);
                    if (info.size > 0 && ob != null) {
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        ob.order(ByteOrder.LITTLE_ENDIAN);
                        if (enc == AudioFormat.ENCODING_PCM_FLOAT) {
                            int frames = info.size / (4 * ch);
                            for (int i = 0; i < frames; i++) {
                                float s = 0;
                                for (int c = 0; c < ch; c++) s += ob.getFloat();
                                out.add(s / ch);
                            }
                        } else {
                            int frames = info.size / (2 * ch);
                            for (int i = 0; i < frames; i++) {
                                float s = 0;
                                for (int c = 0; c < ch; c++) s += ob.getShort() / 32768f;
                                out.add(s / ch);
                            }
                        }
                    }
                    d.releaseOutputBuffer(oi, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
                }
            }
        } finally {
            try { d.stop(); } catch (Exception ignored) {}
            d.release();
            try { ex.unselectTrack(track); } catch (Exception ignored) {}
        }
        return Pcm.resample(out.toArray(), sr, Pcm.SR);
    }

    static final class FloatList {
        float[] a; int n;
        FloatList(int cap) { a = new float[Math.max(1024, cap)]; }
        void add(float v) {
            if (n == a.length) a = java.util.Arrays.copyOf(a, a.length + (a.length >> 1));
            a[n++] = v;
        }
        float[] toArray() { return java.util.Arrays.copyOf(a, n); }
    }
}
