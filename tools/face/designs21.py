"""48 variants of the user's other favourites: two new layouts of each, in three colours each.
python -X utf8 designs21.py <out dir> [name part ...]   (run from tools/face)

Red Outline -> Outline Swap, Outline Stack; Live 6 -> Lean Rail, Lean Rush; Live 5 -> Disc Core, Disc Pair;
Duo Live -> Duo Card, Duo Side; Photo 6 Bold -> Gauge Bold, Track Bold; Photo 7 -> Thin Flip, Thin Stack;
Green Bokeh -> Bokeh Wide, Bokeh Line; Compass Duo -> Compass Low, Compass Full. Every number is live.
"""
from designs20 import *


def row_icons(c, y, col, week=True):
    c.heart(99 if week else 85, y, 6.5, col); shoe(c, 155 if week else 142, y, 8.5, col)


def row(bg, els, y, col, week=True):
    """One line of values: weekday, day, heart rate, steps."""
    f = R(18, 600, 88)
    if week:
        live(bg, els, WEEKDAY, 22, y, f, col, LEFT)
    live(bg, els, DAY, 65 if week else 42, y, f, WHITE, LEFT)
    live(bg, els, HEART, 109 if week else 95, y, f, WHITE, LEFT)
    live(bg, els, STEPS, 167 if week else 155, y, f, WHITE, LEFT)


def fill(e, inner, col):
    for im, m in zip(e.glyphs.images, inner):
        im.paste(col, (0, 0, *im.size), m)


# ================================================================ Red Outline

def outline_swap(col, line):
    c = Canvas(BK); row_icons(c, 246, col)
    bg, els = c.done(), []
    p = tall_paths(33, 152, 17, hook=.98)
    m, inner = drawn(p, 54, 172, 33, 152, 17), hollow(p, 54, 172, 33, 152, 17, 2.2)
    fill(place(bg, els, HOUR, 11, 112, m, line, LEFT), inner, BK)
    place(bg, els, MINUTE, 121, 112, m, col, LEFT)
    row(bg, els, 246, col)
    return bg, els


def outline_stack(col, line):
    c = Canvas(BK); row_icons(c, 252, col)
    bg, els = c.done(), []
    m, inner = slanted(94, 102, 78, 0, 6, line=2.4)
    place(bg, els, HOUR, 120, 68, m, col)
    fill(place(bg, els, MINUTE, 120, 178, m, line), inner, BK)
    row(bg, els, 252, col)
    return bg, els


# ================================================================ Live 6 Lime

def lean_rail(col, sec):
    """Battery rises on the left edge, the week on the right one."""
    c = Canvas(BK); row_icons(c, 252, sec)
    bg, els = c.done(), []
    left, right = ([(x, 226 - 176 * i / 70) for i in range(71)] for x in (15, 225))
    levels(bg, els, (9, 44, 22, 233), lambda c, v: level_line(c, left, v, 8, sec, dim(sec, .25)))
    week_picture(bg, els, (218, 44, 231, 233), lambda c, n, name, spec: level_line(c, right, n / 7, 8, col, dim(col, .25)))
    m = slanted(78, 98, 64, .14, 6)
    place(bg, els, HOUR, 116, 74, m, col); place(bg, els, MINUTE, 124, 181, m, WHITE)
    row(bg, els, 252, sec)
    return bg, els


def lean_rush(col, sec):
    """The time in one line between streaks of speed."""
    c = Canvas(BK)
    for i in range(6):
        for x, y, way in ((222 - 17 * i, 48, 1), (18 + 17 * i, 232, -1)):
            c.poly([(x, y - 18), (x + 9 * -way, y - 18), (x - 9 * way - 7, y + 18), (x - 7, y + 18)], dim(col, 1 - i * .16))
    txt(c, 58, 63, '%', (15, 600), SILVER, 'lm')
    shoe(c, 142, 219, 9, sec); c.heart(142, 244, 7, sec)
    bg, els = c.done(), []
    m = slanted(55, 98, 44, .19, 6)
    place(bg, els, HOUR, 118, 140, m, WHITE, RIGHT); place(bg, els, MINUTE, 122, 140, m, col, LEFT)
    f = R(21, 700, 88)
    live(bg, els, WEEKDAY, 24, 38, f, sec, LEFT); live(bg, els, DAY, 76, 38, f, WHITE, LEFT)
    live(bg, els, BATT_PCT, 56, 63, R(18, 600, 88), SILVER, RIGHT); live(bg, els, SECOND, 84, 63, R(18, 600, 88), SILVER, LEFT)
    live(bg, els, STEPS, 156, 220, f, WHITE, LEFT); live(bg, els, HEART, 156, 245, f, WHITE, LEFT)
    return bg, els


