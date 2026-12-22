package uz.ovoz.app;

import org.junit.Test;

import java.util.*;

import static org.junit.Assert.*;

public class ScenarioTest {

    @Test public void flagQuizIsValidAndOffline() {
        Scenario.Project p = Scenario.flagQuiz(8, 42);
        assertEquals(8, p.scenes.size());
        Set<String> seen = new HashSet<>();
        for (Scenario.Scene s : p.scenes) {
            assertEquals(3, s.options.size());
            assertEquals(3, new HashSet<>(s.options).size());
            assertTrue(s.answer >= 0 && s.answer < 3);
            assertEquals(s.label, s.options.get(s.answer));
            assertEquals(4, s.emoji.length());          // ikki regional indikator (surrogat juftlar)
            assertTrue(seen.add(s.label));              // takrorlanmaydi
        }
        assertEquals("\uD83C\uDDFA\uD83C\uDDFF", Scenario.flag("UZ"));
        assertEquals(Scenario.COUNTRIES.length, Scenario.flagQuiz(1000, 1).scenes.size());
    }

    @Test public void parsesScriptFromNoisyAiReply() throws Exception {
        String raw = "Mana ssenariy:\n```json\n{\"title\":\"Samarqand\",\"scenes\":[" +
                "{\"text\":\"**Qadimiy** Samarqand.\",\"image\":\"ancient city\"}," +
                "{\"text\":\"\",\"image\":\"empty\"}," +
                "{\"text\":\"Registon maydoni.\",\"image\":\"Registan square, no text\"}]}\n```";
        Scenario.Project p = Scenario.parseScript(Scenario.STORY, "Samarqand", 0, raw);
        assertEquals("Samarqand", p.title);
        assertEquals(2, p.scenes.size());                       // bo'sh sahna tashlanadi
        assertEquals("Qadimiy Samarqand.", p.scenes.get(0).text); // markdown tozalanadi
        assertTrue(p.scenes.get(0).image.startsWith("ancient city, vintage storybook"));
        assertEquals("Registan square, no text", p.scenes.get(1).image);
    }

    @Test public void parsesDetectiveAndCompare() throws Exception {
        String det = "{\"scenes\":[{\"text\":\"Oyna singan.\",\"question\":\"Kim sindirdi?\",\"options\":[\"Ali\",\"Vali\",\"Gani\",\"Soli\"],\"answer\":7,\"explain\":\"Alining qo'li jarohatlangan.\",\"image\":\"x\"}," +
                "{\"question\":\"\",\"options\":[\"a\"]}]}";
        Scenario.Project p = Scenario.parseScript(Scenario.QUIZ_DETECTIVE, "t", 0, det);
        assertEquals(1, p.scenes.size());
        assertEquals(0, p.scenes.get(0).answer);   // noto'g'ri indeks tuzatiladi
        assertTrue(Scenario.answerNarration(p, p.scenes.get(0)).startsWith("To‘g‘ri javob: Ali."));
        assertTrue(Scenario.answerNarration(p, p.scenes.get(0)).endsWith("jarohatlangan."));

        String cmp = "{\"scenes\":[{\"label\":\"Tirex\",\"size_m\":12,\"text\":\"Tirex 12 metr\",\"image\":\"t\"}," +
                "{\"label\":\"Odam\",\"size_m\":1.8,\"text\":\"Odam\",\"image\":\"h\"},{\"label\":\"X\",\"text\":\"X\",\"image\":\"x\"}]}";
        Scenario.Project c = Scenario.parseScript(Scenario.COMPARE, "t", 0, cmp);
        assertEquals("X", c.scenes.get(0).label);        // o'lchamsiz → 1 m, eng kichik
        assertEquals("Odam", c.scenes.get(1).label);
        assertEquals("Tirex", c.scenes.get(2).label);
    }

    @Test(expected = Exception.class) public void emptyScriptFails() throws Exception {
        Scenario.parseScript(Scenario.STORY, "t", 0, "kechirasiz, yozolmayman");
    }

    @Test public void timelineAddsQuizPhases() {
        Scenario.Project p = Scenario.flagQuiz(2, 3);
        for (Scenario.Scene s : p.scenes) { s.voiceSec = 2; s.answerSec = 1.5; }
        Scenario.Phase ph = Scenario.phase(p, p.scenes.get(0));
        assertEquals(Scenario.LEAD + 2, ph.voiceEnd, 1e-9);
        assertEquals(3.0, ph.timerEnd - ph.timerStart, 1e-9);
        assertTrue(ph.answerStart > ph.timerEnd);
        double[] st = Scenario.starts(p);
        assertEquals(3, st.length);
        assertEquals(2 * ph.end, st[2], 1e-9);

        Scenario.Project s = new Scenario.Project();
        s.format = Scenario.STORY;
        Scenario.Scene sc = new Scenario.Scene();
        sc.voiceSec = 3;
        s.scenes.add(sc);
        assertEquals(Scenario.LEAD + 3 + Scenario.TAIL, Scenario.starts(s)[1], 1e-9);
    }

