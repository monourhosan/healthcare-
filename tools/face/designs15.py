"""6 faces after the user's photos of 25 Dec (fifth set). python -X utf8 designs15.py <out dir> [name part ...]   (run from tools/face)

Next Minutes, Runner Dials, Teal Reactor, Violet Petals, Slim Line, Ring Sport: laid out again for 240 x 280.
Every number is live. Replaced, because the watch has no such value:
  the minute before and after -> AM/PM and seconds; weather -> heart rate or kcal; the assistant's sign -> steps; brand names -> kcal, battery;
  the two "..." circles of the teal face -> battery and seconds; the number on its pointer -> minutes in the middle.
Rings next to steps and heart rate are full: no element is known that draws a level for them.
"""
import sys
from concurrent.futures import ProcessPoolExecutor
from designs14 import *
from designs8 import runner

YEL, CREAM = (238, 230, 28), (255, 250, 178)
CYAN, TEAL, BLUE = (0, 236, 236), (16, 92, 92), (20, 110, 226)


def next_minutes():
    DULL = (84, 80, 48)
    c = Canvas(BK)
    for x, s in ((45, 'Date'), (120, 'Heart'), (194, 'Steps')):
        c.d.text((x * S, 199 * S), s, font=R(17 * S, 500), fill=WHITE, anchor='mm')
    c.d.text((45 * S, 224 * S), '/', font=R(19 * S, 600, 80), fill=(240, 236, 60), anchor='mm')
    bg, els = c.done(), []
    place(bg, els, HOUR, 7, 112, scaled(R(300, 900, 100), 73, 126, 67, one=-1), [YEL, YEL, YEL, YEL, (150, 144, 14)], LEFT)
    m = scaled(R(200, 800, 100), 32, 36, 28)
    place(bg, els, MINUTE, 162, 112, m, [WHITE, CREAM, (252, 244, 130)], LEFT)
    place(bg, els, AMPM, 194, 67, even([i.convert('L') for i in text_glyphs(['AM', 'PM'], R(38, 800, 80), WHITE, BK).images]), DULL)
    place(bg, els, SECOND, 162, 157, m, [DULL, DULL, (44, 42, 26)], LEFT)
    f, col = R(19, 600, 80), (240, 236, 60)
    live(bg, els, DAY, 41, 224, f, col, RIGHT)
    live(bg, els, MONTH, 49, 224, f, col, LEFT)
    live(bg, els, HEART, 120, 224, f, col)
    live(bg, els, STEPS, 194, 224, f, col)
    return bg, els


def runner_dials():
    Y, SOFT = (240, 238, 40), (236, 236, 236)
    A, B, C, r = (120, 72), (60, 141), (180, 141), 34
    c = Canvas(BK)
    for i in range(120):
        a = i * 3
        q = (i % 10) / 10
        c.d.line([(x * S, y * S) for x, y in (ray(a, 6, 44), ray(a, 16, 36))], fill=dim(Y, 1 - .72 * q), width=5 if i % 10 == 0 else 3)
    c.ellipse((A[0] - 32, A[1] - 32, A[0] + 32, A[1] + 32), Y)
    runner(c, A[0] - 1, A[1], 17, (12, 12, 10))
    c.ellipse((B[0] - r, B[1] - r, B[0] + r, B[1] + r), None, outline=Y, width=2)
    c.heart(B[0], B[1] - 8, 11, Y)
    c.d.text((120 * S, 226 * S), 'STEPS', font=R(15 * S, 500, 85), fill=SOFT, anchor='mm')
    bg, els = c.done(), []
    turn = ring_part(r - 1.5, 0, 360, *C)

    def gauge(c, v):
        limb(c, turn, 1.4, dim(Y, .55))
        if v:
            limb(c, turn[:max(2, round((len(turn) - 1) * v) + 1)], 3.4, Y)
    levels(bg, els, (C[0] - 36, C[1] - 36, C[0] + 37, C[1] + 37), gauge)
    live(bg, els, HEART, B[0], B[1] + 14, R(15, 500, 85), SOFT)
    place(bg, els, DAY, C[0], C[1] - 7, ital(DIGITS, R(23, 800, 78), .16), Y)
    live(bg, els, WEEKDAY, C[0], C[1] + 14, R(13, 500, 85), SOFT)
    place(bg, els, STEPS, 120, 205, ital(DATA_CHARS, R(24, 800, 78), .16), Y)

    def bar(length, w):
        def paint(d, cx, py, k):
            d.rectangle((cx - 2.4 * k, py - 26 * k, cx + 2.4 * k, py), fill=(120, 120, 116))
            d.rounded_rectangle((cx - w / 2 * k, py - length * k, cx + w / 2 * k, py - 17 * k), radius=w / 2 * k, fill=(244, 244, 242))
        return art_hand(length, 2, paint, 12, BK)

    def sec(d, cx, py, k):
        d.rectangle((cx - .7 * k, py - 104 * k, cx + .7 * k, py), fill=(176, 176, 172))
        for q, col in ((9.5, Y), (4.6, (14, 14, 12))):
            d.ellipse((cx - q * k, py - q * k, cx + q * k, py + q * k), fill=col)
    return bg, els + [hand(HOUR, bar(60, 7.5)), hand(MINUTE, bar(92, 7.5)), hand(SECOND, art_hand(104, 11, sec, 22, BK))]