# ================================================================ Live 5 Yellow

INK = (10, 10, 8)


def disc_core(disc, dot):
    X, Y, r = 120, 121, 104
    c = Canvas(BK); row_icons(c, 252, disc)
    c.ellipse((X - r, Y - r, X + r, Y + r), disc)
    for i in range(60):
        c.line([polar(r - 4, i * 6, X, Y), polar(r - (13 if i % 5 == 0 else 9), i * 6, X, Y)], INK if i % 5 == 0 else dim(disc, .55), 3 if i % 5 == 0 else 1)
    bg, els = c.done(), []
    m = slanted(52, 70, 44, .13, 5)
    place(bg, els, HOUR, 116, 85, m, INK); place(bg, els, MINUTE, 124, 158, m, INK)
    row(bg, els, 252, disc)

    def mark(d, cx, py, k):
        d.rounded_rectangle((cx - 2.5 * k, py - 101 * k, cx + 2.5 * k, py - 85 * k), radius=2.5 * k, fill=dot)
    return bg, els + [hand(SECOND, art_hand(101, 2, mark, 10, disc), X, Y)]


def disc_pair(disc, shade):
    """The hour on a full disc, the minute on a dark one."""
    c = Canvas(BK)
    c.ellipse((16, 18, 148, 150), disc)
    c.ellipse((92, 130, 224, 262), shade, outline=disc, width=3)
    c.heart(44, 172, 7, disc); shoe(c, 46, 216, 9, disc)
    txt(c, 211, 99, '%', (15, 600), disc)
    bg, els = c.done(), []
    m = slanted(50, 66, 42, .13, 5)
    place(bg, els, HOUR, 82, 84, m, INK); place(bg, els, MINUTE, 158, 196, m, disc)
    f = R(19, 700, 88)
    live(bg, els, WEEKDAY, 192, 46, f, disc); live(bg, els, DAY, 192, 70, f, WHITE)
    live(bg, els, BATT_PCT, 203, 99, R(17, 600, 85), WHITE, RIGHT)
    live(bg, els, HEART, 44, 191, f, WHITE); live(bg, els, STEPS, 50, 235, R(17, 600, 85), WHITE)
    return bg, els


# ================================================================ Duo Live Lime

def duo_card(col, dark):
    c = Canvas(BK)
    c.rect((12, 10, 228, 122), col, r=36); c.rect((12, 158, 228, 270), dark, r=36)
    row_icons(c, 140, col)
    bg, els = c.done(), []
    m = scaled(R(400, 900, 100), 90, 88, 76)
    place(bg, els, HOUR, 120, 66, m, INK); place(bg, els, MINUTE, 120, 214, m, col)
    row(bg, els, 140, col)
    return bg, els


def duo_side(col, dark):
    c = Canvas(BK)
    c.rect((10, 12, 117, 222), col, r=30); c.rect((123, 12, 230, 222), dark, r=30)
    row_icons(c, 249, col)
    bg, els = c.done(), []
    m = drawn(tall_paths(28, 156, 14, hook=.93), 45, 174, 28, 156, 14)
    place(bg, els, HOUR, 18, 117, m, INK, LEFT); place(bg, els, MINUTE, 131, 117, m, col, LEFT)
    row(bg, els, 249, col)
    return bg, els


# ================================================================ Photo 6 Bold

def gauge_bold(ink, mark):
    c = Canvas(BK); row_icons(c, 254, mark, week=False)
    tick_stroke(c, 32, 150, 40, mark)
    bg, els = c.done(), []
    left, right = ring_part(116, -54, -8), ring_part(116, 8, 54)
    levels(bg, els, (18, 16, 112, 80), lambda c, v: level_line(c, left, v, 8, ink, dim(ink, .25)))
    week_picture(bg, els, (128, 16, 222, 80), lambda c, n, name, spec: level_line(c, right, n / 7, 8, mark, dim(mark, .25)))
    m = slanted(62, 80, 51, .14, 6)
    place(bg, els, HOUR, 113, 97, m, ink); place(bg, els, MINUTE, 127, 183, m, ink)
    f = R(17, 600, 88)
    live(bg, els, BATT_PCT, 28, 94, f, WHITE); live(bg, els, WEEKDAY, 211, 94, f, mark)
    live(bg, els, SECOND, 212, 150, R(22, 300), SILVER)
    row(bg, els, 254, mark, week=False)
    return bg, els


