"""30 more variants of two of the user's favourites, Red Outline and Green Bokeh: five new layouts of each, in three colours each.
python -X utf8 designs23.py <out dir> [name part ...]   (run from tools/face)

Outline Echo, Outline Neon, Outline Fill, Outline Shadow, Outline Lean; Bokeh Tall, Bokeh Right, Bokeh Rise, Bokeh Ring, Bokeh Mix.
Every number is live.
"""
from designs22 import *

GRN = (42, 240, 92)


# ================================================================ Red Outline

def outline_echo(col, line):
    """A solid hour; the minute is an outline with a second one inside it."""
    c = Canvas(BK); row_icons(c, 246, col)
    bg, els = c.done(), []
    p = tall_paths(33, 152, 19, hook=.98)
    m = drawn(p, 54, 174, 33, 152, 19)
    a, b, d = (hollow(p, 54, 174, 33, 152, 19, q) for q in (2, 5, 7))
    place(bg, els, HOUR, 11, 112, m, col, LEFT)
    e = place(bg, els, MINUTE, 121, 112, m, line, LEFT)
    fill(e, a, BK); fill(e, b, col); fill(e, d, BK)
    row(bg, els, 246, col)
    return bg, els


def outline_neon(hour, minute):
    """Outlines that glow like neon tubes. The glow ends inside each cell, so cells beside each other don't cut it."""
    c = Canvas(BK); row_icons(c, 248, minute)
    bg, els = c.done(), []
    p = tall_paths(26, 164, 15, hook=.98)
    m, inner = drawn(p, 56, 200, 26, 164, 15), hollow(p, 56, 200, 26, 164, 15, 2.6)
    glow = []
    for a, b in zip(m, inner):
        tube = ImageChops.subtract(a, b)
        g = np.asarray(tube.filter(ImageFilter.GaussianBlur(3.6))).astype(float) * 1.5
        x, y = np.minimum(np.arange(56), 55 - np.arange(56)), np.minimum(np.arange(200), 199 - np.arange(200))
        g *= np.clip(x / 6, 0, 1)[None] * np.clip(y / 6, 0, 1)[:, None]
        glow.append((tube, Image.fromarray((np.clip(g, 0, 150) // 18 * 18).astype('uint8'))))     # few levels: smaller file
    for show, x, col in ((HOUR, 7, hour), (MINUTE, 121, minute)):
        e = place(bg, els, show, x, 122, [q for _, q in glow], col, LEFT)
        for im, (tube, _) in zip(e.glyphs.images, glow):
            im.paste(mix(col, WHITE, .45), (0, 0, *im.size), tube)
    row(bg, els, 248, minute)
    return bg, els


def outline_fill(col, line):
    """Numerals filled up to the middle, as if with paint."""
    c = Canvas(BK); row_icons(c, 246, col)
    bg, els = c.done(), []
    p = tall_paths(33, 152, 17, hook=.98)
    m, inner = drawn(p, 54, 174, 33, 152, 17), hollow(p, 54, 174, 33, 152, 17, 2.2)
    top = [i.copy() for i in inner]
    for i in top:
        i.paste(0, (0, 92, *i.size))
    low = [ImageChops.subtract(a, b) for a, b in zip(inner, top)]
    for show, x, a, b in ((HOUR, 11, line, col), (MINUTE, 121, col, line)):
        e = place(bg, els, show, x, 112, m, a, LEFT)
        fill(e, top, BK); fill(e, low, b)
    row(bg, els, 246, col)
    return bg, els


def outline_shadow(col, line):
    """Solid numerals with their outline printed a little beside them."""
    c = Canvas(BK); row_icons(c, 252, col)
    bg, els = c.done(), []
    m, inner = slanted(94, 100, 74, 0, 5, line=2)
    rim = []
    for a, b in zip(m, inner):
        t = Image.new('L', (94, 108), 0)
        t.paste(ImageChops.subtract(a, b), (5, 7))
        rim.append(t)
    solid = []
    for a in m:
        t = Image.new('L', (94, 108), 0)
        t.paste(a, (-3, 1))
        solid.append(t)
    for show, y, a, b in ((HOUR, 66, col, line), (MINUTE, 177, line, col)):
        e = place(bg, els, show, 120, y, rim, b)
        fill(e, solid, a)
    row(bg, els, 252, col)
    return bg, els


def outline_lean(col, line):
    """Tall numerals leaning forward, the minute in outline."""
    c = Canvas(BK); row_icons(c, 246, col)
    bg, els = c.done(), []
    m, inner = slanted(57, 176, 40, .1, 4, line=2.2)
    place(bg, els, HOUR, 118, 116, m, col, RIGHT)
    fill(place(bg, els, MINUTE, 120, 116, m, line, LEFT), inner, BK)
    row(bg, els, 246, col)
    return bg, els


# ================================================================ Green Bokeh

def shine(spots, keep):
    """Soft discs of light (x, y, radius, colour, strength); those that would touch a box of keep are left out."""
    light = np.zeros((H, W, 3))
    yy, xx = np.mgrid[0:H, 0:W]
    for x, y, q, col, s in spots:
        if any(b[0] - q - 3 < x < b[2] + q + 3 and b[1] - q - 3 < y < b[3] + q + 3 for b in keep):
            continue
        r = np.hypot(xx - x, yy - y)
        disc = np.clip((q - r) / 1.6 + .5, 0, 1) * (.7 + .3 * (r / q)) + np.exp(-(r / q / 1.5) ** 2) * .18
        light += disc[..., None] * np.array(col) * s
    for b in keep:
        light[b[1]:b[3], b[0]:b[2]] = 0
    return Image.fromarray(np.clip(light, 0, 255).astype('uint8'))


def scatter(seed, n, col, box=(6, 6, 234, 274), size=(3, 11)):
    rnd = random.Random(seed)
    return [(rnd.uniform(box[0], box[2]), rnd.uniform(box[1], box[3]), rnd.uniform(*size), col, rnd.uniform(.3, 1.1)) for _ in range(n)]


def bokeh_tall(col, glow, seed):
    """Tall digits between two bands of light."""
    keep = ((0, 50, 240, 206), (0, 238, 240, 264))
    bg = over(shine(scatter(seed, 60, glow, (6, 4, 234, 40)) + scatter(seed + 1, 40, glow, (6, 214, 234, 236), (3, 9)), keep), lambda c: row_icons(c, 251, col))
    els = []
    m = drawn(tall_paths(33, 136, 16, hook=.98), 53, 154, 33, 136, 16)
    place(bg, els, HOUR, 12, 128, m, WHITE, LEFT); place(bg, els, MINUTE, 122, 128, m, col, LEFT)
    row(bg, els, 251, col)
    return bg, els


def leaning(gw, gh, w, h, wd, slope):
    """The block digits, drawn upright with every end cut square, then leaned as a picture: the ends stay level."""
    k, px, py = 6, wd / 2 / w, wd / 2 / h
    b = [list(map(list, d)) for d in BLOCKS]
    b[1] = [rounded([(.12, 0), (.62, 0), (.62, 1 + py)], .05)]
    b[2] = [rounded([(-px, 0), (1, 0), (1, .47), (0, .47), (0, 1), (1 + px, 1)], .2)]
    b[3] = [rounded([(-px, 0), (1, 0), (1, .5), (1, 1), (-px, 1)], .28), [(.2, .48), (1, .48)]]
    b[4] = [rounded([(0, -py), (0, .62), (1, .62)], .1), [(1, -py), (1, 1 + py)]]
    b[5] = [[(1 + px, 0), (-px, 0)], rounded([(0, 0), (0, .42), (1, .42), (1, 1), (-px, 1)], .24)]
    b[7] = [rounded([(-px, 0), (1, 0), (1, .4), (.42, 1), (.42, 1 + py)], .1)]
    out = []
    for i in strokes(b, gw * k, gh * k, w * k, h * k, wd * k, WHITE, BK, butt=True).images:
        i = i.convert('L').transform(i.size, Image.AFFINE, (1, slope, -slope * gh * k / 2, 0, 1, 0), Image.BICUBIC)
        out.append(i.resize((gw, gh), Image.LANCZOS))
    return out


def bokeh_right(col, glow, seed):
    """Green Bokeh in a mirror: the time on the right, more lights on the left."""
    keep = ((74, 50, 234, 226), (12, 112, 84, 168))
    bg, els = shine(scatter(seed, 130, glow), keep), []
    m = leaning(76, 84, 41, 66, 17, .17)
    place(bg, els, HOUR, 230, 94, m, WHITE, RIGHT); place(bg, els, MINUTE, 228, 182, m, col, RIGHT)
    f = R(21, 700, 80)
    live(bg, els, WEEKDAY, 48, 128, f, col); live(bg, els, DAY, 48, 153, f, WHITE)
    return bg, els


def bokeh_rise(col, glow, seed):
    """Lights rise from the bottom and get smaller on the way up."""
    rnd = random.Random(seed)
    spots = []
    for _ in range(120):
        t = rnd.random() ** 1.6
        spots.append((rnd.uniform(4, 236), 276 - 130 * t, 13 - 9.5 * t + rnd.uniform(-1, 2), glow, rnd.uniform(.35, 1.1) * (1 - .55 * t)))
    keep = ((0, 0, 240, 150),)
    bg = over(shine(spots, keep), lambda c: (c.heart(57, 134, 7, col), shoe(c, 128, 134, 9, col), colon_dots(c, 120, 68, 94, 4.5, col)))
    els = []
    clock(bg, els, 120, 81, R(86, 800, 86), WHITE, 11, col)
    f = R(20, 700, 86)
    live(bg, els, WEEKDAY, 116, 27, f, col, RIGHT); live(bg, els, DAY, 126, 27, f, WHITE, LEFT)
    live(bg, els, HEART, 69, 135, f, WHITE, LEFT); live(bg, els, STEPS, 142, 135, f, WHITE, LEFT)
    return bg, els


def bokeh_ring(col, glow, seed):
    """A wreath of light round the time."""
    rnd = random.Random(seed)
    spots = []
    for i in range(110):
        x, y = polar(rnd.gauss(99, 7), rnd.random() * 360)
        spots.append((x, y, rnd.uniform(3, 9.5), glow, rnd.uniform(.35, 1.05)))
    keep = ((58, 72, 182, 208),)
    bg, els = shine(spots, keep), []
    m = scaled(R(300, 800, 100), 52, 60, 46)
    place(bg, els, HOUR, 120, 109, m, WHITE); place(bg, els, MINUTE, 120, 173, m, col)
    f = R(17, 700, 86)
    live(bg, els, WEEKDAY, 32, 22, f, col); live(bg, els, DAY, 210, 22, f, WHITE)
    live(bg, els, HEART, 32, 260, f, WHITE); live(bg, els, BATT_PCT, 210, 260, f, col)
    return bg, els


def bokeh_mix(a, b, seed):
    """Lights in two colours, one for the hour and one for the minute."""
    keep = ((40, 24, 200, 222), (0, 238, 240, 264))
    dark = lambda q: tuple(round(v * .62) for v in q)
    bg = over(shine(scatter(seed, 95, dark(a), (4, 4, 236, 150)) + scatter(seed + 1, 95, dark(b), (4, 120, 236, 276)), keep), lambda c: row_icons(c, 251, b))
    els = []
    m = scaled(R(400, 900, 100), 78, 94, 68)
    place(bg, els, HOUR, 120, 73, m, a); place(bg, els, MINUTE, 120, 173, m, b)
    row(bg, els, 251, b)
    return bg, els


FACES23 = (
    three('Outline Echo', outline_echo, ('Red', REDD, WHITE), ('Lime', VLT, WHITE), ('Aqua', AQ, WHITE))
    + three('Outline Neon', outline_neon, ('Red', (90, 190, 255), (255, 40, 60)), ('Pink', (170, 110, 255), (255, 70, 170)), ('Green', (60, 220, 255), (60, 240, 110)))
    + three('Outline Fill', outline_fill, ('Red', REDD, WHITE), ('Gold', GOLD, WHITE), ('Blue', (70, 140, 255), WHITE))
    + three('Outline Shadow', outline_shadow, ('Red', REDD, WHITE), ('Orange', ORNG, WHITE), ('Mint', MINT, WHITE))
    + three('Outline Lean', outline_lean, ('Red', REDD, WHITE), ('Lime', VLT, WHITE), ('Violet', VIO, WHITE))
    + three('Bokeh Tall', bokeh_tall, ('Green', GRN, (10, 130, 76), 41), ('Blue', (70, 172, 255), (20, 84, 200), 42), ('Rose', (255, 104, 160), (170, 26, 90), 43))
    + three('Bokeh Right', bokeh_right, ('Green', GRN, (10, 130, 76), 51), ('Gold', (255, 200, 50), (166, 100, 14), 52), ('Violet', VIO, (90, 40, 190), 53))
    + three('Bokeh Rise', bokeh_rise, ('Green', GRN, (10, 130, 76), 61), ('Fire', ORNG, (200, 64, 10), 62), ('Aqua', AQ, (10, 110, 150), 63))
    + three('Bokeh Ring', bokeh_ring, ('Green', GRN, (10, 130, 76), 71), ('Pink', PNK, (180, 30, 110), 72), ('Blue', (70, 172, 255), (20, 84, 200), 73))
    + three('Bokeh Mix', bokeh_mix, ('Aurora', (60, 226, 240), (110, 240, 90), 81), ('Sunset', (255, 190, 60), (255, 80, 120), 82), ('Candy', (255, 110, 190), (150, 120, 255), 83)))

if __name__ == '__main__':
    main(FACES23, sys.argv[1], sys.argv[2:])
