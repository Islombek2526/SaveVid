package uz.ovoz.app;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** "Avto video": mavzudan tayyor YouTube videogacha — 7 qadamda (ssenariy, ovoz, rasm, montaj, subtitr, musiqa). */
final class AutoPage {
    static final int REQ_SCENE_IMG = 31, REQ_MUSIC = 32;
    static final int FPS = 25;
    static final int MUSIC_NONE = 0, MUSIC_AI = 1, MUSIC_FILE = 2;

    final MainActivity a;
    final ExecutorService ex = Executors.newSingleThreadExecutor();
    Scenario.Project proj = new Scenario.Project();
    volatile boolean busy;
    int pickScene = -1;
    File lastVideo;

    Spinner formatSp, aspectSp, langSp, imgSp, musicSp;
    EditText topicIn, chatIn;
    LinearLayout ideasRow, scenesBox, resultBox;
    SeekBar countSb, musicVol;
    CheckBox subsCb;
    TextView voiceLbl, scriptStatus, imgStatus, status, chatLog, musicLbl;
    Button scriptBtn;
    ProgressBar progress;
    VideoView videoView;

    AutoPage(MainActivity a) { this.a = a; }

    File dir() {
        File d = new File(a.getFilesDir(), "auto");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    Ai ai() { return new Ai(a.prefs.getString("gkey", "")); }

    // ================================================================== UI

    View build() {
        LinearLayout p = a.column();
        a.header(p, "Avto video", "Mavzu bering — ssenariy, ovoz, rasmlar, montaj, subtitr va musiqani ilova o'zi tayyorlaydi");

        // 1. Yo'nalish
        LinearLayout c1 = a.card(p);
        a.bold(c1, "1. Yo'nalish");
        formatSp = a.spinner(c1, Arrays.asList(Scenario.FORMATS));
        LinearLayout r = a.row(c1);
        aspectSp = new Spinner(a);
        aspectSp.setAdapter(adapter(Arrays.asList("📱 Shorts / Reels (9:16)", "🖥 YouTube (16:9)")));
        r.addView(aspectSp, new LinearLayout.LayoutParams(0, a.dp(48), 1));
        langSp = new Spinner(a);
        langSp.setAdapter(adapter(Arrays.asList(Scenario.LANGS)));
        r.addView(langSp, new LinearLayout.LayoutParams(0, a.dp(48), 1));

        // 2. Mavzu
        LinearLayout c2 = a.card(p);
        a.bold(c2, "2. Mavzu");
        topicIn = new EditText(a);
        topicIn.setHint("Masalan: Qadimiy Samarqand haqida qiziqarli hikoya");
        topicIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        c2.addView(topicIn, new LinearLayout.LayoutParams(-1, -2));
        ideasRow = a.chips(c2);
        a.button(c2, "💡 AI mavzu taklif qilsin", false, v -> suggestTopics());
        countSb = a.slider(c2, "Sahnalar soni", 13, 4, x -> String.valueOf(x + 3), null, null);

        // 3. Ssenariy
        LinearLayout c3 = a.card(p);
        a.bold(c3, "3. Ssenariy");
        a.label(c3, "AI ssenariy yozadi — har bir sahna matnini o'zingiz tahrirlashingiz mumkin.", 13, MainActivity.MUTED);
        scriptBtn = a.button(c3, "✍️ Ssenariy yozish", true, v -> writeScript());
        scriptStatus = a.status(c3);
        scenesBox = new LinearLayout(a);
        scenesBox.setOrientation(LinearLayout.VERTICAL);
        c3.addView(scenesBox);
        a.button(c3, "➕ Sahna qo'shish", false, v -> addScene());

        // 4. Ovoz
        LinearLayout c4 = a.card(p);
        a.bold(c4, "4. Ovoz");
        voiceLbl = a.label(c4, "", 13, MainActivity.TEXT);
        a.label(c4, "Ovoz manbai va ovozni “🎙 Ovoz” bo'limida tanlang. ElevenLabs'da so'zlar vaqti aniq olinadi (subtitr bilan mos tushadi).", 12, MainActivity.MUTED);

        // 5. Rasmlar
        LinearLayout c5 = a.card(p);
        a.bold(c5, "5. Rasmlar");
        imgSp = a.spinner(c5, Arrays.asList("🆓 Bepul AI (Pollinations, kalitsiz)", "✨ Google Gemini (Sozlamadagi kalit bilan)"));
        imgSp.setSelection(a.prefs.getInt("auto_img", 0));
        imgSp.setOnItemSelectedListener(new SimpleSel(pos -> a.prefs.edit().putInt("auto_img", pos).apply()));
        a.button(c5, "🖼 Yetishmagan rasmlarni yaratish", false, v -> run("images"));
        imgStatus = a.label(c5, "Har bir sahnadagi 🔄 tugmasi rasmni qayta chizadi, 🖼 — galereyadan o'z rasmingizni qo'yadi.", 12, MainActivity.MUTED);

        // 6. Montaj + subtitr
        LinearLayout c6 = a.card(p);
        a.bold(c6, "6. Montaj, subtitr va musiqa");
        subsCb = new CheckBox(a);
        subsCb.setText("Subtitr (aytilayotgan so'z yashil rangda ajratiladi)");
        subsCb.setChecked(true);
        c6.addView(subsCb);
        musicSp = a.spinner(c6, Arrays.asList("🔇 Musiqasiz", "🎵 AI musiqa (ElevenLabs Music)", "📁 O'z musiqa faylim"));
        musicSp.setSelection(a.prefs.getInt("auto_music", 0));
        musicSp.setOnItemSelectedListener(new SimpleSel(pos -> {
            a.prefs.edit().putInt("auto_music", pos).apply();
            if (pos == MUSIC_FILE && !musicFile().exists()) pickMusic();
            updateMusicLbl();
        }));
        musicLbl = a.label(c6, "", 12, MainActivity.MUTED);
        musicVol = a.slider(c6, "Musiqa balandligi", 100, a.prefs.getInt("auto_mvol", 18), x -> x + "%", null,
                () -> a.prefs.edit().putInt("auto_mvol", musicVol.getProgress()).apply());

        // 7. Tayyor video
        LinearLayout c7 = a.card(p);
        a.bold(c7, "7. Tayyor video");
        a.button(c7, "🎬 Videoni yaratish", true, v -> run("all"));
        progress = a.progress(c7, true);
        status = a.status(c7);
        resultBox = new LinearLayout(a);
        resultBox.setOrientation(LinearLayout.VERTICAL);
        resultBox.setVisibility(View.GONE);
        c7.addView(resultBox);
        videoView = new VideoView(a);
        resultBox.addView(videoView, new LinearLayout.LayoutParams(-1, a.dp(380)));
        MediaController mc = new MediaController(a);
        mc.setAnchorView(videoView);
        videoView.setMediaController(mc);
        LinearLayout rr = a.row(resultBox);
        a.rowButton(rr, "💾 Galereyaga", v -> saveVideo());
        a.rowButton(rr, "📤 Ulashish", v -> { if (lastVideo != null) a.shareFile(lastVideo, "video/mp4"); });

        // Chat-bot
        LinearLayout c8 = a.card(p);
        a.bold(c8, "🤖 Chat-bot bilan tahrirlash");
        a.label(c8, "Masalan: “3-sahnadagi rasmni almashtir, kechki manzara bo'lsin” yoki “2-sahna matnini qisqartir”. Faqat o'zgargan qism qayta tayyorlanadi.", 12, MainActivity.MUTED);
        chatIn = new EditText(a);
        chatIn.setHint("Nimani o'zgartiray?");
        c8.addView(chatIn, new LinearLayout.LayoutParams(-1, -2));
        a.button(c8, "Yuborish", false, v -> chat());
        chatLog = a.label(c8, "", 13, MainActivity.TEXT);

        LinearLayout c9 = a.card(p);
        a.button(c9, "🗑 Yangi loyiha boshlash", false, v -> new android.app.AlertDialog.Builder(a)
                .setMessage("Joriy loyiha (sahnalar, rasmlar, ovozlar) o'chirilsinmi?")
                .setPositiveButton("Ha", (x, y) -> newProject()).setNegativeButton("Yo'q", null).show());

        formatSp.setSelection(a.prefs.getInt("auto_fmt", 2));
        formatSp.setOnItemSelectedListener(new SimpleSel(pos -> { a.prefs.edit().putInt("auto_fmt", pos).apply(); updateIdeas(); }));
        load();
        updateIdeas();
        updateMusicLbl();
        return p;
    }

    ArrayAdapter<String> adapter(List<String> items) {
        ArrayAdapter<String> ad = new ArrayAdapter<>(a, android.R.layout.simple_spinner_item, items);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return ad;
    }

    static final class SimpleSel implements AdapterView.OnItemSelectedListener {
        interface F { void on(int pos); }
        final F f;
        boolean first = true;
        SimpleSel(F f) { this.f = f; }
        public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
            if (first) { first = false; return; }   // boshlang'ich tanlov
            f.on(pos);
        }
        public void onNothingSelected(AdapterView<?> p) {}
    }

