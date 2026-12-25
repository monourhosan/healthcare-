"""15 faces after the user's photos of 25 Dec (seventh set, first half). python -X utf8 designs17.py <out dir> [name part ...]   (run from tools/face)

Digits don't have to look like digits: a field draws picture n for the digit n, so pies, bars, dots and words are exact and live.
"stacked" puts both digits of a field below each other: the field is drawn twice, and a black patch hides the digit that is not wanted.
Month names, the dates of the other weekdays, distance and hours of sleep are not known to the watch: day/month, weekday, steps, kcal,
heart rate or battery stand there. Brand names are left out.
"""
import sys
from concurrent.futures import ProcessPoolExecutor
from designs16 import *

ORG, DARK = (255, 160, 16), (92, 92, 94)
WORDS = ['ZERO', 'ONE', 'TWO', 'THREE', 'FOUR', 'FIVE', 'SIX', 'SEVEN', 'EIGHT', 'NINE']


def txt(c, x, y, s, f, col, anchor='mm'):
    """f: (size, weight, width) of Roboto."""
    c.d.text((x * S, y * S), s, font=R(f[0] * S, *f[1:]), fill=col, anchor=anchor)


def clock(bg, els, x, y, f, col, gap=5, col2=None):
    """Hour and minute round a colon at x (the colon is drawn by colon_dots)."""
    live(bg, els, HOUR, x - gap, y, f, col, RIGHT)
    live(bg, els, MINUTE, x + gap, y, f, col2 or col, LEFT)


def date(bg, els, x, y, f, col, gap=3):
    """Day and month round a separator at x."""
    live(bg, els, DAY, x - gap, y, f, col, RIGHT)
    live(bg, els, MONTH, x + gap, y, f, col, LEFT)


def stacked(bg, els, rows, x, top, bottom):
    """rows: (what, y of the tens, y of the ones, masks, colour). Everything beside the column is wiped, so draw that afterwards."""
    w, flat = rows[0][3][0].width, Image.new('RGB', (W, H), BK)
    assert x >= w and x + 2 * w <= W
    for k, at in ((1, x), (2, x - w)):
        for row in rows:
            e = place(flat, els, row[0], at, row[k], row[3], row[4], LEFT)
            e.span = (x, 1)
        q = x + w if k == 1 else x - w
        els.append(fixed(q, top, bg.crop((q, top, q + w, bottom))))


def pictures(n, w, h, paint):
    """Masks for the digits 0-9, painted at 6x: paint(draw, digit, 6)."""
    out = []
    for i in range(n):
        m = Image.new('L', (w * 6, h * 6), 0)
        paint(ImageDraw.Draw(m), i, 6)
        out.append(m.resize((w, h), Image.LANCZOS))
    return out


def simple_hand(show, r0, r1, w, col, x=CX, y=CY, blend=BK):
    def paint(d, cx, py, k):
        d.rounded_rectangle((cx - w / 2 * k, py - r1 * k, cx + w / 2 * k, py - r0 * k), radius=w / 2 * k, fill=col)
    n = int(w) + 6
    return hand(show, art_hand(r1, max(2, int(-r0) + 2), paint, n + n % 2, blend), x, y)


def orbit_dot(show, r, q, col, x=CX, y=CY):
    n = int(2 * q) + 6
    return hand(show, art_hand(int(r + q), 2, lambda d, cx, py, k: d.ellipse((cx - q * k, py - (r + q) * k, cx + q * k, py - (r - q) * k), fill=col), n + n % 2, BK), x, y)


