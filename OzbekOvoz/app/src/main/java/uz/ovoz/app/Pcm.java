package uz.ovoz.app;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Mono float PCM bilan ishlash: WAV, resample, jimlikni kesish, tempo (WSOLA), aralashtirish. */
public final class Pcm {
    public static final int SR = 44100;

    private Pcm() {}

    public static float[] fromPcm16(byte[] b) {
        int n = b.length / 2;
        float[] out = new float[n];
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < n; i++) out[i] = bb.getShort() / 32768f;
        return out;
    }

    public static short[] toShorts(float[] x) {
        short[] s = new short[x.length];
        for (int i = 0; i < x.length; i++) {
            float v = x[i];
            if (v > 1f) v = 1f; else if (v < -1f) v = -1f;
            s[i] = (short) Math.round(v * 32767f);
        }
        return s;
    }

    public static double seconds(float[] x) { return x.length / (double) SR; }

    /** Chiziqli + 4 nuqtali (Catmull-Rom) interpolyatsiya bilan qayta namunalash. */
    public static float[] resample(float[] x, int from, int to) {
        if (from == to || x.length == 0) return x;
        double ratio = (double) from / to;
        int n = (int) Math.floor((x.length - 1) / ratio) + 1;
        float[] y = new float[n];
        // pastga namunalashda oddiy past chastota filtri (aliasingni kamaytirish)
        float[] src = x;
        if (to < from) src = lowpass(x, (float) to / from);
        int L = src.length;
        for (int i = 0; i < n; i++) {
            double p = i * ratio;
            int k = (int) p;
            float t = (float) (p - k);
            float p0 = src[Math.max(0, k - 1)], p1 = src[Math.min(L - 1, k)];
            float p2 = src[Math.min(L - 1, k + 1)], p3 = src[Math.min(L - 1, k + 2)];
            y[i] = p1 + 0.5f * t * (p2 - p0 + t * (2f * p0 - 5f * p1 + 4f * p2 - p3 + t * (3f * (p1 - p2) + p3 - p0)));
        }
        return y;
    }

    private static float[] lowpass(float[] x, float frac) {
        // bir qutbli IIR, ikki marta (oldinga/orqaga) — faza siljishsiz
        float a = (float) Math.exp(-2 * Math.PI * 0.45 * frac);
        float[] y = new float[x.length];
        float s = 0;
        for (int i = 0; i < x.length; i++) { s = (1 - a) * x[i] + a * s; y[i] = s; }
        s = 0;
        for (int i = x.length - 1; i >= 0; i--) { s = (1 - a) * y[i] + a * s; y[i] = s; }
        return y;
    }

    public static float[] silence(double sec) { return new float[Math.max(0, (int) Math.round(sec * SR))]; }

    public static float[] concat(float[]... parts) {
        int n = 0;
        for (float[] p : parts) n += p.length;
        float[] out = new float[n];
        int o = 0;
        for (float[] p : parts) { System.arraycopy(p, 0, out, o, p.length); o += p.length; }
        return out;
    }

    /** Boshidagi va oxiridagi jimlikni olib tashlaydi (marginMs qoldiriladi). */
    public static float[] trimSilence(float[] x, float thrDb, int marginMs) {
        int win = SR / 100; // 10 ms
        float thr = (float) Math.pow(10, thrDb / 20.0);
        int first = -1, last = -1;
        for (int i = 0; i + win <= x.length; i += win) {
            if (rms(x, i, win) > thr) { if (first < 0) first = i; last = i + win; }
        }
        if (first < 0) return x;
        int m = SR * marginMs / 1000;
        int a = Math.max(0, first - m), b = Math.min(x.length, last + m);
        float[] y = new float[b - a];
        System.arraycopy(x, a, y, 0, y.length);
        return y;
    }

    public static float rms(float[] x, int off, int n) {
        double s = 0;
        int end = Math.min(x.length, off + n);
        for (int i = off; i < end; i++) s += x[i] * x[i];
        return (float) Math.sqrt(s / Math.max(1, end - off));
    }

    public static float peak(float[] x) {
        float p = 0;
        for (float v : x) p = Math.max(p, Math.abs(v));
        return p;
    }

    public static void gain(float[] x, float g) { for (int i = 0; i < x.length; i++) x[i] *= g; }

    public static void normalizePeak(float[] x, float target) {
        float p = peak(x);
        if (p > 1e-6f) gain(x, target / p);
    }

    /** Yumshoq cheklagich: 0.9 dan yuqorini tanh bilan siqadi. */
    public static void softLimit(float[] x) {
        for (int i = 0; i < x.length; i++) {
            float v = x[i], a = Math.abs(v);
            if (a > 0.9f) x[i] = Math.signum(v) * (0.9f + 0.1f * (float) Math.tanh((a - 0.9f) / 0.1f));
        }
    }

    public static void fadeOut(float[] x, int ms) {
        int n = Math.min(x.length, SR * ms / 1000);
        for (int i = 0; i < n; i++) x[x.length - 1 - i] *= i / (float) n;
    }

    public static void fadeIn(float[] x, int ms) {
        int n = Math.min(x.length, SR * ms / 1000);
        for (int i = 0; i < n; i++) x[i] *= i / (float) n;
    }

    /** Uzunlikni aniq n ga keltiradi (kesadi yoki jimlik qo'shadi). */
    public static float[] fit(float[] x, int n) {
        if (x.length == n) return x;
        float[] y = new float[n];
        System.arraycopy(x, 0, y, 0, Math.min(n, x.length));
        if (x.length > n) fadeOut(y, 30);
        return y;
    }

    /** Takrorlab n uzunlikka to'ldiradi (fon audio uchun). */
    public static float[] loop(float[] x, int n) {
        if (x.length == 0) return new float[n];
        float[] y = new float[n];
        for (int i = 0; i < n; i += x.length) System.arraycopy(x, 0, y, i, Math.min(x.length, n - i));
        return y;
    }

    /**
     * WSOLA — balandlikni (pitch) o'zgartirmasdan tempo o'zgartirish.
     * tempo > 1 tezlashtiradi (qisqaroq), tempo < 1 sekinlashtiradi (uzunroq).
     */
    public static float[] tempo(float[] x, double tempo) {
        if (Math.abs(tempo - 1.0) < 0.002 || x.length < SR / 10) return x;
        final int N = 1764;            // 40 ms ramka
        final int Hs = N / 2;          // sintez qadami
        final int tol = 530;           // ±12 ms qidiruv
        float[] win = new float[N];
        for (int i = 0; i < N; i++) win[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / N));

        int outLen = (int) (x.length / tempo) + 2 * N;
        float[] y = new float[outLen];
        float[] w = new float[outLen];
        int outPos = 0, prev = 0;
        double inPos = 0;
        boolean firstFrame = true;
        while (true) {
            int target = (int) Math.round(inPos);
            int best = target;
            if (!firstFrame) {
                int nat = prev + Hs;
                if (nat + Hs >= x.length) break;
                int lo = Math.max(0, target - tol), hi = Math.min(x.length - N - 1, target + tol);
                if (hi < lo) break;
                // qo'pol qidiruv (har 4-namuna, qadam 3), keyin aniqlashtirish
                double bestC = -1e30;
                for (int k = lo; k <= hi; k += 3) {
                    double c = corr(x, nat, k, Hs, 4);
                    if (c > bestC) { bestC = c; best = k; }
                }
                int lo2 = Math.max(lo, best - 3), hi2 = Math.min(hi, best + 3);
                bestC = -1e30;
                int b2 = best;
                for (int k = lo2; k <= hi2; k++) {
                    double c = corr(x, nat, k, Hs, 1);
                    if (c > bestC) { bestC = c; b2 = k; }
                }
                best = b2;
            }
            if (best + N > x.length || outPos + N > outLen) break;
            for (int i = 0; i < N; i++) { y[outPos + i] += x[best + i] * win[i]; w[outPos + i] += win[i]; }
            prev = best;
            outPos += Hs;
            inPos += Hs * tempo;
            firstFrame = false;
        }
        int total = Math.min(outLen, outPos + Hs);
        float[] out = new float[total];
        for (int i = 0; i < total; i++) out[i] = w[i] > 1e-3f ? y[i] / w[i] : y[i];
        return out;
    }

    private static double corr(float[] x, int a, int b, int n, int step) {
        double s = 0;
        int lim = Math.min(n, Math.min(x.length - a, x.length - b));
        for (int i = 0; i < lim; i += step) s += x[a + i] * x[b + i];
        return s;
    }

    /** Gapirish paytida fon ovozini pasaytirish (ducking). */
    public static void duck(float[] bg, float[] voice, float duckGain) {
        int win = SR / 50; // 20 ms
        float attack = 0.35f, release = 0.04f; // har oynada
        float g = 1f;
        float thr = 0.015f;
        // oldindan 150 ms ko'rib turish — ovoz boshlanishidan oldin pasayadi
        int look = SR * 150 / 1000;
        for (int i = 0; i < bg.length; i += win) {
            boolean speaking = false;
            int vs = i + look;
            if (vs < voice.length) speaking = rms(voice, Math.max(0, vs - win * 4), win * 5) > thr;
            float target = speaking ? duckGain : 1f;
            float k = target < g ? attack : release;
            int end = Math.min(bg.length, i + win);
            for (int j = i; j < end; j++) {
                g += (target - g) * (k / win);
                bg[j] *= g;
            }
        }
    }

    // ---------------- WAV ----------------

    public static void writeWav(File f, float[] x) throws IOException { writeWav(f, x, SR); }

    public static void writeWav(File f, float[] x, int SR) throws IOException {
        short[] s = toShorts(x);
        int dataLen = s.length * 2;
        try (OutputStream os = new BufferedOutputStream(new FileOutputStream(f))) {
            ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
            h.put("RIFF".getBytes()).putInt(36 + dataLen).put("WAVE".getBytes());
            h.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
                    .putInt(SR).putInt(SR * 2).putShort((short) 2).putShort((short) 16);
            h.put("data".getBytes()).putInt(dataLen);
            os.write(h.array());
            ByteBuffer d = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN);
            for (short v : s) {
                if (d.remaining() < 2) { os.write(d.array(), 0, d.position()); d.clear(); }
                d.putShort(v);
            }
            os.write(d.array(), 0, d.position());
        }
    }

    /** O'zimiz yozgan WAV ni (16-bit mono/stereo) o'qiydi, 44100 mono ga keltiradi. */
    public static float[] readWav(File f) throws IOException {
        byte[] all = new byte[(int) f.length()];
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) { in.readFully(all); }
        ByteBuffer b = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN);
        b.position(12);
        int ch = 1, sr = SR, bits = 16;
        while (b.remaining() >= 8) {
            byte[] id = new byte[4];
            b.get(id);
            int len = b.getInt();
            String sid = new String(id);
            if (sid.equals("fmt ")) {
                int p = b.position();
                b.getShort(); ch = b.getShort(); sr = b.getInt(); b.getInt(); b.getShort(); bits = b.getShort();
                b.position(p + len);
            } else if (sid.equals("data")) {
                if (bits != 16) throw new IOException("Faqat 16-bit WAV qo'llab-quvvatlanadi");
                int frames = Math.min(len, b.remaining()) / (2 * ch);
                float[] out = new float[frames];
                for (int i = 0; i < frames; i++) {
                    float s = 0;
                    for (int c = 0; c < ch; c++) s += b.getShort() / 32768f;
                    out[i] = s / ch;
                }
                return resample(out, sr, SR);
            } else {
                b.position(Math.min(b.limit(), b.position() + len + (len & 1)));
            }
        }
        throw new IOException("WAV faylda ma'lumot topilmadi");
    }

    public static String fmtTime(double sec) {
        if (sec < 0) sec = 0;
        int t = (int) Math.round(sec * 10);
        int m = t / 600, s = (t / 10) % 60, d = t % 10;
        return m + ":" + (s < 10 ? "0" : "") + s + "." + d;
    }
}
