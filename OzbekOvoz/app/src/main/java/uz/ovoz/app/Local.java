package uz.ovoz.app;

import android.content.Context;
import android.content.res.AssetManager;
import android.net.Uri;

import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Internetsiz o'zbek ovozi: telefonning o'zida Piper (VITS) modeli, sherpa-onnx orqali. */
public final class Local {
    public interface Progress { void on(int done, int total); }

    static final String VERSION = "2";   // ichki model yoki espeak-ng ma'lumotlari yangilansa oshiriladi
    /** Matndagi [pauza] belgisi — shu joyda aniq jimlik qo'yiladi. */
    public static final Pattern PAUSE = Pattern.compile("\\[\\s*(pauza|pause)\\s*\\]", Pattern.CASE_INSENSITIVE);
    /** Jimliklar (soniya): har gapdan keyin, xatboshi orasida qo'shimcha, [pauza] uchun qo'shimcha. */
    static final double GAP_SEC = 0.2, PARA_SEC = 0.35, PAUSE_SEC = 0.5;

    static OfflineTts tts;
    static String loadedPath;
    static volatile boolean importing;   // model o'rnatilayotganda recover() hech narsani o'chirmaydi

    static final String CUSTOM = "custom.onnx", OLD = "custom.old", TMP = "custom.tmp", PENDING = "custom.pending";

    static File dir(Context c) { return new File(c.getFilesDir(), "piper"); }
    static File customModel(Context c) { return new File(dir(c), CUSTOM); }
    public static boolean hasCustom(Context c) { return customModel(c).exists(); }

    /** Ilova ichidagi model va espeak-ng ma'lumotlarini bir marta fayl tizimiga ko'chiradi. */
    static synchronized void prepareFiles(Context c) throws IOException {
        File d = dir(c);
        File mark = new File(d, "ver.txt");
        if (mark.exists() && VERSION.equals(read(mark))) return;
        d.mkdirs();
        AssetManager am = c.getAssets();
        copyAsset(am, "piper/model.onnx", new File(d, "model.onnx"));
        copyAsset(am, "piper/tokens.txt", new File(d, "tokens.txt"));
        try (BufferedReader r = new BufferedReader(new InputStreamReader(am.open("piper/files.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) copyAsset(am, "piper/" + line, new File(d, line));
            }
        }
        try (OutputStream os = new FileOutputStream(mark)) { os.write(VERSION.getBytes(StandardCharsets.UTF_8)); }
    }

    /**
     * Yangi model tekshirilayotganda ilova yopilib qolgan bo'lsa (masalan, nosoz fayl tufayli),
     * keyingi ishga tushishda avvalgi holat tiklanadi. Tiklangan bo'lsa true.
     */
    public static boolean recover(Context c) { return recover(dir(c)); }

    static synchronized boolean recover(File d) {
        if (importing) return false;
        new File(d, TMP).delete();
        File p = new File(d, PENDING);
        if (!p.exists()) return false;
        boolean had = false;
        try { had = "1".equals(read(p)); } catch (IOException ignored) {}
        File dst = new File(d, CUSTOM), old = new File(d, OLD);
        if (had) {
            if (old.exists()) { dst.delete(); old.renameTo(dst); }   // aks holda eski model hali joyida
        } else dst.delete();
        p.delete();
        return true;
    }

    static synchronized OfflineTts engine(Context c) throws IOException {
        recover(c);
        prepareFiles(c);
        File d = dir(c);
        File m = hasCustom(c) ? customModel(c) : new File(d, "model.onnx");
        if (tts != null && m.getAbsolutePath().equals(loadedPath)) return tts;
        if (tts != null) { tts.release(); tts = null; }
        OfflineTtsVitsModelConfig v = new OfflineTtsVitsModelConfig();
        v.setModel(m.getAbsolutePath());
        v.setTokens(new File(d, "tokens.txt").getAbsolutePath());
        v.setDataDir(new File(d, "espeak-ng-data").getAbsolutePath());
        v.setNoiseScale(0.667f);
        v.setNoiseScaleW(0.8f);
        v.setLengthScale(1.0f);
        OfflineTtsModelConfig mc = new OfflineTtsModelConfig();
        mc.setVits(v);
        mc.setNumThreads(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1)));
        mc.setProvider("cpu");
        OfflineTtsConfig cfg = new OfflineTtsConfig();
        cfg.setModel(mc);
        cfg.setMaxNumSentences(1);
        tts = new OfflineTts(null, cfg);
        loadedPath = m.getAbsolutePath();
        return tts;
    }