def week_strip():
    c = Canvas(BK)
    flame(c, 120, 26, 10, ORG)
    colon_dots(c, 120, 97, 121, 4.4, ORG)
    txt(c, 120, 156, '/', (23, 500), ORG)
    shoe(c, 38, 248, 9, DARK); c.heart(106, 247, 7, DARK); battery(c, 172, 248, 7, DARK)
    bg, els = c.done(), []
    live(bg, els, KCAL, 120, 52, R(22, 600), WHITE)
    clock(bg, els, 120, 109, R(72, 800, 85), ORG, 11)
    date(bg, els, 120, 156, R(23, 500), ORG, 5)

    def row(c, n, name, spec):
        for i, s in enumerate(('SU', 'MO', 'TU', 'WE', 'TH', 'FR', 'SA')):
            on = i == n - 1
            txt(c, 27 + 31 * i, 200, s, (15, 800 if on else 500), WHITE if on else DARK)
            if on:
                c.rect((17 + 31 * i, 213, 37 + 31 * i, 216), ORG, r=1.5)
    week_picture(bg, els, (10, 190, 230, 219), row)
    f = R(15, 500, 85)
    live(bg, els, STEPS, 51, 249, f, GREY, LEFT); live(bg, els, HEART, 117, 249, f, GREY, LEFT); live(bg, els, BATT_PCT, 183, 249, f, GREY, LEFT)
    return bg, els


def twelve_rays():
    BLU = (60, 178, 236)
    c = Canvas(BK)
    for i in range(12):
        limb(c, [polar(48, i * 30), polar(88, i * 30)], 5, (62, 62, 64))
    colon_dots(c, 190, 26, 35, 1.6, WHITE)
    txt(c, 197, 251, '.', (21, 600), BLU)
    shoe(c, 28, 251, 9, BLU); flame(c, 28, 30, 9, WHITE)
    bg, els = c.done(), []
    live(bg, els, KCAL, 41, 31, R(19, 600), WHITE, LEFT)
    clock(bg, els, 190, 31, R(20, 600), WHITE, 4)
    live(bg, els, AMPM, 215, 50, R(12, 600), WHITE, RIGHT)
    live(bg, els, STEPS, 41, 251, R(18, 600), BLU, LEFT)
    date(bg, els, 197, 251, R(18, 600), BLU, 3)
    return bg, els + [simple_hand(HOUR, 46, 90, 7.5, WHITE), simple_hand(MINUTE, 14, 98, 6.5, BLU), orbit_dot(SECOND, 109, 4.5, BLU)]


def bar_field():
    """Bars and dotted lines count the digits: hour above, minute below, tens on the left, ones on the right."""
    c = Canvas(BK)
    txt(c, 43, 27, '/', (20, 700), ORG)
    for y in (149, 233):
        c.d.line([(12 * S, y * S), (228 * S, y * S)], fill=(70, 48, 10), width=2)
    colon_dots(c, 120, 250, 260, 2, WHITE)
    bg, els = c.done(), []
    date(bg, els, 43, 27, R(20, 700, 85), ORG, 4)
    live(bg, els, STEPS, 228, 27, R(20, 700, 85), WHITE, RIGHT)

    def bars(d, i, k):
        for j in range(i):
            d.rectangle((2 * k, (1 + 11.4 * j) * k, 106 * k, (9 + 11.4 * j) * k), fill=255)

    def dots(d, i, k):
        for j in range(i):
            for q in range(26):
                d.rectangle(((2 + 4 * q) * k, (1 + 8.4 * j) * k, (4.6 + 4 * q) * k, (5 + 8.4 * j) * k), fill=255)
    place(bg, els, HOUR, 12, 96, pictures(10, 108, 102, bars), ORG, LEFT)
    place(bg, els, MINUTE, 12, 192, pictures(10, 108, 76, dots), ORG, LEFT)
    clock(bg, els, 120, 255, R(24, 700, 90), WHITE, 5)
    return bg, els


