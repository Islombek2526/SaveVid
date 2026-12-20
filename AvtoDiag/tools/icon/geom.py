# Ilova belgisi geometriyasi (shapely: pip install shapely).
# python3 tools/icon/export.py — drawable/ic_launcher_foreground.xml ni qayta yozadi;
# node tools/icon/store.js — store/ dagi Play belgisi va bannerlarni chizadi (Playwright + Chromium).
import sys, math, json, os
from shapely.geometry import Polygon, Point, box, MultiPolygon
from shapely.ops import unary_union
from shapely import affinity

def rbox(x0, y0, x1, y1, r):
    return box(x0 + r, y0 + r, x1 - r, y1 - r).buffer(r, quad_segs=16)

def rpoly(pts, r):
    return Polygon(pts).buffer(-r, join_style='mitre').buffer(r, quad_segs=16)

def wrench(length=64, w=7.5, head_r=9.5, jaw=4.0, tail_r=6.0, hole=2.6):
    half = length / 2
    hx = half - head_r          # head centre
    tx = -half + tail_r         # tail centre
    handle = box(tx, -w / 2, hx, w / 2)
    head = Point(hx, 0).buffer(head_r, quad_segs=24)
    notch = unary_union([box(hx, -jaw, hx + head_r + 2, jaw), Point(hx, 0).buffer(jaw, quad_segs=16)])
    head = head.difference(notch)
    tail = Point(tx, 0).buffer(tail_r, quad_segs=24).difference(Point(tx, 0).buffer(hole, quad_segs=16))
    # handle meets the head smoothly
    g = unary_union([handle, head, tail])
    return g

def place(g, angle, cx, cy):
    return affinity.translate(affinity.rotate(g, angle, origin=(0, 0)), cx, cy)

def car_front():
    cabin = rpoly([(40.5, 33), (67.5, 33), (75.5, 50.5), (32.5, 50.5)], 3.5)
    body = rbox(25, 48, 83, 70, 6)
    mirrors = unary_union([rbox(21.5, 47.5, 28, 53, 2), rbox(80, 47.5, 86.5, 53, 2)])
    wheels = unary_union([rbox(29, 64, 41, 76, 3), rbox(67, 64, 79, 76, 3)])
    car = unary_union([cabin, body, mirrors, wheels])
    windshield = rpoly([(43.5, 37), (64.5, 37), (70.5, 48), (37.5, 48)], 1.5)
    lights = unary_union([rbox(30, 54.5, 41.5, 60.5, 3), rbox(66.5, 54.5, 78, 60.5, 3)])
    grille = rbox(46, 60, 62, 64.5, 2.25)
    bumper_gap = box(25, 70, 83, 71.6)   # thin line between body and tyres
    car = car.difference(windshield).difference(lights).difference(grille)
    return car

def car_side():
    body = rpoly([(23, 65), (24, 49), (33, 37.5), (60, 36.5), (71, 47), (84, 51), (86, 65)], 3)
    wheel_c = [(37, 65.5), (73, 65.5)]
    arches = unary_union([Point(c).buffer(9.2, quad_segs=24) for c in wheel_c])
    body = body.difference(arches)
    wheels = unary_union([Point(c).buffer(7.2, quad_segs=24).difference(Point(c).buffer(2.6, quad_segs=16)) for c in wheel_c])
    windows = rpoly([(30.5, 48), (35, 41), (57.5, 40.3), (66.5, 48)], 1.2).difference(box(46.5, 30, 49.5, 60))
    body = body.difference(windows)
    light = rbox(78.5, 52.5, 84.5, 56, 1.7)
    body = body.difference(light)
    return unary_union([body, wheels])

def to_path(g, prec=2):
    if g.is_empty:
        return ''
    polys = list(g.geoms) if hasattr(g, 'geoms') else [g]
    out = []
    def ring(coords):
        pts = list(coords)[:-1]
        s = 'M' + ' L'.join(f'{x:.{prec}f},{y:.{prec}f}' for x, y in pts) + 'Z'
        return s
    for p in polys:
        if p.geom_type != 'Polygon':
            continue
        out.append(ring(p.exterior.coords))
        for h in p.interiors:
            out.append(ring(h.coords))
    return ''.join(out)

def variant(name='D2'):
    """Yakuniy belgi: oq mashina (old tomondan) va pastki o'ngda kalitli doira; orada 2.6 birlik bo'shliq."""
    gap = 2.6
    sc, dx, dy, bc, br = 0.84, -5, -4, 68.5, 12.5
    c = affinity.scale(car_front(), sc, sc, origin=(54, 54))
    c = affinity.translate(c, dx, dy)
    badge = Point(bc, bc).buffer(br, quad_segs=32)
    w = place(wrench(br * 1.62, br * 0.28, br * 0.42, br * 0.17, br * 0.27, br * 0.11), -45, bc, bc)
    b = badge.difference(w)
    c = c.difference(badge.buffer(gap))
    return [c, b]


if __name__ == '__main__':
    res = {}
    for n in sys.argv[1:] or ['D2']:
        parts = variant(n)
        res[n] = [to_path(p) for p in parts]
        # safe-zone check: farthest point from centre
        far = max(math.hypot(x - 54, y - 54) for p in parts for g in (list(p.geoms) if hasattr(p, 'geoms') else [p]) for x, y in g.exterior.coords)
        res[n + '_far'] = round(far, 2)
    json.dump(res, open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'paths.json'), 'w'))
    print({k: v for k, v in res.items() if k.endswith('_far')})
