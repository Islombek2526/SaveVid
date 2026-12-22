package uz.ovoz.app;

import android.content.Intent;
import android.media.MediaPlayer;
import android.net.Uri;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** ElevenLabs studiyasi: dialog, ovoz dizayni, klonlash, ovoz almashtirish, shovqin tozalash, dublyaj, musiqa, kutubxona, subtitr. */
final class StudioPage {
    static final int REQ_CLONE = 41, REQ_CHANGE = 42, REQ_ISOLATE = 43, REQ_DUB = 44, REQ_SRT = 45;

    final MainActivity a;
    final ExecutorService ex = Executors.newSingleThreadExecutor();
    volatile boolean busy;
    final List<Spinner> voiceSpinners = new ArrayList<>();
    final List<File> cloneFiles = new ArrayList<>();
    File changeSrc, isolateSrc, dubSrc, srtSrc;
    MediaPlayer player;
    View playing;

    // dialog
    EditText dlgIn; Spinner[] dlgVoices = new Spinner[3]; TextView dlgStatus; Result dlgRes;
    // dizayn
    EditText desIn, desName; TextView desStatus; LinearLayout desPreviews; String desDesc;
    // klon
    EditText cloneName; CheckBox cloneDenoise, cloneConsent; TextView cloneLbl, cloneStatus;
    // almashtirish
    Spinner chgVoice; CheckBox chgDenoise; TextView chgLbl, chgStatus; Result chgRes;
    // tozalash
    TextView isoLbl, isoStatus; Result isoRes;
    // dublyaj
    Spinner dubLang; TextView dubLbl, dubStatus; LinearLayout dubRes; File dubOut;
    // musiqa
    EditText musIn; SeekBar musLen; CheckBox musInstr; TextView musStatus; Result musRes;
    // kutubxona
    EditText libIn; Spinner libLang; TextView libStatus; LinearLayout libList;
    // subtitr
    Spinner srtLang; CheckBox srtDiar; TextView srtLbl, srtStatus; File srtOut; LinearLayout srtRes;

    static final String[][] DUB_LANGS = {{"en", "Inglizcha"}, {"ru", "Ruscha"}, {"tr", "Turkcha"}, {"de", "Nemischa"}, {"fr", "Fransuzcha"},
            {"es", "Ispancha"}, {"ar", "Arabcha"}, {"hi", "Hindcha"}, {"zh", "Xitoycha"}, {"ja", "Yaponcha"}, {"ko", "Koreyscha"},
            {"it", "Italyancha"}, {"pt", "Portugalcha"}, {"pl", "Polyakcha"}, {"id", "Indoneziyacha"}};
    static final String[][] LIB_LANGS = {{"uz", "O'zbekcha"}, {"", "Barcha tillar"}, {"ru", "Ruscha"}, {"en", "Inglizcha"}, {"tr", "Turkcha"}, {"kk", "Qozoqcha"}};
    static final String[][] STT_LANGS = {{"uz", "O'zbekcha"}, {"", "Avtomatik"}, {"ru", "Ruscha"}, {"en", "Inglizcha"}};

    StudioPage(MainActivity a) { this.a = a; }

    /** Natija qatori: tinglash / saqlash / ulashish / videoga. */
    final class Result {
        final LinearLayout box; final TextView title; final Button play; Store.Item item;
        Result(LinearLayout parent) {
            box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setVisibility(View.GONE);
            parent.addView(box);
            title = a.bold(box, "Natija");
            title.setPadding(0, a.dp(8), 0, 0);
            LinearLayout r = a.row(box);
            play = a.rowButton(r, "▶ Tinglash", v -> a.togglePlay(v, item));
            a.rowButton(r, "💾 Saqlash", v -> a.exportAudio(item));
            LinearLayout r2 = a.row(box);
            a.rowButton(r2, "📤 Ulashish", v -> a.shareAudio(item));
            a.rowButton(r2, "🎬 Videoga", v -> a.useForVideo(item));
        }
        void show(Store.Item it) {
            item = it;
            title.setText("Natija  •  " + Pcm.fmtTime(it.sec) + "  •  tarixga saqlandi");
            box.setVisibility(View.VISIBLE);
            a.togglePlay(play, it);
        }
    }

    // ================================================================== UI