def track_bold(ink, mark):
    """Heavy leaning digits inside a ring of seconds."""
    c = Canvas(BK)
    for i in range(60):
        big = i % 5 == 0
        c.line([polar(115, i * 6), polar(103 if big else 109, i * 6)], ink if big else (96, 96, 100), 3 if big else 1)
    c.heart(22, 21, 6.5, mark); bolt(c, 20, 261, 7, mark); shoe(c, 170, 263, 8, mark)
    bg, els = c.done(), []
    m = slanted(62, 78, 51, .14, 6)
    place(bg, els, HOUR, 114, 98, m, ink); place(bg, els, MINUTE, 126, 183, m, mark)
    f = R(17, 600, 88)
    live(bg, els, HEART, 32, 22, f, WHITE, LEFT); live(bg, els, BATT_PCT, 30, 262, f, WHITE, LEFT)
    live(bg, els, WEEKDAY, 206, 19, f, mark); live(bg, els, STEPS, 182, 263, R(14, 600, 80), WHITE, LEFT)

    def dash(d, cx, py, k):
        d.rounded_rectangle((cx - 2.5 * k, py - 117 * k, cx + 2.5 * k, py - 99 * k), radius=2.5 * k, fill=mark)
    return bg, els + [hand(SECOND, art_hand(117, 2, dash, 10, BK))]


# ================================================================ Photo 7 Rose

def thin_line(bg, els, y, col):
    def line(c, v):
        c.rect((20, y - .6, 220, y + .6), (62, 62, 66))
        if v:
            c.rect((20, y - 1.4, 20 + 200 * v, y + 1.4), col)
    levels(bg, els, (16, y - 5, 224, y + 5), line)


def thin_flip(col):
    """The minute is the tall one, the hour stands small beside it."""
    c = Canvas(BK); row_icons(c, 236, col)
    bg, els = c.done(), []
    place(bg, els, HOUR, 14, 60, pen(30, 50, 22, 40, 2.8, butt=True), WHITE, LEFT)
    place(bg, els, MINUTE, 78, 106, pen(76, 156, 60, 142, 6, butt=True), col, LEFT)
    live(bg, els, AMPM, 44, 104, R(17, 500), MUTE); live(bg, els, SECOND, 44, 166, R(24, 300), MUTE)
    thin_line(bg, els, 204, col)
    row(bg, els, 236, col)
    return bg, els


def thin_stack(col):
    c = Canvas(BK)
    c.heart(200, 101, 7, col); shoe(c, 201, 156, 9, col)
    bg, els = c.done(), []
    m = pen(76, 104, 60, 92, 5, butt=True)
    place(bg, els, HOUR, 16, 74, m, WHITE, LEFT); place(bg, els, MINUTE, 16, 190, m, col, LEFT)
    f = R(18, 500, 90)
    live(bg, els, WEEKDAY, 200, 38, f, col); live(bg, els, DAY, 200, 61, f, SOFT)
    live(bg, els, HEART, 200, 120, f, SOFT); live(bg, els, STEPS, 200, 176, R(17, 500, 85), SOFT)
    live(bg, els, SECOND, 200, 224, R(28, 300), MUTE)
    thin_line(bg, els, 256, col)
    return bg, els


# ================================================================ Green Bokeh

def lights(glow, seed, keep, n=80):
    """Soft discs of light all over the screen; the boxes in keep stay black, because live fields stand there."""
    rnd = random.Random(seed)
    light = np.zeros((H, W, 3))
    yy, xx = np.mgrid[0:H, 0:W]
    done = 0
    while done < n:
        q, x, y = rnd.uniform(3, 11), rnd.uniform(6, 234), rnd.uniform(6, 274)
        if any(b[0] - q - 3 < x < b[2] + q + 3 and b[1] - q - 3 < y < b[3] + q + 3 for b in keep):
            done += .1
            continue
        r = np.hypot(xx - x, yy - y)
        disc = np.clip((q - r) / 1.6 + .5, 0, 1) * (.7 + .3 * (r / q)) + np.exp(-(r / q / 1.5) ** 2) * .18
        light += disc[..., None] * np.array(glow) * rnd.uniform(.3, 1.1)
        done += 1
    for b in keep:
        light[b[1]:b[3], b[0]:b[2]] = 0
    return Image.fromarray(np.clip(light, 0, 255).astype('uint8'))


