package uz.ovoz.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** "Avto video" loyihasi: formatlar, ssenariy, sahnalar, vaqt jadvali. Android'ga bog'liq emas. */
final class Scenario {
    private Scenario() {}

    // ------------------------------------------------------------------ Formatlar

    static final int QUIZ_FLAG = 0, QUIZ_DETECTIVE = 1, STORY = 2, STICKMAN = 3, COMPARE = 4, HORROR = 5, FINANCE = 6;

    static final String[] FORMATS = {
            "🚩 Bayroq viktorinasi (internetsiz ham)",
            "🕵 Detektiv viktorina: kim aybdor?",
            "📜 Hikoya (rasmli)",
            "✏️ Stickman — murakkab mavzu oddiy tilda",
            "🦖 O'lchamlarni taqqoslash (monster)",
            "🌑 Horror hikoya",
            "💰 Moliya va bilim",
    };

    static final String[][] TOPIC_IDEAS = {
            {"Dunyo bayroqlari", "Osiyo davlatlari", "Yevropa bayroqlari", "Afrika bayroqlari"},
            {"Sinf oynasini kim sindirdi?", "Qorbobani kim buzdi?", "Tortni kim yeb qo'ydi?", "Velosipedni kim oldi?"},
            {"Qadimiy Samarqand haqida qiziqarli hikoya", "Amir Temur yoshligi", "Ipak yo'li karvoni", "Dono chol va shoh"},
            {"Inflyatsiya nima?", "Kredit qanday ishlaydi?", "Nega osmon ko'k?", "Sun'iy intellekt qanday o'rganadi?"},
            {"Dinozavrlar o'lchami", "Dengiz maxluqlari", "Eng katta hayvonlar", "Afsonaviy maxluqlar"},
            {"Tashlandiq qishloqdagi uy", "Yarim tundagi qo'ng'iroq", "Qorong'i o'rmon", "Eski ko'zgu siri"},
            {"Pulni qanday tejash kerak?", "Investitsiya nima?", "Birinchi biznes: 5 qoida", "Boylarning odatlari"},
    };

    static boolean isQuiz(int f) { return f == QUIZ_FLAG || f == QUIZ_DETECTIVE; }

    static boolean needsImages(int f) { return f != QUIZ_FLAG; }

    static String style(int f) {
        switch (f) {
            case QUIZ_DETECTIVE: return ", colorful cartoon illustration, clear scene, children's book style, no text";
            case STORY: return ", vintage storybook illustration, Central Asian historical setting, warm colors, detailed, cinematic lighting, no text";
            case STICKMAN: return ", simple stickman doodle cartoon, black ink lines on white background, minimal, funny, whiteboard animation style, no text";
            case COMPARE: return ", full body, side view, single creature, isolated on plain light grey background, realistic 3D render, no text";
            case HORROR: return ", dark horror atmosphere, night, fog, eerie cinematic lighting, muted colors, high contrast, no text";
            case FINANCE: return ", clean hand-drawn whiteboard sketch illustration, black marker with green and red accents, charts, money symbols, white background, no text";
            default: return ", detailed illustration, no text";
        }
    }

    static String musicPrompt(int f) {
        switch (f) {
            case QUIZ_FLAG: case QUIZ_DETECTIVE: return "Upbeat playful quiz show background music, light percussion, positive, no vocals";
            case STORY: return "Calm Central Asian folk background music with dutar and soft strings, storytelling mood, no vocals";
            case STICKMAN: case FINANCE: return "Light modern corporate background music, curious and positive, soft beat, no vocals";
            case COMPARE: return "Epic cinematic documentary background music, building tension, no vocals";
            case HORROR: return "Dark ambient horror background music, low drones, suspense, no vocals";
            default: return "Soft background music, no vocals";
        }
    }

    static final String[] LANGS = {"O'zbekcha", "Ruscha", "Inglizcha"};
    static final String[] LANG_CODES = {"uz", "ru", "en"};