def reactor():
    X, Y, GREY_ = 120, 134, (128, 128, 130)
    pods = [(X, Y - 88), (X - 73, Y + 50), (X + 73, Y + 50)]
    c = Canvas(BK)
    for grow, col in ((1.2, TEAL), (0, BK)):                      # one outline round the ring and its three pods
        c.ellipse((X - 64 - grow, Y - 64 - grow, X + 64 + grow, Y + 64 + grow), col)
        for (x, y), a in zip(pods, (0, 235.6, 124.4)):
            limb(c, [(x, y), polar(55, a, X, Y)], 2 * (31 + grow), col)
    for (x, y), a in zip(pods, (0, 235.6, 124.4)):
        limb(c, ring_part(31, a - 95, a - 15, x, y), 2.4, BLUE)
        limb(c, ring_part(31, a - 5, a + 85, x, y), 1.6, TEAL)
    c.heart(X, 24, 8, CYAN)
    shoe(c, 44, 200, 8, CYAN); flame(c, 196, 199, 8.5, CYAN)
    for x in (34, 206):
        c.ellipse((x - 17, 42, x + 17, 76), None, outline=TEAL, width=1)
    # stopwatch and walking figure
    c.ellipse((13, 110, 35, 132), None, outline=TEAL, width=2); c.rect((22, 104, 26, 108), TEAL); c.line([(24, 121), (24, 114)], TEAL, 2)
    walker(c, 217, 120, 11, TEAL)
    for x in (84, 156):
        c.ellipse((x - 1.5, 239, x + 1.5, 242), TEAL)
    bg, els = c.done(), []
    turn = ring_part(51, 0, 360, X, Y)
    levels(bg, els, (X - 57, Y - 57, X + 58, Y + 58), lambda c, v: level_line(c, turn, v, 7.5, CYAN, GREY_))
    live(bg, els, AMPM, X, Y - 33, R(11, 700), CYAN)
    sq = even([blocky(ch, 33, 7) for ch in DIGITS], 3)
    place(bg, els, HOUR, X, Y - 7, sq, CYAN)
    place(bg, els, MINUTE, X, Y + 27, even([blocky(ch, 19, 3.6) for ch in DIGITS], 3), (206, 206, 208))
    live(bg, els, HEART, X, 48, R(18, 400), (190, 190, 192))
    live(bg, els, STEPS, 46, 180, R(16, 400, 85), (190, 190, 192))
    live(bg, els, KCAL, 194, 180, R(16, 400, 85), (190, 190, 192))
    live(bg, els, BATT_PCT, 34, 59, R(13, 600, 85), CYAN)
    live(bg, els, SECOND, 206, 59, R(15, 600, 85), CYAN)
    live(bg, els, DAY, X, 236, R(22, 700), CYAN)
    live(bg, els, WEEKDAY, X, 256, R(13, 700), CYAN)

    def stick(d, cx, py, k):
        d.rounded_rectangle((cx - 4.5 * k, py - 76 * k, cx + 4.5 * k, py - 50 * k), radius=2 * k, fill=(150, 150, 152))
        d.rectangle((cx - 1 * k, py - 73 * k, cx + 1 * k, py - 60 * k), fill=(30, 30, 32))
    return bg, els + [hand(MINUTE, art_hand(76, 2, stick, 12, BK), X, Y)]


