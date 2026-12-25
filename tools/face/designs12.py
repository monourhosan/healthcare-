"""27 faces that follow the user's six photos of 25 Dec (round and tall watches), laid out again for this 240 x 280 screen.
python -X utf8 designs12.py <out dir>   (run from tools/face)

Every number is live. What the photos show but this watch cannot know (sleep, active minutes, weather, sunset, music) is
replaced by heart rate, steps, kcal, battery or seconds in the same place. Bars that show progress towards a goal are drawn
without a level, because the watch offers no such value. The editor's own buttons and dots are left out.

"Ring Minutes Turn" and "One Hand Zoom" use a picture as large as the screen as a hand. That is untested on the watch; "Ring
Minutes Still" and "One Hand Dial" are the same faces without it.
Roboto.ttf is Android's own font (Apache licence).
"""
import math, os, sys
from concurrent.futures import ProcessPoolExecutor
from functools import lru_cache
import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont
from facelib import *
import facelib
from designs import Canvas, S
from designs2 import WHITE, dim
from designs4 import F
from designs5 import BK, BAHN, polar, label, lozenge
from designs7 import edge
from designs8 import arc, limb, round_arc
from designs10 import art_hand, soften

facelib.WEEK_ROOM = None
COND = (BAHN, b'SemiBold Condensed')
LIGHT = (BAHN, b'Light Condensed')
GREY = (150, 150, 155)


@lru_cache(None)
def R(size, wght=400, wdth=100, italic=0):
    f = ImageFont.truetype(os.path.join(HERE, 'Roboto.ttf'), size)
    f.set_variation_by_axes([wght, wdth, italic])
    return f


# ---------------------------------------------------------------- live fields on any background

def ramp(size, cols):
    """A colour, or a list of colours from top to bottom, as a picture."""
    if not isinstance(cols, list):
        return Image.new('RGB', size, cols)
    w, h = size
    t = np.linspace(0, len(cols) - 1, h)
    rows = np.stack([np.interp(t, range(len(cols)), [c[i] for c in cols]) for i in range(3)], 1)
    return Image.fromarray(np.repeat(rows[:, None], w, 1).round().astype('uint8'))


