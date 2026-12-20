package uz.gameboost;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.WindowManager;
import android.widget.Toast;

/** Raketa animatsiyasi bilan tezlashtirib, o'yinni ishga tushiradi. */
public class BoostActivity extends Activity {
    public static final String EXTRA_PKG = "pkg";

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        overridePendingTransition(0, 0);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        final String pkg = getIntent().getStringExtra(EXTRA_PKG);
        final Intent launch = pkg == null ? null : getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) {
            Toast.makeText(this, "O'yin topilmadi (o'chirilgan bo'lishi mumkin)", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        String label;
        try { label = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (PackageManager.NameNotFoundException e) { label = pkg; }
        final String name = label;

        RocketView view = new RocketView(this);
        view.setLoadingText("Tezlashtirilmoqda");
        setContentView(view);
        view.setOnClickListener(v -> view.skip());
        view.setListener(() -> {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(launch); } catch (Exception ignored) {}
            startOverlay(pkg);
            finish();
            overridePendingTransition(0, 0);
        });

        Handler ui = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            long freed = Booster.boost(this, pkg);
            boolean sh = Shell.ready();
            ui.post(() -> view.setResult("🚀 " + Booster.mb(freed) + " RAM bo'shatildi",
                    name + (sh ? " — to'liq boost" : " — oddiy boost")));
        }).start();
    }

    private void startOverlay(String pkg) {
        Intent i = new Intent(this, OverlayService.class).putExtra(EXTRA_PKG, pkg);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        } catch (Exception ignored) {}
        if (Booster.prefs(this).getBoolean("overlay", true) && !Settings.canDrawOverlays(this))
            Toast.makeText(this, "FPS paneli uchun ilovada \"Ustidan ko'rsatish\" ruxsatini bering", Toast.LENGTH_LONG).show();
    }

    @Override public void onBackPressed() { finish(); }
}
