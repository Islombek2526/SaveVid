package uz.ovoz.app;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** O'z ovozingizdan model o'qitish uchun yozuvlar to'plami (dataset) yig'ish. */
final class RecordPage {
    static final int REC_SR = 44100;     // yozish chastotasi
    static final int OUT_SR = 22050;     // dataset chastotasi (Piper standarti)
    static final int REQ_MIC = 21;

    final MainActivity a;
    final List<String> sentences = new ArrayList<>();
    int idx;

    TextView progressLbl, sentenceLbl, numberLbl, statusLbl, totalLbl;
    ProgressBar progressBar, meter;
    Button recBtn, playBtn;
    CheckBox autoNext;

    volatile boolean recording;
    Thread recThread;
    MediaPlayer player;

    RecordPage(MainActivity a) {
        this.a = a;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(a.getAssets().open("gaplar.txt"), StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) if (!l.trim().isEmpty()) sentences.add(l.trim());
        } catch (IOException e) {
            sentences.add("Gaplar ro'yxatini o'qib bo'lmadi.");
        }
        idx = Math.min(a.prefs.getInt("rec_idx", 0), sentences.size() - 1);
    }

    File dir() {
        File d = new File(a.getFilesDir(), "dataset/wavs");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    String id(int i) { return String.format(Locale.US, "%04d", i + 1); }

    File wav(int i) { return new File(dir(), id(i) + ".wav"); }

    // ------------------------------------------------------------------ UI

    View build() {
        LinearLayout p = a.column();
        a.header(p, "Ovozingizni yozing", "O'z ovozingizda internetsiz ishlaydigan model uchun");

        LinearLayout top = a.card(p);
        progressLbl = a.bold(top, "");
        progressBar = a.progress(top, true);
        progressBar.setVisibility(View.VISIBLE);
        totalLbl = a.label(top, "", 13, MainActivity.MUTED);

        LinearLayout sc = a.card(p);
        numberLbl = a.label(sc, "", 13, MainActivity.MUTED);
        sentenceLbl = a.label(sc, "", 24, MainActivity.TEXT);
        sentenceLbl.setPadding(0, a.dp(10), 0, a.dp(14));
        sentenceLbl.setLineSpacing(0, 1.15f);
        meter = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        meter.setMax(100);
        sc.addView(meter, new LinearLayout.LayoutParams(-1, a.dp(10)));
        statusLbl = a.status(sc);

        recBtn = a.button(p, "🔴  Yozishni boshlash", true, v -> toggleRecord());
        recBtn.setLayoutParams(new LinearLayout.LayoutParams(-1, a.dp(64)));
        recBtn.setTextSize(19);

        LinearLayout r1 = a.row(p);
        a.rowButton(r1, "◀ Oldingi", v -> go(idx - 1));
        playBtn = a.rowButton(r1, "▶ Tinglash", v -> play());
        a.rowButton(r1, "Keyingi ▶", v -> go(idx + 1));
        LinearLayout r2 = a.row(p);
        a.rowButton(r2, "⏭ Yozilmagan gapga", v -> go(firstMissing()));
        a.rowButton(r2, "# Raqam bo'yicha", v -> askNumber());

        autoNext = new CheckBox(a);
        autoNext.setText("Yozuv yaxshi bo'lsa, keyingi gapga avtomatik o'tish");
        autoNext.setChecked(a.prefs.getBoolean("rec_auto", true));
        autoNext.setOnCheckedChangeListener((x, y) -> a.prefs.edit().putBoolean("rec_auto", y).apply());
        p.addView(autoNext);

        LinearLayout tips = a.card(p);
        a.bold(tips, "Yaxshi natija uchun");
        a.label(tips, "• Jim xonada yozing (televizor, konditsioner, ko'cha shovqini bo'lmasin).\n"
                + "• Telefonni og'izdan 15–20 sm uzoqlikda, har doim bir xil ushlang.\n"
                + "• Tabiiy, xotirjam ovozda, odatdagi tezlikda o'qing. Hamma yozuvlarda bir xil ohangda gapiring.\n"
                + "• Tugmani bosing, 0.5 soniya kutib o'qing, oxirida 0.5 soniya kutib to'xtating.\n"
                + "• Adashsangiz — shu gapni qayta yozing (eski yozuv almashtiriladi).\n"
                + "• Kuniga 20–30 daqiqadan bo'lib yozish mumkin, ilova qayerda to'xtaganingizni eslaydi.", 13, MainActivity.MUTED);

        LinearLayout ex = a.card(p);
        a.bold(ex, "Yozuvlarni yuborish");
        a.label(ex, "Kamida 500 ta gap (yaxshisi hammasi) yozilgach, yozuvlarni bitta ZIP fayl qilib saqlang va Google Drive'ga yuklang. Keyin model o'qitiladi.", 13, MainActivity.MUTED);
        a.button(ex, "📦 ZIP qilib saqlash (Download papkasiga)", false, v -> export(false));
        a.button(ex, "📤 ZIP ni ulashish (Drive, Telegram…)", false, v -> export(true));
        TextView del = a.label(ex, "🗑 Barcha yozuvlarni o'chirish", 13, MainActivity.DANGER);
        del.setPadding(0, a.dp(12), 0, a.dp(4));
        del.setOnClickListener(v -> new AlertDialog.Builder(a).setMessage("Barcha yozuvlar o'chirilsinmi? Buni qaytarib bo'lmaydi.")
                .setPositiveButton("O'chirish", (d, w) -> {
                    File[] fs = dir().listFiles();
                    if (fs != null) for (File f : fs) f.delete();
                    go(0);
                }).setNegativeButton("Bekor", null).show());

        show();
        return p;
    }

    void show() {
        int done = 0;
        long bytes = 0;
        for (int i = 0; i < sentences.size(); i++) {
            File f = wav(i);
            if (f.exists()) { done++; bytes += f.length() - 44; }
        }
        double min = bytes / 2.0 / OUT_SR / 60.0;
        progressLbl.setText("Yozildi: " + done + " / " + sentences.size() + " gap");
        progressBar.setProgress(done * 1000 / Math.max(1, sentences.size()));
        String goal = done >= 1000 ? "🎉 Hammasi yozildi!" : done >= 500 ? "✓ O'qitish uchun yetarli, ko'proq bo'lsa sifat oshadi" : "Maqsad: kamida 500 ta (~30 daqiqa)";
        totalLbl.setText(String.format(Locale.US, "Jami nutq: %.1f daqiqa  •  %s", min, goal));
        numberLbl.setText("Gap № " + (idx + 1) + (wav(idx).exists() ? "   ✓ yozilgan" : "   ○ yozilmagan"));
        numberLbl.setTextColor(wav(idx).exists() ? MainActivity.OK : MainActivity.MUTED);
        sentenceLbl.setText(sentences.get(idx));
        playBtn.setEnabled(wav(idx).exists());
        playBtn.setAlpha(wav(idx).exists() ? 1f : 0.4f);
    }

    void go(int i) {
        if (recording) return;
        stopPlay();
        idx = Math.max(0, Math.min(sentences.size() - 1, i));
        a.prefs.edit().putInt("rec_idx", idx).apply();
        statusLbl.setText("");
        show();
    }

    int firstMissing() {
        for (int i = 0; i < sentences.size(); i++) if (!wav(i).exists()) return i;
        return idx;
    }

    void askNumber() {
        EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setHint("1 – " + sentences.size());
        new AlertDialog.Builder(a).setTitle("Gap raqami").setView(e).setPositiveButton("O'tish", (d, w) -> {
            try { go(Integer.parseInt(e.getText().toString().trim()) - 1); } catch (Exception ignored) {}
        }).show();
    }

    // ------------------------------------------------------------------ Yozish

    void toggleRecord() {
        if (recording) { recording = false; return; }
        if (Build.VERSION.SDK_INT >= 23 && a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        stopPlay();
        start();
    }

    void start() {
        int min = AudioRecord.getMinBufferSize(REC_SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord rec;
        try {
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, REC_SR,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, REC_SR));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException();
        } catch (Exception e) {
            a.setStatus(statusLbl, "Mikrofonni ochib bo'lmadi", true);
            return;
        }
        recording = true;
        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        recBtn.setText("⏹  To'xtatish");
        recBtn.setBackground(a.round(MainActivity.DANGER, 12, 0));
        a.setStatus(statusLbl, "Yozilmoqda… gapni o'qing", false);
        final int target = idx;
        final String text = sentences.get(idx);
        recThread = new Thread(() -> {
            Codec.FloatList buf = new Codec.FloatList(REC_SR * 10);
            short[] chunk = new short[REC_SR / 20];
            long lastUi = 0;
            rec.startRecording();
            long t0 = System.currentTimeMillis();
            while (recording && System.currentTimeMillis() - t0 < 30000) {
                int n = rec.read(chunk, 0, chunk.length);
                if (n <= 0) continue;
                float pk = 0;
                for (int i = 0; i < n; i++) { float v = chunk[i] / 32768f; buf.add(v); pk = Math.max(pk, Math.abs(v)); }
                long now = System.currentTimeMillis();
                if (now - lastUi > 50) {
                    lastUi = now;
                    final int lvl = (int) Math.min(100, Math.max(0, (20 * Math.log10(Math.max(pk, 1e-4)) + 50) * 2));
                    final double sec = buf.n / (double) REC_SR;
                    a.ui.post(() -> { meter.setProgress(lvl); a.setStatus(statusLbl, String.format(Locale.US, "Yozilmoqda… %.1f s", sec), false); });
                }
            }
            recording = false;
            try { rec.stop(); } catch (Exception ignored) {}
            rec.release();
            float[] raw = buf.toArray();
            String verdict;
            boolean good;
            try {
                Check c = analyze(raw, text);
                good = c.ok;
                verdict = c.msg;
                if (c.save) save(raw, target);
            } catch (Exception e) {
                good = false;
                verdict = "Saqlab bo'lmadi: " + e.getMessage();
            }
            final boolean g = good;
            final String m = verdict;
            a.ui.post(() -> finish(target, g, m));
        });
        recThread.start();
    }

    void finish(int target, boolean good, String msg) {
        a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        recBtn.setText("🔴  Yozishni boshlash");
        recBtn.setBackground(a.round(MainActivity.ACCENT, 12, 0));
        meter.setProgress(0);
        show();
        a.setStatus(statusLbl, msg, !good);
        if (good) statusLbl.setTextColor(MainActivity.OK);
        if (good && autoNext.isChecked() && target == idx && idx + 1 < sentences.size()) {
            a.ui.postDelayed(() -> { if (!recording && idx == target) { go(idx + 1); a.setStatus(statusLbl, "✓ Oldingi gap saqlandi. Endi bu gapni o'qing.", false); statusLbl.setTextColor(MainActivity.OK); } }, 700);
        }
    }

    static final class Check { boolean ok, save; String msg; }

    /** Yozuv sifatini tekshirish. */
    Check analyze(float[] x, String text) {
        Check c = new Check();
        int win = REC_SR / 50;
        int nw = x.length / win;
        if (nw < 10) { c.msg = "Juda qisqa. Qayta yozing."; return c; }
        float[] r = new float[nw];
        for (int i = 0; i < nw; i++) r[i] = Pcm.rms(x, i * win, win);
        float[] sorted = r.clone();
        java.util.Arrays.sort(sorted);
        float noise = sorted[nw / 10];
        float speechLvl = sorted[(int) (nw * 0.9)];
        float pk = 0;
        int clip = 0;
        for (float v : x) { float av = Math.abs(v); pk = Math.max(pk, av); if (av > 0.985f) clip++; }
        // nutq qismi uzunligi
        float thr = Math.max(noise * 3, 0.01f);
        int first = -1, last = -1;
        for (int i = 0; i < nw; i++) if (r[i] > thr) { if (first < 0) first = i; last = i; }
        double speechSec = first < 0 ? 0 : (last - first + 1) * win / (double) REC_SR;
        double cps = text.length() / Math.max(0.1, speechSec);
        c.save = true;
        if (speechLvl < 0.02f || pk < 0.06f) { c.save = false; c.msg = "Ovoz eshitilmadi yoki juda past. Telefonni yaqinroq tuting va qayta yozing."; return c; }
        if (clip > 40) { c.msg = "Ovoz juda baland (xirillagan). Telefonni biroz uzoqroq tuting va qayta yozing."; return c; }
        if (noise > 0.03f || speechLvl / Math.max(noise, 1e-4f) < 6) { c.msg = "Atrofda shovqin ko'p. Saqlandi, lekin jimroq joyda qayta yozish yaxshi."; return c; }
        if (cps > 24) { c.msg = "Juda tez o'qidingiz yoki gap to'liq o'qilmadi. Qayta yozing."; return c; }
        if (cps < 6) { c.msg = "Juda sekin yoki pauza ko'p. Saqlandi — kerak bo'lsa qayta yozing."; return c; }
        if (first * win < REC_SR * 0.15) { c.ok = true; c.msg = "Saqlandi. Maslahat: tugmani bosgach yarim soniya kutib boshlang."; return c; }
        c.ok = true;
        c.msg = String.format(Locale.US, "✓ Yaxshi! Saqlandi (%.1f s).", speechSec);
        return c;
    }

    void save(float[] raw, int i) throws IOException {
        // jimlikni kesish (200 ms qoldirib), tovush darajasini tenglash, 22050 Hz ga o'tkazish
        float[] x = raw;
        int skip = Math.min(x.length / 4, REC_SR / 10); // tugma bosilish ovozini olib tashlash
        x = java.util.Arrays.copyOfRange(x, skip, x.length - Math.min(x.length / 4, REC_SR / 20));
        x = highpass(x);
        x = trim(x);
        Pcm.normalizePeak(x, 0.89f);
        float[] y = Pcm.resample(x, REC_SR, OUT_SR);
        int fade = OUT_SR / 100;
        for (int k = 0; k < Math.min(fade, y.length); k++) { y[k] *= k / (float) fade; y[y.length - 1 - k] *= k / (float) fade; }
        Pcm.writeWav(wav(i), y, OUT_SR);
    }

    /** 70 Hz dan pastni kesish (shamol, stol tebranishi). */
    static float[] highpass(float[] x) {
        float rc = 1f / (2f * (float) Math.PI * 70f), dt = 1f / REC_SR, al = rc / (rc + dt);
        float[] y = new float[x.length];
        float py = 0, px = 0;
        for (int i = 0; i < x.length; i++) { py = al * (py + x[i] - px); px = x[i]; y[i] = py; }
        return y;
    }

    static float[] trim(float[] x) {
        int win = REC_SR / 100;
        int nw = x.length / win;
        if (nw < 5) return x;
        float[] r = new float[nw];
        for (int i = 0; i < nw; i++) r[i] = Pcm.rms(x, i * win, win);
        float[] s = r.clone();
        java.util.Arrays.sort(s);
        float thr = Math.max(s[nw / 10] * 3, 0.008f);
        int first = -1, last = -1;
        for (int i = 0; i < nw; i++) if (r[i] > thr) { if (first < 0) first = i; last = i; }
        if (first < 0) return x;
        int m = REC_SR / 5; // 200 ms
        int a0 = Math.max(0, first * win - m), b0 = Math.min(x.length, (last + 1) * win + m);
        return java.util.Arrays.copyOfRange(x, a0, b0);
    }

    // ------------------------------------------------------------------ Tinglash

    void play() {
        if (player != null) { stopPlay(); return; }
        File f = wav(idx);
        if (!f.exists()) return;
        try {
            player = new MediaPlayer();
            player.setDataSource(f.getAbsolutePath());
            player.setOnCompletionListener(m -> stopPlay());
            player.prepare();
            player.start();
            playBtn.setText("⏹ To'xtatish");
        } catch (Exception e) {
            stopPlay();
        }
    }

    void stopPlay() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            player.release();
            player = null;
        }
        if (playBtn != null) playBtn.setText("▶ Tinglash");
    }

    void onHide() {
        recording = false;
        stopPlay();
    }

    // ------------------------------------------------------------------ Eksport

    void export(boolean share) {
        if (recording) return;
        if (!share && a.needLegacyPermission()) return;
        int count = 0;
        for (int i = 0; i < sentences.size(); i++) if (wav(i).exists()) count++;
        if (count == 0) { a.toast("Hali hech narsa yozilmagan"); return; }
        final int total = count;
        a.setStatus(statusLbl, "ZIP tayyorlanmoqda…", false);
        a.bg.execute(() -> {
            try {
                File zip = Store.cache(a, "ovozim_dataset.zip");
                try (ZipOutputStream z = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(zip)))) {
                    StringBuilder meta = new StringBuilder();
                    byte[] b = new byte[65536];
                    int done = 0;
                    for (int i = 0; i < sentences.size(); i++) {
                        File f = wav(i);
                        if (!f.exists()) continue;
                        meta.append(id(i)).append('|').append(sentences.get(i)).append('\n');
                        z.putNextEntry(new ZipEntry("ovozim/wavs/" + f.getName()));
                        try (InputStream in = new FileInputStream(f)) { int n; while ((n = in.read(b)) > 0) z.write(b, 0, n); }
                        z.closeEntry();
                        done++;
                        final int d = done;
                        if (d % 20 == 0) a.ui.post(() -> a.setStatus(statusLbl, "ZIP tayyorlanmoqda… " + d + "/" + total, false));
                    }
                    z.putNextEntry(new ZipEntry("ovozim/metadata.csv"));
                    z.write(meta.toString().getBytes(StandardCharsets.UTF_8));
                    z.closeEntry();
                    z.putNextEntry(new ZipEntry("ovozim/README.txt"));
                    z.write(("O'zbek Ovoz — shaxsiy ovoz to'plami\nGaplar: " + total + "\nFormat: WAV 22050 Hz, 16-bit, mono\n"
                            + "metadata.csv: fayl_nomi|matn (LJSpeech formati)\n").getBytes(StandardCharsets.UTF_8));
                    z.closeEntry();
                }
                if (share) {
                    a.ui.post(() -> { a.setStatus(statusLbl, "Tayyor: " + total + " ta gap", false); a.shareFile(zip, "application/zip"); });
                } else {
                    String path = Store.saveToPublic(a, zip, "ovozim_dataset.zip", "application/zip", false);
                    a.ui.post(() -> a.setStatus(statusLbl, "✓ Saqlandi: " + path + " (" + total + " ta gap, "
                            + (zip.length() / 1048576) + " MB). Endi uni Google Drive'ga yuklang.", false));
                }
            } catch (Throwable e) {
                a.ui.post(() -> a.setStatus(statusLbl, "Xato: " + MainActivity.err(e), true));
            }
        });
    }
}