    /** Model o'qitishdagi yozuv qoidasiga moslab matnni tayyorlaydi. */
    static String clean(String s) {
        s = s.replace("\r\n", "\n").replace('\r', '\n');
        s = UzText.cyrillicToLatin(s);              // aralash matndagi kirill so'zlar ham lotinga
        s = UzText.prepare(s);                      // raqamlar so'zga, oʻ/gʻ va tutuq belgisi
        s = s.replaceAll("\\[[a-zA-Z ]+\\]", " ");   // Eleven v3 teglari bu yerda kerak emas
        // So'z ichida bo'lmagan apostroflar qo'shtirnoq vazifasida — aks holda tutuq (ʔ) bo'lib o'qiladi
        s = s.replaceAll("['`‘’ʹ′]", "\"");
        s = s.replace('ʼ', '’').replace('ʻ', '‘');  // o'qitishdagi yozuv: o‘, g‘, ma’no
        // Ko'p nuqta: gap o'rtasida qisqa pauza (vergul), qator oxirida nuqta
        s = s.replace("…", "...");
        s = s.replaceAll("([?!])\\.+", "$1");
        s = s.replaceAll("\\.{2,}\\s*(?=[?!,;:])", "");
        s = s.replaceAll("\\.{2,}(?=[\"»”)\\]]*[ \\t]*(\\n|$))", ".");
        s = s.replaceAll("\\.{2,}", ",");
        s = s.replaceAll(",(\\s*,)+", ",");
        s = endLines(s);
        return s.replaceAll("[ \\t]+", " ").trim();
    }

