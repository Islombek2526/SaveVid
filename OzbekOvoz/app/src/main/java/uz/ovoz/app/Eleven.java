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
        public String id, name, previewUrl, info, category, ownerId;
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
        return soundEffect(prompt, durationSec, influence, false);
    }

    /** loop=true — boshidan oxiriga uzluksiz takrorlanadigan effekt (v2 modeli). */
    public float[] soundEffect(String prompt, float durationSec, float influence, boolean loop) throws IOException {
        JSONObject body = new JSONObject();
        try {
            body.put("text", prompt);
            if (loop) { body.put("loop", true); body.put("model_id", "eleven_text_to_sound_v2"); }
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

    // ================================================================== Yangi imkoniyatlar (Studiya)

    /** Multipart forma qismi: oddiy maydon yoki fayl. */
    public static final class Part {
        final String name, value, mime; final File file;
        private Part(String n, String v, File f, String m) { name = n; value = v; file = f; mime = m; }
        public static Part field(String n, String v) { return new Part(n, v, null, null); }
        public static Part file(String n, File f, String mime) { return new Part(n, null, f, mime); }
    }

    private byte[] postJson(String path, JSONObject body) throws IOException {
        HttpURLConnection c = open(path, "POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
        return result(c);
    }

    private byte[] postMultipart(String path, List<Part> parts) throws IOException {
        String bnd = "----uzovoz" + UUID.randomUUID().toString().replace("-", "");
        HttpURLConnection c = open(path, "POST");
        c.setDoOutput(true);
        c.setChunkedStreamingMode(64 * 1024);
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + bnd);
        try (OutputStream os = new BufferedOutputStream(c.getOutputStream())) {
            for (Part p : parts) {
                if (p.file == null) { field(os, bnd, p.name, p.value); continue; }
                os.write(("--" + bnd + "\r\nContent-Disposition: form-data; name=\"" + p.name + "\"; filename=\""
                        + p.file.getName().replace("\"", "") + "\"\r\nContent-Type: " + (p.mime == null ? "application/octet-stream" : p.mime)
                        + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                try (InputStream in = new FileInputStream(p.file)) {
                    byte[] b = new byte[65536];
                    int n;
                    while ((n = in.read(b)) > 0) os.write(b, 0, n);
                }
                os.write("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            os.write(("--" + bnd + "--\r\n").getBytes(StandardCharsets.UTF_8));
        }
        return result(c);
    }

    private static JSONObject obj(Object... kv) throws IOException {
        JSONObject o = new JSONObject();
        try { for (int i = 0; i + 1 < kv.length; i += 2) if (kv[i + 1] != null) o.put((String) kv[i], kv[i + 1]); }
        catch (Exception e) { throw new IOException(e); }
        return o;
    }

    static float[] pcm24(byte[] b) { return Pcm.resample(Pcm.fromPcm16(b), 24000, Pcm.SR); }

    /** Ko'p ovozli suhbat (Text to Dialogue, Eleven v3). lines: {voiceId, matn}. */
    public float[] dialogue(List<String[]> lines, Progress p) throws IOException {
        List<List<String[]>> groups = new ArrayList<>();
        List<String[]> cur = new ArrayList<>();
        int len = 0;
        for (String[] l : lines) {
            if (!cur.isEmpty() && len + l[1].length() > 1800) { groups.add(cur); cur = new ArrayList<>(); len = 0; }
            cur.add(l);
            len += l[1].length();
        }
        if (!cur.isEmpty()) groups.add(cur);
        List<float[]> out = new ArrayList<>();
        for (int g = 0; g < groups.size(); g++) {
            if (p != null) p.on(g, groups.size());
            JSONArray in = new JSONArray();
            for (String[] l : groups.get(g)) in.put(obj("voice_id", l[0], "text", l[1]));
            byte[] b = postJson("/v1/text-to-dialogue?output_format=pcm_24000", obj("inputs", in, "model_id", "eleven_v3"));
            out.add(pcm24(b));
            if (g + 1 < groups.size()) out.add(Pcm.silence(0.25));
        }
        if (p != null) p.on(groups.size(), groups.size());
        return Pcm.concat(out.toArray(new float[0][]));
    }

    /** Vaqt belgilari bilan TTS: har bir harfning boshlanish vaqti. */
    public static final class Timed { public float[] pcm; public String chars; public double[] starts; }

    public Timed ttsTimed(String voiceId, Model m, String text, Settings s) throws IOException {
        JSONObject vs = new JSONObject();
        try {
            if (m.v3) {
                vs.put("stability", s.stability < 0.25f ? 0f : (s.stability < 0.75f ? 0.5f : 1f));
                vs.put("similarity_boost", s.similarity);
            } else {
                vs.put("stability", s.stability); vs.put("similarity_boost", s.similarity);
                vs.put("style", s.style); vs.put("speed", s.speed);
            }
        } catch (Exception e) { throw new IOException(e); }
        JSONObject o;
        try {
            o = json(postJson("/v1/text-to-speech/" + enc(voiceId) + "/with-timestamps?output_format=pcm_24000",
                    obj("text", text, "model_id", m.id, "voice_settings", vs)));
        } catch (ApiException e) {
            if (e.code != 400 && e.code != 422) throw e;
            o = json(postJson("/v1/text-to-speech/" + enc(voiceId) + "/with-timestamps?output_format=pcm_24000",
                    obj("text", text, "model_id", m.id)));
        }
        Timed t = new Timed();
        t.pcm = pcm24(android.util.Base64.decode(o.optString("audio_base64", ""), android.util.Base64.DEFAULT));
        JSONObject al = o.optJSONObject("alignment");
        if (al != null) {
            JSONArray ch = al.optJSONArray("characters"), st = al.optJSONArray("character_start_times_seconds");
            if (ch != null && st != null && ch.length() == st.length()) {
                StringBuilder sb = new StringBuilder();
                t.starts = new double[ch.length()];
                for (int i = 0; i < ch.length(); i++) {
                    String c = ch.optString(i, " ");
                    sb.append(c.isEmpty() ? " " : c.substring(0, 1));
                    t.starts[i] = st.optDouble(i, 0);
                }
                t.chars = sb.toString();
            }
        }
        return t;
    }

    /** Ovoz dizayni natijasi. */
    public static final class Preview { public String generatedId; public byte[] mp3; public double sec; }

    /** Tavsif bo'yicha yangi ovoz yaratish (Voice Design): 3 ta namuna. */
    public List<Preview> designVoice(String description, String text) throws IOException {
        boolean auto = text == null || text.trim().length() < 100;
        JSONObject body = obj("voice_description", description, "model_id", "eleven_multilingual_ttv_v2",
                "auto_generate_text", auto, "text", auto ? null : text.trim());
        JSONObject o;
        try {
            o = json(postJson("/v1/text-to-voice/design?output_format=mp3_44100_128", body));
        } catch (ApiException e) {
            if (e.code != 404 && e.code != 405) throw e;
            body.remove("model_id");
            o = json(postJson("/v1/text-to-voice/create-previews?output_format=mp3_44100_128", body));
        }
        JSONArray a = o.optJSONArray("previews");
        List<Preview> out = new ArrayList<>();
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            Preview p = new Preview();
            p.generatedId = x.optString("generated_voice_id");
            p.mp3 = android.util.Base64.decode(x.optString("audio_base_64", ""), android.util.Base64.DEFAULT);
            p.sec = x.optDouble("duration_secs", 0);
            out.add(p);
        }
        if (out.isEmpty()) throw new IOException("Namuna yaratilmadi. Tavsifni batafsilroq yozing (inglizcha yaxshiroq ishlaydi).");
        return out;
    }

    /** Dizayn qilingan ovozni "My Voices" ga saqlash. Natija: voice_id. */
    public String saveDesigned(String name, String description, String generatedId) throws IOException {
        JSONObject body = obj("voice_name", name, "voice_description", description, "generated_voice_id", generatedId);
        JSONObject o;
        try {
            o = json(postJson("/v1/text-to-voice", body));
        } catch (ApiException e) {
            if (e.code != 404 && e.code != 405) throw e;
            o = json(postJson("/v1/text-to-voice/create-voice-from-preview", body));
        }
        return o.optString("voice_id");
    }

    /** Tezkor ovoz klonlash (Instant Voice Cloning). Faqat o'z ovozingiz yoki ruxsat olingan ovoz! */
    public String cloneVoice(String name, List<File> files, boolean denoise) throws IOException {
        List<Part> parts = new ArrayList<>();
        parts.add(Part.field("name", name));
        parts.add(Part.field("remove_background_noise", String.valueOf(denoise)));
        parts.add(Part.field("description", "O'zbek Ovoz ilovasida yaratilgan"));
        for (File f : files) parts.add(Part.file("files", f, mimeOf(f)));
        return json(postMultipart("/v1/voices/add", parts)).optString("voice_id");
    }

    /** Ovoz almashtirish (Speech to Speech): nutqni boshqa ovozga o'tkazadi, intonatsiya saqlanadi. */
    public float[] changeVoice(String voiceId, File audio, boolean denoise) throws IOException {
        List<Part> parts = new ArrayList<>();
        parts.add(Part.field("model_id", "eleven_multilingual_sts_v2"));
        parts.add(Part.field("remove_background_noise", String.valueOf(denoise)));
        parts.add(Part.file("audio", audio, mimeOf(audio)));
        return pcm24(postMultipart("/v1/speech-to-speech/" + enc(voiceId) + "?output_format=pcm_24000", parts));
    }

    /** Shovqin va musiqadan ovozni ajratish (Voice Isolator). Natija: audio fayl baytlari (mp3). */
    public byte[] isolate(File audio) throws IOException {
        List<Part> parts = new ArrayList<>();
        parts.add(Part.file("audio", audio, mimeOf(audio)));
        return postMultipart("/v1/audio-isolation", parts);
    }

    /** Dublyaj boshlash. Natija: dubbing_id. */
    public String dubStart(File media, String source, String target) throws IOException {
        for (int attempt = 0; attempt < 2; attempt++) {
            List<Part> parts = new ArrayList<>();
            parts.add(Part.file("file", media, mimeOf(media)));
            parts.add(Part.field("source_lang", source == null ? "auto" : source));
            parts.add(Part.field("target_lang", target));
            parts.add(Part.field("num_speakers", "0"));
            parts.add(Part.field("watermark", attempt == 0 ? "false" : "true"));
            try {
                return json(postMultipart("/v1/dubbing", parts)).optString("dubbing_id");
            } catch (ApiException e) {
                // Bepul tarifda video dublyaj faqat suv belgisi bilan ruxsat etiladi
                if (attempt == 0 && e.getMessage() != null && e.getMessage().toLowerCase(java.util.Locale.ROOT).contains("watermark")) continue;
                throw e;
            }
        }
        throw new IOException("Dublyaj boshlanmadi");
    }

    /** {holat, xato}: holat = dubbing | dubbed | failed */
    public String[] dubStatus(String id) throws IOException {
        JSONObject o = json(result(open("/v1/dubbing/" + enc(id), "GET")));
        return new String[]{o.optString("status"), o.optString("error", "")};
    }

    public void dubDownload(String id, String lang, File out) throws IOException {
        save(result(open("/v1/dubbing/" + enc(id) + "/audio/" + enc(lang), "GET")), out);
    }

    /** Musiqa yaratish (Eleven Music). Natija: mp3 baytlari. */
    public byte[] music(String prompt, int seconds, boolean instrumental) throws IOException {
        return postJson("/v1/music?output_format=mp3_44100_128", obj("prompt", prompt,
                "music_length_ms", Math.max(10, Math.min(300, seconds)) * 1000, "model_id", "music_v1",
                "force_instrumental", instrumental));
    }

    /** Ommaviy ovozlar kutubxonasi (Voice Library). */
    public List<Voice> sharedVoices(String search, String language) throws IOException {
        StringBuilder q = new StringBuilder("/v1/shared-voices?page_size=40");
        if (search != null && !search.trim().isEmpty()) q.append("&search=").append(enc(search.trim()));
        if (language != null && !language.isEmpty()) q.append("&language=").append(enc(language));
        JSONObject o = json(result(open(q.toString(), "GET")));
        JSONArray a = o.optJSONArray("voices");
        List<Voice> out = new ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject v = a.optJSONObject(i);
            if (v == null) continue;
            Voice x = new Voice();
            x.id = v.optString("voice_id");
            x.ownerId = v.optString("public_owner_id");
            x.name = v.optString("name");
            x.previewUrl = v.optString("preview_url", null);
            x.category = v.optString("category", "");
            StringBuilder sb = new StringBuilder();
            String g = v.optString("gender", "");
            if (g.equals("female")) sb.append("ayol"); else if (g.equals("male")) sb.append("erkak");
            for (String k : new String[]{"language", "accent", "use_case"}) {
                String s = v.optString(k, "");
                if (!s.isEmpty() && !s.equals("null")) sb.append(sb.length() > 0 ? ", " : "").append(s);
            }
            x.info = sb.toString();
            out.add(x);
        }
        return out;
    }

    public String addShared(Voice v) throws IOException {
        return json(postJson("/v1/voices/add/" + enc(v.ownerId) + "/" + enc(v.id), obj("new_name", v.name))).optString("voice_id");
    }

    public void deleteVoice(String id) throws IOException { result(open("/v1/voices/" + enc(id), "DELETE")); }

    /** So'z: matn, boshlanish, tugash (soniya), so'zlovchi. */
    public static final class Word { public String text, speaker; public double start, end; }

    /** Nutqni matnga — so'zlar vaqti bilan (subtitr uchun). */
    public List<Word> transcribeWords(File audio, String lang, boolean diarize) throws IOException {
        List<Part> parts = new ArrayList<>();
        parts.add(Part.field("model_id", "scribe_v1"));
        if (lang != null) parts.add(Part.field("language_code", lang));
        parts.add(Part.field("timestamps_granularity", "word"));
        parts.add(Part.field("diarize", String.valueOf(diarize)));
        parts.add(Part.field("tag_audio_events", "false"));
        parts.add(Part.file("file", audio, mimeOf(audio)));
        JSONObject o = json(postMultipart("/v1/speech-to-text", parts));
        JSONArray a = o.optJSONArray("words");
        List<Word> out = new ArrayList<>();
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject w = a.optJSONObject(i);
            if (w == null || !"word".equals(w.optString("type", "word"))) continue;
            Word x = new Word();
            x.text = w.optString("text").trim();
            x.start = w.optDouble("start", 0);
            x.end = w.optDouble("end", x.start);
            x.speaker = w.optString("speaker_id", "");
            if (!x.text.isEmpty()) out.add(x);
        }
        return out;
    }

    static void save(byte[] b, File out) throws IOException {
        try (OutputStream os = new FileOutputStream(out)) { os.write(b); }
    }

    static String mimeOf(File f) {
        String n = f.getName().toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".wav")) return "audio/wav";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".m4a") || n.endsWith(".aac")) return "audio/mp4";
        if (n.endsWith(".ogg") || n.endsWith(".opus")) return "audio/ogg";
        if (n.endsWith(".mp4") || n.endsWith(".m4v")) return "video/mp4";
        if (n.endsWith(".mov")) return "video/quicktime";
        if (n.endsWith(".webm")) return "video/webm";
        if (n.endsWith(".mkv")) return "video/x-matroska";
        return "application/octet-stream";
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
