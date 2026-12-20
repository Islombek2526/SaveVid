package uz.antiradar;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.osmdroid.config.Configuration;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider;
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay;

import java.io.File;
import java.util.Locale;

public class MainActivity extends Activity implements RadarService.Listener {
    private MapView map;
    private MyLocationNewOverlay me;
    private TextView speed, info, banner;
    private Button startBtn;
    private LinearLayout panel;
    private SharedPreferences sp;

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private GradientDrawable round(int color, int r) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(r)); return g;
    }

    private Button btn(LinearLayout parent, String t, int color, float weight, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t); b.setAllCaps(false); b.setTextColor(Color.WHITE); b.setTextSize(15);
        b.setBackground(round(color, 14)); b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(50), weight);
        p.setMargins(dp(4), 0, dp(4), 0);
        parent.addView(b, p);
        return b;
    }

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        sp = CameraDb.prefs(this);
        Configuration.getInstance().setUserAgentValue(BuildConfig.APPLICATION_ID + "/" + BuildConfig.VERSION_NAME);
        File base = new File(getCacheDir(), "osmdroid");
        Configuration.getInstance().setOsmdroidBasePath(base);
        Configuration.getInstance().setOsmdroidTileCache(new File(base, "tiles"));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        FrameLayout root = new FrameLayout(this);
        setContentView(root);

        map = new MapView(this);
        map.setTileSource(TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        map.setMinZoomLevel(5.0);
        map.getController().setZoom(sp.getFloat("zoom", 12f));
        map.getController().setCenter(new GeoPoint(sp.getFloat("lat", 41.3111f), sp.getFloat("lon", 69.2797f)));
        root.addView(map, new FrameLayout.LayoutParams(-1, -1));

        CameraOverlay cams = new CameraOverlay(this);
        cams.setTapListener(this::cameraDialog);
        map.getOverlays().add(new MapEventsOverlay(new MapEventsReceiver() {
            @Override public boolean singleTapConfirmedHelper(GeoPoint p) { return false; }
            @Override public boolean longPressHelper(GeoPoint p) { addDialog(p); return true; }
        }));
        map.getOverlays().add(cams);
        me = new MyLocationNewOverlay(new GpsMyLocationProvider(this), map);
        map.getOverlays().add(me);

        // tepadagi ogohlantirish
        banner = new TextView(this);
        banner.setTextColor(Color.WHITE); banner.setTextSize(20); banner.setTypeface(Typeface.DEFAULT_BOLD);
        banner.setGravity(Gravity.CENTER); banner.setPadding(dp(12), dp(14), dp(12), dp(14));
        banner.setVisibility(View.GONE);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        bl.setMargins(dp(12), dp(36), dp(12), 0);
        root.addView(banner, bl);

        // pastki panel
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(round(0xF0101C2C, 22));
        panel.setPadding(dp(14), dp(12), dp(14), dp(14));
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        pl.setMargins(dp(10), 0, dp(10), dp(18));
        root.addView(panel, pl);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(row);
        speed = new TextView(this);
        speed.setTextColor(Color.WHITE); speed.setTextSize(44); speed.setTypeface(Typeface.DEFAULT_BOLD);
        speed.setText("0");
        row.addView(speed);
        TextView kmh = new TextView(this);
        kmh.setText(" km/s"); kmh.setTextColor(0xFF90A4AE); kmh.setTextSize(14);
        row.addView(kmh);
        info = new TextView(this);
        info.setTextColor(0xFFCFD8DC); info.setTextSize(14); info.setGravity(Gravity.END);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout btns = new LinearLayout(this);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = dp(10);
        panel.addView(btns, bp);
        startBtn = btn(btns, "▶ Boshlash", 0xFF2E7D32, 2, v -> toggle());
        btn(btns, "📍", 0xFF37474F, 0.8f, v -> centerOnMe());
        btn(btns, "➕", 0xFF37474F, 0.8f, v -> addHere());
        btn(btns, "⚙", 0xFF37474F, 0.8f, v -> settings());

        askPermissions();
        if (!sp.getBoolean("intro", false)) intro();
    }

    @Override protected void onResume() {
        super.onResume();
        map.onResume();
        if (hasLocation()) me.enableMyLocation();
        RadarService.listener = st -> runOnUiThread(() -> onState(st));
        onState(RadarService.state);
    }

    @Override protected void onPause() {
        RadarService.listener = null;
        GeoPoint c = (GeoPoint) map.getMapCenter();
        sp.edit().putFloat("lat", (float) c.getLatitude()).putFloat("lon", (float) c.getLongitude())
                .putFloat("zoom", (float) map.getZoomLevelDouble()).apply();
        me.disableMyLocation();
        map.onPause();
        super.onPause();
    }

    // ---------- holat ----------
    @Override public void onState(RadarService.State s) {
        boolean on = RadarService.running;
        startBtn.setText(on ? "⏹ To'xtatish" : "▶ Boshlash");
        startBtn.setBackground(round(on ? 0xFFC62828 : 0xFF2E7D32, 14));
        speed.setText(String.valueOf(on ? Math.round(s.speed) : 0));
        speed.setTextColor(s.over ? 0xFFFF5252 : Color.WHITE);
        if (!on) info.setText("📷 " + CameraDb.get(this).size() + " ta kamera\nbazada");
        else if (!s.gps) info.setText("⚠️ GPS o'chiq");
        else if (s.loc == null) info.setText("🛰 GPS qidirilmoqda...");
        else if (s.next == null) info.setText("✅ Oldinda kamera yo'q\n(1,5 km ichida)");
        else info.setText((s.next.type == CameraDb.RADAR ? "🔴 " : "🔵 ") + s.next.typeName() + "\n" + RadarService.fmt(s.distance));

        if (on && s.alert && s.next != null) {
            banner.setVisibility(View.VISIBLE);
            banner.setBackground(round(s.over ? 0xF0D50000 : 0xF0E65100, 16));
            banner.setText((s.over ? "🚨 TEZLIKNI KAMAYTIRING!\n" : "⚠️ ") + s.next.typeName().toUpperCase(Locale.ROOT)
                    + " — " + RadarService.fmt(s.distance));
        } else banner.setVisibility(View.GONE);

        if (on && s.loc != null && sp.getBoolean("follow", true)) {
            map.getController().animateTo(new GeoPoint(s.loc.getLatitude(), s.loc.getLongitude()));
        }
    }

    private void toggle() {
        if (RadarService.running) {
            startService(new Intent(this, RadarService.class).setAction(RadarService.ACTION_STOP));
            return;
        }
        if (!hasLocation()) { askPermissions(); return; }
        LocationManager lm = getSystemService(LocationManager.class);
        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            Toast.makeText(this, "GPS (joylashuv)ni yoqing", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
            return;
        }
        Intent i = new Intent(this, RadarService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        if (map.getZoomLevelDouble() < 15) map.getController().setZoom(16.0);
        startBtn.postDelayed(() -> onState(RadarService.state), 300);
    }

    private void centerOnMe() {
        GeoPoint p = me.getMyLocation();
        if (p == null) { Toast.makeText(this, "Joylashuv hali aniqlanmadi", Toast.LENGTH_SHORT).show(); return; }
        map.getController().animateTo(p, 16.0, 600L);
    }

    // ---------- kamera qo'shish ----------
    private void addHere() {
        GeoPoint p = me.getMyLocation();
        if (p == null) {
            Toast.makeText(this, "Joylashuv yo'q. Xaritada kerakli joyni bosib turing.", Toast.LENGTH_LONG).show();
            return;
        }
        addDialog(p);
    }

    private void addDialog(GeoPoint p) {
        new AlertDialog.Builder(this).setTitle("Bu yerga nima qo'shamiz?")
                .setItems(new String[]{"🔵 Kamera", "🔴 Radar", "🟠 Mobil post (YHXB)"}, (d, w) -> {
                    CameraDb.add(this, p.getLatitude(), p.getLongitude(), w);
                    map.invalidate();
                    Toast.makeText(this, "Qo'shildi ✅", Toast.LENGTH_SHORT).show();
                }).setNegativeButton("Bekor", null).show();
    }

    private void cameraDialog(CameraDb.Cam c) {
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle((c.type == CameraDb.RADAR ? "🔴 " : c.type == CameraDb.MOBILE ? "🟠 " : "🔵 ") + c.typeName())
                .setMessage(c.name + "\n\n" + String.format(Locale.US, "%.6f, %.6f", c.lat, c.lon)
                        + (c.user ? "\n\nSiz qo'shgan nuqta" : "\n\nManba: IIV rasmiy ro'yxati (2025-yil yanvar)"))
                .setPositiveButton("OK", null);
        if (c.user) b.setNegativeButton("🗑 O'chirish", (d, w) -> { CameraDb.remove(this, c); map.invalidate(); });
        b.show();
    }

    // ---------- sozlamalar ----------
    private void settings() {
        int limit = sp.getInt("limit", 0);
        int[] vals = {0, 40, 60, 70, 80, 90, 100, 110};
        String[] names = new String[vals.length];
        int sel = 0;
        for (int i = 0; i < vals.length; i++) {
            names[i] = vals[i] == 0 ? "O'chiq" : vals[i] + " km/s dan oshsa";
            if (vals[i] == limit) sel = i;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        android.widget.CheckBox sound = new android.widget.CheckBox(this);
        sound.setText("🔊 Ovozli ogohlantirish"); sound.setChecked(sp.getBoolean("sound", true));
        sound.setOnCheckedChangeListener((v, on) -> sp.edit().putBoolean("sound", on).apply());
        box.addView(sound);
        android.widget.CheckBox follow = new android.widget.CheckBox(this);
        follow.setText("🧭 Xarita meni kuzatib borsin"); follow.setChecked(sp.getBoolean("follow", true));
        follow.setOnCheckedChangeListener((v, on) -> sp.edit().putBoolean("follow", on).apply());
        box.addView(follow);
        TextView t = new TextView(this);
        t.setText("\n🚨 Kamera yaqinida tezlik ogohlantirishi:");
        box.addView(t);
        TextView st = new TextView(this);
        st.setText(names[sel]); st.setTextSize(17); st.setPadding(0, dp(6), 0, dp(6));
        st.setTextColor(0xFF42A5F5);
        final int[] cur = {sel};
        st.setOnClickListener(v -> new AlertDialog.Builder(this).setSingleChoiceItems(names, cur[0], (d, w) -> {
            cur[0] = w; sp.edit().putInt("limit", vals[w]).apply(); st.setText(names[w]); d.dismiss();
        }).show());
        box.addView(st);
        TextView about = new TextView(this);
        about.setText("\n📷 Rasmiy kameralar: " + CameraDb.officialCount + " ta (IIV, 2025-yil yanvar)"
                + "\n🟠 Siz qo'shgan: " + CameraDb.userCount + " ta"
                + "\n\nXaritani bosib tursangiz — o'sha joyga kamera qo'shiladi."
                + "\nXarita: © OpenStreetMap hissadorlari");
        about.setTextSize(13);
        box.addView(about);
        new AlertDialog.Builder(this).setTitle("⚙ Sozlamalar").setView(box).setPositiveButton("Yopish", null).show();
    }

    private void intro() {
        new AlertDialog.Builder(this).setTitle("📡 Radar Ogohlantirgich")
                .setMessage("• Ichida IIV rasmiy ro'yxatidagi " + CameraDb.get(this).size() + " ta stasionar kamera va radar bor — internetsiz ishlaydi.\n"
                        + "• ▶ Boshlash ni bosing — oldinda kamera bo'lsa ovoz bilan ogohlantiradi.\n"
                        + "• 🔵 kamera, 🔴 radar, 🟠 siz qo'shgan nuqtalar.\n"
                        + "• Yangi kamera ko'rsangiz ➕ bilan qo'shing.\n\n"
                        + "⚠️ Ro'yxat 2025-yil yanvargacha; mobil radarlar unda yo'q. Doim yo'l belgilariga amal qiling.")
                .setPositiveButton("Tushunarli", (d, w) -> sp.edit().putBoolean("intro", true).apply()).show();
    }

    // ---------- ruxsatlar ----------
    private boolean hasLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void askPermissions() {
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.POST_NOTIFICATIONS}, 1);
        else requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (hasLocation()) me.enableMyLocation();
        else Toast.makeText(this, "Joylashuv ruxsatisiz ogohlantirish ishlamaydi", Toast.LENGTH_LONG).show();
    }
}
