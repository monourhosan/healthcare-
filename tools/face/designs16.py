"""8 faces after the user's photos of 25 Dec (sixth set). python -X utf8 designs16.py <out dir> [name part ...]   (run from tools/face)

Yellow Minutes, Dot Vortex, Green Bokeh, Time Spokes, Day Spokes, Activity Arcs, Deep Blue, Heart Glow, laid out for 240 x 280.
Every number is live. Replaced, because the watch has no such value: temperature -> battery; depth -> heart rate; dive time -> kcal;
hours stood -> battery; exercise minutes -> seconds; the page dots of the heart photo -> weekday; its older reading -> steps.
"Time Spokes" turns three rings of bars as hands: the bar at the current time is the brightest, the ones behind it fade. Its largest
picture is 238 x 238, untested on the watch like "Ring Minutes Turn". "Day Spokes" is the same design without that.
"""
import random, sys
from concurrent.futures import ProcessPoolExecutor
from designs15 import *
from designs8 import strokes


def colon_dots(c, x, y0, y1, r, col):
    for y in (y0, y1):
        c.ellipse((x - r, y - r, x + r, y + r), col)


def inked(spec, gw, gh, zero_w):
    """Digits of a font, measured by their ink: 0 is zero_w wide and gh high, the others keep their share of that."""
    k, f = 4, F(spec, 300)
    pics = []
    for ch in DIGITS:
        m = Image.new('L', (500, 500), 0)
        ImageDraw.Draw(m).text((120, 60), ch, font=f, fill=255)
        pics.append(m)
    zero = pics[0].getbbox()
    out = []
    for p in pics:
        b = p.getbbox()
        im = p.crop((b[0], zero[1], b[2], zero[3]))
        im = im.resize((min(gw * k, round(im.width * zero_w * k / (zero[2] - zero[0]))), gh * k), Image.LANCZOS)
        c = Image.new('L', (gw * k, gh * k), 0)
        c.paste(im, ((c.width - im.width) // 2, 0))
        out.append(c.resize((gw, gh), Image.LANCZOS))
    return out


def yellow_minutes():
    GOLD_ = (255, 221, 62)
    c = Canvas(BK)
    c.d.text((46 * S, 224 * S), '.', font=F(COND, 23 * S), fill=GOLD_, anchor='mm')
    bg, els = c.done(), []
    big = (BAHN, b'SemiBold Condensed')
    place(bg, els, HOUR, 16, 104, inked(big, 71, 130, 62), WHITE, LEFT)
    place(bg, els, MINUTE, 144, 214, inked(big, 39, 66, 33), GOLD_, LEFT)
    f = F(COND, 23)
    live(bg, els, DAY, 43, 222, f, GOLD_, RIGHT)
    live(bg, els, MONTH, 49, 222, f, GOLD_, LEFT)
    live(bg, els, WEEKDAY, 78, 222, f, GOLD_, LEFT, upper=False)

    def cell(c, v):
        c.rect((186, 40, 212, 54), None, r=3, outline=WHITE, width=2)
        c.rect((213, 44, 215, 50), WHITE)
        if v:
            c.rect((189.5, 43.5, 189.5 + 19 * v, 50.5), WHITE)
    levels(bg, els, (184, 38, 217, 56), cell)
    return bg, els


def dot_vortex():
    X, Y, AQUA, TEAL_ = 120, 156, (64, 208, 232), (72, 184, 180)
    c = Canvas(BK)
    keep = ((10, 14, 128, 82), (176, 20, 232, 52), (12, 240, 84, 272), (150, 240, 230, 272))
    r, k = 9.0, 0
    while r < 128:
        for i in range(30):
            a = i * 12 + k * 6 + r * .28                          # rows twist as they grow
            x, y = polar(r, a, X, Y)
            q = r * .025 + .2
            if any(b[0] - q < x < b[2] + q and b[1] - q < y < b[3] + q for b in keep) or not (4 < x < 236 and 4 < y < 276):
                continue
            col = mix((62, 226, 150), (40, 150, 196), min(1, max(0, (x - 40) / 160)))
            wave = .55 + .45 * math.sin(math.radians(a * 3 + r * 2))
            f = min(1, r / 60) * (1 if r < 88 else max(.12, 1 - (r - 88) / 44)) * (.35 + .65 * wave)
            c.ellipse((x - q, y - q, x + q, y + q), dim(col, f))
        r *= 1.125; k += 1
    c.heart(24, 256, 9, TEAL_); flame(c, 215, 255, 10, TEAL_)
    c.d.text((214 * S, 36 * S), '%', font=R(17 * S, 500, 80), fill=AQUA, anchor='mm')
    colon_dots(c, 67, 29, 43, 2.3, WHITE)
    bg, els = c.done(), []
    f = R(40, 500, 78)
    live(bg, els, HOUR, 62, 36, f, WHITE, RIGHT)
    live(bg, els, MINUTE, 72, 36, f, WHITE, LEFT)
    f = R(19, 500, 80)
    live(bg, els, AMPM, 20, 68, f, AQUA, LEFT)
    live(bg, els, WEEKDAY, 51, 68, f, WHITE, LEFT)
    live(bg, els, DAY, 91, 68, f, WHITE, LEFT)
    live(bg, els, BATT_PCT, 206, 36, R(18, 500, 80), AQUA, RIGHT)
    f = R(21, 500, 80)
    live(bg, els, HEART, 38, 256, f, WHITE, LEFT)
    live(bg, els, KCAL, 201, 256, f, WHITE, RIGHT)

    def bar(length):
        def paint(d, cx, py, k):
            d.rectangle((cx - 2 * k, py - 20 * k, cx + 2 * k, py), fill=WHITE)
            d.rounded_rectangle((cx - 4.6 * k, py - length * k, cx + 4.6 * k, py - 12 * k), radius=4.6 * k, fill=WHITE)
            d.rounded_rectangle((cx - 2.4 * k, py - (length - 3) * k, cx + 2.4 * k, py - 15 * k), radius=2.4 * k, fill=(204, 204, 208))
            d.ellipse((cx - 8 * k, py - 8 * k, cx + 8 * k, py + 8 * k), fill=WHITE)
        return art_hand(length, 9, paint, 20, BK)

    def sec(d, cx, py, k):
        d.rounded_rectangle((cx - 1.3 * k, py - 108 * k, cx + 1.3 * k, py + 26 * k), radius=1.3 * k, fill=(48, 140, 244))
        for q, col in ((6, (48, 140, 244)), (2.8, (10, 20, 40))):
            d.ellipse((cx - q * k, py - q * k, cx + q * k, py + q * k), fill=col)
    return bg, els + [hand(HOUR, bar(58), X, Y), hand(MINUTE, bar(94), X, Y), hand(SECOND, art_hand(108, 27, sec, 16, BK), X, Y)]


def green_bokeh(GREEN=(42, 240, 92), glow=(10, 122, 74), seed=7):
    rnd = random.Random(seed)
    light = np.zeros((H, W, 3))
    yy, xx = np.mgrid[0:H, 0:W]
    keep = ((8, 66, 142, 214), (142, 110, 222, 170))
    done = 0
    while done < 60:
        a, d, q = rnd.random() * 360, 40 + 84 * rnd.random(), rnd.uniform(4, 9)
        x, y = 120 + math.sin(math.radians(a)) * d * .94, 140 - math.cos(math.radians(a)) * d * 1.08
        if any(b[0] - q - 2 < x < b[2] + q + 2 and b[1] - q - 2 < y < b[3] + q + 2 for b in keep):
            done += .2
            continue
        r = np.hypot(xx - x, yy - y)
        disc = np.clip((q - r) / 1.6 + .5, 0, 1) * (.75 + .25 * (r / q)) + np.exp(-(r / q / 1.5) ** 2) * .18
        light += disc[..., None] * np.array(glow) * rnd.uniform(.25, .85) * (1.15 - d / 150)
        done += 1
    for b in keep:                                                # flat black where live fields stand
        light[b[1]:b[3], b[0]:b[2]] = 0
    bg, els = Image.fromarray(np.clip(light, 0, 255).astype('uint8')), []
    f = R(21, 700, 80)
    bg = over(bg, lambda c: c.d.text((173.5 * S, 154 * S), '/', font=R(21 * S, 700, 80), fill=WHITE, anchor='mm'))
    m = [i.convert('L') for i in strokes(BLOCKS, 64, 70, 37, 53, 16, WHITE, BK, slope=.19, butt=True).images]
    place(bg, els, HOUR, 14, 105, m, WHITE, LEFT)
    place(bg, els, MINUTE, 10, 175, m, GREEN, LEFT)
    live(bg, els, WEEKDAY, 147, 128, f, GREEN, LEFT)
    live(bg, els, DAY, 169, 154, f, WHITE, RIGHT)
    live(bg, els, MONTH, 178, 154, f, WHITE, LEFT)
    return bg, els


AMBER_, IVORY, SEA_ = (250, 172, 26), (244, 236, 214), (66, 158, 164)
RINGS = ((24, 54, 30, 5, AMBER_), (60, 84, 60, 3.2, IVORY), (60, 118, 90, 4, SEA_))      # bars, outer and inner radius, width, colour


def spoke_ring(c, ring, light):
    n, r1, r0, w, col = ring
    for i in range(n):
        f = light(i)
        if f:
            limb(c, [polar(r1 - w / 2, i * 360 / n), polar(r0 + w / 2, i * 360 / n)], w, dim(col, f))


def spokes(turning):
    c = Canvas(BK)
    colon_dots(c, 120, 131, 138, 1.1, WHITE)
    c.d.text((120 * S, 151 * S), '.', font=R(11 * S, 400), fill=GREY, anchor='mm')
    if not turning:
        spoke_ring(c, RINGS[1], lambda i: .8 if i % 5 else 1)
        spoke_ring(c, RINGS[2], lambda i: .8 if i % 5 else 1)
    bg, els = c.done(), []
    text = []
    f = R(16, 500, 90)
    live(bg, text, HOUR, 117, 135, f, WHITE, RIGHT)
    live(bg, text, MINUTE, 123, 135, f, WHITE, LEFT)
    live(bg, text, DAY, 118, 151, R(11, 400), GREY, RIGHT)
    live(bg, text, MONTH, 122, 151, R(11, 400), GREY, LEFT)
    if turning:
        for show, ring in zip((HOUR, MINUTE, SECOND), RINGS):
            n, h = ring[0], ring[1] + 1
            c = Canvas(BK)
            # clockwise the bars behind the current one come first when going back, so bar 0 is now and bar n - 1 the one before
            spoke_ring(c, ring, lambda i: 1 if i == 0 else max(.14, 1 - ((n - i) / n) ** 1.3))
            text.append(hand(show, Hand(c.done().crop((CX - h, CY - h, CX + h, CY + h)), h)))
        return bg, text
    # small pictures only: the inner ring is the battery, a red bar on the other two shows minute and second
    levels(bg, els, (64, 84, 177, 197), lambda c, v: spoke_ring(c, RINGS[0], lambda i: 1 if i < round(24 * v) else .2))

    def now(r0, r1, w):
        def paint(d, cx, py, k):
            d.rounded_rectangle((cx - w * k, py - r1 * k, cx + w * k, py - r0 * k), radius=w * k, fill=(255, 84, 36))
        return art_hand(r1, 2, paint, 12, BK)
    return bg, els + text + [hand(MINUTE, now(60, 84, 2.8)), hand(SECOND, now(90, 118, 3.2))]


def activity_arcs(ASH=(142, 142, 147), RED_=(255, 84, 32), IN=(250, 250, 252), dot=(255, 226, 206)):
    X, Y = 128, 166
    c = Canvas(BK)
    c.im.paste(ramp((W * S, 90 * S), [(30, 30, 31), (8, 8, 8), BK]), (0, 0)); c.d = ImageDraw.Draw(c.im)
    for r, col in ((53, RED_), (29, IN)):
        limb(c, ring_part(r, 0, 270, X, Y), 22, col)
    c.d.text((26 * S, 42 * S), 'Activity', font=R(19 * S, 500), fill=(226, 226, 228), anchor='lm')
    battery(c, 100, 89, 8, ASH)
    c.ellipse((92, 105, 108, 121), RED_); c.line([(100, 108.5), (100, 113.5), (103.5, 115)], BK, 2)
    shoe(c, 101, 137, 8.5, WHITE)
    colon_dots(c, 169, 36, 47, 2, WHITE)
    bg, els = c.done(), []
    turn = ring_part(77, 0, 270, X, Y)

    def outer(c, v):
        level_line(c, turn, v, 22, ASH, (38, 38, 40))
        for r, col in ((53, RED_), (29, IN)):       # the box covers these two
            limb(c, ring_part(r, 0, 270, X, Y), 22, col)
    levels(bg, els, (X - 89, Y - 89, X + 90, Y + 90), outer)
    f = R(18, 500, 90)
    live(bg, els, BATT_PCT, 88, 89, f, ASH, RIGHT)
    live(bg, els, SECOND, 88, 113, f, RED_, RIGHT)
    live(bg, els, STEPS, 88, 137, f, WHITE, RIGHT)
    f = R(34, 500, 90)
    live(bg, els, HOUR, 165, 42, f, WHITE, RIGHT)
    live(bg, els, MINUTE, 173, 42, f, WHITE, LEFT)

    def now(d, cx, py, k):
        d.ellipse((cx - 5 * k, py - 58 * k, cx + 5 * k, py - 48 * k), fill=dot)
    return bg, els + [hand(SECOND, art_hand(58, 2, now, 14, RED_), X, Y)]


def deep_blue():
    INK, SKY = (8, 34, 44), (84, 214, 240)
    shore = lambda x: 128 + 10 * math.cos((x - 120) / 120 * 1.45)
    c = Canvas(BK)
    top = ramp((W * S, 140 * S), [(66, 206, 238), (96, 226, 248), (84, 220, 246)])
    m = Image.new('L', (W * S, 140 * S), 0)
    ImageDraw.Draw(m).polygon([(0, 0)] + [(x * S, shore(x) * S) for x in range(0, 241, 4)][:-1] + [(W * S, shore(240) * S), (W * S, 0)], fill=255)
    c.im.paste(top, (0, 0), m); c.d = ImageDraw.Draw(c.im)
    for i in range(25):
        y = 46 + 8 * i
        col = INK if y < 128 else dim(SKY, .75)
        n = 11 if i % 6 == 0 else 6
        c.d.line([(236 * S, y * S), ((236 - n) * S, y * S)], fill=col, width=4)
    for i in range(5):
        y = 46 + 48 * i
        c.d.text((221 * S, y * S), str(100 - 25 * i), font=R(12 * S, 600), fill=INK if y < 128 else SKY, anchor='rm')
    # a drop
    c.poly([(66, 25), (71, 34), (61, 34)], (30, 120, 146)); c.ellipse((60.4, 31, 71.6, 42), (30, 120, 146))
    colon_dots(c, 118, 31, 41, 1.9, INK)
    c.d.text((143 * S, 110 * S), 'BPM', font=R(23 * S, 700, 85), fill=INK, anchor='lm')
    f = R(23 * S, 500)
    c.d.text((126 * S, 164 * S), 'KCAL', font=f, fill=SKY, anchor='lm')
    c.d.text((133 * S, 198 * S), '%', font=f, fill=SKY, anchor='lm')
    shoe(c, 84, 245, 11, SKY)
    bg, els = c.done(), []

    def mark(c, v):
        y = 238 - 192 * v
        c.poly([(224, y), (237, y - 7), (237, y + 7)], (255, 122, 40))
    levels(bg, els, (222, 38, 239, 248), mark)

    def days(c, n, name, spec):
        for i, s in enumerate('SMTWTFS'):
            y = 46 + 32 * i
            ink = INK if y < 128 else SKY
            if i == n - 1:
                c.ellipse((6, y - 10, 26, y + 10), ink)
            c.d.text((16 * S, y * S), s, font=R(13 * S, 700), fill=(BK if y > 128 else (110, 228, 250)) if i == n - 1 else ink, anchor='mm')
    week_picture(bg, els, (5, 34, 28, 250), days)
    f = R(27, 600)
    live(bg, els, HOUR, 114, 36, f, INK, RIGHT)
    live(bg, els, MINUTE, 122, 36, f, INK, LEFT)
    live(bg, els, HEART, 140, 97, R(62, 700, 90), INK, RIGHT)
    f = R(25, 500)
    live(bg, els, KCAL, 121, 164, f, SKY, RIGHT)
    live(bg, els, BATT_PCT, 129, 198, f, SKY, RIGHT)
    live(bg, els, STEPS, 101, 245, f, SKY, LEFT)
    return bg, els


def heart_glow():
    X, Y = 112, 112

    def shape_(k):
        return [((X + k * 16 * math.sin(math.radians(i)) ** 3) * 2,
                 (Y - k * (13 * math.cos(math.radians(i)) - 5 * math.cos(math.radians(2 * i)) - 2 * math.cos(math.radians(3 * i)) - math.cos(math.radians(4 * i)))) * 2)
                for i in range(361)]

    def glow(k, width, blur, tall=1.0):
        m = Image.new('L', (W * 2, H * 2), 0)
        d = ImageDraw.Draw(m)
        if width:
            d.line([(a, Y * 2 + (b - Y * 2) * tall) for a, b in shape_(k)], fill=255, width=width * 2, joint='curve')
        else:
            d.polygon([(a, Y * 2 + (b - Y * 2) * tall) for a, b in shape_(k)], fill=255)
        return np.asarray(m.filter(ImageFilter.GaussianBlur(blur * 2))) / 255.0
    y, x = np.mgrid[0:H * 2, 0:W * 2] / 2.0
    im = np.zeros((H * 2, W * 2, 3))
    im += glow(6.6, 0, 20, 1.25)[..., None] * np.array([92, 3, 3])
    im += glow(4.0, 15, 7, 1.2)[..., None] * np.array([150, 18, 8])
    im *= (np.clip(np.minimum.reduce([x, y, W - x, H - y]) / 34, 0, 1) ** 1.3)[..., None]
    calm = Image.new('L', (W, H), 255)
    d = ImageDraw.Draw(calm)
    for b in ((18, 194, 94, 262), (146, 18, 218, 48)):           # black where live numbers stand
        d.rectangle(b, fill=0)
    calm = calm.filter(ImageFilter.MinFilter(17)).filter(ImageFilter.GaussianBlur(6)).resize((W * 2, H * 2), Image.BICUBIC)
    im *= (np.clip((np.asarray(calm) / 255.0 - .06) / .94, 0, 1))[..., None]
    solid = glow(2.25, 0, .5)[..., None]
    r = np.hypot(x - X, y - Y + 4)
    face = np.array([255, 66, 52]) * np.clip(.66 + r / 90, 0, 1)[..., None]
    im = im * (1 - solid) + face * solid
    c = Canvas(BK)
    c.im = Image.fromarray(np.clip(im, 0, 255).astype('uint8')).resize((W * S, H * S), Image.BICUBIC); c.d = ImageDraw.Draw(c.im)
    colon_dots(c, 181, 28, 37, 1.6, WHITE)
    c.d.text((22 * S, 187 * S), 'Current', font=R(17 * S, 600), fill=WHITE, anchor='lm')
    c.d.text((95 * S, 225 * S), 'BPM', font=R(20 * S, 600), fill=(250, 72, 44), anchor='lm')
    c.d.text((74 * S, 252 * S), 'steps today', font=R(14 * S, 500, 85), fill=GREY, anchor='lm')
    bg, els = c.done(), []
    f = R(25, 500, 90)
    live(bg, els, HOUR, 177, 33, f, WHITE, RIGHT)
    live(bg, els, MINUTE, 185, 33, f, WHITE, LEFT)

    def dots(c, n, name, spec):
        for i in range(7):
            q = 3.4 if i == n - 1 else 2.8
            c.ellipse((219 - q, 66 + 11 * i - q, 219 + q, 66 + 11 * i + q), WHITE if i == n - 1 else (112, 100, 100))
    week_picture(bg, els, (214, 61, 224, 138), dots)
    live(bg, els, HEART, 20, 217, R(42, 400, 90), WHITE, LEFT)
    live(bg, els, STEPS, 70, 252, R(14, 500, 85), GREY, RIGHT)
    return bg, els


# the times and values of the photos
FACES16 = [('Yellow Minutes', yellow_minutes, (), dict(hour=9, minute=39, day=8, month=7, weekday=6, batt=100)),
           ('Dot Vortex', dot_vortex, (), dict(hour=10, minute=9, second=33, weekday=4, day=8, heart=68, kcal=257, batt=80)),
           ('Green Bokeh', green_bokeh, (), dict(hour=8, minute=30, weekday=3, day=20, month=2)),
           ('Time Spokes', spokes, (True,), dict(hour=11, minute=41, second=45, day=10, month=11)),
           ('Day Spokes', spokes, (False,), dict(hour=11, minute=41, second=45, day=10, month=11, batt=70)),
           ('Activity Arcs', activity_arcs, (), dict(hour=10, minute=9, second=12, steps=2234, batt=70)),
           ('Deep Blue', deep_blue, (), dict(hour=10, minute=9, heart=88, batt=75)),
           ('Heart Glow', heart_glow, (), dict(hour=10, minute=9, heart=68, weekday=0))]


def make(job):
    i, out = job
    name, fn, args, seen = FACES16[i]
    bg, els = fn(*args)
    assert len(els) <= 15 and all(0 <= e.x < W and 0 <= e.y < H for e in els), (name, len(els))
    _, size = build(bg, els, os.path.join(out, name + '.bin'), pack_bg=True)
    return f'{name:14s} {size:7d} B  elements={len(els):2d}  ' + ('; '.join(misfit(bg, els)) or 'OK'), [
        render(bg, els, s) for s in (dict(SAMPLE, **seen), WIDE, dict(LOW, hour=14, minute=56, second=37))]


if __name__ == '__main__':
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    pick = [i for i, f in enumerate(FACES16) if len(sys.argv) < 3 or any(a in f[0] for a in sys.argv[2:])]
    with ProcessPoolExecutor(min(6, len(pick))) as pool:
        done = list(pool.map(make, [(i, out) for i in pick]))
    sheet = Image.new('RGB', (len(pick) * 250, 3 * 290), (90, 90, 90))
    for i, (line, pics) in enumerate(done):
        print(line)
        for j, p in enumerate(pics):
            sheet.paste(p, (i * 250 + 5, j * 290 + 5))
    sheet.save(os.path.join(out, 'sheet.png'))