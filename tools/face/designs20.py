"""30 variants of the user's two favourites, Volt Tall and Activity Arcs: five layouts of each, in three colours each.
python -X utf8 designs20.py <out dir> [name part ...]   (run from tools/face)

Volt Flip, Volt Four, Volt Line, Volt Fade, Volt Vital; Arcs Core, Arcs Rise, Arcs Corner, Arcs Slim, Arcs Side.
Every number is live. In the arcs the outer line is the battery and the inner one fills through the week; the middle one,
next to the steps, is always full, because no element is known that draws a level for them.
A live picture is a box that wipes what lies under it, so the inner arc's box has to end before the outer arc begins:
its outer radius times 1.42 must stay below the inner radius of the outer one.
"""
from designs19 import *
from designs14 import upright_week, foot_sign, battery_foot, SILVER

STONE = (76, 78, 74)


# ================================================================ Volt Tall

def giant():
    p = tall_paths(31.5, 230.5, 15.5, hook=.9)
    return drawn(p, 54, 248, 31.5, 230.5, 15.5), hollow(p, 54, 248, 31.5, 230.5, 15.5, 2.2)


def middle():
    return drawn(tall_paths(28.5, 134, 13.7), 49, 148, 28.5, 134, 13.7)


def small():
    return drawn(tall_paths(23, 80, 10), 44, 92, 23, 80, 10)


def grey_zero(e, m, col=STONE):
    im = Image.new('RGB', m[0].size, BK)
    im.paste(col, (0, 0, *im.size), m[0])
    e.glyphs.images[0] = im


def marks(c, col, x=216):
    for q in (x, x + 8):
        c.poly([(q + 2.4, 45), (q + 7.4, 45), (q + 5, 56), (q, 56)], col)


def volt_flip(col, mark):
    """Mirrored: the minute is the giant, hour and seconds stand on the left."""
    c = Canvas(BK)
    foot_sign(c)
    bg, els = c.done(), []
    place(bg, els, SECOND, 16, 58, small(), mark, LEFT)
    m = middle()
    grey_zero(place(bg, els, HOUR, 14, 185, m, WHITE, LEFT), m)
    place(bg, els, MINUTE, 117, 135, giant()[0], col, LEFT)
    upright_week(els, 151, 184, SILVER)
    battery_foot(bg, els)
    return bg, els


def volt_four(col, side):
    """Four tall digits side by side over one line of values."""
    c = Canvas(BK)
    c.heart(99, 250, 6.5, col); shoe(c, 155, 250, 8.5, col)
    bg, els = c.done(), []
    m = drawn(tall_paths(32, 196, 16, hook=.93), 52, 214, 32, 196, 16)
    grey_zero(place(bg, els, HOUR, 13, 123, m, side, LEFT), m)
    place(bg, els, MINUTE, 123, 123, m, col, LEFT)
    f = R(18, 600, 88)
    live(bg, els, WEEKDAY, 22, 250, f, col, LEFT); live(bg, els, DAY, 65, 250, f, WHITE, LEFT)
    live(bg, els, HEART, 109, 250, f, WHITE, LEFT); live(bg, els, STEPS, 167, 250, f, WHITE, LEFT)
    return bg, els


def volt_line(col, mark):
    """The giant hour is only a line, the minute is solid."""
    c = Canvas(BK)
    marks(c, mark); foot_sign(c)
    bg, els = c.done(), []
    m, inner = giant()
    e = place(bg, els, HOUR, 16, 135, m, col, LEFT)
    for im, i in zip(e.glyphs.images, inner):
        im.paste(BK, (0, 0, *im.size), i)
    place(bg, els, SECOND, 126, 58, small(), SILVER, LEFT)
    place(bg, els, MINUTE, 126, 185, middle(), col, LEFT)
    live(bg, els, WEEKDAY, 46, 267, R(13, 600, 90), SILVER)
    live(bg, els, DAY, 178, 267, R(13, 600, 90), SILVER)
    battery_foot(bg, els)
    return bg, els


