package uz.ovoz.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** ElevenLabs REST API mijoz. Barcha chaqiruvlar fon oqimida bajarilishi kerak. */
public final class Eleven {
    static final String BASE = "https://api.elevenlabs.io";
    private final String key;

    public Eleven(String key) { this.key = key == null ? "" : key.trim(); }

    public static final class Voice {
        public String id, name, previewUrl, info, category;
        @Override public String toString() { return info == null || info.isEmpty() ? name : name + " — " + info; }
    }

    public static final class Model {
        public final String id, title; public final int maxChars; public final boolean v3;
        Model(String id, String title, int maxChars, boolean v3) { this.id = id; this.title = title; this.maxChars = maxChars; this.v3 = v3; }
        @Override public String toString() { return title; }
    }

    public static final Model[] MODELS = {
            new Model("eleven_v3", "Eleven v3 — eng tabiiy, emotsiyali", 2800, true),
            new Model("eleven_multilingual_v2", "Multilingual v2 — barqaror", 4500, false),
            new Model("eleven_flash_v2_5", "Flash v2.5 — tez va arzon", 4500, false),
            new Model("eleven_turbo_v2_5", "Turbo v2.5 — tez, sifatli", 4500, false),
    };

    public static final class Settings {
        public float stability = 0.5f, similarity = 0.75f, style = 0f, speed = 1f;
        public boolean speakerBoost = true;
    }

    public static final class ApiException extends IOException {
        public final int code;
        ApiException(int code, String msg) { super(msg); this.code = code; }
    }

    public interface Progress { void on(int done, int total); }