    void onShow() {
        String src = a.offline() ? "📴 Mening ovozim (internetsiz)"
                : "☁ ElevenLabs — " + (a.selectedVoice() == null ? "ovoz tanlanmagan" : a.selectedVoice().name);
        voiceLbl.setText("Ovoz: " + src);
    }

    void onHide() { if (videoView != null) videoView.pause(); }

    int format() { return formatSp.getSelectedItemPosition(); }

    void updateIdeas() {
        ideasRow.removeAllViews();
        int f = format();
        for (String t : Scenario.TOPIC_IDEAS[f]) a.chip(ideasRow, t, v -> topicIn.setText(t));
        scriptBtn.setText(f == Scenario.QUIZ_FLAG ? "🎲 Savollarni tuzish (internetsiz)" : "✍️ Ssenariy yozish (AI)");
    }

    void updateMusicLbl() {
        int m = musicSp.getSelectedItemPosition();
        musicLbl.setText(m == MUSIC_AI ? "Musiqa formatga mos ravishda yaratiladi (ElevenLabs pullik tarifi kerak bo'lishi mumkin)."
                : m == MUSIC_FILE ? (musicFile().exists() ? "✓ Musiqa fayli tanlangan. Almashtirish uchun qayta tanlang." : "Musiqa fayli tanlanmagan")
                : "");
    }