    View build() {
        LinearLayout p = a.column();
        a.header(p, "Studiya", "ElevenLabs'ning barcha zamonaviy imkoniyatlari (API kalit kerak)");

        // ---- Dialog
        LinearLayout d = section(p, "🗣 Dialog — ko'p ovozli suhbat (Eleven v3)");
        a.label(d, "Har qatorni so'zlovchi raqami bilan boshlang. Emotsiya teglari ishlaydi: [laughs], [whispers], [excited].", 12, MainActivity.MUTED);
        dlgIn = multiline(d, "1: Assalomu alaykum! Bugun qanday yangiliklar bor?\n2: [excited] Va alaykum assalom! Ajoyib xabar bor!\n1: Qani, eshitaylik.", 5);
        for (int i = 0; i < 3; i++) {
            a.label(d, "So'zlovchi " + (i + 1) + (i == 2 ? " (ixtiyoriy)" : ""), 13, MainActivity.TEXT);
            dlgVoices[i] = voiceSpinner(d, i);
        }
        fillVoices(dlgVoices[2]);
        dlgVoices[2].setSelection(0);
        a.button(d, "🗣 Dialog yaratish", true, v -> dialogue());
        dlgStatus = a.status(d);
        dlgRes = new Result(d);

        // ---- Ovoz dizayni
        LinearLayout ds = section(p, "🎨 Ovoz dizayni — tavsifdan yangi ovoz");
        a.label(ds, "Ovozni tasvirlab bering (inglizcha yaxshiroq). Masalan: “Warm, calm middle-aged Uzbek man, deep voice, slow storytelling pace”.", 12, MainActivity.MUTED);
        desIn = multiline(ds, "Young energetic female narrator with a bright, friendly tone, clear pronunciation", 3);
        a.button(ds, "🎨 3 ta namuna yaratish", true, v -> design());
        desStatus = a.status(ds);
        desPreviews = new LinearLayout(a);
        desPreviews.setOrientation(LinearLayout.VERTICAL);
        ds.addView(desPreviews);
        desName = new EditText(a);
        desName.setHint("Yangi ovoz nomi");
        desName.setVisibility(View.GONE);
        ds.addView(desName);

        // ---- Klonlash
        LinearLayout cl = section(p, "🧬 Ovoz klonlash — o'z ovozingiz bulutda");
        a.label(cl, "1–2 daqiqalik toza yozuv yetarli. “🎤 Yozish” bo'limidagi yozuvlaringizdan ham foydalanish mumkin. Faqat o'z ovozingizni yoki ruxsat olingan ovozni klonlang. (ElevenLabs Starter tarifi talab qilinadi)", 12, MainActivity.MUTED);
        cloneName = new EditText(a);
        cloneName.setHint("Ovoz nomi, masalan: Mening ovozim");
        cl.addView(cloneName);
        LinearLayout cr = a.row(cl);
        a.rowButton(cr, "📁 Fayllarni tanlash", v -> pick(REQ_CLONE, "audio/*", true));
        a.rowButton(cr, "🎤 Yozuvlarimdan", v -> useDataset());
        cloneLbl = a.label(cl, "Fayl tanlanmagan", 13, MainActivity.MUTED);
        cloneDenoise = check(cl, "Fon shovqinini olib tashlash", false);
        cloneConsent = check(cl, "Bu mening ovozim yoki egasidan ruxsat olganman", false);
        a.button(cl, "🧬 Klonlash", true, v -> cloneVoice());
        cloneStatus = a.status(cl);

        // ---- Ovoz almashtirish
        LinearLayout ch = section(p, "🔁 Ovoz almashtirish (Voice Changer)");
        a.label(ch, "Yozuvdagi nutqni tanlangan ovozga o'tkazadi — intonatsiya va emotsiya saqlanadi. Har qanday tilda ishlaydi.", 12, MainActivity.MUTED);
        LinearLayout chr = a.row(ch);
        a.rowButton(chr, "📁 Audio/video tanlash", v -> pick(REQ_CHANGE, "*/*", false));
        a.rowButton(chr, "🕘 Oxirgi natija", v -> { changeSrc = lastFile(); chgLbl.setText(changeSrc == null ? "Tarix bo'sh" : "✓ Oxirgi natija tanlandi"); });
        chgLbl = a.label(ch, "Fayl tanlanmagan", 13, MainActivity.MUTED);
        a.label(ch, "Yangi ovoz", 13, MainActivity.TEXT);
        chgVoice = voiceSpinner(ch, 0);
        chgDenoise = check(ch, "Fon shovqinini olib tashlash", true);
        a.button(ch, "🔁 Ovozni almashtirish", true, v -> changeVoice());
        chgStatus = a.status(ch);
        chgRes = new Result(ch);

        // ---- Tozalash
        LinearLayout is = section(p, "🎧 Shovqinni tozalash (Voice Isolator)");
        a.label(is, "Yozuvdan musiqa, shamol, ko'cha shovqinini olib tashlab, faqat ovozni qoldiradi.", 12, MainActivity.MUTED);
        a.button(is, "📁 Audio/video tanlash", false, v -> pick(REQ_ISOLATE, "*/*", false));
        isoLbl = a.label(is, "Fayl tanlanmagan", 13, MainActivity.MUTED);
        a.button(is, "🎧 Tozalash", true, v -> isolate());
        isoStatus = a.status(is);
        isoRes = new Result(is);

        // ---- Dublyaj
        LinearLayout db = section(p, "🌍 Dublyaj — videoni boshqa tilga o'girish");
        a.label(db, "Video yoki audiodagi nutq tarjima qilinib, asl so'zlovchi ovozida boshqa tilda o'qiladi. Bir necha daqiqa davom etadi.", 12, MainActivity.MUTED);
        a.button(db, "📁 Video/audio tanlash", false, v -> pick(REQ_DUB, "*/*", false));
        dubLbl = a.label(db, "Fayl tanlanmagan", 13, MainActivity.MUTED);
        a.label(db, "Qaysi tilga", 13, MainActivity.TEXT);
        List<String> dl = new ArrayList<>();
        for (String[] x : DUB_LANGS) dl.add(x[1]);
        dubLang = a.spinner(db, dl);
        a.button(db, "🌍 Dublyaj qilish", true, v -> dub());
        dubStatus = a.status(db);
        dubRes = new LinearLayout(a);
        dubRes.setOrientation(LinearLayout.HORIZONTAL);
        dubRes.setVisibility(View.GONE);
        db.addView(dubRes);
        a.rowButton(dubRes, "💾 Saqlash", v -> saveDub());
        a.rowButton(dubRes, "📤 Ulashish", v -> { if (dubOut != null) a.shareFile(dubOut, dubOut.getName().endsWith(".mp4") ? "video/mp4" : "audio/mpeg"); });

        // ---- Musiqa
        LinearLayout mu = section(p, "🎵 Musiqa yaratish (Eleven Music)");
        a.label(mu, "Janr, kayfiyat va cholg'ularni tasvirlang. Masalan: “Uzbek wedding music with doira and surnay, festive”.", 12, MainActivity.MUTED);
        musIn = multiline(mu, "Calm lo-fi hip hop beat with soft piano, relaxing", 2);
        LinearLayout mch = a.chips(mu);
        String[][] mex = {{"🎻 Milliy", "Traditional Uzbek instrumental music with dutar, doira and nay, warm and soulful"},
                {"🎉 To'y", "Festive Uzbek wedding music with doira and surnay, energetic dance rhythm"},
                {"🎬 Kino", "Epic cinematic orchestral trailer music, rising tension, powerful drums"},
                {"😌 Lo-fi", "Calm lo-fi hip hop beat with soft piano, relaxing"},
                {"👻 Qo'rqinchli", "Dark horror ambient music, eerie drones, suspense"},
                {"⚡ Shorts", "Upbeat energetic electronic background music for short videos, catchy"}};
        for (String[] x : mex) a.chip(mch, x[0], v -> musIn.setText(x[1]));
        musLen = a.slider(mu, "Uzunligi", 22, 4, x -> (x * 5 + 10) + " soniya", null, null);
        musInstr = check(mu, "Faqat musiqa (qo'shiqsiz)", true);
        a.button(mu, "🎵 Musiqa yaratish", true, v -> music());
        musStatus = a.status(mu);
        musRes = new Result(mu);

        // ---- Kutubxona
        LinearLayout lb = section(p, "📚 Ovozlar kutubxonasi — o'zbekcha ovozlar");
        a.label(lb, "ElevenLabs Voice Library'dagi minglab ovozlar. Yoqqanini ➕ bilan o'z ro'yxatingizga qo'shing.", 12, MainActivity.MUTED);
        libIn = new EditText(a);
        libIn.setHint("Qidiruv (ixtiyoriy): narrator, deep, female…");
        libIn.setSingleLine(true);
        lb.addView(libIn);
        List<String> ll = new ArrayList<>();
        for (String[] x : LIB_LANGS) ll.add(x[1]);
        libLang = a.spinner(lb, ll);
        LinearLayout lbr = a.row(lb);
        a.rowButton(lbr, "🔍 Qidirish", v -> searchLibrary());
        a.rowButton(lbr, "👤 Mening ovozlarim", v -> myVoices());
        libStatus = a.status(lb);
        libList = new LinearLayout(a);
        libList.setOrientation(LinearLayout.VERTICAL);
        lb.addView(libList);

        // ---- Subtitr
        LinearLayout sr = section(p, "📝 Subtitr (SRT) — video yoki audiodan");
        a.label(sr, "Nutqni so'zma-so'z vaqt bilan matnga aylantirib, YouTube va montaj dasturlari uchun .srt fayl yaratadi.", 12, MainActivity.MUTED);
        a.button(sr, "📁 Video/audio tanlash", false, v -> pick(REQ_SRT, "*/*", false));
        srtLbl = a.label(sr, "Fayl tanlanmagan", 13, MainActivity.MUTED);
        List<String> sl = new ArrayList<>();
        for (String[] x : STT_LANGS) sl.add(x[1]);
        srtLang = a.spinner(sr, sl);
        srtDiar = check(sr, "So'zlovchilarni ajratish", false);
        a.button(sr, "📝 Subtitr yaratish", true, v -> srt());
        srtStatus = a.status(sr);
        srtRes = new LinearLayout(a);
        srtRes.setOrientation(LinearLayout.HORIZONTAL);
        srtRes.setVisibility(View.GONE);
        sr.addView(srtRes);
        a.rowButton(srtRes, "💾 Saqlash", v -> saveSrt());
        a.rowButton(srtRes, "📤 Ulashish", v -> { if (srtOut != null) a.shareFile(srtOut, "application/x-subrip"); });
        return p;
    }