    private HttpURLConnection open(String path, String method) throws IOException {
        if (key.isEmpty()) throw new ApiException(401, "Avval Sozlamalar bo'limida ElevenLabs API kalitini kiriting.");
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestMethod(method);
        c.setRequestProperty("xi-api-key", key);
        c.setConnectTimeout(20000);
        c.setReadTimeout(240000);
        return c;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) bo.write(b, 0, n);
        in.close();
        return bo.toByteArray();
    }

    private static byte[] result(HttpURLConnection c) throws IOException {
        int code;
        try {
            code = c.getResponseCode();
        } catch (java.net.UnknownHostException e) {
            throw new IOException("Internet aloqasi yo'q. Ulanishni tekshiring.");
        }
        if (code >= 200 && code < 300) return readAll(c.getInputStream());
        InputStream es = c.getErrorStream();
        String body = es == null ? "" : new String(readAll(es), StandardCharsets.UTF_8);
        throw new ApiException(code, friendly(code, body));
    }

    static String friendly(int code, String body) {
        String msg = body, status = "";
        try {
            JSONObject o = new JSONObject(body);
            Object d = o.opt("detail");
            if (d instanceof JSONObject) {
                msg = ((JSONObject) d).optString("message", d.toString());
                status = ((JSONObject) d).optString("status", "");
            } else if (d instanceof JSONArray && ((JSONArray) d).length() > 0) {
                msg = ((JSONArray) d).getJSONObject(0).optString("msg", d.toString());
            } else if (d != null) msg = d.toString();
        } catch (Exception ignored) {}
        if (msg.length() > 300) msg = msg.substring(0, 300) + "…";
        if (status.contains("quota") || msg.toLowerCase(java.util.Locale.ROOT).contains("quota"))
            return "Limit tugadi: ElevenLabs hisobingizda belgilar qolmadi. (" + msg + ")";
        switch (code) {
            case 401: return "API kaliti noto'g'ri yoki bu amal uchun ruxsat yo'q. (" + msg + ")";
            case 402: return "Bu imkoniyat pullik tarifda ishlaydi. (" + msg + ")";
            case 429: return "So'rovlar juda ko'p, birozdan keyin urinib ko'ring. (" + msg + ")";
            default: return "Xato " + code + ": " + msg;
        }
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (UnsupportedEncodingException e) { return s; }
    }

    // ------------------------------------------------------------------

    public List<Voice> voices() throws IOException {
        JSONObject o = json(result(open("/v1/voices", "GET")));
        JSONArray a = o.optJSONArray("voices");
        List<Voice> out = new ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject v = a.optJSONObject(i);
            if (v == null) continue;
            Voice x = new Voice();
            x.id = v.optString("voice_id");
            x.name = v.optString("name");
            x.previewUrl = v.optString("preview_url", null);
            x.category = v.optString("category", "");
            JSONObject l = v.optJSONObject("labels");
            StringBuilder sb = new StringBuilder();
            if (l != null) {
                String g = l.optString("gender", "");
                if (g.equals("female")) sb.append("ayol");
                else if (g.equals("male")) sb.append("erkak");
                String age = l.optString("age", "");
                if (age.contains("young")) sb.append(sb.length() > 0 ? ", " : "").append("yosh");
                else if (age.contains("old")) sb.append(sb.length() > 0 ? ", " : "").append("keksa");
                String desc = l.optString("descriptive", l.optString("description", ""));
                if (!desc.isEmpty()) sb.append(sb.length() > 0 ? ", " : "").append(desc);
            }
            x.info = sb.toString();
            out.add(x);
        }
        return out;
    }

    /** {used, limit, tier} */
    public String[] subscription() throws IOException {
        JSONObject o = json(result(open("/v1/user/subscription", "GET")));
        return new String[]{String.valueOf(o.optLong("character_count")), String.valueOf(o.optLong("character_limit")), o.optString("tier")};
    }

    /** Matnni ovozga aylantiradi. Uzun matn bo'laklarga bo'linadi. Natija: mono 44100 float. */
    public float[] tts(String voiceId, Model model, String text, Settings s, Progress p) throws IOException {
        List<String> parts = UzText.split(text, model.maxChars);
        List<float[]> chunks = new ArrayList<>();
        float[] gap = Pcm.silence(0.12);
        for (int i = 0; i < parts.size(); i++) {
            if (p != null) p.on(i, parts.size());
            String prev = i > 0 ? parts.get(i - 1) : null;
            String next = i + 1 < parts.size() ? parts.get(i + 1) : null;
            byte[] pcm = ttsOne(voiceId, model, parts.get(i), s, prev, next, true);
            chunks.add(Pcm.resample(Pcm.fromPcm16(pcm), 24000, Pcm.SR));
            if (i + 1 < parts.size()) chunks.add(gap);
        }
        if (p != null) p.on(parts.size(), parts.size());
        return Pcm.concat(chunks.toArray(new float[0][]));
    }

    private byte[] ttsOne(String voiceId, Model m, String text, Settings s, String prev, String next, boolean withSettings) throws IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("text", text);
            body.put("model_id", m.id);
            if (!m.v3) {
                if (prev != null) body.put("previous_text", tail(prev, 500));
                if (next != null) body.put("next_text", head(next, 500));
            }
            if (withSettings) {
                JSONObject vs = new JSONObject();
                if (m.v3) {
                    // v3 faqat 0.0 / 0.5 / 1.0 barqarorlikni qabul qiladi
                    float st = s.stability < 0.25f ? 0f : (s.stability < 0.75f ? 0.5f : 1f);
                    vs.put("stability", st);
                    vs.put("similarity_boost", s.similarity);
                } else {
                    vs.put("stability", s.stability);
                    vs.put("similarity_boost", s.similarity);
                    vs.put("style", s.style);
                    vs.put("use_speaker_boost", s.speakerBoost);
                    vs.put("speed", s.speed);
                }
                body.put("voice_settings", vs);
            }
        } catch (Exception e) { throw new IOException(e); }
        HttpURLConnection c = open("/v1/text-to-speech/" + enc(voiceId) + "?output_format=pcm_24000", "POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        try {
            return result(c);
        } catch (ApiException e) {
            // Ba'zi modellar ayrim sozlamalarni qabul qilmaydi — sozlamalarsiz qayta urinamiz
            if (withSettings && (e.code == 400 || e.code == 422)) return ttsOne(voiceId, m, text, s, prev, next, false);
            throw e;
        }
    }

    /** Tovush effekti. durationSec <= 0 — avtomatik. */
    public float[] soundEffect(String prompt, float durationSec, float influence) throws IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("text", prompt);
            if (durationSec > 0) body.put("duration_seconds", Math.max(0.5, Math.min(22, durationSec)));
            body.put("prompt_influence", influence);
        } catch (Exception e) { throw new IOException(e); }
        HttpURLConnection c = open("/v1/sound-generation?output_format=pcm_24000", "POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        return Pcm.resample(Pcm.fromPcm16(result(c)), 24000, Pcm.SR);
    }

    /** Nutqni matnga aylantirish (Scribe). lang: "uz", "ru", "en" yoki null (avto). */
    public String transcribe(File audio, String mime, String lang) throws IOException {
        String bnd = "----uzovoz" + UUID.randomUUID().toString().replace("-", "");
        HttpURLConnection c = open("/v1/speech-to-text", "POST");
        c.setDoOutput(true);
        c.setChunkedStreamingMode(64 * 1024);
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + bnd);
        try (OutputStream os = new BufferedOutputStream(c.getOutputStream())) {
            field(os, bnd, "model_id", "scribe_v1");
            if (lang != null) field(os, bnd, "language_code", lang);
            field(os, bnd, "tag_audio_events", "false");
            os.write(("--" + bnd + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + audio.getName()
                    + "\"\r\nContent-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            try (InputStream in = new FileInputStream(audio)) {
                byte[] b = new byte[65536];
                int n;
                while ((n = in.read(b)) > 0) os.write(b, 0, n);
            }
            os.write(("\r\n--" + bnd + "--\r\n").getBytes(StandardCharsets.UTF_8));
        }
        JSONObject o = json(result(c));
        return o.optString("text", "").trim();
    }

    private static void field(OutputStream os, String bnd, String name, String val) throws IOException {
        os.write(("--" + bnd + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + val + "\r\n")
                .getBytes(StandardCharsets.UTF_8));
    }

    private static JSONObject json(byte[] b) throws IOException {
        try { return new JSONObject(new String(b, StandardCharsets.UTF_8)); }
        catch (Exception e) { throw new IOException("Serverdan noto'g'ri javob keldi"); }
    }

    private static String tail(String s, int n) { return s.length() <= n ? s : s.substring(s.length() - n); }
    private static String head(String s, int n) { return s.length() <= n ? s : s.substring(0, n); }

    /** URL dan fayl yuklab olish (ovoz namunasi uchun). */
    public static void download(String url, File out) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        try (InputStream in = c.getInputStream(); OutputStream os = new FileOutputStream(out)) {
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) os.write(b, 0, n);
        }
    }
}
