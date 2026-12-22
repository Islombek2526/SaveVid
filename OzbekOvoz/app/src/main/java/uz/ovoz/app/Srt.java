package uz.ovoz.app;

import java.util.List;
import java.util.Locale;

/** So'zlar vaqtidan SRT subtitr fayli. */
final class Srt {
    private Srt() {}

    static String build(List<Eleven.Word> words, int maxWords, double maxSec) {
        StringBuilder out = new StringBuilder();
        int n = 0, i = 0;
        while (i < words.size()) {
            int j = i;
            StringBuilder line = new StringBuilder();
            String speaker = words.get(i).speaker;
            while (j < words.size()) {
                Eleven.Word w = words.get(j);
                if (j > i && (j - i >= maxWords || w.end - words.get(i).start > maxSec
                        || (speaker != null && !speaker.isEmpty() && !speaker.equals(w.speaker)))) break;
                if (line.length() > 0) line.append(' ');
                line.append(w.text);
                j++;
                if (w.text.matches(".*[.!?…]$")) break;
            }
            n++;
            double a = words.get(i).start, b = Math.max(words.get(j - 1).end, a + 0.3);
            out.append(n).append('\n').append(ts(a)).append(" --> ").append(ts(b)).append('\n').append(line).append("\n\n");
            i = j;
        }
        return out.toString();
    }

    static String ts(double s) {
        long ms = Math.round(Math.max(0, s) * 1000);
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000);
    }
}
