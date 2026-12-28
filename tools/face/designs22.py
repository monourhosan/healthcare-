"""30 more variants of the user's two favourites, Volt Tall and Activity Arcs: five new layouts of each, in three colours each.
python -X utf8 designs22.py <out dir> [name part ...]   (run from tools/face)

Volt Cut, Volt Stripe, Volt Inline, Volt Top, Volt Slim; Arcs Dots, Arcs Open, Arcs Smile, Arcs Tall, Arcs Edge.
Every number is live. What the arcs show is told in designs20.py.
"""
from designs21 import *


# ================================================================ Volt Tall

def cut(m, y, line, a, b):
    """Colours for digits with the middle at y that change from a to b at the height line of the screen."""
    h = m[0].height
    k = line - (y - h // 2)
    return [a] * k + [b] * (h - k)


def volt_cut(a, b, mark):
    """One straight cut through all numerals: another colour above it than below."""
    c = Canvas(BK); marks(c, mark); foot_sign(c)
    bg, els = c.done(), []
    m, n = giant()[0], middle()
    place(bg, els, HOUR, 16, 135, m, cut(m, 135, 160, a, b), LEFT)
    upright_week(els, 50, 184, SILVER)
    place(bg, els, SECOND, 126, 58, small(), STONE, LEFT)
    place(bg, els, MINUTE, 126, 185, n, cut(n, 185, 160, b, a), LEFT)
    battery_foot(bg, els)
    return bg, els


def striped(masks, on, off):
    w, h = masks[0].size
    s = Image.new('L', (w, h), 0)
    for y in range(0, h, on + off):
        s.paste(255, (0, y, w, min(h, y + on)))
    return [ImageChops.multiply(m, s) for m in masks]


def volt_stripe(col, mark):
    """The giant hour is made of thin lines, the minute is solid."""
    c = Canvas(BK); marks(c, mark); foot_sign(c)
    bg, els = c.done(), []
    place(bg, els, HOUR, 16, 135, striped(giant()[0], 3, 3), WHITE, LEFT)
    place(bg, els, SECOND, 126, 58, small(), SILVER, LEFT)
    place(bg, els, MINUTE, 126, 185, middle(), col, LEFT)
    live(bg, els, WEEKDAY, 46, 267, R(13, 600, 90), SILVER); live(bg, els, DAY, 178, 267, R(13, 600, 90), SILVER)
    battery_foot(bg, els)
    return bg, els


def volt_inline(col, side):
    """A thin dark line runs inside every stroke."""
    c = Canvas(BK); row_icons(c, 250, col)
    bg, els = c.done(), []
    p = tall_paths(32, 196, 16, hook=.93)
    m, line = drawn(p, 52, 214, 32, 196, 16), drawn(p, 52, 214, 32, 196, 3)
    fill(place(bg, els, HOUR, 13, 123, m, side, LEFT), line, BK)
    fill(place(bg, els, MINUTE, 123, 123, m, col, LEFT), line, BK)
    row(bg, els, 250, col)
    return bg, els


def volt_top(col, mark):
    """Volt Tall turned over: the minute above, the seconds below."""
    c = Canvas(BK); foot_sign(c)
    for x in (216, 224):
        c.poly([(x + 2.4, 171), (x + 7.4, 171), (x + 5, 182), (x, 182)], mark)
    bg, els = c.done(), []
    m = giant()[0]
    grey_zero(place(bg, els, HOUR, 16, 135, m, WHITE, LEFT), m)
    upright_week(els, 50, 184, SILVER)
    place(bg, els, MINUTE, 126, 85, middle(), col, LEFT)
    place(bg, els, SECOND, 126, 212, small(), mark, LEFT)
    battery_foot(bg, els)
    return bg, els


def volt_slim(col, mark):
    """The same giants drawn with a thin pen."""
    c = Canvas(BK); marks(c, mark); foot_sign(c)
    bg, els = c.done(), []
    place(bg, els, HOUR, 16, 135, drawn(tall_paths(37, 238, 6, hook=.99), 54, 248, 37, 238, 6), WHITE, LEFT)
    place(bg, els, SECOND, 126, 58, drawn(tall_paths(28, 85, 4, hook=.99), 44, 92, 28, 85, 4), SILVER, LEFT)
    place(bg, els, MINUTE, 126, 185, drawn(tall_paths(34, 140, 6, hook=.99), 49, 148, 34, 140, 6), col, LEFT)
    live(bg, els, WEEKDAY, 46, 267, R(13, 600, 90), col); live(bg, els, DAY, 178, 267, R(13, 600, 90), SILVER)
    battery_foot(bg, els)
    return bg, els


# ================================================================ Activity Arcs

def along(path, step):
    """Points in even steps along a line, with its direction; a closed line doesn't get its first point twice."""
    ls = [0]
    for a, b in zip(path, path[1:]):
        ls.append(ls[-1] + math.dist(a, b))
    closed = math.dist(path[0], path[-1]) < 1
    n = max(2, round(ls[-1] / step))
    for i in range(n if closed else n + 1):
        s = ls[-1] * i / n
        j = min(len(path) - 2, max(0, int(np.searchsorted(ls, s)) - 1))
        t = (s - ls[j]) / max(1e-6, ls[j + 1] - ls[j])
        a, b = path[j], path[j + 1]
        d = math.dist(a, b)
        yield i / n, a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, (b[0] - a[0]) / d, (b[1] - a[1]) / d


def dotted(c, path, v, w, on, off):
    for t, x, y, _, _ in along(path, w * 1.45):
        c.ellipse((x - w / 2, y - w / 2, x + w / 2, y + w / 2), on if v > 0 and t <= v + 1e-6 else off)


def barred(c, path, v, w, on, off):
    for t, x, y, dx, dy in along(path, 10.5):
        c.d.line([((x - dy * w / 2) * S, (y + dx * w / 2) * S), ((x + dy * w / 2) * S, (y - dx * w / 2) * S)], fill=on if v > 0 and t <= v + 1e-6 else off, width=round(5.5 * S))


def arcs_dots(cols, ink):
    """Three rings of dots round the time."""
    X, Y, RAD, w = 120, 140, (108, 87, 66), 11
    A, B, C_ = cols
    c = Canvas(BK)
    dotted(c, ring_part(RAD[1], 0, 360, X, Y), 1, w, B, B)
    c.heart(22, 20, 6.5, C_); shoe(c, 170, 262, 8, B); bolt(c, 20, 261, 7, A)
    bg, els = c.done(), []
    arcs(c, bg, els, X, Y, RAD, w, 0, 360, cols, lambda r: (X - r, Y - r, X + r, Y + r), dotted)
    live(bg, els, HOUR, X, Y - 21, R(48, 800, 95), WHITE); live(bg, els, MINUTE, X, Y + 21, R(48, 800, 95), ink)
    f = R(17, 600, 88)
    live(bg, els, HEART, 32, 21, f, WHITE, LEFT); live(bg, els, BATT_PCT, 30, 262, f, WHITE, LEFT)
    live(bg, els, WEEKDAY, 206, 18, f, C_); live(bg, els, STEPS, 182, 262, R(14, 600, 80), WHITE, LEFT)
    return bg, els


def arcs_open(cols, ink):
    """Three quarters of a ring; the large time stands in the open quarter."""
    X, Y, RAD, w = 136, 158, (92, 69, 46), 18
    A, B, C_ = cols
    c = Canvas(BK)
    with_mid(c, X, Y, RAD[1], w, 0, 270, B)
    c.heart(X, Y - 11, 6.5, C_)
    shoe(c, 27, 260, 8, B)
    bg, els = c.done(), []
    arcs(c, bg, els, X, Y, RAD, w, 0, 270, cols, lambda r: (X - r, Y - r, X + r, Y + r))
    m = scaled(R(300, 800, 100), 50, 58, 44)
    place(bg, els, HOUR, 18, 49, m, WHITE, LEFT); place(bg, els, MINUTE, 18, 113, m, ink, LEFT)
    live(bg, els, HEART, X, Y + 8, R(20, 700, 88), WHITE)
    f = R(18, 600, 88)
    live(bg, els, WEEKDAY, 196, 26, f, C_); live(bg, els, DAY, 196, 47, f, WHITE)
    live(bg, els, STEPS, 40, 261, R(16, 600, 85), WHITE, LEFT); live(bg, els, SECOND, 208, 260, f, SILVER)
    return bg, els


def arcs_smile(cols, ink):
    """Half circles of short bars open to the top, large time above."""
    X, Y, RAD, w = 120, 148, (106, 83, 59), 17
    A, B, C_ = cols
    c = Canvas(BK)
    barred(c, ring_part(RAD[1], 270, 90, X, Y), 1, w, B, B)
    colon_dots(c, 120, 72, 95, 4, C_)
    c.heart(X, 153, 7.5, C_); shoe(c, 132, 28, 8.5, B)
    bg, els = c.done(), []
    arcs(c, bg, els, X, Y, RAD, w, 270, 90, cols, lambda r: (X - r, Y - 5, X + r, Y + r), barred)
    clock(bg, els, 120, 84, R(82, 800, 86), WHITE, 11, ink)
    f = R(18, 600, 88)
    live(bg, els, WEEKDAY, 84, 28, f, C_, RIGHT); live(bg, els, DAY, 91, 28, f, WHITE, LEFT); live(bg, els, STEPS, 145, 28, f, B, LEFT)
    live(bg, els, HEART, X, 175, R(22, 700, 90), WHITE)
    return bg, els


def arcs_tall(cols, ink):
    """Both favourites in one: half rings from the left edge, tall digits on the right."""
    X, Y, RAD, w = 2, 140, (104, 80, 56), 19
    A, B, C_ = cols
    c = Canvas(BK)
    with_mid(c, X, Y, RAD[1], w, 0, 180, B)
    c.heart(22, 113, 7.5, C_); shoe(c, 35, 260, 8, B)
    bg, els = c.done(), []
    arcs(c, bg, els, X, Y, RAD, w, 0, 180, cols, lambda r: (X - 2, Y - r, X + r, Y + r))
    m = drawn(tall_paths(33, 106, 15, hook=.9), 53, 123, 33, 106, 15)
    place(bg, els, HOUR, 121, 74, m, WHITE, LEFT); place(bg, els, MINUTE, 121, 204, m, ink, LEFT)
    live(bg, els, HEART, 6, 136, R(18, 700, 85), WHITE, LEFT)
    live(bg, els, DAY, 10, 160, R(18, 700, 88), C_, LEFT)
    f = R(17, 600, 88)
    live(bg, els, WEEKDAY, 62, 22, f, C_); live(bg, els, STEPS, 47, 260, f, WHITE, LEFT)
    return bg, els


def arcs_edge(cols, ink):
    """The three lines run round the edge of the screen like tracks."""
    A, B, C_ = cols
    ways = []
    for inset, r in ((9, 50), (20, 39), (31, 28)):
        p = [q[:2] for q in edge(480, inset, r)]
        ways.append(p + p[:1])
    w = 8                                                         # whole pixels at the edges pack best
    c = Canvas(BK)
    limb(c, ways[1], w, B)
    c.heart(66, 53, 6.5, C_); shoe(c, 76, 229, 8.5, B)
    bg, els = c.done(), []
    levels(bg, els, (0, 0, W, H), lambda c, v: (level_line(c, ways[0], v, w, A, dim(A, .22)), limb(c, ways[1], w, B)))
    week_picture(bg, els, (27, 27, 213, 253), lambda c, n, name, spec: level_line(c, ways[2], n / 7, w, C_, dim(C_, .22)))
    for e in els:
        e.glyphs.images = [flat(i, (A, B, C_, dim(A, .22), dim(C_, .22), BK), 24) for i in e.glyphs.images]
    m = scaled(R(300, 800, 100), 70, 70, 60)
    place(bg, els, HOUR, 120, 103, m, WHITE); place(bg, els, MINUTE, 120, 180, m, ink)
    f = R(18, 600, 88)
    live(bg, els, HEART, 76, 54, f, WHITE, LEFT); live(bg, els, WEEKDAY, 146, 54, f, C_); live(bg, els, DAY, 172, 54, f, WHITE, LEFT)
    live(bg, els, STEPS, 90, 230, f, WHITE, LEFT); live(bg, els, SECOND, 172, 230, f, SILVER)
    return bg, els


OCEAN, NEON_, SUN = ((44, 98, 214), (30, 196, 220), (200, 244, 255)), (PNK, VIO, VLT), (REDD, ORNG, GOLD)
FACES22 = (
    three('Volt Cut', volt_cut, ('Lime', WHITE, VLT, ORNG), ('Coral', GOLD, CORAL, WHITE), ('Blue', AQ, (60, 100, 255), WHITE))
    + three('Volt Stripe', volt_stripe, ('Lime', VLT, ORNG), ('Red', REDD, WHITE), ('Aqua', AQ, GOLD))
    + three('Volt Inline', volt_inline, ('Lime', VLT, WHITE), ('Orange', ORNG, WHITE), ('Violet', VIO, WHITE))
    + three('Volt Top', volt_top, ('Lime', VLT, ORNG), ('Pink', PNK, SILVER), ('Mint', MINT, GOLD))
    + three('Volt Slim', volt_slim, ('Lime', VLT, ORNG), ('Rose', (255, 150, 170), WHITE), ('Sky', SKY, WHITE))
    + three('Arcs Dots', arcs_dots, ('Classic', CLASSIC, (255, 84, 32)), ('Ocean', OCEAN, (30, 196, 220)), ('Neon', NEON_, VLT))
    + three('Arcs Open', arcs_open, ('Classic', CLASSIC, (255, 84, 32)), ('Sunset', SUN, GOLD), ('Mint', ((20, 120, 110), MINT, WHITE), MINT))
    + three('Arcs Smile', arcs_smile, ('Classic', CLASSIC, (255, 84, 32)), ('Neon', NEON_, VLT), ('Ice', ((50, 110, 230), SKY, (214, 244, 255)), SKY))
    + three('Arcs Tall', arcs_tall, ('Classic', CLASSIC, (255, 84, 32)), ('Volt', ((110, 120, 100), VLT, WHITE), VLT), ('Candy', (VIO, PNK, (255, 206, 120)), PNK))
    + three('Arcs Edge', arcs_edge, ('Classic', CLASSIC, (255, 84, 32)), ('Ocean', OCEAN, (30, 196, 220)), ('Sunset', SUN, GOLD)))

if __name__ == '__main__':
    main(FACES22, sys.argv[1], sys.argv[2:])
