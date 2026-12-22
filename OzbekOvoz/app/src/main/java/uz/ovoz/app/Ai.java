package uz.ovoz.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Ssenariy yozish va rasm chizish uchun sun'iy intellekt.
 * Google Gemini kaliti bo'lsa — Gemini; bo'lmasa — bepul Pollinations xizmati (kalit talab qilmaydi).
 * Barcha chaqiruvlar fon oqimida bajariladi.
 */
final class Ai {
    static final String GEMINI = "https://generativelanguage.googleapis.com/v1beta/models/";
    static final String[] TEXT_MODELS = {"gemini-flash-latest", "gemini-2.5-flash", "gemini-2.0-flash"};
    static final String[] IMAGE_MODELS = {"gemini-2.5-flash-image", "gemini-2.5-flash-image-preview"};

    static final int IMG_POLLINATIONS = 0, IMG_GEMINI = 1;

    final String geminiKey;

    Ai(String geminiKey) { this.geminiKey = geminiKey == null ? "" : geminiKey.trim(); }

    boolean hasGemini() { return !geminiKey.isEmpty(); }

    // ------------------------------------------------------------------ Matn

    /** Matn yaratish. json=true — javob JSON ko'rinishida so'raladi. */
    String text(String prompt, boolean json) throws IOException {
        IOException last = null;
        if (hasGemini()) {
            for (String m : TEXT_MODELS) {
                try { return geminiText(m, prompt, json); }
                catch (HttpError e) { last = e; if (e.code != 404 && e.code != 400) break; }
            }
        }
        try { return pollinationsText(prompt, json); }
        catch (IOException e) {
            if (last != null) throw new IOException(last.getMessage() + "\nZaxira xizmat ham ishlamadi: " + e.getMessage());
            throw e;
        }
    }

