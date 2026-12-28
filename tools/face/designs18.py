"""16 faces after the user's photos of 25 Dec (seventh set, second half). python -X utf8 designs18.py <out dir> [name part ...]   (run from tools/face)

Live and replaced values as in designs17.py. The small dials of the three chronographs show running seconds, battery and weekday;
their monogram is the weekday. The phone battery and activity arcs of "Triple Stripe" are the weekday and a plain scale.
"""
from designs17 import *


def blue_crescent():
    y, x = np.mgrid[0:H * 3, 0:W * 3] / 3.0
    im = np.zeros((H * 3, W * 3, 3))
    X, Y = 120, 140
    for q, up, tone in ((112, 0, 1), (104, 7, .62), (99, 10, .42), (94, 13, .24), (90, 15, .10), (86, 17, .03)):
        m = np.clip((q - np.hypot(x - X, y - (Y - up))) * 2, 0, 1)[..., None]
        im = im * (1 - m) + np.array([36, 148, 232]) * tone * m
    m = np.clip((19 - np.hypot(x - X, y - 52)) * 2, 0, 1)[..., None]
    im = im * (1 - m) + (np.array([30, 130, 214]) + (52 - y)[..., None] * 1.6) * m
    calm = (np.abs(x - 120) < 26) & (y > 160) & (y < 201)
    im[calm] = im[int(180 * 3), int(120 * 3)]
    bg, els = Image.fromarray(np.clip(im, 0, 255).astype('uint8')).resize((W, H), Image.LANCZOS), []
    DIMB = (120, 160, 190)
    live(bg, els, WEEKDAY, 120, 171, R(16, 500, 90), DIMB)
    live(bg, els, DAY, 120, 191, R(16, 500, 90), DIMB)

    def dart(length):
        def paint(d, cx, py, k):
            d.polygon([(cx, py - length * k), (cx, py + 14 * k), (cx - 6.5 * k, py - 4 * k)], fill=(72, 176, 246))
            d.polygon([(cx, py - length * k), (cx, py + 14 * k), (cx + 6.5 * k, py - 4 * k)], fill=(26, 112, 190))
        return art_hand(length, 14, paint, 18, (4, 14, 24))
    return bg, els + [hand(HOUR, dart(62)), hand(MINUTE, dart(92)), simple_hand(SECOND, 86, 108, 2.4, (190, 228, 255))]


def night_arc():
    INK = (12, 13, 16)
    c = Canvas(BK)
    c.ellipse((2, 22, 238, 258), INK)
    c.im.paste(Image.new('RGB', c.im.size, INK)); c.d = ImageDraw.Draw(c.im)
    bolt(c, 26, 141, 8, (250, 214, 30)); c.heart(60, 206, 9, (240, 36, 70)); shoe(c, 178, 206, 9, (48, 160, 196))
    txt(c, 143, 45, '/', (18, 700, 90), WHITE)
    bg, els = c.done(), []
    path = [p[:2] for p in edge(480, 8, 48)]
    path = path[240:] + [path[0]]                                 # from six o'clock up the left side to twelve
    cols = [(24, 44, 92), (60, 84, 190), (150, 96, 178), (236, 70, 96)]

    def arc_(c, v):
        n = len(path) - 1
        for i, (x, y) in enumerate(path):
            t = i / n * 3
            col = mix(cols[min(2, int(t))], cols[min(2, int(t)) + 1], t - min(2, int(t))) if v and i / n <= v else (32, 34, 40)
            c.ellipse((x - 4.5, y - 4.5, x + 4.5, y + 4.5), col)
    levels(bg, els, (0, 0, 126, 280), arc_)
    f = R(18, 500, 90)
    live(bg, els, WEEKDAY, 108, 45, f, GREY, RIGHT)
    date(bg, els, 143, 45, R(18, 700, 90), WHITE, 4)
    live(bg, els, HOUR, 120, 98, R(70, 800, 95), WHITE)
    live(bg, els, MINUTE, 120, 160, R(70, 200, 95), WHITE)
    live(bg, els, BATT_PCT, 38, 141, f, WHITE, LEFT)
    live(bg, els, AMPM, 203, 141, f, WHITE)
    live(bg, els, HEART, 60, 230, f, WHITE); live(bg, els, STEPS, 178, 230, f, WHITE)
    return bg, els