    /** Yig'iladigan bo'lim: sarlavhani bosganda ochiladi. */
    LinearLayout section(LinearLayout p, String title) {
        LinearLayout c = a.card(p);
        TextView t = a.bold(c, title + "  ▾");
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setVisibility(View.GONE);
        c.addView(body);
        t.setPadding(0, a.dp(4), 0, a.dp(4));
        t.setOnClickListener(v -> {
            boolean show = body.getVisibility() != View.VISIBLE;
            body.setVisibility(show ? View.VISIBLE : View.GONE);
            t.setText(title + (show ? "  ▴" : "  ▾"));
        });
        return body;
    }

    EditText multiline(LinearLayout p, String text, int lines) {
        EditText e = new EditText(a);
        e.setText(text);
        e.setMinLines(lines);
        e.setGravity(Gravity.TOP);
        e.setTextSize(14);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        p.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    CheckBox check(LinearLayout p, String text, boolean on) {
        CheckBox c = new CheckBox(a);
        c.setText(text);
        c.setChecked(on);
        p.addView(c);
        return c;
    }

    Spinner voiceSpinner(LinearLayout p, int def) {
        Spinner s = new Spinner(a);
        p.addView(s, new LinearLayout.LayoutParams(-1, a.dp(48)));
        s.setTag(def);
        voiceSpinners.add(s);
        fillVoices(s);
        return s;
    }

    void fillVoices(Spinner s) {
        List<String> names = new ArrayList<>();
        if (s == dlgVoices[2]) names.add("— ishlatilmaydi —");
        for (Eleven.Voice v : a.voices) names.add(v.toString());
        if (names.isEmpty()) names.add("Ovozlar yuklanmagan (Sozlama → API kalit)");
        int old = s.getSelectedItemPosition();
        ArrayAdapter<String> ad = new ArrayAdapter<>(a, android.R.layout.simple_spinner_item, names);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(ad);
        int def = (Integer) s.getTag();
        int sel = old > 0 && old < names.size() ? old : Math.min(def, names.size() - 1);
        if (s == dlgVoices[2] && old <= 0) sel = 0;
        s.setSelection(Math.max(0, sel));
    }

    void onShow() { for (Spinner s : voiceSpinners) fillVoices(s); }

    void onHide() { stop(); }

    Eleven.Voice voiceOf(Spinner s) {
        int i = s.getSelectedItemPosition() - (s == dlgVoices[2] ? 1 : 0);
        return i >= 0 && i < a.voices.size() ? a.voices.get(i) : null;
    }

    boolean ready(TextView st) {
        if (busy) { a.toast("Kuting — boshqa ish bajarilmoqda"); return false; }
        if (a.key().isEmpty()) { a.toast("Avval Sozlamalarda ElevenLabs API kalitini kiriting"); a.showTab(MainActivity.TAB_SETTINGS); return false; }
        return true;
    }

    interface Job { void run() throws Throwable; }

    void job(TextView st, String msg, Job j) {
        busy = true;
        a.stopPlayer();
        a.setStatus(st, msg, false);
        ex.execute(() -> {
            try { j.run(); }
            catch (Throwable e) { a.ui.post(() -> a.setStatus(st, MainActivity.err(e), true)); }
            finally { busy = false; }
        });
    }

    void done(TextView st, String msg) {
        a.ui.post(() -> { a.setStatus(st, msg, false); st.setTextColor(MainActivity.OK); });
    }

    Eleven api() { return new Eleven(a.key()); }

    File lastFile() {
        List<Store.Item> l = Store.list(a);
        return l.isEmpty() ? null : l.get(0).wav;
    }

    // ================================================================== Amallar

    void dialogue() {
        if (!ready(dlgStatus)) return;
        List<String[]> lines = new ArrayList<>();
        Eleven.Voice[] vs = {voiceOf(dlgVoices[0]), voiceOf(dlgVoices[1]), voiceOf(dlgVoices[2])};
        int last = 0;
        for (String raw : dlgIn.getText().toString().split("\n")) {
            String l = raw.trim();
            if (l.isEmpty()) continue;
            int sp = last;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([1-3]|[A-Ca-c])\\s*[:.)\\-]\\s*(.*)$").matcher(l);
            if (m.matches()) {
                char ch = Character.toUpperCase(m.group(1).charAt(0));
                sp = Character.isDigit(ch) ? ch - '1' : ch - 'A';
                l = m.group(2).trim();
            }
            if (vs[sp] == null) { a.setStatus(dlgStatus, (sp + 1) + "-so'zlovchi uchun ovoz tanlanmagan", true); return; }
            if (!l.isEmpty()) lines.add(new String[]{vs[sp].id, l});
            last = sp;
        }
        if (lines.isEmpty()) { a.setStatus(dlgStatus, "Dialog matnini yozing", true); return; }
        Eleven api = api();
        String title = lines.get(0)[1];
        job(dlgStatus, "Dialog yaratilmoqda…", () -> {
            float[] pcm = api.dialogue(lines, (dn, t) -> { if (t > 1) a.ui.post(() -> a.setStatus(dlgStatus, "Dialog yaratilmoqda… " + dn + "/" + t, false)); });
            Store.Item it = Store.add(a, pcm, "dialog", title, "Dialog");
            done(dlgStatus, "Tayyor!");
            a.ui.post(() -> dlgRes.show(it));
        });
    }