def volt_fade(hour, minute, mark):
    """Colours run from top to bottom through every numeral."""
    c = Canvas(BK)
    marks(c, mark); foot_sign(c)
    bg, els = c.done(), []
    place(bg, els, HOUR, 16, 135, giant()[0], hour, LEFT)
    upright_week(els, 50, 184, SILVER)
    place(bg, els, SECOND, 126, 58, small(), STONE, LEFT)
    place(bg, els, MINUTE, 126, 185, middle(), minute, LEFT)
    battery_foot(bg, els)
    return bg, els


def volt_vital(col, side):
    """Body values stand where Volt Tall has the seconds."""
    c = Canvas(BK)
    c.heart(140, 28, 8, side); shoe(c, 140, 57, 10, side); flame(c, 140, 86, 9, side)
    foot_sign(c)
    bg, els = c.done(), []
    m = giant()[0]
    grey_zero(place(bg, els, HOUR, 16, 135, m, col, LEFT), m)
    upright_week(els, 50, 184, SILVER)
    f = R(22, 600, 90)
    for show, y in ((HEART, 29), (STEPS, 58), (KCAL, 87)):
        live(bg, els, show, 157, y, f, WHITE, LEFT)
    place(bg, els, MINUTE, 126, 185, middle(), WHITE, LEFT)
    battery_foot(bg, els)
    return bg, els


# ================================================================ Activity Arcs

def arcs(c, bg, els, x, y, radii, w, a0, a1, cols, box, draw=level_line):
    """Outer arc: battery. Middle: full. Inner: the week. box(r) is the part of the screen that holds an arc of that size."""
    outer, mid, inner = (ring_part(r, a0, a1, x, y) for r in radii)
    assert (radii[2] + w / 2) * 1.42 < radii[0] - w / 2 + 1
    A, B, C_ = cols

    def cut(r):
        q = box(r + w / 2 + 1)
        return max(0, int(q[0])), max(0, int(q[1])), min(W, math.ceil(q[2])), min(H, math.ceil(q[3]))

    def battery_(c, v):
        draw(c, outer, v, w, A, dim(A, .22))
        draw(c, mid, 1, w, B, B)
    levels(bg, els, cut(radii[0]), battery_)
    week_picture(bg, els, cut(radii[2]), lambda c, n, name, spec: draw(c, inner, n / 7, w, C_, dim(C_, .22)))
    for e in els[-2:]:
        e.glyphs.images = [flat(i, (A, B, C_, dim(A, .22), dim(C_, .22), BK), 14) for i in e.glyphs.images]


def with_mid(c, x, y, r, w, a0, a1, col):
    limb(c, ring_part(r, a0, a1, x, y), w, col)


def arcs_core(cols, dot):
    """Three whole rings round the time."""
    X, Y, RAD, w = 120, 140, (104, 79, 54), 20
    A, B, C_ = cols
    c = Canvas(BK)
    with_mid(c, X, Y, RAD[1], w, 0, 360, B)
    c.heart(22, 20, 6.5, C_); shoe(c, 170, 262, 8, B); bolt(c, 20, 261, 7, A)
    bg, els = c.done(), []
    arcs(c, bg, els, X, Y, RAD, w, 0, 360, cols, lambda r: (X - r, Y - r, X + r, Y + r))
    live(bg, els, HOUR, X, Y - 15, R(34, 800, 95), WHITE); live(bg, els, MINUTE, X, Y + 15, R(34, 800, 95), C_)
    f = R(17, 600, 88)
    live(bg, els, HEART, 32, 21, f, WHITE, LEFT); live(bg, els, BATT_PCT, 30, 262, f, WHITE, LEFT)
    live(bg, els, WEEKDAY, 206, 18, f, C_, CENTER); live(bg, els, STEPS, 182, 262, R(14, 600, 80), WHITE, LEFT)
    return bg, els + [orbit_dot(SECOND, RAD[1], 5, dot, X, Y)]