def place(bg, els, show, x, y, masks, fg, align=CENTER):
    """Live field of masks (white on black). y is its middle. The cells carry the background found under them, so that
    background must not change from left to right (a flat colour, or a gradient from top to bottom)."""
    w, h = masks[0].size
    n = {STEPS: 5, KCAL: 4, HEART: 3, BATT_PCT: 3}.get(show, 2) if show not in (WEEKDAY, AMPM, BLUETOOTH) else 1
    y -= h // 2
    if n == 1:
        x -= (0, w // 2, w)[align]
        x0 = x
    else:
        x0 = x - (0, w * n // 2, w * n)[align]
    on = bg.crop((x0 + w * n // 2 - w // 2, y, x0 + w * n // 2 - w // 2 + w, y + h))
    ims = []
    for m in masks:
        im = on.copy()
        im.paste(ramp((w, h), fg), (0, 0), m)
        ims.append(im)
    e = by_value(show, x, y, Glyphs(ims)) if n == 1 else digits(show, x, y, Glyphs(ims), align=align)
    e.on, e.span, e.back = on, (x0, n), bg
    els.append(e)
    return e


def masks_of(chars, fnt, pad=(0, 0)):
    return [i.convert('L') for i in text_glyphs(chars, fnt, WHITE, BK, pad=pad).images]


def live(bg, els, show, x, y, fnt, fg, align=CENTER, upper=True, chars=None):
    if show == WEEKDAY:
        names = [n if upper else n.title() for n in WEEK_EN]
        en = masks_of(names, fnt, (1, 1))
        n = int(fnt.size)
        while True:
            cn = text_glyphs(WEEK_CN, F('msyhbd.ttc', n), WHITE, BK)
            if cn.size[0] <= en[0].width and cn.size[1] <= en[0].height + 4:
                break
            n -= 1
        h = max(en[0].height, cn.size[1])
        m = []
        for im in [i.convert('L') for i in cn.images] + en:
            c = Image.new('L', (en[0].width, h), 0)
            ink = im.getbbox()
            at = c.width - ink[2] if align == RIGHT else (c.width - im.width) // 2
            c.paste(im, (at, (h - im.height) // 2))
            m.append(c)
    elif show == AMPM:
        m = masks_of(chars or ['AM', 'PM'], fnt, (1, 0))
    else:
        m = masks_of(DATA_CHARS if show in (STEPS, KCAL, HEART, BATT_PCT) else DIGITS, fnt)
    return place(bg, els, show, x, y, m, fg, align)


def scaled(fnt, gw, gh, zero_w, slope=0.0, one=0):
    """Masks of 0-9 whose 0 is zero_w wide, all gh high in a gw x gh cell, leaning by slope. one moves the narrow 1."""
    k = 4
    zb = fnt.getbbox('0')
    out = []
    for ch in DIGITS:
        b = fnt.getbbox(ch)
        big = Image.new('L', (b[2] - b[0], zb[3] - zb[1]), 0)
        ImageDraw.Draw(big).text((-b[0], -zb[1]), ch, font=fnt, fill=255)
        im = big.resize((round(big.width * zero_w * k / (zb[2] - zb[0])), gh * k), Image.LANCZOS)
        m = Image.new('L', (gw * k, gh * k), 0)
        m.paste(im, ((gw * k - im.width) // 2 + (one * k if ch == '1' else 0), 0))
        if slope:
            m = m.transform(m.size, Image.AFFINE, (1, slope, -slope * gh * k / 2, 0, 1, 0), Image.BICUBIC)
        out.append(m.resize((gw, gh), Image.LANCZOS))
    return out


def pen_paths(w, h):
    """Centre lines of the digits in a w x h box, with round bowls."""
    r, q = w / 2, h * .29
    six = [arc(r, h - q, r, q, 0, 360), [(0, h - q), (0, min(r, q))] + arc(r, min(r, q), r, min(r, q), -90, 62)]
    return [[arc(r, r, r, r, -90, 90) + arc(r, h - r, r, r, 90, 270) + [(0, r)]],
            [[(w * .18, h * .05), (w * .62, 0), (w * .62, h)]],
            [arc(r, r, r, r, -80, 112) + [(0, h), (w, h)]],
            [arc(r, h * .25, r * .94, h * .25, -70, 180), arc(r, h * .75, r, h * .25, 0, 250)],
            [[(w * .66, 0), (0, h * .68), (w, h * .68)], [(w * .76, h * .42), (w * .76, h)]],
            [[(w * .92, 0), (w * .1, 0), (w * .04, h * .48)] + arc(r, h - q, r, q, -52, 245)],
            six,
            [[(0, 0), (w, 0), (w * .32, h)]],
            [arc(r, h * .245, r * .9, h * .245, 0, 360), arc(r, h * .745, r, h * .255, 0, 360)],
            [[(w - x, h - y) for x, y in ln] for ln in six]]


def pen(gw, gh, w, h, widths, butt=False):
    """Digits drawn with a round pen. widths: one width, or several inside each other that switch between ink and paper."""
    k, out = 6, []
    widths = widths if isinstance(widths, tuple) else (widths,)
    ox, oy = (gw - w) / 2, (gh - h) / 2
    for lines in pen_paths(w, h):
        m = Image.new('L', (gw * k, gh * k), 0)
        d = ImageDraw.Draw(m)
        for i, wd in enumerate(widths):
            col = 0 if i % 2 else 255
            for ln in lines:
                pts = [((ox + x) * k, (oy + y) * k) for x, y in ln]
                d.line(pts, fill=col, width=round(wd * k))
                for x, y in pts[1:-1] if butt and ln[0] != ln[-1] else pts:
                    d.ellipse((x - wd * k / 2, y - wd * k / 2, x + wd * k / 2, y + wd * k / 2), fill=col)
        out.append(m.resize((gw, gh), Image.LANCZOS))
    return out


def levels(bg, els, box, paint):
    """Battery picture in 11 steps: paint(canvas, 0.0 .. 1.0) draws on the background, box is cut out."""
    ims = []
    for i in range(11):
        c = Canvas(BK)
        c.im = bg.resize(c.im.size, Image.NEAREST)
        c.d = ImageDraw.Draw(c.im)
        paint(c, i / 10)
        ims.append(c.done().crop(box))
    els.append(by_value(BATTERY, box[0], box[1], Glyphs(ims)))


def mix(a, b, t):
    return tuple(round(p + (q - p) * t) for p, q in zip(a, b))


def over(bg, paint):
    """Draws fixed parts with smooth edges on a finished background."""
    c = Canvas(BK)
    c.im = bg.resize(c.im.size, Image.NEAREST)
    c.d = ImageDraw.Draw(c.im)
    paint(c)
    return c.done()


def ray(deg, inset, r):
    """Where a ray from the middle of the screen meets a rounded rectangle; angles stay those of a clock."""
    a = math.radians(deg)
    dx, dy = math.sin(a), -math.cos(a)
    hw, hh = W / 2 - inset, H / 2 - inset
    lo, hi = 0, 260
    for _ in range(30):
        t = (lo + hi) / 2
        x, y = abs(dx * t), abs(dy * t)
        ex, ey = max(0, x - hw + r), max(0, y - hh + r)
        inside = x <= hw and y <= hh and math.hypot(ex, ey) <= r
        lo, hi = (t, hi) if inside else (lo, t)
    return CX + dx * lo, CY + dy * lo


def turned(c, xy, s, fnt_big, k, col, turn, shadow=None):
    """Text centred on xy, turned clockwise. fnt_big is k times the canvas' 3x size."""
    b = fnt_big.getbbox(s)
    n = int(max(b[2], b[3]) * 1.6)
    m = Image.new('L', (n, n), 0)
    ImageDraw.Draw(m).text(((n - b[2] - b[0]) / 2, (n - b[3] - b[1]) / 2), s, font=fnt_big, fill=255)
    m = m.rotate(-turn, resample=Image.BICUBIC).resize((n // k, n // k), Image.LANCZOS)
    x, y = round(xy[0] * S - m.width / 2), round(xy[1] * S - m.height / 2)
    if shadow:
        c.im.paste(Image.new('RGB', m.size, shadow), (x + 3, y + 3), m)
    c.im.paste(Image.new('RGB', m.size, col), (x, y), m)
    c.d = ImageDraw.Draw(c.im)


# ---------------------------------------------------------------- icons

def shape(c, x, y, s, pts, col, times=1):
    c.poly(soften([(x + a * s, y + b * s) for a, b in pts], times), col)


def flame(c, x, y, s, col):
    shape(c, x, y, s, [(.05, -1), (.42, -.45), (.74, .1), (.66, .66), (.25, 1), (-.25, 1), (-.68, .66), (-.7, .1), (-.42, -.3), (-.18, 0)], col, 2)


def shoe(c, x, y, s, col, on=BK):
    """Trainer with the toe down to the left, laces cut out."""
    def at(a, b):
        a = -a
        return x + (a * .88 + b * .47) * s, y + (b * .88 - a * .47) * s
    pts = [(-1.1, -.5), (-.95, -.62), (-.72, -.42), (-.38, -.42), (-.12, -.74), (.12, -.62), (.42, -.2), (.95, .02), (1.18, .3), (1.12, .52), (-1.1, .52)]
    c.poly([at(a, b) for a, b in soften(pts, 1)], col)
    for a, b in ((.0, -.42), (.2, -.2)):
        c.d.line([(q[0] * S, q[1] * S) for q in (at(a, b), at(a + .22, b - .22))], fill=on, width=3)
    c.d.line([(q[0] * S, q[1] * S) for q in (at(-1.1, .28), at(1.2, .28))], fill=on, width=2)


def battery(c, x, y, s, col):
    c.rect((x - .62 * s, y - .72 * s, x + .62 * s, y + s), col, r=.18 * s)
    c.rect((x - .24 * s, y - s, x + .24 * s, y - .5 * s), col, r=.08 * s)


def walker(c, x, y, s, col):
    c.ellipse((x - .2 * s, y - 1.1 * s, x + .24 * s, y - .66 * s), col)
    limb(c, [(x, y - .42 * s), (x - .02 * s, y + .1 * s)], .38 * s, col)
    limb(c, [(x, y + .1 * s), (x + .22 * s, y + .5 * s), (x + .34 * s, y + s)], .2 * s, col)
    limb(c, [(x - .06 * s, y + .1 * s), (x - .14 * s, y + .55 * s), (x - .4 * s, y + s)], .2 * s, col)
    limb(c, [(x + .1 * s, y - .5 * s), (x + .34 * s, y - .16 * s), (x + .56 * s, y - .02 * s)], .15 * s, col)
    limb(c, [(x - .1 * s, y - .5 * s), (x - .4 * s, y - .22 * s), (x - .42 * s, y + .12 * s)], .15 * s, col)


def hiker(c, x, y, s, col):
    c.ellipse((x + .02 * s, y - 1.12 * s, x + .4 * s, y - .74 * s), col)
    shape(c, x, y, s, [(-.08, -.66), (.24, -.62), (.2, -.1), (.12, .16), (-.22, .1)], col)
    shape(c, x, y, s, [(-.52, -.66), (-.2, -.72), (-.18, -.1), (-.6, -.16)], col)
    limb(c, [(x - .02 * s, y + .08 * s), (x + .26 * s, y + .42 * s), (x + .3 * s, y + .98 * s), (x + .44 * s, y + 1.0 * s)], .17 * s, col)
    limb(c, [(x - .1 * s, y + .08 * s), (x - .26 * s, y + .5 * s), (x - .68 * s, y + .94 * s)], .18 * s, col)
    limb(c, [(x + .14 * s, y - .5 * s), (x + .34 * s, y - .2 * s), (x + .62 * s, y - .24 * s)], .13 * s, col)
    limb(c, [(x + .62 * s, y - .44 * s), (x + .66 * s, y + 1.02 * s)], .05 * s, col)


# ================================================================ photo 1: the green face

def hike():
    MINT, INK = (199, 243, 203), (10, 20, 15)
    c = Canvas(MINT)
    label(c, (203, 112), 'GO!', (BAHN, b'Bold'), 23, INK)
    hiker(c, 202, 160, 27, INK)
    bg, els = c.done(), []
    place(bg, els, HOUR, 6, 70, pen(82, 130, 50, 98, 29, butt=True), INK, LEFT)
    place(bg, els, MINUTE, 6, 207, pen(82, 134, 47, 99, (33, 22, 11)), INK, LEFT)
    return bg, els


def block(col, day=False):
    """The green face on black, without the hiker: only hour, minute and running seconds, all in one colour.
    day adds the weekday above the seconds and day/month below them."""
    X, Y = 204, 140
    c = Canvas(BK)
    for i in range(60):
        x, y = polar(29, i * 6, X, Y)
        q = 1.3 if i % 5 == 0 else .7
        c.ellipse((x - q, y - q, x + q, y + q), dim(col, .75 if i % 5 == 0 else .5))
    bg, els = c.done(), []
    place(bg, els, HOUR, 6, 70, pen(82, 130, 50, 98, 29, butt=True), col, LEFT)
    place(bg, els, MINUTE, 6, 207, pen(82, 134, 47, 99, (33, 22, 11)), col, LEFT)
    place(bg, els, SECOND, X, Y, pen(17, 28, 10.5, 21, 4.4), col)
    if day:
        bold = (BAHN, b'Bold SemiCondensed')
        live(bg, els, WEEKDAY, X, 88, F(bold, 26), col)
        bg = over(bg, lambda c: c.d.text((X * S, 192 * S), '/', font=F(bold, 22 * S), fill=col, anchor='mm'))
        live(bg, els, DAY, X - 5, 192, F(bold, 22), col, RIGHT)
        live(bg, els, MONTH, X + 5, 192, F(bold, 22), col, LEFT)

    def mark(d, cx, py, k):
        d.ellipse((cx - 4 * k, py - 33 * k, cx + 4 * k, py - 25 * k), fill=col)
    return bg, els + [hand(SECOND, art_hand(33, 2, mark, 12, BK), X, Y)]


# ================================================================ photo 2, first row

def stack_hands():
    LEAF, SOFT, LIME = (34, 34, 35), (150, 150, 156), (214, 255, 50)
    c = Canvas(BK)
    c.poly(soften([(-6, 30), (26, 30), (46, 44), (72, 128), (78, 210), (79, 244), (86, 262), (100, 276), (112, 290), (-6, 290)], 3), LEAF)
    c.rect((13, 139, 65, 141), WHITE)
    walker(c, 39, 156, 10, WHITE)
    c.heart(203, 100, 8, WHITE)
    battery(c, 203, 157, 8, WHITE)
    bg, els = c.done(), []
    m = pen(39, 94, 25, 80, 9.5)
    place(bg, els, HOUR, 90, 82, m, WHITE, LEFT)
    place(bg, els, MINUTE, 81, 199, m, [(240, 240, 255), (196, 202, 255), (134, 150, 255)], LEFT)
    live(bg, els, WEEKDAY, 39, 101, R(16), SOFT)
    f = R(18)
    dw = masks_of(DIGITS, f)[0].width
    bg = over(bg, lambda c: c.d.text((39 * S, 122 * S), '/', font=R(18 * S), fill=WHITE, anchor='mm'))
    live(bg, els, DAY, 39 - 4, 122, f, WHITE, RIGHT)
    live(bg, els, MONTH, 39 + 4, 122, f, WHITE, LEFT)
    live(bg, els, STEPS, 39, 176, R(15, 500), WHITE)
    live(bg, els, HEART, 203, 121, R(20), WHITE)
    levels(bg, els, (176, 136, 230, 143), lambda c, v: (limb(c, [(178.5, 139.5), (227.5, 139.5)], 2.6, (84, 84, 88)),
                                                       limb(c, [(178.5, 139.5), (178.5 + 49 * v, 139.5)], 2.6, WHITE)))
    live(bg, els, BATT_PCT, 203, 176, R(15, 500), WHITE)
    core = (150, 150, 150)

    def sec(d, cx, py, k):
        d.rectangle((cx - .9 * k, py - 112 * k, cx + .9 * k, py + 22 * k), fill=LIME)
        for r, col in ((6, (70, 70, 70)), (4.2, (30, 30, 30)), (1.6, LIME)):
            d.ellipse((cx - r * k, py - r * k, cx + r * k, py + r * k), fill=col)
    return bg, els + [hand(HOUR, lozenge(66, 3, 12, WHITE, stem=3, stem_len=16, inner=core, hub=5)),
                      hand(MINUTE, lozenge(100, 3, 12, WHITE, stem=3, stem_len=16, inner=core, hub=5)),
                      hand(SECOND, art_hand(112, 22, sec, 16, BK))]


NIGHT = (8, 8, 8)          # nearly black, but not see-through in a hand
ORANGE = (247, 129, 74)
SERIF = 'LinLibertine_R_G.ttf'


def one_hand(zoom):
    c = Canvas(NIGHT)
    k = 2
    f = F(SERIF, (44 if zoom else 38) * S * k)

    def at(a, d):
        return polar(118 - d, a) if zoom else ray(a, 4 + d, 46)
    for i in range(72):
        a = i * 5
        big = i % 6 == 0
        c.d.line([(x * S, y * S) for x, y in (at(a, 0), at(a, 17 if big else 7))], fill=WHITE, width=(4 if big else 3) * S if big else 3 * S - 2)
    for h in range(1, 13):
        turned(c, at(h * 30, 41 if zoom else 38), str(h), f, k, WHITE, 0)
    bg = c.done()
    if not zoom:
        return bg, [hand(HOUR, art_hand(118, 118, lambda d, cx, py, k: d.rectangle((cx - 1.4 * k, 0, cx + 1.4 * k, py * 3), fill=ORANGE), 8, NIGHT))]
    # The hand is a dark disc over the whole dial with an opening: only the hours next to the line can be seen.
    n, q = 240, 4
    m = Image.new('L', (n * q, n * q), 255)
    d = ImageDraw.Draw(m)
    d.pieslice((-n * q, -n * q, 2 * n * q, 2 * n * q), -90 - 33, -90 + 33, fill=0)
    m = m.resize((n, n), Image.LANCZOS).point(lambda v: 255 if v > 127 else 0)
    im = Image.new('RGB', (n, n), (0, 0, 0))
    im.paste(Image.new('RGB', (n, n), NIGHT), (0, 0), m)
    im.paste(ORANGE, (n // 2 - 1, 0, n // 2 + 2, n))
    return bg, [hand(HOUR, Hand(im, n // 2))]


def carbon():
    ORG, SILVER, BASE = (255, 104, 32), (232, 232, 236), (12, 12, 13)
    rng = np.indices((H * S, W * S))
    weave = ((rng[0] // 5 + rng[1] // 5) % 2) * ((rng[0] % 5) / 5) * 26
    flat = Image.new('L', (W, H), 255)
    d = ImageDraw.Draw(flat)
    for b in ((94, 80, 146, 100), (24, 124, 92, 152), (88, 172, 152, 212), (138, 122, 212, 156)):
        d.rectangle(b, fill=0)
    d.rectangle((0, 0, W, H), outline=0, width=20)
    flat = np.asarray(flat.filter(ImageFilter.GaussianBlur(4)).point(lambda v: max(0, (v - 128) * 2)).resize((W * S, H * S))) / 255
    c = Canvas(BASE)
    c.im = Image.fromarray(np.clip(np.array(BASE)[None, None] + (weave * flat)[..., None], 0, 255).astype('uint8'))
    c.d = ImageDraw.Draw(c.im)
    k = 2
    fs, fl = F((BAHN, b'Light Condensed'), 12 * S * k), F((BAHN, b'SemiBold Condensed'), 37 * S * k)
    for v in range(1, 61):
        x, y = ray(v * 6, 10, 44)
        flip = 90 < v * 6 < 270
        if v % 2 == 0:
            turned(c, (x, y), str(v), fs, k, (176, 176, 180), v * 6 + (180 if flip else 0))
        else:
            c.ellipse((x - .9, y - .9, x + .9, y + .9), (150, 150, 154))
    for h in (12, 1, 2, 4, 5, 6, 7, 8, 10, 11):
        flip = 90 < h * 30 < 270
        turned(c, ray(h * 30, 38, 34), str(h), fl, k, SILVER, h * 30 + (180 if flip else 0), shadow=(70, 70, 74))
    c.poly([(120, 101), (116.5, 107), (123.5, 107)], WHITE)
    c.d.text((120 * S, 113 * S), 'POWER', font=F(LIGHT, 11 * S), fill=(190, 190, 194), anchor='mm')
    c.d.text((120 * S, 204 * S), 'Steps', font=R(11 * S), fill=WHITE, anchor='mm')
    c.rect((142, 127, 180, 151), (34, 34, 36), r=3)
    c.rect((182, 127, 208, 151), (232, 232, 234), r=3)
    for y in (134, 143):
        c.ellipse((57.2, y - 1.4, 60, y + 1.4), ORG)
    bg, els = c.done(), []

    def power(c, v):
        c.rect((82, 78, 158, 99), BASE)
        for i in range(10):
            a = -34 + 4.2 * i if i < 5 else 17.2 + 4.2 * (i - 5)
            c.d.line([(x * S, y * S) for x, y in (polar(56, a), polar(46, a))], fill=WHITE if i < round(v * 10) else (74, 74, 78), width=4)
    levels(bg, els, (82, 78, 158, 101), power)
    live(bg, els, BATT_PCT, 120, 90, F(COND, 17), ORG)
    f = F((BAHN, b'SemiCondensed'), 25)
    live(bg, els, HOUR, 56, 139, f, ORG, RIGHT)
    live(bg, els, MINUTE, 62, 139, f, ORG, LEFT)
    live(bg, els, STEPS, 120, 188, F((BAHN, b'Light SemiCondensed'), 21), (214, 214, 218))
    live(bg, els, WEEKDAY, 161, 139, R(14, 500), WHITE)
    live(bg, els, DAY, 195, 139, R(17, 700, 85), (14, 14, 16))

    def frame(length, w):
        def paint(d, cx, py, k):
            def bar(h, y0, y1, col, tip):
                d.polygon([(cx, y0 * k), (cx + h * k, (y0 + tip) * k), (cx + h * k, y1 * k), (cx - h * k, y1 * k), (cx - h * k, (y0 + tip) * k)], fill=col)
            end = length + 1
            bar(w, 1, end, WHITE, 9)
            bar(w - 2.6, 15, end - 16, (10, 10, 10), 1)
            d.ellipse((cx - 8.5 * k, py - 8.5 * k, cx + 8.5 * k, py + 8.5 * k), fill=(238, 238, 240))
        return art_hand(length, 9, paint, 20, BASE)

    def sec(d, cx, py, k):
        d.rectangle((cx - .8 * k, py - 112 * k, cx + .8 * k, py + 22 * k), fill=ORG)
        for r, col in ((5.2, ORG), (1.8, (20, 20, 20))):
            d.ellipse((cx - r * k, py - r * k, cx + r * k, py + r * k), fill=col)
    return bg, els + [hand(HOUR, frame(62, 4.6)), hand(MINUTE, frame(98, 4.4)), hand(SECOND, art_hand(112, 22, sec, 14, BASE))]


# ================================================================ photo 2, second row

# Square letters of the mountain face, drawn on a 4 x 6 grid.
BLOCKY = {'0': [[(0, 0), (4, 0), (4, 6), (0, 6), (0, 0)]], '1': [[(1.6, 0), (2.6, 0), (2.6, 6)]],
          '2': [[(0, 0), (4, 0), (4, 3), (0, 3), (0, 6), (4, 6)]], '3': [[(0, 0), (4, 0), (4, 6), (0, 6)], [(1, 3), (4, 3)]],
          '4': [[(0, 0), (0, 3.4), (4, 3.4)], [(4, 0), (4, 6)]], '5': [[(4, 0), (0, 0), (0, 3), (4, 3), (4, 6), (0, 6)]],
          '6': [[(4, 0), (0, 0), (0, 6), (4, 6), (4, 3), (0, 3)]], '7': [[(0, 0), (4, 0), (4, 2), (2, 6)]],
          '8': [[(0, 0), (4, 0), (4, 6), (0, 6), (0, 0)], [(0, 3), (4, 3)]], '9': [[(4, 3), (0, 3), (0, 0), (4, 0), (4, 6), (0, 6)]],
          'A': [[(0, 6), (0, 0), (4, 0), (4, 6)], [(0, 3.4), (4, 3.4)]], 'M': [[(0, 6), (0, 0), (5, 0), (5, 6)], [(2.5, 0), (2.5, 3.6)]],
          'P': [[(0, 6), (0, 0), (4, 0), (4, 3.4), (0, 3.4)]], 'S': [[(4, 0), (0, 0), (0, 3), (4, 3), (4, 6), (0, 6)]],
          'U': [[(0, 0), (0, 6), (4, 6), (4, 0)]], 'N': [[(0, 6), (0, 0), (4, 6), (4, 0)]], 'O': [[(0, 0), (4, 0), (4, 6), (0, 6), (0, 0)]],
          'T': [[(0, 0), (4, 0)], [(2, 0), (2, 6)]], 'E': [[(4, 0), (0, 0), (0, 6), (4, 6)], [(0, 3), (3.4, 3)]],
          'W': [[(0, 0), (0, 6), (5, 6), (5, 0)], [(2.5, 6), (2.5, 2.4)]], 'D': [[(0, 0), (3, 0), (4, 1.2), (4, 6), (0, 6), (0, 0)]],
          'H': [[(0, 0), (0, 6)], [(4, 0), (4, 6)], [(0, 3), (4, 3)]], 'F': [[(4, 0), (0, 0), (0, 6)], [(0, 3), (3.4, 3)]],
          'R': [[(0, 6), (0, 0), (4, 0), (4, 3), (0, 3)], [(2, 3), (4, 6)]], 'I': [[(2, 0), (2, 6)]], '/': [[(4, 0), (0, 6)]],
          '%': [[(0, 0), (1.2, 0), (1.2, 1.4), (0, 1.4), (0, 0)], [(4, 0), (0, 6)], [(2.8, 4.6), (4, 4.6), (4, 6), (2.8, 6), (2.8, 4.6)]],
          'K': [[(0, 0), (0, 6)], [(4, 0), (0, 3), (4, 6)]], 'C': [[(4, 0), (0, 0), (0, 6), (4, 6)]], 'L': [[(0, 0), (0, 6), (4, 6)]],
          ':': [[(0, 1.4), (0, 1.5)], [(0, 4.5), (0, 4.6)]], '.': [], '-': []}


def blocky(s, cap, pen_w, k=8, gap=1.0):
    """A word in the square letters, cap pixels high, as a mask."""
    u = (cap - pen_w) / 6
    left = {ch: min([x for ln in BLOCKY[ch] for x, _ in ln] + [9]) if BLOCKY[ch] else 0 for ch in s}
    wide = {ch: max([x for ln in BLOCKY[ch] for x, _ in ln]) - left[ch] if BLOCKY[ch] else 0 for ch in s}
    ux = u * .92
    total = sum(wide[ch] * ux + pen_w for ch in s) + (len(s) - 1) * gap
    m = Image.new('L', (math.ceil(total) * k, math.ceil(cap) * k), 0)
    d = ImageDraw.Draw(m)
    x0 = pen_w / 2
    for ch in s:
        for ln in BLOCKY[ch]:
            p = [((x0 + (x - left[ch]) * ux) * k, (pen_w / 2 + y * u) * k) for x, y in ln]
            for a, b in zip(p, p[1:]):
                n = max(2, int(math.dist(a, b) / 2))
                h = pen_w * k / 2
                for i in range(n + 1):
                    x, y = a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n
                    d.rectangle((x - h, y - h, x + h - 1, y + h - 1), fill=255)
        x0 += wide[ch] * ux + pen_w + gap
    return m.resize((m.width // k, m.height // k), Image.LANCZOS)


def even(ms, room=0):
    w = max(m.width for m in ms) + room
    h = max(m.height for m in ms)
    out = []
    for m in ms:
        c = Image.new('L', (w, h), 0)
        c.paste(m, ((w - m.width) // 2, (h - m.height) // 2))
        out.append(c)
    return out


def mountain():
    sky = [(44, 116, 138), (66, 138, 150), (150, 140, 150), (222, 118, 132), (240, 112, 128), (246, 140, 124)]
    im = Image.new('RGB', (W * S, H * S))
    im.paste(ramp((W * S, 170 * S), sky), (0, 0))
    c = Canvas(BK); c.im = im; c.d = ImageDraw.Draw(im)
    PEACH, SAND = (250, 170, 122), (252, 196, 146)
    c.poly(soften([(-4, 98), (10, 110), (24, 118), (50, 116), (70, 140), (-4, 175)], 2), SAND)
    c.poly(soften([(120, 150), (140, 134), (160, 138), (176, 128), (192, 116), (214, 112), (246, 118), (246, 190), (110, 190)], 2), PEACH)
    c.poly(soften([(150, 160), (176, 142), (200, 132), (222, 126), (246, 130), (246, 190), (140, 190)], 2), SAND)

    def slope(pts, top, bottom):
        """A hill whose colour runs from top to bottom."""
        m = Image.new('L', c.im.size, 0)
        ImageDraw.Draw(m).polygon([(x * S, y * S) for x, y in pts], fill=255)
        y0, y1 = min(p[1] for p in pts), max(p[1] for p in pts)
        g = Image.new('RGB', c.im.size, bottom)
        g.paste(ramp((W * S, int((y1 - y0) * S)), [top, bottom]), (0, int(y0 * S)))
        c.im.paste(g, (0, 0), m); c.d = ImageDraw.Draw(c.im)
    slope([(8, 122), (28, 108), (44, 92), (56, 88), (66, 92), (78, 102), (92, 124), (104, 138), (128, 160), (152, 184), (20, 184)], (134, 82, 124), (182, 88, 122))
    slope([(8, 122), (28, 108), (44, 92), (56, 88), (54, 104), (66, 122), (62, 140), (84, 184), (0, 184)], (86, 66, 118), (72, 62, 112))
    c.poly([(44, 92), (56, 88), (66, 92), (76, 101), (68, 101), (63, 97), (58, 102), (54, 98), (48, 101)], (248, 156, 140))
    slope([(120, 170), (150, 156), (166, 150), (186, 160), (240, 176), (240, 186), (116, 186)], (150, 78, 112), (104, 62, 106))
    slope([(-2, 124), (14, 132), (34, 138), (56, 154), (78, 168), (104, 186), (-2, 186)], (56, 62, 108), (22, 44, 84))
    slope([(242, 126), (226, 142), (206, 156), (184, 166), (146, 186), (242, 186)], (44, 52, 92), (20, 40, 76))

    def tree(x, y, h, col):
        for i in range(5):
            w_ = h * (.07 + .055 * i)
            c.poly([(x, y - h + h * .16 * i), (x + w_, y - h + h * .16 * i + h * .3), (x - w_, y - h + h * .16 * i + h * .3)], col)
        c.poly([(x, y - h), (x + h * .05, y), (x - h * .05, y)], col)
    for x, y, h in ((8, 150, 26), (22, 158, 24), (38, 160, 19), (56, 170, 18), (72, 176, 16), (88, 184, 14)):
        tree(x, y, h, (30, 46, 88))
    for x, y, h in ((234, 154, 44), (220, 160, 34), (206, 166, 28), (192, 172, 22), (178, 178, 17), (164, 184, 13)):
        tree(x, y, h, (22, 40, 76))
    # the lake: a soft mirror right under the shore, then plain dark water for the numbers
    water = ramp((W * S, (H - 184) * S), [(112, 66, 98), (70, 52, 84), (36, 40, 66), (26, 34, 56), (20, 28, 48), (15, 22, 40)])
    c.im.paste(water, (0, 184 * S)); c.d = ImageDraw.Draw(c.im)
    for pts, col in (([(0, 184), (104, 184), (70, 192), (30, 199), (0, 202)], (34, 44, 78)), ([(146, 184), (240, 184), (240, 203), (204, 198), (176, 191)], (30, 40, 72)),
                     ([(112, 185), (140, 185), (132, 190), (118, 190)], (170, 92, 116))):
        c.poly(pts, col)
    battery(c, 44, 214, 8, WHITE); c.heart(120, 212, 9, WHITE); flame(c, 196, 214, 9, WHITE)
    c.d.line([(x * S, y * S) for x, y in ((112, 213), (117, 213), (119, 209), (122, 217), (124, 213), (128, 213))], fill=(36, 40, 66), width=4)
    bg, els = c.done(), []

    def word(s, cx, cy, cap, pw):
        m = blocky(s, cap, pw)
        bg.paste(Image.new('RGB', m.size, WHITE), (round(cx - m.width / 2), cy - m.height // 2), m)
    place(bg, els, AMPM, 120, 20, even([blocky(s, 12, 2.8) for s in ('AM', 'PM')]), WHITE)
    big = even([blocky(ch, 36, 7.2) for ch in DIGITS], 3)
    gw = big[0].width
    word(':', 120, 54, 36, 7.2)
    place(bg, els, HOUR, 120 - 8 - 2 * gw, 54, big, WHITE, LEFT)
    place(bg, els, MINUTE, 120 + 8, 54, big, WHITE, LEFT)
    small = even([blocky(ch, 13, 2.8) for ch in DIGITS], 1)
    sw = small[0].width
    en = even([blocky(n, 13, 2.8) for n in WEEK_EN])
    cn = even([i.convert('L') for i in text_glyphs(WEEK_CN, F('msyhbd.ttc', 14), WHITE, BK).images])
    both = even(cn + en)
    x = 120 - (both[0].width + 8 + 4 * sw + 11) // 2
    place(bg, els, WEEKDAY, x, 87, both, WHITE, LEFT); x += both[0].width + 8
    place(bg, els, DAY, x, 87, small, WHITE, LEFT); x += 2 * sw
    word('/', x + 5, 87, 13, 2.8)
    place(bg, els, MONTH, x + 11, 87, small, WHITE, LEFT)
    data = small + [Image.new('L', small[0].size, 0)] * 4
    word('%', 44 + 3 * sw // 2, 236, 13, 2.4)
    place(bg, els, BATT_PCT, 44 + 3 * sw // 2 - 6, 236, data, WHITE, RIGHT)
    place(bg, els, HEART, 120, 236, data, WHITE)
    place(bg, els, KCAL, 196, 236, data, WHITE)
    word('STEPS', 88, 260, 13, 2.8)
    place(bg, els, STEPS, 118, 260, data, WHITE, LEFT)
    return bg, els


def rings(turning):
    INK, MARK = (176, 176, 178), (150, 150, 152)
    fo, fi, k = R(18 * S * 2), R(17 * S * 2), 2
    els = []
    if turning:
        bg = Image.new('RGB', (W, H), BK)

        def wheel(size, r_num, r_tick, fnt, long_, short):
            c = Canvas(BK)
            for v in range(60):
                a = 90 - v * 6
                p, q = polar(r_tick, a), polar(r_tick - (long_ if v % 5 == 0 else short), a)
                c.d.line([(x * S, y * S) for x, y in (p, q)], fill=MARK, width=5 if v % 5 == 0 else 3)
                if v % 5 == 0:
                    turned(c, polar(r_num, a), f'{v:02d}', fnt, k, INK, a - 90)
            h = size // 2
            return Hand(c.done().crop((CX - h, CY - h, CX + h, CY + h)), h)
        els += [hand(MINUTE, wheel(172, 61, 85, fi, 8, 5)), hand(SECOND, wheel(240, 99, 119, fo, 8, 5))]
        c = Canvas(BK)
    else:
        c = Canvas(BK)
        for v in range(60):
            for r_of, base, r_num in ((lambda a, d: ray(a, 1 + d, 44), 30, 23), (lambda a, d: polar(85 - d, a), 37, 24)):
                a = 90 - (v - base) * 6
                p, q = r_of(a, 0), r_of(a, 8 if v % 5 == 0 else 5)
                c.d.line([(x * S, y * S) for x, y in (p, q)], fill=MARK, width=5 if v % 5 == 0 else 3)
                if v % 5 == 0 and not (base == 37 and v in (35, 40)) and v != base:
                    turned(c, r_of(a, r_num), f'{v:02d}', fo if base == 30 else fi, k, INK, 0)
    c.d.rounded_rectangle([v * S for v in (153, 118, 300, 162)], radius=22 * S, fill=BK, outline=INK, width=2 * S)
    for i in range(-2, 3):
        a = 90 + i * 6
        c.d.line([(x * S, y * S) for x, y in (polar(85, a), polar(80, a))], fill=(110, 110, 112), width=3)
    pic = c.done()
    if turning:
        els.append(fixed(153, 118, pic.crop((153, 118, 240, 162))))
    else:
        bg = pic
    live(pic, els, HOUR, 119, 140, R(54, 600), WHITE)
    live(pic, els, MINUTE, 181, 140, R(24, 600), WHITE)
    live(pic, els, SECOND, 218, 140, R(18), INK)
    return bg, els


def red_ring():
    RED = (205, 58, 28)
    pts = [p[:2] for p in edge(720, 15, 52)]
    path = pts[8:624]
    c = Canvas(BK)
    for y in (110, 129):
        c.ellipse((121.6, y - 3.4, 128.4, y + 3.4), WHITE)
    bg, els = c.done(), []

    def ring(c, v):
        cut = round((len(path) - 1) * (1 - v))
        for part, col in ((path[cut:], RED), (path[:cut + 1], WHITE)):
            if len(part) > 1:
                limb(c, part, 10, col)
    levels(bg, els, (0, 0, W, H), ring)
    f = R(58, 600, 90)
    live(bg, els, HOUR, 118, 119, f, WHITE, RIGHT)
    live(bg, els, MINUTE, 132, 119, f, WHITE, LEFT)
    live(bg, els, AMPM, 41, 101, R(12), RED)
    return bg, els


# ================================================================ photo 3: the red planet

def planet():
    y, x = np.mgrid[0:H * 2, 0:W * 2] / 2.0
    stops = [(0, (196, 30, 26)), (70, (214, 24, 34)), (120, (176, 16, 40)), (170, (112, 14, 50)), (215, (66, 14, 62)), (280, (34, 10, 52))]
    base = np.stack([np.interp(y, [s[0] for s in stops], [s[1][i] for s in stops]) for i in range(3)], -1)
    # keep the picture even from left to right where live numbers stand
    calm = np.zeros((H, W), 'uint8')
    for x0, y0, x1, y1 in ((98, 46, 206, 122), (142, 206, 206, 232), (44, 226, 108, 252)):
        calm[y0:y1, x0:x1] = 255
    calm = Image.fromarray(calm).filter(ImageFilter.MaxFilter(33)).filter(ImageFilter.GaussianBlur(7)).resize((W * 2, H * 2), Image.BICUBIC)
    calm = 1 - np.clip(np.asarray(calm) / 255.0 * 1.06, 0, 1)
    calm = calm * calm * (3 - 2 * calm)
    u, v = x * .94 - y * .34, x * .34 + y * .94
    wave = np.sin(v / 9 + 1.6 * np.sin(u / 34) + .8 * np.sin(u / 13 + v / 21)) + .7 * np.sin(v / 21 - 1.2 * np.sin(u / 47 + 1))
    tone = np.select([wave > 1.0, wave > .25, wave > -.6], [1.22, 1.06, .9], .66)
    base = base * (1 + (tone - 1) * calm)[..., None]
    for bx, by, rx, ry, add in ((84, 168, 21, 9, 60), (158, 164, 24, 11, 58), (62, 186, 15, 7, 42), (120, 188, 12, 5, 40), (30, 150, 10, 7, 44), (22, 196, 7, 13, 40),
                                (196, 186, 13, 5, 44), (56, 84, 24, 12, 26)):
        s = ((x - bx) * .97 + (y - by) * -.24) / rx, ((x - bx) * .24 + (y - by) * .97) / ry
        base += (np.clip((1 - s[0] ** 2 - s[1] ** 2) * 6, 0, 1) * calm)[..., None] * np.array([add, add * .1, add * .2])
    r = np.hypot(x - 104, y - 152)
    glow = np.clip((r - 132) / 20, 0, 1) ** 2 * np.clip((x - y * .75 + 20) / 130, 0, 1)
    glow = glow * np.maximum(calm, .0)
    base = base * (1 - glow[..., None]) + np.array([255, 150, 44]) * glow[..., None]
    space = np.clip((r - 152) * 1.2, 0, 1)[..., None]
    base = base * (1 - space) + np.array([12, 8, 16]) * space
    bg = Image.fromarray(np.clip(base, 0, 255).astype('uint8')).resize((W, H), Image.LANCZOS)
    PALE = (240, 220, 226)

    def marks(c):
        for px, py, pr in ((40, 60, 2.6), (74, 34, 1.6), (62, 140, 1.8), (34, 128, 1.3), (70, 208, 1.4), (132, 214, 1.2), (118, 142, 1.5), (212, 150, 2.4),
                           (206, 158, 1.5), (222, 218, 1.6), (92, 154, 1.3), (128, 36, 1.8)):
            c.ellipse((px - pr, py - pr * .8, px + pr, py + pr * .8), (255, 150, 140))
        for cy in (87, 101):
            c.ellipse((149, cy - 2, 153, cy + 2), PALE)
        battery(c, 154, 219, 9, PALE)
        c.poly([(155.5, 212.5), (151, 220.5), (153.6, 220.5), (152.4, 226), (157, 218.4), (154.4, 218.4)], (60, 14, 58))
        c.heart(58, 238, 7.5, PALE)
    bg, els = over(bg, marks), []
    f = pen(23, 34, 15.5, 29, 3.3)
    place(bg, els, HOUR, 101, 95, f, PALE, LEFT)
    place(bg, els, MINUTE, 155, 95, f, PALE, LEFT)
    live(bg, els, WEEKDAY, 152, 62, R(23), PALE, upper=False)
    live(bg, els, BATT_PCT, 167, 219, R(18), PALE, LEFT)
    live(bg, els, HEART, 71, 239, R(18), PALE, LEFT)
    return bg, els


# ================================================================ photo 4: the blue swirl

def swirl():
    X, Y, RED = 85, 132, (240, 26, 62)
    y, x = np.mgrid[0:H * 3, 0:W * 3] / 3.0
    r, th = np.hypot(x - X, y - Y), np.arctan2(x - X, Y - y)
    keys = [-180, -120, -60, 0, 50, 90, 140, 180]
    cols = [(24, 130, 235), (16, 120, 150), (20, 140, 170), (48, 168, 240), (52, 110, 250), (54, 72, 240), (28, 84, 190), (24, 130, 235)]
    hue = np.stack([np.interp(np.degrees(th), keys, [c[i] for c in cols]) for i in range(3)], -1)
    lum = np.zeros_like(r)
    n = 9
    for i in range(n):
        f = i / n * math.pi / 2 * .55
        out = 70 + 8 * np.cos(4 * (th - f - .5))
        inn = 60.5 - 1.5 * np.cos(4 * (th - f - .5))
        lum += np.clip((out - r) * 1.5, 0, 1) * np.clip((r - inn) * 1.5, 0, 1) * (.45 + .55 * i / n)
        lum += np.exp(-((out - r) / .55) ** 2) * 1.5
    im = hue * np.clip(lum / 5.6, 0, 1.25)[..., None]
    im += np.array([20, 90, 120]) * (np.exp(-np.abs(r - 72) / 13) * .32 * (r > 60))[..., None]
    im[(r < 59)] = 0
    c = Canvas(BK)
    c.im = Image.fromarray(np.clip(im, 0, 255).astype('uint8')); c.d = ImageDraw.Draw(c.im)
    panel = (14, 17, 22)
    for y0, y1 in ((62, 113), (170, 211)):
        c.rect((164, y0, 236, y1), panel, r=6)
    c.poly([(114, 9), (126, 9), (120, 17)], (170, 170, 174))
    c.rect((133, 27, 150, 43), WHITE, r=3); c.rect((135.5, 32, 147.5, 40.5), BK)
    for qx in (137, 146):
        c.rect((qx - 1, 24, qx + 1, 29), WHITE)
    round_arc(c, 17, -150, 150, 3.4, (92, 92, 96), 212, 88); round_arc(c, 17, 60, 150, 3.4, WHITE, 212, 88)
    c.heart(212, 87, 6, (232, 232, 234))
    c.d.text((201 * S, 203 * S), 'STEPS', font=R(11 * S, 600, 90), fill=(200, 200, 204), anchor='mm')
    flame(c, 42, 232, 8, (255, 186, 20))
    c.poly([(120, 260), (112, 268), (128, 268)], RED)
    for px, py in ((22, 66), (12, 128), (18, 196), (60, 42), (176, 48), (228, 128), (222, 226)):
        c.ellipse((px - 1, py - 1, px + 1, py + 1), (150, 160, 170))
    bg, els = c.done(), []
    place(bg, els, HOUR, X, 111, scaled(R(200, 900, 100), 41, 42, 39), WHITE)
    place(bg, els, MINUTE, X - 1, 154, pen(39, 42, 29, 38, 3.2), WHITE)
    live(bg, els, AMPM, 136, 134, R(11, 600), WHITE, chars=['A', 'P'])
    live(bg, els, WEEKDAY, 129, 36, R(17, 600, 75), RED, RIGHT)
    live(bg, els, HEART, 194, 73, R(17, 700, 75), RED, RIGHT)
    wide = scaled(R(200, 900, 100), 26, 21, 25)
    place(bg, els, DAY, 201, 129, wide, WHITE)
    live(bg, els, WEEKDAY, 201, 153, R(18, 600), WHITE)
    live(bg, els, STEPS, 201, 185, R(18, 500, 80), RED)
    live(bg, els, KCAL, 54, 233, R(15, 600), WHITE, LEFT)
    live(bg, els, BATT_PCT, 120, 234, R(15, 800), RED)

    def dots(c, v):
        for i in range(5):
            q = v * 5 - i
            col = (255, 196, 24) if q >= 1 else mix((60, 50, 30), (255, 196, 24), max(0, q))
            c.ellipse((100 + 10 * i - 3, 247, 100 + 10 * i + 3, 253), col)
    levels(bg, els, (95, 245, 145, 255), dots)
    return bg, els


# ================================================================ photo 5 and 6: tall watch, info brick

def simple(col):
    bg, els = Image.new('RGB', (W, H), BK), []
    m = pen(72, 106, 57, 98, 4.6)
    place(bg, els, HOUR, 18, 76, m, col, LEFT)
    place(bg, els, MINUTE, 18, 200, m, col, LEFT)
    live(bg, els, WEEKDAY, 203, 122, R(20), WHITE)
    live(bg, els, DAY, 203, 152, R(37, 200), col)
    return bg, els


def brick(top, low, ico, bar, gauge_, sec):
    DISC, TRACK = (32, 35, 38), (66, 67, 70)
    c = Canvas(BK)
    A, B, r = (190, 53), (190, 137), 38
    for x, y in (A, B):
        c.ellipse((x - r, y - r, x + r, y + r), DISC)
    if sec == 'pie':
        for i in range(12):
            x, y = polar(33, i * 30, *A)
            c.ellipse((x - .8, y - .8, x + .8, y + .8), (200, 200, 204))
    rows = (197, 224, 251)
    shoe(c, 24, rows[0], 9.5, ico[0]); c.heart(24, rows[1] - 1, 8, ico[1]); flame(c, 24, rows[2] - 1, 9, ico[2])
    for y in rows:
        n = 60
        for i in range(n + 1):
            x = 108 + 114 * i / n
            c.ellipse((x - 4, y - 4, x + 4, y + 4), mix(bar[0], bar[1], i / n * 1.4) if i / n * 1.4 < 1 else mix(bar[1], TRACK, min(1, (i / n * 1.4 - 1) * 2.5)))
    battery(c, B[0], B[1] + 29, 6, WHITE if sec == 'pie' else gauge_[0])
    bg, els = c.done(), []
    f = scaled(R(300, 600), 63, 76, 57, one=3)
    place(bg, els, HOUR, 12, 56, f, top, LEFT)
    place(bg, els, MINUTE, 12, 142, f, low, LEFT)

    def gauge(c, v):
        for lo, hi, on in ((v, 1, False), (0, v, True)):
            for i in range(int(lo * 140), int(hi * 140) + 1):
                if on and v == 0:
                    break
                x, y = polar(33.5, 205 + 310 * i / 140, *B)
                c.ellipse((x - 3.2, y - 3.2, x + 3.2, y + 3.2), mix(gauge_[0], gauge_[1], i / 140 / max(v, .1)) if on else TRACK)
    levels(bg, els, (B[0] - 38, B[1] - 38, B[0] + 39, B[1] + 39), gauge)
    live(bg, els, BATT_PCT, B[0], B[1] - 1, R(22, 500), WHITE)
    for show, y in ((STEPS, rows[0]), (HEART, rows[1]), (KCAL, rows[2])):
        live(bg, els, show, 41, y, R(19, 500), WHITE, LEFT)
    if sec == 'pie':
        # seconds: a shaded fan that turns round the disc, with the number in the middle
        q, n = 6, 64
        fan = Image.new('RGB', (n * q, n * q), BK)
        d = ImageDraw.Draw(fan)
        for i in range(103):
            a = -205 + 2 * i
            d.pieslice((q, q, n * q - q, n * q - q), a - 90, a - 87.5, fill=mix(gauge_[1], gauge_[0], i / 102))
        d.ellipse([v * q for v in (n / 2 - 14, n / 2 - 14, n / 2 + 14, n / 2 + 14)], fill=BK)
        fan = fan.resize((n, n), Image.LANCZOS)
        px = fan.load()
        for yy in range(n):
            for xx in range(n):
                if sum(px[xx, yy]) < 150:
                    px[xx, yy] = (0, 0, 0)
        live(bg, els, SECOND, A[0], A[1], R(18, 500), WHITE)
        els.append(hand(SECOND, Hand(fan, n // 2), *A))
    else:
        # seconds: the photo's play sign turns round the disc
        def tri(d, cx, py, k):
            d.polygon([(cx, py - 25 * k), (cx + 10 * k, py - 7 * k), (cx - 10 * k, py - 7 * k)], fill=top)
        live(bg, els, SECOND, A[0], A[1], R(10, 500), WHITE)
        els.append(hand(SECOND, art_hand(28, 4, tri, 24, DISC), *A))
    return bg, els


def dynamic(cols, ico):
    WHITISH = [(226, 226, 226), (200, 200, 200)]
    c = Canvas(BK)
    shoe(c, 54, 236, 10, ico); c.heart(120, 236, 9, ico); battery(c, 186, 237, 8, ico)
    c.d.text((112 * S, 25 * S), ',', font=R(20 * S), fill=ico, anchor='mm')
    c.d.text((152 * S, 24 * S), '/', font=R(20 * S), fill=ico, anchor='mm')
    c.d.text((207 * S, 257 * S), '%', font=R(17 * S, 500), fill=ico, anchor='mm')
    bg, els = c.done(), []
    m = scaled(R(300, 900, 75), 75, 91, 61, .19, one=7)
    place(bg, els, HOUR, 22, 84, m, cols, LEFT)
    place(bg, els, MINUTE, 60, 177, m, WHITISH, LEFT)
    live(bg, els, WEEKDAY, 110, 24, R(20), ico, RIGHT, upper=False)
    live(bg, els, DAY, 147, 24, R(20), ico, RIGHT)
    live(bg, els, MONTH, 157, 24, R(20), ico, LEFT)
    f = R(17, 500)
    live(bg, els, STEPS, 54, 257, f, ico)
    live(bg, els, HEART, 120, 257, f, ico)
    live(bg, els, BATT_PCT, 199, 257, f, ico, RIGHT)
    return bg, els


GOLD, PINK = (250, 200, 108), (252, 208, 218)
SILVER, VIOLET, AMBER = (176, 190, 198), (190, 164, 244), (250, 166, 26)
FACES = [('Hike Mint', hike, ()), ('Stack Hands', stack_hands, ()), ('One Hand Dial', one_hand, (False,)), ('One Hand Zoom', one_hand, (True,)),
         ('Carbon Sport', carbon, ()), ('Mountain Lake', mountain, ()), ('Ring Minutes Still', rings, (False,)),
         ('Ring Minutes Turn', rings, (True,)), ('Red Ring', red_ring, ()), ('Red Planet', planet, ()), ('Swirl Blue', swirl, ()),
         ('Simple Gold', simple, (GOLD,)), ('Simple Pink', simple, (PINK,)),
         ('Info Brick Grey', brick, (SILVER, WHITE, (SILVER,) * 3, ((250, 250, 250), (130, 130, 132)), ((250, 250, 250), (140, 142, 144)), 'pie')),
         ('Info Brick Violet', brick, (VIOLET, WHITE, (VIOLET,) * 3, (VIOLET, (100, 78, 206)), (VIOLET, (104, 82, 210)), 'pie')),
         ('Info Brick Orange', brick, (AMBER, WHITE, (AMBER, (150, 146, 130), (40, 104, 190)), ((40, 104, 190), AMBER), (AMBER, (40, 104, 190)), 'play')),
         ('Dynamic Green', dynamic, ([(166, 226, 72), (76, 158, 38)], (118, 190, 56))),
         ('Dynamic Blue', dynamic, ([(94, 172, 250), (74, 118, 208)], (92, 152, 228))),
         ('Block Mint', block, ((170, 250, 180),)), ('Block Cyan', block, ((40, 215, 255),)), ('Block Orange', block, ((255, 136, 20),)),
         ('Block Pink', block, ((255, 72, 160),)), ('Block Yellow', block, ((255, 226, 30),)),
         ('Block Day Mint', block, ((170, 250, 180), True)), ('Block Day Cyan', block, ((40, 215, 255), True)),
         ('Block Day Pink', block, ((255, 72, 160), True)), ('Block Day Yellow', block, ((255, 226, 30), True))]

# the times and values of the photos, then the widest and the narrowest values
PHOTO = [dict(hour=h, minute=m, second=s, weekday=w, day=d, month=mo, batt=b, heart=hr, steps=st, kcal=kc) for h, m, s, w, d, mo, b, hr, st, kc in (
    (10, 8, 30, 1, 18, 10, 80, 72, 3457, 350), (10, 9, 35, 1, 18, 10, 70, 68, 5120, 350), (11, 34, 0, 1, 18, 10, 80, 72, 3457, 350),
    (11, 34, 0, 1, 18, 10, 80, 72, 3457, 350), (10, 8, 38, 3, 28, 12, 95, 72, 2400, 350), (10, 9, 0, 6, 28, 1, 86, 74, 8436, 326),
    (15, 37, 30, 1, 18, 10, 80, 72, 3457, 350), (15, 37, 30, 1, 18, 10, 80, 72, 3457, 350), (10, 8, 30, 1, 18, 10, 83, 72, 3457, 350),
    (12, 16, 30, 5, 18, 10, 90, 72, 3457, 350), (10, 8, 30, 6, 28, 12, 100, 89, 3457, 350), (10, 8, 30, 6, 28, 12, 100, 89, 3457, 350),
    (10, 8, 30, 6, 28, 12, 100, 89, 3457, 350), (10, 8, 34, 6, 28, 12, 100, 78, 3457, 350), (10, 8, 34, 6, 28, 12, 100, 78, 3457, 350),
    (5, 50, 15, 6, 28, 12, 33, 78, 1643, 56), (10, 8, 30, 6, 28, 12, 100, 89, 3457, 350), (10, 8, 30, 6, 28, 12, 100, 89, 3457, 350))] + [dict(SAMPLE)] * 9
WIDE = dict(SAMPLE, hour=20, minute=48, second=8, weekday=3, day=28, month=10, heart=188, steps=28888, kcal=1888, batt=100, ampm=1)
LOW = dict(SAMPLE, hour=7, minute=31, second=50, weekday=5, day=6, month=2, heart=58, steps=40, kcal=3, batt=15)


def misfit(bg, els):
    """Fields that would show as a box, leave the screen or cover each other, at their widest values."""
    out, boxes = [], []
    for e in els:
        if not hasattr(e, 'on'):
            continue
        (x0, n), (w, h) = e.span, e.glyphs.size
        if x0 < 0 or e.y < 0 or x0 + n * w > W or e.y + h > H:
            out.append(f'{e.show} off screen {x0}..{x0 + n * w}, {e.y}..{e.y + h}')
        for i in range(n):
            d = ImageChops.difference(e.back.crop((x0 + i * w, e.y, x0 + i * w + w, e.y + h)), e.on).convert('RGB').getextrema()
            if max(v[1] for v in d) > 12:
                out.append(f'{e.show} cell {i} box {[v[1] for v in d]}')
                break
        for s, b in boxes:
            if x0 < b[2] and b[0] < x0 + n * w and e.y < b[3] and b[1] < e.y + h:
                out.append(f'{e.show} over {s}')
        boxes.append((e.show, (x0, e.y, x0 + n * w, e.y + h)))
        # corners of the screen are round: nothing outside a radius of 42
        for cx, cy in () if sum(e.on.getpixel((0, 0))) > 600 else ((x0, e.y), (x0 + n * w, e.y), (x0, e.y + h), (x0 + n * w, e.y + h)):
            dx, dy = max(42 - cx, cx - (W - 42), 0), max(42 - cy, cy - (H - 42), 0)
            if dx and dy and math.hypot(dx, dy) > 44:
                out.append(f'{e.show} in the corner'); break
    return out


def make(job):
    i, out = job
    name, fn, args = FACES[i]
    bg, els = fn(*args)
    assert len(els) <= 15 and all(0 <= e.x < W and 0 <= e.y < H for e in els), (name, len(els))
    _, size = build(bg, els, os.path.join(out, name + '.bin'), pack_bg=True)
    pics = [render(bg, els, dict(SAMPLE, **PHOTO[i])), render(bg, els, WIDE), render(bg, els, LOW)]
    pics[0].save(os.path.join(out, name + '.png'))
    return name, size, len(els), misfit(bg, els), pics


if __name__ == '__main__':
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    pick = [i for i, f in enumerate(FACES) if len(sys.argv) < 3 or any(a in f[0] for a in sys.argv[2:])]
    with ProcessPoolExecutor(min(6, len(pick))) as pool:
        done = list(pool.map(make, [(i, out) for i in pick]))
    for part in range(0, len(done), 6):
        sheet = Image.new('RGB', (6 * 250, 3 * 290), (90, 90, 90))
        for k, (name, size, n, warn, pics) in enumerate(done[part:part + 6]):
            print(f'{name:20s} {size:7d} B  elements={n:2d}  ' + ('OK' if not warn else 'CHECK ' + '; '.join(warn)))
            for j, p in enumerate(pics):
                sheet.paste(p, (k * 250 + 5, j * 290 + 5))
        sheet.save(os.path.join(out, f'sheet{part // 6 + 1}.png'))