    static String langDesc(int lang) {
        switch (lang) {
            case 1: return "Russian";
            case 2: return "English";
            default: return "Uzbek (Latin alphabet, use the characters o‘ g‘ and ’ correctly, natural spoken Uzbek)";
        }
    }

    // ------------------------------------------------------------------ Ma'lumot modeli

    static final class Scene {
        String text = "", image = "", question = "", label = "", emoji = "";
        List<String> options = new ArrayList<>();
        int answer = -1;
        double sizeM;
        // fayllar (loyiha papkasiga nisbatan nomlar)
        String imageFile = "", voiceFile = "", answerFile = "";
        double voiceSec, answerSec;
        // so'zlar va ularning ovozdagi boshlanish vaqti (soniya, sahna ovozi boshidan)
        List<String> words = new ArrayList<>();
        double[] wordStart = new double[0];
    }

    static final class Project {
        int format, lang, count = 6;
        boolean vertical = true, subtitles = true;
        String topic = "", title = "";
        List<Scene> scenes = new ArrayList<>();
        int version;   // har o'zgarishda oshadi
    }

    // ------------------------------------------------------------------ Bayroqlar (internetsiz)

    /** ISO kod, o'zbekcha nom. */
    static final String[][] COUNTRIES = {
            {"UZ", "O‘zbekiston"}, {"KZ", "Qozog‘iston"}, {"KG", "Qirg‘iziston"}, {"TJ", "Tojikiston"}, {"TM", "Turkmaniston"},
            {"AF", "Afg‘oniston"}, {"TR", "Turkiya"}, {"RU", "Rossiya"}, {"CN", "Xitoy"}, {"JP", "Yaponiya"},
            {"KR", "Janubiy Koreya"}, {"IN", "Hindiston"}, {"PK", "Pokiston"}, {"IR", "Eron"}, {"SA", "Saudiya Arabistoni"},
            {"AE", "Birlashgan Arab Amirliklari"}, {"QA", "Qatar"}, {"EG", "Misr"}, {"US", "AQSH"}, {"CA", "Kanada"},
            {"MX", "Meksika"}, {"BR", "Braziliya"}, {"AR", "Argentina"}, {"GB", "Buyuk Britaniya"}, {"FR", "Fransiya"},
            {"DE", "Germaniya"}, {"IT", "Italiya"}, {"ES", "Ispaniya"}, {"PT", "Portugaliya"}, {"NL", "Niderlandiya"},
            {"BE", "Belgiya"}, {"CH", "Shveytsariya"}, {"SE", "Shvetsiya"}, {"NO", "Norvegiya"}, {"FI", "Finlandiya"},
            {"PL", "Polsha"}, {"UA", "Ukraina"}, {"GR", "Gretsiya"}, {"AZ", "Ozarbayjon"}, {"GE", "Gruziya"},
            {"AU", "Avstraliya"}, {"NZ", "Yangi Zelandiya"}, {"ID", "Indoneziya"}, {"MY", "Malayziya"}, {"TH", "Tailand"},
            {"VN", "Vyetnam"}, {"NG", "Nigeriya"}, {"ZA", "Janubiy Afrika"}, {"KE", "Keniya"}, {"MA", "Marokash"},
            {"DJ", "Jibuti"}, {"CD", "Kongo"}, {"JM", "Yamayka"}, {"CU", "Kuba"}, {"CL", "Chili"},
            {"CO", "Kolumbiya"}, {"IE", "Irlandiya"}, {"DK", "Daniya"}, {"AT", "Avstriya"}, {"MN", "Mo‘g‘uliston"},
    };

    static String flag(String iso) {
        int a = 0x1F1E6 + (Character.toUpperCase(iso.charAt(0)) - 'A');
        int b = 0x1F1E6 + (Character.toUpperCase(iso.charAt(1)) - 'A');
        return new String(Character.toChars(a)) + new String(Character.toChars(b));
    }