def petals():
    y, x = np.mgrid[0:H * 3, 0:W * 3] / 3.0
    im = np.zeros((H * 3, W * 3, 3))
    t = np.clip(((x - CX) * .45 + (y - CY) * .9) / 210 + .5, 0, 1)
    keys = [(98, 184, 206), (104, 160, 216), (112, 118, 222), (104, 76, 190), (72, 38, 120)]
    hue = np.stack([np.interp(t, np.linspace(0, 1, 5), [k[i] for k in keys]) for i in range(3)], -1)
    for i in range(6):                                            # six see-through discs round the middle
        a = math.radians(-65 + i * 60)
        d = np.hypot(x - CX - math.sin(a) * 23, y - CY + math.cos(a) * 23)
        cover = (np.clip((90 - d) * 2, 0, 1) * (.24, .42, .2, .38, .28, .46)[i])[..., None]
        im = im * (1 - cover) + hue * cover * 1.12
    r = np.hypot(x - CX, y - CY)
    im *= (np.clip((r - 40) / 26, 0, 1) ** 1.6)[..., None]
    bg = Image.fromarray(np.clip(im, 0, 255).astype('uint8')).resize((W, H), Image.LANCZOS)
    STEEL = (222, 222, 218)

    def blade(length, tail, w):
        def paint(d, cx, py, k):
            d.polygon([(cx - w * .32 * k, py - length * k), (cx + w * .32 * k, py - length * k), (cx + w / 2 * k, py + tail * k), (cx - w / 2 * k, py + tail * k)], fill=STEEL)
            d.ellipse((cx - 7 * k, py - 7 * k, cx + 7 * k, py + 7 * k), fill=STEEL)
        return art_hand(length, tail, paint, 18, (90, 92, 120))

    def sec(d, cx, py, k):
        d.rectangle((cx - .7 * k, py - 106 * k, cx + .7 * k, py + 2 * k), fill=(206, 206, 210))
        for q, col in ((7, STEEL), (3.6, (16, 16, 20))):
            d.ellipse((cx - q * k, py - q * k, cx + q * k, py + q * k), fill=col)
    return bg, [hand(HOUR, blade(66, 20, 4.2)), hand(MINUTE, blade(98, 24, 3.4)), hand(SECOND, art_hand(106, 8, sec, 18, (60, 60, 80)))]


def slim():
    GREEN, INK, RED = (28, 158, 136), (232, 232, 230), (222, 56, 58)
    c = Canvas(BK)
    for y in (88, 116):
        c.ellipse((117.6, y - 2.6, 122.8, y + 2.6), INK)
    flame(c, 48, 180, 11, (250, 176, 40))
    # heart as a line with its pulse
    pts = [(120 + .74 * 16 * math.sin(math.radians(i)) ** 3, 179 - .74 * (13 * math.cos(math.radians(i)) - 5 * math.cos(math.radians(2 * i))
            - 2 * math.cos(math.radians(3 * i)) - math.cos(math.radians(4 * i)))) for i in range(361)]
    limb(c, pts, 1.8, RED)
    limb(c, [(110, 179), (115, 179), (118, 172), (122, 186), (125, 179), (130, 179)], 1.6, RED)
    shoe(c, 192, 179, 11, (66, 133, 244))
    c.d.text((145 * S, 39 * S), '/', font=R(19 * S, 700), fill=GREEN, anchor='mm')
    c.d.text((124 * S, 250 * S), '%', font=R(14 * S, 800), fill=INK, anchor='lm')
    bg, els = c.done(), []
    f = R(19, 700)
    live(bg, els, WEEKDAY, 107, 39, f, GREEN, RIGHT)
    live(bg, els, DAY, 140, 39, f, GREEN, RIGHT)
    live(bg, els, MONTH, 150, 39, f, GREEN, LEFT)
    thin = R(78, 200, 90)
    live(bg, els, HOUR, 113, 101, thin, INK, RIGHT)
    live(bg, els, MINUTE, 128, 101, thin, INK, LEFT)

    def line(c, v):
        c.rect((22, 147.4, 218, 149.6), (12, 78, 70))
        if v:
            c.rect((22, 146.8, 22 + 196 * v, 150.2), (206, 206, 204))
    levels(bg, els, (20, 144, 220, 153), line)
    f = R(18, 400)
    live(bg, els, KCAL, 48, 212, f, INK); live(bg, els, HEART, 120, 212, f, INK); live(bg, els, STEPS, 192, 212, f, INK)
    live(bg, els, BATT_PCT, 123, 250, R(14, 800), INK, RIGHT)
    return bg, els