def yellow_needle():
    SUN_ = (252, 214, 62)
    bg = ramp((W, H), [(44, 46, 52), (26, 27, 31), (16, 17, 20)])
    els, X, Y = [], 120, 128
    live(bg, els, WEEKDAY, 92, 246, R(17, 500), GREY)
    live(bg, els, DAY, 132, 246, R(17, 500), WHITE)

    def needle(length, w, tail, hub, col):
        def paint(d, cx, py, k):
            d.polygon([(cx - .8 * k, py - length * k), (cx + .8 * k, py - length * k), (cx + w / 2 * k, py), (cx - w / 2 * k, py)], fill=col)
            d.rounded_rectangle((cx - 3.5 * k, py, cx + 3.5 * k, py + tail * k), radius=3 * k, fill=col)
            d.ellipse((cx - hub * k, py - hub * k, cx + hub * k, py + hub * k), fill=col)
        return art_hand(length, tail, paint, 2 * hub + 4, (30, 31, 36))
    return bg, els + [hand(HOUR, needle(58, 5, 12, 6, (206, 206, 208)), X, Y), hand(MINUTE, needle(100, 8, 24, 9, SUN_), X, Y)]


def split_line():
    SOFT = (224, 224, 226)
    c = Canvas(BK)
    c.rect((10, 138.6, 230, 141.4), (150, 150, 152))
    battery(c, 220, 160, 7, SOFT); shoe(c, 220, 121, 8, GREY); c.heart(18, 120, 7, GREY)
    bg, els = c.done(), []
    m = drawn([[[(x * 42, y * 56) for x, y in ln] for ln in g] for g in SKETCH], 52, 66, 42, 56, 6)
    place(bg, els, HOUR, 120, 96, m, SOFT); place(bg, els, MINUTE, 120, 184, m, SOFT)
    f = R(14, 500, 75)
    live(bg, els, HEART, 29, 121, f, GREY, LEFT)
    live(bg, els, STEPS, 209, 121, f, SOFT, RIGHT)
    live(bg, els, WEEKDAY, 10, 160, f, SOFT, LEFT); live(bg, els, DAY, 45, 160, f, SOFT, LEFT)
    live(bg, els, BATT_PCT, 209, 160, f, SOFT, RIGHT)
    return bg, els


SKETCH = [BLOCKS[0], [[(.2, .16), (.62, 0), (.62, 1.05)]], BLOCKS[2], BLOCKS[3], [[(0, -.05), (0, .62), (1, .62)], [(1, -.05), (1, 1.05)]]] + BLOCKS[5:]


def dot_rows():
    """Every row of dots counts two digits: hour, minute, second, day and month."""
    AQUA = (62, 226, 220)
    c = Canvas(BK)
    colon_dots(c, 66, 233, 251, 3, WHITE)
    txt(c, 197, 253, '.', (20, 700, 90), WHITE)
    bg, els = c.done(), []

    def row(on):
        def paint(d, i, k):
            for j in range(9):
                q = 3.2 if j < i else 1.1
                if on == (j < i):
                    d.ellipse(((8 + 11.6 * j - q) * k, (9 - q) * k, (8 + 11.6 * j + q) * k, (9 + q) * k), fill=255)
        return pictures(10, 108, 18, paint)
    lit, off = row(True), row(False)
    for i, show in enumerate((HOUR, MINUTE, SECOND, DAY, MONTH)):
        e = place(bg, els, show, 12, 34 + 32 * i, off, (70, 74, 80), LEFT)
        for im, m in zip(e.glyphs.images, lit):
            im.paste(Image.new('RGB', im.size, AQUA if i < 3 else (40, 140, 176)), (0, 0), m)
    clock(bg, els, 66, 242, R(44, 800, 85), WHITE, 6)
    live(bg, els, WEEKDAY, 228, 230, R(20, 700, 90), WHITE, RIGHT)
    date(bg, els, 197, 253, R(20, 700, 90), WHITE, 3)
    return bg, els