    /** Tinish belgisisiz tugagan qatorlarga nuqta qo'yadi (sarlavha, ro'yxat, she'r qatorlari). */
    static String endLines(String s) {
        String[] lines = s.split("\n", -1);
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].replaceAll("[ \\t]+$", "");
            int k = l.length() - 1;
            while (k >= 0 && "\"»”“)]".indexOf(l.charAt(k)) >= 0) k--;
            if (k >= 0) {
                char e = l.charAt(k);
                if (Character.isLetterOrDigit(e) || e == '‘' || e == '’') l += ".";
            }
            if (i > 0) sb.append('\n');
            sb.append(l);
        }
        return sb.toString();
    }

    static boolean hasLetter(String s) {
        for (int i = 0; i < s.length(); i++) if (Character.isLetter(s.charAt(i))) return true;
        return false;
    }

    /** Ovozga aylantirish rejasining bir qadami: gap (text) yoki qo'shimcha jimlik (pause). */
    static final class Step {
        final String text;
        final double pause;
        Step(String text, double pause) { this.text = text; this.pause = pause; }
        @Override public String toString() { return text != null ? text : "<" + pause + ">"; }
    }

    /** Matnni gaplarga ajratadi; xatboshi va [pauza] o'rniga qo'shimcha jimlik qo'yadi. */
    static List<Step> plan(String text) {
        List<Step> out = new ArrayList<>();
        String[] segs = PAUSE.split(text, -1);
        for (int k = 0; k < segs.length; k++) {
            if (k > 0) out.add(new Step(null, PAUSE_SEC));
            String[] paras = clean(segs[k]).split("\\n[ \\t]*\\n\\s*");
            for (int j = 0; j < paras.length; j++) {
                if (j > 0) out.add(new Step(null, PARA_SEC));
                for (String sent : paras[j].split("(?<=[.!?])\\s+"))
                    for (String x : UzText.split(sent, 300))
                        if (hasLetter(x)) out.add(new Step(x.trim(), 0));
            }
        }
        return out;
    }

    /** Matnni 44.1 kHz PCM ga aylantiradi. speed: 1.0 = odatiy. [pauza] — qo'shimcha jimlik. */
    public static float[] tts(Context c, String text, float speed, Progress p) throws Exception {
        List<Step> plan = plan(text);
        int total = 0;
        for (Step st : plan) if (st.text != null) total++;
        if (total == 0) throw new Exception("Matnda o'qiladigan so'z topilmadi");
        OfflineTts t = engine(c);
        List<float[]> out = new ArrayList<>();
        int sr = t.sampleRate(), done = 0;
        boolean any = false;
        for (Step st : plan) {
            if (st.text == null) { out.add(Pcm.silence(st.pause)); continue; }
            GeneratedAudio a = t.generate(st.text, 0, speed);
            float[] x = a.getSamples();
            if (x != null && x.length > 0) {
                out.add(Pcm.resample(x, a.getSampleRate() > 0 ? a.getSampleRate() : sr, Pcm.SR));
                out.add(Pcm.silence(GAP_SEC));
                any = true;
            }
            if (p != null) p.on(++done, total);
        }
        if (!any) throw new Exception("Ovoz yaratilmadi — matnni tekshiring");
        float[] all = Pcm.concat(out.toArray(new float[0][]));
        Pcm.normalizePeak(all, 0.9f);
        return all;
    }

    /** Yangi o'qitilgan .onnx modelni o'rnatadi (ilovani qayta o'rnatmasdan). .zip ichidagisi ham bo'ladi. */
    public static void importModel(Context c, Uri uri) throws Exception {
        prepareFiles(c);
        importing = true;
        try (InputStream raw = c.getContentResolver().openInputStream(uri)) {
            if (raw == null) throw new IOException("Faylni ochib bo'lmadi");
            install(dir(c), raw, () -> engine(c).generate("Salom.", 0, 1.0f));   // ishlashini tekshiramiz
        } finally {
            importing = false;
        }
    }

    interface Check { void run() throws Throwable; }

    /**
     * Faylni tekshirib d/custom.onnx sifatida o'rnatadi; check() o'tmasa oldingi holat tiklanadi.
     * (Android'ga bog'liq emas — kompyuterda sinovdan o'tkaziladi.)
     */
    static void install(File d, InputStream raw, Check check) throws Exception {
        File tmp = new File(d, TMP);
        long n = 0;
        int first = -1;
        Scan scan = new Scan("input_lengths", "scales");   // Piper modelining kirish nomlari
        try {
            BufferedInputStream in = new BufferedInputStream(raw, 1 << 16);
            in.mark(8);
            byte[] h = new byte[4];
            int hn = readFully(in, h);
            in.reset();
            InputStream src = in;
            if (hn == 4 && h[0] == 'P' && h[1] == 'K' && h[2] == 7 && h[3] == 8)
                throw new Exception("Bu bo'lib siqilgan arxiv (.z01/.z02). Ichidagi .onnx faylni tanlang yoki oddiy .zip qiling.");
            if (hn == 4 && h[0] == 'P' && h[1] == 'K' && h[2] == 3 && h[3] == 4) {
                ZipInputStream z = new ZipInputStream(in);
                ZipEntry e;
                while ((e = z.getNextEntry()) != null)
                    if (!e.isDirectory() && e.getName().toLowerCase(Locale.US).endsWith(".onnx")) break;
                if (e == null) throw new Exception("Arxiv ichida .onnx fayl topilmadi.");
                src = z;
            }
            try (OutputStream os = new FileOutputStream(tmp)) {
                byte[] buf = new byte[1 << 16];
                int r;
                while ((r = src.read(buf)) > 0) {
                    if (n == 0) first = buf[0] & 0xff;
                    scan.feed(buf, r);
                    os.write(buf, 0, r);
                    n += r;
                }
                // sherpa-onnx uchun kerakli metama'lumot (protobuf maydon 14 — oxiriga qo'shish xavfsiz)
                os.write(meta("model_type", "vits")); os.write(meta("comment", "piper"));
                os.write(meta("language", "Uzbek")); os.write(meta("voice", "uz"));
                os.write(meta("version", "1")); os.write(meta("has_espeak", "1"));
                os.write(meta("n_speakers", "1")); os.write(meta("sample_rate", "22050"));
            }
        } catch (Exception e) {
            tmp.delete();
            throw e;
        }
        String bad = first == '{' ? "Bu .json sozlama fayli. U bilan birga kelgan .onnx faylni tanlang."
                : n < 5_000_000 ? "Bu ovoz modeli emas (fayl juda kichik). uz_UZ-ovoz-medium.onnx ni tanlang."
                : first != 0x08 || !scan.all() ? "Bu fayl Piper ovoz modeli emas. uz_UZ-ovoz-medium.onnx ni tanlang."
                : null;
        if (bad != null) { tmp.delete(); throw new Exception(bad); }
        synchronized (Local.class) {
            release();
            File dst = new File(d, CUSTOM), old = new File(d, OLD), mark = new File(d, PENDING);
            boolean had = dst.exists();
            // ilova shu orada yopilib qolsa, keyingi ishga tushishda recover() eski holatni tiklaydi
            try (OutputStream os = new FileOutputStream(mark)) { os.write((had ? "1" : "0").getBytes(StandardCharsets.UTF_8)); }
            if (had) {
                old.delete();
                if (!dst.renameTo(old)) { mark.delete(); tmp.delete(); throw new IOException("Eski modelni saqlab bo'lmadi"); }
            }
            if (!tmp.renameTo(dst)) {
                if (had) old.renameTo(dst);
                mark.delete();
                tmp.delete();
                throw new IOException("Saqlab bo'lmadi (telefon xotirasini tekshiring)");
            }
            try {
                check.run();
                old.delete();
                mark.delete();
            } catch (Throwable e) {
                release();
                dst.delete();
                if (old.exists()) old.renameTo(dst);
                mark.delete();
                throw new Exception("Model ochilmadi: " + e.getMessage());
            }
        }
    }

    static synchronized void release() {
        if (tts != null) { tts.release(); tts = null; loadedPath = null; }
    }

    /** Ilova bilan kelgan asl modelga qaytish. */
    public static synchronized void resetModel(Context c) {
        release();
        File d = dir(c);
        for (String f : new String[]{CUSTOM, OLD, TMP, PENDING}) new File(d, f).delete();
    }

    /** Oqimda bir nechta so'zni qidiradi (KMP) — faylni xotiraga to'liq yuklamasdan tekshirish uchun. */
    static final class Scan {
        final byte[][] p;
        final int[][] f;
        final int[] q;
        int left;

        Scan(String... words) {
            p = new byte[words.length][];
            f = new int[words.length][];
            q = new int[words.length];
            left = words.length;
            for (int k = 0; k < words.length; k++) {
                byte[] w = words[k].getBytes(StandardCharsets.US_ASCII);
                int[] fk = new int[w.length];
                for (int i = 1, j = 0; i < w.length; i++) {
                    while (j > 0 && w[i] != w[j]) j = fk[j - 1];
                    if (w[i] == w[j]) j++;
                    fk[i] = j;
                }
                p[k] = w;
                f[k] = fk;
            }
        }

        void feed(byte[] b, int n) {
            if (left == 0) return;
            for (int k = 0; k < p.length; k++) {
                int j = q[k];
                if (j < 0) continue;
                byte[] w = p[k];
                int[] fk = f[k];
                for (int i = 0; i < n; i++) {
                    byte x = b[i];
                    while (j > 0 && x != w[j]) j = fk[j - 1];
                    if (x == w[j]) j++;
                    if (j == w.length) { j = -1; left--; break; }
                }
                q[k] = j;
            }
        }

        boolean all() { return left == 0; }
    }

    static int readFully(InputStream in, byte[] b) throws IOException {
        int n = 0, r;
        while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
        return n;
    }

    static byte[] meta(String k, String v) {
        byte[] kb = k.getBytes(StandardCharsets.UTF_8), vb = v.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(0x0a); varint(body, kb.length); body.write(kb, 0, kb.length);
        body.write(0x12); varint(body, vb.length); body.write(vb, 0, vb.length);
        ByteArrayOutputStream e = new ByteArrayOutputStream();
        e.write(0x72); varint(e, body.size());
        byte[] b = body.toByteArray(); e.write(b, 0, b.length);
        return e.toByteArray();
    }

    static void varint(ByteArrayOutputStream o, int n) {
        while ((n & ~0x7f) != 0) { o.write((n & 0x7f) | 0x80); n >>>= 7; }
        o.write(n);
    }

    static void copyAsset(AssetManager am, String name, File dst) throws IOException {
        dst.getParentFile().mkdirs();
        File tmp = new File(dst.getPath() + ".tmp");
        try (InputStream in = am.open(name); OutputStream os = new FileOutputStream(tmp)) { copy(in, os); }
        if (!tmp.renameTo(dst)) throw new IOException("Ko'chirib bo'lmadi: " + name);
    }

    static long copy(InputStream in, OutputStream os) throws IOException {
        byte[] buf = new byte[1 << 16];
        long n = 0;
        int r;
        while ((r = in.read(buf)) > 0) { os.write(buf, 0, r); n += r; }
        return n;
    }

    static String read(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            copy(in, b);
            return b.toString("UTF-8").trim();
        }
    }
}
