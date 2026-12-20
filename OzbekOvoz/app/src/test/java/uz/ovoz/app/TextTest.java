package uz.ovoz.app;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.List;
import java.util.Random;

/** Matnni ovozga tayyorlash qoidalari (o'qitishdagi yozuvga moslik). */
public class TextTest {

    @Test public void apostrophesAndQuotes() {
        assertEquals("Salom, dunyo!", Local.clean("Salom, dunyo!"));
        assertEquals("O‘zbekiston go‘zal.", Local.clean("O'zbekiston go'zal"));
        assertEquals("ma’no va san’at.", Local.clean("ma'no va san'at"));
        assertEquals("\"Salom\" dedi u.", Local.clean("'Salom' dedi u."));
        assertEquals("\"Salom\" dedi u.", Local.clean("‘Salom’ dedi u."));
        assertEquals("Bu bog‘ edi.", Local.clean("Bu bog' edi."));
    }

    @Test public void ellipsis() {
        assertEquals("Bu, yaxshi.", Local.clean("Bu... yaxshi."));
        assertEquals("Bu, yaxshi.", Local.clean("Bu… yaxshi."));
        assertEquals("Kutib turing.", Local.clean("Kutib turing..."));
        assertEquals("Kutib turing.", Local.clean("Kutib turing...."));
        assertEquals("U: \"Bilmadim.\"", Local.clean("U: \"Bilmadim...\""));
        assertEquals("Nima?", Local.clean("Nima?.."));
        assertEquals("Ha?", Local.clean("Ha...?"));
        assertEquals("Ha, keyin.", Local.clean("Ha..., keyin"));
    }

    @Test public void lineEnds() {
        assertEquals("Bir.\nIkki.\nUch.", Local.clean("Bir\nIkki\nUch."));
        assertEquals("Bir.\nIkki.", Local.clean("Bir\r\nIkki"));
        assertEquals("Sarlavha.\n\nMatn bu yerda.", Local.clean("Sarlavha\n\nMatn bu yerda."));
        assertEquals("U \"ha\" dedi.\nKeyin.", Local.clean("U \"ha\" dedi\nKeyin"));
        assertEquals("bog‘.\nbor.", Local.clean("bog'\nbor"));
        assertEquals("Shuuri — xavotir.", Local.clean("Shuuri — xavotir."));
    }

    @Test public void numbersDatesScripts() {
        assertEquals("ikki ming yigirma to‘rtinchi yil.", Local.clean("2024-yil"));
        assertEquals("o‘n to‘qqizinchi dekabr ikki ming yigirma oltinchi yil.", Local.clean("19.12.2026"));
        assertFalse(Local.clean("45.13.2026").contains("dekabr"));
        assertEquals("Soat to‘qqiz besh da.", Local.clean("Soat 9:05 da."));
        assertEquals("ellik foiz chegirma.", Local.clean("50% chegirma."));
        assertEquals("O‘zbekiston go‘zal.", Local.clean("Ўзбекистон гўзал."));
        assertEquals("Men Moskva ga bordim.", Local.clean("Men Москва ga bordim."));
        assertEquals("Salom.", Local.clean("[whispers] Salom"));
        assertEquals("", Local.clean("   "));
    }

    @Test public void planSentencesParagraphsPauses() {
        assertEquals("[Salom., <0.5>, dunyo.]", Local.plan("Salom [pauza] dunyo").toString());
        assertEquals("[Bir., <0.5>, ikki.]", Local.plan("Bir [ PAUZA ] ikki").toString());
        assertEquals("[<0.5>, Salom.]", Local.plan("[pauza]Salom").toString());
        assertEquals("[]", Local.plan("... 😀 —").toString());
        assertEquals("[A., <0.5>, <0.5>, B.]", Local.plan("A [pauza][pauza] B").toString());
        assertEquals("[Birinchi gap., Ikkinchi gap?, Uchinchi!]", Local.plan("Birinchi gap. Ikkinchi gap? Uchinchi!").toString());
        assertEquals("[Sarlavha., <0.35>, Matn.]", Local.plan("Sarlavha\n\nMatn.").toString());
        assertEquals("[Sarlavha., Birinchi qator., Ikkinchi qator.]", Local.plan("Sarlavha\nBirinchi qator\nIkkinchi qator.").toString());
        assertEquals("[A., <0.35>, B.]", Local.plan("A.\n \n\n B.").toString());
        assertEquals("[Bir., Ikki.]", Local.plan("Bir.\tIkki.").toString());
        assertEquals("[Chalinadi nay,\ng‘ijjak bir tomon.]", Local.plan("Chalinadi nay,\ng'ijjak bir tomon.").toString());
        assertEquals("[U: \"Bilmadim.\" Keyin ketdi.]", Local.plan("U: \"Bilmadim.\" Keyin ketdi.").toString());
    }

    @Test public void splitNeverLosesTextOrOvershoots() {
        Random r = new Random(1);
        for (int t = 0; t < 3000; t++) {
            String alpha = t % 7 == 0 ? "abcdefghij" : "abc defg hij, klm. nop! qrs? tuv; xyz\n";
            StringBuilder sb = new StringBuilder();
            int len = r.nextInt(1500);
            for (int i = 0; i < len; i++) sb.append(alpha.charAt(r.nextInt(alpha.length())));
            String s = sb.toString();
            int max = 50 + r.nextInt(300);
            List<String> parts = UzText.split(s, max);
            assertEquals("t=" + t, s.replaceAll("\\s", ""), String.join("", parts).replaceAll("\\s", ""));
            for (String p : parts) {
                assertTrue("t=" + t + " bo'sh bo'lak", !p.isEmpty() || s.trim().isEmpty());
                assertTrue("t=" + t + " uzun bo'lak " + p.length() + ">" + max, p.length() <= max);
            }
        }
        assertEquals(3, UzText.split(new String(new char[900]).replace('\0', 'a'), 300).size());
    }
}