    @Test public void wordTimingIsMonotonicAndInRange() {
        Scenario.Scene s = new Scenario.Scene();
        Scenario.estimateWords(s, "Bir kuni, qadimiy Samarqandda  ajoyib voqea yuz berdi.", 4.0);
        assertEquals(8, s.words.size());
        assertEquals(0, s.wordStart[0], 1e-9);
        for (int i = 1; i < s.wordStart.length; i++) assertTrue(s.wordStart[i] > s.wordStart[i - 1]);
        assertTrue(s.wordStart[s.wordStart.length - 1] < 4.0);
        int[] w = Scenario.subtitleWindow(s, s.wordStart[4] + 0.01, 3);
        assertArrayEquals(new int[]{3, 6, 4}, w);
        assertNull(Scenario.subtitleWindow(s, -1, 3));

        Scenario.Scene e = new Scenario.Scene();
        String chars = "Salom  dunyo!";
        double[] t = new double[chars.length()];
        for (int i = 0; i < t.length; i++) t[i] = i * 0.1;
        Scenario.wordsFromChars(e, chars, t);
        assertEquals(Arrays.asList("Salom", "dunyo!"), e.words);
        assertEquals(0.7, e.wordStart[1], 1e-9);
    }

    @Test public void simpleCommandParsing() {
        List<Scenario.Action> a = Scenario.parseCommandSimple("3-sahnadagi rasmni almashtir, kechki manzara bo'lsin", 5);
        assertEquals(1, a.size());
        assertEquals(2, a.get(0).scene);
        assertEquals("image", a.get(0).type);

        a = Scenario.parseCommandSimple("2-sahna matnini o'zgartir: Yangi gap.", 5);
        assertEquals("text", a.get(0).type);
        assertEquals("Yangi gap.", a.get(0).text);

        a = Scenario.parseCommandSimple("sahna 4 ni o'chir", 5);
        assertEquals(3, a.get(0).scene);
        assertEquals("delete", a.get(0).type);

        assertTrue(Scenario.parseCommandSimple("9-sahna rasmi", 5).isEmpty());   // mavjud emas
        assertEquals("music", Scenario.parseCommandSimple("musiqani almashtir", 5).get(0).type);
    }

    @Test public void aiActionsAreValidated() {
        String raw = "{\"reply\":\"Bajarildi\",\"actions\":[{\"scene\":2,\"type\":\"image\",\"prompt\":\"evening\"}," +
                "{\"scene\":9,\"type\":\"text\",\"text\":\"x\"},{\"scene\":1,\"type\":\"dance\"},{\"type\":\"music\"}]}";
        List<Scenario.Action> a = Scenario.parseActions(raw, 3);
        assertEquals(2, a.size());
        assertEquals(1, a.get(0).scene);
        assertEquals("music", a.get(1).type);
        assertEquals("Bajarildi", Scenario.parseReply(raw));
        assertEquals(Arrays.asList("Bir", "Ikki"), Scenario.parseTopics("```{\"topics\":[\"Bir\",\" \",\"Ikki\"]}```"));
    }

    @Test public void projectRoundTrip() throws Exception {
        Scenario.Project p = Scenario.flagQuiz(3, 9);
        p.vertical = false;
        p.scenes.get(0).voiceFile = "v.wav";
        Scenario.estimateWords(p.scenes.get(1), "bir ikki uch", 1.0);
        Scenario.Project q = Scenario.fromJson(Scenario.toJson(p).toString());
        assertFalse(q.vertical);
        assertEquals(3, q.scenes.size());
        assertEquals("v.wav", q.scenes.get(0).voiceFile);
        assertEquals(p.scenes.get(2).options, q.scenes.get(2).options);
        assertEquals(p.scenes.get(2).emoji, q.scenes.get(2).emoji);
        assertArrayEquals(p.scenes.get(1).wordStart, q.scenes.get(1).wordStart, 1e-9);
    }

    @Test public void srtFormat() {
        List<Eleven.Word> ws = new ArrayList<>();
        String[] t = {"Salom", "do'stlar.", "Bugun", "biz", "yangi", "mavzuni", "o'rganamiz", "va", "ko'p", "narsa", "bilamiz"};
        for (int i = 0; i < t.length; i++) {
            Eleven.Word w = new Eleven.Word();
            w.text = t[i]; w.start = i * 0.4; w.end = i * 0.4 + 0.35; w.speaker = "";
            ws.add(w);
        }
        String s = Srt.build(ws, 7, 3.5);
        assertTrue(s.startsWith("1\n00:00:00,000 --> 00:00:00,750\nSalom do'stlar.\n\n2\n00:00:00,800 --> "));
        assertEquals(3, s.trim().split("\n\n").length);
        assertEquals("01:01:01,500", Srt.ts(3661.5));
    }

    @Test public void rulerHelpers() {
        assertEquals(2.0, Slides.niceStep(2.3), 1e-9);
        assertEquals(50.0, Slides.niceStep(41), 1e-9);
        assertEquals("12 m", Slides.fmtM(12));
        assertEquals("1.8 m", Slides.fmtM(1.8));
        assertEquals("45 sm", Slides.fmtM(0.45));
        assertEquals("2 km", Slides.fmtM(2000));
    }
}
