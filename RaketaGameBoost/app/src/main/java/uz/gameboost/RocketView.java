package uz.gameboost;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Raketa animatsiyasi: yonish (tozalash vaqtida) → tepaga uchish → natija. */
public class RocketView extends View {
    public interface Listener { void onFinished(); }

    private static final int IGNITION = 0, LAUNCH = 1, RESULT = 2, FADE = 3, DONE = 4;
    private static final long MIN_IGNITION_MS = 1000, FADE_MS = 300;
    private long RESULT_MS = 1300;
    private String loading = "Tezlashtirilmoqda";

    private int state = IGNITION;
    private long stateStart, startTime;
    private String line1, line2;
    private boolean resultReady;
    private Listener listener;

    private final Random rnd = new Random();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path body = new Path(), nose = new Path(), fins = new Path(), flame = new Path();
    private final List<float[]> smoke = new ArrayList<>(); // x, y, vx, vy, r, life(0..1)
    private final List<float[]> stars = new ArrayList<>();
    private long lastFrame;
    private float rocketY;

    public RocketView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_HARDWARE, null);
        body.moveTo(54, 18); body.cubicTo(65, 29, 67, 44, 67, 60); body.lineTo(67, 76); body.lineTo(41, 76);
        body.lineTo(41, 60); body.cubicTo(41, 44, 43, 29, 54, 18); body.close();
        nose.moveTo(54, 18); nose.cubicTo(59.5f, 23.5f, 63, 30, 64.7f, 38); nose.lineTo(43.3f, 38);
        nose.cubicTo(45, 30, 48.5f, 23.5f, 54, 18); nose.close();
        fins.moveTo(42, 58); fins.lineTo(30, 80); fins.lineTo(42, 75); fins.close();
        fins.moveTo(66, 58); fins.lineTo(78, 80); fins.lineTo(66, 75); fins.close();
        text.setTextAlign(Paint.Align.CENTER);
        startTime = stateStart = System.currentTimeMillis();
    }

    public void setListener(Listener l) { listener = l; }
    public void setLoadingText(String t) { loading = t; }
    public void setResultDuration(long ms) { RESULT_MS = ms; }

    /** Tozalash tugaganda chaqiriladi. */
    public void setResult(String l1, String l2) {
        line1 = l1; line2 = l2; resultReady = true;
        invalidate();
    }

    public void skip() {
        if (state == RESULT) go(FADE);
    }

    private void go(int s) { state = s; stateStart = System.currentTimeMillis(); }

    @Override protected void onDraw(Canvas c) {
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        long t = now - stateStart;
        int w = getWidth(), h = getHeight();
        float size = Math.min(w, h) * 0.42f;
        float k = size / 108f;
        float baseY = h * 0.62f;
        float cx = w / 2f;

        if (stars.isEmpty()) for (int i = 0; i < 60; i++)
            stars.add(new float[]{rnd.nextFloat() * w, rnd.nextFloat() * h, 1 + rnd.nextFloat() * 2.5f, rnd.nextFloat()});

        // --- holat o'tishlari ---
        if (state == IGNITION && resultReady && now - startTime >= MIN_IGNITION_MS) {
            go(LAUNCH); t = 0;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        if (state == RESULT && t > RESULT_MS) { go(FADE); t = 0; }
        if (state == FADE && t > FADE_MS) {
            go(DONE);
            if (listener != null) listener.onFinished();
            return;
        }

        // --- fon: qorong'i kosmos ---
        float overlay = Math.min(1f, (now - startTime) / 300f);
        if (state == FADE) overlay *= 1f - t / (float) FADE_MS;
        c.save();
        p.setShader(new LinearGradient(0, 0, 0, h,
                Color.argb((int) (235 * overlay), 8, 10, 40), Color.argb((int) (235 * overlay), 40, 20, 70), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        float speed = state == LAUNCH ? 900 : 15;
        for (float[] s : stars) {
            s[1] += speed * dt * (0.5f + s[2] / 3f);
            if (s[1] > h) { s[1] = 0; s[0] = rnd.nextFloat() * w; }
            float tw = 0.5f + 0.5f * (float) Math.sin(now / 300.0 + s[3] * 10);
            p.setColor(Color.argb((int) (200 * overlay * tw), 255, 255, 255));
            if (state == LAUNCH) { p.setStrokeWidth(s[2]); c.drawLine(s[0], s[1], s[0], s[1] - s[2] * 12, p); }
            else c.drawCircle(s[0], s[1], s[2], p);
        }

        // --- raketa joylashuvi ---
        float shake = 0;
        if (state == IGNITION) {
            float ramp = Math.min(1f, (now - startTime) / 800f);
            shake = (rnd.nextFloat() * 2 - 1) * 2.2f * k * ramp;
            rocketY = baseY + (rnd.nextFloat() * 2 - 1) * 1.2f * k * ramp;
        } else if (state == LAUNCH) {
            float s = t / 1000f;
            rocketY = baseY - (h * 2.2f) * s * s;
            if (rocketY < -size) { go(RESULT); }
        }
        boolean rocketVisible = state == IGNITION || state == LAUNCH;
        float nozzleX = cx + shake, nozzleY = rocketY + (79 - 54) * k;

        // --- tutun ---
        if (rocketVisible) {
            int n = state == LAUNCH ? 5 : 3;
            for (int i = 0; i < n; i++) {
                float vx = state == IGNITION ? (rnd.nextFloat() * 2 - 1) * 260 : (rnd.nextFloat() * 2 - 1) * 60;
                float vy = state == IGNITION ? 40 + rnd.nextFloat() * 80 : 120 + rnd.nextFloat() * 160;
                smoke.add(new float[]{nozzleX + (rnd.nextFloat() * 2 - 1) * 6 * k, nozzleY + 12 * k, vx, vy, (4 + rnd.nextFloat() * 5) * k, 1f});
            }
        }
        Iterator<float[]> it = smoke.iterator();
        while (it.hasNext()) {
            float[] s = it.next();
            s[0] += s[2] * dt; s[1] += s[3] * dt; s[2] *= 0.97f; s[3] *= 0.97f;
            s[4] += 14 * k * dt; s[5] -= dt * 0.8f;
            if (s[5] <= 0) { it.remove(); continue; }
            p.setColor(Color.argb((int) (150 * s[5] * overlay), 225, 225, 235));
            c.drawCircle(s[0], s[1], s[4], p);
        }

        // --- raketa ---
        if (rocketVisible) {
            c.save();
            c.translate(cx + shake - 54 * k, rocketY - 54 * k);
            c.scale(k, k);
            float fl = (state == LAUNCH ? 30 : 10 + 10 * Math.min(1f, (now - startTime) / 700f)) * (0.8f + rnd.nextFloat() * 0.4f);
            flame.reset(); flame.moveTo(46, 78); flame.lineTo(54, 78 + fl * 1.15f); flame.lineTo(62, 78); flame.close();
            p.setColor(0xFFFF6D00); c.drawPath(flame, p);
            flame.reset(); flame.moveTo(49, 78); flame.lineTo(54, 78 + fl * 0.8f); flame.lineTo(59, 78); flame.close();
            p.setColor(0xFFFFC400); c.drawPath(flame, p);
            flame.reset(); flame.moveTo(51.5f, 78); flame.lineTo(54, 78 + fl * 0.45f); flame.lineTo(56.5f, 78); flame.close();
            p.setColor(0xFFFFFDE7); c.drawPath(flame, p);
            p.setColor(0xFFE53935); c.drawPath(fins, p);
            p.setColor(0xFFF5F5F5); c.drawPath(body, p);
            p.setColor(0xFFE53935); c.drawPath(nose, p);
            p.setColor(0xFF90A4AE); c.drawRect(45, 76, 63, 79, p);
            p.setColor(0xFFFFFFFF); c.drawCircle(54, 51, 8, p);
            p.setColor(0xFF42A5F5); c.drawCircle(54, 51, 5.5f, p);
            p.setColor(0x88FFFFFF); c.drawCircle(52, 49, 1.8f, p);
            c.restore();
        }

        // --- matnlar ---
        if (state == IGNITION) {
            int dots = (int) ((now / 350) % 4);
            text.setColor(Color.argb((int) (255 * overlay), 255, 255, 255));
            text.setTextSize(20 * getResources().getDisplayMetrics().scaledDensity);
            text.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText(loading + "...".substring(0, dots), cx, h * 0.88f, text);
        } else if (state == RESULT || state == FADE) {
            float sd = getResources().getDisplayMetrics().scaledDensity;
            float a = state == FADE ? 1f - t / (float) FADE_MS : 1f;
            float sc = state == RESULT ? Math.min(1f, 0.6f + t / 250f * 0.4f) : 1f;
            c.save();
            c.scale(sc, sc, cx, h / 2f);
            float bw = Math.min(w * 0.82f, 360 * sd), bh = (line2 == null ? 90 : 120) * sd;
            RectF r = new RectF(cx - bw / 2, h / 2f - bh / 2, cx + bw / 2, h / 2f + bh / 2);
            p.setColor(Color.argb((int) (245 * a), 255, 255, 255));
            c.drawRoundRect(r, 28 * sd, 28 * sd, p);
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextSize(24 * sd);
            text.setColor(Color.argb((int) (255 * a), 26, 35, 126));
            c.drawText(line1 == null ? "" : line1, cx, r.top + (line2 == null ? 55 : 52) * sd, text);
            if (line2 != null) {
                text.setTypeface(Typeface.DEFAULT);
                text.setTextSize(15 * sd);
                text.setColor(Color.argb((int) (255 * a), 90, 90, 110));
                c.drawText(line2, cx, r.top + 88 * sd, text);
            }
            c.restore();
        }
        c.restore();
        postInvalidateOnAnimation();
    }
}