def red_moon():
    RED_, X, Y = (222, 54, 34), 172, 110
    c = Canvas(BK)
    c.ellipse((X - 66, Y - 66, X + 66, Y + 66), RED_)
    c.rect((226, 30, 240, 190), BK)
    c.heart(22, 246, 7, WHITE)
    c.d.text((224 * S, 246 * S), '%', font=R(18 * S, 600), fill=GREY, anchor='rm')
    bg, els = c.done(), []
    live(bg, els, HOUR, 98, Y, R(62, 800, 95), RED_, RIGHT)
    live(bg, els, MINUTE, 169, Y, R(62, 800, 95), BK)
    levels(bg, els, (12, 212, 228, 222), lambda c, v: (c.rect((16, 215.5, 224, 217.5), (74, 74, 76)), c.rect((16, 214.5, 16 + 208 * v, 218.5), RED_) if v else None))
    live(bg, els, HEART, 34, 246, R(18, 700), WHITE, LEFT)
    live(bg, els, SECOND, 120, 246, R(18, 600), RED_)
    live(bg, els, BATT_PCT, 207, 246, R(18, 600), GREY, RIGHT)
    return bg, els


def violet_ring():
    SLATE, TRACK, PURP, SOFT, FOG = (62, 64, 82), (42, 43, 56), (196, 62, 214), (232, 232, 240), (136, 138, 156)
    path = [p[:2] for p in edge(480, 24, 60)]
    c = Canvas(SLATE)
    limb(c, path + path[:1], 9, TRACK)
    for i in range(12):
        x, y = ray(i * 30, 9, 50)
        if i % 3:
            c.ellipse((x - 1.5, y - 1.5, x + 1.5, y + 1.5), FOG)
        else:
            txt(c, x, y, str(i or 12), (13, 500), FOG)
    colon_dots(c, 120, 101, 121, 2.3, SOFT)
    txt(c, 120, 158, 'TODAY', (15, 500), FOG)
    shoe(c, 78, 183, 9, SOFT); flame(c, 78, 212, 9, SOFT)
    bg, els = c.done(), []

    def arc_(c, v):
        level_line(c, path + path[:1], v, 9, PURP, TRACK)
        # badge with the day, on top of the ring
        c.ellipse((8, 150, 44, 186), (176, 178, 208))
    levels(bg, els, (18, 18, 222, 262), arc_)
    bg2 = over(bg, lambda c: c.ellipse((8, 150, 44, 186), (176, 178, 208)))
    bg.paste(bg2)
    live(bg, els, AMPM, 120, 64, R(19, 500), SOFT)
    clock(bg, els, 120, 111, R(62, 200, 90), SOFT, 7)
    f = R(19, 500)
    live(bg, els, STEPS, 94, 184, f, SOFT, LEFT); live(bg, els, KCAL, 94, 213, f, SOFT, LEFT)
    live(bg, els, DAY, 26, 168, R(20, 800), (40, 41, 54))
    return bg, els