    // ================================================================== Sahnalar ro'yxati

    void renderScenes() {
        scenesBox.removeAllViews();
        for (int i = 0; i < proj.scenes.size(); i++) scenesBox.addView(sceneView(i));
        if (!proj.scenes.isEmpty())
            setStatus(scriptStatus, "“" + proj.title + "” — " + proj.scenes.size() + " ta sahna", false);
    }

    View sceneView(int i) {
        Scenario.Scene s = proj.scenes.get(i);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(a.round(MainActivity.BG, 12, MainActivity.LINE));
        box.setPadding(a.dp(10), a.dp(8), a.dp(10), a.dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = a.dp(8);
        box.setLayoutParams(lp);
        LinearLayout top = a.row(box);
        top.setGravity(Gravity.TOP);
        ImageView img = new ImageView(a);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackground(a.round(0xFFCBD5E1, 8, 0));
        top.addView(img, new LinearLayout.LayoutParams(a.dp(72), a.dp(proj.vertical ? 110 : 56)));
        File f = s.imageFile.isEmpty() ? null : new File(dir(), s.imageFile);
        if (f != null && f.exists()) {
            Bitmap b = Slides.decode(f, 256);
            if (b != null) img.setImageBitmap(b);
        }
        if (proj.format == Scenario.QUIZ_FLAG) {
            img.setVisibility(View.GONE);
            TextView fl = new TextView(a);
            fl.setText(s.emoji);
            fl.setTextSize(40);
            top.addView(fl);
        }
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(a.dp(10), 0, 0, 0);
        top.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        a.label(col, (i + 1) + "-sahna" + (proj.format == Scenario.COMPARE ? "  •  " + s.label + " — " + Slides.fmtM(s.sizeM) : ""), 12, MainActivity.MUTED);
        if (Scenario.isQuiz(proj.format)) {
            StringBuilder sb = new StringBuilder();
            if (!s.text.isEmpty()) sb.append(s.text).append("\n");
            sb.append("❓ ").append(s.question);
            for (int k = 0; k < s.options.size(); k++)
                sb.append("\n").append("ABCD".charAt(Math.min(k, 3))).append(") ").append(s.options.get(k)).append(k == s.answer ? "  ✅" : "");
            a.label(col, sb.toString(), 14, MainActivity.TEXT);
        } else {
            EditText et = new EditText(a);
            et.setText(s.text);
            et.setTextSize(14);
            et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            et.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence c, int x, int y, int z) {}
                public void onTextChanged(CharSequence c, int x, int y, int z) {}
                public void afterTextChanged(Editable e) {
                    String t = e.toString().trim();
                    if (!t.equals(s.text)) { s.text = t; s.voiceFile = ""; save(); }
                }
            });
            col.addView(et, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout btns = a.row(box);
        if (Scenario.needsImages(proj.format)) {
            a.rowButton(btns, "🔄 Rasm", v -> {
                if (busy) { a.toast("Kuting — ish bajarilmoqda"); return; }
                s.imageFile = "";
                save();
                run("images");
            });
            a.rowButton(btns, "🖼 Galereya", v -> pickImage(i));
        }
        a.rowButton(btns, "🗑", v -> {
            if (busy) return;
            proj.scenes.remove(i);
            proj.count = proj.scenes.size();
            save();
            renderScenes();
        });
        return box;
    }

    void addScene() {
        if (busy) return;
        if (Scenario.isQuiz(proj.format) && !proj.scenes.isEmpty()) { a.toast("Viktorinaga sahna qo'shish uchun ssenariyni qayta yozing"); return; }
        Scenario.Scene s = new Scenario.Scene();
        s.text = "";
        s.image = topicIn.getText().toString().trim() + Scenario.style(proj.format);
        proj.scenes.add(s);
        save();
        renderScenes();
    }

