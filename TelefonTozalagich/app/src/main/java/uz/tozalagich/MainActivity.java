package uz.tozalagich;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;


import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final int REQ_SHIZUKU = 7;
    private static final int REQ_STORAGE = 8;
    private static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView status, output;
    private Button btnShizuku, btnStorage, btnScan, btnClean;
    private ScrollView scroll;
    private boolean busy;

    private final Shizuku.OnBinderReceivedListener onBinder = () -> ui.post(this::refresh);
    private final Shizuku.OnBinderDeadListener onDead = () -> ui.post(this::refresh);
    private final Shizuku.OnRequestPermissionResultListener onPerm = (code, result) -> ui.post(this::refresh);

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private Button button(LinearLayout parent, String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        parent.addView(b, lp);
        return b;
    }

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(24), dp(16), dp(24));
        scroll.addView(root);
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText("🧹 Telefon Tozalagich");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(14);
        status.setPadding(0, dp(8), 0, dp(8));
        root.addView(status);

        btnShizuku = button(root, "Shizuku ruxsatini berish", v -> requestShizuku());
        btnStorage = button(root, "Fayllarga kirish ruxsatini berish", v -> requestStorage());
        btnScan = button(root, "🔍  TEKSHIRISH (hech narsa o'chmaydi)", v -> start("tekshir"));
        btnClean = button(root, "🗑  TOZALASH (natijani ko'rsatadi)", v -> confirmClean());
        button(root, "🚀  RAKETA — bir bosishda tozalash", v -> startActivity(new Intent(this, RocketActivity.class)));
        button(root, "➕ Uy ekraniga raketa vidjetini qo'shish", v -> addWidget());
        button(root, "Tizimning \"Joyni bo'shatish\" oynasi", v -> openSystemStorage());
        button(root, "❓ Yordam: Shizuku'ni qanday yoqish", v -> showHelp());

        output = new TextView(this);
        output.setTypeface(Typeface.MONOSPACE);
        output.setTextSize(12);
        output.setTextIsSelectable(true);
        output.setPadding(dp(10), dp(10), dp(10), dp(10));
        output.setBackgroundColor(Color.argb(30, 128, 128, 128));
        output.setText("Avval TEKSHIRISH ni bosing — nima o'chishini ko'rasiz.\n\n"
                + "Ilovaga kirmasdan tozalash: uy ekranidagi \"🚀 Tozalash\" ikonkasini yoki raketa vidjetini bosing.");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        root.addView(output, lp);

        Shizuku.addBinderReceivedListenerSticky(onBinder);
        Shizuku.addBinderDeadListener(onDead);
        Shizuku.addRequestPermissionResultListener(onPerm);
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        String last = getSharedPreferences(Cleaner.PREFS, 0).getString("last_output", null);
        long tm = getSharedPreferences(Cleaner.PREFS, 0).getLong("last_time", 0);
        if (last != null && !busy && tm > shownTime) { shownTime = tm; output.setText(last); }
    }
    private long shownTime = System.currentTimeMillis();

    @Override protected void onDestroy() {
        Shizuku.removeBinderReceivedListener(onBinder);
        Shizuku.removeBinderDeadListener(onDead);
        Shizuku.removeRequestPermissionResultListener(onPerm);
        super.onDestroy();
    }

    // ---------- holat ----------
    private boolean shizukuRunning() {
        try { return Shizuku.pingBinder() && !Shizuku.isPreV11(); } catch (Throwable t) { return false; }
    }

    private boolean shizukuGranted() {
        try { return shizukuRunning() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (Throwable t) { return false; }
    }

    private boolean storageGranted() {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean shizukuInstalled() {
        try { getPackageManager().getPackageInfo(SHIZUKU_PKG, 0); return true; } catch (Exception e) { return false; }
    }

    private void refresh() {
        StringBuilder sb = new StringBuilder();
        if (shizukuGranted()) {
            sb.append("✅ Shizuku ulangan — TO'LIQ rejim:\n")
              .append("• barcha ilovalar keshi\n• Android/data keshlari\n")
              .append("• o'chirilgan ilovalar qoldiqlari (data, obb, media)\n• keraksiz fayllar");
        } else {
            if (!shizukuInstalled()) sb.append("⚠️ Shizuku o'rnatilmagan.\n");
            else if (!shizukuRunning()) sb.append("⚠️ Shizuku ishlamayapti (uni ochib \"Start\" bosing).\n");
            else sb.append("⚠️ Shizuku'ga ruxsat berilmagan.\n");
            sb.append("Hozir CHEKLANGAN rejim: faqat eskizlar, LOST.DIR, vaqtinchalik fayllar.\n")
              .append("Kesh va qoldiq papkalar uchun Shizuku kerak — \"Yordam\" ni bosing.");
        }
        status.setText(sb);
        btnShizuku.setVisibility(shizukuRunning() && !shizukuGranted() ? View.VISIBLE : View.GONE);
        btnStorage.setVisibility(storageGranted() ? View.GONE : View.VISIBLE);
        btnScan.setEnabled(!busy);
        btnClean.setEnabled(!busy);
    }

    // ---------- ruxsatlar ----------
    private void requestShizuku() {
        try {
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                toastDialog("Shizuku ruxsati avval rad etilgan. Shizuku ilovasida \"Ilovalar\" bo'limidan ruxsat bering.");
            } else {
                Shizuku.requestPermission(REQ_SHIZUKU);
            }
        } catch (Throwable t) { toastDialog("Shizuku bilan bog'lanib bo'lmadi: " + t.getMessage()); }
    }

    private void requestStorage() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
        }
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        super.onRequestPermissionsResult(c, p, r);
        refresh();
    }

    // ---------- ishga tushirish ----------
    private void confirmClean() {
        new AlertDialog.Builder(this)
                .setTitle("Tozalashni boshlaymizmi?")
                .setMessage("Keshlar, o'chirilgan ilovalar qoldiqlari va keraksiz fayllar o'chiriladi. "
                        + "Rasm, video va hujjatlarga tegilmaydi.\n\nAvval TEKSHIRISH qilganingizga ishonch hosil qiling.")
                .setPositiveButton("Tozalash", (d, w) -> start("tozala"))
                .setNegativeButton("Bekor qilish", null)
                .show();
    }

    private void start(String mode) {
        if (busy) return;
        if (!shizukuGranted() && !storageGranted()) {
            toastDialog("Avval \"Fayllarga kirish ruxsati\"ni bering yoki Shizuku'ni ulang.");
            return;
        }
        busy = true;
        refresh();
        output.setText("Ishlanmoqda, kuting...");
        Cleaner.run(this, mode, this::done);
    }

    private void done(String text) {
        busy = false;
        output.setText(text);
        refresh();
        scroll.post(() -> scroll.smoothScrollTo(0, output.getTop()));
    }

    private void addWidget() {
        android.appwidget.AppWidgetManager m = getSystemService(android.appwidget.AppWidgetManager.class);
        if (Build.VERSION.SDK_INT >= 26 && m != null && m.isRequestPinAppWidgetSupported()) {
            m.requestPinAppWidget(new ComponentName(this, RocketWidget.class), null, null);
        } else {
            toastDialog("Uy ekranida bo'sh joyni bosib turing → Vidjetlar → \"Telefon Tozalagich\" → 🚀 Tozalash vidjetini ekranga sudrang.");
        }
    }

    // ---------- qo'shimcha ----------
    private void openSystemStorage() {
        try {
            if (Build.VERSION.SDK_INT >= 25) startActivity(new Intent(StorageManager.ACTION_MANAGE_STORAGE));
            else startActivity(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        }
    }

    private void showHelp() {
        String msg = "Android 11+ oddiy ilovalarga boshqa ilovalar keshini va Android/data papkasini "
                + "tozalashga ruxsat bermaydi. Shizuku bu cheklovni kompyutersiz, root'siz chetlab o'tadi.\n\n"
                + "1) Play Market'dan \"Shizuku\" ni o'rnating.\n"
                + "2) Sozlamalar → Telefon haqida → \"Build raqami\" ga 7 marta bosing.\n"
                + "3) Sozlamalar → Dasturchilar uchun → \"Simsiz nosozliklarni tuzatish\" (Wireless debugging) ni yoqing "
                + "(Wi-Fi ga ulangan bo'lish kerak).\n"
                + "4) Shizuku'ni oching → \"Simsiz nosozliklarni tuzatish orqali ishga tushirish\" → \"Juftlash\" (Pairing). "
                + "Dasturchilar sozlamasida \"Qurilmani juftlash kodi bilan\" ni bosing va kodni Shizuku bildirishnomasiga kiriting.\n"
                + "5) Shizuku'da \"Start\" ni bosing.\n"
                + "6) Bu ilovaga qayting va \"Shizuku ruxsatini berish\" ni bosing.\n\n"
                + "Eslatma: telefon o'chib-yonganda Shizuku'da yana \"Start\" bosish kerak (juftlash qayta kerak emas).\n"
                + "Root bo'lsa — Shizuku'da \"Root orqali ishga tushirish\" ni bosing.";
        new AlertDialog.Builder(this)
                .setTitle("Shizuku'ni yoqish")
                .setMessage(msg)
                .setPositiveButton(shizukuInstalled() ? "Shizuku'ni ochish" : "Shizuku'ni yuklab olish", (d, w) -> openShizuku())
                .setNegativeButton("Yopish", null)
                .show();
    }

    private void openShizuku() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(SHIZUKU_PKG);
        if (launch != null) { startActivity(launch); return; }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + SHIZUKU_PKG)));
        } catch (Exception e) {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=" + SHIZUKU_PKG)));
        }
    }

    private void toastDialog(String m) {
        new AlertDialog.Builder(this).setMessage(m).setPositiveButton("OK", null).show();
    }
}