def triple_stripe():
    COAL, SOFT, X, Y = (22, 22, 23), (206, 206, 206), 120, 140
    c = Canvas(COAL)

    def scale(c, a0, a1, n, on):
        for i in range(n):
            a = a0 + (a1 - a0) * i / (n - 1)
            c.d.line([(x * S, y * S) for x, y in (ray(a, 7, 46), ray(a, 18, 38))], fill=SOFT if i < on else (72, 72, 73), width=6)
    scale(c, -36, 36, 27, 0)
    x, y = ray(-46, 14, 40); c.ellipse((x - 8, y - 8, x + 8, y + 8), None, outline=SOFT, width=2); walker(c, x, y, 5, SOFT)
    for a in (43, 49, 55):
        x, y = ray(a, 14, 40); c.ellipse((x - 2.4, y - 2.4, x + 2.4, y + 2.4), SOFT)
    battery(c, 104, 263, 8, SOFT)
    c.rect((219, 150, 231, 167), None, r=2, outline=SOFT, width=2)
    c.rect((143, 90, 221, 92), SOFT)
    bg, els = c.done(), []
    # both scales start at their sign, like the photo's
    levels(bg, els, (4, 146, 92, 276), lambda c, v: scale(c, 194, 262, 26, round(26 * v)))
    week_picture(bg, els, (142, 172, 236, 276), lambda c, n, name, spec: scale(c, 107, 165, 21, 3 * n))
    solid = [i.convert('L') for i in strokes(BLOCKS, 65, 92, 47, 76, 13, WHITE, BK, butt=True).images]
    stripe = Image.new('L', (65 * 4, 92 * 4), 0)
    d = ImageDraw.Draw(stripe)
    for i in range(-10, 40):
        q = i * 27
        d.polygon([(q, 0), (q + 17, 0), (q + 17 - 368, 368), (q - 368, 368)][::1], fill=255)
    stripe = stripe.transpose(Image.FLIP_LEFT_RIGHT).resize((65, 92), Image.LANCZOS)
    place(bg, els, HOUR, 21, 156, [ImageChops.multiply(m, stripe) for m in solid], SOFT, LEFT)
    live(bg, els, MINUTE, 184, 116, R(44, 600), SOFT)
    f = R(21, 700, 90)
    live(bg, els, WEEKDAY, 189, 77, f, SOFT, RIGHT, upper=False)
    live(bg, els, DAY, 196, 77, f, SOFT, LEFT)
    return bg, els + [orbit_dot(SECOND, 94, 2.6, WHITE)]


def red_outline(RED_=(250, 6, 6), line=WHITE, closed=False):
    c = Canvas(BK)
    txt(c, 54, 249, '/', (23, 600), WHITE); shoe(c, 142, 249, 10, WHITE)
    bg, els = c.done(), []
    p, gw, gh = 18, 56, 178
    m = drawn(tall_paths(34, gh - p - 2, p, hook=.98), gw, gh, 34, gh - p - 2, p)
    thin = drawn(tall_paths(34, gh - p - 2, p, hook=.98), gw, gh, 34, gh - p - 2, p - 4.4)
    if closed:
        thin = hollow(tall_paths(34, gh - p - 2, p, hook=.98), gw, gh, 34, gh - p - 2, p, 2.2)
    place(bg, els, HOUR, 6, 104, m, RED_, LEFT)
    e = place(bg, els, MINUTE, 122, 104, m, line, LEFT)
    for im, i in zip(e.glyphs.images, thin):
        im.paste(BK, (0, 0, *im.size), i)
    f = R(23, 600)
    live(bg, els, WEEKDAY, 14, 217, f, WHITE, LEFT)
    date(bg, els, 54, 249, f, WHITE, 5)
    live(bg, els, STEPS, 158, 249, f, WHITE, LEFT)
    live(bg, els, SECOND, 158, 217, f, RED_, LEFT)
    return bg, els