def side_rings():
    SOFT = (228, 228, 230)
    c = Canvas(BK)
    A, B = (104, 58), (104, 222)
    limb(c, ring_part(24, 0, 360, *B), 3.4, SOFT)
    bolt(c, 104, 20, 7, GREY); flame(c, 104, 260, 8, GREY)
    c.heart(42, 46, 8, (236, 40, 44)); walker(c, 42, 212, 10, SOFT)
    for i in range(-14, 15):
        if abs(i) > 3:
            c.d.line([(x * S, y * S) for x, y in (ray(90 + i * 4.2, 6, 40), ray(90 + i * 4.2, 17, 34))], fill=dim(WHITE, .2 + .6 * (1 - abs(i) / 14)), width=5)
    c.ellipse((204, 125, 234, 155), None, outline=SOFT, width=2)
    colon_dots(c, 131, 131, 151, 3, SOFT)
    bg, els = c.done(), []

    def gauge(c, v):
        level_line(c, ring_part(24, 0, 360, *A), v, 3.4, SOFT, (70, 70, 72))
    levels(bg, els, (77, 31, 132, 86), gauge)
    f = R(19, 500, 90)
    live(bg, els, BATT_PCT, *A, f, SOFT); live(bg, els, KCAL, *B, R(17, 500, 85), SOFT)
    live(bg, els, HEART, 42, 68, f, SOFT); live(bg, els, STEPS, 42, 238, f, SOFT)
    live(bg, els, WEEKDAY, 28, 130, R(17, 500, 85), SOFT); live(bg, els, DAY, 28, 152, R(17, 500, 85), SOFT)
    e = place(bg, els, HOUR, 124, 141, masks_of(DIGITS, R(62, 400, 82)), SOFT, RIGHT)
    zero = e.on.copy(); zero.paste(Image.new('RGB', e.on.size, (74, 74, 76)), (0, 0), masks_of(DIGITS, R(62, 400, 82))[0]); e.glyphs.images[0] = zero
    live(bg, els, MINUTE, 137, 141, R(62, 400, 82), SOFT, LEFT)
    live(bg, els, SECOND, 219, 140, R(16, 500, 90), SOFT)
    return bg, els


def green_slider():
    GRN = (0, 226, 70)
    c = Canvas(BK)
    colon_dots(c, 160, 212, 230, 3.2, GRN)
    flame(c, 24, 36, 9, WHITE)
    for i in range(11):
        h = 11 if i % 5 == 0 else 5
        limb(c, [(20 + 20 * i, 132 - h), (20 + 20 * i, 132 + h)], 2, dim(GRN, .5))
    bg, els = c.done(), []
    live(bg, els, KCAL, 37, 37, R(21, 500), WHITE, LEFT)

    def dots(c, n, name, spec):
        for i in range(7):
            q = 3.2 if i == n - 1 else 1.8
            c.ellipse((146 + 12 * i - q, 37 - q, 146 + 12 * i + q, 37 + q), WHITE if i == n - 1 else GREY)
    week_picture(bg, els, (140, 32, 224, 43), dots)
    levels(bg, els, (8, 118, 232, 146), lambda c, v: c.ellipse((20 + 200 * v - 10, 122, 20 + 200 * v + 10, 142), GRN))
    live(bg, els, BATT_PCT, 20, 164, R(15, 500), dim(GRN, .7), LEFT)
    clock(bg, els, 160, 221, R(56, 700, 90), GRN, 8)
    return bg, els


def red_column():
    RED_ = (240, 24, 34)
    c = Canvas(BK)
    c.rect((25, 34, 43, 50), RED_, r=2); c.rect((28, 40, 40, 41.5), BK); c.rect((28, 44, 40, 45.5), BK)
    c.heart(34, 120, 9, RED_); flame(c, 34, 201, 10, RED_)
    txt(c, 34, 64, '.', (17, 600), WHITE)
    for y in (133, 147):
        c.ellipse((178 - 2.6, y - 2.6, 178 + 2.6, y + 2.6), RED_)
    bg, els = c.done(), []
    m = scaled(R(200, 800, 100), 38, 42, 34)
    stacked(bg, els, [(HOUR, 50, 104, m, RED_), (MINUTE, 176, 230, m, RED_)], 159, 26, 254)
    # the patches wiped the colon only where nothing stands: it lies inside the column

    def names(c, n, name, spec):
        for i, s in enumerate(WEEK_EN):
            on = i == n - 1
            txt(c, 96, 44 + 32 * i, s, (18, 800 if on else 500, 90), WHITE if on else (112, 112, 114))
    week_picture(bg, els, (74, 32, 118, 250), names)
    f = R(17, 600, 90)
    date(bg, els, 34, 65, f, WHITE, 3)
    live(bg, els, HEART, 34, 144, f, WHITE); live(bg, els, KCAL, 34, 226, f, WHITE)
    return bg, els


