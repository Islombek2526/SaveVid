package uz.ovoz.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Tarix (ilova ichida) va umumiy papkalarga saqlash. */
public final class Store {
    private Store() {}

    public static final class Item {
        public File wav;
        public String title = "", kind = "tts", voice = "";
        public long time;
        public double sec;
    }

    public static File dir(Context c) {
        File d = new File(c.getFilesDir(), "history");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static Item add(Context c, float[] pcm, String kind, String title, String voice) throws IOException {
        long t = System.currentTimeMillis();
        File wav = new File(dir(c), t + ".wav");
        Pcm.writeWav(wav, pcm);
        Item it = new Item();
        it.wav = wav; it.kind = kind; it.title = title == null ? "" : title; it.voice = voice == null ? "" : voice;
        it.time = t; it.sec = Pcm.seconds(pcm);
        try {
            JSONObject o = new JSONObject();
            o.put("title", it.title); o.put("kind", kind); o.put("voice", it.voice); o.put("time", t); o.put("sec", it.sec);
            try (Writer w = new OutputStreamWriter(new FileOutputStream(new File(dir(c), t + ".json")), StandardCharsets.UTF_8)) {
                w.write(o.toString());
            }
        } catch (Exception e) { throw new IOException(e); }
        return it;
    }

    public static List<Item> list(Context c) {
        List<Item> out = new ArrayList<>();
        File[] fs = dir(c).listFiles((d, n) -> n.endsWith(".wav"));
        if (fs == null) return out;
        for (File f : fs) {
            Item it = new Item();
            it.wav = f;
            String base = f.getName().replace(".wav", "");
            try { it.time = Long.parseLong(base); } catch (Exception e) { it.time = f.lastModified(); }
            File j = new File(f.getParentFile(), base + ".json");
            if (j.exists()) {
                try {
                    byte[] b = new byte[(int) j.length()];
                    try (DataInputStream in = new DataInputStream(new FileInputStream(j))) { in.readFully(b); }
                    JSONObject o = new JSONObject(new String(b, StandardCharsets.UTF_8));
                    it.title = o.optString("title"); it.kind = o.optString("kind", "tts");
                    it.voice = o.optString("voice"); it.sec = o.optDouble("sec", 0);
                } catch (Exception ignored) {}
            }
            if (it.sec <= 0) it.sec = Math.max(0, (f.length() - 44) / 2.0 / Pcm.SR);
            out.add(it);
        }
        out.sort((a, b) -> Long.compare(b.time, a.time));
        return out;
    }

    public static void delete(Item it) {
        it.wav.delete();
        new File(it.wav.getParentFile(), it.wav.getName().replace(".wav", ".json")).delete();
    }

    public static File cache(Context c, String name) {
        File d = new File(c.getCacheDir(), "out");
        if (!d.exists()) d.mkdirs();
        return new File(d, name);
    }

    public static Uri shareUri(Context c, File f) {
        return FileProvider.getUriForFile(c, "uz.ovoz.app.files", f);
    }

    /** Download/UzbekOvoz yoki Movies/UzbekOvoz ga nusxa. Qaytaradi: foydalanuvchiga ko'rsatiladigan yo'l. */
    public static String saveToPublic(Context c, File src, String name, String mime, boolean video) throws IOException {
        String sub = video ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_DOWNLOADS;
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = c.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, sub + "/UzbekOvoz");
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri col = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            Uri u = cr.insert(col, v);
            if (u == null) throw new IOException("Faylni saqlab bo'lmadi");
            try (OutputStream os = cr.openOutputStream(u); InputStream in = new FileInputStream(src)) {
                copy(in, os);
            }
            v.clear();
            v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(u, v, null, null);
        } else {
            File d = new File(Environment.getExternalStoragePublicDirectory(sub), "UzbekOvoz");
            if (!d.exists() && !d.mkdirs()) throw new IOException("Papka yaratib bo'lmadi (ruxsat bering)");
            File out = new File(d, name);
            try (InputStream in = new FileInputStream(src); OutputStream os = new FileOutputStream(out)) { copy(in, os); }
            MediaScannerConnection.scanFile(c, new String[]{out.getAbsolutePath()}, new String[]{mime}, null);
        }
        return sub + "/UzbekOvoz/" + name;
    }

    static void copy(InputStream in, OutputStream os) throws IOException {
        byte[] b = new byte[65536];
        int n;
        while ((n = in.read(b)) > 0) os.write(b, 0, n);
    }
}