    // ================================================================== Mavzu va ssenariy

    void suggestTopics() {
        if (busy) return;
        int f = format(), lang = langSp.getSelectedItemPosition();
        busy = true;
        setStatus(scriptStatus, "AI mavzular o'ylamoqda…", false);
        Ai ai = ai();
        ex.execute(() -> {
            try {
                List<String> t = Scenario.parseTopics(ai.text(Scenario.topicPrompt(f, lang), true));
                if (t.isEmpty()) throw new IOException("AI mavzu qaytarmadi");
                a.ui.post(() -> {
                    ideasRow.removeAllViews();
                    for (String x : t) a.chip(ideasRow, x, v -> topicIn.setText(x));
                    setStatus(scriptStatus, "Mavzulardan birini tanlang ↑", false);
                });
            } catch (Throwable e) {
                a.ui.post(() -> setStatus(scriptStatus, MainActivity.err(e), true));
            } finally { busy = false; }
        });
    }

    void writeScript() {
        if (busy) { a.toast("Kuting — ish bajarilmoqda"); return; }
        int f = format(), lang = langSp.getSelectedItemPosition(), n = countSb.getProgress() + 3;
        boolean vert = aspectSp.getSelectedItemPosition() == 0;
        String topic = topicIn.getText().toString().trim();
        if (f == Scenario.QUIZ_FLAG) {
            clearFiles();
            proj = Scenario.flagQuiz(n, System.nanoTime());
            proj.vertical = vert;
            proj.lang = lang;
            save();
            renderScenes();
            return;
        }
        if (topic.isEmpty()) { setStatus(scriptStatus, "Avval mavzuni yozing yoki tanlang", true); return; }
        busy = true;
        scriptBtn.setEnabled(false);
        setStatus(scriptStatus, "AI ssenariy yozmoqda… (10–40 soniya)", false);
        Ai ai = ai();
        ex.execute(() -> {
            try {
                String raw = ai.text(Scenario.scriptPrompt(f, topic, n, lang), true);
                Scenario.Project np = Scenario.parseScript(f, topic, lang, raw);
                np.vertical = vert;
                a.ui.post(() -> {
                    clearFiles();
                    proj = np;
                    save();
                    renderScenes();
                    lastVideo = null;
                    resultBox.setVisibility(View.GONE);
                });
            } catch (Throwable e) {
                a.ui.post(() -> setStatus(scriptStatus, MainActivity.err(e), true));
            } finally {
                busy = false;
                a.ui.post(() -> scriptBtn.setEnabled(true));
            }
        });
    }

    // ================================================================== Ishlab chiqarish

    /** UI'dan olinadigan sozlamalar (fon oqimida UI'ga tegmaslik uchun). */
    static final class Cfg {
        boolean offline; float localSpeed;
        String key, voiceId, voiceName; Eleven.Model model; Eleven.Settings settings;
        int imgSource, music; float musicVol; boolean subs;
    }

    Cfg cfg() {
        Cfg c = new Cfg();
        c.offline = a.offline();
        c.localSpeed = 0.7f + a.sbLocalSpeed.getProgress() / 100f;
        c.key = a.key();
        Eleven.Voice v = a.selectedVoice();
        c.voiceId = v == null ? null : v.id;
        c.voiceName = v == null ? "" : v.name;
        c.model = Eleven.MODELS[Math.max(0, a.modelSp.getSelectedItemPosition())];
        c.settings = a.voiceSettings();
        c.imgSource = imgSp.getSelectedItemPosition();
        c.music = musicSp.getSelectedItemPosition();
        c.musicVol = musicVol.getProgress() / 100f;
        c.subs = subsCb.isChecked();
        return c;
    }

    void run(String what) {
        if (busy) { a.toast("Kuting — ish bajarilmoqda"); return; }
        if (proj.scenes.isEmpty()) { setStatus(status, "Avval ssenariy yozing (3-qadam)", true); return; }
        Cfg c = cfg();
        if (what.equals("all") && !c.offline) {
            if (c.key.isEmpty()) { a.toast("ElevenLabs API kalitini kiriting yoki internetsiz ovozni tanlang"); a.showTab(MainActivity.TAB_SETTINGS); return; }
            if (c.voiceId == null) { setStatus(status, "“🎙 Ovoz” bo'limida ovoz tanlanmagan", true); return; }
        }
        if (what.equals("all") && c.music == MUSIC_FILE && !musicFile().exists()) { pickMusic(); return; }
        busy = true;
        progress.setVisibility(View.VISIBLE);
        progress.setIndeterminate(true);
        a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        proj.subtitles = c.subs;
        ex.execute(() -> {
            try {
                makeImages(c);
                if (what.equals("all")) {
                    makeVoices(c);
                    File out = render(c);
                    a.ui.post(() -> showResult(out));
                } else {
                    a.ui.post(() -> setStatus(status, "Rasmlar tayyor", false));
                }
            } catch (Throwable e) {
                a.ui.post(() -> setStatus(status, MainActivity.err(e), true));
            } finally {
                save();
                busy = false;
                a.ui.post(() -> {
                    progress.setVisibility(View.GONE);
                    renderScenes();
                    a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                });
            }
        });
    }

