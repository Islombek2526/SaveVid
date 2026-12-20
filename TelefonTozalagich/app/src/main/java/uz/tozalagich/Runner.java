package uz.tozalagich;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/** Skriptni joriy jarayon huquqlari bilan ishga tushiradi (ilova yoki Shizuku/shell). */
public final class Runner {
    private Runner() {}

    public static String exec(String script, String mode) {
        StringBuilder out = new StringBuilder();
        try {
            Process p = new ProcessBuilder("sh", "-c", script, "tozala", mode)
                    .redirectErrorStream(true).start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) out.append(line).append('\n');
            }
            p.waitFor();
        } catch (Exception e) {
            out.append("\nXato: ").append(e);
        }
        return out.toString();
    }
}