def bokeh_wide(col, glow, seed):
    keep = ((0, 94, 240, 186), (62, 34, 178, 62), (0, 238, 240, 264))
    bg, els = over(lights(glow, seed, keep), lambda c: (c.heart(56, 251, 7, col), shoe(c, 128, 251, 9, col))), []
    m = [i.convert('L') for i in strokes(BLOCKS, 55, 84, 33, 66, 15, WHITE, BK, slope=.16, butt=True).images]
    place(bg, els, HOUR, 117, 140, m, WHITE, RIGHT); place(bg, els, MINUTE, 123, 140, m, col, LEFT)
    f = R(21, 700, 85)
    live(bg, els, WEEKDAY, 114, 48, f, col, RIGHT); live(bg, els, DAY, 126, 48, f, WHITE, LEFT)
    live(bg, els, HEART, 68, 252, f, WHITE, LEFT); live(bg, els, STEPS, 142, 252, f, WHITE, LEFT)
    return bg, els


def bokeh_line(col, glow, seed):
    keep = ((44, 22, 196, 222), (0, 238, 240, 264))
    bg, els = over(lights(glow, seed, keep, 90), lambda c: row_icons(c, 251, col)), []
    m, inner = slanted(70, 94, 57, .13, 6, line=2.2)
    fill(place(bg, els, HOUR, 116, 72, m, WHITE), inner, BK); place(bg, els, MINUTE, 124, 172, m, col)
    row(bg, els, 251, col)
    return bg, els


# ================================================================ Compass Duo

def compass_low(col, dial):
    """The dial below, two round fields beside it, the ruler on top shows the battery."""
    X, Y, r = 152, 174, 78
    card = mix(BK, dial, .75)
    c = Canvas(BK)
    c.ellipse((X - r, Y - r, X + r, Y + r), dial)
    c.ticks(X, Y, r - 3, 60, 5, mix(dial, WHITE, .45), 1, every=5, long=(11, 3))
    for y in (128, 194):
        c.ellipse((10, y - 29, 68, y + 29), card)
    c.heart(39, 115, 7, col); shoe(c, 25, 250, 8.5, col)
    for k in range(31):
        x = 45 + 5 * k
        c.line([(x, 34), (x, 20 if k % 6 == 0 else 27)], dim(WHITE, .8 if k % 6 == 0 else .45), 1)
    colon_dots(c, 120, 62, 77, 2.8, col)
    bg, els = c.done(), []
    levels(bg, els, (36, 36, 204, 48), lambda c, v: c.poly([(45 + 150 * v, 37), (39 + 150 * v, 46), (51 + 150 * v, 46)], col))
    clock(bg, els, 120, 70, R(38, 700, 92), WHITE, 9)
    f = R(18, 700, 88)
    live(bg, els, HEART, 39, 136, f, WHITE); live(bg, els, WEEKDAY, 39, 184, f, col); live(bg, els, DAY, 39, 206, f, WHITE)
    live(bg, els, STEPS, 37, 251, R(17, 600, 85), WHITE, LEFT)
    return bg, els + [hand(HOUR, make_hand(42, 8, 7, WHITE, dial), X, Y), hand(MINUTE, make_hand(64, 10, 5, WHITE, dial), X, Y),
                      hand(SECOND, make_hand(70, 14, 2, col, dial, hub=4, hub_color=col), X, Y)]