def chrono(dial, ink, small, small_ink, accent, sectors=None):
    A, B, C_, r = (62, 142), (178, 142), (120, 204), 29
    c = Canvas(BK)
    c.rect((5, 5, 235, 275), dial, r=42)
    for i in range(60):
        big = i % 5 == 0
        a = i * 6
        c.d.line([(x * S, y * S) for x, y in (ray(a, 9, 40), ray(a, 14, 36))], fill=mix(dial, ink, .55), width=3)
        if big and i not in (0, 30):
            limb(c, [ray(a, 19, 32), ray(a, 30, 26)], 5, ink)
            x, y = ray(a, 12, 38); c.ellipse((x - 2.2, y - 2.2, x + 2.2, y + 2.2), ink)
    for x in (115.5, 124.5):
        c.rect((x - 3, 18, x + 3, 40), ink)
        c.ellipse((x - 2.4, 9, x + 2.4, 14), ink)
    for n, (x, y) in enumerate((A, B, C_)):
        if small != dial:
            c.ellipse((x - r, y - r, x + r, y + r), small)
        if n == 1 and sectors:
            for k, col in enumerate(sectors):
                c.d.pieslice([v * S for v in (x - r, y - r, x + r, y + r)], -90 + 120 * k, 30 + 120 * k, fill=col)
        for i in range(12 if n != 2 else 7):
            a = i * (30 if n != 2 else 360 / 7)
            c.d.line([(p * S, q * S) for p, q in (polar(r - 2, a, x, y), polar(r - 6, a, x, y))], fill=small_ink, width=4)
    for s, x, y in (('60', A[0], A[1] - 14), ('30', A[0], A[1] + 15), ('100', B[0], B[1] - 14), ('50', B[0], B[1] + 15), ('S', C_[0], C_[1] - 14), ('W', C_[0] + 7, C_[1] + 14)):
        txt(c, x, y, s, (10, 600), small_ink)
    c.rect((108, 243, 132, 265), BK, r=2, outline=mix(dial, ink, .5), width=1)
    bg, els = c.done(), []

    def pointer(c, x, y, a):
        limb(c, [(x, y), polar(20, a, x, y)], 1.8, accent); c.ellipse((x - 3, y - 3, x + 3, y + 3), accent)
    levels(bg, els, (B[0] - 24, B[1] - 24, B[0] + 25, B[1] + 25), lambda c, v: pointer(c, *B, 360 * v if v < 1 else 0))
    week_picture(bg, els, (C_[0] - 24, C_[1] - 24, C_[0] + 25, C_[1] + 25), lambda c, n, name, spec: pointer(c, *C_, (n - 1) * 360 / 7))
    live(bg, els, WEEKDAY, 120, 72, R(19, 700), ink)
    live(bg, els, DAY, 120, 254, R(15, 700), WHITE)
    line = BK if sum(dial) > 380 else WHITE

    def baton(length):
        def paint(d, cx, py, k):
            for g, col in ((1.2, mix(dial, BK, .7) if line == WHITE else BK), (0, WHITE)):
                d.rounded_rectangle((cx - (3.2 + g) * k, py - (length + g - 1.2) * k, cx + (3.2 + g) * k, py - (20 - g) * k), radius=(3.2 + g) * k, fill=col)
                d.rectangle((cx - (1.4 + g) * k, py - 21 * k, cx + (1.4 + g) * k, py), fill=col)
            if line == BK:
                d.rounded_rectangle((cx - 1.4 * k, py - (length - 4) * k, cx + 1.4 * k, py - 24 * k), radius=1.4 * k, fill=(30, 30, 30))
        return art_hand(length, 3, paint, 14, dial)

    def sec(d, cx, py, k):
        d.rectangle((cx - .8 * k, py - 106 * k, cx + .8 * k, py + 18 * k), fill=accent)
        d.ellipse((cx - 5 * k, py - 5 * k, cx + 5 * k, py + 5 * k), fill=accent)

    def tiny(d, cx, py, k):
        d.rectangle((cx - .9 * k, py - 21 * k, cx + .9 * k, py), fill=accent)
        d.ellipse((cx - 3 * k, py - 3 * k, cx + 3 * k, py + 3 * k), fill=accent)
    return bg, els + [hand(HOUR, baton(58)), hand(MINUTE, baton(96)), hand(SECOND, art_hand(21, 4, tiny, 10, small), *A), hand(SECOND, art_hand(106, 19, sec, 14, dial))]


