"""30 faces in the manner of the user's favourites: huge numerals on black with one strong colour.
python -X utf8 designs19.py <out dir> [name part ...]   (run from tools/face)

Six new layouts in three colours each (Fade, Horizon, Slant, Slender, Cockpit, Halo) and new colours for four older ones
(Red Outline, Volt Tall, Green Bokeh, Activity Arcs). All drawn here; every number is live.
"""
from designs18 import *
from designs14 import tall
from designs16 import green_bokeh, activity_arcs

SOFT = (226, 226, 230)
MUTE = (142, 142, 148)


def fade(top, low, side):
    """Hour above minute, each with its colours running from top to bottom; values in two narrow side columns."""
    c = Canvas(BK)
    battery(c, 31, 82, 8, side); c.heart(209, 82, 7, side); shoe(c, 209, 174, 9, side)
    bg, els = c.done(), []
    m = scaled(R(300, 800, 100), 62, 88, 55)
    place(bg, els, HOUR, 120, 91, m, top); place(bg, els, MINUTE, 120, 189, m, low)
    f = R(17, 600, 85)
    live(bg, els, BATT_PCT, 31, 102, f, SOFT); live(bg, els, HEART, 209, 102, f, SOFT)
    live(bg, els, WEEKDAY, 31, 174, f, side); live(bg, els, DAY, 31, 194, f, SOFT)
    live(bg, els, STEPS, 209, 194, R(15, 600, 78), SOFT)
    live(bg, els, AMPM, 120, 27, f, side); live(bg, els, SECOND, 120, 254, R(20, 700, 90), side)
    return bg, els


def horizon(col, ink):
    """The numerals stand on both sides of one line: light on black above, dark on colour below."""
    c = Canvas(BK)
    c.rect((0, 140, 240, 280), col)
    txt(c, 146, 18, '/', (17, 700, 90), col)
    c.heart(48, 263, 6, ink); shoe(c, 95, 263, 8, ink, col); bolt(c, 164, 263, 7, ink)
    bg, els = c.done(), []
    m = scaled(R(400, 900, 100), 100, 106, 92)
    place(bg, els, HOUR, 120, 85, m, WHITE); place(bg, els, MINUTE, 120, 196, m, ink)
    f = R(17, 700, 90)
    live(bg, els, WEEKDAY, 114, 18, f, col, RIGHT); date(bg, els, 146, 18, f, WHITE, 4)
    f = R(15, 700, 85)
    live(bg, els, HEART, 57, 263, f, ink, LEFT); live(bg, els, STEPS, 109, 263, f, ink, LEFT); live(bg, els, BATT_PCT, 172, 263, f, ink, LEFT)
    return bg, els


def slant(col, fill):
    """Leaning numerals set off against each other: a solid hour, an outlined minute."""
    c = Canvas(BK)
    c.heart(34, 160, 7, col); bolt(c, 34, 205, 8, col); shoe(c, 85, 262, 9, col)
    bg, els = c.done(), []
    place(bg, els, HOUR, 12, 76, slanted(82, 104, 70, .15, 6), col, LEFT)
    outer, inner = slanted(82, 104, 70, .15, 6, line=2.2)
    e = place(bg, els, MINUTE, 230, 190, outer, WHITE, RIGHT)
    for im, m in zip(e.glyphs.images, inner):
        im.paste(Image.new('RGB', im.size, fill), (0, 0), m)
    f = R(18, 700, 85)
    live(bg, els, WEEKDAY, 206, 62, f, col); live(bg, els, DAY, 206, 85, R(24, 700, 90), WHITE)
    live(bg, els, SECOND, 206, 110, f, MUTE)
    live(bg, els, HEART, 34, 179, f, WHITE); live(bg, els, BATT_PCT, 34, 225, f, WHITE)
    live(bg, els, STEPS, 101, 263, f, WHITE, LEFT)
    return bg, els


