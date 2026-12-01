"""
Generates Ridge's four layered scenes (Mountains, Dunes, Skyline, Sea) as vector data on the 1920 x 1080 grid.

Writes app/src/main/assets/scenes/<id>.json for the app and, with --preview <dir>, an SVG of each scene with
a sample clock for checking the design in a browser.

Each scene: a sky gradient (4 stops), a sun position and halo, then `back` layers (behind the clock) and
`front` layers (in front of it). A layer is {d: SVG path (M, L, C, Z, absolute), top: ARGB, bottom: ARGB,
y0, y1: the gradient's span}; an optional `alpha` fades it. Glints are small rounded bars lit by the sun.

Everything is deterministic (fixed seeds), so re-running gives the same art.
"""
import json
import math
import os
import random
import sys

W, H = 1920, 1080
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
OUT = os.path.join(ROOT, 'app', 'src', 'main', 'assets', 'scenes')


# ---------------------------------------------------------------- helpers

def f(x):
    return ('%.1f' % x).rstrip('0').rstrip('.')


def noise1d(seed, n=64):
    rnd = random.Random(seed)
    pts = [rnd.uniform(-1, 1) for _ in range(n + 1)]

    def at(t):  # t in 0..1, smooth value noise
        x = t * n
        i = int(math.floor(x)) % n
        u = x - math.floor(x)
        u = u * u * (3 - 2 * u)
        return pts[i] * (1 - u) + pts[i + 1] * u
    return at


def fbm(seed, octaves=5, base=3.0, gain=0.5):
    layers = [noise1d(seed * 31 + o) for o in range(octaves)]

    def at(t):
        a, amp, freq = 0.0, 1.0, base
        for o in range(octaves):
            a += layers[o]((t * freq) % 1.0) * amp
            amp *= gain
            freq *= 2.03
        return a
    return at


def ridge_path(fn, step=6, bottom=H):
    """A filled silhouette under the curve y = fn(x)."""
    pts = [(x, fn(x)) for x in range(0, W + step, step)]
    d = 'M0 %s ' % f(bottom) + ' '.join('L%s %s' % (f(x), f(y)) for x, y in pts) + ' L%d %s Z' % (W, f(bottom))
    return d


def smooth_path(points, bottom=H, close=True):
    """Catmull-Rom through points, as cubic Beziers, closed down to the bottom edge."""
    p = points
    d = 'M%s %s L%s %s' % (f(p[0][0]), f(bottom), f(p[0][0]), f(p[0][1]))
    for i in range(len(p) - 1):
        p0 = p[i - 1] if i > 0 else p[i]
        p1, p2 = p[i], p[i + 1]
        p3 = p[i + 2] if i + 2 < len(p) else p2
        c1 = (p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6)
        c2 = (p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6)
        d += ' C%s %s %s %s %s %s' % (f(c1[0]), f(c1[1]), f(c2[0]), f(c2[1]), f(p2[0]), f(p2[1]))
    if close:
        d += ' L%s %s Z' % (f(p[-1][0]), f(bottom))
    return d


def layer(d, top, bottom, y0, y1, alpha=1.0, clip=False, role=None):
    """
    [clip]: drawn only inside the layer before it (shadow faces stay on their mountain).
    [role]: 'haze' thins out at night; 'lights' (windows) glow at night and are faint by day.
    Other layers darken and cool at night.
    """
    l = {'d': d, 'top': top, 'bottom': bottom, 'y0': y0, 'y1': y1, 'alpha': alpha}
    if clip:
        l['clip'] = True
    if role:
        l['role'] = role
    return l


def rect(x, y, w, h):
    return 'M%s %s L%s %s L%s %s L%s %s Z' % (f(x), f(y), f(x + w), f(y), f(x + w), f(y + h), f(x), f(y + h))


def tri(x, base, w, h):
    return 'M%s %s L%s %s L%s %s Z' % (f(x - w / 2), f(base), f(x), f(base - h), f(x + w / 2), f(base))


# ---------------------------------------------------------------- mountains

def frange(a, b, step):
    x = a
    if step > 0:
        while x <= b:
            yield x
            x += step
    else:
        while x >= b:
            yield x
            x += step


