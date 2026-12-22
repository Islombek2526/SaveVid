package uz.ovoz.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    // ---------- ranglar
    static final int BG = 0xFFF3F6F9, CARD = 0xFFFFFFFF, LINE = 0xFFDDE3EA, TEXT = 0xFF14202B,
            MUTED = 0xFF5B6B7A, ACCENT = 0xFF1E6FD9, ACCENT_SOFT = 0xFFE3EEFC, DANGER = 0xFFC62828, OK = 0xFF2E7D32;

    static final int REQ_VIDEO = 11, REQ_AUDIO = 12, REQ_PERM = 13, REQ_MODEL = 14;
    Spinner srcSp;
    LinearLayout elevenBox, localBox;
    SeekBar sbLocalSpeed;
    TextView localModelLbl, modelStatus, tagsLbl, pauseChip;
    View tagsRow;
    boolean offline() { return srcSp == null || srcSp.getSelectedItemPosition() == 0; }

    final ExecutorService bg = Executors.newSingleThreadExecutor();
    final Handler ui = new Handler(Looper.getMainLooper());
    SharedPreferences prefs;
    MediaPlayer player;
    View playingBtn;

    // ---------- holat
    List<Eleven.Voice> voices = new ArrayList<>();
    Store.Item lastTts, lastSfx;       // oxirgi natijalar
    Store.Item videoAudio;             // video uchun tanlangan ovoz
    float[] videoAudioPcm;
    double videoAudioTrimmedSec;
    Uri videoUri;
    VideoMerger.VideoInfo videoInfo;
    File lastVideo;
    boolean busy;

    // ---------- ko'rinishlar
    FrameLayout content;
    static final int TABS = 8, TAB_SETTINGS = 5, TAB_AUTO = 6, TAB_STUDIO = 7;
    final ScrollView[] pages = new ScrollView[TABS];
    final TextView[] tabs = new TextView[TABS];
    RecordPage recordPage;
    AutoPage autoPage;
    StudioPage studioPage;

    // Ovoz
    Spinner voiceSp, modelSp;
    TextView voiceHint, counter, ttsStatus, ttsResultTitle;
    EditText textIn;
    ProgressBar ttsProgress;
    LinearLayout ttsResult, settingsBox;
    SeekBar sbStab, sbSim, sbStyle, sbSpeed;
    CheckBox cbBoost;
    Button ttsPlay, sfxPlay;

    // Video
    TextView vAudioLbl, vVideoLbl, vAnalysis, vWarn, vStatus, vOffsetLbl, vVoiceVolLbl, vOrigVolLbl;
    Spinner vMode;
    SeekBar vOffset, vVoiceVol, vOrigVol;
    CheckBox vTrim, vDuck;
    VideoView vPreview, vResultView;
    ProgressBar vProgress;
    LinearLayout vResult;
    Button vMake, vTranscribe;

    // Effekt
    EditText sfxIn;
    SeekBar sfxDur, sfxInf;
    TextView sfxDurLbl, sfxInfLbl, sfxStatus, sfxResultTitle;
    ProgressBar sfxProgress;
    LinearLayout sfxResult;
    CheckBox sfxLoop;

    // Tarix
    LinearLayout historyList;

    // Sozlama
    EditText keyIn;
    TextView usageLbl, setStatus;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("app", MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(BG);
            if (Build.VERSION.SDK_INT >= 23) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(buildTabBar(), new LinearLayout.LayoutParams(-1, dp(62)));
        setContentView(root);

        pages[0] = page(buildTts());
        pages[1] = page(buildVideo());
        pages[2] = page(buildSfx());
        pages[3] = page(buildHistory());
        recordPage = new RecordPage(this);
        pages[4] = page(recordPage.build());
        pages[5] = page(buildSettings());
        autoPage = new AutoPage(this);
        pages[6] = page(autoPage.build());
        studioPage = new StudioPage(this);
        pages[7] = page(studioPage.build());
        for (ScrollView s : pages) content.addView(s);

        boolean hasKey = !key().isEmpty();
        showTab(hasKey || offline() ? 0 : TAB_SETTINGS);
        if (hasKey) loadVoices(false);
        if (Local.recover(this)) {
            toast("Oxirgi model o'rnatilishi tugallanmagan edi — avvalgi modelga qaytildi");
            updateLocalLabel();
        }
        // Internetsiz ovoz fayllarini oldindan tayyorlab qo'yamiz (birinchi ishga tushishda bir necha soniya)
        if (offline()) bg.execute(() -> { try { Local.prepareFiles(this); } catch (Throwable ignored) {} });
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == RecordPage.REQ_MIC) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) recordPage.toggleRecord();
            else toast("Ovoz yozish uchun mikrofon ruxsati kerak");
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (recordPage != null) recordPage.onHide();
        if (autoPage != null) autoPage.onHide();
        if (studioPage != null) studioPage.onHide();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopPlayer();
        bg.shutdownNow();
        if (autoPage != null) autoPage.ex.shutdownNow();
        if (studioPage != null) { studioPage.stop(); studioPage.ex.shutdownNow(); }
    }

    String key() { return prefs.getString("key", ""); }

    // =================================================================== UI yordamchilar

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    GradientDrawable round(int color, int radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    ScrollView page(View inner) {
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.addView(inner);
        s.setVisibility(View.GONE);
        return s;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(14), dp(16), dp(24));
        return l;
    }

    LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, 16, LINE));
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        parent.addView(c, lp);
        return c;
    }

    TextView header(LinearLayout p, String title, String sub) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(24);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(TEXT);
        p.addView(t);
        if (sub != null) {
            TextView s = label(p, sub, 14, MUTED);
            s.setPadding(0, 0, 0, dp(12));
        }
        return t;
    }

    TextView label(ViewGroup p, String text, float size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        p.addView(t);
        return t;
    }

    TextView bold(ViewGroup p, String text) {
        TextView t = label(p, text, 15, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    Button button(ViewGroup p, String text, boolean primary, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(primary ? 17 : 14);
        b.setTypeface(primary ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        b.setTextColor(primary ? Color.WHITE : ACCENT);
        b.setBackground(round(primary ? ACCENT : ACCENT_SOFT, 12, 0));
        if (Build.VERSION.SDK_INT >= 21) b.setStateListAnimator(null);
        b.setOnClickListener(l);
        b.setPadding(dp(12), 0, dp(12), 0);
        if (p != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(primary ? 54 : 44));
            lp.topMargin = dp(8);
            p.addView(b, lp);
        }
        return b;
    }

    LinearLayout row(ViewGroup p) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        p.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    Button rowButton(LinearLayout r, String text, View.OnClickListener l) {
        Button b = button(null, text, false, l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1);
        lp.setMargins(dp(3), dp(8), dp(3), 0);
        r.addView(b, lp);
        return b;
    }

    /** Gorizontal aylantiriladigan "chip"lar qatori. */
    LinearLayout chips(ViewGroup p) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(r);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        p.addView(hs, lp);
        return r;
    }

    TextView chip(LinearLayout r, String text, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(ACCENT);
        t.setBackground(round(ACCENT_SOFT, 18, 0));
        t.setPadding(dp(12), dp(7), dp(12), dp(7));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(6);
        r.addView(t, lp);
        return t;
    }

    Spinner spinner(ViewGroup p, List<?> items) {
        Spinner s = new Spinner(this);
        ArrayAdapter<?> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        p.addView(s, new LinearLayout.LayoutParams(-1, dp(48)));
        return s;
    }

    interface IntFn { String f(int v); }

    SeekBar slider(ViewGroup p, String name, int max, int val, IntFn fmt, TextView[] lblOut, Runnable onChange) {
        TextView l = label(p, "", 14, TEXT);
        l.setPadding(0, dp(8), 0, 0);
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(val);
        l.setText(name + ": " + fmt.f(val));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int v, boolean u) {
                l.setText(name + ": " + fmt.f(v));
                if (onChange != null) onChange.run();
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        p.addView(s);
        if (lblOut != null) lblOut[0] = l;
        return s;
    }

    ProgressBar progress(ViewGroup p, boolean determinate) {
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setIndeterminate(!determinate);
        pb.setMax(1000);
        pb.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        p.addView(pb, lp);
        return pb;
    }

    TextView status(ViewGroup p) {
        TextView t = label(p, "", 14, MUTED);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, dp(4));
        return t;
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    /** Xatoni foydalanuvchiga tushunarli matnga aylantiradi. */
    static String err(Throwable e) {
        for (Throwable x = e; x != null; x = x.getCause()) {
            if (x instanceof OutOfMemoryError) return "Telefon xotirasi yetmadi. Qisqaroq matn yoki fayl bilan urinib ko'ring.";
            if (x instanceof java.net.UnknownHostException || x instanceof java.net.ConnectException
                    || x instanceof java.net.NoRouteToHostException) return "Internet aloqasi yo'q. Ulanishni tekshiring.";
            if (x instanceof java.net.SocketTimeoutException) return "Server javob bermadi (vaqt tugadi). Internetni tekshirib, qayta urinib ko'ring.";
            if (x instanceof javax.net.ssl.SSLException) return "Xavfsiz ulanish o'rnatilmadi. Internetni va telefon sanasi/vaqtini tekshiring.";
            if (x instanceof Eleven.ApiException) break;
        }
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }

    void setStatus(TextView t, String s, boolean error) {
        t.setText(s);
        t.setTextColor(error ? DANGER : MUTED);
    }

    // =================================================================== Tab bar

    View buildTabBar() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFillViewport(true);
        hs.setBackgroundColor(CARD);
        hs.setElevation(dp(8));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(bar, new FrameLayout.LayoutParams(-2, -1));
        String[] icons = {"🎙", "🎬", "🔔", "📁", "🎤", "⚙️", "🤖", "🎛"};
        String[] names = {"Ovoz", "Video", "Effekt", "Tarix", "Yozish", "Sozlama", "Avto video", "Studiya"};
        int[] order = {0, TAB_AUTO, TAB_STUDIO, 1, 2, 3, 4, TAB_SETTINGS};
        int w = Math.max(dp(62), getResources().getDisplayMetrics().widthPixels / 6);
        for (int i : order) {
            TextView t = new TextView(this);
            t.setText(icons[i] + "\n" + names[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(11);
            t.setSingleLine(false);
            final int k = i;
            t.setOnClickListener(v -> showTab(k));
            bar.addView(t, new LinearLayout.LayoutParams(w, -1));
            tabs[i] = t;
        }
        return hs;
    }

    void showTab(int k) {
        if (k != 4 && recordPage != null) recordPage.onHide();
        for (int i = 0; i < TABS; i++) {
            pages[i].setVisibility(i == k ? View.VISIBLE : View.GONE);
            tabs[i].setTextColor(i == k ? ACCENT : MUTED);
            tabs[i].setTypeface(i == k ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        if (k == 3) refreshHistory();
        if (k == TAB_AUTO) autoPage.onShow(); else if (autoPage != null) autoPage.onHide();
        if (k == TAB_STUDIO) studioPage.onShow(); else if (studioPage != null) studioPage.onHide();
        if (k != 1) {
            if (vPreview != null) vPreview.pause();
            if (vResultView != null) vResultView.pause();
        }
    }

    // =================================================================== 1. OVOZ (TTS)

    View buildTts() {
        LinearLayout p = column();
        header(p, "O'zbek Ovoz", "Matnni tabiiy o'zbekcha ovozga aylantiring");

        LinearLayout c = card(p);
        bold(c, "Ovoz manbai");
        srcSp = spinner(c, Arrays.asList("📴 Mening ovozim (internetsiz)", "☁ ElevenLabs (internet + API kalit)"));
        localBox = new LinearLayout(this);
        localBox.setOrientation(LinearLayout.VERTICAL);
        c.addView(localBox);
        localModelLbl = label(localBox, "", 12, MUTED);
        updateLocalLabel();
        sbLocalSpeed = slider(localBox, "Tezlik", 60, prefs.getInt("lspeed", 30),
                v -> String.format(Locale.US, "%.2fx", 0.7 + v / 100.0), null,
                () -> prefs.edit().putInt("lspeed", sbLocalSpeed.getProgress()).apply());
        elevenBox = new LinearLayout(this);
        elevenBox.setOrientation(LinearLayout.VERTICAL);
        c.addView(elevenBox);
        bold(elevenBox, "Ovoz").setPadding(0, dp(8), 0, 0);
        LinearLayout r = row(elevenBox);
        voiceSp = new Spinner(this);
        r.addView(voiceSp, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button prev = button(null, "▶ Namuna", false, v -> previewVoice(v));
        r.addView(prev, new LinearLayout.LayoutParams(-2, dp(40)));
        voiceHint = label(elevenBox, "Ovozlar yuklanmagan. Sozlama bo'limida API kalitini kiriting.", 12, MUTED);
        LinearLayout r2 = row(elevenBox);
        TextView reload = label(r2, "↻ Ovozlarni yangilash", 13, ACCENT);
        reload.setPadding(0, dp(4), 0, dp(4));
        reload.setOnClickListener(v -> loadVoices(true));
        voiceSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                if (pos < voices.size()) prefs.edit().putString("voice", voices.get(pos).id).apply();
            }
            public void onNothingSelected(AdapterView<?> a) {}
        });

        TextView ml = bold(elevenBox, "Model");
        ml.setPadding(0, dp(8), 0, 0);
        modelSp = spinner(elevenBox, Arrays.asList(Eleven.MODELS));
        modelSp.setSelection(prefs.getInt("model", 0));
        modelSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> a, View v, int pos, long id) { prefs.edit().putInt("model", pos).apply(); updateCounter(); }
            public void onNothingSelected(AdapterView<?> a) {}
        });

        TextView toggle = label(elevenBox, "⚙ Ovoz sozlamalari ▾", 14, ACCENT);
        toggle.setPadding(0, dp(10), 0, dp(4));
        settingsBox = new LinearLayout(this);
        settingsBox.setOrientation(LinearLayout.VERTICAL);
        settingsBox.setVisibility(View.GONE);
        elevenBox.addView(settingsBox);
        srcSp.setSelection(prefs.getInt("src", 0));
        srcSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> a, View v, int pos, long id) { prefs.edit().putInt("src", pos).apply(); applySource(); }
            public void onNothingSelected(AdapterView<?> a) {}
        });
        applySource();
        toggle.setOnClickListener(v -> {
            boolean show = settingsBox.getVisibility() != View.VISIBLE;
            settingsBox.setVisibility(show ? View.VISIBLE : View.GONE);
            toggle.setText(show ? "⚙ Ovoz sozlamalari ▴" : "⚙ Ovoz sozlamalari ▾");
        });
        label(settingsBox, "Eleven v3 da barqarorlik 3 darajada ishlaydi (ijodiy / tabiiy / barqaror), uslub va tezlik e'tiborga olinmaydi.", 12, MUTED);
        Runnable save = this::saveVoiceSettings;
        sbStab = slider(settingsBox, "Barqarorlik", 100, prefs.getInt("stab", 50), v -> v < 25 ? v + "% (ijodiy, emotsional)" : v < 75 ? v + "% (tabiiy)" : v + "% (barqaror, bir xil)", null, save);
        sbSim = slider(settingsBox, "Ovozga o'xshashlik", 100, prefs.getInt("sim", 75), v -> v + "%", null, save);
        sbStyle = slider(settingsBox, "Uslub kuchi", 100, prefs.getInt("style", 0), v -> v + "%", null, save);
        sbSpeed = slider(settingsBox, "Tezlik", 50, prefs.getInt("speed", 30), v -> String.format(Locale.US, "%.2fx", 0.7 + v / 100.0), null, save);
        cbBoost = new CheckBox(this);
        cbBoost.setText("Speaker boost (ovozga yanada o'xshash)");
        cbBoost.setChecked(prefs.getBoolean("boost", true));
        cbBoost.setOnCheckedChangeListener((x, y) -> saveVoiceSettings());
        settingsBox.addView(cbBoost);
        button(settingsBox, "Standart sozlamalarga qaytarish", false, v -> {
            sbStab.setProgress(50); sbSim.setProgress(75); sbStyle.setProgress(0); sbSpeed.setProgress(30); cbBoost.setChecked(true);
        });

        // Matn
        LinearLayout t = card(p);
        textIn = new EditText(this);
        textIn.setHint("Matnni shu yerga yozing yoki joylang…");
        textIn.setMinLines(6);
        textIn.setGravity(Gravity.TOP);
        textIn.setTextSize(17);
        textIn.setBackground(null);
        textIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        textIn.setText(prefs.getString("draft", ""));
        t.addView(textIn, new LinearLayout.LayoutParams(-1, -2));
        counter = label(t, "", 12, MUTED);
        textIn.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) { updateCounter(); prefs.edit().putString("draft", e.toString()).apply(); }
        });
        updateCounter();

        LinearLayout tools = chips(t);
        chip(tools, "✨ Tayyorlash", v -> {
            String s = UzText.prepare(textIn.getText().toString());
            textIn.setText(s);
            toast("Raqamlar so'zga aylantirildi, oʻ/gʻ belgilar to'g'rilandi");
        });
        chip(tools, "Lotin → Кирилл", v -> textIn.setText(UzText.latinToCyrillic(textIn.getText().toString())));
        chip(tools, "Кирилл → Lotin", v -> textIn.setText(UzText.cyrillicToLatin(textIn.getText().toString())));
        chip(tools, "📋 Joylash", v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence s = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                insert(s.toString());
            }
        });
        chip(tools, "🗑 Tozalash", v -> textIn.setText(""));
        pauseChip = chip(tools, "⏸ Pauza", v -> insert(" [pauza] "));

        tagsLbl = label(t, "Emotsiya va pauza (Eleven v3):", 12, MUTED);
        tagsLbl.setPadding(0, dp(8), 0, 0);
        LinearLayout tags = chips(t);
        tagsRow = (View) tags.getParent();
        String[][] tg = {{"⏸ Pauza", " … "}, {"🤫 Pichirlash", "[whispers] "}, {"😄 Kulgi", "[laughs] "},
                {"😮‍💨 Xo'rsinish", "[sighs] "}, {"🤩 Hayajon", "[excited] "}, {"😢 G'amgin", "[sad] "},
                {"😠 Jahl", "[angry] "}, {"🤔 O'ylanish", "[thoughtful] "}, {"📢 Baqirish", "[shouting] "}};
        for (String[] x : tg) chip(tags, x[0], v -> insert(x[1]));

        button(p, "🔊  Ovozga aylantirish", true, v -> generateTts());
        ttsProgress = progress(p, true);
        ttsStatus = status(p);

        ttsResult = card(p);
        ttsResult.setVisibility(View.GONE);
        ttsResultTitle = bold(ttsResult, "Natija");
        LinearLayout rr = row(ttsResult);
        ttsPlay = rowButton(rr, "▶ Tinglash", v -> togglePlay(v, lastTts));
        rowButton(rr, "💾 Saqlash", v -> exportAudio(lastTts));
        LinearLayout rr2 = row(ttsResult);
        rowButton(rr2, "📤 Ulashish", v -> shareAudio(lastTts));
        rowButton(rr2, "🎬 Videoga ulash", v -> useForVideo(lastTts));
        applySource();
        return p;
    }

    void insert(String s) {
        int a = Math.max(0, textIn.getSelectionStart()), b = Math.max(0, textIn.getSelectionEnd());
        textIn.getText().replace(Math.min(a, b), Math.max(a, b), s);
    }

    void updateCounter() {
        if (counter == null) return;
        String s = textIn.getText().toString();
        Eleven.Model m = Eleven.MODELS[Math.max(0, modelSp == null ? 0 : modelSp.getSelectedItemPosition())];
        int parts = s.trim().isEmpty() || offline() ? 0 : UzText.split(s, m.maxChars).size();
        counter.setText(s.length() + " belgi  •  ~" + Pcm.fmtTime(UzText.estimateSeconds(s)).replaceAll("\\.\\d$", "")
                + (parts > 1 ? "  •  " + parts + " bo'lakda yaratiladi" : ""));
    }

    void saveVoiceSettings() {
        prefs.edit().putInt("stab", sbStab.getProgress()).putInt("sim", sbSim.getProgress())
                .putInt("style", sbStyle.getProgress()).putInt("speed", sbSpeed.getProgress())
                .putBoolean("boost", cbBoost.isChecked()).apply();
    }

    Eleven.Settings voiceSettings() {
        Eleven.Settings s = new Eleven.Settings();
        s.stability = sbStab.getProgress() / 100f;
        s.similarity = sbSim.getProgress() / 100f;
        s.style = sbStyle.getProgress() / 100f;
        s.speed = 0.7f + sbSpeed.getProgress() / 100f;
        s.speakerBoost = cbBoost.isChecked();
        return s;
    }

    void loadVoices(boolean userAsked) {
        if (key().isEmpty()) { if (userAsked) { toast("Avval API kalitini kiriting"); showTab(TAB_SETTINGS); } return; }
        voiceHint.setText("Ovozlar yuklanmoqda…");
        Eleven api = new Eleven(key());
        bg.execute(() -> {
            try {
                List<Eleven.Voice> vs = api.voices();
                ui.post(() -> setVoices(vs));
            } catch (Throwable e) {
                ui.post(() -> voiceHint.setText("Ovozlarni yuklab bo'lmadi: " + err(e)));
            }
        });
    }

    void setVoices(List<Eleven.Voice> vs) {
        voices = vs;
        ArrayAdapter<Eleven.Voice> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, vs);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        voiceSp.setAdapter(a);
        String saved = prefs.getString("voice", "");
        int sel = -1;
        for (int i = 0; i < vs.size(); i++) if (vs.get(i).id.equals(saved)) sel = i;
        if (sel < 0) for (int i = 0; i < vs.size(); i++) if (vs.get(i).info.startsWith("ayol")) { sel = i; break; }
        if (sel >= 0) voiceSp.setSelection(sel);
        if (studioPage != null) studioPage.onShow();
        voiceHint.setText(vs.size() + " ta ovoz. “▶ Namuna” bilan tinglab ko'ring. Ko'proq ovozni elevenlabs.io Voice Library'dan “My Voices” ga qo'shing.");
    }

    Eleven.Voice selectedVoice() {
        int i = voiceSp.getSelectedItemPosition();
        return i >= 0 && i < voices.size() ? voices.get(i) : null;
    }

    void previewVoice(View btn) {
        Eleven.Voice v = selectedVoice();
        if (v == null || v.previewUrl == null || v.previewUrl.isEmpty()) { toast("Namuna mavjud emas"); return; }
        if (playingBtn == btn) { stopPlayer(); return; }
        stopPlayer();
        try {
            player = new MediaPlayer();
            player.setDataSource(v.previewUrl);
            player.setOnPreparedListener(MediaPlayer::start);
            player.setOnCompletionListener(m -> stopPlayer());
            player.setOnErrorListener((m, a, b) -> { stopPlayer(); toast("Namunani ochib bo'lmadi"); return true; });
            player.prepareAsync();
            markPlaying(btn);
            toast("Namuna inglizcha bo'lishi mumkin — ovoz tembrini baholang");
        } catch (Exception e) { toast("Xato: " + e.getMessage()); }
    }

    void generateTts() {
        if (busy) return;
        String text = textIn.getText().toString().trim();
        if (text.isEmpty()) { setStatus(ttsStatus, "Matn kiriting", true); return; }
        if (offline()) { generateLocal(text); return; }
        if (key().isEmpty()) { toast("Avval API kalitini kiriting"); showTab(TAB_SETTINGS); return; }
        Eleven.Voice v = selectedVoice();
        if (v == null) { setStatus(ttsStatus, "Ovoz tanlanmagan. ↻ Ovozlarni yangilash ni bosing.", true); return; }
        Eleven.Model m = Eleven.MODELS[modelSp.getSelectedItemPosition()];
        Eleven.Settings s = voiceSettings();
        Eleven api = new Eleven(key());
        String sendText = Local.PAUSE.matcher(text).replaceAll(" … ");   // [pauza] → Eleven tushunadigan pauza
        busy = true;
        stopPlayer();
        ttsProgress.setVisibility(View.VISIBLE);
        ttsProgress.setIndeterminate(true);
        setStatus(ttsStatus, "Ovoz yaratilmoqda…", false);
        bg.execute(() -> {
            try {
                float[] pcm = api.tts(v.id, m, sendText, s, (done, total) -> ui.post(() -> {
                    if (total > 1) {
                        ttsProgress.setIndeterminate(false);
                        ttsProgress.setProgress(done * 1000 / total);
                        setStatus(ttsStatus, "Ovoz yaratilmoqda… " + done + "/" + total + " bo'lak", false);
                    }
                }));
                Store.Item it = Store.add(this, pcm, "tts", text, v.name);
                ui.post(() -> {
                    lastTts = it;
                    ttsResultTitle.setText("Natija  •  " + v.name + "  •  " + Pcm.fmtTime(it.sec));
                    ttsResult.setVisibility(View.VISIBLE);
                    setStatus(ttsStatus, "Tayyor! Tarixga saqlandi.", false);
                    ttsStatus.setTextColor(OK);
                    togglePlay(ttsPlay, it);
                });
            } catch (Throwable e) {
                ui.post(() -> setStatus(ttsStatus, err(e), true));
            } finally {
                ui.post(() -> { busy = false; ttsProgress.setVisibility(View.GONE); });
            }
        });
    }

    void applySource() {
        boolean off = offline();
        if (localBox != null) localBox.setVisibility(off ? View.VISIBLE : View.GONE);
        if (elevenBox != null) elevenBox.setVisibility(off ? View.GONE : View.VISIBLE);
        // Emotsiya teglari faqat Eleven v3 uchun; internetsiz rejimda o'rniga "⏸ Pauza" ([pauza])
        if (tagsLbl != null) tagsLbl.setVisibility(off ? View.GONE : View.VISIBLE);
        if (tagsRow != null) tagsRow.setVisibility(off ? View.GONE : View.VISIBLE);
        if (pauseChip != null) pauseChip.setVisibility(off ? View.VISIBLE : View.GONE);
        updateCounter();
    }

    void updateLocalLabel() {
        String s = Local.hasCustom(this) ? "Yangilangan model ishlatilmoqda (Sozlamalardan yuklangan)." : "Ilova ichidagi model ishlatilmoqda.";
        if (localModelLbl != null) localModelLbl.setText("Sizning ovozingiz, butunlay telefonda ishlaydi — internet va API kalit kerak emas. " + s);
        if (modelStatus != null) modelStatus.setText(s);
    }

    void generateLocal(String text) {
        float speed = 0.7f + sbLocalSpeed.getProgress() / 100f;
        busy = true;
        stopPlayer();
        ttsProgress.setVisibility(View.VISIBLE);
        ttsProgress.setIndeterminate(true);
        setStatus(ttsStatus, "Ovoz yaratilmoqda (internetsiz)…", false);
        bg.execute(() -> {
            try {
                float[] pcm = Local.tts(this, text, speed, (done, total) -> ui.post(() -> {
                    if (total > 1) {
                        ttsProgress.setIndeterminate(false);
                        ttsProgress.setProgress(done * 1000 / total);
                        setStatus(ttsStatus, "Ovoz yaratilmoqda… " + done + "/" + total + " gap (internetsiz)", false);
                    }
                }));
                Store.Item it = Store.add(this, pcm, "tts", text, "Mening ovozim");
                ui.post(() -> {
                    lastTts = it;
                    ttsResultTitle.setText("Natija  •  Mening ovozim  •  " + Pcm.fmtTime(it.sec));
                    ttsResult.setVisibility(View.VISIBLE);
                    setStatus(ttsStatus, "Tayyor! Tarixga saqlandi.", false);
                    ttsStatus.setTextColor(OK);
                    togglePlay(ttsPlay, it);
                });
            } catch (Throwable e) {
                ui.post(() -> setStatus(ttsStatus, "Xato: " + err(e), true));
            } finally {
                ui.post(() -> { busy = false; ttsProgress.setVisibility(View.GONE); });
            }
        });
    }

    void pickModel() {
        if (busy) { toast("Hozir boshqa ish bajarilmoqda — tugashini kuting"); return; }
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try { startActivityForResult(i, REQ_MODEL); } catch (Exception e) { toast("Fayl tanlab bo'lmadi: " + e.getMessage()); }
    }

    void importModel(Uri u) {
        if (busy) { toast("Hozir boshqa ish bajarilmoqda — tugashini kuting"); return; }
        busy = true;
        modelStatus.setText("Model o'rnatilmoqda va tekshirilmoqda… (1–2 daqiqa)");
        bg.execute(() -> {
            try {
                Local.importModel(this, u);
                ui.post(() -> { updateLocalLabel(); toast("✅ Yangi model o'rnatildi"); });
            } catch (Throwable e) {
                ui.post(() -> { updateLocalLabel(); modelStatus.setText("❌ " + err(e)); });
            } finally {
                ui.post(() -> busy = false);
            }
        });
    }

    // =================================================================== Pleyer

    void togglePlay(View btn, Store.Item it) {
        if (it == null) return;
        if (btn != null && playingBtn == btn) { stopPlayer(); return; }
        stopPlayer();
        try {
            player = new MediaPlayer();
            player.setDataSource(it.wav.getAbsolutePath());
            player.setOnCompletionListener(m -> stopPlayer());
            player.prepare();
            player.start();
            markPlaying(btn);
        } catch (Exception e) { toast("Ijro etib bo'lmadi: " + e.getMessage()); }
    }

    void markPlaying(View btn) {
        playingBtn = btn;
        if (btn instanceof TextView) {
            TextView t = (TextView) btn;
            t.setTag(R.id.orig_text, t.getText());
            t.setText("⏹ To'xtatish");
        }
    }

    void stopPlayer() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            player.release();
            player = null;
        }
        if (playingBtn instanceof TextView) {
            Object old = playingBtn.getTag(R.id.orig_text);
            if (old instanceof CharSequence) ((TextView) playingBtn).setText((CharSequence) old);
        }
        playingBtn = null;
    }

    // =================================================================== Eksport

    String safeName(Store.Item it, String ext) {
        String base = it.title.replaceAll("[^\\p{L}\\p{N} ]", "").trim();
        if (base.length() > 30) base = base.substring(0, 30).trim();
        if (base.isEmpty()) base = it.kind;
        return base.replace(' ', '_') + "_" + new SimpleDateFormat("MMdd_HHmmss", Locale.US).format(new Date(it.time)) + ext;
    }

    boolean needLegacyPermission() {
        if (Build.VERSION.SDK_INT >= 29 || Build.VERSION.SDK_INT < 23) return false;
        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) return false;
        requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_PERM);
        toast("Saqlash uchun ruxsat bering va qayta bosing");
        return true;
    }

    void exportAudio(Store.Item it) {
        if (it == null || needLegacyPermission()) return;
        String[] opts = {"M4A (kichik hajm, hamma joyda ochiladi)", "WAV (siqilmagan, eng yuqori sifat)"};
        new AlertDialog.Builder(this).setTitle("Qaysi formatda saqlansin?").setItems(opts, (d, w) -> bg.execute(() -> {
            try {
                String path;
                if (w == 0) {
                    File f = Store.cache(this, "export.m4a");
                    Codec.writeM4a(Pcm.readWav(it.wav), f);
                    path = Store.saveToPublic(this, f, safeName(it, ".m4a"), "audio/mp4", false);
                } else {
                    path = Store.saveToPublic(this, it.wav, safeName(it, ".wav"), "audio/wav", false);
                }
                String p = path;
                ui.post(() -> toast("Saqlandi: " + p));
            } catch (Throwable e) {
                ui.post(() -> toast("Saqlab bo'lmadi: " + err(e)));
            }
        })).show();
    }

    void shareAudio(Store.Item it) {
        if (it == null) return;
        bg.execute(() -> {
            try {
                File f = Store.cache(this, safeName(it, ".m4a"));
                Codec.writeM4a(Pcm.readWav(it.wav), f);
                ui.post(() -> shareFile(f, "audio/mp4"));
            } catch (Throwable e) { ui.post(() -> toast("Xato: " + err(e))); }
        });
    }

    void shareFile(File f, String mime) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType(mime);
        i.putExtra(Intent.EXTRA_STREAM, Store.shareUri(this, f));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i, "Ulashish"));
    }

    // =================================================================== 2. VIDEO

    View buildVideo() {
        LinearLayout p = column();
        header(p, "Ovozni videoga ulash", "Ovoz va video uzunligi avtomatik moslashtiriladi");

        LinearLayout a = card(p);
        bold(a, "1. Ovoz");
        vAudioLbl = label(a, "Tanlanmagan", 14, MUTED);
        LinearLayout ar = row(a);
        rowButton(ar, "📁 Tarixdan", v -> pickFromHistory());
        rowButton(ar, "📂 Fayldan", v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("audio/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i, "Audio tanlang"), REQ_AUDIO);
        });

        LinearLayout vc = card(p);
        bold(vc, "2. Video");
        vVideoLbl = label(vc, "Tanlanmagan", 14, MUTED);
        vPreview = new VideoView(this);
        vPreview.setVisibility(View.GONE);
        vPreview.setOnPreparedListener(mp -> { mp.setVolume(0.6f, 0.6f); mp.setLooping(false); });
        vPreview.setOnClickListener(v -> { if (vPreview.isPlaying()) vPreview.pause(); else vPreview.start(); });
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-1, dp(220));
        vlp.topMargin = dp(8);
        vc.addView(vPreview, vlp);
        button(vc, "🎬 Video tanlash", false, v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("video/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(Intent.createChooser(i, "Video tanlang"), REQ_VIDEO);
        });
        vTranscribe = button(vc, "📝 Videodagi nutqni matnga aylantirish (dublyaj)", false, v -> transcribeVideo());

        LinearLayout an = card(p);
        bold(an, "3. Tahlil va moslash");
        vAnalysis = label(an, "Ovoz va videoni tanlang — tahlil shu yerda chiqadi.", 14, TEXT);
        vAnalysis.setPadding(dp(10), dp(8), dp(10), dp(8));
        vAnalysis.setBackground(round(0xFFF6F8FB, 10, 0));
        vWarn = label(an, "", 13, DANGER);
        TextView ml = bold(an, "Moslash rejimi");
        ml.setPadding(0, dp(10), 0, 0);
        vMode = spinner(an, Arrays.asList(VideoMerger.MODE_NAMES));
        vMode.setSelection(prefs.getInt("vmode", 0));
        vMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> x, View y, int pos, long id) { prefs.edit().putInt("vmode", pos).apply(); updateAnalysis(); }
            public void onNothingSelected(AdapterView<?> x) {}
        });
        TextView[] o = new TextView[1];
        vOffset = slider(an, "Ovoz boshlanishi", 130, 30, v -> {
            double s = (v - 30) / 10.0;
            return (s >= 0 ? "+" : "") + String.format(Locale.US, "%.1f s", s) + (s > 0 ? " (ovoz kechroq boshlanadi)" : s < 0 ? " (ovoz boshi kesiladi)" : "");
        }, o, this::updateAnalysis);
        vOffsetLbl = o[0];
        vTrim = new CheckBox(this);
        vTrim.setText("Ovoz boshi va oxiridagi jimlikni olib tashlash");
        vTrim.setChecked(true);
        vTrim.setOnCheckedChangeListener((x, y) -> updateAnalysis());
        an.addView(vTrim);
        vVoiceVol = slider(an, "Ovoz balandligi", 200, 100, v -> v + "%", o, null);
        vVoiceVolLbl = o[0];
        vOrigVol = slider(an, "Videoning asl ovozi (fon)", 100, prefs.getInt("origvol", 15), v -> v == 0 ? "o'chirilgan" : v + "%", o,
                () -> prefs.edit().putInt("origvol", vOrigVol.getProgress()).apply());
        vOrigVolLbl = o[0];
        vDuck = new CheckBox(this);
        vDuck.setText("Gapirganda fon ovozini avtomatik pasaytirish");
        vDuck.setChecked(true);
        an.addView(vDuck);

        vMake = button(p, "🎬  Videoni yaratish", true, v -> makeVideo());
        vProgress = progress(p, true);
        vStatus = status(p);

        vResult = card(p);
        vResult.setVisibility(View.GONE);
        bold(vResult, "Tayyor video");
        vResultView = new VideoView(this);
        vResultView.setOnClickListener(v -> { if (vResultView.isPlaying()) vResultView.pause(); else vResultView.start(); });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, dp(240));
        rlp.topMargin = dp(8);
        vResult.addView(vResultView, rlp);
        LinearLayout rr = row(vResult);
        rowButton(rr, "▶ Ko'rish", v -> { vResultView.seekTo(0); vResultView.start(); });
        rowButton(rr, "💾 Galereyaga", v -> saveVideo());
        LinearLayout rr2 = row(vResult);
        rowButton(rr2, "📤 Ulashish", v -> { if (lastVideo != null) shareFile(lastVideo, "video/mp4"); });
        rowButton(rr2, "↗ Boshqa ilovada", v -> {
            if (lastVideo == null) return;
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(Store.shareUri(this, lastVideo), "video/mp4");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { startActivity(i); } catch (Exception e) { toast("Video pleyer topilmadi"); }
        });
        return p;
    }

    void useForVideo(Store.Item it) {
        if (it == null) return;
        stopPlayer();
        showTab(1);
        loadVideoAudio(it);
    }

    void loadVideoAudio(Store.Item it) {
        vAudioLbl.setText("Yuklanmoqda…");
        bg.execute(() -> {
            try {
                float[] pcm = Pcm.readWav(it.wav);
                double trimmed = Pcm.seconds(Pcm.trimSilence(pcm, -45, 60));
                ui.post(() -> {
                    videoAudio = it;
                    videoAudioPcm = pcm;
                    videoAudioTrimmedSec = trimmed;
                    String t = it.title.length() > 50 ? it.title.substring(0, 50) + "…" : it.title;
                    vAudioLbl.setText("✓ " + t + "\nUzunligi: " + Pcm.fmtTime(it.sec) + (it.voice.isEmpty() ? "" : "  •  " + it.voice));
                    vAudioLbl.setTextColor(TEXT);
                    updateAnalysis();
                });
            } catch (Throwable e) {
                ui.post(() -> vAudioLbl.setText("Xato: " + err(e)));
            }
        });
    }

    void pickFromHistory() {
        List<Store.Item> items = Store.list(this);
        if (items.isEmpty()) { toast("Tarix bo'sh. Avval ovoz yarating."); return; }
        String[] names = new String[items.size()];
        SimpleDateFormat df = new SimpleDateFormat("dd.MM HH:mm", Locale.US);
        for (int i = 0; i < items.size(); i++) {
            Store.Item it = items.get(i);
            String t = it.title.length() > 40 ? it.title.substring(0, 40) + "…" : it.title;
            names[i] = t + "\n" + Pcm.fmtTime(it.sec) + " • " + df.format(new Date(it.time));
        }
        new AlertDialog.Builder(this).setTitle("Ovozni tanlang").setItems(names, (d, w) -> loadVideoAudio(items.get(w))).show();
    }

    VideoMerger.Opts videoOpts() {
        VideoMerger.Opts o = new VideoMerger.Opts();
        o.mode = vMode.getSelectedItemPosition();
        o.offsetSec = (vOffset.getProgress() - 30) / 10.0;
        o.trimSilence = vTrim.isChecked();
        o.voiceVolume = vVoiceVol.getProgress() / 100f;
        o.origVolume = vOrigVol.getProgress() / 100f;
        o.duck = vDuck.isChecked();
        return o;
    }

    void updateAnalysis() {
        if (vAnalysis == null) return;
        if (videoAudio == null || videoInfo == null) {
            vAnalysis.setText(videoAudio == null && videoInfo == null ? "Ovoz va videoni tanlang — tahlil shu yerda chiqadi."
                    : videoAudio == null ? "Endi ovozni tanlang." : "Endi videoni tanlang.");
            vWarn.setText("");
            return;
        }
        VideoMerger.Opts o = videoOpts();
        double voiceSec = o.trimSilence ? videoAudioTrimmedSec : videoAudio.sec;
        if (o.offsetSec < 0) { voiceSec = Math.max(0, voiceSec + o.offsetSec); o.offsetSec = 0; }
        VideoMerger.Plan pl = VideoMerger.plan(voiceSec, videoInfo.durationSec, o);
        vAnalysis.setText(pl.report);
        vWarn.setText(pl.warning == null ? "" : "⚠ " + pl.warning);
    }

    String fileName(Uri u) {
        try (Cursor c = getContentResolver().query(u, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) return c.getString(i);
            }
        } catch (Exception ignored) {}
        String s = u.getLastPathSegment();
        return s == null ? "fayl" : s;
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == AutoPage.REQ_SCENE_IMG || req == AutoPage.REQ_MUSIC) { autoPage.onResult(req, data); return; }
        if (req >= StudioPage.REQ_CLONE && req <= StudioPage.REQ_SRT) { studioPage.onResult(req, data); return; }
        if (data.getData() == null) return;
        Uri u = data.getData();
        if (req == REQ_MODEL) { importModel(u); return; }
        try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
        if (req == REQ_VIDEO) {
            String name = fileName(u);
            vVideoLbl.setText("Tahlil qilinmoqda…");
            bg.execute(() -> {
                try {
                    VideoMerger.VideoInfo vi = VideoMerger.probe(this, u);
                    ui.post(() -> {
                        videoUri = u;
                        videoInfo = vi;
                        String res2 = vi.width > 0 ? ((vi.rotation % 180 == 0) ? vi.width + "×" + vi.height : vi.height + "×" + vi.width) : "";
                        vVideoLbl.setText("✓ " + name + "\n" + Pcm.fmtTime(vi.durationSec) + "  •  " + res2
                                + (vi.fps > 0 ? "  •  " + Math.round(vi.fps) + " fps" : "")
                                + "  •  " + (vi.hasAudio ? "ovozli" : "ovozsiz"));
                        vVideoLbl.setTextColor(TEXT);
                        vPreview.setVisibility(View.VISIBLE);
                        vPreview.setVideoURI(u);
                        vPreview.seekTo(1);
                        updateAnalysis();
                    });
                } catch (Throwable e) {
                    ui.post(() -> { vVideoLbl.setText("Xato: " + err(e)); vVideoLbl.setTextColor(DANGER); });
                }
            });
        } else if (req == REQ_AUDIO) {
            String name = fileName(u);
            vAudioLbl.setText("Audio o'qilmoqda…");
            bg.execute(() -> {
                try {
                    float[] pcm = Codec.decodeAudio(this, u, null);
                    if (pcm == null || pcm.length == 0) throw new Exception("Faylda ovoz topilmadi");
                    Store.Item it = Store.add(this, pcm, "fayl", name, "");
                    ui.post(() -> loadVideoAudio(it));
                } catch (Throwable e) {
                    ui.post(() -> vAudioLbl.setText("Xato: " + err(e)));
                }
            });
        }
    }

    void makeVideo() {
        if (busy) return;
        if (videoAudioPcm == null) { setStatus(vStatus, "Avval ovozni tanlang", true); return; }
        if (videoUri == null) { setStatus(vStatus, "Avval videoni tanlang", true); return; }
        busy = true;
        stopPlayer();
        vPreview.pause();
        VideoMerger.Opts o = videoOpts();
        float[] pcm = videoAudioPcm;
        Uri uri = videoUri;
        File out = Store.cache(this, "video_" + System.currentTimeMillis() + ".mp4");
        vProgress.setVisibility(View.VISIBLE);
        vProgress.setProgress(0);
        vMake.setEnabled(false);
        bg.execute(() -> {
            try {
                VideoMerger.Plan pl = VideoMerger.merge(this, uri, pcm, o, out, (msg, f) -> ui.post(() -> {
                    vProgress.setProgress((int) (f * 1000));
                    setStatus(vStatus, msg + "  " + Math.round(f * 100) + "%", false);
                }));
                ui.post(() -> {
                    if (lastVideo != null && !lastVideo.equals(out)) lastVideo.delete();
                    lastVideo = out;
                    vResult.setVisibility(View.VISIBLE);
                    vResultView.setVideoURI(Uri.fromFile(out));
                    vResultView.start();
                    setStatus(vStatus, "Tayyor! " + Pcm.fmtTime(pl.outSec) + " • " + (out.length() / 1024 / 1024.0 > 1
                            ? String.format(Locale.US, "%.1f MB", out.length() / 1048576.0) : (out.length() / 1024) + " KB"), false);
                    vStatus.setTextColor(OK);
                });
            } catch (Throwable e) {
                out.delete();
                String m = e instanceof OutOfMemoryError ? "Xotira yetmadi: qisqaroq video yoki fon ovozini o'chirib ko'ring." : err(e);
                ui.post(() -> setStatus(vStatus, "Xato: " + m, true));
            } finally {
                ui.post(() -> { busy = false; vProgress.setVisibility(View.GONE); vMake.setEnabled(true); });
            }
        });
    }

    void saveVideo() {
        if (lastVideo == null || needLegacyPermission()) return;
        File f = lastVideo;
        bg.execute(() -> {
            try {
                String name = "UzbekOvoz_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".mp4";
                String path = Store.saveToPublic(this, f, name, "video/mp4", true);
                ui.post(() -> toast("Galereyaga saqlandi: " + path));
            } catch (Throwable e) { ui.post(() -> toast("Saqlab bo'lmadi: " + err(e))); }
        });
    }

    void transcribeVideo() {
        if (videoUri == null) { toast("Avval videoni tanlang"); return; }
        if (key().isEmpty()) { toast("Avval API kalitini kiriting"); showTab(TAB_SETTINGS); return; }
        if (busy) return;
        String[] langs = {"O'zbek tili", "Rus tili", "Ingliz tili", "Avtomatik aniqlash"};
        String[] codes = {"uz", "ru", "en", null};
        new AlertDialog.Builder(this).setTitle("Videoda qaysi tilda gapirilgan?").setItems(langs, (d, w) -> {
            busy = true;
            Uri u = videoUri;
            Eleven api = new Eleven(key());
            vProgress.setVisibility(View.VISIBLE);
            vProgress.setProgress(0);
            setStatus(vStatus, "Videoning ovozi ajratilmoqda…", false);
            bg.execute(() -> {
                try {
                    float[] pcm = Codec.decodeAudio(this, u, f -> ui.post(() -> vProgress.setProgress((int) (f * 500))));
                    if (pcm == null) throw new Exception("Videoda ovoz yo'q");
                    File f = Store.cache(this, "stt.m4a");
                    Codec.writeM4a(pcm, f);
                    ui.post(() -> { vProgress.setProgress(600); setStatus(vStatus, "Nutq matnga aylantirilmoqda (bir necha daqiqa olishi mumkin)…", false); });
                    String text = api.transcribe(f, "audio/mp4", codes[w]);
                    f.delete();
                    ui.post(() -> {
                        if (text.isEmpty()) { setStatus(vStatus, "Nutq topilmadi", true); return; }
                        textIn.setText(text);
                        setStatus(vStatus, "Matn “Ovoz” bo'limiga joylandi.", false);
                        new AlertDialog.Builder(this).setTitle("Matn tayyor")
                                .setMessage("Videodagi nutq “Ovoz” bo'limiga joylandi. Uni tahrirlang yoki tarjima qiling, ovozga aylantiring, so'ng “🎬 Videoga ulash” ni bosing — video tanlangan holda qoladi.")
                                .setPositiveButton("Ovoz bo'limiga o'tish", (x, y) -> showTab(0)).show();
                    });
                } catch (Throwable e) {
                    ui.post(() -> setStatus(vStatus, "Xato: " + err(e), true));
                } finally {
                    ui.post(() -> { busy = false; vProgress.setVisibility(View.GONE); });
                }
            });
        }).show();
    }

    // =================================================================== 3. EFFEKT

    View buildSfx() {
        LinearLayout p = column();
        header(p, "Tovush effektlari", "Tasvirlab bering — sun'iy intellekt tovush yaratadi");
        LinearLayout c = card(p);
        bold(c, "Tavsif");
        label(c, "Inglizcha yozish eng yaxshi natija beradi. Tayyor misollardan birini tanlashingiz mumkin:", 12, MUTED);
        sfxIn = new EditText(this);
        sfxIn.setHint("masalan: heavy rain on a tin roof");
        sfxIn.setMinLines(3);
        sfxIn.setGravity(Gravity.TOP);
        c.addView(sfxIn, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout ch = chips(c);
        String[][] ex = {{"🌧 Yomg'ir", "heavy rain falling on a roof, calm ambience"}, {"⛈ Momaqaldiroq", "loud thunder rumbling during a storm"},
                {"👏 Qarsaklar", "large crowd applauding and cheering"}, {"🐦 Qushlar", "birds chirping in a forest in the morning"},
                {"🚗 Mashina", "car passing by on a busy city street"}, {"🚪 Eshik", "old wooden door creaking open slowly"},
                {"💥 Portlash", "cinematic explosion with debris falling"}, {"💨 O'tish (whoosh)", "fast cinematic whoosh transition"},
                {"😂 Kulgi", "audience laughing out loud"}, {"🌊 Dengiz", "ocean waves crashing on a sandy beach"},
                {"🔔 Bildirishnoma", "soft pleasant notification chime"}, {"🥁 Baraban", "dramatic drum roll ending with a cymbal crash"}};
        for (String[] x : ex) chip(ch, x[0], v -> sfxIn.setText(x[1]));
        TextView[] o = new TextView[1];
        sfxDur = slider(c, "Davomiyligi", 44, 0, v -> v == 0 ? "avtomatik" : String.format(Locale.US, "%.1f s", v / 2.0), o, null);
        sfxDurLbl = o[0];
        sfxInf = slider(c, "Tavsifga aniq rioya qilish", 100, 30, v -> v + "%", o, null);
        sfxInfLbl = o[0];
        sfxLoop = new CheckBox(this);
        sfxLoop.setText("🔁 Uzluksiz takrorlanadigan (loop) — fon uchun");
        c.addView(sfxLoop);

        button(p, "🔔  Effekt yaratish", true, v -> generateSfx());
        sfxProgress = progress(p, false);
        sfxStatus = status(p);
        sfxResult = card(p);
        sfxResult.setVisibility(View.GONE);
        sfxResultTitle = bold(sfxResult, "Natija");
        LinearLayout rr = row(sfxResult);
        sfxPlay = rowButton(rr, "▶ Tinglash", v -> togglePlay(v, lastSfx));
        rowButton(rr, "💾 Saqlash", v -> exportAudio(lastSfx));
        LinearLayout rr2 = row(sfxResult);
        rowButton(rr2, "📤 Ulashish", v -> shareAudio(lastSfx));
        rowButton(rr2, "🎬 Videoga ulash", v -> useForVideo(lastSfx));
        return p;
    }

    void generateSfx() {
        if (busy) return;
        String prompt = sfxIn.getText().toString().trim();
        if (prompt.isEmpty()) { setStatus(sfxStatus, "Tavsif yozing", true); return; }
        if (key().isEmpty()) { toast("Avval API kalitini kiriting"); showTab(TAB_SETTINGS); return; }
        busy = true;
        stopPlayer();
        float dur = sfxDur.getProgress() / 2f;
        float inf = sfxInf.getProgress() / 100f;
        boolean loop = sfxLoop.isChecked();
        Eleven api = new Eleven(key());
        sfxProgress.setVisibility(View.VISIBLE);
        setStatus(sfxStatus, "Effekt yaratilmoqda…", false);
        bg.execute(() -> {
            try {
                float[] pcm = api.soundEffect(prompt, dur, inf, loop);
                Store.Item it = Store.add(this, pcm, "effekt", prompt, "");
                ui.post(() -> {
                    lastSfx = it;
                    sfxResultTitle.setText("Natija  •  " + Pcm.fmtTime(it.sec));
                    sfxResult.setVisibility(View.VISIBLE);
                    setStatus(sfxStatus, "Tayyor! Tarixga saqlandi.", false);
                    sfxStatus.setTextColor(OK);
                    togglePlay(sfxPlay, it);
                });
            } catch (Throwable e) {
                ui.post(() -> setStatus(sfxStatus, err(e), true));
            } finally {
                ui.post(() -> { busy = false; sfxProgress.setVisibility(View.GONE); });
            }
        });
    }

    // =================================================================== 4. TARIX

    View buildHistory() {
        LinearLayout p = column();
        header(p, "Tarix", "Yaratilgan barcha ovozlar shu yerda saqlanadi");
        historyList = new LinearLayout(this);
        historyList.setOrientation(LinearLayout.VERTICAL);
        p.addView(historyList);
        return p;
    }

    void refreshHistory() {
        historyList.removeAllViews();
        List<Store.Item> items = Store.list(this);
        if (items.isEmpty()) { label(historyList, "Hozircha bo'sh.", 15, MUTED); return; }
        SimpleDateFormat df = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.US);
        for (Store.Item it : items) {
            LinearLayout c = card(historyList);
            String t = it.title.length() > 90 ? it.title.substring(0, 90) + "…" : it.title;
            TextView tt = label(c, t.isEmpty() ? "(nomsiz)" : t, 15, TEXT);
            tt.setMaxLines(3);
            String kind = it.kind.equals("tts") ? "🎙 Ovoz" : it.kind.equals("effekt") ? "🔔 Effekt" : "📂 Fayl";
            label(c, kind + "  •  " + Pcm.fmtTime(it.sec) + (it.voice.isEmpty() ? "" : "  •  " + it.voice) + "  •  " + df.format(new Date(it.time)), 12, MUTED);
            LinearLayout r = row(c);
            rowButton(r, "▶", v -> togglePlay(v, it));
            rowButton(r, "🎬", v -> useForVideo(it));
            rowButton(r, "⋯", v -> historyMenu(it));
        }
    }

    void historyMenu(Store.Item it) {
        String[] opts = {"💾 Saqlash", "📤 Ulashish", "📝 Matnni qayta ishlatish", "🗑 O'chirish"};
        new AlertDialog.Builder(this).setItems(opts, (d, w) -> {
            switch (w) {
                case 0: exportAudio(it); break;
                case 1: shareAudio(it); break;
                case 2:
                    if (it.kind.equals("effekt")) { sfxIn.setText(it.title); showTab(2); }
                    else { textIn.setText(it.title); showTab(0); }
                    break;
                case 3:
                    new AlertDialog.Builder(this).setMessage("O'chirilsinmi?").setPositiveButton("Ha", (x, y) -> {
                        stopPlayer();
                        Store.delete(it);
                        if (videoAudio != null && videoAudio.wav.equals(it.wav)) { videoAudio = null; videoAudioPcm = null; vAudioLbl.setText("Tanlanmagan"); }
                        refreshHistory();
                    }).setNegativeButton("Yo'q", null).show();
                    break;
            }
        }).show();
    }

    // =================================================================== 5. SOZLAMA

    View buildSettings() {
        LinearLayout p = column();
        header(p, "Sozlamalar", null);
        LinearLayout lm = card(p);
        bold(lm, "Internetsiz ovoz modeli");
        label(lm, "Modelni qayta o'qitgandan keyin yangi uz_UZ-ovoz-medium.onnx faylini (yoki uni ichiga olgan .zip ni) shu yerdan yuklang — ilovani qayta o'rnatish shart emas. Yuklangan model avval tekshiriladi; ishlamasa eski model qoladi.", 13, MUTED);
        modelStatus = label(lm, "", 13, TEXT);
        button(lm, "📥 Yangi model yuklash (.onnx)", true, v -> pickModel());
        button(lm, "↺ Asl modelga qaytarish", false, v -> {
            if (busy) { toast("Hozir boshqa ish bajarilmoqda — tugashini kuting"); return; }
            if (!Local.hasCustom(this)) { toast("Hozir asl model ishlatilmoqda"); return; }
            busy = true;
            bg.execute(() -> {
                Local.resetModel(this);
                ui.post(() -> { busy = false; updateLocalLabel(); toast("Asl model tiklandi"); });
            });
        });
        updateLocalLabel();
        LinearLayout c = card(p);
        bold(c, "ElevenLabs API kaliti");
        label(c, "1) elevenlabs.io saytida ro'yxatdan o'ting (bepul tarif bor)\n2) Profil → API Keys → Create API key\n3) Kalitni shu yerga joylang", 13, MUTED);
        keyIn = new EditText(this);
        keyIn.setHint("sk_…");
        keyIn.setSingleLine(true);
        keyIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyIn.setText(key());
        c.addView(keyIn, new LinearLayout.LayoutParams(-1, -2));
        CheckBox show = new CheckBox(this);
        show.setText("Kalitni ko'rsatish");
        show.setOnCheckedChangeListener((x, y) -> {
            keyIn.setInputType(InputType.TYPE_CLASS_TEXT | (y ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            keyIn.setSelection(keyIn.getText().length());
        });
        c.addView(show);
        button(c, "Saqlash va tekshirish", true, v -> saveKey());
        setStatus = status(c);

        LinearLayout g = card(p);
        bold(g, "Google Gemini kaliti (ixtiyoriy)");
        label(g, "“🤖 Avto video” ssenariy va rasmlarni bepul AI bilan kalitsiz ham yaratadi. Gemini kaliti bo'lsa, ssenariy sifatliroq va barqarorroq bo'ladi.\n1) aistudio.google.com saytiga Google hisobingiz bilan kiring\n2) “Get API key” → “Create API key”\n3) Kalitni shu yerga joylang", 13, MUTED);
        EditText gIn = new EditText(this);
        gIn.setHint("AIza…");
        gIn.setSingleLine(true);
        gIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        gIn.setText(prefs.getString("gkey", ""));
        g.addView(gIn, new LinearLayout.LayoutParams(-1, -2));
        TextView gSt = status(g);
        button(g, "Saqlash va tekshirish", false, v -> {
            String gk = gIn.getText().toString().trim();
            prefs.edit().putString("gkey", gk).apply();
            if (gk.isEmpty()) { setStatus(gSt, "Kalit o'chirildi — bepul AI ishlatiladi", false); return; }
            setStatus(gSt, "Tekshirilmoqda…", false);
            bg.execute(() -> {
                try {
                    new Ai(gk).text("Reply with one word: OK", false);
                    ui.post(() -> { setStatus(gSt, "✓ Gemini kaliti ishlayapti", false); gSt.setTextColor(OK); });
                } catch (Throwable e) { ui.post(() -> setStatus(gSt, err(e), true)); }
            });
        });

        LinearLayout u = card(p);
        bold(u, "Hisob");
        usageLbl = label(u, "—", 14, TEXT);
        button(u, "↻ Limitni yangilash", false, v -> checkUsage());

        LinearLayout tips = card(p);
        bold(tips, "Maslahatlar");
        label(tips, "• “Mening ovozim” rejimi internetsiz ishlaydi; ElevenLabs uchun “Eleven v3” modeli eng tabiiy.\n"
                + "• Matnni yuborishdan oldin “✨ Tayyorlash” ni bosing: raqamlar so'z bilan yoziladi (masalan, 2024-yil → ikki ming yigirma toʻrtinchi yil).\n"
                + "• “⏸ Pauza” matnga [pauza] qo'yadi — internetsiz rejimda shu joyda yarim soniya jimlik bo'ladi. Yangi qator ham gapni tugatadi.\n"
                + "• Lotin yoki kirill — qaysi biri yaxshiroq o'qilishini sinab ko'ring.\n"
                + "• Video bo'limida “Avtomatik” rejim ovoz va video uzunligini o'zi moslaydi: kichik farqda ovoz tezligi, katta farqda video tezligi yoki takrorlash ishlatiladi.\n"
                + "• Ovoz videodan oldin boshlanib ketsa, “Ovoz boshlanishi” bilan kechiktiring.", 13, MUTED);
        label(p, "O'zbek Ovoz 1.4", 12, MUTED).setGravity(Gravity.CENTER);
        if (!key().isEmpty()) checkUsage();
        return p;
    }

    void saveKey() {
        String k = keyIn.getText().toString().trim();
        prefs.edit().putString("key", k).apply();
        if (k.isEmpty()) { setStatus(setStatus, "Kalit o'chirildi", false); return; }
        setStatus(setStatus, "Tekshirilmoqda…", false);
        Eleven api = new Eleven(k);
        bg.execute(() -> {
            try {
                List<Eleven.Voice> vs = api.voices();
                ui.post(() -> {
                    setVoices(vs);
                    setStatus(setStatus, "✓ Kalit ishlayapti. " + vs.size() + " ta ovoz yuklandi.", false);
                    setStatus.setTextColor(OK);
                    checkUsage();
                });
            } catch (Throwable e) {
                ui.post(() -> setStatus(setStatus, err(e), true));
            }
        });
    }

    void checkUsage() {
        if (key().isEmpty()) return;
        Eleven api = new Eleven(key());
        bg.execute(() -> {
            try {
                String[] s = api.subscription();
                long used = Long.parseLong(s[0]), lim = Long.parseLong(s[1]);
                ui.post(() -> usageLbl.setText("Tarif: " + s[2] + "\nIshlatilgan: " + used + " / " + lim + " belgi\nQolgan: " + Math.max(0, lim - used) + " belgi"));
            } catch (Throwable e) {
                ui.post(() -> usageLbl.setText("Ma'lumot olinmadi: " + err(e)));
            }
        });
    }
}