def slender(col):
    """A tall hour drawn with a thin pen, the minute small beside its head."""
    c = Canvas(BK)
    txt(c, 87, 237, '/', (17, 400), SOFT)
    c.heart(150, 237, 6, col); shoe(c, 30, 214, 8, col)
    txt(c, 216, 214, '%', (15, 400), col, 'rm')
    bg, els = c.done(), []
    place(bg, els, HOUR, 14, 104, pen(76, 156, 60, 142, 6, butt=True), WHITE, LEFT)
    place(bg, els, MINUTE, 170, 58, pen(30, 50, 22, 40, 2.8, butt=True), col, LEFT)
    live(bg, els, AMPM, 200, 102, R(17, 500), MUTE)
    live(bg, els, SECOND, 200, 164, R(24, 300), MUTE)

    def line(c, v):
        c.rect((20, 193.4, 220, 194.6), (62, 62, 66))
        if v:
            c.rect((20, 192.6, 20 + 200 * v, 195.4), col)
    levels(bg, els, (16, 189, 224, 199), line)
    f = R(17, 400)
    live(bg, els, STEPS, 45, 214, f, SOFT, LEFT); live(bg, els, BATT_PCT, 201, 214, f, SOFT, RIGHT)
    live(bg, els, WEEKDAY, 20, 237, f, col, LEFT); date(bg, els, 87, 237, f, SOFT, 4)
    live(bg, els, HEART, 161, 237, f, SOFT, LEFT)
    return bg, els


def cockpit(col, dial):
    """A small dial with hands in the corner, two round gauges, and the time again in heavy digits."""
    X, Y, r = 162, 84, 68
    card = mix(BK, dial, .75)
    c = Canvas(BK)
    c.ellipse((X - r, Y - r, X + r, Y + r), dial)
    c.ticks(X, Y, r - 3, 60, 4, mix(dial, WHITE, .45), 1, every=5, long=(9, 2))
    for s, a in (('12', 0), ('3', 90), ('6', 180), ('9', 270)):
        x, y = polar(r - 21, a, X, Y); txt(c, x, y, s, (14, 700, 90), WHITE)
    for y in (52, 116):
        c.ellipse((18, y - 29, 76, y + 29), card)
    c.heart(47, 39, 7, col)
    colon_dots(c, 120, 178, 200, 4, col)
    shoe(c, 139, 247, 9, col)
    bg, els = c.done(), []
    levels(bg, els, (18, 87, 77, 146), lambda c, v: level_line(c, ring_part(24, 0, 360, 47, 116), v, 5, col, mix(card, col, .25)))
    live(bg, els, HEART, 47, 59, R(19, 700, 90), WHITE); live(bg, els, BATT_PCT, 47, 116, R(17, 700, 85), WHITE)
    m = slanted(50, 64, 42, .12, 5)
    place(bg, els, HOUR, 111, 190, m, WHITE, RIGHT); place(bg, els, MINUTE, 129, 190, m, col, LEFT)
    f = R(18, 700, 85)
    live(bg, els, WEEKDAY, 28, 247, f, col, LEFT); live(bg, els, DAY, 74, 247, f, WHITE, LEFT)
    live(bg, els, STEPS, 155, 247, f, WHITE, LEFT)
    return bg, els + [hand(HOUR, make_hand(36, 7, 6, WHITE, dial), X, Y), hand(MINUTE, make_hand(56, 9, 4, WHITE, dial), X, Y),
                      hand(SECOND, make_hand(61, 13, 2, col, dial, hub=4, hub_color=col), X, Y)]


def flat(im, cols, tol=20):
    """Pixels that are almost one of cols become exactly that: the picture then packs to a fraction of its size."""
    a = np.asarray(im.convert('RGB')).astype(int).copy()
    for col in cols:
        a[(np.abs(a - np.array(col)) <= tol).all(-1)] = col
    return Image.fromarray(a.astype('uint8'))


def halo(col, ink):
    """The battery runs round the edge of the screen; inside, narrow digits, the hour solid and the minute in outline."""
    path = [p[:2] for p in edge(480, 9, 48)]
    path += path[:1]
    c = Canvas(BK)
    limb(c, path, 8, dim(col, .22))
    c.heart(60, 233, 7, col); shoe(c, 117, 233, 9, col)
    txt(c, 194, 41, '%', (16, 600, 90), col, 'lm')
    bg, els = c.done(), []
    levels(bg, els, (0, 0, W, H), lambda c, v: level_line(c, path, v, 8, col, dim(col, .22)))
    els[-1].glyphs.images = [flat(i, (col, dim(col, .22), BK)) for i in els[-1].glyphs.images]
    p, w, h = 14, 27, 122
    q = tall_paths(w, h, p, hook=.98)
    m, thin = drawn(q, 45, 142, w, h, p), hollow(q, 45, 142, w, h, p, 2)
    place(bg, els, HOUR, 27, 129, m, ink, LEFT)
    e = place(bg, els, MINUTE, 123, 129, m, col, LEFT)
    for im, i in zip(e.glyphs.images, thin):
        im.paste(BK, (0, 0, *im.size), i)
    f = R(19, 600, 90)
    live(bg, els, WEEKDAY, 54, 41, f, col, LEFT); live(bg, els, DAY, 104, 41, f, WHITE, LEFT)
    live(bg, els, BATT_PCT, 192, 41, f, WHITE, RIGHT)
    live(bg, els, HEART, 71, 233, f, WHITE, LEFT); live(bg, els, STEPS, 132, 233, f, WHITE, LEFT)
    return bg, els