def peaks_fn(peaks, base, detail_seed, detail=8.0, scale=6.0):
    """A range as overlapping cones (centre, height, left slope, right slope) plus fine fractal detail."""
    n = fbm(detail_seed, 5, scale)

    def fn(x):
        h = 0.0
        for c, ph, sl, sr in peaks:
            s = sl if x < c else sr
            h = max(h, ph - abs(x - c) * s)
        return base - h + n(x / W) * detail
    return fn


def faces(fn, peaks, base, side=-1, width=0.55, step=6):
    """Shadow faces: for each peak, the slope on [side] (-1 left, +1 right) of a crease from the summit."""
    out = []
    for c, ph, sl, sr in peaks:
        slope = sl if side < 0 else sr
        reach = ph / slope * width
        x_end = c + side * reach
        top = [(x, fn(x)) for x in frange(c, x_end, side * step)]
        if len(top) < 2:
            continue
        yc = fn(c)
        # The crease falls from the summit, bowing outwards, to the foot of the range.
        # It ends at the foot of the range; the layer fades the shadow out before then, so no edge shows.
        crease = [(c + side * reach * (t ** 1.7) * 0.35, yc + (base + 40 - yc) * t) for t in [i / 8 for i in range(9)]]
        pts = top + [(x_end, base + 40)] + list(reversed(crease))
        out.append('M' + ' L'.join('%s %s' % (f(x), f(y)) for x, y in pts) + ' Z')
    return ' '.join(out)


def mountains():
    far_p = [(90, 120, .5, .62), (430, 190, .42, .58), (610, 150, .7, .5), (1010, 140, .45, .5), (1290, 230, .62, .44), (1450, 170, .5, .7), (1820, 150, .48, .5)]
    mid_p = [(-60, 130, .6, .66), (300, 160, .72, .52), (520, 110, .5, .8), (860, 150, .66, .6), (1160, 120, .5, .75), (1530, 200, .58, .64), (1900, 140, .7, .5)]
    near_p = [(150, 100, .5, .4), (520, 70, .4, .6), (760, 140, .52, .46), (1240, 90, .4, .5), (1620, 150, .55, .42), (2000, 90, .5, .5)]
    far = peaks_fn(far_p, 560, 11, 5, 9)
    mid = peaks_fn(mid_p, 600, 23, 7, 6)
    near = peaks_fn(near_p, 610, 37, 9, 7)       # in front of the clock: its peaks cover the digits' feet
    hills = peaks_fn([(300, 70, .25, .3), (980, 55, .2, .25), (1600, 80, .3, .22)], 800, 51, 6, 4)
    ground_n = fbm(71, 3, 1.6)
    ground = lambda x: 900 + ground_n(x / W) * 16

    rnd = random.Random(5)
    pines = []
    for cx, spread, count in ((260, 170, 22), (1500, 220, 30), (900, 90, 9)):
        for _ in range(count):
            x = cx + rnd.gauss(0, spread / 2)
            h = rnd.uniform(24, 54) * (1 - abs(x - cx) / (spread * 1.6))
            if h < 12:
                continue
            pines.append(tri(x, hills(x) + 8, h * 0.38, h))
    back = [
        layer(ridge_path(far), 0xFF6E6B66, 0xFF64615D, 340, 600),
        layer(faces(far, far_p, 560), 0x26000000, 0x00000000, 330, 580, clip=True),
        layer(rect(0, 470, W, 170), 0x00FFFFFF, 0x1AFFFFFF, 470, 640, role='haze'),  # valley haze
        layer(ridge_path(mid), 0xFF505053, 0xFF424346, 400, 660),
        layer(faces(mid, mid_p, 600), 0x3A000000, 0x00000000, 390, 630, clip=True),
    ]
    front = [
        layer(ridge_path(near), 0xFF303135, 0xFF242528, 450, 760),
        layer(faces(near, near_p, 610), 0x4D000000, 0x00000000, 450, 650, clip=True),
        layer(rect(0, 660, W, 260), 0x00FFFFFF, 0x12FFFFFF, 660, 780, role='haze'),  # low mist (runs on under the hills)
        layer(ridge_path(hills), 0xFF18181A, 0xFF111112, 700, 940),
        layer(' '.join(pines), 0xFF0E0E0F, 0xFF0E0E0F, 700, 900),
        layer(ridge_path(ground), 0xFF0B0B0C, 0xFF060606, 880, 1080),
    ]
    return {
        'id': 'mountains', 'label': 'Mountains',
        'sky': [0xFF16181B, 0xFF34363B, 0xFF847E75, 0xFF57534D],
        'sun': [1500, 300], 'sunR': 44,
        'back': back, 'front': front, 'glints': [],
    }