def sprinter(c, x, y, s, col):
    """Runner at full speed, leaning to the right."""
    c.ellipse((x + .42 * s, y - 1.12 * s, x + .86 * s, y - .68 * s), col)
    limb(c, [(x + .3 * s, y - .5 * s), (x - .16 * s, y + .12 * s)], .34 * s, col)
    limb(c, [(x - .1 * s, y + .12 * s), (x + .42 * s, y + .22 * s), (x + .2 * s, y + .74 * s)], .2 * s, col)
    limb(c, [(x - .2 * s, y + .14 * s), (x - .56 * s, y + .56 * s), (x - 1.1 * s, y + .92 * s)], .2 * s, col)
    limb(c, [(x + .28 * s, y - .48 * s), (x + .5 * s, y - .06 * s), (x + .96 * s, y - .24 * s)], .15 * s, col)
    limb(c, [(x + .2 * s, y - .54 * s), (x - .34 * s, y - .62 * s), (x - .56 * s, y - .22 * s)], .15 * s, col)


def go(paper, ink, low, lined):
    c = Canvas(paper)
    txt(c, 203, 112, 'GO!', (23, 800), ink)
    sprinter(c, 202, 154, 21, low)
    bg, els = c.done(), []
    place(bg, els, HOUR, 6, 70, pen(82, 130, 50, 98, (33, 25, 17, 9) if lined else 29, butt=not lined), ink, LEFT)
    place(bg, els, MINUTE, 6, 207, pen(82, 134, 47, 99, (33, 22, 11)), low, LEFT)
    return bg, els


def petal(two, col):
    """The large soft 3 (two=False) or 2 made of petals, with hands."""
    k = 4
    m = Image.new('L', (W * k, H * k), 0)
    d = ImageDraw.Draw(m)

    def oval(x, y, rx, ry, turn, fill):
        p = [(math.cos(i / 60 * math.pi) * rx, math.sin(i / 60 * math.pi) * ry) for i in range(120)]
        q = math.radians(turn)
        d.polygon([((x + a * math.cos(q) - b * math.sin(q)) * k, (y + a * math.sin(q) + b * math.cos(q)) * k) for a, b in p], fill=fill)

    def blade(pts, fill):
        d.polygon([(x * k, y * k) for x, y in soften(pts, 3, 200)], fill=fill)

    def quad(p0, p1, p2, n=30):
        return [((1 - t) ** 2 * p0[0] + 2 * t * (1 - t) * p1[0] + t * t * p2[0], (1 - t) ** 2 * p0[1] + 2 * t * (1 - t) * p1[1] + t * t * p2[1]) for t in (i / n for i in range(n + 1))]

    def curve(*parts, fill=0):
        d.polygon([(x * k, y * k) for part in parts for x, y in quad(*part)], fill=fill)
    if not two:
        oval(120, 78, 104, 66, 0, 255); oval(120, 202, 104, 68, 0, 255)
        curve(((150, 120), (196, 128), (200, 140)), ((200, 140), (196, 152), (150, 162)), ((150, 162), (110, 140), (150, 120)), fill=255)
        # the black wave from the left: one tip runs up, the other down
        curve(((8, 118), (60, 156), (126, 98)), ((126, 98), (102, 122), (104, 142)), ((104, 142), (108, 184), (168, 182)), ((168, 182), (116, 202), (84, 160)), ((84, 160), (50, 148), (8, 168)))
    else:
        oval(120, 80, 104, 68, 0, 255)
        curve(((16, 262), (30, 120), (190, 128)), ((190, 128), (226, 130), (224, 84)), ((224, 84), (240, 180), (150, 172)), ((150, 172), (70, 176), (16, 262)), fill=255)
        curve(((16, 262), (60, 160), (130, 168)), ((130, 168), (210, 176), (226, 262)), ((226, 262), (120, 292), (16, 262)), fill=255)
        curve(((4, 112), (52, 142), (92, 112)), ((92, 112), (118, 92), (108, 46)), ((108, 46), (128, 74), (138, 110)), ((138, 110), (190, 116), (212, 62)), ((212, 62), (204, 128), (138, 126)), ((138, 126), (70, 128), (24, 200)), ((24, 200), (0, 160), (4, 112)))
        curve(((66, 204), (84, 140), (196, 160)), ((196, 160), (104, 158), (66, 204)))
    bg = Image.new('RGB', (W, H), BK)
    bg.paste(Image.new('RGB', (W, H), col), (0, 0), m.resize((W, H), Image.LANCZOS))
    X, Y, RED_ = 120, 140, (226, 34, 30)

    def sec(d, cx, py, k):
        d.rectangle((cx - .8 * k, py - 106 * k, cx + .8 * k, py + 16 * k), fill=RED_)
        d.ellipse((cx - 5.5 * k, py - 5.5 * k, cx + 5.5 * k, py + 5.5 * k), fill=RED_)
    edge_ = mix(col, BK, .35)

    def bar(length):
        def paint(d, cx, py, k):
            for g, c_ in ((1, edge_), (0, WHITE)):
                d.rounded_rectangle((cx - (4 + g) * k, py - (length + g - 1) * k, cx + (4 + g) * k, py + 4 * k), radius=(4 + g) * k, fill=c_)
        return art_hand(length, 5, paint, 14, col)
    return bg, [hand(HOUR, bar(60), X, Y), hand(MINUTE, bar(94), X, Y), hand(SECOND, art_hand(106, 17, sec, 16, col), X, Y)]


