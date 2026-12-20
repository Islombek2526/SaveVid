package uz.antiradar;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.tts.TextToSpeech;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Haydash vaqtida GPS'ni kuzatib, oldindagi kameralar haqida ogohlantiradi. */
public class RadarService extends Service implements LocationListener {
    public static final String ACTION_STOP = "uz.antiradar.STOP";
    private static final String CH = "radar";

    /** Ekranga uzatiladigan holat. */
    public static final class State {
        public float speed;            // km/soat
        public CameraDb.Cam next;      // oldindagi eng yaqin kamera
        public int distance = -1;      // metr
        public boolean alert, over;    // yaqin kamera / tezlik oshgan
        public Location loc;
        public boolean gps;
    }
    public interface Listener { void onState(State s); }

    public static volatile boolean running;
    public static volatile Listener listener;
    public static final State state = new State();

    private final Handler ui = new Handler(Looper.getMainLooper());
    private LocationManager lm;
    private TextToSpeech tts;
    private int ttsLang = 0; // 0 yo'q, 1 o'zbek, 2 rus
    private ToneGenerator tone;
    private Location prev;
    private float heading = -1;
    private final Map<CameraDb.Cam, Integer> stage = new HashMap<>();
    private long lastOverWarn;
    private String lastNotif = "";

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (running) return START_STICKY;
        running = true;
        startForegroundCompat("GPS signali kutilmoqda...");
        CameraDb.get(this);
        try { tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 100); } catch (Exception ignored) {}
        tts = new TextToSpeech(this, st -> {
            if (st != TextToSpeech.SUCCESS) return;
            if (tts.isLanguageAvailable(new Locale("uz", "UZ")) >= TextToSpeech.LANG_AVAILABLE) {
                tts.setLanguage(new Locale("uz", "UZ")); ttsLang = 1;
            } else if (tts.isLanguageAvailable(new Locale("ru", "RU")) >= TextToSpeech.LANG_AVAILABLE) {
                tts.setLanguage(new Locale("ru", "RU")); ttsLang = 2;
            }
        });
        lm = getSystemService(LocationManager.class);
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this, Looper.getMainLooper());
        }
        return START_STICKY;
    }

    private Notification notif(String text) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(CH, "Radar ogohlantirish", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, RadarService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("📡 Radar ogohlantirgich ishlayapti")
                .setContentText(text).setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "⏹ To'xtatish", stop).build()).build();
    }

    private void startForegroundCompat(String text) {
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, notif(text), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        else startForeground(1, notif(text));
    }

    @Override public void onLocationChanged(Location loc) {
        SharedPreferences sp = CameraDb.prefs(this);
        float speed;
        if (loc.hasSpeed()) speed = loc.getSpeed() * 3.6f;
        else if (prev != null && loc.getTime() > prev.getTime())
            speed = (float) (prev.distanceTo(loc) / ((loc.getTime() - prev.getTime()) / 1000.0) * 3.6);
        else speed = 0;

        if (loc.hasBearing() && speed > 7) heading = loc.getBearing();
        else if (prev != null && prev.distanceTo(loc) > 15) heading = prev.bearingTo(loc) < 0 ? prev.bearingTo(loc) + 360 : prev.bearingTo(loc);
        if (prev == null || prev.distanceTo(loc) > 5) prev = loc;

        // eng yaqin "oldindagi" kamera
        CameraDb.Cam best = null; double bestD = 1e9;
        for (CameraDb.Cam c : CameraDb.get(this)) {
            if (Math.abs(c.lat - loc.getLatitude()) > 0.02 || Math.abs(c.lon - loc.getLongitude()) > 0.025) continue;
            double d = CameraDb.distance(loc.getLatitude(), loc.getLongitude(), c.lat, c.lon);
            if (d > 1500) continue;
            boolean ahead = heading < 0 ? d < 250
                    : CameraDb.angleDiff(heading, CameraDb.bearing(loc.getLatitude(), loc.getLongitude(), c.lat, c.lon)) < 40;
            if (ahead && d < bestD) { best = c; bestD = d; }
        }

        int far = speed > 70 ? 700 : 400, near = speed > 70 ? 300 : 150;
        int limit = sp.getInt("limit", 0);
        boolean sound = sp.getBoolean("sound", true);
        boolean over = limit > 0 && speed > limit;

        // ortda qolganlarni tozalash
        stage.entrySet().removeIf(e -> CameraDb.distance(loc.getLatitude(), loc.getLongitude(), e.getKey().lat, e.getKey().lon) > 1200);

        if (best != null) {
            int st = stage.containsKey(best) ? stage.get(best) : 0;
            if (bestD < near && st < 2) {
                stage.put(best, 2);
                if (sound) { beep(2); say(over ? phraseOver() : phraseNear(best)); }
            } else if (bestD < far && st < 1) {
                stage.put(best, 1);
                if (sound) { beep(1); say(phraseFar(best, (int) (Math.round(bestD / 50.0) * 50))); }
            }
            if (over && bestD < far && System.currentTimeMillis() - lastOverWarn > 6000) {
                lastOverWarn = System.currentTimeMillis();
                if (sound) { beep(3); say(phraseOver()); }
            }
        }

        state.speed = speed; state.next = best; state.distance = best == null ? -1 : (int) bestD;
        state.alert = best != null && bestD < far; state.over = over; state.loc = loc; state.gps = true;
        Listener l = listener; if (l != null) l.onState(state);

        String n = best == null ? Math.round(speed) + " km/s · yaqinda kamera yo'q"
                : Math.round(speed) + " km/s · " + best.typeName() + " " + fmt(bestD);
        if (!n.equals(lastNotif)) { lastNotif = n; getSystemService(NotificationManager.class).notify(1, notif(n)); }
    }

    public static String fmt(double m) {
        return m >= 1000 ? String.format(Locale.US, "%.1f km", m / 1000) : Math.round(m / 10) * 10 + " m";
    }

    private String phraseFar(CameraDb.Cam c, int d) {
        if (ttsLang == 2) return "Внимание, впереди " + (c.type == CameraDb.RADAR ? "радар" : c.type == CameraDb.MOBILE ? "пост" : "камера") + ", " + d + " метров";
        return "Diqqat, oldinda " + c.typeName().toLowerCase(Locale.ROOT) + ", " + d + " metr";
    }

    private String phraseNear(CameraDb.Cam c) {
        if (ttsLang == 2) return c.type == CameraDb.RADAR ? "Радар!" : c.type == CameraDb.MOBILE ? "Пост!" : "Камера!";
        return c.typeName() + "!";
    }

    private String phraseOver() { return ttsLang == 2 ? "Снизьте скорость!" : "Tezlikni kamaytiring!"; }

    private void say(String t) {
        if (tts != null && ttsLang != 0) ui.postDelayed(() -> tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "w"), 350);
    }

    private void beep(int n) {
        if (tone == null) return;
        for (int i = 0; i < n; i++) ui.postDelayed(() -> tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150), i * 220L);
    }

    @Override public void onProviderDisabled(String p) {
        state.gps = false;
        Listener l = listener; if (l != null) l.onState(state);
    }
    @Override public void onProviderEnabled(String p) {}
    @Override public void onStatusChanged(String p, int s, Bundle b) {}

    @Override public void onDestroy() {
        running = false;
        if (lm != null) lm.removeUpdates(this);
        if (tts != null) tts.shutdown();
        if (tone != null) tone.release();
        state.next = null; state.alert = false; state.distance = -1; state.speed = 0;
        Listener l = listener; if (l != null) l.onState(state);
        super.onDestroy();
    }
}
