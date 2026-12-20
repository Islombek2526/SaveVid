package uz.gameboost;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.Html;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Locale;

/** O'yin vaqtida: suzuvchi FPS / ping / harorat paneli va o'yindan chiqqanda avtomatik tiklash. */
public class OverlayService extends Service {
    private static final String CH = "boost";
    private static final String ACTION_STOP = "uz.gameboost.STOP";
    private static final long AUTO_STOP_MS = 60_000;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread worker;
    private Handler bg;
    private WindowManager wm;
    private LinearLayout root, panel;
    private TextView stats;
    private Button dndBtn;
    private WindowManager.LayoutParams lp;
    private String game;
    private long lastFrames = -1, lastFramesTime, notTopSince;
    private boolean stopping;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) { stopBoost(); return START_NOT_STICKY; }
        String pkg = intent == null ? null : intent.getStringExtra(BoostActivity.EXTRA_PKG);
        if (pkg == null) pkg = Booster.prefs(this).getString("active_pkg", null);
        if (pkg == null) { stopSelf(); return START_NOT_STICKY; }
        game = pkg;
        startFg();
        if (worker == null) {
            worker = new HandlerThread("stats"); worker.start();
            bg = new Handler(worker.getLooper());
            bg.post(this::tick);
        }
        if (root == null && Booster.prefs(this).getBoolean("overlay", true) && Settings.canDrawOverlays(this)) showBubble();
        notTopSince = 0;
        return START_NOT_STICKY;
    }

    private void startFg() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(CH, "O'yin boost", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, OverlayService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 2,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        Notification n = b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("🚀 Game Boost yoqilgan")
                .setContentText("O'yindan chiqqach 1 daqiqada sozlamalar o'zi tiklanadi")
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "⏹ To'xtatish", stop).build())
                .setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private Button panelButton(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t); b.setAllCaps(false); b.setTextSize(12); b.setTextColor(Color.WHITE);
        GradientDrawable bgd = new GradientDrawable();
        bgd.setColor(0x55FFFFFF); bgd.setCornerRadius(dp(10));
        b.setBackground(bgd);
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(36));
        p.topMargin = dp(5);
        panel.addView(b, p);
        return b;
    }

    private void showBubble() {
        wm = getSystemService(WindowManager.class);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(8), dp(5), dp(8), dp(5));
        GradientDrawable bgd = new GradientDrawable();
        bgd.setColor(0xB0120A2A); bgd.setCornerRadius(dp(12));
        root.setBackground(bgd);

        stats = new TextView(this);
        stats.setTextColor(Color.WHITE);
        stats.setTextSize(11);
        stats.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        stats.setText("🚀 ...");
        root.addView(stats);

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setVisibility(View.GONE);
        root.addView(panel, new LinearLayout.LayoutParams(dp(170), -2));
        panelButton("🧹 RAM tozalash", v -> bg.post(() -> {
            long f = Booster.cleanRam(this, game);
            ui.post(() -> Toast.makeText(this, "🚀 " + Booster.mb(f) + " bo'shatildi", Toast.LENGTH_SHORT).show());
        }));
        dndBtn = panelButton("🔕 Bezovta qilmaslik", v -> bg.post(() -> {
            boolean on = Booster.toggleDnd(this);
            ui.post(() -> Toast.makeText(this, on ? "🔕 Bildirishnomalar o'chirildi" : "🔔 Bildirishnomalar yoqildi", Toast.LENGTH_SHORT).show());
        }));
        panelButton("⏹ Boost'ni to'xtatish", v -> stopBoost());
        panelButton("▲ Yig'ish", v -> panel.setVisibility(View.GONE));

        lp = new WindowManager.LayoutParams(-2, -2,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Booster.prefs(this).getInt("bubble_x", dp(8));
        lp.y = Booster.prefs(this).getInt("bubble_y", dp(60));
        if (Build.VERSION.SDK_INT >= 28)
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;

        stats.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy; int ox, oy; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: sx = e.getRawX(); sy = e.getRawY(); ox = lp.x; oy = lp.y; moved = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                        if (Math.abs(dx) + Math.abs(dy) > dp(6)) moved = true;
                        lp.x = ox + (int) dx; lp.y = oy + (int) dy;
                        try { wm.updateViewLayout(root, lp); } catch (Exception ignored) {}
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                        else Booster.prefs(OverlayService.this).edit().putInt("bubble_x", lp.x).putInt("bubble_y", lp.y).apply();
                        return true;
                }
                return false;
            }
        });
        try { wm.addView(root, lp); } catch (Exception e) { root = null; }
    }

    // ---------- statistika (fon oqimida) ----------
    private void tick() {
        if (stopping) return;
        boolean sh = Shell.ready();
        String fps = null, cpu = null;
        boolean onTop = true;
        if (sh) {
            fps = readFps();
            cpu = readCpuTemp();
            String top = Shell.exec("dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity'");
            if (top != null && !top.trim().isEmpty()) onTop = top.contains(game + "/");
        }
        int ping = ping();
        Intent bat = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        float bt = bat == null ? -1 : bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -10) / 10f;
        int lvl = bat == null ? -1 : bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        long free = Booster.availMem(this);

        StringBuilder sb = new StringBuilder();
        if (fps != null) sb.append(color(fps + " FPS", "#76FF03")).append("  ");
        sb.append(color(ping < 0 ? "📶 —" : "📶 " + ping + "ms", ping < 0 || ping > 120 ? "#FF5252" : ping > 60 ? "#FFD740" : "#76FF03"));
        sb.append("<br>");
        if (cpu != null) sb.append("CPU ").append(color(cpu + "°", tempColor(Float.parseFloat(cpu)))).append(" ");
        if (bt > 0) sb.append("🔋").append(color(String.format(Locale.US, "%.0f°", bt), tempColor(bt + 8))).append(" ").append(lvl).append("%");
        sb.append("<br>RAM ").append(Booster.mb(free)).append(" bo'sh");
        final String html = sb.toString();
        final boolean show = onTop;

        long now = System.currentTimeMillis();
        if (!onTop) { if (notTopSince == 0) notTopSince = now; }
        else notTopSince = 0;
        if (notTopSince != 0 && now - notTopSince > AUTO_STOP_MS) { ui.post(this::stopBoost); return; }

        ui.post(() -> {
            if (root == null) return;
            stats.setText(Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY));
            root.setVisibility(show ? View.VISIBLE : View.GONE);
        });
        bg.postDelayed(this::tick, 1500);
    }

    private static String color(String t, String c) { return "<font color='" + c + "'>" + t + "</font>"; }

    private static String tempColor(float t) { return t >= 48 ? "#FF5252" : t >= 42 ? "#FFD740" : "#76FF03"; }

    /** SurfaceFlinger kadr hisoblagichidan FPS (shell huquqi kerak). */
    private String readFps() {
        String out = Shell.exec("service call SurfaceFlinger 1013");
        if (out == null) return null;
        int i = out.indexOf("Parcel(");
        if (i < 0) return null;
        String hex = out.substring(i + 7).trim().split("\\s+")[0];
        long frames;
        try { frames = Long.parseLong(hex, 16); } catch (NumberFormatException e) { return null; }
        long now = System.nanoTime();
        String res = null;
        if (lastFrames >= 0 && frames >= lastFrames) {
            double sec = (now - lastFramesTime) / 1e9;
            double fps = (frames - lastFrames) / sec;
            if (sec > 0.3 && fps >= 0 && fps < 250) res = String.valueOf(Math.round(fps));
        }
        lastFrames = frames; lastFramesTime = now;
        return res;
    }

    private String readCpuTemp() {
        String out = Shell.exec("for z in /sys/class/thermal/thermal_zone*; do t=$(cat $z/type 2>/dev/null); "
                + "case \"$t\" in *cpu*|*CPU*|*soc*|*tsens*|*cluster*) cat $z/temp 2>/dev/null;; esac; done");
        if (out == null) return null;
        float max = -1;
        for (String l : out.split("\n")) {
            try {
                float v = Float.parseFloat(l.trim());
                if (v > 1000) v /= 1000f;
                if (v > 0 && v < 130) max = Math.max(max, v);
            } catch (NumberFormatException ignored) {}
        }
        return max > 0 ? String.valueOf(Math.round(max)) : null;
    }

    /** Internet kechikishi: DNS serveriga TCP ulanish vaqti. */
    private int ping() {
        long t = System.nanoTime();
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("8.8.8.8", 53), 1500);
            return (int) ((System.nanoTime() - t) / 1_000_000);
        } catch (Exception e) { return -1; }
    }

    private void stopBoost() {
        if (stopping) return;
        stopping = true;
        new Thread(() -> {
            Booster.restore(this);
            ui.post(() -> {
                Toast.makeText(this, "Game Boost o'chirildi, sozlamalar tiklandi", Toast.LENGTH_SHORT).show();
                stopSelf();
            });
        }).start();
    }

    @Override public void onDestroy() {
        stopping = true;
        if (root != null && wm != null) try { wm.removeView(root); } catch (Exception ignored) {}
        if (worker != null) worker.quitSafely();
        super.onDestroy();
    }
}
