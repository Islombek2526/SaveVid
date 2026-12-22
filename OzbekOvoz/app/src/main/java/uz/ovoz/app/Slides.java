package uz.ovoz.app;

import android.graphics.*;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** "Avto video" kadrlarini chizadi: rasmlar (Ken Burns), viktorina, taqqoslash, subtitrlar. */
final class Slides {
    final Scenario.Project p;
    final File dir;
    final int W, H;
    final double[] starts;
    final Scenario.Phase[] phases;
    private final Map<Integer, Bitmap> cache = new HashMap<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Matrix mx = new Matrix();

    static final int GREEN = 0xFF22C55E, RED = 0xFFEF4444, YELLOW = 0xFFFACC15, PURPLE1 = 0xFF2A1466, PURPLE2 = 0xFF6D28D9;

    Slides(Scenario.Project p, File dir, int w, int h) {
        this.p = p; this.dir = dir; this.W = w; this.H = h;
        starts = Scenario.starts(p);
        phases = new Scenario.Phase[p.scenes.size()];
        for (int i = 0; i < phases.length; i++) phases[i] = Scenario.phase(p, p.scenes.get(i));
    }

    double duration() { return starts[starts.length - 1]; }

    int sceneAt(double t) {
        for (int i = 0; i < p.scenes.size(); i++) if (t < starts[i + 1]) return i;
        return p.scenes.size() - 1;
    }

    // ------------------------------------------------------------------ Rasmlar

    Bitmap image(int i) {
        if (i < 0 || i >= p.scenes.size()) return null;
        if (cache.containsKey(i)) return cache.get(i);
        // Xotirani tejash: faqat yaqin sahnalar rasmlari saqlanadi
        for (Integer k : cache.keySet().toArray(new Integer[0])) {
            if (Math.abs(k - i) > 1 && p.format != Scenario.COMPARE) {
                Bitmap b = cache.remove(k);
                if (b != null) b.recycle();
            }
        }
        Bitmap b = null;
        String f = p.scenes.get(i).imageFile;
        if (f != null && !f.isEmpty()) {
            File file = new File(dir, f);
            if (file.exists()) b = decode(file, p.format == Scenario.COMPARE ? Math.max(W, H) / 2 : Math.max(W, H));
        }
        cache.put(i, b);
        return b;
    }

    static Bitmap decode(File f, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        int s = 1;
        while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = s;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
    }

    void release() {
        for (Bitmap b : cache.values()) if (b != null) b.recycle();
        cache.clear();
    }

    // ------------------------------------------------------------------ Chizish

    void draw(Canvas c, double t) {
        int i = sceneAt(t);
        double local = t - starts[i];
        switch (p.format) {
            case Scenario.QUIZ_FLAG: drawFlagQuiz(c, i, local); break;
            case Scenario.QUIZ_DETECTIVE: drawDetective(c, i, local); break;
            case Scenario.COMPARE: drawCompare(c, i, local); break;
            default: drawImageScene(c, i, local);
        }
        if (i == 0 && local < 2.8 && p.title != null && !p.title.isEmpty() && !Scenario.isQuiz(p.format)) {
            float a = (float) Math.min(1, Math.min(local / 0.3, (2.8 - local) / 0.4));
            drawTitle(c, p.title, a);
        }
    }