def pie_clock():
    """Each pie is a digit: 0 is empty, 5 half, 9 nearly full."""
    GRN, OFF = (8, 178, 40), (44, 46, 46)
    c = Canvas(BK)
    shoe(c, 25, 36, 9, GREY)
    colon_dots(c, 190, 234, 247, 2.2, GRN)
    c.d.text((228 * S, 37 * S), '%', font=R(17 * S, 600), fill=(210, 210, 212), anchor='rm')
    bg, els = c.done(), []

    def pies(off):
        def paint(d, i, k):
            b = (2 * k, 2 * k, 51 * k, 51 * k)
            if off:
                d.ellipse(b, fill=255)
            elif i:
                d.pieslice(b, -90, -90 + 36 * i, fill=255)
        return pictures(10, 53, 53, paint)
    full, part = pies(True), pies(False)
    for show, x in ((HOUR, 10), (MINUTE, 124)):
        e = place(bg, els, show, x, 138, full, OFF, LEFT)
        for im, m in zip(e.glyphs.images, part):
            im.paste(Image.new('RGB', im.size, GRN), (0, 0), m)
    live(bg, els, STEPS, 40, 37, R(18, 600), GREY, LEFT)
    live(bg, els, BATT_PCT, 210, 37, R(18, 600), (210, 210, 212), RIGHT)
    live(bg, els, WEEKDAY, 14, 241, R(18, 600), GREY, LEFT)
    live(bg, els, AMPM, 142, 241, R(16, 600), GRN, RIGHT)
    clock(bg, els, 190, 241, R(25, 700, 90), GRN, 5)
    return bg, els


def red_hand():
    c = Canvas(BK)
    txt(c, 120, 42, '.', (28, 600), GREY)
    bg, els = c.done(), []
    date(bg, els, 120, 42, R(28, 600), GREY, 5)
    live(bg, els, WEEKDAY, 120, 68, R(16, 600), GREY)
    X, Y = 120, 166
    return bg, els + [simple_hand(HOUR, -3, 66, 7, WHITE, X, Y), simple_hand(MINUTE, -3, 92, 6, (244, 14, 14), X, Y), orbit_dot(SECOND, 104, 2.6, GREY, X, Y)]


def thin_red():
    RED_ = (214, 34, 12)
    bg, els = Image.new('RGB', (W, H), BK), []
    place(bg, els, MINUTE, 10, 140, drawn(tall_paths(52, 196, 4, hook=.99), 68, 206, 52, 196, 4), RED_, LEFT)
    live(bg, els, AMPM, 190, 40, R(19, 700, 80), (214, 214, 216))
    place(bg, els, HOUR, 156, 98, drawn(tall_paths(24, 76, 2.8, hook=.99), 35, 84, 24, 76, 2.8), (226, 226, 228), LEFT)
    place(bg, els, SECOND, 156, 194, drawn(tall_paths(24, 76, 2.8, hook=.99), 35, 84, 24, 76, 2.8), (128, 128, 130), LEFT)

    def dots(c, n, name, spec):
        for i in range(7):
            q = 2.8 if i == n - 1 else 1.7
            c.ellipse((160 + 10 * i - q, 250 - q, 160 + 10 * i + q, 250 + q), WHITE if i == n - 1 else GREY)
    week_picture(bg, els, (155, 245, 225, 255), dots)
    return bg, els


def blue_arrow():
    BLU = (36, 82, 255)
    c = Canvas(BK)
    c.ellipse((111, 16, 129, 34), BLU)
    txt(c, 120, 171, '.', (20, 300), WHITE)
    bg, els = c.done(), []
    live(bg, els, HOUR, 120, 139, R(42, 800, 95), WHITE)
    date(bg, els, 120, 172, R(20, 300), WHITE, 4)

    def arrow(d, cx, py, k):
        d.polygon([(cx, py - 108 * k), (cx + 9 * k, py - 84 * k), (cx + 9 * k, py - 47 * k), (cx - 9 * k, py - 47 * k), (cx - 9 * k, py - 84 * k)], fill=BLU)
        d.rectangle((cx - 11 * k, py - 41 * k, cx + 11 * k, py - 37 * k), fill=BLU)
    return bg, els + [hand(MINUTE, art_hand(108, 2, arrow, 26, BK)), orbit_dot(SECOND, 114, 3, WHITE)]