def ring_sport():
    LEAF, SUN, PALE = (122, 200, 40), (232, 222, 40), (206, 226, 110)
    A, B, C, r = (48, 62), (35, 140), (48, 218), 25
    c = Canvas(BK)

    def ring(c, x, y, v):
        n = 100
        for i in range(n + 1):
            px, py = polar(r, 360 * i / n, x, y)
            c.ellipse((px - 2.8, py - 2.8, px + 2.8, py + 2.8), mix(SUN, LEAF, min(1, i / n * 1.5)) if v and i / n <= v else (44, 48, 18))
        px, py = polar(r, 360 * v, x, y)
        c.ellipse((px - 5.6, py - 5.6, px + 5.6, py + 5.6), BK); c.ellipse((px - 4.6, py - 4.6, px + 4.6, py + 4.6), LEAF)
    ring(c, *B, 1); ring(c, *C, 1)
    c.heart(B[0], B[1] - 9, 7, WHITE); feet(c, C[0], C[1] - 9, 6, WHITE)
    c.d.text((163 * S, 32 * S), 'KCAL', font=R(14 * S, 800), fill=PALE, anchor='lm')
    bg, els = c.done(), []

    def gauge(c, v):
        ring(c, *A, v); battery(c, A[0], A[1] - 9, 6.5, WHITE)
    levels(bg, els, (A[0] - 32, A[1] - 32, A[0] + 33, A[1] + 33), gauge)
    num_ = R(14, 600, 80)
    for show, (x, y) in ((BATT_PCT, A), (HEART, B), (STEPS, C)):
        live(bg, els, show, x, y + 7, num_, WHITE)
    m = []
    for i in pen(67, 90, 34, 68, 20):
        m.append(i.transform(i.size, Image.AFFINE, (1, .1, -.1 * 45, 0, 1, 0), Image.BICUBIC))
    shade = [(238, 232, 40), (150, 226, 30), (96, 206, 24), (170, 222, 36)]
    place(bg, els, HOUR, 90, 92, m, shade, LEFT)
    place(bg, els, MINUTE, 86, 187, m, shade, LEFT)
    live(bg, els, KCAL, 158, 32, R(14, 800), PALE, RIGHT)
    f = R(20, 500, 85)
    live(bg, els, WEEKDAY, 158, 251, f, PALE, RIGHT)
    live(bg, els, DAY, 165, 251, f, PALE, LEFT)
    return bg, els


# the times and values of the photos
FACES15 = [('Next Minutes', next_minutes, dict(hour=10, minute=8, second=9, day=8, month=5, heart=72, steps=3457)),
           ('Runner Dials', runner_dials, dict(hour=10, minute=8, second=31, day=20, weekday=3, heart=89, steps=3457, batt=60)),
           ('Teal Reactor', reactor, dict(hour=10, minute=50, second=47, day=30, weekday=0, heart=76, steps=15288, kcal=2589, batt=40)),
           ('Slim Line', slim, dict(hour=10, minute=56, day=24, month=10, weekday=4, heart=72, batt=60)),
           ('Violet Petals', petals, dict(hour=10, minute=8, second=32)),
           ('Ring Sport', ring_sport, dict(hour=10, minute=10, weekday=6, day=1, batt=90, heart=72, steps=3457))]


def make(job):
    i, out = job
    name, fn, seen = FACES15[i]
    bg, els = fn()
    assert len(els) <= 15 and all(0 <= e.x < W and 0 <= e.y < H for e in els), (name, len(els))
    _, size = build(bg, els, os.path.join(out, name + '.bin'), pack_bg=True)
    return f'{name:14s} {size:7d} B  elements={len(els):2d}  ' + ('; '.join(misfit(bg, els)) or 'OK'), [
        render(bg, els, s) for s in (dict(SAMPLE, **seen), WIDE, dict(LOW, hour=14, minute=56, second=37), dict(LOW, minute=39))]


if __name__ == '__main__':
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    pick = [i for i, f in enumerate(FACES15) if len(sys.argv) < 3 or any(a in f[0] for a in sys.argv[2:])]
    with ProcessPoolExecutor(min(6, len(pick))) as pool:
        done = list(pool.map(make, [(i, out) for i in pick]))
    sheet = Image.new('RGB', (len(pick) * 250, 4 * 290), (90, 90, 90))
    for i, (line, pics) in enumerate(done):
        print(line)
        for j, p in enumerate(pics):
            sheet.paste(p, (i * 250 + 5, j * 290 + 5))
    sheet.save(os.path.join(out, 'sheet.png'))