    void design() {
        if (!ready(desStatus)) return;
        String d = desIn.getText().toString().trim();
        if (d.length() < 20) { a.setStatus(desStatus, "Tavsifni batafsilroq yozing (kamida 20 belgi)", true); return; }
        Eleven api = api();
        desPreviews.removeAllViews();
        job(desStatus, "3 ta ovoz namunasi yaratilmoqda… (20–40 soniya)", () -> {
            List<Eleven.Preview> ps = api.designVoice(d, null);
            List<File> files = new ArrayList<>();
            for (int i = 0; i < ps.size(); i++) {
                File f = Store.cache(a, "design_" + i + ".mp3");
                Eleven.save(ps.get(i).mp3, f);
                files.add(f);
            }
            a.ui.post(() -> {
                desDesc = d;
                a.setStatus(desStatus, "Tinglab ko'ring va yoqqanini saqlang:", false);
                desName.setVisibility(View.VISIBLE);
                for (int i = 0; i < ps.size(); i++) {
                    Eleven.Preview pv = ps.get(i);
                    File f = files.get(i);
                    LinearLayout r = a.row(desPreviews);
                    a.rowButton(r, "▶ Namuna " + (i + 1), v -> playFile(v, f));
                    a.rowButton(r, "💾 Saqlash", v -> saveDesigned(pv));
                }
            });
        });
    }

