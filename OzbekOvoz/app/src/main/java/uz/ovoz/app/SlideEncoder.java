package uz.ovoz.app;

import android.graphics.Bitmap;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * Kadrlarni (Bitmap) H.264 videoga kodlaydi va tayyor AAC ovoz bilan MP4 ga yozadi.
 * Kadr vaqtlari aniq beriladi (kadr raqami / fps), shuning uchun ovoz bilan mos keladi.
 */
final class SlideEncoder implements Closeable {
    final int w, h, fps;
    private final MediaCodec codec;
    private final MediaMuxer muxer;
    private final Codec.Encoded audio;
    private int vTrack = -1, aTrack = -1, audioIdx;
    private boolean started;
    private long frameNo;
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    private int colorFormat;
    private int[] argb;
    private byte[] yRow, uvBuf;

    SlideEncoder(File out, int w, int h, int fps, Codec.Encoded audio) throws IOException {
        this.w = w; this.h = h; this.fps = fps; this.audio = audio;
        MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        f.setInteger(MediaFormat.KEY_BIT_RATE, w * h * 5);   // 720p ≈ 4.6 Mbit/s
        f.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        try {
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        } catch (Exception e) {
            // Ba'zi eski qurilmalar Flexible formatni qabul qilmaydi
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar);
            codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        }
        codec.start();
        try {
            MediaFormat in = codec.getInputFormat();
            colorFormat = in.containsKey(MediaFormat.KEY_COLOR_FORMAT) ? in.getInteger(MediaFormat.KEY_COLOR_FORMAT)
                    : MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar;
        } catch (Exception e) { colorFormat = MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar; }
        muxer = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        argb = new int[w * h];
        yRow = new byte[w];
    }

    /** Navbatdagi kadrni qo'shadi. */
    void frame(Bitmap bmp) throws IOException {
        bmp.getPixels(argb, 0, w, 0, 0, w, h);
        int ii;
        long deadline = System.currentTimeMillis() + 10000;
        while ((ii = codec.dequeueInputBuffer(10000)) < 0) {
            drain(false);
            if (System.currentTimeMillis() > deadline) throw new IOException("Video kodlovchi javob bermadi");
        }
        long pts = frameNo * 1000000L / fps;
        Image img = null;
        try { img = codec.getInputImage(ii); } catch (Exception ignored) {}
        int size;
        if (img != null) {
            writeImage(img);
            size = w * h * 3 / 2;
            ByteBuffer b = codec.getInputBuffer(ii);
            if (b != null) size = Math.min(b.capacity(), Math.max(size, b.limit()));
        } else {
            ByteBuffer b = codec.getInputBuffer(ii);
            b.clear();
            writeBuffer(b);
            size = w * h * 3 / 2;
        }
        codec.queueInputBuffer(ii, 0, size, pts, 0);
        frameNo++;
        drain(false);
    }

    /** RGB -> YUV (BT.601, cheklangan diapazon). */
    private void writeImage(Image img) {
        Image.Plane[] pl = img.getPlanes();
        ByteBuffer yb = pl[0].getBuffer();
        int yStride = pl[0].getRowStride();
        for (int y = 0; y < h; y++) {
            int o = y * w;
            for (int x = 0; x < w; x++) {
                int c = argb[o + x];
                int r = (c >> 16) & 0xff, g = (c >> 8) & 0xff, bl = c & 0xff;
                yRow[x] = (byte) (((66 * r + 129 * g + 25 * bl + 128) >> 8) + 16);
            }
            yb.position(y * yStride);
            yb.put(yRow, 0, w);
        }
        ByteBuffer ub = pl[1].getBuffer(), vb = pl[2].getBuffer();
        int uStride = pl[1].getRowStride(), vStride = pl[2].getRowStride();
        int uPix = pl[1].getPixelStride(), vPix = pl[2].getPixelStride();
        for (int y = 0; y < h / 2; y++) {
            for (int x = 0; x < w / 2; x++) {
                int c = argb[(y * 2) * w + x * 2];
                int r = (c >> 16) & 0xff, g = (c >> 8) & 0xff, bl = c & 0xff;
                byte u = (byte) (((-38 * r - 74 * g + 112 * bl + 128) >> 8) + 128);
                byte v = (byte) (((112 * r - 94 * g - 18 * bl + 128) >> 8) + 128);
                ub.put(y * uStride + x * uPix, u);
                vb.put(y * vStride + x * vPix, v);
            }
        }
    }

    /** Image API yo'q bo'lsa: NV12 (SemiPlanar) yoki I420 (Planar). */
    private void writeBuffer(ByteBuffer b) {
        boolean planar = colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar;
        int frame = w * h;
        if (uvBuf == null) uvBuf = new byte[frame / 2];
        for (int y = 0; y < h; y++) {
            int o = y * w;
            for (int x = 0; x < w; x++) {
                int c = argb[o + x];
                int r = (c >> 16) & 0xff, g = (c >> 8) & 0xff, bl = c & 0xff;
                yRow[x] = (byte) (((66 * r + 129 * g + 25 * bl + 128) >> 8) + 16);
            }
            b.put(yRow, 0, w);
        }
        int q = frame / 4;
        for (int y = 0; y < h / 2; y++) {
            for (int x = 0; x < w / 2; x++) {
                int c = argb[(y * 2) * w + x * 2];
                int r = (c >> 16) & 0xff, g = (c >> 8) & 0xff, bl = c & 0xff;
                byte u = (byte) (((-38 * r - 74 * g + 112 * bl + 128) >> 8) + 128);
                byte v = (byte) (((112 * r - 94 * g - 18 * bl + 128) >> 8) + 128);
                int k = y * (w / 2) + x;
                if (planar) { uvBuf[k] = u; uvBuf[q + k] = v; }
                else { uvBuf[2 * k] = u; uvBuf[2 * k + 1] = v; }
            }
        }
        b.put(uvBuf);
    }

    private void drain(boolean end) throws IOException {
        long deadline = System.currentTimeMillis() + 20000;
        while (true) {
            int oi = codec.dequeueOutputBuffer(info, end ? 10000 : 0);
            if (oi == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!end) return;
                if (System.currentTimeMillis() > deadline) throw new IOException("Video kodlash tugamadi");
                continue;
            }
            if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (started) throw new IOException("Video formati ikki marta o'zgardi");
                vTrack = muxer.addTrack(codec.getOutputFormat());
                if (audio != null) aTrack = muxer.addTrack(audio.format);
                muxer.start();
                started = true;
                continue;
            }
            if (oi < 0) continue;
            ByteBuffer ob = codec.getOutputBuffer(oi);
            if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
            if (info.size > 0 && started) {
                ob.position(info.offset);
                ob.limit(info.offset + info.size);
                writeAudioUntil(info.presentationTimeUs);
                muxer.writeSampleData(vTrack, ob, info);
            }
            codec.releaseOutputBuffer(oi, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
        }
    }

    private final MediaCodec.BufferInfo abi = new MediaCodec.BufferInfo();

    private void writeAudioUntil(long us) {
        if (audio == null || aTrack < 0) return;
        while (audioIdx < audio.data.size() && audio.pts.get(audioIdx) <= us) {
            byte[] d = audio.data.get(audioIdx);
            abi.set(0, d.length, audio.pts.get(audioIdx), 0);
            muxer.writeSampleData(aTrack, ByteBuffer.wrap(d), abi);
            audioIdx++;
        }
    }

    /** Kodlashni yakunlaydi va faylni yopadi. */
    void finish() throws IOException {
        int ii;
        long deadline = System.currentTimeMillis() + 10000;
        while ((ii = codec.dequeueInputBuffer(10000)) < 0) {
            drain(false);
            if (System.currentTimeMillis() > deadline) throw new IOException("Video kodlovchi javob bermadi");
        }
        codec.queueInputBuffer(ii, 0, 0, frameNo * 1000000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
        drain(true);
        if (!started) throw new IOException("Video yaratilmadi (kodlovchi natija bermadi)");
        writeAudioUntil(Long.MAX_VALUE);
    }

    @Override
    public void close() {
        try { codec.stop(); } catch (Exception ignored) {}
        try { codec.release(); } catch (Exception ignored) {}
        try { if (started) muxer.stop(); } catch (Exception ignored) {}
        try { muxer.release(); } catch (Exception ignored) {}
    }
}
