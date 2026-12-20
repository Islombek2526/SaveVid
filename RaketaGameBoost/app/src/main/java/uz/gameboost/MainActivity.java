package uz.gameboost;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";
    private static final String[] KNOWN_GAMES = {
            "com.tencent.ig", "com.pubg.imobile", "com.pubg.krmobile", "com.vng.pubgmobile", "com.rekoo.pubgm",
            "com.dts.freefireth", "com.dts.freefiremax", "com.mobile.legends", "com.supercell.", "com.activision.",
            "com.miHoYo.", "com.HoYoverse.", "com.roblox.", "com.ea.", "com.gameloft.", "com.garena.",
            "com.netease.", "com.levelinfinite.", "com.kiloo.", "com.king.", "com.mojang.", "com.innersloth.",
            "com.axlebolt.", "com.tencent.tmgp", "com.riotgames.", "com.epicgames.", "com.playrix.", "com.dle.",
            "com.ubisoft.", "com.nekki.", "com.miniclip.", "com.outfit7.", "com.tencent.lolm", "com.YoStarEN."};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences sp;
    private LinearLayout root;
    private TextView status, live;
    private GridLayout grid;
    private Button stopBtn;
    private final List<Button> permButtons = new ArrayList<>();

    private final Shizuku.OnBinderReceivedListener onBinder = () -> ui.post(this::refresh);
    private final Shizuku.OnRequestPermissionResultListener onPerm = (c, r) -> ui.post(this::refresh);
    private final Runnable liveTick = new Runnable() {
        @Override public void run() { updateLive(); ui.postDelayed(this, 2000); }
    };

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private GradientDrawable card(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(16));
        return g;
    }

    private TextView header(String t) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextSize(18); v.setTypeface(Typeface.DEFAULT_BOLD); v.setTextColor(Color.WHITE);
        v.setPadding(0, dp(18), 0, dp(6));
        root.addView(v);
        return v;
    }

    private Button button(LinearLayout parent, String text, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextColor(Color.WHITE);
        b.setBackground(card(color));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(48));
        p.topMargin = dp(8);
        parent.addView(b, p);
        return b;
    }

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        sp = Booster.prefs(this);
        getWindow().setStatusBarColor(0xFF120A2A);
        getWindow().setNavigationBarColor(0xFF120A2A);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF120A2A);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(28), dp(16), dp(32));
        scroll.addView(root);
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("🚀 Raketa Game Boost");
        title.setTextSize(26); title.setTypeface(Typeface.DEFAULT_BOLD); title.setTextColor(Color.WHITE);
        root.addView(title);

        live = new TextView(this);
        live.setTextColor(0xFFB39DDB); live.setTextSize(14);
        live.setPadding(dp(14), dp(12), dp(14), dp(12));
        live.setBackground(card(0xFF241A4A));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(12);
        root.addView(live, lp);

        status = new TextView(this);
        status.setTextColor(Color.WHITE); status.setTextSize(13);
        status.setPadding(dp(14), dp(12), dp(14), dp(12));
        status.setBackground(card(0xFF2A1F55));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2);
        lp2.topMargin = dp(10);
        root.addView(status, lp2);

        permButtons.add(button(root, "🔑 Shizuku ruxsatini berish", 0xFF6A1B9A, v -> requestShizuku()));
        permButtons.add(button(root, "🪟 \"Ustidan ko'rsatish\" ruxsati (FPS paneli)", 0xFF6A1B9A, v ->
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())))));
        permButtons.add(button(root, "🔔 Bildirishnoma ruxsati", 0xFF6A1B9A, v -> {
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }));
        permButtons.add(button(root, "🔕 \"Bezovta qilmaslik\" ruxsati", 0xFF6A1B9A, v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))));
        permButtons.add(button(root, "❓ Shizuku'ni qanday yoqish", 0xFF4527A0, v -> showHelp()));

        stopBtn = button(root, "⏹ Boost'ni to'xtatish va sozlamalarni tiklash", 0xFFC62828, v -> {
            startService(new Intent(this, OverlayService.class).setAction("uz.gameboost.STOP"));
            new Thread(() -> { Booster.restore(this); ui.post(this::refresh); }).start();
        });

        header("🎮 O'yinlarim");
        TextView hint = new TextView(this);
        hint.setText("Bosing — tezlashtirib ochadi. Bosib turing — uy ekraniga 🚀 yorliq.");
        hint.setTextColor(0xFF9E9E9E); hint.setTextSize(12);
        root.addView(hint);
        grid = new GridLayout(this);
        grid.setColumnCount(4);
        root.addView(grid, new LinearLayout.LayoutParams(-1, -2));
        button(root, "➕ O'yin qo'shish", 0xFF311B92, v -> addGameDialog());

        header("⚙️ Boost sozlamalari");
        toggle("kill", true, "🧹 Fon ilovalarini yopish (RAM bo'shatish)");
        toggle("force", false, "💥 Agressiv rejim: fon ilovalarini to'liq to'xtatish\n   (messenjerlar o'yin tugaguncha xabar bermaydi)");
        toggle("dnd", true, "🔕 O'yinda bildirishnomalarni o'chirish");
        toggle("gamemode", true, "⚡ Android Game Mode: Unumdorlik (Shizuku)");
        toggle("brightness", true, "☀️ Avto-yorqinlikni o'chirish (Shizuku)");
        toggle("hz", false, "📺 Ekran chastotasini maksimal qilish — " + Math.round(Booster.maxRefresh(this)) + " Hz (Shizuku)");
        toggle("cache", false, "🗑 Boshlashdan oldin barcha ilovalar keshini tozalash (Shizuku)");
        toggle("overlay", true, "📊 O'yin ichida FPS / ping / harorat paneli");

        if (!sp.getBoolean("detected", false)) {
            Set<String> g = new HashSet<>(detectGames());
            sp.edit().putStringSet("games", g).putBoolean("detected", true).apply();
        }
        Shizuku.addBinderReceivedListenerSticky(onBinder);
        Shizuku.addRequestPermissionResultListener(onPerm);
    }

    private void toggle(String key, boolean def, String text) {
        CheckBox c = new CheckBox(this);
        c.setText(text); c.setTextColor(Color.WHITE); c.setTextSize(14);
        c.setChecked(sp.getBoolean(key, def));
        c.setOnCheckedChangeListener((b, on) -> sp.edit().putBoolean(key, on).apply());
        c.setPadding(dp(4), dp(6), 0, dp(6));
        root.addView(c);
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        buildGrid();
        ui.post(liveTick);
    }

    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(liveTick); }

    @Override protected void onDestroy() {
        Shizuku.removeBinderReceivedListener(onBinder);
        Shizuku.removeRequestPermissionResultListener(onPerm);
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { refresh(); }

    // ---------- holat ----------
    private void updateLive() {
        long free = Booster.availMem(this), total = Booster.totalMem(this);
        Intent bat = registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        float bt = bat == null ? 0 : bat.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        long count = sp.getLong("boost_count", 0), freed = sp.getLong("freed_total", 0);
        live.setText(String.format(Locale.US, "💾 RAM: %s bo'sh / %s\n🌡 Batareya: %.1f°C\n🚀 Boostlar: %d ta, jami %s bo'shatilgan",
                Booster.mb(free), Booster.mb(total), bt, count, Booster.mb(freed)));
    }

    private boolean installed(String p) {
        try { getPackageManager().getPackageInfo(p, 0); return true; } catch (Exception e) { return false; }
    }

    private void refresh() {
        boolean sh = Shell.ready();
        StringBuilder b = new StringBuilder();
        if (sh) b.append("✅ Shizuku ulangan — TO'LIQ boost:\nRAM, Game Mode, DND, yorqinlik, Hz, FPS va CPU harorati");
        else {
            if (!installed(SHIZUKU_PKG)) b.append("⚠️ Shizuku o'rnatilmagan — ODDIY boost.\n");
            else if (!Shell.running()) b.append("⚠️ Shizuku ishlamayapti (ochib \"Start\" bosing) — ODDIY boost.\n");
            else b.append("⚠️ Shizuku'ga ruxsat berilmagan — ODDIY boost.\n");
            b.append("Oddiy boost: RAM tozalash, DND, ping va batareya harorati.\nFPS, CPU harorati va qolganlari uchun Shizuku kerak.");
        }
        if (sp.getBoolean("active", false)) b.append("\n\n🟢 Boost hozir yoqilgan");
        status.setText(b);
        permButtons.get(0).setVisibility(Shell.running() && !sh ? View.VISIBLE : View.GONE);
        permButtons.get(1).setVisibility(Settings.canDrawOverlays(this) ? View.GONE : View.VISIBLE);
        permButtons.get(2).setVisibility(Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ? View.VISIBLE : View.GONE);
        permButtons.get(3).setVisibility(!sh && !getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted() ? View.VISIBLE : View.GONE);
        permButtons.get(4).setVisibility(sh ? View.GONE : View.VISIBLE);
        stopBtn.setVisibility(sp.getBoolean("active", false) ? View.VISIBLE : View.GONE);
    }

    // ---------- o'yinlar ----------
    private List<ResolveInfo> launchables() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        return getPackageManager().queryIntentActivities(i, 0);
    }

    private boolean looksLikeGame(ApplicationInfo a) {
        if (Build.VERSION.SDK_INT >= 26 && a.category == ApplicationInfo.CATEGORY_GAME) return true;
        if ((a.flags & ApplicationInfo.FLAG_IS_GAME) != 0) return true;
        for (String k : KNOWN_GAMES) if (a.packageName.startsWith(k)) return true;
        return false;
    }

    private List<String> detectGames() {
        List<String> out = new ArrayList<>();
        for (ResolveInfo r : launchables()) {
            ApplicationInfo a = r.activityInfo.applicationInfo;
            if (looksLikeGame(a) && !out.contains(a.packageName)) out.add(a.packageName);
        }
        return out;
    }

    private Set<String> games() { return new HashSet<>(sp.getStringSet("games", Collections.emptySet())); }

    private void buildGrid() {
        grid.removeAllViews();
        PackageManager pm = getPackageManager();
        List<String> list = new ArrayList<>();
        for (String p : games()) if (pm.getLaunchIntentForPackage(p) != null) list.add(p);
        list.sort((x, y) -> label(x).compareToIgnoreCase(label(y)));
        int cell = (getResources().getDisplayMetrics().widthPixels - dp(32)) / 4;
        if (list.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("O'yin topilmadi. \"➕ O'yin qo'shish\" ni bosing.");
            t.setTextColor(0xFF9E9E9E); t.setPadding(0, dp(10), 0, dp(10));
            grid.addView(t);
            return;
        }
        for (String p : list) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(dp(4), dp(8), dp(4), dp(8));
            ImageView iv = new ImageView(this);
            try { iv.setImageDrawable(pm.getApplicationIcon(p)); } catch (Exception ignored) {}
            item.addView(iv, new LinearLayout.LayoutParams(dp(54), dp(54)));
            TextView tv = new TextView(this);
            tv.setText(label(p)); tv.setTextColor(Color.WHITE); tv.setTextSize(11);
            tv.setMaxLines(1); tv.setEllipsize(TextUtils.TruncateAt.END); tv.setGravity(Gravity.CENTER);
            item.addView(tv, new LinearLayout.LayoutParams(-1, -2));
            item.setOnClickListener(v -> boost(p));
            item.setOnLongClickListener(v -> { gameMenu(p); return true; });
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams();
            gp.width = cell;
            grid.addView(item, gp);
        }
    }

    private String label(String p) {
        try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(p, 0)).toString(); }
        catch (Exception e) { return p; }
    }

    private void boost(String p) {
        startActivity(new Intent(this, BoostActivity.class).putExtra(BoostActivity.EXTRA_PKG, p)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void gameMenu(String p) {
        new AlertDialog.Builder(this).setTitle(label(p))
                .setItems(new String[]{"🚀 Boost bilan ochish", "🏠 Uy ekraniga 🚀 yorliq qo'shish", "❌ Ro'yxatdan olib tashlash"}, (d, w) -> {
                    if (w == 0) boost(p);
                    else if (w == 1) pinShortcut(p);
                    else { Set<String> g = games(); g.remove(p); sp.edit().putStringSet("games", g).apply(); buildGrid(); }
                }).show();
    }

    private void addGameDialog() {
        PackageManager pm = getPackageManager();
        Set<String> current = games();
        List<String> pkgs = new ArrayList<>();
        for (ResolveInfo r : launchables()) {
            String p = r.activityInfo.packageName;
            if (!pkgs.contains(p) && !p.equals(getPackageName())) pkgs.add(p);
        }
        // avval o'yinga o'xshaganlar, keyin qolganlari — alifbo tartibida
        pkgs.sort((x, y) -> {
            boolean gx = isGame(x), gy = isGame(y);
            if (gx != gy) return gx ? -1 : 1;
            return label(x).compareToIgnoreCase(label(y));
        });
        String[] names = new String[pkgs.size()];
        boolean[] checked = new boolean[pkgs.size()];
        for (int i = 0; i < pkgs.size(); i++) {
            names[i] = (isGame(pkgs.get(i)) ? "🎮 " : "") + label(pkgs.get(i));
            checked[i] = current.contains(pkgs.get(i));
        }
        new AlertDialog.Builder(this).setTitle("O'yinlarni tanlang")
                .setMultiChoiceItems(names, checked, (d, w, on) -> checked[w] = on)
                .setPositiveButton("Saqlash", (d, w) -> {
                    Set<String> g = new HashSet<>();
                    for (int i = 0; i < pkgs.size(); i++) if (checked[i]) g.add(pkgs.get(i));
                    sp.edit().putStringSet("games", g).apply();
                    buildGrid();
                })
                .setNegativeButton("Bekor", null).show();
    }

    private boolean isGame(String p) {
        try { return looksLikeGame(getPackageManager().getApplicationInfo(p, 0)); } catch (Exception e) { return false; }
    }

    private void pinShortcut(String p) {
        if (Build.VERSION.SDK_INT < 26) { toast("Bu Android versiyasida qo'llab-quvvatlanmaydi"); return; }
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) { toast("Launcher yorliq qo'shishni qo'llamaydi"); return; }
        Bitmap bmp = Bitmap.createBitmap(dp(108), dp(108), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        try {
            Drawable icon = getPackageManager().getApplicationIcon(p);
            icon.setBounds(dp(4), dp(4), dp(104), dp(104));
            icon.draw(c);
        } catch (Exception ignored) {}
        Drawable rocket = getDrawable(R.drawable.ic_launcher);
        if (rocket != null) { rocket.setBounds(dp(62), dp(62), dp(108), dp(108)); rocket.draw(c); }
        Intent i = new Intent(this, BoostActivity.class).setAction(Intent.ACTION_VIEW)
                .putExtra(BoostActivity.EXTRA_PKG, p);
        ShortcutInfo info = new ShortcutInfo.Builder(this, "game_" + p)
                .setShortLabel("🚀 " + label(p)).setIcon(Icon.createWithBitmap(bmp)).setIntent(i).build();
        sm.requestPinShortcut(info, null);
    }

    // ---------- Shizuku ----------
    private void requestShizuku() {
        try {
            if (Shizuku.shouldShowRequestPermissionRationale())
                toast("Ruxsat avval rad etilgan. Shizuku ilovasidan ruxsat bering.");
            else Shizuku.requestPermission(7);
        } catch (Throwable t) { toast("Shizuku bilan bog'lanib bo'lmadi"); }
    }

    private void showHelp() {
        String msg = "Shizuku — kompyutersiz va root'siz kengaytirilgan huquq beradigan bepul ilova.\n\n"
                + "1) Play Market'dan \"Shizuku\" ni o'rnating.\n"
                + "2) Sozlamalar → Telefon haqida → \"Versiya/Build raqami\" ga 7 marta bosing.\n"
                + "3) Sozlamalar → Dasturchilar uchun → \"Simsiz nosozliklarni tuzatish\" ni yoqing (Wi-Fi kerak).\n"
                + "4) Shizuku → \"Simsiz nosozliklarni tuzatish orqali ishga tushirish\" → \"Juftlash\". "
                + "Dasturchilar sozlamasida \"Juftlash kodi bilan\" ni bosib, kodni Shizuku bildirishnomasiga kiriting.\n"
                + "5) Shizuku'da \"Start\" ni bosing, so'ng bu ilovaga qaytib ruxsat bering.\n\n"
                + "Telefon qayta yonganda Shizuku'da yana \"Start\" bosiladi.";
        new AlertDialog.Builder(this).setTitle("Shizuku'ni yoqish").setMessage(msg)
                .setPositiveButton(installed(SHIZUKU_PKG) ? "Shizuku'ni ochish" : "Yuklab olish", (d, w) -> {
                    Intent l = getPackageManager().getLaunchIntentForPackage(SHIZUKU_PKG);
                    if (l != null) { startActivity(l); return; }
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + SHIZUKU_PKG))); }
                    catch (Exception e) { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + SHIZUKU_PKG))); }
                })
                .setNegativeButton("Yopish", null).show();
    }

    private void toast(String m) { android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_LONG).show(); }
}