def arcs_rise(cols, ink):
    """Half circles like a rainbow, large time below."""
    X, Y, RAD, w = 120, 126, (104, 81, 57), 18
    A, B, C_ = cols
    c = Canvas(BK)
    with_mid(c, X, Y, RAD[1], w, -90, 90, B)
    colon_dots(c, 120, 170, 191, 4, C_)
    bolt(c, 32, 243, 8, A); shoe(c, 95, 243, 9, B); c.heart(174, 242, 7, C_)
    bg, els = c.done(), []
    arcs(c, bg, els, X, Y, RAD, w, -90, 90, cols, lambda r: (X - r, Y - r, X + r, Y + 11))
    live(bg, els, WEEKDAY, X, 98, R(20, 700, 90), C_); live(bg, els, DAY, X, 121, R(20, 700, 90), WHITE)
    clock(bg, els, 120, 181, R(78, 800, 88), WHITE, 11, ink)
    f = R(18, 600, 88)
    live(bg, els, BATT_PCT, 43, 244, f, WHITE, LEFT); live(bg, els, STEPS, 109, 244, f, WHITE, LEFT); live(bg, els, HEART, 185, 244, f, WHITE, LEFT)
    return bg, els


def arcs_corner(cols, ink):
    """Quarter circles round the lower right corner, the time in the free corner above."""
    X, Y, RAD, w = 220, 246, (150, 119, 88), 20
    A, B, C_ = cols
    c = Canvas(BK)
    with_mid(c, X, Y, RAD[1], w, -90, 0, B)
    c.heart(192, 197, 8, C_)
    bg, els = c.done(), []
    arcs(c, bg, els, X, Y, RAD, w, -90, 0, cols, lambda r: (X - r, Y - r, X + 11, Y + 11))
    live(bg, els, HOUR, 16, 49, R(66, 800, 95), WHITE, LEFT)
    live(bg, els, MINUTE, 16, 105, R(66, 300, 95), ink, LEFT)
    f = R(20, 700, 88)
    live(bg, els, WEEKDAY, 222, 40, f, C_, RIGHT); live(bg, els, DAY, 222, 64, f, WHITE, RIGHT)
    live(bg, els, HEART, 192, 218, f, WHITE); live(bg, els, STEPS, 192, 243, R(17, 600, 85), WHITE)
    live(bg, els, SECOND, 24, 252, f, SILVER, LEFT)
    return bg, els


def arcs_slim(cols, dot):
    """The favourite with thin lines and a large time."""
    X, Y, RAD, w = 136, 178, (82, 66, 50), 8
    A, B, C_ = cols
    c = Canvas(BK)
    with_mid(c, X, Y, RAD[1], w, 0, 270, B)
    colon_dots(c, 120, 36, 54, 3.2, B)
    c.heart(X, Y - 15, 8, B)
    battery(c, 119, 96, 6, A); shoe(c, 119, 112, 7, B)
    bg, els = c.done(), []
    arcs(c, bg, els, X, Y, RAD, w, 0, 270, cols, lambda r: (X - r, Y - r, X + r, Y + r))
    clock(bg, els, 120, 45, R(62, 300, 95), WHITE, 9)
    f = R(15, 600, 88)
    live(bg, els, BATT_PCT, 109, 96, f, A, RIGHT); live(bg, els, STEPS, 107, 112, f, B, RIGHT); live(bg, els, WEEKDAY, 126, 128, f, C_, RIGHT)
    live(bg, els, HEART, X, Y + 9, R(26, 600, 92), WHITE)
    live(bg, els, DAY, 24, 246, R(26, 300), WHITE, LEFT)
    return bg, els + [orbit_dot(SECOND, RAD[1], 5, dot, X, Y)]


def arcs_side(cols, ink):
    """Half circles that come in from the right edge, hour above minute on the left."""
    X, Y, RAD, w = 238, 140, (110, 85, 60), 20
    A, B, C_ = cols
    c = Canvas(BK)
    with_mid(c, X, Y, RAD[1], w, -180, 0, B)
    c.heart(212, 113, 8, C_)
    shoe(c, 28, 259, 8.5, B); bolt(c, 27, 22, 7.5, A)
    bg, els = c.done(), []
    arcs(c, bg, els, X, Y, RAD, w, -180, 0, cols, lambda r: (X - r, Y - r, X + 2, Y + r))
    m = scaled(R(300, 800, 100), 49, 84, 43)
    place(bg, els, HOUR, 12, 93, m, WHITE, LEFT); place(bg, els, MINUTE, 12, 188, m, ink, LEFT)
    live(bg, els, HEART, 212, 136, R(19, 700, 88), WHITE)
    live(bg, els, DAY, 212, 160, R(19, 700, 88), C_)
    f = R(18, 600, 88)
    live(bg, els, BATT_PCT, 38, 23, f, WHITE, LEFT); live(bg, els, STEPS, 42, 259, f, WHITE, LEFT)
    live(bg, els, WEEKDAY, 118, 23, f, C_, RIGHT); live(bg, els, SECOND, 118, 259, f, SILVER, LEFT)
    return bg, els