# ---------------------------------------------------------------- dunes

def dune_range(crests, base, top, bottom, shade, y0, y1, shade_alpha):
    """
    Sculpted dunes. [crests] are (x, height, span): a long gentle windward slope rising from the left to a
    sharp crest, then a steep slip face (in shadow) dropping to the right.
    """
    pts = [(-200, base)]
    shadows = []
    for x, h, span in crests:
        cy = base - h
        pts += [(x - span * 0.55, base - h * 0.35), (x - span * 0.12, cy + h * 0.04), (x, cy),
                (x + span * 0.16, base - h * 0.32), (x + span * 0.45, base + 6)]
        # Slip face: from the crest a crisp curve down and right, meeting the dune's foot.
        shadows.append('M%s %s C%s %s %s %s %s %s L%s %s C%s %s %s %s %s %s Z' % (
            f(x), f(cy),
            f(x - span * 0.02), f(cy + h * 0.45), f(x + span * 0.10), f(base - 4), f(x + span * 0.30), f(base + 8),
            f(x + span * 0.45), f(base + 6),
            f(x + span * 0.28), f(base - h * 0.15), f(x + span * 0.10), f(cy + h * 0.12), f(x), f(cy)))
    pts.append((W + 200, base))
    return [layer(smooth_path(pts), top, bottom, y0, y1), layer(' '.join(shadows), shade, shade, y0, y1, shade_alpha, clip=True)]


def dunes():
    back = []
    back += dune_range([(260, 110, 700), (980, 150, 820), (1700, 120, 700)], 540, 0xFF8C7B68, 0xFF766858, 380, 600, 0xFF4A4036, 0.55)
    back += [layer(rect(0, 470, W, 140), 0x00FFE9C8, 0x1CFFE9C8, 470, 610, role='haze')]
    back += dune_range([(560, 140, 900), (1420, 175, 1000)], 600, 0xFF6A5C4E, 0xFF5A4E42, 420, 680, 0xFF362E27, 0.6)
    front = []
    front += dune_range([(120, 130, 800), (930, 155, 900), (1760, 135, 800)], 640, 0xFF473E35, 0xFF3A322B, 470, 780, 0xFF221D19, 0.65)
    front += dune_range([(520, 120, 1100), (1500, 110, 1000)], 860, 0xFF29241F, 0xFF201C18, 720, 960, 0xFF100E0C, 0.7)
    front += dune_range([(260, 70, 1200), (1250, 90, 1300)], 1000, 0xFF14120F, 0xFF0C0B0A, 900, 1080, 0xFF060505, 0.7)
    return {
        'id': 'dunes', 'label': 'Dunes',
        'sky': [0xFF1D1A17, 0xFF4A4038, 0xFFA58E74, 0xFF6E5E4E],
        'sun': [420, 300], 'sunR': 44,
        'back': back, 'front': front, 'glints': [],
    }


# ---------------------------------------------------------------- skyline