LIME_, REDD, ICE, AMB, ROSE_, BLU, MINT = (200, 255, 40), (255, 38, 48), (110, 214, 255), (255, 150, 24), (255, 150, 176), (58, 132, 255), (84, 244, 186)
T1, T2, T3 = dict(hour=10, minute=28, weekday=2, day=28, month=12), dict(hour=2, minute=36, weekday=5, day=17, month=4), dict(hour=9, minute=45, weekday=3, day=6, month=9)
FACES19 = [
    ('Fade Sunset', fade, ([(255, 222, 60), (255, 128, 20)], [(255, 118, 20), (190, 34, 60)], AMB), T1),
    ('Fade Aurora', fade, ([(255, 60, 200), (134, 70, 255)], [(20, 196, 190), (190, 255, 60)], (222, 120, 255)), T2),
    ('Fade Ice', fade, ([(244, 252, 255), (110, 206, 255)], [(98, 194, 255), (28, 84, 236)], ICE), T3),
    ('Horizon Lime', horizon, (LIME_, (8, 10, 4)), T1),
    ('Horizon Red', horizon, ((236, 28, 40), (12, 4, 4)), T2),
    ('Horizon Sky', horizon, (ICE, (4, 8, 12)), T3),
    ('Slant Lime', slant, (LIME_, (30, 40, 4)), T1),
    ('Slant Orange', slant, ((255, 104, 20), (44, 16, 2)), T2),
    ('Slant Aqua', slant, ((40, 226, 230), (2, 36, 40)), T3),
    ('Slender Rose', slender, ((240, 176, 160),), T1),
    ('Slender Gold', slender, ((240, 200, 110),), T2),
    ('Slender Mint', slender, (MINT,), T3),
    ('Cockpit Red', cockpit, (REDD, (34, 18, 20)), T1),
    ('Cockpit Lime', cockpit, (LIME_, (24, 32, 14)), T2),
    ('Cockpit Teal', cockpit, ((40, 226, 200), (10, 36, 36)), T3),
    ('Halo Lime', halo, (LIME_, WHITE), T1),
    ('Halo Rose', halo, (ROSE_, WHITE), T2),
    ('Halo Blue', halo, ((80, 170, 255), WHITE), T3),
    ('Tall Outline Lime', red_outline, (LIME_, WHITE, True), T1),
    ('Tall Outline Blue', red_outline, (BLU, (190, 220, 255), True), T2),
    ('Tall Outline Orange', red_outline, ((255, 120, 16), (255, 226, 196), True), T3),
    ('Volt Tall Red', tall, ((255, 44, 52), WHITE), T1),
    ('Volt Tall Aqua', tall, ((60, 226, 240), (255, 196, 40)), T2),
    ('Volt Tall Orange', tall, ((255, 146, 24), (90, 200, 255)), T3),
    ('Bokeh Blue', green_bokeh, ((70, 172, 255), (20, 80, 190), 11), T1),
    ('Bokeh Rose', green_bokeh, ((255, 104, 160), (170, 26, 90), 23), T2),
    ('Bokeh Gold', green_bokeh, ((255, 200, 50), (166, 100, 14), 31), T3),
    ('Arcs Ocean', activity_arcs, ((44, 98, 214), (30, 196, 220), (214, 246, 255), WHITE), T1),
    ('Arcs Candy', activity_arcs, ((150, 90, 246), (255, 78, 150), (255, 214, 120), WHITE), T2),
    ('Arcs Lime', activity_arcs, ((116, 126, 110), (150, 226, 20), (248, 255, 226), (40, 60, 4)), T3)]

if __name__ == '__main__':
    main(FACES19, sys.argv[1], sys.argv[2:])