def compass_full(col, dial):
    """A compass card as large as the screen."""
    c = Canvas(BK)
    c.ellipse((4, 24, 236, 256), dial)
    card = mix(dial, WHITE, .09)
    for i in range(72):
        big = i % 6 == 0
        c.line([polar(112, i * 5), polar(101 if big else 106, i * 5)], col if i % 18 == 0 else mix(dial, WHITE, .75 if big else .35), 3 if big else 1)
    for i, s in enumerate(('N', '30', '60', 'E', '120', '150', 'S', '210', '240', 'W', '300', '330')):
        x, y = polar(89, i * 30)
        txt(c, x, y, s, (19, 800) if i % 3 == 0 else (12, 600, 90), col if i % 3 == 0 else mix(dial, WHITE, .6))
    for x in (76, 164):
        c.ellipse((x - 23, 117, x + 23, 163), card)
    c.heart(76, 129, 5.5, col)
    colon_dots(c, 120, 184, 194, 2, col)
    bg, els = c.done(), []
    levels(bg, els, (141, 117, 188, 164), lambda c, v: level_line(c, ring_part(20, 0, 360, 164, 140), v, 4, col, mix(card, col, .25)))
    f = R(16, 700, 85)
    live(bg, els, HEART, 76, 147, f, WHITE); live(bg, els, BATT_PCT, 164, 140, R(15, 700, 82), WHITE)
    live(bg, els, WEEKDAY, 117, 86, f, col, RIGHT); live(bg, els, DAY, 123, 86, f, WHITE, LEFT)
    clock(bg, els, 120, 189, R(23, 700, 92), WHITE, 6)
    return bg, els + [hand(HOUR, make_hand(52, 9, 8, WHITE, dial)), hand(MINUTE, make_hand(82, 11, 6, WHITE, dial)),
                      hand(SECOND, make_hand(98, 16, 2, col, dial, hub=5, hub_color=col))]


SILV = (214, 220, 224)


def three(name, fn, *sets):
    return [(f'{name} {s[0]}', fn, s[1:], t) for s, t in zip(sets, (T1, T2, T3))]


FACES21 = (
    three('Outline Swap', outline_swap, ('Red', REDD, WHITE), ('Lime', VLT, WHITE), ('Sky', SKY, WHITE))
    + three('Outline Stack', outline_stack, ('Red', REDD, WHITE), ('Gold', GOLD, WHITE), ('Mint', MINT, WHITE))
    + three('Lean Rail', lean_rail, ('Lime', VLT, AQ), ('Orange', ORNG, GOLD), ('Pink', PNK, VIO))
    + three('Lean Rush', lean_rush, ('Lime', VLT, AQ), ('Red', REDD, ORNG), ('Blue', SKY, MINT))
    + three('Disc Core', disc_core, ('Yellow', (255, 214, 20), (226, 30, 30)), ('Orange', ORNG, WHITE), ('Mint', MINT, (226, 30, 60)))
    + three('Disc Pair', disc_pair, ('Yellow', (255, 214, 20), (36, 30, 4)), ('Coral', CORAL, (40, 14, 12)), ('Aqua', AQ, (6, 34, 38)))
    + three('Duo Card', duo_card, ('Lime', VLT, (26, 32, 12)), ('Coral', CORAL, (40, 16, 16)), ('Sky', SKY, (12, 26, 44)))
    + three('Duo Side', duo_side, ('Lime', VLT, (26, 32, 12)), ('Violet', VIO, (28, 18, 44)), ('Gold', GOLD, (40, 32, 10)))
    + three('Gauge Bold', gauge_bold, ('Silver', SILV, (255, 92, 40)), ('Gold', (244, 214, 150), REDD), ('Ice', (190, 230, 255), SKY))
    + three('Track Bold', track_bold, ('Silver', SILV, (255, 92, 40)), ('Lime', WHITE, VLT), ('Aqua', WHITE, AQ))
    + three('Thin Flip', thin_flip, ('Rose', (240, 176, 160)), ('Gold', (240, 200, 110)), ('Ice', (150, 210, 255)))
    + three('Thin Stack', thin_stack, ('Rose', (240, 176, 160)), ('Lilac', (200, 170, 255)), ('Mint', MINT))
    + three('Bokeh Wide', bokeh_wide, ('Green', (42, 240, 92), (10, 130, 76), 5), ('Violet', VIO, (90, 40, 190), 15), ('Fire', ORNG, (190, 60, 10), 25))
    + three('Bokeh Line', bokeh_line, ('Green', (42, 240, 92), (10, 130, 76), 6), ('Aqua', AQ, (10, 110, 150), 16), ('Rose', (255, 104, 160), (170, 26, 90), 26))
    + three('Compass Low', compass_low, ('Orange', (255, 150, 24), (22, 24, 28)), ('Teal', (40, 226, 190), (10, 36, 34)), ('Red', REDD, (36, 16, 20)))
    + three('Compass Full', compass_full, ('Orange', (255, 150, 24), (22, 24, 28)), ('Teal', (40, 226, 190), (8, 32, 32)), ('Lime', VLT, (22, 28, 12))))

if __name__ == '__main__':
    main(FACES21, sys.argv[1], sys.argv[2:])