def skyline():
    rnd = random.Random(8)

    def city(seed, base, hmin, hmax, wmin, wmax, detail):
        r = random.Random(seed)
        x, parts, tops = -10, [], []
        while x < W + 10:
            w = r.uniform(wmin, wmax)
            h = r.uniform(hmin, hmax) * (1.35 if r.random() < 0.12 else 1.0)
            top = base - h
            parts.append(rect(x, top, w + 1, H - top))
            tops.append((x, top, w))
            if detail and r.random() < 0.5:  # setback crown
                cw = w * r.uniform(0.4, 0.7)
                ch = r.uniform(14, 40)
                parts.append(rect(x + (w - cw) / 2, top - ch, cw, ch + 1))
                if r.random() < 0.5:  # mast
                    parts.append(rect(x + w / 2 - 1.5, top - ch - r.uniform(30, 80), 3, 80))
            x += w + (r.uniform(0, 10) if r.random() < 0.3 else 0)
        return ' '.join(parts), tops

    far, _ = city(1, 520, 60, 170, 30, 70, False)
    mid, _ = city(2, 560, 90, 230, 45, 110, True)
    near, near_tops = city(3, 640, 120, 200, 70, 150, True)   # in front of the clock
    low, low_tops = city(4, 860, 40, 120, 90, 200, False)

    # Lit windows on the near and low blocks: a sparse dot grid, warm and faint.
    windows = []
    for tops, spacing in ((near_tops, 14), (low_tops, 16)):
        for x, top, w in tops:
            for wy in range(int(top) + 18, H - 40, spacing):
                for wx in range(int(x) + 10, int(x + w) - 8, spacing):
                    if rnd.random() < 0.07:
                        windows.append(rect(wx, wy, 3, 4))
    back = [
        layer(far, 0xFF5B5A5D, 0xFF4E4E52, 340, 620),
        layer(rect(0, 440, W, 200), 0x00FFFFFF, 0x12FFFFFF, 440, 640, role='haze'),
        layer(mid, 0xFF3E3F44, 0xFF2F3034, 330, 700),
        layer(rect(0, 520, W, 140), 0x00C8CCD4, 0x22C8CCD4, 520, 660, role='haze'),  # street haze behind the near blocks
    ]
    front = [
        layer(near, 0xFF222327, 0xFF18191C, 420, 900),
        layer(' '.join(windows[: len(windows) // 2]), 0xFFF3E2B8, 0xFFF3E2B8, 400, 1080, 0.75, role='lights'),
        layer(rect(0, 700, W, 180), 0x00C8CCD4, 0x18C8CCD4, 700, 880, role='haze'),  # haze in front of the near blocks
        layer(low, 0xFF111214, 0xFF0A0A0B, 740, 1080),
        layer(' '.join(windows[len(windows) // 2:]), 0xFFF3E2B8, 0xFFF3E2B8, 740, 1080, 0.6, role='lights'),
        layer(rect(0, 930, W, 150), 0xFF0A0A0A, 0xFF050505, 930, 1080),
    ]
    return {
        'id': 'skyline', 'label': 'Skyline',
        'sky': [0xFF121419, 0xFF2C2F38, 0xFF6E6A68, 0xFF3A3A3E],
        'sun': [1480, 280], 'sunR': 44,
        'back': back, 'front': front, 'glints': [],
    }


# ---------------------------------------------------------------- sea

def sea():
    horizon = 470
    head_n = fbm(13, 5, 1.6)
    def headland(x):  # a cliff on the left falling into the sea
        if x > 760:
            return horizon + 2
        t = x / 760
        return horizon - (1 - t ** 1.6) * 120 - head_n(x / W) * 18 * (1 - t)
    island_n = fbm(19, 4, 3.0)
    def island(x):
        c, w = 1180, 260
        if abs(x - c) > w:
            return horizon + 2
        t = (x - c) / w
        return horizon - (1 - t * t) * 26 - island_n(x / W) * 5
    lighthouse = rect(180, 330, 10, 40) + ' ' + rect(177, 324, 16, 8)
    back = [
        layer(ridge_path(island), 0xFF5A5A5C, 0xFF4E4E50, 430, 480),
        layer(ridge_path(headland) + ' ' + lighthouse, 0xFF3C3D40, 0xFF2C2D30, 320, 480),
    ]
    # Water: lighter at the horizon, darker toward us; wave lines closer together near the horizon.
    lines = []
    rnd = random.Random(4)
    y, gap = horizon + 8, 6.0
    while y < 1000:
        x = rnd.uniform(-200, 0)
        while x < W:
            seg = rnd.uniform(60, 260) * (1 + (y - horizon) / 300)
            if rnd.random() < 0.6:
                lines.append(rect(x, y, seg, 1.2 + (y - horizon) / 260))
            x += seg + rnd.uniform(20, 160)
        y += gap
        gap *= 1.11
    # The sun's path on the water: short bars under the sun, wider and sparser toward us.
    glints = []
    sx = 1500
    y, gap = horizon + 10, 5.0
    while y < 860:
        k = (y - horizon) / 400
        for _ in range(2 if k < 0.4 else 1):
            w = rnd.uniform(30, 110) * (1 - k * 0.5)
            jitter = rnd.uniform(-40, 40) * (0.4 + k)
            glints.append([sx + jitter - w / 2, y, w, 2 + k * 3, max(0.12, 0.75 - k)])
        y += gap
        gap *= 1.16
    rocks = peaks_fn([(-60, 260, .5, .55), (300, 150, .6, .5), (620, 60, .4, .4)], 1000, 61, 5, 5)
    front = [
        layer(rect(0, horizon, W, H - horizon), 0xFF4A4D52, 0xFF1A1C1F, horizon, 1000),
        layer(' '.join(lines), 0xFFFFFFFF, 0xFFFFFFFF, horizon, 1000, 0.07, role='haze'),
        layer(ridge_path(rocks), 0xFF0E0E0F, 0xFF080808, 820, 1080),
    ]
    return {
        'id': 'sea', 'label': 'Sea',
        'sky': [0xFF171A1E, 0xFF353A40, 0xFF8A8780, 0xFF60605D],
        'sun': [1500, 330], 'sunR': 44,
        'back': back, 'front': front, 'glints': glints,
    }


# ---------------------------------------------------------------- output

def argb(c):
    a = ((c >> 24) & 255) / 255
    return 'rgba(%d,%d,%d,%.3f)' % ((c >> 16) & 255, (c >> 8) & 255, c & 255, a)


def svg_preview(s, path, clock='14:21', accent=0xFFFF4D2E):
    out = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1920 1080" width="1920" height="1080">', '<defs>']
    sk = s['sky']
    out.append('<linearGradient id="sky" x1="0" y1="0" x2="0" y2="1">' + ''.join(
        '<stop offset="%s" stop-color="%s"/>' % (o, argb(c)) for o, c in zip((0, .38, .62, 1), sk)) + '</linearGradient>')
    out.append('<radialGradient id="halo"><stop offset="0" stop-color="%s" stop-opacity=".28"/><stop offset="1" stop-color="%s" stop-opacity="0"/></radialGradient>' % (argb(accent), argb(accent)))
    for i, l in enumerate(s['back'] + s['front']):
        out.append('<linearGradient id="g%d" gradientUnits="userSpaceOnUse" x1="0" y1="%s" x2="0" y2="%s"><stop offset="0" stop-color="%s"/><stop offset="1" stop-color="%s"/></linearGradient>' % (
            i, l['y0'], l['y1'], argb(l['top']), argb(l['bottom'])))
    out.append('</defs><rect width="1920" height="1080" fill="url(#sky)"/>')
    sx, sy = s['sun']
    out.append('<circle cx="%s" cy="%s" r="%s" fill="url(#halo)"/>' % (sx, sy, s['sunR'] * 5))
    out.append('<circle cx="%s" cy="%s" r="%s" fill="%s"/>' % (sx, sy, s['sunR'], argb(accent)))
    i = 0
    prev = [None]
    def emit(l, i):
        clip = ''
        if l.get('clip') and prev[0]:
            out.append('<clipPath id="c%d"><path d="%s"/></clipPath>' % (i, prev[0]))
            clip = ' clip-path="url(#c%d)"' % i
        out.append('<path d="%s" fill="url(#g%d)" opacity="%s"%s/>' % (l['d'], i, l['alpha'], clip))
        if not l.get('clip'):
            prev[0] = l['d']
    for l in s['back']:
        emit(l, i); i += 1
    out.append('<text x="960" y="470" text-anchor="middle" font-family="Inter, Segoe UI, sans-serif" font-weight="700" font-size="340" letter-spacing="-14" fill="#F2F2F0">%s</text>' % clock)
    for l in s['front']:
        emit(l, i); i += 1
    for x, y, w, h, a in s['glints']:
        out.append('<rect x="%s" y="%s" width="%s" height="%s" rx="%s" fill="%s" opacity="%s"/>' % (f(x), f(y), f(w), f(h), f(h / 2), argb(accent), f(a)))
    out.append('</svg>')
    open(path, 'w', encoding='utf-8').write(''.join(out))


def main():
    scenes = [mountains(), dunes(), skyline(), sea()]
    os.makedirs(OUT, exist_ok=True)
    for s in scenes:
        with open(os.path.join(OUT, s['id'] + '.json'), 'w', encoding='utf-8', newline='\n') as o:
            json.dump(s, o, separators=(',', ':'))
    if '--preview' in sys.argv:
        d = sys.argv[sys.argv.index('--preview') + 1]
        os.makedirs(d, exist_ok=True)
        for s in scenes:
            svg_preview(s, os.path.join(d, s['id'] + '.svg'))
    print('ok', [(s['id'], os.path.getsize(os.path.join(OUT, s['id'] + '.json')) // 1024) for s in scenes])


main()
