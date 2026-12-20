package uz.antiradar;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Kameralar bazasi: IIV rasmiy ro'yxati (ilova ichida) + foydalanuvchi qo'shganlari. */
public final class CameraDb {
    private CameraDb() {}

    public static final int CAMERA = 0, RADAR = 1, MOBILE = 2;

    public static final class Cam {
        public final double lat, lon;
        public final int type;
        public final String name;
        public final boolean user;
        Cam(double lat, double lon, int type, String name, boolean user) {
            this.lat = lat; this.lon = lon; this.type = type; this.name = name; this.user = user;
        }
        public String typeName() { return type == RADAR ? "Radar" : type == MOBILE ? "Mobil post" : "Kamera"; }
    }

    private static List<Cam> all;

    public static synchronized List<Cam> get(Context c) {
        if (all == null) load(c.getApplicationContext());
        return all;
    }

    public static int officialCount, userCount;

    private static void load(Context c) {
        List<Cam> list = new ArrayList<>();
        try (InputStream in = c.getAssets().open("kameralar.json")) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            JSONArray a = new JSONArray(b.toString("UTF-8"));
            for (int i = 0; i < a.length(); i++) {
                JSONArray r = a.getJSONArray(i);
                list.add(new Cam(r.getDouble(0), r.getDouble(1), r.getInt(2), r.getString(3), false));
            }
        } catch (Exception ignored) {}
        officialCount = list.size();
        try {
            JSONArray u = new JSONArray(prefs(c).getString("user_cams", "[]"));
            for (int i = 0; i < u.length(); i++) {
                JSONArray r = u.getJSONArray(i);
                list.add(new Cam(r.getDouble(0), r.getDouble(1), r.getInt(2), r.getString(3), true));
            }
            userCount = u.length();
        } catch (Exception ignored) {}
        all = list;
    }

    public static SharedPreferences prefs(Context c) { return c.getSharedPreferences("radar", 0); }

    private static void saveUser(Context c) {
        JSONArray u = new JSONArray();
        int n = 0;
        for (Cam k : all) if (k.user) {
            JSONArray r = new JSONArray();
            try { r.put(k.lat); r.put(k.lon); } catch (Exception ignored) {}
            r.put(k.type); r.put(k.name);
            u.put(r); n++;
        }
        userCount = n;
        prefs(c).edit().putString("user_cams", u.toString()).apply();
    }

    public static synchronized void add(Context c, double lat, double lon, int type) {
        get(c);
        List<Cam> copy = new ArrayList<>(all);
        copy.add(new Cam(lat, lon, type, "Men qo'shgan", true));
        all = copy;
        saveUser(c);
    }

    public static synchronized void remove(Context c, Cam cam) {
        get(c);
        List<Cam> copy = new ArrayList<>(all);
        copy.remove(cam);
        all = copy;
        saveUser(c);
    }

    // ---------- geometriya ----------
    public static double distance(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000, p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public static double bearing(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2), dl = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dl) * Math.cos(p2);
        double x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
        return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
    }

    public static double angleDiff(double a, double b) {
        double d = Math.abs(a - b) % 360;
        return d > 180 ? 360 - d : d;
    }
}
