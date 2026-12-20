package uz.antiradar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Point;
import android.view.MotionEvent;

import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.Projection;
import org.osmdroid.views.overlay.Overlay;

/** Xaritada kameralarni chizadi (faqat ko'rinib turganlarini — tez ishlashi uchun). */
public class CameraOverlay extends Overlay {
    public interface TapListener { void onCameraTap(CameraDb.Cam c); }

    private final Context ctx;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Point pt = new Point();
    private final float d;
    private TapListener tap;

    public CameraOverlay(Context c) {
        ctx = c;
        d = c.getResources().getDisplayMetrics().density;
        stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(2 * d); stroke.setColor(0xFFFFFFFF);
        text.setColor(0xFFFFFFFF); text.setTextAlign(Paint.Align.CENTER); text.setFakeBoldText(true);
    }

    public void setTapListener(TapListener t) { tap = t; }

    private static int color(CameraDb.Cam c) {
        if (c.user) return 0xFFFFA000;
        return c.type == CameraDb.RADAR ? 0xFFE53935 : 0xFF1E88E5;
    }

    @Override public void draw(Canvas c, MapView map, boolean shadow) {
        if (shadow) return;
        Projection pj = map.getProjection();
        BoundingBox bb = pj.getBoundingBox();
        double zoom = map.getZoomLevelDouble();
        float r = (float) (zoom >= 15 ? 9 : zoom >= 12 ? 6 : 3.5) * d;
        text.setTextSize(r * 1.3f);
        for (CameraDb.Cam k : CameraDb.get(ctx)) {
            if (k.lat < bb.getLatSouth() || k.lat > bb.getLatNorth() || k.lon < bb.getLonWest() || k.lon > bb.getLonEast()) continue;
            pj.toPixels(new GeoPoint(k.lat, k.lon), pt);
            fill.setColor(color(k));
            c.drawCircle(pt.x, pt.y, r, fill);
            if (zoom >= 12) c.drawCircle(pt.x, pt.y, r, stroke);
            if (zoom >= 15) c.drawText(k.type == CameraDb.RADAR ? "R" : k.type == CameraDb.MOBILE ? "M" : "K", pt.x, pt.y + r * 0.45f, text);
        }
    }

    @Override public boolean onSingleTapConfirmed(MotionEvent e, MapView map) {
        if (tap == null) return false;
        Projection pj = map.getProjection();
        CameraDb.Cam best = null; double bestD = 28 * d * 28 * d;
        for (CameraDb.Cam k : CameraDb.get(ctx)) {
            pj.toPixels(new GeoPoint(k.lat, k.lon), pt);
            double dx = pt.x - e.getX(), dy = pt.y - e.getY(), dd = dx * dx + dy * dy;
            if (dd < bestD) { bestD = dd; best = k; }
        }
        if (best == null) return false;
        tap.onCameraTap(best);
        return true;
    }
}