    void saveDesigned(Eleven.Preview pv) {
        if (!ready(desStatus)) return;
        String name = desName.getText().toString().trim();
        if (name.isEmpty()) name = "Dizayn ovoz " + (System.currentTimeMillis() / 1000 % 10000);
        String n = name;
        Eleven api = api();
        job(desStatus, "Ovoz saqlanmoqda…", () -> {
            api.saveDesigned(n, desDesc, pv.generatedId);
            done(desStatus, "✓ “" + n + "” ovozlaringizga qo'shildi. “🎙 Ovoz” bo'limida tanlang.");
            a.ui.post(() -> a.loadVoices(false));
        });
    }

    void useDataset() {
        File d = new File(a.getFilesDir(), "dataset/wavs");
        File[] fs = d.listFiles((x, n) -> n.endsWith(".wav"));
        if (fs == null || fs.length == 0) { cloneLbl.setText("“🎤 Yozish” bo'limida hali yozuv yo'q"); return; }
        Arrays.sort(fs);
        cloneFiles.clear();
        for (int i = 0; i < fs.length && cloneFiles.size() < 25; i++) cloneFiles.add(fs[i]);
        cloneLbl.setText("✓ Yozuvlaringizdan " + cloneFiles.size() + " ta fayl tanlandi");
    }

    void cloneVoice() {
        if (!ready(cloneStatus)) return;
        if (cloneFiles.isEmpty()) { a.setStatus(cloneStatus, "Avval ovoz fayllarini tanlang", true); return; }
        if (!cloneConsent.isChecked()) { a.setStatus(cloneStatus, "Ruxsat belgisini qo'ying: faqat o'z ovozingiz yoki ruxsat olingan ovoz", true); return; }
        String name = cloneName.getText().toString().trim();
        if (name.isEmpty()) name = "Mening ovozim";
        String n = name;
        boolean dn = cloneDenoise.isChecked();
        List<File> fs = new ArrayList<>(cloneFiles);
        Eleven api = api();
        job(cloneStatus, "Ovoz klonlanmoqda… (" + fs.size() + " ta fayl yuklanmoqda)", () -> {
            api.cloneVoice(n, fs, dn);
            done(cloneStatus, "✓ “" + n + "” tayyor! “🎙 Ovoz” bo'limida tanlang va Eleven v3 bilan o'zbekcha matn bering.");
            a.ui.post(() -> a.loadVoices(false));
        });
    }