    /** Ichki bazadan bayroq viktorinasi (internet kerak emas). */
    static Project flagQuiz(int count, long seed) {
        Random r = new Random(seed);
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < COUNTRIES.length; i++) idx.add(i);
        Collections.shuffle(idx, r);
        Project p = new Project();
        p.format = QUIZ_FLAG;
        p.count = Math.max(1, Math.min(count, COUNTRIES.length));
        p.topic = "Bayroqni toping";
        p.title = "Bu qaysi davlat bayrog‘i?";
        for (int k = 0; k < p.count; k++) {
            int c = idx.get(k);
            Scene s = new Scene();
            s.emoji = flag(COUNTRIES[c][0]);
            s.question = k == 0 ? "Bu qaysi davlat bayrog‘i?" : (k % 2 == 0 ? "Bu-chi? Qaysi davlat?" : "Keyingi bayroq qaysi davlatniki?");
            List<String> opts = new ArrayList<>();
            opts.add(COUNTRIES[c][1]);
            while (opts.size() < 3) {
                String o = COUNTRIES[r.nextInt(COUNTRIES.length)][1];
                if (!opts.contains(o)) opts.add(o);
            }
            Collections.shuffle(opts, r);
            s.options = opts;
            s.answer = opts.indexOf(COUNTRIES[c][1]);
            s.label = COUNTRIES[c][1];
            p.scenes.add(s);
        }
        return p;
    }

    // ------------------------------------------------------------------ AI so'rovlari

    static String scriptPrompt(int format, String topic, int n, int lang) {
        String L = langDesc(lang);
        StringBuilder sb = new StringBuilder();
        sb.append("You are a top YouTube Shorts scriptwriter. Write a viral, engaging video script.\n");
        sb.append("Topic: \"").append(topic).append("\"\n");
        sb.append("Language for every narration, question, option and title: ").append(L).append(".\n");
        sb.append("Image prompts (\"image\") must ALWAYS be in English and describe one visual scene in detail, with no text or letters in the picture.\n");
        sb.append("Exactly ").append(n).append(" scenes. The first scene must be a strong hook.\n");
        switch (format) {
            case QUIZ_DETECTIVE:
                sb.append("Format: detective quiz \"who is guilty?\". Each scene is a separate short mystery.\n")
                  .append("Scene fields: \"text\" (1-2 sentence story setup, max 30 words), \"question\" (short), \"options\" (exactly 4 short suspects or answers), \"answer\" (0-based index of the correct option), \"explain\" (one short sentence with the clue why), \"image\".\n");
                break;
            case COMPARE:
                sb.append("Format: size comparison video. Scenes ordered from the smallest to the biggest.\n")
                  .append("Scene fields: \"label\" (name), \"size_m\" (height or length in meters, number), \"text\" (one short sentence mentioning the size), \"image\" (full body of the creature).\n");
                break;
            case STICKMAN:
                sb.append("Format: explain a complex topic in very simple words with a funny stickman story.\n")
                  .append("Scene fields: \"text\" (1-2 short sentences, max 25 words), \"image\".\n");
                break;
            case HORROR:
                sb.append("Format: creepy horror story told in first person, building suspense, with an unexpected ending.\n")
                  .append("Scene fields: \"text\" (1-2 short sentences, max 25 words), \"image\".\n");
                break;
            case FINANCE:
                sb.append("Format: finance / education explainer with practical tips and concrete numbers.\n")
                  .append("Scene fields: \"text\" (1-2 short sentences, max 25 words), \"image\".\n");
                break;
            default:
                sb.append("Format: interesting story with historical or famous people and places, vivid details.\n")
                  .append("Scene fields: \"text\" (1-2 short sentences, max 25 words), \"image\".\n");
        }
        sb.append("Return ONLY valid JSON, no markdown: {\"title\": \"...\", \"scenes\": [ {...}, ... ]}");
        return sb.toString();
    }

    static String topicPrompt(int format, int lang) {
        return "Suggest 6 fresh, viral YouTube Shorts topics for this video format: " + FORMATS[format].replaceAll("^\\S+\\s", "")
                + ". Write them in " + langDesc(lang) + ", each under 8 words. Return ONLY JSON: {\"topics\": [\"...\"]}";
    }

    static List<String> parseTopics(String raw) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONObject(extractJson(raw)).optJSONArray("topics");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                String s = a.optString(i, "").trim();
                if (!s.isEmpty()) out.add(s);
            }
        } catch (Exception ignored) {}
        return out;
    }

    /** Model javobidan JSON qismini ajratib oladi (```json ... ``` bo'lsa ham). */
    static String extractJson(String s) {
        if (s == null) return "{}";
        int a = s.indexOf('{'), b = s.lastIndexOf('}');
        if (a < 0 || b <= a) return "{}";
        return s.substring(a, b + 1);
    }

    static Project parseScript(int format, String topic, int lang, String raw) throws Exception {
        JSONObject o = new JSONObject(extractJson(raw));
        JSONArray a = o.optJSONArray("scenes");
        if (a == null || a.length() == 0) throw new Exception("AI ssenariy qaytarmadi. Qayta urinib ko'ring yoki mavzuni o'zgartiring.");
        Project p = new Project();
        p.format = format;
        p.lang = lang;
        p.topic = topic;
        p.title = o.optString("title", topic);
        String st = style(format);
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null) continue;
            Scene s = new Scene();
            s.text = clean(x.optString("text", ""));
            s.image = x.optString("image", "").trim();
            if (!s.image.isEmpty() && !s.image.contains("no text")) s.image += st;
            s.question = clean(x.optString("question", ""));
            s.label = clean(x.optString("label", ""));
            s.sizeM = x.optDouble("size_m", 0);
            if (Double.isNaN(s.sizeM)) s.sizeM = 0;
            JSONArray op = x.optJSONArray("options");
            if (op != null) for (int k = 0; k < op.length(); k++) s.options.add(clean(op.optString(k, "")));
            s.answer = x.optInt("answer", -1);
            String ex = clean(x.optString("explain", ""));
            if (!ex.isEmpty()) s.label = ex;   // detektiv: izoh javobdan keyin o'qiladi
            if (format == QUIZ_DETECTIVE) {
                if (s.options.size() < 2 || s.question.isEmpty()) continue;
                if (s.answer < 0 || s.answer >= s.options.size()) s.answer = 0;
            } else if (s.text.isEmpty()) continue;
            if (format == COMPARE && s.sizeM <= 0) s.sizeM = 1;
            p.scenes.add(s);
        }
        if (p.scenes.isEmpty()) throw new Exception("AI javobida yaroqli sahna topilmadi. Qayta urinib ko'ring.");
        if (format == COMPARE) p.scenes.sort((x, y) -> Double.compare(x.sizeM, y.sizeM));
        p.count = p.scenes.size();
        return p;
    }

    static String clean(String s) {
        return s == null ? "" : s.replaceAll("[*_#`]+", "").replaceAll("\\s+", " ").trim();
    }

    // ------------------------------------------------------------------ Ovoz matnlari

    /** Sahnaning asosiy ovoz matni. */
    static String narration(Project p, Scene s) {
        if (p.format == QUIZ_FLAG) return s.question;
        if (p.format == QUIZ_DETECTIVE) return (s.text.isEmpty() ? "" : s.text + " ") + s.question;
        return s.text;
    }

    /** Viktorinada javob ovozi (taymerdan keyin). */
    static String answerNarration(Project p, Scene s) {
        if (!isQuiz(p.format) || s.answer < 0 || s.answer >= s.options.size()) return "";
        String pre = p.lang == 1 ? "Правильный ответ: " : p.lang == 2 ? "The correct answer is " : "To‘g‘ri javob: ";
        String a = pre + s.options.get(s.answer) + ".";
        if (p.format == QUIZ_DETECTIVE && !s.label.isEmpty()) a += " " + s.label;
        return a;
    }

    // ------------------------------------------------------------------ Vaqt jadvali

    static final double LEAD = 0.15, TAIL = 0.45, ANSWER_TAIL = 0.8;

    static double timerSec(int format) { return format == QUIZ_FLAG ? 3.0 : 5.0; }

    /** Sahna ichidagi bosqichlar (soniya, sahna boshidan). */
    static final class Phase {
        double voiceStart, voiceEnd, timerStart, timerEnd, answerStart, end;
    }

    static Phase phase(Project p, Scene s) {
        Phase ph = new Phase();
        ph.voiceStart = LEAD;
        ph.voiceEnd = LEAD + s.voiceSec;
        if (isQuiz(p.format)) {
            ph.timerStart = ph.voiceEnd + 0.1;
            ph.timerEnd = ph.timerStart + timerSec(p.format);
            ph.answerStart = ph.timerEnd + 0.1;
            ph.end = ph.answerStart + s.answerSec + ANSWER_TAIL;
        } else {
            ph.timerStart = ph.timerEnd = ph.answerStart = ph.voiceEnd;
            ph.end = ph.voiceEnd + TAIL;
            if (p.format == COMPARE) ph.end = Math.max(ph.end, 2.5);
        }
        return ph;
    }

    /** Har sahna boshlanish vaqtlari; oxirgi element — umumiy uzunlik. */
    static double[] starts(Project p) {
        double[] st = new double[p.scenes.size() + 1];
        for (int i = 0; i < p.scenes.size(); i++) st[i + 1] = st[i] + phase(p, p.scenes.get(i)).end;
        return st;
    }

    /** Ovoz uzunligi bo'yicha so'zlar vaqtini taxminan hisoblaydi (harf soni + tinish belgilaridagi pauza). */
    static void estimateWords(Scene s, String text, double dur) {
        s.words = new ArrayList<>();
        for (String w : text.trim().split("\\s+")) if (!w.isEmpty()) s.words.add(w);
        s.wordStart = new double[s.words.size()];
        double total = 0;
        double[] wt = new double[s.words.size()];
        for (int i = 0; i < wt.length; i++) {
            String w = s.words.get(i);
            wt[i] = w.replaceAll("[^\\p{L}\\p{N}]", "").length() + 1.5;
            if (w.matches(".*[.!?…]$")) wt[i] += 4; else if (w.matches(".*[,;:—-]$")) wt[i] += 2;
            total += wt[i];
        }
        double acc = 0;
        for (int i = 0; i < wt.length; i++) {
            s.wordStart[i] = total <= 0 ? 0 : acc / total * dur;
            acc += wt[i];
        }
    }

    /** ElevenLabs harf vaqtlaridan so'z boshlanish vaqtlari. chars — ovozga yuborilgan matn. */
    static void wordsFromChars(Scene s, String chars, double[] charStart) {
        s.words = new ArrayList<>();
        List<Double> st = new ArrayList<>();
        int i = 0, n = chars.length();
        while (i < n) {
            while (i < n && Character.isWhitespace(chars.charAt(i))) i++;
            if (i >= n) break;
            int a = i;
            while (i < n && !Character.isWhitespace(chars.charAt(i))) i++;
            s.words.add(chars.substring(a, i));
            st.add(a < charStart.length ? charStart[a] : (st.isEmpty() ? 0 : st.get(st.size() - 1)));
        }
        s.wordStart = new double[st.size()];
        for (int k = 0; k < st.size(); k++) s.wordStart[k] = st.get(k);
    }

    /** Subtitr: t paytida ko'rinadigan so'zlar guruhi va faol so'z. {guruhBoshi, guruhOxiri(exclusive), faol} yoki null. */
    static int[] subtitleWindow(Scene s, double tInVoice, int group) {
        if (s.words.isEmpty() || tInVoice < 0) return null;
        int act = 0;
        for (int i = 0; i < s.wordStart.length; i++) if (s.wordStart[i] <= tInVoice) act = i;
        int g0 = (act / group) * group;
        return new int[]{g0, Math.min(s.words.size(), g0 + group), act};
    }

    // ------------------------------------------------------------------ Chat-bot buyruqlari

    static final class Action {
        int scene = -1;        // 0 dan
        String type = "";      // image | text | voice | delete | music
        String prompt = "", text = "";
    }

    static String commandPrompt(Project p, String command) {
        StringBuilder sb = new StringBuilder();
        sb.append("You edit a short video made of numbered scenes. Scenes (1-based):\n");
        for (int i = 0; i < p.scenes.size(); i++) {
            Scene s = p.scenes.get(i);
            sb.append(i + 1).append(". narration: \"").append(narration(p, s)).append("\" | image: \"").append(s.image).append("\"\n");
        }
        sb.append("User request (may be in Uzbek): \"").append(command).append("\"\n");
        sb.append("Return ONLY JSON: {\"reply\": \"short confirmation in ").append(langDesc(0))
          .append("\", \"actions\": [{\"scene\": <1-based number>, \"type\": \"image\" | \"text\" | \"voice\" | \"delete\", ")
          .append("\"prompt\": \"new full English image prompt (only for image)\", \"text\": \"new narration in the video language (only for text)\"}]}. ")
          .append("Use type \"music\" (scene 0) to regenerate background music.");
        return sb.toString();
    }

    static List<Action> parseActions(String raw, int sceneCount) {
        List<Action> out = new ArrayList<>();
        try {
            JSONArray a = new JSONObject(extractJson(raw)).optJSONArray("actions");
            if (a != null) for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x == null) continue;
                Action ac = new Action();
                ac.type = x.optString("type", "").toLowerCase(Locale.ROOT).trim();
                ac.scene = x.optInt("scene", 0) - 1;
                ac.prompt = x.optString("prompt", "").trim();
                ac.text = clean(x.optString("text", ""));
                if (ac.type.equals("music")) { ac.scene = -1; out.add(ac); continue; }
                if (ac.scene < 0 || ac.scene >= sceneCount) continue;
                if (!Arrays.asList("image", "text", "voice", "delete").contains(ac.type)) continue;
                out.add(ac);
            }
        } catch (Exception ignored) {}
        return out;
    }

    static String parseReply(String raw) {
        try { return new JSONObject(extractJson(raw)).optString("reply", ""); } catch (Exception e) { return ""; }
    }

    static final Pattern SCENE_NUM = Pattern.compile("(\\d{1,2})\\s*[-‑]?\\s*(?:chi|nchi|inchi)?\\s*(?:sahna|kadr|scene|rasm|slayd)|(?:sahna|kadr|scene|slayd)\\s*(\\d{1,2})",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** AI'siz oddiy buyruq tahlili: "3-sahnadagi rasmni almashtir, kechki manzara bo'lsin". */
    static List<Action> parseCommandSimple(String cmd, int sceneCount) {
        List<Action> out = new ArrayList<>();
        String low = cmd.toLowerCase(Locale.ROOT);
        if (low.contains("musiqa") || low.contains("music")) {
            Action a = new Action();
            a.type = "music";
            out.add(a);
        }
        Matcher m = SCENE_NUM.matcher(cmd);
        Set<Integer> seen = new LinkedHashSet<>();
        while (m.find()) {
            String g = m.group(1) != null ? m.group(1) : m.group(2);
            int n = Integer.parseInt(g) - 1;
            if (n >= 0 && n < sceneCount) seen.add(n);
        }
        if (seen.isEmpty()) return out;
        String extra = cmd;
        int colon = cmd.indexOf(':');
        String afterColon = colon >= 0 ? cmd.substring(colon + 1).trim() : "";
        for (int n : seen) {
            Action a = new Action();
            a.scene = n;
            if (low.contains("o'chir") || low.contains("o‘chir") || low.contains("olib tashla") || low.contains("delete")) a.type = "delete";
            else if (low.contains("rasm") || low.contains("surat") || low.contains("image") || low.contains("manzara")) { a.type = "image"; a.prompt = extra; }
            else if ((low.contains("matn") || low.contains("gap") || low.contains("text")) && !afterColon.isEmpty()) { a.type = "text"; a.text = afterColon; }
            else if (low.contains("ovoz") || low.contains("voice")) a.type = "voice";
            else { a.type = "image"; a.prompt = extra; }
            out.add(a);
        }
        return out;
    }

    // ------------------------------------------------------------------ Saqlash

    static JSONObject toJson(Project p) throws Exception {
        JSONObject o = new JSONObject();
        o.put("format", p.format).put("lang", p.lang).put("count", p.count).put("vertical", p.vertical)
                .put("subtitles", p.subtitles).put("topic", p.topic).put("title", p.title).put("version", p.version);
        JSONArray a = new JSONArray();
        for (Scene s : p.scenes) {
            JSONObject x = new JSONObject();
            x.put("text", s.text).put("image", s.image).put("question", s.question).put("label", s.label).put("emoji", s.emoji)
                    .put("answer", s.answer).put("size_m", s.sizeM).put("imageFile", s.imageFile).put("voiceFile", s.voiceFile)
                    .put("answerFile", s.answerFile).put("voiceSec", s.voiceSec).put("answerSec", s.answerSec);
            JSONArray op = new JSONArray();
            for (String q : s.options) op.put(q);
            x.put("options", op);
            JSONArray w = new JSONArray(), ws = new JSONArray();
            for (String q : s.words) w.put(q);
            for (double d : s.wordStart) ws.put(d);
            x.put("words", w).put("wordStart", ws);
            a.put(x);
        }
        o.put("scenes", a);
        return o;
    }

    static Project fromJson(String json) throws Exception {
        JSONObject o = new JSONObject(json);
        Project p = new Project();
        p.format = o.optInt("format");
        p.lang = o.optInt("lang");
        p.count = o.optInt("count", 6);
        p.vertical = o.optBoolean("vertical", true);
        p.subtitles = o.optBoolean("subtitles", true);
        p.topic = o.optString("topic");
        p.title = o.optString("title");
        p.version = o.optInt("version");
        JSONArray a = o.optJSONArray("scenes");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            Scene s = new Scene();
            s.text = x.optString("text"); s.image = x.optString("image"); s.question = x.optString("question");
            s.label = x.optString("label"); s.emoji = x.optString("emoji"); s.answer = x.optInt("answer", -1);
            s.sizeM = x.optDouble("size_m", 0); s.imageFile = x.optString("imageFile"); s.voiceFile = x.optString("voiceFile");
            s.answerFile = x.optString("answerFile"); s.voiceSec = x.optDouble("voiceSec", 0); s.answerSec = x.optDouble("answerSec", 0);
            JSONArray op = x.optJSONArray("options");
            if (op != null) for (int k = 0; k < op.length(); k++) s.options.add(op.optString(k));
            JSONArray w = x.optJSONArray("words"), ws = x.optJSONArray("wordStart");
            if (w != null && ws != null && w.length() == ws.length()) {
                s.wordStart = new double[w.length()];
                for (int k = 0; k < w.length(); k++) { s.words.add(w.optString(k)); s.wordStart[k] = ws.optDouble(k, 0); }
            }
            p.scenes.add(s);
        }
        return p;
    }
}