    private String geminiText(String model, String prompt, boolean json) throws IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("contents", new JSONArray().put(new JSONObject().put("role", "user")
                    .put("parts", new JSONArray().put(new JSONObject().put("text", prompt)))));
            JSONObject gc = new JSONObject().put("temperature", 0.9);
            if (json) gc.put("responseMimeType", "application/json");
            body.put("generationConfig", gc);
        } catch (Exception e) { throw new IOException(e); }
        JSONObject o = parse(post(GEMINI + model + ":generateContent", body, true, 120000));
        StringBuilder sb = new StringBuilder();
        JSONArray cand = o.optJSONArray("candidates");
        if (cand != null && cand.length() > 0) {
            JSONObject content = cand.optJSONObject(0).optJSONObject("content");
            JSONArray parts = content == null ? null : content.optJSONArray("parts");
            if (parts != null) for (int i = 0; i < parts.length(); i++) sb.append(parts.optJSONObject(i).optString("text", ""));
        }
        if (sb.length() == 0) throw new IOException("Gemini bo'sh javob qaytardi (mavzu taqiqlangan bo'lishi mumkin).");
        return sb.toString();
    }

    private String pollinationsText(String prompt, boolean json) throws IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("model", "openai");
            body.put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", prompt)));
            if (json) body.put("response_format", new JSONObject().put("type", "json_object"));
            body.put("private", true);
            body.put("referrer", "uzbekovoz");
        } catch (Exception e) { throw new IOException(e); }
        byte[] b = post("https://text.pollinations.ai/openai", body, false, 150000);
        String s = new String(b, StandardCharsets.UTF_8);
        try {
            JSONObject o = new JSONObject(s);
            JSONArray ch = o.optJSONArray("choices");
            if (ch != null && ch.length() > 0) return ch.getJSONObject(0).getJSONObject("message").optString("content", "");
        } catch (Exception ignored) {}
        return s;
    }

    // ------------------------------------------------------------------ Rasm

    /** Rasm yaratish. Natija: JPEG/PNG baytlari. */
    byte[] image(int source, String prompt, int w, int h, long seed) throws IOException {
        if (source == IMG_GEMINI && hasGemini()) {
            try { return geminiImage(prompt, w, h); }
            catch (IOException e) {
                // Gemini rasmi pullik bo'lishi mumkin — bepul xizmatga o'tamiz
                try { return pollinationsImage(prompt, w, h, seed); }
                catch (IOException e2) { throw new IOException(e.getMessage()); }
            }
        }
        try { return pollinationsImage(prompt, w, h, seed); }
        catch (IOException e) {
            try { return pollinationsImage(prompt, w, h, seed + 7); } catch (IOException ignored) {}
            if (hasGemini()) return geminiImage(prompt, w, h);
            throw e;
        }
    }

    private byte[] pollinationsImage(String prompt, int w, int h, long seed) throws IOException {
        String p = prompt.length() > 900 ? prompt.substring(0, 900) : prompt;
        String url = "https://image.pollinations.ai/prompt/" + URLEncoder.encode(p, "UTF-8").replace("+", "%20")
                + "?width=" + w + "&height=" + h + "&seed=" + (seed & 0x7fffffff) + "&nologo=true&model=flux&referrer=uzbekovoz";
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20000);
        c.setReadTimeout(150000);
        c.setRequestProperty("User-Agent", "UzbekOvoz/1.4 (Android)");
        byte[] b = read(c, "Rasm xizmati");
        if (b.length < 2000 || !isImage(b)) throw new IOException("Rasm xizmati rasm qaytarmadi");
        return b;
    }

    private byte[] geminiImage(String prompt, int w, int h) throws IOException {
        String ratio = w > h ? "16:9" : (w < h ? "9:16" : "1:1");
        HttpError last = null;
        for (String m : IMAGE_MODELS) {
            JSONObject body = new JSONObject();
            try {
                body.put("contents", new JSONArray().put(new JSONObject().put("role", "user")
                        .put("parts", new JSONArray().put(new JSONObject().put("text", prompt)))));
                body.put("generationConfig", new JSONObject()
                        .put("responseModalities", new JSONArray().put("IMAGE"))
                        .put("imageConfig", new JSONObject().put("aspectRatio", ratio)));
            } catch (Exception e) { throw new IOException(e); }
            try {
                JSONObject o = parse(post(GEMINI + m + ":generateContent", body, true, 150000));
                JSONArray cand = o.optJSONArray("candidates");
                if (cand != null && cand.length() > 0) {
                    JSONObject content = cand.optJSONObject(0).optJSONObject("content");
                    JSONArray parts = content == null ? null : content.optJSONArray("parts");
                    if (parts != null) for (int i = 0; i < parts.length(); i++) {
                        JSONObject p = parts.optJSONObject(i);
                        JSONObject d = p.optJSONObject("inlineData");
                        if (d == null) d = p.optJSONObject("inline_data");
                        if (d != null) return android.util.Base64.decode(d.optString("data", ""), android.util.Base64.DEFAULT);
                    }
                }
                throw new IOException("Gemini rasm qaytarmadi");
            } catch (HttpError e) {
                last = e;
                if (e.code != 404 && e.code != 400) break;
            }
        }
        throw last != null ? last : new IOException("Gemini rasm qaytarmadi");
    }

    static boolean isImage(byte[] b) {
        if (b.length < 4) return false;
        boolean jpg = (b[0] & 0xff) == 0xFF && (b[1] & 0xff) == 0xD8;
        boolean png = (b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
        boolean webp = b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[8] == 'W' && b[9] == 'E';
        return jpg || png || webp;
    }

    // ------------------------------------------------------------------ HTTP

    static final class HttpError extends IOException {
        final int code;
        HttpError(int code, String m) { super(m); this.code = code; }
    }

    private byte[] post(String url, JSONObject body, boolean gemini, int timeout) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(timeout);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("User-Agent", "UzbekOvoz/1.4 (Android)");
        if (gemini) c.setRequestProperty("x-goog-api-key", geminiKey);
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        return read(c, gemini ? "Gemini" : "Bepul AI xizmati");
    }

    private static byte[] read(HttpURLConnection c, String who) throws IOException {
        int code = c.getResponseCode();
        if (code >= 200 && code < 300) return readAll(c.getInputStream());
        InputStream es = c.getErrorStream();
        String body = es == null ? "" : new String(readAll(es), StandardCharsets.UTF_8);
        String msg = body;
        try {
            JSONObject o = new JSONObject(body);
            JSONObject e = o.optJSONObject("error");
            if (e != null) msg = e.optString("message", body);
        } catch (Exception ignored) {}
        if (msg.length() > 250) msg = msg.substring(0, 250) + "…";
        String hint;
        switch (code) {
            case 400: hint = msg.toLowerCase(java.util.Locale.ROOT).contains("api key") ? "API kaliti noto'g'ri" : "So'rov qabul qilinmadi"; break;
            case 401: case 403: hint = "Kalit noto'g'ri yoki ruxsat yo'q"; break;
            case 402: hint = "Bu imkoniyat pullik"; break;
            case 429: hint = "Limit tugadi yoki so'rovlar juda ko'p — birozdan keyin urinib ko'ring"; break;
            default: hint = "Xato " + code;
        }
        throw new HttpError(code, who + ": " + hint + (msg.isEmpty() ? "" : " (" + msg + ")"));
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) bo.write(b, 0, n);
        in.close();
        return bo.toByteArray();
    }

    private static JSONObject parse(byte[] b) throws IOException {
        try { return new JSONObject(new String(b, StandardCharsets.UTF_8)); }
        catch (Exception e) { throw new IOException("Serverdan noto'g'ri javob keldi"); }
    }
}
