"""5 faces after the user's photos of 25 Dec (fourth set). python -X utf8 designs14.py <out dir> [name part ...]   (run from tools/face)

Volt Dial, Volt Run, Volt Trio, Volt Pill, Volt Tall: laid out again for 240 x 280, colours and places from the photos.
Every number is live. What the watch has no value for is replaced in the same place:
  UV index -> weekday (the arc fills through the week) and day; compass -> heart rate; rain -> battery; rings and music -> kcal, steps;
  weather -> kcal; humidity -> heart rate; the slogan -> kcal. The maker's logo is a plain stroke.
Arcs next to steps and heart rate are full: no element is known that draws a level for them.
The dial's photo shows no hands, so they are ours. volt_numerals.png holds the shapes of its four numerals.
"""
import os, sys
from designs12 import *
from designs5 import arc_text
from designs8 import tick_stroke
from designs10 import BLOCKS, rounded

VOLT, LIME = (240, 255, 0), (206, 250, 20)
HEAVY = 'seguibl.ttf'


# ---------------------------------------------------------------- numerals

def slanted(gw, gh, zero_w, slope, bold=0, line=0):
    """Heavy leaning digits as masks. With line also the masks of what lies inside an outline that wide."""
    k, f = 4, F(HEAVY, 400)
    zb = f.getbbox('0', stroke_width=bold)
    sx, sy = zero_w * k / (zb[2] - zb[0]), gh * k / (zb[3] - zb[1])
    outer, inner = [], []
    for ch in DIGITS:
        b = f.getbbox(ch, stroke_width=bold)
        big = Image.new('L', (b[2] - b[0], zb[3] - zb[1]), 0)
        ImageDraw.Draw(big).text((-b[0], -zb[1]), ch, font=f, fill=255, stroke_width=bold)
        im = big.resize((round(big.width * sx) if ch == '1' else round(zero_w * k), gh * k), Image.LANCZOS)
        m = Image.new('L', (gw * k, gh * k), 0)
        m.paste(im, ((gw * k - im.width) // 2, 0))
        m = m.transform(m.size, Image.AFFINE, (1, slope, -slope * gh * k / 2, 0, 1, 0), Image.BICUBIC)
        outer.append(m.resize((gw, gh), Image.LANCZOS))
        if line:
            pad = Image.new('L', (m.width + 40, m.height + 40), 0)
            pad.paste(m, (20, 20))
            pad = pad.filter(ImageFilter.MinFilter(2 * round(line * k) + 1)).crop((20, 20, 20 + m.width, 20 + m.height))
            inner.append(pad.resize((gw, gh), Image.LANCZOS))
    return (outer, inner) if line else outer


def ital(chars, fnt, slope=.2):
    """Small leaning characters as masks, all in one cell."""
    k = 4
    big = fnt.font_variant(size=int(fnt.size * k))
    try:
        big.set_variation_by_axes([800, 78, 0])
    except OSError:
        pass
    ms = [i.convert('L') for i in text_glyphs(chars, big, WHITE, BK, pad=(k // 2, 0)).images]
    w, h = ms[0].size
    lean = round(slope * h)
    cell = (math.ceil((w + lean * .3) / k), math.ceil(h / k))
    out = []
    for m in ms:
        c = Image.new('L', (cell[0] * k, cell[1] * k), 0)
        c.paste(m, ((c.width - w) // 2, (c.height - h) // 2))
        out.append(c.transform(c.size, Image.AFFINE, (1, slope, -slope * c.height / 2, 0, 1, 0), Image.BICUBIC).resize(cell, Image.LANCZOS))
    return out


def word(bg, s, x, y, fnt, col, align=CENTER, slope=.2):
    """Fixed leaning word on the background."""
    m = ital([s], fnt, slope)[0]
    bg.paste(Image.new('RGB', m.size, col), (round(x - (0, m.width / 2, m.width)[align]), y - m.height // 2), m)


def week_masks(size, slope=.2):
    en = ital(WEEK_EN, R(size, 800, 78), slope)
    cn = masks_of(WEEK_CN, F('msyhbd.ttc', size - 1))
    return even(cn + en)


def drawn(paths, gw, gh, w, h, pen_w):
    """Digits from centre lines in a w x h box, open ends cut flat."""
    k, out = 6, []
    ox, oy = (gw - w) / 2, (gh - h) / 2
    for lines in paths:
        m = Image.new('L', (gw * k, gh * k), 0)
        d = ImageDraw.Draw(m)
        for ln in lines:
            pts = [((ox + x) * k, (oy + y) * k) for x, y in ln]
            d.line(pts, fill=255, width=round(pen_w * k))
            q = pen_w * k / 2
            for x, y in pts if ln[0] == ln[-1] else pts[1:-1]:
                d.ellipse((x - q, y - q, x + q, y + q), fill=255)
        out.append(m.resize((gw, gh), Image.LANCZOS))
    return out


def hollow(paths, gw, gh, w, h, pen_w, line):
    """What lies inside an outline that wide, for the same digits as drawn(): closed at the open ends too."""
    k, out = 6, []
    for m in drawn([[[(x * k, y * k) for x, y in ln] for ln in g] for g in paths], gw * k, gh * k, w * k, h * k, pen_w * k):
        pad = Image.new('L', (m.width + 40, m.height + 40), 0)
        pad.paste(m, (20, 20))
        pad = pad.filter(ImageFilter.MinFilter(2 * round(line * k) + 1)).crop((20, 20, 20 + m.width, 20 + m.height))
        out.append(pad.resize((gw, gh), Image.LANCZOS))
    return out


def tall_paths(w, h, p, hook=.68):
    """Narrow digits with round heads, after the photo's 0, 2, 8 and 9. hook: where the foot of the 2 ends."""
    r, e = w / 2, p / 2

    def top(y=0):
        return arc(r, y + r, r, r, -90, 90)

    def bot(y=h):
        return arc(r, y - r, r, r, 90, 270)

    def ring(y0, y1):
        return top(y0) + bot(y1) + [(0, y0 + r)]
    nine = [ring(0, h * .56), [(w, r), (w, h - r)] + bot() + [(0, h * .64)]]
    slant = [(w, h * .30), (w * .97, h * .38), (w * .06, h * .60), (0, h * .68)]
    return [[ring(0, h)],
            [[(w * .2, w * .8), (w, w * .1), (w, h + e)]],
            [[(0, h * .31)] + top() + soften_open(slant) + [(0, h), (w, h), (w, h * hook)]],
            [[(0, h * .31)] + top() + arc(r, h * .5 - r, r, r, 90, 185), arc(r, h * .5 + r, r, r, -5, 90) + bot() + [(0, h * .69)]],
            [[(0, -e), (0, h * .64), (w + e, h * .64)], [(w, -e), (w, h + e)]],
            [[(w + e, 0), (0, 0), (0, h * .38 + r)], top(h * .38) + bot() + [(0, h * .69)]],
            [[[(w - x, h - y) for x, y in ln] for ln in nine][0], [(w - x, h - y) for x, y in nine[1]]],
            [[(-e, 0), (w, 0), (w, h * .16), (w * .3, h + e)]],
            [ring(0, h * .5), ring(h * .5, h)],
            nine]


def soften_open(pts, times=3):
    for _ in range(times):
        out = [pts[0]]
        for a, b in zip(pts, pts[1:]):
            out += [(a[0] * .75 + b[0] * .25, a[1] * .75 + b[1] * .25), (a[0] * .25 + b[0] * .75, a[1] * .25 + b[1] * .75)]
        pts = out + [pts[-1]]
    return pts


# ---------------------------------------------------------------- parts

def bolt(c, x, y, s, col):
    c.poly([(x + a * s, y + b * s) for a, b in ((.25, -1), (-.6, .15), (-.05, .15), (-.25, 1), (.6, -.2), (.05, -.2))], col)


def feet(c, x, y, s, col):
    for dx, dy in ((-.5, .22), (.5, -.22)):
        c.ellipse((x + (dx - .36) * s, y + (dy - .75) * s, x + (dx + .36) * s, y + (dy + .3) * s), col)
        c.ellipse((x + (dx - .27) * s, y + (dy + .42) * s, x + (dx + .27) * s, y + (dy + .9) * s), col)


def plus(c, x, y, s, col):
    c.rect((x - s, y - .4, x + s, y + .4), col); c.rect((x - .4, y - s, x + .4, y + s), col)


def level_line(c, path, v, w, on, off):
    limb(c, path, w, off)
    if v > 0:
        limb(c, path[:max(2, round((len(path) - 1) * v) + 1)], w, on)


def ring_part(r, a0, a1, cx=CX, cy=CY):
    n = max(2, int(abs(a1 - a0) * 1.5))
    return [polar(r, a0 + (a1 - a0) * i / n, cx, cy) for i in range(n + 1)]


def corner(right, bottom, inset, r, x, y):
    """Line round one corner of the screen, from x on the short side to y on the long side, in even steps."""
    pts = [(x, inset)] + arc(W - inset - r, inset + r, r, r, 0, 90) + [(W - inset, y)]
    out = [pts[0]]
    for a, b in zip(pts, pts[1:]):
        n = max(1, round(math.dist(a, b)))
        out += [(a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n) for i in range(1, n + 1)]
    return [(p if right else W - p, H - q if bottom else q) for p, q in out]


def week_picture(bg, els, box, paint):
    """The weekday as a picture: paint(canvas, days so far 1..7 from Sunday, name, font of the name)."""
    ims = []
    for names, spec in ((WEEK_CN, 'msyhbd.ttc'), (WEEK_EN, None)):
        for i, n in enumerate(names):
            c = Canvas(BK)
            c.im = bg.resize(c.im.size, Image.NEAREST); c.d = ImageDraw.Draw(c.im)
            paint(c, i + 1, n, spec)
            ims.append(c.done().crop(box))
    els.append(by_value(WEEKDAY, box[0], box[1], Glyphs(ims)))


# ================================================================ photo 1: the yellow dial

def dial():
    RIM, ORANGE_ = 102, (255, 96, 48)
    q = 240 / 900                                         # the photo's screen is 900 px wide, its middle is at 480, 556
    c = Canvas(BK)
    for i in range(60 * 2):
        a = i * 3
        if abs((a + 180) % 360 - 180) < 21:               # room for the heart rate
            continue
        big = i % 10 == 0
        c.d.line([(x * S, y * S) for x, y in (polar(RIM, a), polar(RIM - 7.5, a))], fill=(238, 238, 238) if big else (92, 92, 80), width=5 if big else 2)
    c.ellipse((CX - 87, CY - 87, CX + 87, CY + 87), VOLT)
    m = Image.open(os.path.join(HERE, 'volt_numerals.png')).convert('L')     # cut out at 255, 255
    m = m.resize((round(m.width * q * S), round(m.height * q * S)), Image.LANCZOS)
    c.im.paste(Image.new('RGB', m.size, (4, 4, 0)), (round((CX + (255 - 480) * q) * S), round((CY + (255 - 556) * q) * S)), m)
    c.d = ImageDraw.Draw(c.im)
    tick_stroke(c, 157, 197, 25, (255, 24, 20))
    arc_text(c, 'KCAL', 'seguisb.ttf', 11, VOLT, 113, 229, track=1)
    arc_text(c, 'STEPS', 'seguisb.ttf', 11, VOLT, 113, 131, track=1)
    for r in (10.5, 7, 3.5):
        c.arc(39, 248, r, 0, 360, (238, 238, 238), 2)
    shoe(c, 201, 247, 11, (238, 238, 238))
    battery(c, 201, 31, 9.5, (238, 238, 238))
    c.d.text((156 * S, 29 * S), '%', font=R(12 * S, 700), fill=VOLT, anchor='lm')
    c.d.text((118 * S, 44.5 * S), 'BPM', font=R(14 * S, 700), fill=WHITE, anchor='lm')
    bg, els = c.done(), []
    path = ring_part(113, -45, -10)

    def week_arc(c, n, name, spec):
        limb(c, path, 8, VOLT)
        x, y = path[round((len(path) - 1) * (n - 1) / 6)]
        c.ellipse((x - 6.4, y - 6.4, x + 6.4, y + 6.4), BK); c.ellipse((x - 4, y - 4, x + 4, y + 4), WHITE)
        arc_text(c, name, spec or 'seguisb.ttf', 11, VOLT, 113, -61, track=.6)
    week_picture(bg, els, (4, 20, 108, 102), week_arc)
    right = ring_part(113, 26, 58)
    levels(bg, els, (162, 32, 224, 88), lambda c, v: level_line(c, right, v, 8, VOLT, (70, 74, 0)))
    live(bg, els, DAY, 41, 29, R(20, 700), WHITE)
    live(bg, els, BATT_PCT, 155, 29, R(12, 700), VOLT, RIGHT)
    live(bg, els, HEART, 115, 45, R(14, 700), WHITE, RIGHT)
    live(bg, els, KCAL, 56, 255, R(14, 700), VOLT, LEFT)
    live(bg, els, STEPS, 184, 255, R(14, 700), VOLT, RIGHT)

    def bar(length, w):
        def paint(d, cx, py, k):
            for g, col in ((2, (12, 12, 6)), (0, WHITE)):
                d.rectangle((cx - (1.8 + g * .6) * k, py - 16 * k, cx + (1.8 + g * .6) * k, py), fill=col)
                d.rounded_rectangle((cx - (w / 2 + g) * k, py - (length + g - 1.6) * k, cx + (w / 2 + g) * k, py - (13 - g) * k), radius=(w / 2 + g) * k, fill=col)
            for r, col in ((6, (12, 12, 6)), (4.4, WHITE), (1.6, (12, 12, 6))):
                d.ellipse((cx - r * k, py - r * k, cx + r * k, py + r * k), fill=col)
        return art_hand(length, 7, paint, 16, VOLT)

    def mark(d, cx, py, k):
        d.rectangle((cx - 1.3 * k, py - RIM * k, cx + 1.3 * k, py - 91 * k), fill=ORANGE_)
    return bg, els + [hand(HOUR, bar(54, 7)), hand(MINUTE, bar(82, 7)), hand(SECOND, art_hand(RIM, 2, mark, 8, BK))]


# ================================================================ photo 2: solid hour, outlined minutes

def run():
    OLIVE, DIM = (48, 50, 0), (118, 124, 0)
    c = Canvas(BK)
    for x, y, nx, ny in edge(132, 14, 36):
        c.d.line([(x * S, y * S), ((x + nx * 8) * S, (y + ny * 8) * S)], fill=(104, 110, 0), width=3)
    limb(c, corner(True, True, 6, 40, 122, 142), 7, VOLT)
    tick_stroke(c, 109, 38, 42, VOLT); plus(c, 132, 41, 3.4, VOLT)
    f = R(14 * S, 600, 80)
    bolt(c, 37, 41, 6.5, WHITE)
    c.d.text((66 * S, 41 * S), '%', font=f, fill=WHITE, anchor='lm')
    c.heart(36, 240, 5.5, VOLT)
    c.d.text((67 * S, 241 * S), 'bpm', font=f, fill=WHITE, anchor='lm')
    feet(c, 134, 241, 5.5, WHITE)
    c.d.text((183 * S, 241 * S), 'stp', font=f, fill=WHITE, anchor='lm')
    c.d.text((189 * S, 41 * S), '/', font=f, fill=WHITE, anchor='mm')
    bg, els = c.done(), []
    word(bg, 'KCAL', 41, 107, R(12, 800, 78), VOLT)
    path = corner(False, False, 6, 40, 122, 138)[::-1]
    levels(bg, els, (0, 0, 124, 146), lambda c, v: level_line(c, path, v, 7, VOLT, DIM))
    place(bg, els, HOUR, 57, 95, slanted(62, 86, 53, .13, 5), VOLT, LEFT)
    outer, inner = slanted(62, 86, 53, .13, 5, line=1.7)
    e = place(bg, els, MINUTE, 57, 185, outer, VOLT, LEFT)
    for im, m in zip(e.glyphs.images, inner):
        im.paste(Image.new('RGB', im.size, OLIVE), (0, 0), m)
    place(bg, els, SECOND, 197, 125, ital(DIGITS, R(20, 800, 78)), VOLT)
    place(bg, els, AMPM, 196, 149, ital(['AM', 'PM'], R(17, 800, 78)), VOLT)
    f = R(14, 600, 80)
    live(bg, els, BATT_PCT, 65, 41, f, WHITE, RIGHT)
    place(bg, els, KCAL, 41, 91, ital(DATA_CHARS, R(11, 800, 78), .12), WHITE)
    live(bg, els, HEART, 66, 241, f, WHITE, RIGHT)
    live(bg, els, STEPS, 182, 241, f, WHITE, RIGHT)
    live(bg, els, WEEKDAY, 169, 41, f, WHITE, RIGHT)
    live(bg, els, DAY, 186, 41, f, WHITE, RIGHT)
    live(bg, els, MONTH, 192, 41, f, WHITE, LEFT)
    return bg, els


# ================================================================ photo 3: three gauges

def trio():
    DARK = (52, 54, 6)
    A, B, C = (41, 72), (36, 142), (41, 212)
    c = Canvas(BK)
    tick_stroke(c, 136, 28, 46, VOLT); plus(c, 162, 31, 4, VOLT)
    gap = ring_part(28, -145, 145, *A)
    limb(c, gap, 4, VOLT)
    feet(c, A[0], A[1] + 27, 6, VOLT)
    bolt(c, C[0], C[1] + 28, 8, VOLT)
    # heart outline, open on the right where BPM stands
    pts = []
    for i in range(361):
        t = math.radians(i)
        pts.append((B[0] + 1.62 * 16 * math.sin(t) ** 3, B[1] - 2 - 1.62 * (13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t))))
    limb(c, pts[143:], 4, VOLT); limb(c, pts[:92], 4, VOLT)
    flame(c, 218, 91, 9, VOLT)
    bg, els = c.done(), []
    word(bg, 'BPM', 64, 152, R(12, 800, 78), VOLT)
    word(bg, '%', 59, 212, R(9, 800, 78), WHITE)
    word(bg, '-', 163, 254, R(17, 800, 78), WHITE)
    big = slanted(62, 92, 53, .13, 5)
    place(bg, els, HOUR, 78, 91, big, VOLT, LEFT)
    place(bg, els, MINUTE, 78, 187, big, VOLT, LEFT)
    turn = ring_part(28, -145, 145, *C)
    levels(bg, els, (10, 180, 72, 238), lambda c, v: level_line(c, turn, v, 4, VOLT, DARK))
    small = ital(DATA_CHARS, R(14, 800, 78), .12)
    place(bg, els, STEPS, A[0], A[1], ital(DATA_CHARS, R(12, 800, 78), .12), WHITE)
    place(bg, els, HEART, B[0], B[1], small, WHITE)
    place(bg, els, BATT_PCT, 54, C[1], small, WHITE, RIGHT)
    place(bg, els, KCAL, 218, 111, ital(DATA_CHARS, R(11, 800, 78), .12), WHITE)
    place(bg, els, SECOND, 219, 151, ital(DIGITS, R(17, 800, 78), .12), WHITE)
    live(bg, els, AMPM, 219, 170, R(13, 300, 90), VOLT)
    place(bg, els, WEEKDAY, 111, 254, week_masks(18), VOLT)
    d = ital(DIGITS, R(17, 800, 78), .12)
    place(bg, els, DAY, 158, 254, d, WHITE, RIGHT)
    place(bg, els, MONTH, 168, 254, d, WHITE, LEFT)
    return bg, els


# ================================================================ photo 4: wide round digits, four arcs

def pill():
    SOFT, INSET, R_ = (236, 236, 236), 11, 44
    c = Canvas(BK)
    limb(c, corner(False, False, INSET, R_, 156, 110), 9, SOFT)
    limb(c, corner(True, True, INSET, R_, 170, 134), 9, LIME)
    c.heart(12, 128, 7, SOFT)
    shoe(c, 226, 130, 8, LIME)
    battery(c, 107, 267, 7, LIME)
    c.ellipse((121, 2, 141, 22), (70, 70, 70)); c.ellipse((122.5, 3.5, 139.5, 20.5), SOFT)
    c.d.text((24 * S, 172 * S), '%', font=R(11 * S, 500), fill=LIME, anchor='lm')
    bg, els = c.done(), []

    # W x H of the pen's middle line; the photo's 1 has a flag and a foot, its 8 two small slits
    w, h, p = 61, 55, 22
    def u(lines):
        return [[(x * w, y * h) for x, y in ln] for ln in lines]
    e = p / 2 / w
    v = p / 2 / h

    def lp(y0, y1, x0=0., x1=1., r=.36):
        ry = min(r * w / h, (y1 - y0) / 2)
        return (arc(x1 - r, y0 + ry, r, ry, 0, 90) + arc(x1 - r, y1 - ry, r, ry, 90, 180) + arc(x0 + r, y1 - ry, r, ry, 180, 270)
                + arc(x0 + r, y0 + ry, r, ry, 270, 360) + [(x1 - r, y0)])
    rr = .26
    nine = [lp(0, .52), [(1, .26), (1, 1 - rr)] + arc(1 - rr, 1 - rr, rr, rr, 90, 180) + [(-e * .4, 1)]]
    shapes = [[lp(0, 1)],
              [[(.02, 0), (.30, 0)] + arc(.30, .3, .25, .3, 0, 90) + [(.55, 1)], [(.04, 1), (1.04, 1)]],
              [[(-e * .4, 0), (1 - rr, 0)] + arc(1 - rr, .25, rr, .25, 0, 180) + [(rr, .5)] + arc(rr, .75, rr, .25, 360, 270) + [(0, 1), (1 + e, 1)]],
              [[(-e * .4, 0), (1 - rr, 0)] + arc(1 - rr, .25, rr, .25, 0, 180) + [(.25, .5)], [(.25, .5), (1 - rr, .5)] + arc(1 - rr, .75, rr, .25, 0, 180) + [(-e * .4, 1)]],
              [[(0, -v), (0, .56), (1 + e, .56)], [(.82, -v), (.82, 1 + v)]],
              [[(1 + e * .6, 0), (0, 0), (0, .5), (1 - rr, .5)] + arc(1 - rr, .75, rr, .25, 0, 180) + [(-e * .4, 1)]],
              [[(1 - x, 1 - y) for x, y in ln] for ln in nine],
              [[(-e, 0), (1, 0), (.36, 1 + v)]],
              [lp(0, .5, .07, .93, .3), lp(.5, 1)],
              nine]
    path = corner(True, False, INSET, R_, 153, 86)

    def week_arc(c, n, name, spec):
        level_line(c, path, n / 7, 9, SOFT, (44, 44, 44))
        c.d.text((235 * S, 104 * S), name, font=F(spec, 12 * S) if spec else R(12 * S, 500), fill=SOFT, anchor='rm')
    week_picture(bg, els, (147, 5, 237, 114), week_arc)
    low = corner(False, True, INSET, R_, 146, 94)
    levels(bg, els, (5, 181, 100, 275), lambda c, v: level_line(c, low, v, 9, LIME, (44, 50, 6)))
    # after the arcs, whose pictures reach under the digits
    m = drawn([u(s) for s in shapes], 86, 78, w, h, p)
    place(bg, els, HOUR, 34, 100, m, SOFT, LEFT)
    place(bg, els, MINUTE, 34, 180, m, LIME, LEFT)
    live(bg, els, DAY, 131, 12, R(11, 700, 85), (10, 10, 10))
    live(bg, els, HEART, 92, 12, R(13, 500), SOFT, LEFT)
    live(bg, els, BATT_PCT, 23, 172, R(11, 500, 90), LIME, RIGHT)
    live(bg, els, STEPS, 160, 268, R(13, 500, 90), LIME, RIGHT)
    return bg, els


# ================================================================ photo 5: the tall hour

SILVER = (166, 162, 165)


def upright_week(els, x, y, col=(128, 130, 126)):
    """The weekday stands upright in a cut of a tall digit's right stem."""
    ims = []
    for names, f in ((WEEK_CN, F('msyhbd.ttc', 13 * 4)), (WEEK_EN, R(15 * 4, 700, 95))):
        for n in names:
            m = Image.new('L', (44 * 4, 17 * 4), 0)
            ImageDraw.Draw(m).text((22 * 4, 8.5 * 4), n, font=f, fill=255, anchor='mm')
            m = m.rotate(90, expand=True).resize((17, 44), Image.LANCZOS)
            im = Image.new('RGB', (17, 44), BK)
            im.paste(Image.new('RGB', im.size, col), (0, 0), m)
            ims.append(im)
    els.append(by_value(WEEKDAY, x, y, Glyphs(ims)))


def foot_sign(c):
    c.d.text((131 * S, 268 * S), '%', font=R(10 * S, 500), fill=SILVER, anchor='lm')


def battery_foot(bg, els):
    """Small battery and its value in the middle of the bottom edge (foot_sign draws the % before)."""
    def cell(c, v):
        c.rect((92, 263.5, 105, 272.5), None, r=2, outline=(130, 130, 130), width=1)
        c.rect((106, 266, 107.3, 270), (130, 130, 130))
        if v:
            c.rect((94, 265.5, 94 + 9 * v, 270.5), SILVER)
    levels(bg, els, (90, 262, 109, 275), cell)
    live(bg, els, BATT_PCT, 130, 268, R(10, 500), SILVER, RIGHT)


def tall(GREEN=(212, 255, 62), MARK=(255, 110, 30)):
    STONE, SILVER_ = (76, 78, 74), (166, 162, 165)
    c = Canvas(BK)
    for x in (216, 224):
        c.poly([(x + 2.4, 45), (x + 7.4, 45), (x + 5, 56), (x, 56)], MARK)
    foot_sign(c)
    bg, els = c.done(), []
    big = drawn(tall_paths(31.5, 230.5, 15.5, hook=.9), 54, 248, 31.5, 230.5, 15.5)
    e = place(bg, els, HOUR, 16, 135, big, WHITE, LEFT)
    e.glyphs.images[0].paste(Image.new('RGB', big[0].size, STONE), (0, 0), big[0])      # like the photo's leading zero
    upright_week(els, 50, 184)
    place(bg, els, SECOND, 126, 58, drawn(tall_paths(23, 80, 10), 44, 92, 23, 80, 10), SILVER_, LEFT)
    place(bg, els, MINUTE, 126, 185, drawn(tall_paths(28.5, 134, 13.7), 49, 148, 28.5, 134, 13.7), GREEN, LEFT)
    battery_foot(bg, els)
    return bg, els


# the times and values of the photos
FACES14 = [('Volt Dial', dial, dict(hour=10, minute=9, second=30, weekday=3, day=6, heart=72, batt=60, kcal=500, steps=7635)),
           ('Volt Run', run, dict(hour=10, minute=8, second=32, weekday=2, day=28, month=2, heart=68, batt=75, steps=7635)),
           ('Volt Trio', trio, dict(hour=3, minute=23, second=4, weekday=5, day=23, month=12, heart=65, batt=86, steps=1463, ampm=1)),
           ('Volt Pill', pill, dict(hour=10, minute=8, second=30, weekday=2, day=28, heart=73, batt=80, steps=2899)),
           ('Volt Tall', tall, dict(hour=9, minute=28, second=0, weekday=5, batt=80))]

if __name__ == '__main__':
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    pick = [f for f in FACES14 if len(sys.argv) < 3 or any(a in f[0] for a in sys.argv[2:])]
    sheet = Image.new('RGB', (len(pick) * 250, 4 * 290), (90, 90, 90))
    for i, (name, fn, seen) in enumerate(pick):
        bg, els = fn()
        assert len(els) <= 15 and all(0 <= e.x < W and 0 <= e.y < H for e in els), name
        _, size = build(bg, els, os.path.join(out, name + '.bin'), pack_bg=True)
        print(f'{name:14s} {size:7d} B  elements={len(els):2d}  ' + ('; '.join(misfit(bg, els)) or 'OK'))
        render(bg, els, dict(SAMPLE, **seen)).save(os.path.join(out, name + '.png'))
        for j, s in enumerate((dict(SAMPLE, **seen), WIDE, LOW, dict(LOW, hour=14, minute=56, second=37))):
            sheet.paste(render(bg, els, s), (i * 250 + 5, j * 290 + 5))
    sheet.save(os.path.join(out, 'sheet.png'))