VLT, CORAL, VIO, GOLD, AQ = (212, 255, 62), (255, 92, 84), (170, 110, 255), (255, 200, 50), (60, 226, 240)
ORNG, PNK, SKY, LEAF = (255, 122, 24), (255, 90, 170), (90, 170, 255), (60, 226, 110)
CLASSIC = ((142, 142, 147), (255, 84, 32), (250, 250, 252))
FACES20 = [
    ('Volt Flip Lime', volt_flip, (VLT, ORNG), T1), ('Volt Flip Coral', volt_flip, (CORAL, SILVER), T2), ('Volt Flip Sky', volt_flip, (SKY, GOLD), T3),
    ('Volt Four Lime', volt_four, (VLT, WHITE), T1), ('Volt Four Violet', volt_four, (VIO, WHITE), T2), ('Volt Four Red', volt_four, (REDD, WHITE), T3),
    ('Volt Line Lime', volt_line, (VLT, ORNG), T1), ('Volt Line Aqua', volt_line, (AQ, WHITE), T2), ('Volt Line Pink', volt_line, (PNK, WHITE), T3),
    ('Volt Fade Sunset', volt_fade, ([(255, 226, 70), (255, 70, 60)], [(255, 150, 40), (214, 30, 110)], WHITE), T1),
    ('Volt Fade Aurora', volt_fade, ([(120, 255, 170), (40, 110, 255)], [(70, 230, 220), (140, 80, 255)], VLT), T2),
    ('Volt Fade Forest', volt_fade, ([WHITE, (90, 210, 120)], [(230, 255, 80), (20, 160, 90)], ORNG), T3),
    ('Volt Vital Lime', volt_vital, (VLT, ORNG), T1), ('Volt Vital Orange', volt_vital, (ORNG, GOLD), T2), ('Volt Vital Mint', volt_vital, (MINT, PNK), T3),
    ('Arcs Core Classic', arcs_core, (CLASSIC, (255, 226, 206)), T1), ('Arcs Core Ocean', arcs_core, (((44, 98, 214), (30, 196, 220), (200, 244, 255)), WHITE), T2),
    ('Arcs Core Neon', arcs_core, ((PNK, VIO, VLT), WHITE), T3),
    ('Arcs Rise Classic', arcs_rise, (CLASSIC, (255, 84, 32)), T1), ('Arcs Rise Sunset', arcs_rise, ((REDD, ORNG, GOLD), GOLD), T2),
    ('Arcs Rise Forest', arcs_rise, (((30, 130, 90), LEAF, VLT), VLT), T3),
    ('Arcs Corner Classic', arcs_corner, (CLASSIC, (255, 84, 32)), T1), ('Arcs Corner Candy', arcs_corner, ((VIO, PNK, (255, 206, 120)), PNK), T2),
    ('Arcs Corner Ice', arcs_corner, (((50, 110, 230), SKY, (214, 244, 255)), SKY), T3),
    ('Arcs Slim Classic', arcs_slim, (CLASSIC, WHITE), T1), ('Arcs Slim Lime', arcs_slim, (((130, 140, 124), VLT, WHITE), WHITE), T2),
    ('Arcs Slim Rose', arcs_slim, (((150, 110, 124), (255, 130, 160), (255, 226, 214)), WHITE), T3),
    ('Arcs Side Classic', arcs_side, (CLASSIC, (255, 84, 32)), T1), ('Arcs Side Aqua', arcs_side, (((20, 120, 150), AQ, WHITE), AQ), T2),
    ('Arcs Side Gold', arcs_side, (((150, 96, 30), GOLD, (255, 244, 210)), GOLD), T3)]

if __name__ == '__main__':
    main(FACES20, sys.argv[1], sys.argv[2:])