    private void drawImageScene(Canvas c, int i, double local) {
        c.drawColor(p.format == Scenario.STICKMAN || p.format == Scenario.FINANCE ? Color.WHITE : Color.BLACK);
        double dur = starts[i + 1] - starts[i];
        drawKenBurns(c, i, image(i), local / Math.max(0.1, dur), 255);
        double fade = 0.35;
        if (i > 0 && local < fade) {
            // Oldingi sahnadan silliq o'tish
            Bitmap prev = image(i - 1);
            int alpha = (int) (255 * (1 - local / fade));
            drawKenBurns(c, i - 1, prev, 1.0, alpha);
        }
        if (p.format == Scenario.HORROR) {
            paint.setShader(new RadialGradient(W / 2f, H / 2f, Math.max(W, H) * 0.75f,
                    new int[]{0x00000000, 0x55000000, 0xE0000000}, new float[]{0.3f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, W, H, paint);
            paint.setShader(null);
        }
        if (p.subtitles) drawSubtitle(c, p.scenes.get(i), local - phases[i].voiceStart, local < phases[i].voiceEnd + 0.3);
    }

    private void drawKenBurns(Canvas c, int i, Bitmap b, double prog, int alpha) {
        if (b == null) { placeholder(c, i, alpha); return; }
        float base = Math.max(W / (float) b.getWidth(), H / (float) b.getHeight());
        float zoom = (float) (1.04 + 0.12 * ease(prog));
        boolean in = i % 2 == 0;
        float s = base * (in ? zoom : (1.16f + 1.04f - zoom));
        float dw = b.getWidth() * s, dh = b.getHeight() * s;
        float pan = (float) ((i % 3 - 1) * 0.04 * (prog - 0.5));
        float x = (W - dw) / 2f + pan * W, y = (H - dh) / 2f;
        mx.reset();
        mx.postScale(s, s);
        mx.postTranslate(x, y);
        paint.setAlpha(alpha);
        c.drawBitmap(b, mx, paint);
        paint.setAlpha(255);
    }

    private void placeholder(Canvas c, int i, int alpha) {
        int[][] g = {{0xFF0F766E, 0xFF134E4A}, {0xFF1D4ED8, 0xFF1E1B4B}, {0xFF9D174D, 0xFF4C0519}, {0xFFB45309, 0xFF431407}};
        int[] col = g[i % g.length];
        paint.setShader(new LinearGradient(0, 0, W, H, col[0], col[1], Shader.TileMode.CLAMP));
        paint.setAlpha(alpha);
        c.drawRect(0, 0, W, H, paint);
        paint.setShader(null);
        paint.setAlpha(255);
    }

    // ------------------------------------------------------------------ Subtitr

    private void drawSubtitle(Canvas c, Scenario.Scene s, double tv, boolean show) {
        if (!show) return;
        int group = W < H ? 3 : 5;
        int[] win = Scenario.subtitleWindow(s, tv, group);
        if (win == null) return;
        float size = W * (W < H ? 0.075f : 0.042f);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(size);
        float gap = size * 0.3f, padX = size * 0.22f;
        float total = 0;
        String[] ws = new String[win[1] - win[0]];
        for (int k = 0; k < ws.length; k++) {
            ws[k] = s.words.get(win[0] + k);
            total += tp.measureText(ws[k]) + 2 * padX + (k > 0 ? gap : 0);
        }
        if (total > W * 0.92f) {
            float f = W * 0.92f / total;
            size *= f; gap *= f; padX *= f; total *= f;
            tp.setTextSize(size);
        }
        float x = (W - total) / 2f;
        float y = H * (W < H ? 0.74f : 0.86f);
        Paint.FontMetrics fm = tp.getFontMetrics();
        for (int k = 0; k < ws.length; k++) {
            float tw = tp.measureText(ws[k]);
            boolean active = win[0] + k == win[2];
            if (active) {
                paint.setColor(GREEN);
                rf.set(x, y + fm.ascent - size * 0.12f, x + tw + 2 * padX, y + fm.descent + size * 0.12f);
                c.drawRoundRect(rf, size * 0.25f, size * 0.25f, paint);
            }
            tp.setStyle(Paint.Style.STROKE);
            tp.setStrokeWidth(size * 0.14f);
            tp.setColor(active ? 0x00000000 : Color.BLACK);
            if (!active) c.drawText(ws[k], x + padX, y, tp);
            tp.setStyle(Paint.Style.FILL);
            tp.setColor(Color.WHITE);
            c.drawText(ws[k], x + padX, y, tp);
            x += tw + 2 * padX + gap;
        }
    }

    private void drawTitle(Canvas c, String title, float a) {
        float size = W * (W < H ? 0.07f : 0.045f);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(size);
        tp.setColor(Color.WHITE);
        StaticLayout l = layout(title.toUpperCase(Locale.ROOT), (int) (W * 0.84f));
        float top = H * 0.08f;
        paint.setColor(Color.argb((int) (200 * a), 0, 0, 0));
        rf.set(W * 0.05f, top - size * 0.5f, W * 0.95f, top + l.getHeight() + size * 0.5f);
        c.drawRoundRect(rf, size * 0.5f, size * 0.5f, paint);
        tp.setAlpha((int) (255 * a));
        c.save();
        c.translate(W * 0.08f, top);
        l.draw(c);
        c.restore();
        tp.setAlpha(255);
    }

    private StaticLayout layout(String text, int width) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), tp, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0, 1.05f).build();
    }

    // ------------------------------------------------------------------ Viktorina

    private void gradientBg(Canvas c, int a, int b) {
        paint.setShader(new LinearGradient(0, 0, 0, H, a, b, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, paint);
        paint.setShader(null);
    }

    private void drawFlagQuiz(Canvas c, int i, double local) {
        Scenario.Scene s = p.scenes.get(i);
        Scenario.Phase ph = phases[i];
        gradientBg(c, PURPLE1, PURPLE2);
        boolean vert = W < H;
        float u = Math.min(W, H);
        // sarlavha
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(u * 0.075f);
        tp.setColor(YELLOW);
        tp.setTextAlign(Paint.Align.CENTER);
        float topY = vert ? H * 0.1f : H * 0.12f;
        c.drawText(p.lang == 2 ? "GUESS THE FLAG" : p.lang == 1 ? "УГАДАЙ ФЛАГ" : "BAYROQNI TOPING", vert ? W / 2f : W * 0.3f, topY, tp);
        tp.setTextSize(u * 0.045f);
        tp.setColor(0xCCFFFFFF);
        c.drawText((i + 1) + " / " + p.scenes.size(), vert ? W / 2f : W * 0.3f, topY + u * 0.07f, tp);
        // bayroq kartasi
        float cw = vert ? W * 0.78f : W * 0.42f, ch = cw * 0.68f;
        float cx = vert ? W / 2f : W * 0.3f, cy = vert ? H * 0.34f : H * 0.55f;
        float pop = (float) Math.min(1, local / 0.25);
        float sc = 0.85f + 0.15f * (float) ease(pop);
        rf.set(cx - cw * sc / 2, cy - ch * sc / 2, cx + cw * sc / 2, cy + ch * sc / 2);
        paint.setColor(Color.WHITE);
        c.drawRoundRect(rf, u * 0.04f, u * 0.04f, paint);
        tp.setColor(Color.BLACK);
        tp.setTextSize(ch * 0.62f * sc);
        Paint.FontMetrics fm = tp.getFontMetrics();
        c.drawText(s.emoji, cx, cy - (fm.ascent + fm.descent) / 2, tp);
        tp.setTextAlign(Paint.Align.LEFT);
        // variantlar
        float ox = vert ? W * 0.12f : W * 0.58f, ow = vert ? W * 0.76f : W * 0.36f;
        float oy = vert ? H * 0.56f : H * 0.28f, oh = u * (vert ? 0.1f : 0.12f), og = oh * 0.3f;
        drawOptions(c, s, ph, local, ox, oy, ow, oh, og, 1);
        // taymer
        float by = vert ? oy + 3 * (oh + og) + og : H * 0.85f;
        drawTimer(c, ph, local, vert ? W * 0.12f : W * 0.58f, by, vert ? W * 0.76f : W * 0.36f, u * 0.03f);
    }

    private void drawOptions(Canvas c, Scenario.Scene s, Scenario.Phase ph, double local,
                             float ox, float oy, float ow, float oh, float og, int cols) {
        boolean reveal = local >= ph.answerStart;
        String letters = "ABCD";
        int n = Math.min(4, s.options.size());
        float colW = (ow - (cols - 1) * og) / cols;
        for (int k = 0; k < n; k++) {
            int col = k % cols, rowI = k / cols;
            float x = ox + col * (colW + og), y = oy + rowI * (oh + og);
            float appear = (float) Math.max(0, Math.min(1, (local - 0.15 - k * 0.12) / 0.25));
            if (appear <= 0) continue;
            boolean correct = k == s.answer;
            int bg = Color.WHITE, fg = 0xFF1F2937;
            if (reveal) {
                if (correct) { bg = GREEN; fg = Color.WHITE; }
                else { bg = 0x88FFFFFF; fg = 0x991F2937; }
            }
            paint.setColor(bg);
            paint.setAlpha((int) (Color.alpha(bg) * appear));
            rf.set(x, y, x + colW, y + oh);
            c.drawRoundRect(rf, oh / 2, oh / 2, paint);
            // harf doirasi
            paint.setColor(reveal && correct ? Color.WHITE : 0xFF6D28D9);
            paint.setAlpha((int) (255 * appear));
            float r = oh * 0.34f;
            c.drawCircle(x + oh / 2, y + oh / 2, r, paint);
            tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            tp.setTextSize(r * 1.1f);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setColor(reveal && correct ? GREEN : Color.WHITE);
            Paint.FontMetrics fm = tp.getFontMetrics();
            c.drawText(String.valueOf(letters.charAt(k)), x + oh / 2, y + oh / 2 - (fm.ascent + fm.descent) / 2, tp);
            tp.setTextAlign(Paint.Align.LEFT);
            tp.setColor(fg);
            float ts = oh * 0.38f;
            tp.setTextSize(ts);
            String txt = s.options.get(k) + (reveal && correct ? "  ✓" : "");
            float maxW = colW - oh * 1.2f;
            while (tp.measureText(txt) > maxW && ts > oh * 0.2f) { ts *= 0.92f; tp.setTextSize(ts); }
            fm = tp.getFontMetrics();
            c.drawText(txt, x + oh * 0.95f, y + oh / 2 - (fm.ascent + fm.descent) / 2, tp);
        }
        tp.setAlpha(255);
    }

    private void drawTimer(Canvas c, Scenario.Phase ph, double local, float x, float y, float w, float h) {
        double total = ph.timerEnd - ph.timerStart;
        double left = local < ph.timerStart ? total : Math.max(0, ph.timerEnd - local);
        float frac = (float) (left / total);
        paint.setColor(0x44FFFFFF);
        rf.set(x, y, x + w, y + h);
        c.drawRoundRect(rf, h / 2, h / 2, paint);
        paint.setColor(frac > 0.34f ? YELLOW : RED);
        rf.set(x, y, x + w * frac, y + h);
        if (frac > 0) c.drawRoundRect(rf, h / 2, h / 2, paint);
        if (local >= ph.timerStart && local < ph.timerEnd) {
            tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            tp.setTextSize(h * 2.2f);
            tp.setColor(Color.WHITE);
            tp.setTextAlign(Paint.Align.CENTER);
            c.drawText(String.valueOf((int) Math.ceil(left)), x + w / 2, y + h * 4f, tp);
            tp.setTextAlign(Paint.Align.LEFT);
        }
    }

    private void drawDetective(Canvas c, int i, double local) {
        Scenario.Scene s = p.scenes.get(i);
        Scenario.Phase ph = phases[i];
        gradientBg(c, 0xFF0B1E3F, 0xFF312E81);
        boolean vert = W < H;
        float u = Math.min(W, H);
        // rasm
        float ix = vert ? W * 0.06f : W * 0.04f, iy = vert ? H * 0.05f : H * 0.08f;
        float iw = vert ? W * 0.88f : W * 0.5f, ih = vert ? H * 0.38f : H * 0.84f;
        Bitmap b = image(i);
        c.save();
        rf.set(ix, iy, ix + iw, iy + ih);
        Path clip = new Path();
        clip.addRoundRect(rf, u * 0.03f, u * 0.03f, Path.Direction.CW);
        c.clipPath(clip);
        if (b != null) {
            float s2 = Math.max(iw / b.getWidth(), ih / b.getHeight()) * (float) (1.02 + 0.06 * ease(local / Math.max(1, ph.end)));
            mx.reset();
            mx.postScale(s2, s2);
            mx.postTranslate(ix + (iw - b.getWidth() * s2) / 2, iy + (ih - b.getHeight() * s2) / 2);
            c.drawBitmap(b, mx, paint);
        } else {
            paint.setColor(0xFF1E293B);
            c.drawRect(rf, paint);
        }
        c.restore();
        // savol
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(u * (vert ? 0.058f : 0.05f));
        tp.setColor(Color.WHITE);
        float qx = vert ? W * 0.06f : W * 0.58f, qw = vert ? W * 0.88f : W * 0.38f;
        float qy = vert ? iy + ih + H * 0.025f : H * 0.08f;
        StaticLayout l = layout("🕵 " + s.question, (int) qw);
        c.save();
        c.translate(qx, qy);
        l.draw(c);
        c.restore();
        float oy = qy + l.getHeight() + u * 0.04f;
        float oh = u * (vert ? 0.095f : 0.1f), og = oh * 0.25f;
        drawOptions(c, s, ph, local, qx, oy, qw, oh, og, vert ? 2 : 1);
        int rows = vert ? 2 : Math.min(4, s.options.size());
        drawTimer(c, ph, local, qx, oy + rows * (oh + og) + og, qw, u * 0.025f);
        // hikoya matni subtitr sifatida (savoldan oldin)
        if (p.subtitles && local < ph.voiceEnd && vert) {
            drawSubtitle(c, s, local - ph.voiceStart, true);
        }
    }

    // ------------------------------------------------------------------ Taqqoslash

    private void drawCompare(Canvas c, int i, double local) {
        gradientBg(c, 0xFF9CA3AF, 0xFFD9DCE1);
        boolean vert = W < H;
        float ground = H * (vert ? 0.8f : 0.84f);
        float maxPx = ground - H * 0.16f;
        double cur = p.scenes.get(i).sizeM;
        double prev = i > 0 ? p.scenes.get(i - 1).sizeM : cur;
        double k = ease(Math.min(1, local / 1.2));
        double viewM = (prev + (cur - prev) * k) * 1.25;
        if (viewM <= 0) viewM = 1;
        // yer
        paint.setColor(0xFF4B5563);
        c.drawRect(0, ground, W, H, paint);
        // o'lchov chizg'ichi
        double step = niceStep(viewM / 5);
        tp.setTypeface(Typeface.DEFAULT_BOLD);
        tp.setTextSize(Math.min(W, H) * 0.035f);
        tp.setTextAlign(Paint.Align.LEFT);
        paint.setColor(0x55000000);
        paint.setStrokeWidth(2);
        for (double m = step; m < viewM * 1.15; m += step) {
            float y = (float) (ground - m / viewM * maxPx);
            if (y < H * 0.05f) break;
            c.drawLine(W * 0.12f, y, W, y, paint);
            tp.setColor(0xFF111827);
            c.drawText(fmtM(m), W * 0.02f, y + tp.getTextSize() * 0.35f, tp);
        }
        // maxluqlar: joriy o'ngda, oldingilar chapga qarab
        float x = W * (vert ? 0.94f : 0.9f);
        for (int j = i; j >= 0 && x > W * 0.1f; j--) {
            Scenario.Scene s = p.scenes.get(j);
            float hpx = (float) (s.sizeM / viewM * maxPx);
            Bitmap b = image(j);
            float wpx = b == null ? hpx * 0.6f : hpx * b.getWidth() / (float) b.getHeight();
            wpx = Math.min(wpx, W * 0.7f);
            float left = x - wpx;
            float a = j == i ? (float) Math.min(1, local / 0.3) : 1f;
            rf.set(left, ground - hpx, x, ground);
            if (b != null) {
                paint.setAlpha((int) (255 * a));
                c.drawBitmap(b, null, rf, paint);
                paint.setAlpha(255);
            } else {
                paint.setColor(0xFF1F2937);
                paint.setAlpha((int) (255 * a));
                c.drawRoundRect(rf, wpx * 0.2f, wpx * 0.2f, paint);
                paint.setAlpha(255);
            }
            if (hpx > H * 0.03f || j == i) {
                tp.setTextAlign(Paint.Align.CENTER);
                tp.setColor(Color.WHITE);
                tp.setTextSize(Math.min(W, H) * (j == i ? 0.045f : 0.03f));
                String name = s.label.isEmpty() ? "" : s.label;
                c.drawText(name, (left + x) / 2, ground + tp.getTextSize() * 1.3f, tp);
                tp.setColor(YELLOW);
                c.drawText(fmtM(s.sizeM), (left + x) / 2, ground + tp.getTextSize() * 2.5f, tp);
            }
            x = left - W * 0.03f;
        }
        tp.setTextAlign(Paint.Align.LEFT);
        if (p.subtitles) drawSubtitle(c, p.scenes.get(i), local - phases[i].voiceStart, local < phases[i].voiceEnd + 0.3);
    }

    static double niceStep(double raw) {
        if (raw <= 0) return 1;
        double e = Math.pow(10, Math.floor(Math.log10(raw)));
        double f = raw / e;
        return (f < 1.5 ? 1 : f < 3.5 ? 2 : f < 7.5 ? 5 : 10) * e;
    }

    static String fmtM(double m) {
        if (m >= 1000) return String.format(Locale.US, "%.1f km", m / 1000).replace(".0 ", " ");
        if (m >= 10) return Math.round(m) + " m";
        if (m >= 1) return String.format(Locale.US, "%.1f m", m).replace(".0 ", " ");
        return Math.round(m * 100) + " sm";
    }

    static double ease(double x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }
}