    void step(String msg, int done, int total) {
        a.ui.post(() -> {
            setStatus(status, msg, false);
            if (total > 0) { progress.setIndeterminate(false); progress.setProgress(done * 1000 / total); }
            else progress.setIndeterminate(true);
        });
    }

    int[] imageSize() {
        if (proj.format == Scenario.COMPARE) return new int[]{768, 768};
        if (proj.format == Scenario.QUIZ_DETECTIVE) return proj.vertical ? new int[]{960, 720} : new int[]{960, 1080};
        return proj.vertical ? new int[]{720, 1280} : new int[]{1280, 720};
    }

    void makeImages(Cfg c) throws IOException {
        if (!Scenario.needsImages(proj.format)) return;
        Ai ai = ai();
        int[] sz = imageSize();
        List<String> failed = new ArrayList<>();
        int n = proj.scenes.size();
        for (int i = 0; i < n; i++) {
            Scenario.Scene s = proj.scenes.get(i);
            if (!s.imageFile.isEmpty() && new File(dir(), s.imageFile).exists()) continue;
            step("🖼 Rasm chizilmoqda: " + (i + 1) + "/" + n, i, n);
            String prompt = s.image.isEmpty() ? (s.text + Scenario.style(proj.format)) : s.image;
            try {
                byte[] b = ai.image(c.imgSource, prompt, sz[0], sz[1], System.nanoTime() + i);
                String name = "img_" + i + "_" + System.currentTimeMillis() + ".jpg";
                Eleven.save(b, new File(dir(), name));
                s.imageFile = name;
                save();
            } catch (IOException e) {
                failed.add((i + 1) + ": " + MainActivity.err(e));
            }
        }
        if (!failed.isEmpty()) {
            String m = "Ba'zi rasmlar chizilmadi (rangli fon qo'yiladi):\n" + String.join("\n", failed);
            a.ui.post(() -> imgStatus.setText(m));
        }
    }

    void makeVoices(Cfg c) throws Exception {
        int n = proj.scenes.size();
        Eleven api = c.offline ? null : new Eleven(c.key);
        for (int i = 0; i < n; i++) {
            Scenario.Scene s = proj.scenes.get(i);
            step("🎙 Ovoz yaratilmoqda: " + (i + 1) + "/" + n, i, n);
            if (s.voiceFile.isEmpty() || !new File(dir(), s.voiceFile).exists()) {
                String txt = Scenario.narration(proj, s);
                float[] pcm = speak(c, api, txt, s, true);
                String name = "voice_" + i + "_" + System.currentTimeMillis() + ".wav";
                Pcm.writeWav(new File(dir(), name), pcm);
                s.voiceFile = name;
                s.voiceSec = Pcm.seconds(pcm);
                save();
            }
            if (Scenario.isQuiz(proj.format) && (s.answerFile.isEmpty() || !new File(dir(), s.answerFile).exists())) {
                String txt = Scenario.answerNarration(proj, s);
                if (!txt.isEmpty()) {
                    float[] pcm = speak(c, api, txt, null, false);
                    String name = "ans_" + i + "_" + System.currentTimeMillis() + ".wav";
                    Pcm.writeWav(new File(dir(), name), pcm);
                    s.answerFile = name;
                    s.answerSec = Pcm.seconds(pcm);
                    save();
                }
            }
        }
    }

    /** Matnni ovozga aylantiradi; s berilsa, subtitr uchun so'zlar vaqtini ham to'ldiradi. */
    float[] speak(Cfg c, Eleven api, String text, Scenario.Scene s, boolean words) throws Exception {
        if (text.trim().isEmpty()) return Pcm.silence(0.5);
        String send = proj.lang == 0 ? UzText.prepare(text) : text;
        float[] pcm;
        if (c.offline) {
            pcm = Pcm.trimSilence(Local.tts(a, text, c.localSpeed, null), -45, 60);
            if (s != null && words) Scenario.estimateWords(s, text, Pcm.seconds(pcm));
            return pcm;
        }
        try {
            Eleven.Timed t = api.ttsTimed(c.voiceId, c.model, send, c.settings);
            pcm = t.pcm;
            if (s != null && words) {
                if (t.chars != null && send.equals(text)) Scenario.wordsFromChars(s, t.chars, t.starts);
                else Scenario.estimateWords(s, text, Pcm.seconds(Pcm.trimSilence(pcm, -45, 0)));
            }
        } catch (Eleven.ApiException e) {
            if (e.code == 401 || e.code == 402 || e.getMessage().contains("Limit")) throw e;
            pcm = Pcm.trimSilence(api.tts(c.voiceId, c.model, send, c.settings, null), -45, 60);
            if (s != null && words) Scenario.estimateWords(s, text, Pcm.seconds(pcm));
        }
        return pcm;
    }