    void changeVoice() {
        if (!ready(chgStatus)) return;
        if (changeSrc == null) { a.setStatus(chgStatus, "Avval yozuvni tanlang", true); return; }
        Eleven.Voice v = voiceOf(chgVoice);
        if (v == null) { a.setStatus(chgStatus, "Ovoz tanlanmagan", true); return; }
        File src = changeSrc;
        boolean dn = chgDenoise.isChecked();
        Eleven api = api();
        job(chgStatus, "Ovoz almashtirilmoqda…", () -> {
            File in = toUploadable(src);
            float[] pcm = api.changeVoice(v.id, in, dn);
            Store.Item it = Store.add(a, pcm, "almashtirish", "Ovoz almashtirish → " + v.name, v.name);
            done(chgStatus, "Tayyor!");
            a.ui.post(() -> chgRes.show(it));
        });
    }

    void isolate() {
        if (!ready(isoStatus)) return;
        if (isolateSrc == null) { a.setStatus(isoStatus, "Avval faylni tanlang", true); return; }
        File src = isolateSrc;
        Eleven api = api();
        job(isoStatus, "Shovqin tozalanmoqda…", () -> {
            byte[] b = api.isolate(toUploadable(src));
            File f = Store.cache(a, "isolated.mp3");
            Eleven.save(b, f);
            float[] pcm = Codec.decodeAudio(a, Uri.fromFile(f), null);
            if (pcm == null) throw new IOException("Natijani o'qib bo'lmadi");
            Store.Item it = Store.add(a, pcm, "tozalash", "Tozalangan: " + src.getName(), "");
            done(isoStatus, "Tayyor!");
            a.ui.post(() -> isoRes.show(it));
        });
    }

