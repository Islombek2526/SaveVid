package uz.ovoz.app;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** O'zbek matni uchun vositalar: kirill↔lotin, raqamlarni so'zga, bo'laklash. */
public final class UzText {
    private UzText() {}

    static final String APOS = "'`ʻʼ‘’ʹ′";
    static final char OKINA = 'ʻ';   // oʻ, gʻ
    static final char TUTUQ = 'ʼ';   // tutuq belgisi

    static boolean isApos(char c) { return APOS.indexOf(c) >= 0; }

    // ------------------------------------------------------------ apostrof

    /** oʻ/gʻ va tutuq belgisini rasmiy shaklga keltiradi. */
    public static String normalizeApostrophes(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (isApos(c)) {
                char prev = i > 0 ? s.charAt(i - 1) : ' ';
                char next = i + 1 < s.length() ? s.charAt(i + 1) : ' ';
                boolean og = (prev == 'o' || prev == 'O' || prev == 'g' || prev == 'G');
                if (og) sb.append(OKINA);
                else if (Character.isLetter(prev) && Character.isLetter(next)) sb.append(TUTUQ);
                else sb.append(c);
            } else sb.append(c);
        }
        return sb.toString();
    }

    // ------------------------------------------------------------ raqamlar

    static final String[] ONES = {"nol", "bir", "ikki", "uch", "toʻrt", "besh", "olti", "yetti", "sakkiz", "toʻqqiz"};
    static final String[] TENS = {"", "oʻn", "yigirma", "oʻttiz", "qirq", "ellik", "oltmish", "yetmish", "sakson", "toʻqson"};
    static final String[] SCALES = {"", "ming", "million", "milliard", "trillion"};

    static String under1000(int n) {
        StringBuilder sb = new StringBuilder();
        int h = n / 100, t = (n % 100) / 10, u = n % 10;
        if (h > 0) sb.append(h == 1 ? "bir yuz" : ONES[h] + " yuz");
        if (t > 0) sb.append(sb.length() > 0 ? " " : "").append(TENS[t]);
        if (u > 0) sb.append(sb.length() > 0 ? " " : "").append(ONES[u]);
        return sb.toString();
    }

    public static String numberToWords(long n) {
        if (n == 0) return "nol";
        if (n < 0) return "minus " + numberToWords(-n);
        List<String> parts = new ArrayList<>();
        int si = 0;
        while (n > 0 && si < SCALES.length) {
            int chunk = (int) (n % 1000);
            if (chunk > 0) {
                String w = under1000(chunk);
                if (si == 1 && chunk == 1) w = "bir"; // "bir ming"
                parts.add(0, si > 0 ? w + " " + SCALES[si] : w);
            }
            n /= 1000;
            si++;
        }
        return String.join(" ", parts);
    }

    /** Tartib son: 5 -> beshinchi */
    public static String ordinal(long n) {
        String w = numberToWords(n);
        char last = w.charAt(w.length() - 1);
        boolean vowel = "aeiouAEIOU".indexOf(last) >= 0;
        return w + (vowel ? "nchi" : "inchi");
    }

    static final String[] MONTHS = {"yanvar", "fevral", "mart", "aprel", "may", "iyun", "iyul", "avgust", "sentabr", "oktabr", "noyabr", "dekabr"};
    static final Pattern DATE = Pattern.compile("(?<![\\d.,])(\\d{1,2})[./](\\d{1,2})[./](\\d{4})(?![\\d])");
    static final Pattern ORD = Pattern.compile("(?<![\\d.,])(\\d{1,15})\\s?-\\s?(inchi|nchi|chi)?(?=[\\s\\p{L}]|$)");
    static final Pattern DEC = Pattern.compile("(?<![\\d])(\\d{1,15})[.,](\\d{1,3})(?![\\d])");
    static final Pattern NUM = Pattern.compile("(?<![\\p{L}\\d])(\\d{1,3}(?:[  ]\\d{3})+|\\d{1,15})(?![\\d])");
    static final Pattern TIME = Pattern.compile("(?<!\\d)(\\d{1,2}):(\\d{2})(?!\\d)");

    /** Matndagi raqamlarni o'zbekcha so'zlarga aylantiradi. */
    public static String numbersToWords(String s) {
        s = s.replaceAll("(\\d)\\s*%", "$1 foiz");
        s = replace(DATE, s, m -> {
            int d = Integer.parseInt(m.group(1)), mo = Integer.parseInt(m.group(2));
            if (d < 1 || d > 31 || mo < 1 || mo > 12) return m.group();
            return ordinal(d) + " " + MONTHS[mo - 1] + " " + ordinal(Long.parseLong(m.group(3))) + " yil";
        });
        s = replace(TIME, s, m -> numberToWords(Long.parseLong(m.group(1))) + " "
                + (m.group(2).equals("00") ? "nol nol" : numberToWords(Long.parseLong(m.group(2)))));
        s = replace(ORD, s, m -> {
            String r = ordinal(Long.parseLong(m.group(1)));
            return m.group(2) == null ? r + " " : r;
        });
        s = replace(DEC, s, m -> {
            String frac = m.group(2);
            String den = frac.length() == 1 ? "oʻndan" : frac.length() == 2 ? "yuzdan" : "mingdan";
            return numberToWords(Long.parseLong(m.group(1))) + " butun " + den + " " + numberToWords(Long.parseLong(frac));
        });
        s = replace(NUM, s, m -> numberToWords(Long.parseLong(m.group(1).replaceAll("[  ]", ""))));
        s = s.replaceAll(" {2,}", " ");
        return s;
    }

    interface Fn { String f(Matcher m); }

    static String replace(Pattern p, String s, Fn fn) {
        Matcher m = p.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement(fn.f(m)));
        m.appendTail(sb);
        return sb.toString();
    }

    /** TTS uchun to'liq tayyorlash. */
    public static String prepare(String s) {
        s = normalizeApostrophes(s);
        s = numbersToWords(s);
        s = s.replace("№", "raqam ").replace("&", " va ").replace("+", " plyus ");
        s = s.replaceAll("[ \\t]+", " ").replaceAll("\\n{3,}", "\n\n").trim();
        return s;
    }

    // ------------------------------------------------------------ alifbo

    static boolean isVowelLat(char c) { return "aeiouAEIOU".indexOf(c) >= 0; }

    public static String latinToCyrillic(String s) {
        s = normalizeApostrophes(s);
        StringBuilder sb = new StringBuilder(s.length());
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            char lc = Character.toLowerCase(c);
            boolean up = Character.isUpperCase(c);
            char nx = i + 1 < n ? s.charAt(i + 1) : '\0';
            char lnx = Character.toLowerCase(nx);
            boolean nextUp = Character.isUpperCase(nx);
            char prev = i > 0 ? s.charAt(i - 1) : ' ';
            boolean wordStart = !Character.isLetter(prev) && !isApos(prev);
            String r = null;
            int skip = 0;
            if (lc == 'o' && nx == OKINA) { r = "ў"; skip = 1; }
            else if (lc == 'g' && nx == OKINA) { r = "ғ"; skip = 1; }
            else if (lc == 's' && lnx == 'h') { r = "ш"; skip = 1; }
            else if (lc == 'c' && lnx == 'h') { r = "ч"; skip = 1; }
            else if (lc == 'y' && lnx == 'o' && !(i + 2 < n && s.charAt(i + 2) == OKINA)) { r = "ё"; skip = 1; }
            else if (lc == 'y' && lnx == 'u') { r = "ю"; skip = 1; }
            else if (lc == 'y' && lnx == 'a') { r = "я"; skip = 1; }
            else if (lc == 'y' && lnx == 'e') { r = "е"; skip = 1; }
            else if (lc == 'e') { r = (wordStart || isVowelLat(prev)) ? "э" : "е"; }
            else if (c == TUTUQ) { r = "ъ"; }
            else {
                int k = "abdfghijklmnopqrstuvxyz".indexOf(lc);
                if (k >= 0) r = String.valueOf("абдфгҳижклмнопқрстувхйз".charAt(k));
            }
            if (r == null) { sb.append(c); continue; }
            if (up) {
                // "SH" -> "Ш", "Sh" -> "Ш"
                r = r.toUpperCase(java.util.Locale.ROOT);
            } else if (skip > 0 && nextUp) r = r.toUpperCase(java.util.Locale.ROOT);
            sb.append(r);
            i += skip;
        }
        return sb.toString();
    }

    public static String cyrillicToLatin(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            char lc = Character.toLowerCase(c);
            boolean up = Character.isUpperCase(c);
            char prev = i > 0 ? Character.toLowerCase(s.charAt(i - 1)) : ' ';
            char nx = i + 1 < n ? s.charAt(i + 1) : ' ';
            boolean wordUpper = up && (Character.isUpperCase(nx) || (i > 0 && Character.isUpperCase(s.charAt(i - 1))));
            boolean wordStart = !Character.isLetter(prev);
            String r;
            switch (lc) {
                case 'а': r = "a"; break; case 'б': r = "b"; break; case 'в': r = "v"; break;
                case 'г': r = "g"; break; case 'д': r = "d"; break;
                case 'е': r = (wordStart || "аеёиоуўэюяъь".indexOf(prev) >= 0) ? "ye" : "e"; break;
                case 'ё': r = "yo"; break; case 'ж': r = "j"; break; case 'з': r = "z"; break;
                case 'и': r = "i"; break; case 'й': r = "y"; break; case 'к': r = "k"; break;
                case 'л': r = "l"; break; case 'м': r = "m"; break; case 'н': r = "n"; break;
                case 'о': r = "o"; break; case 'п': r = "p"; break; case 'р': r = "r"; break;
                case 'с': r = "s"; break; case 'т': r = "t"; break; case 'у': r = "u"; break;
                case 'ф': r = "f"; break; case 'х': r = "x"; break;
                case 'ц': r = wordStart ? "s" : "ts"; break;
                case 'ч': r = "ch"; break; case 'ш': r = "sh"; break; case 'щ': r = "sh"; break;
                case 'ъ': r = String.valueOf(TUTUQ); break; case 'ы': r = "i"; break; case 'ь': r = ""; break;
                case 'э': r = "e"; break; case 'ю': r = "yu"; break; case 'я': r = "ya"; break;
                case 'ў': r = "o" + OKINA; break; case 'қ': r = "q"; break;
                case 'ғ': r = "g" + OKINA; break; case 'ҳ': r = "h"; break;
                default: sb.append(c); continue;
            }
            if (up && !r.isEmpty()) {
                r = wordUpper ? r.toUpperCase(java.util.Locale.ROOT) : Character.toUpperCase(r.charAt(0)) + r.substring(1);
            }
            sb.append(r);
        }
        return sb.toString();
    }

    public static boolean isMostlyCyrillic(String s) {
        int cyr = 0, lat = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'А' && c <= 'ӿ') cyr++;
            else if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) lat++;
        }
        return cyr > lat;
    }

    // ------------------------------------------------------------ bo'laklash

    /** Matnni gap chegaralari bo'yicha max uzunlikdagi bo'laklarga ajratadi. */
    public static List<String> split(String text, int max) {
        List<String> out = new ArrayList<>();
        text = text.trim();
        if (text.length() <= max) { out.add(text); return out; }
        String[] sentences = text.split("(?<=[.!?…;\\n])\\s+");
        StringBuilder cur = new StringBuilder();
        for (String s : sentences) {
            while (s.length() > max) { // juda uzun gap — vergul yoki bo'sh joy bo'yicha
                int cut = s.lastIndexOf(", ", max - 1);   // vergul bilan birga ham max dan oshmasin
                if (cut < max / 2) cut = s.lastIndexOf(' ', max);
                boolean hard = cut < max / 3;          // bo'sh joy yo'q — so'z o'rtasidan kesiladi
                if (hard) cut = max;
                if (cur.length() > 0) { out.add(cur.toString().trim()); cur.setLength(0); }
                String head = s.substring(0, cut + (!hard && s.charAt(cut) == ',' ? 1 : 0)).trim();
                if (!head.isEmpty()) out.add(head);
                s = s.substring(hard ? cut : cut + 1).trim();
            }
            if (s.isEmpty()) continue;
            if (cur.length() > 0 && cur.length() + s.length() + 1 > max) { out.add(cur.toString().trim()); cur.setLength(0); }
            cur.append(cur.length() > 0 ? " " : "").append(s);
        }
        if (cur.toString().trim().length() > 0) out.add(cur.toString().trim());
        return out;
    }

    /** Taxminiy o'qish vaqti (soniya), ~14 belgi/soniya. */
    public static double estimateSeconds(String s) { return s.trim().length() / 14.0; }
}