    File musicFile() { return new File(dir(), "music_user.bin"); }

    File render(Cfg c) throws Exception {
        int W = proj.vertical ? 720 : 1280, H = proj.vertical ? 1280 : 720;
        step("🎚 Ovoz yig'ilmoqda…", 0, 0);
        double[] st = Scenario.starts(proj);
        double dur = st[st.length - 1];
        int total = (int) Math.ceil(dur * Pcm.SR) + Pcm.SR / 2;
        float[] voice = new float[total];
        float[] sfx = new float[total];
        for (int i = 0; i < proj.scenes.size(); i++) {
            Scenario.Scene s = proj.scenes.get(i);
            Scenario.Phase ph = Scenario.phase(proj, s);
            mixInto(voice, Pcm.readWav(new File(dir(), s.voiceFile)), st[i] + ph.voiceStart, 1f);
            if (Scenario.isQuiz(proj.format)) {
                for (double tt = ph.timerStart; tt < ph.timerEnd - 0.05; tt += 1.0) mixInto(sfx, tick(), st[i] + tt, 0.35f);
                mixInto(sfx, ding(), st[i] + ph.timerEnd, 0.4f);
                if (!s.answerFile.isEmpty()) mixInto(voice, Pcm.readWav(new File(dir(), s.answerFile)), st[i] + ph.answerStart, 1f);
            }
        }
        float[] mix = voice.clone();
        for (int k = 0; k < total; k++) mix[k] += sfx[k];
        float[] music = loadMusic(c, dur);
        if (music != null) {
            float[] m = Pcm.loop(music, total);
            Pcm.gain(m, c.musicVol);
            Pcm.duck(m, voice, 0.45f);
            Pcm.fadeIn(m, 800);
            Pcm.fadeOut(m, 1500);
            for (int k = 0; k < total; k++) mix[k] += m[k];
        }
        Pcm.softLimit(mix);
        step("🎚 Ovoz kodlanmoqda…", 0, 0);
        Codec.Encoded enc = Codec.encodeAac(mix, null);

        String name = "video_" + System.currentTimeMillis() + ".mp4";
        File out = new File(dir(), name);
        Slides sl = new Slides(proj, dir(), W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        int frames = (int) Math.ceil(dur * FPS);
        try (SlideEncoder se = new SlideEncoder(out, W, H, FPS, enc)) {
            for (int f = 0; f < frames; f++) {
                if (f % 10 == 0) step("🎬 Montaj: " + (f * 100 / frames) + "%", f, frames);
                sl.draw(cv, f / (double) FPS);
                se.frame(bmp);
            }
            se.finish();
        } catch (Throwable e) {
            out.delete();
            throw e;
        } finally {
            sl.release();
            bmp.recycle();
        }
        // eski videolarni tozalash
        File[] old = dir().listFiles((d, n) -> n.startsWith("video_") && n.endsWith(".mp4") && !n.equals(name));
        if (old != null) for (File o : old) o.delete();
        proj.version++;
        return out;
    }

    float[] loadMusic(Cfg c, double dur) throws Exception {
        if (c.music == MUSIC_NONE) return null;
        File f;
        if (c.music == MUSIC_FILE) {
            f = musicFile();
            if (!f.exists()) return null;
        } else {
            f = new File(dir(), "music_ai_" + proj.format + ".mp3");
            if (!f.exists()) {
                if (c.key.isEmpty()) throw new IOException("AI musiqa uchun ElevenLabs API kaliti kerak");
                step("🎵 Musiqa yaratilmoqda…", 0, 0);
                int sec = (int) Math.min(120, Math.max(15, Math.ceil(dur)));
                try {
                    Eleven.save(new Eleven(c.key).music(Scenario.musicPrompt(proj.format), sec, true), f);
                } catch (Eleven.ApiException e) {
                    // Musiqa ishlamasa ham video yaratilsin
                    a.ui.post(() -> musicLbl.setText("⚠ Musiqa yaratilmadi: " + e.getMessage() + "\nVideo musiqasiz tayyorlandi."));
                    return null;
                }
            }
        }
        float[] m = Codec.decodeAudio(a, Uri.fromFile(f), null);
        return m == null || m.length == 0 ? null : m;
    }

    static void mixInto(float[] dst, float[] src, double atSec, float g) {
        int off = (int) Math.round(atSec * Pcm.SR);
        for (int k = 0; k < src.length && off + k < dst.length; k++) if (off + k >= 0) dst[off + k] += src[k] * g;
    }

    static float[] tick() {
        int n = Pcm.SR / 25;
        float[] x = new float[n];
        for (int k = 0; k < n; k++) x[k] = (float) (Math.sin(2 * Math.PI * 1800 * k / Pcm.SR) * Math.exp(-k / (Pcm.SR * 0.008)));
        return x;
    }

    static float[] ding() {
        int n = (int) (Pcm.SR * 0.6);
        float[] x = new float[n];
        for (int k = 0; k < n; k++) {
            double t = k / (double) Pcm.SR;
            double f = t < 0.12 ? 880 : 1320;
            x[k] = (float) (Math.sin(2 * Math.PI * f * t) * Math.exp(-(t < 0.12 ? t : t - 0.12) * 6) * 0.8);
        }
        return x;
    }

    void showResult(File out) {
        lastVideo = out;
        resultBox.setVisibility(View.VISIBLE);
        videoView.setVideoURI(Uri.fromFile(out));
        videoView.start();
        double sec = Scenario.starts(proj)[proj.scenes.size()];
        setStatus(status, "✅ Video tayyor: " + Pcm.fmtTime(sec) + ", " + (out.length() / 1024 / 1024 + 1) + " MB", false);
        status.setTextColor(MainActivity.OK);
    }

    void saveVideo() {
        if (lastVideo == null) return;
        if (a.needLegacyPermission()) return;
        String name = "AvtoVideo_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";
        ex.execute(() -> {
            try {
                String where = Store.saveToPublic(a, lastVideo, name, "video/mp4", true);
                a.ui.post(() -> a.toast("Saqlandi: " + where));
            } catch (Throwable e) {
                a.ui.post(() -> a.toast(MainActivity.err(e)));
            }
        });
    }

    // ================================================================== Chat-bot

    void chat() {
        String cmd = chatIn.getText().toString().trim();
        if (cmd.isEmpty()) return;
        if (busy) { a.toast("Kuting — ish bajarilmoqda"); return; }
        if (proj.scenes.isEmpty()) { chatLog.setText("Avval ssenariy yozing."); return; }
        busy = true;
        chatLog.setText("🤖 O'ylayapman…");
        Ai ai = ai();
        Scenario.Project pr = proj;
        ex.execute(() -> {
            List<Scenario.Action> acts;
            String reply = "";
            try {
                String raw = ai.text(Scenario.commandPrompt(pr, cmd), true);
                acts = Scenario.parseActions(raw, pr.scenes.size());
                reply = Scenario.parseReply(raw);
            } catch (Throwable e) {
                acts = new ArrayList<>();
            }
            if (acts.isEmpty()) acts = Scenario.parseCommandSimple(cmd, pr.scenes.size());
            List<Scenario.Action> fin = acts;
            String rep = reply;
            a.ui.post(() -> {
                busy = false;
                if (fin.isEmpty()) {
                    chatLog.setText("🤖 Tushunmadim. Sahna raqamini yozing, masalan: “2-sahnadagi rasmni almashtir, qishki manzara”.");
                    return;
                }
                StringBuilder log = new StringBuilder("🤖 ").append(rep.isEmpty() ? "Bajaryapman:" : rep);
                applyActions(fin, cmd, log);
                chatLog.setText(log);
                chatIn.setText("");
                save();
                renderScenes();
                if (lastVideo != null || !proj.scenes.isEmpty()) run("all");
            });
        });
    }

    void applyActions(List<Scenario.Action> acts, String cmd, StringBuilder log) {
        List<Integer> del = new ArrayList<>();
        for (Scenario.Action ac : acts) {
            if (ac.type.equals("music")) {
                File[] fs = dir().listFiles((d, n) -> n.startsWith("music_ai_"));
                if (fs != null) for (File f : fs) f.delete();
                log.append("\n• musiqa qayta yaratiladi");
                continue;
            }
            Scenario.Scene s = proj.scenes.get(ac.scene);
            switch (ac.type) {
                case "image":
                    String pr = ac.prompt.isEmpty() ? cmd : ac.prompt;
                    s.image = pr.equals(cmd) ? (s.image.isEmpty() ? s.text : s.image) + ", " + cmd : pr + (pr.contains("no text") ? "" : Scenario.style(proj.format));
                    s.imageFile = "";
                    log.append("\n• ").append(ac.scene + 1).append("-sahna rasmi qayta chiziladi");
                    break;
                case "text":
                    if (!ac.text.isEmpty() && !Scenario.isQuiz(proj.format)) {
                        s.text = ac.text;
                        s.voiceFile = "";
                        log.append("\n• ").append(ac.scene + 1).append("-sahna matni: ").append(ac.text);
                    }
                    break;
                case "voice":
                    s.voiceFile = "";
                    s.answerFile = "";
                    log.append("\n• ").append(ac.scene + 1).append("-sahna ovozi qayta yoziladi");
                    break;
                case "delete":
                    del.add(ac.scene);
                    log.append("\n• ").append(ac.scene + 1).append("-sahna o'chiriladi");
                    break;
            }
        }
        del.sort(Collections.reverseOrder());
        for (int i : new LinkedHashSet<>(del)) if (proj.scenes.size() > 1) proj.scenes.remove(i);
        proj.count = proj.scenes.size();
    }

    // ================================================================== Fayllar

    void pickImage(int i) {
        if (busy) return;
        pickScene = i;
        Intent it = new Intent(Intent.ACTION_GET_CONTENT);
        it.setType("image/*");
        try { a.startActivityForResult(it, REQ_SCENE_IMG); } catch (Exception e) { a.toast("Galereyani ochib bo'lmadi"); }
    }

    void pickMusic() {
        Intent it = new Intent(Intent.ACTION_GET_CONTENT);
        it.setType("audio/*");
        try { a.startActivityForResult(it, REQ_MUSIC); } catch (Exception e) { a.toast("Fayl tanlab bo'lmadi"); }
    }

    void onResult(int req, Intent data) {
        if (data == null || data.getData() == null) return;
        Uri u = data.getData();
        ex.execute(() -> {
            try {
                if (req == REQ_SCENE_IMG && pickScene >= 0 && pickScene < proj.scenes.size()) {
                    String name = "gal_" + pickScene + "_" + System.currentTimeMillis() + ".jpg";
                    copy(u, new File(dir(), name));
                    proj.scenes.get(pickScene).imageFile = name;
                    save();
                    a.ui.post(this::renderScenes);
                } else if (req == REQ_MUSIC) {
                    copy(u, musicFile());
                    a.ui.post(() -> { musicSp.setSelection(MUSIC_FILE); updateMusicLbl(); a.toast("Musiqa tanlandi"); });
                }
            } catch (Throwable e) {
                a.ui.post(() -> a.toast(MainActivity.err(e)));
            }
        });
    }

    void copy(Uri u, File out) throws IOException {
        try (InputStream in = a.getContentResolver().openInputStream(u); OutputStream os = new FileOutputStream(out)) {
            if (in == null) throw new IOException("Faylni o'qib bo'lmadi");
            Store.copy(in, os);
        }
    }

    // ================================================================== Saqlash

    File projFile() { return new File(dir(), "project.json"); }

    synchronized void save() {
        try (Writer w = new OutputStreamWriter(new FileOutputStream(projFile()), StandardCharsets.UTF_8)) {
            w.write(Scenario.toJson(proj).toString());
        } catch (Exception ignored) {}
    }

    void load() {
        File f = projFile();
        if (!f.exists()) return;
        try {
            byte[] b = new byte[(int) f.length()];
            try (DataInputStream in = new DataInputStream(new FileInputStream(f))) { in.readFully(b); }
            proj = Scenario.fromJson(new String(b, StandardCharsets.UTF_8));
            topicIn.setText(proj.topic);
            aspectSp.setSelection(proj.vertical ? 0 : 1);
            langSp.setSelection(proj.lang);
            subsCb.setChecked(proj.subtitles);
            renderScenes();
            File[] vids = dir().listFiles((d, n) -> n.startsWith("video_") && n.endsWith(".mp4"));
            if (vids != null && vids.length > 0) {
                lastVideo = vids[0];
                resultBox.setVisibility(View.VISIBLE);
                videoView.setVideoURI(Uri.fromFile(lastVideo));
                videoView.seekTo(1);
            }
        } catch (Exception ignored) {}
    }

    void clearFiles() {
        File[] fs = dir().listFiles();
        if (fs != null) for (File f : fs) if (!f.getName().equals(musicFile().getName())) f.delete();
    }

    void newProject() {
        if (busy) return;
        clearFiles();
        proj = new Scenario.Project();
        lastVideo = null;
        resultBox.setVisibility(View.GONE);
        scenesBox.removeAllViews();
        chatLog.setText("");
        setStatus(scriptStatus, "", false);
        setStatus(status, "", false);
    }

    void setStatus(TextView t, String s, boolean err) { a.setStatus(t, s, err); }
}