def orange_minute():
    FIRE = (255, 96, 8)
    c = Canvas(BK)
    for x, y in ((210, 78), (220, 110)):
        c.ellipse((x - 11, y - 11, x + 11, y + 11), dim(FIRE, .55))
    colon_dots(c, 48, 238, 250, 2, WHITE)
    bg, els = c.done(), []
    m = []
    for g in scaled(R(300, 900, 100), 88, 130, 74):                 # every digit climbs to the right, as in the photo
        big = Image.new('L', (88, 164), 0)
        big.paste(g, (0, 17))
        m.append(big.resize((352, 656), Image.BICUBIC).transform((352, 656), Image.AFFINE, (1, 0, 0, .36, 1, -.36 * 176), Image.BICUBIC).resize((88, 164), Image.LANCZOS))
    place(bg, els, MINUTE, 14, 116, m, FIRE, LEFT)
    clock(bg, els, 48, 244, R(24, 700, 90), WHITE, 5)
    live(bg, els, SECOND, 222, 243, R(34, 800, 95), FIRE, RIGHT)
    return bg, els


def words_of(f, w, align):
    ms = [text_glyphs([s], f, WHITE, BK).images[0].convert('L') for s in WORDS]
    h = max(m.height for m in ms)
    out = []
    for m in ms:
        b = m.getbbox()
        m = m.crop(b)
        c = Image.new('L', (w, h), 0)
        c.paste(m, ((w - m.width) // 2 if align == CENTER else w - m.width, (h - m.height) // 2))
        assert m.width <= w, (m.width, w)
        out.append(c)
    return out


def word_stack():
    ys = [38 + 34 * i for i in range(7)]
    LOW_ = (122, 122, 126)
    c = Canvas(BK)
    f = F((BAHN, b'Bold Condensed'), 29)
    c.d.text((43 * S, ys[0] * S), '.', font=F((BAHN, b'Bold Condensed'), 24 * S), fill=LOW_, anchor='mm')
    c.heart(98, ys[6], 9, ORG)
    c.d.text((66 * S, ys[2] * S), '%', font=F((BAHN, b'Bold Condensed'), 24 * S), fill=LOW_, anchor='lm')
    bg, els = c.done(), []
    m = words_of(f, 74, CENTER)
    stacked(bg, els, [(HOUR, ys[0], ys[1], m, WHITE), (MINUTE, ys[2], ys[3], m, WHITE), (SECOND, ys[4], ys[5], m, ORG)], 83, 20, 225)
    g = F((BAHN, b'Bold Condensed'), 24)
    date(bg, els, 43, ys[0], g, LOW_, 4)
    live(bg, els, WEEKDAY, 43, ys[1], g, LOW_)
    live(bg, els, BATT_PCT, 65, ys[2], g, LOW_, RIGHT)
    live(bg, els, STEPS, 197, ys[4], g, LOW_); live(bg, els, KCAL, 197, ys[5], g, LOW_)
    live(bg, els, HEART, 111, ys[6], f, ORG, LEFT)
    return bg, els


def word_list():
    ys = (42, 78, 122, 158, 202, 238)
    A, B, C_ = (232, 232, 234), (84, 190, 246), (30, 128, 244)
    c = Canvas(BK)
    for y, col in ((60, A), (140, B), (220, C_)):
        c.rect((154, y - 31, 156, y + 31), dim(col, .45))
    lab = (12, 500)
    for y, s, col in ((60, 'hour', A), (140, 'min', B), (220, 'sec', C_)):
        txt(c, 12, y, s, lab, dim(col, .55), 'lm')
    txt(c, 185, ys[0], '.', (21, 600, 90), A)
    for y, s, col in ((ys[1], '%', A), (ys[4], 'bpm', C_)):
        txt(c, 205, y, s, (16, 500, 85), col, 'lm')
    txt(c, 209, ys[2], 'cal', (16, 500, 85), B, 'lm')
    bg, els = c.done(), []
    f = R(24, 600, 85)
    m = words_of(f, 72, RIGHT)
    stacked(bg, els, [(HOUR, ys[0], ys[1], m, A), (MINUTE, ys[2], ys[3], m, B), (SECOND, ys[4], ys[5], m, C_)], 74, 24, 256)
    g = R(21, 600, 85)
    date(bg, els, 185, ys[0], g, A, 4)
    live(bg, els, BATT_PCT, 203, ys[1], g, A, RIGHT)
    live(bg, els, KCAL, 207, ys[2], g, B, RIGHT)
    live(bg, els, STEPS, 165, ys[3], g, B, LEFT)
    live(bg, els, HEART, 203, ys[4], g, C_, RIGHT)
    live(bg, els, WEEKDAY, 165, ys[5], g, C_, LEFT)
    return bg, els


def night_scale():
    c = Canvas(BK)
    f = R(15 * S * 2, 700, 100)
    for i in range(60):
        big = i % 5 == 0
        c.d.line([(x * S, y * S) for x, y in (ray(i * 6, 5, 44), ray(i * 6, 17 if big else 11, 36))], fill=(150, 150, 152) if big else (80, 80, 82), width=6 if big else 3)
    for h in range(1, 13):
        a = h * 30
        turned(c, ray(a, 28, 32), str(h * 5 % 60), f, 2, (112, 112, 114), a + (180 if 90 < a < 270 else 0))
    c.ellipse((92, 176, 148, 232), None, outline=(70, 70, 72), width=1)
    bg, els = c.done(), []
    sl = blocks_zero(40, 48, 28, 37, 8)
    place(bg, els, HOUR, 118, 128, sl, WHITE, RIGHT)
    place(bg, els, MINUTE, 130, 128, blocks_zero(34, 40, 23, 30, 6), (210, 210, 212), LEFT)
    live(bg, els, SECOND, 120, 204, R(26, 700), (255, 84, 60))
    return bg, els + [simple_hand(HOUR, 56, 84, 7, WHITE), simple_hand(MINUTE, 78, 118, 4.5, (220, 220, 222)), simple_hand(SECOND, 100, 119, 2, (255, 84, 60))]


def blocks_zero(gw, gh, w, h, p):
    """Rounded square digits; the 0 has a stroke through it."""
    paths = list(BLOCKS)
    paths[0] = [BLOCKS[0][0], [(.14, .82), (.86, .18)]]
    return [i.convert('L') for i in strokes(paths, gw, gh, w, h, p, WHITE, BK, thin=p * .55, butt=True).images]


def two_routes():
    BLU, GRN, RED_, X, Y = (48, 124, 214), (22, 224, 142), (238, 26, 56), 120, 132
    c = Canvas(BK)
    for i in range(60):
        big = i % 5 == 0
        c.d.line([(x * S, y * S) for x, y in (polar(100, i * 6, X, Y), polar(87 if big else 95, i * 6, X, Y))], fill=WHITE if big else (112, 112, 114), width=6 if big else 3)
    limb(c, ring_part(104, 138, 222, X, Y), 6, GRN)
    c.ellipse((X - 34, Y - 34, X + 34, Y + 34), None, outline=(72, 72, 74), width=1)
    c.d.line([(10 * S, 247 * S), (230 * S, 247 * S)], fill=(56, 56, 58), width=2)
    shoe(c, 34, 262, 8, GRN); flame(c, 146, 262, 8, BLU)
    colon_dots(c, X, Y - 5, Y + 5, 1.5, WHITE)
    c.heart(186, 22, 7, RED_)
    bg, els = c.done(), []
    arc_ = ring_part(104, 26, 116, X, Y)
    levels(bg, els, (156, 28, 231, 186), lambda c, v: level_line(c, arc_, v, 6, BLU, (60, 60, 62)))
    x, y = polar(104, 132, X, Y)
    clock(bg, els, X, Y, R(23, 600, 85), RED_, 4, WHITE)
    live(bg, els, WEEKDAY, 14, 22, R(17, 600), WHITE, LEFT)
    live(bg, els, HEART, 196, 23, R(17, 600), WHITE, LEFT)
    live(bg, els, STEPS, 46, 263, R(17, 600, 90), WHITE, LEFT); live(bg, els, KCAL, 157, 263, R(17, 600, 90), WHITE, LEFT)
    return bg, els + [simple_hand(HOUR, 35, 66, 3.4, RED_, X, Y), simple_hand(MINUTE, 35, 90, 2.6, WHITE, X, Y), orbit_dot(SECOND, 104, 6, GRN, X, Y)]


FACES17 = [('Week Strip', week_strip, (), dict(hour=2, minute=30, day=2, month=5, weekday=5, kcal=1120)),
           ('Twelve Rays', twelve_rays, (), dict(hour=5, minute=34, second=15, day=25, month=10, kcal=1569, ampm=1)),
           ('Bar Field', bar_field, (), dict(hour=7, minute=29, day=25, month=8, steps=10456)),
           ('Side Rings', side_rings, (), dict(hour=2, minute=35, second=49, weekday=4, day=27, heart=92, steps=1269, batt=78, kcal=42)),
           ('Green Slider', green_slider, (), dict(hour=3, minute=28, kcal=1345, batt=30)),
           ('Red Column', red_column, (), dict(hour=12, minute=7, weekday=5, day=22, month=5, heart=100, kcal=1080)),
           ('Pie Clock', pie_clock, (), dict(hour=6, minute=19, batt=100, ampm=1)),
           ('Red Hand', red_hand, (), dict(hour=3, minute=38, second=0, day=25, month=3)),
           ('Thin Red', thin_red, (), dict(hour=4, minute=42, second=28, ampm=1)),
           ('Blue Arrow', blue_arrow, (), dict(hour=6, minute=10, second=4, day=25, month=3)),
           ('Orange Minute', orange_minute, (), dict(hour=14, minute=47, second=58)),
           ('Word Stack', word_stack, (), dict(hour=7, minute=37, second=47, heart=80, day=25, month=8)),
           ('Word List', word_list, (), dict(hour=9, minute=8, second=41, day=25, month=5, batt=90, heart=73, kcal=1456)),
           ('Night Scale', night_scale, (), dict(hour=10, minute=10, second=0)),
           ('Two Routes', two_routes, (), dict(hour=4, minute=36, second=21))]


def make(job):
    """job: (name, builder, arguments, values of the photo), folder"""
    (name, fn, args, seen), out = job
    bg, els = fn(*args)
    assert len(els) <= 15 and all(0 <= e.x < W and 0 <= e.y < H for e in els), (name, len(els))
    _, size = build(bg, els, os.path.join(out, name + '.bin'), pack_bg=True)
    return f'{name:15s} {size:7d} B  elements={len(els):2d}  ' + ('; '.join(misfit(bg, els)) or 'OK'), [
        render(bg, els, s) for s in (dict(SAMPLE, **seen), WIDE, dict(LOW, hour=14, minute=56, second=37))]


def main(faces, out, only):
    os.makedirs(out, exist_ok=True)
    pick = [f for f in faces if not only or any(a in f[0] for a in only)]
    with ProcessPoolExecutor(min(6, len(pick))) as pool:
        done = list(pool.map(make, [(f, out) for f in pick]))
    for part in range(0, len(done), 8):
        sheet = Image.new('RGB', (8 * 250, 3 * 290), (90, 90, 90))
        for i, (line, pics) in enumerate(done[part:part + 8]):
            print(line)
            for j, p in enumerate(pics):
                sheet.paste(p, (i * 250 + 5, j * 290 + 5))
        sheet.save(os.path.join(out, f'sheet{part // 8 + 1}.png'))


if __name__ == '__main__':
    main(FACES17, sys.argv[1], sys.argv[2:])