    void dub() {
        if (!ready(dubStatus)) return;
        if (dubSrc == null) { a.setStatus(dubStatus, "Avval video yoki audioni tanlang", true); return; }
        String lang = DUB_LANGS[dubLang.getSelectedItemPosition()][0];
        File src = dubSrc;
        boolean video = Eleven.mimeOf(src).startsWith("video/");
        Eleven api = api();
        a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        job(dubStatus, "Fayl yuklanmoqda…", () -> {
            try {
                String id = api.dubStart(src, "auto", lang);
                long t0 = System.currentTimeMillis();
                while (true) {
                    Thread.sleep(8000);
                    String[] s = api.dubStatus(id);
                    long sec = (System.currentTimeMillis() - t0) / 1000;
                    if ("dubbed".equals(s[0])) break;
                    if ("failed".equals(s[0])) throw new IOException("Dublyaj bajarilmadi: " + s[1]);
                    if (sec > 1800) throw new IOException("Dublyaj juda uzoq davom etdi. Keyinroq elevenlabs.io saytida tekshiring.");
                    a.ui.post(() -> a.setStatus(dubStatus, "Dublyaj qilinmoqda… " + sec / 60 + ":" + String.format(Locale.US, "%02d", sec % 60), false));
                }
                File out = new File(a.getCacheDir(), "out/dublyaj_" + lang + (video ? ".mp4" : ".mp3"));
                out.getParentFile().mkdirs();
                api.dubDownload(id, lang, out);
                dubOut = out;
                if (!video) {
                    float[] pcm = Codec.decodeAudio(a, Uri.fromFile(out), null);
                    if (pcm != null) Store.add(a, pcm, "dublyaj", "Dublyaj (" + lang + "): " + src.getName(), "");
                }
                done(dubStatus, "✅ Dublyaj tayyor" + (video ? " — videoni saqlang yoki ulashing" : " — tarixga ham saqlandi"));
                a.ui.post(() -> dubRes.setVisibility(View.VISIBLE));
            } finally {
                a.ui.post(() -> a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            }
        });
    }

    void saveDub() {
        if (dubOut == null || a.needLegacyPermission()) return;
        boolean video = dubOut.getName().endsWith(".mp4");
        ex.execute(() -> {
            try {
                String w = Store.saveToPublic(a, dubOut, "Dublyaj_" + System.currentTimeMillis() + (video ? ".mp4" : ".mp3"),
                        video ? "video/mp4" : "audio/mpeg", video);
                a.ui.post(() -> a.toast("Saqlandi: " + w));
            } catch (Throwable e) { a.ui.post(() -> a.toast(MainActivity.err(e))); }
        });
    }

    void music() {
        if (!ready(musStatus)) return;
        String pr = musIn.getText().toString().trim();
        if (pr.isEmpty()) { a.setStatus(musStatus, "Musiqani tasvirlang", true); return; }
        int sec = musLen.getProgress() * 5 + 10;
        boolean instr = musInstr.isChecked();
        Eleven api = api();
        job(musStatus, "Musiqa yaratilmoqda… (30–90 soniya)", () -> {
            byte[] b = api.music(pr, sec, instr);
            File f = Store.cache(a, "music.mp3");
            Eleven.save(b, f);
            float[] pcm = Codec.decodeAudio(a, Uri.fromFile(f), null);
            if (pcm == null) throw new IOException("Musiqani o'qib bo'lmadi");
            Store.Item it = Store.add(a, pcm, "musiqa", pr, "Eleven Music");
            done(musStatus, "Tayyor!");
            a.ui.post(() -> musRes.show(it));
        });
    }

    void searchLibrary() {
        if (!ready(libStatus)) return;
        String q = libIn.getText().toString();
        String lang = LIB_LANGS[libLang.getSelectedItemPosition()][0];
        Eleven api = api();
        libList.removeAllViews();
        job(libStatus, "Qidirilmoqda…", () -> {
            List<Eleven.Voice> vs = api.sharedVoices(q, lang);
            a.ui.post(() -> {
                a.setStatus(libStatus, vs.isEmpty() ? "Hech narsa topilmadi — boshqa so'z yoki “Barcha tillar” bilan urinib ko'ring" : vs.size() + " ta ovoz topildi", vs.isEmpty());
                for (Eleven.Voice v : vs) voiceRow(v, true);
            });
        });
    }

    void myVoices() {
        libList.removeAllViews();
        if (a.voices.isEmpty()) { a.setStatus(libStatus, "Ovozlar yuklanmagan", true); return; }
        a.setStatus(libStatus, a.voices.size() + " ta ovozingiz. 🗑 — o'zingiz qo'shgan ovozni o'chirish (joy bo'shatadi).", false);
        for (Eleven.Voice v : a.voices) voiceRow(v, false);
    }

    void voiceRow(Eleven.Voice v, boolean shared) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, a.dp(6), 0, a.dp(6));
        libList.addView(box);
        a.label(box, v.name, 15, MainActivity.TEXT);
        if (v.info != null && !v.info.isEmpty()) a.label(box, v.info, 12, MainActivity.MUTED);
        LinearLayout r = a.row(box);
        a.rowButton(r, "▶", b -> playUrl(b, v.previewUrl));
        if (shared) {
            a.rowButton(r, "➕ Qo'shish", b -> {
                if (!ready(libStatus)) return;
                Eleven api = api();
                job(libStatus, "Qo'shilmoqda…", () -> {
                    api.addShared(v);
                    done(libStatus, "✓ “" + v.name + "” ovozlaringizga qo'shildi");
                    a.ui.post(() -> a.loadVoices(false));
                });
            });
        } else if (!"premade".equals(v.category)) {
            a.rowButton(r, "🗑", b -> new android.app.AlertDialog.Builder(a).setMessage("“" + v.name + "” o'chirilsinmi?")
                    .setPositiveButton("Ha", (x, y) -> {
                        if (!ready(libStatus)) return;
                        Eleven api = api();
                        job(libStatus, "O'chirilmoqda…", () -> {
                            api.deleteVoice(v.id);
                            done(libStatus, "O'chirildi");
                            a.ui.post(() -> { box.setVisibility(View.GONE); a.loadVoices(false); });
                        });
                    }).setNegativeButton("Yo'q", null).show());
        }
    }

    void srt() {
        if (!ready(srtStatus)) return;
        if (srtSrc == null) { a.setStatus(srtStatus, "Avval faylni tanlang", true); return; }
        String lang = STT_LANGS[srtLang.getSelectedItemPosition()][0];
        boolean diar = srtDiar.isChecked();
        File src = srtSrc;
        Eleven api = api();
        job(srtStatus, "Nutq matnga aylantirilmoqda…", () -> {
            List<Eleven.Word> ws = api.transcribeWords(toUploadable(src), lang.isEmpty() ? null : lang, diar);
            if (ws.isEmpty()) throw new IOException("Nutq topilmadi");
            String s = Srt.build(ws, 7, 3.5);
            String base = src.getName().replaceAll("\\.[^.]+$", "");
            File out = new File(a.getCacheDir(), "out/" + base + ".srt");
            out.getParentFile().mkdirs();
            try (Writer w = new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8)) { w.write(s); }
            srtOut = out;
            done(srtStatus, "✅ " + ws.size() + " so'z, " + s.split("\n\n").length + " ta subtitr qatori");
            a.ui.post(() -> srtRes.setVisibility(View.VISIBLE));
        });
    }

    void saveSrt() {
        if (srtOut == null || a.needLegacyPermission()) return;
        ex.execute(() -> {
            try {
                String w = Store.saveToPublic(a, srtOut, srtOut.getName(), "application/x-subrip", false);
                a.ui.post(() -> a.toast("Saqlandi: " + w));
            } catch (Throwable e) { a.ui.post(() -> a.toast(MainActivity.err(e))); }
        });
    }

    // ================================================================== Fayllar va pleyer

    /** Juda katta WAV fayllarni yuklashdan oldin M4A ga siqadi. */
    File toUploadable(File f) throws IOException {
        if (f.getName().endsWith(".wav") && f.length() > 8L * 1024 * 1024) {
            File m = Store.cache(a, f.getName().replace(".wav", ".m4a"));
            Codec.writeM4a(Pcm.readWav(f), m);
            return m;
        }
        return f;
    }

    void pick(int req, String type, boolean multi) {
        if (busy) { a.toast("Kuting — boshqa ish bajarilmoqda"); return; }
        Intent it = new Intent(Intent.ACTION_GET_CONTENT);
        it.setType(type);
        if (type.equals("*/*")) it.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "video/*"});
        if (multi) it.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { a.startActivityForResult(it, req); } catch (Exception e) { a.toast("Fayl tanlab bo'lmadi"); }
    }

    void onResult(int req, Intent data) {
        if (data == null) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        if (uris.isEmpty()) return;
        TextView lbl = req == REQ_CLONE ? cloneLbl : req == REQ_CHANGE ? chgLbl : req == REQ_ISOLATE ? isoLbl : req == REQ_DUB ? dubLbl : srtLbl;
        lbl.setText("Fayl o'qilmoqda…");
        ex.execute(() -> {
            try {
                List<File> fs = new ArrayList<>();
                for (Uri u : uris) {
                    String name = a.fileName(u).replaceAll("[\\\\/:*?\"<>|]", "_");
                    if (!name.contains(".")) {
                        String t = a.getContentResolver().getType(u);
                        name += t != null && t.startsWith("video") ? ".mp4" : ".m4a";
                    }
                    File d = new File(a.getCacheDir(), "studio_" + req);
                    d.mkdirs();
                    File f = new File(d, fs.size() + "_" + name);
                    try (InputStream in = a.getContentResolver().openInputStream(u); OutputStream os = new FileOutputStream(f)) {
                        if (in == null) throw new IOException("Faylni o'qib bo'lmadi");
                        Store.copy(in, os);
                    }
                    fs.add(f);
                }
                a.ui.post(() -> {
                    File f = fs.get(0);
                    String mb = String.format(Locale.US, "%.1f MB", f.length() / 1048576.0);
                    switch (req) {
                        case REQ_CLONE:
                            cloneFiles.clear();
                            cloneFiles.addAll(fs.subList(0, Math.min(25, fs.size())));
                            lbl.setText("✓ " + cloneFiles.size() + " ta fayl tanlandi");
                            return;
                        case REQ_CHANGE: changeSrc = f; break;
                        case REQ_ISOLATE: isolateSrc = f; break;
                        case REQ_DUB: dubSrc = f; break;
                        default: srtSrc = f;
                    }
                    lbl.setText("✓ " + f.getName().replaceFirst("^\\d+_", "") + "  •  " + mb);
                });
            } catch (Throwable e) {
                a.ui.post(() -> lbl.setText("Xato: " + MainActivity.err(e)));
            }
        });
    }

    void playFile(View b, File f) { playUrl(b, f.getAbsolutePath()); }

    void playUrl(View b, String src) {
        if (playing == b) { stop(); return; }
        stop();
        a.stopPlayer();
        if (src == null || src.isEmpty()) { a.toast("Namuna yo'q"); return; }
        try {
            player = new MediaPlayer();
            player.setDataSource(src);
            player.setOnPreparedListener(MediaPlayer::start);
            player.setOnCompletionListener(m -> stop());
            player.setOnErrorListener((m, x, y) -> { stop(); a.toast("Ijro etib bo'lmadi"); return true; });
            player.prepareAsync();
            playing = b;
            if (b instanceof TextView) { b.setTag(R.id.orig_text, ((TextView) b).getText()); ((TextView) b).setText("⏹"); }
        } catch (Exception e) { a.toast("Ijro etib bo'lmadi: " + e.getMessage()); }
    }

    void stop() {
        if (player != null) { try { player.release(); } catch (Exception ignored) {} player = null; }
        if (playing instanceof TextView && playing.getTag(R.id.orig_text) != null) ((TextView) playing).setText((CharSequence) playing.getTag(R.id.orig_text));
        playing = null;
    }
}