SNOW, JET, STEEL_ = (240, 242, 242), (8, 8, 9), (52, 50, 45)
FACES18 = [('Blue Crescent', blue_crescent, (), dict(hour=10, minute=10, second=30, day=28, weekday=3)),
           ('Night Arc', night_arc, (), dict(hour=20, minute=52, weekday=3, day=1, month=4, heart=98, steps=32446, batt=100)),
           ('Yellow Needle', yellow_needle, (), dict(hour=2, minute=7, weekday=6, day=21)),
           ('Split Line', split_line, (), dict(hour=4, minute=25, weekday=6, day=21, batt=100)),
           ('Dot Rows', dot_rows, (), dict(hour=17, minute=57, weekday=5, day=31, month=8)),
           ('Red Moon', red_moon, (), dict(hour=10, minute=23, heart=100, batt=100)),
           ('Violet Ring', violet_ring, (), dict(hour=7, minute=32, ampm=1, day=2, batt=60)),
           ('Triple Stripe', triple_stripe, (), dict(hour=22, minute=58, weekday=3, day=1, batt=50, second=20)),
           ('Red Outline', red_outline, (), dict(hour=2, minute=36, weekday=2, day=20, month=2)),
           ('Subdial Snow', chrono, (SNOW, (16, 16, 18), (30, 30, 34), WHITE, (228, 24, 30)), dict(hour=10, minute=8, second=30, day=28)),
           ('Subdial Jet', chrono, (JET, (238, 238, 240), JET, WHITE, (232, 24, 30), ((112, 114, 118), (14, 92, 56), (18, 44, 110))), dict(hour=10, minute=8, second=30, day=28)),
           ('Subdial Steel', chrono, (STEEL_, (240, 240, 238), STEEL_, WHITE, (244, 92, 30)), dict(hour=10, minute=8, second=30, day=28)),
           ('Go Green', go, (BK, WHITE, (24, 196, 108), True), dict(hour=10, minute=8)),
           ('Go Orange', go, ((255, 164, 78), (12, 10, 8), (12, 10, 8), False), dict(hour=10, minute=8)),
           ('Petal Rose', petal, (False, (228, 178, 166)), dict(hour=3, minute=9, second=30)),
           ('Petal Silver', petal, (True, (208, 208, 210)), dict(hour=2, minute=25, second=30))]

if __name__ == '__main__':
    main(FACES18, sys.argv[1], sys.argv[2:])