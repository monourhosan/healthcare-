"""17 faces after the user's photos of 25 Dec (third set, and ten colours of its split face). python -X utf8 designs13.py <out dir>   (run from tools/face)

Tile Lime / Sage (thick tiles), Outline White / Pink, Split Grey, Lean Silver, Polar Map (world time dial).
The red dot blinks with the seconds: its field shows the seconds with dots instead of digits (bright for even ones, dark for
odd ones) and a black patch hides the tens. The sports maker's logo is a plain stroke here. The photo of the map dial shows
no hands, so they are ours. land110.json: Natural Earth coastlines, public domain.
"""
import json, os, sys
from designs12 import *
from designs8 import strokes, tick_stroke
from designs10 import BLOCKS, rounded

# Centre lines of the tile digits in a 1 x 1 box: a round pen makes round corners outside and square ones inside.
TILE = [[[(0, 0), (1, 0), (1, 1), (0, 1), (0, 0)]], [[(.56, 0), (1, 0), (1, 1)]], [[(0, 0), (1, 0), (1, .5), (0, .5), (0, 1), (1, 1)]],
        [[(0, 0), (1, 0), (1, 1), (0, 1)], [(0, .5), (1, .5)]], [[(0, 0), (0, .55), (1, .55)], [(1, 0), (1, 1)]],
        [[(1, 0), (0, 0), (0, .5), (1, .5), (1, 1), (0, 1)]], [[(1, 0), (0, 0), (0, 1), (1, 1), (1, .5), (0, .5)]], [[(0, 0), (1, 0), (0, 1)]],
        [[(0, 0), (1, 0), (1, 1), (0, 1), (0, 0)], [(0, .5), (1, .5)]], [[(1, .5), (0, .5), (0, 0), (1, 0), (1, 1), (0, 1)]]]


# The rounded digits of Split Grey, with a plain 4 like the photo's typeface.
WIDE_CUT = [BLOCKS[0], [BLOCKS[1][0][:-1] + [(.62, 1.13)]]] + BLOCKS[2:4] + [[[(0, -.13), (0, .62), (1, .62)], [(1, -.13), (1, 1.13)]]] + BLOCKS[5:]


def tiles(gw, gh, inkw, inkh, widths):
    """Masks of the tile digits; a second width inside the first leaves an outline."""
    k, out, p = 6, [], widths[0]
    for lines in TILE:
        m = Image.new('L', (gw * k, gh * k), 0)
        d = ImageDraw.Draw(m)
        for i, wd in enumerate(widths):
            col = 0 if i % 2 else 255
            for ln in lines:
                pts = [(((gw - inkw + p) / 2 + x * (inkw - p)) * k, ((gh - inkh + p) / 2 + y * (inkh - p)) * k) for x, y in ln]
                d.line(pts, fill=col, width=round(wd * k))
                for x, y in pts:
                    d.ellipse((x - wd * k / 2, y - wd * k / 2, x + wd * k / 2, y + wd * k / 2), fill=col)
        out.append(m.resize((gw, gh), Image.LANCZOS))
    return out


def dot(bg, els, col, y=10):
    """The photos' red dot, live: it blinks with the seconds."""
    n, ims = 12, []
    for i in range(10):
        im = Image.new('RGB', (n * 8, n * 8), BK)
        ImageDraw.Draw(im).ellipse((8, 8, n * 8 - 9, n * 8 - 9), fill=dim(col, .3) if i % 2 else col)
        ims.append(im.resize((n, n), Image.LANCZOS))
    els += [digits(SECOND, 114 - n, y - n // 2, Glyphs(ims)), fixed(114 - n, y - n // 2, Image.new('RGB', (n, n), BK))]


def tile(top, low, red=None):
    bg, els = Image.new('RGB', (W, H), BK), []
    h, a, b = (125, 82, 208) if red else (131, 74, 206)
    m = tiles(111, h, 102, h - 8, (31,))
    place(bg, els, HOUR, 9, a, m, top, LEFT)
    place(bg, els, MINUTE, 9, b, m, low, LEFT)
    if red:
        dot(bg, els, red)
    return bg, els


def outline(col, big, red=None):
    bg, els = Image.new('RGB', (W, H), BK), []
    m = tiles(111, 125, 102, 117, (31, 23.5)) if big else tiles(95, 112, 84, 99, (25, 20))
    x, a, b = (9, 82, 208) if big else (25, 85, 198)
    place(bg, els, HOUR, x, a, m, col, LEFT)
    place(bg, els, MINUTE, x, b, m, col, LEFT)
    if red:
        dot(bg, els, red)
    return bg, els


def split():
    """White on black above the line, black on grey below it; the hour reaches over the line and changes colour there."""
    LINE, STONE = 138, (126, 126, 123)
    c = Canvas(BK)
    c.d.rounded_rectangle([v * S for v in (10, LINE - 60, 230, 268)], radius=36 * S, fill=STONE)
    c.rect((0, 0, 240, LINE), BK)
    bg, els = c.done(), []
    big = [i.convert('L') for i in strokes(WIDE_CUT, 98, 138, 71, 109, 24, WHITE, BK, butt=True).images]
    low = [i.convert('L') for i in strokes(WIDE_CUT, 98, 98, 71, 71, 22, WHITE, BK, butt=True).images]
    e = place(bg, els, HOUR, 22, 81, big, WHITE, LEFT)
    for i, m in enumerate(big):
        im = e.on.copy()
        fg = Image.new('RGB', im.size, WHITE)
        fg.paste(BK, (0, LINE - e.y, im.width, im.height))
        im.paste(fg, (0, 0), m)
        e.glyphs.images[i] = im
    place(bg, els, MINUTE, 22, 209, low, BK, LEFT)
    return bg, els


def split_duo(ink, field, tall):
    """The split face closer to its photo: one row is tall and runs through the line, where it turns from ink to black.
    tall is 'minute' or 'hour'. The photo mixes tall and short digits in one row; both digits of a number share one size here."""
    LINE, PEN, GW = 141, 24, 101
    c = Canvas(BK)
    mask = Image.new('L', c.im.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([v * S for v in (8, LINE - 60, 232, 270)], radius=30 * S, fill=255)
    mask.paste(0, (0, 0, W * S, LINE * S))
    fill = Image.new('RGB', c.im.size, BK)
    fill.paste(ramp((W * S, (270 - LINE) * S), field), (0, LINE * S))
    c.im.paste(fill, (0, 0), mask)
    bg, els = c.done(), []
    rows = ((HOUR, 12, 102), (MINUTE, 108, 260)) if tall == 'minute' else ((HOUR, 12, 160), (MINUTE, 168, 260))
    for show, y0, y1 in rows:
        bh = y1 - y0 - PEN
        e_ = PEN / 2 / bh                       # flat ends reach as far as the round corners of the other digits
        cut = list(BLOCKS)
        cut[1] = [[(-.02, .2 * 90 / bh), (.5, 0), (.66, 0), (.66, 1 + e_)]]
        cut[4] = [[(0, -e_), (0, .62), (1, .62)], [(1, -e_), (1, 1 + e_)]]
        cut[5] = [[(1, 0), (-PEN / 2 / (GW - PEN - 4), 0)], BLOCKS[5][1]]
        cut[7] = [rounded([(0, 0), (1, 0), (.32, 1 + e_)], .16)]
        masks = [i.convert('L') for i in strokes(cut, GW, y1 - y0, GW - PEN - 4, bh, PEN, WHITE, BK, butt=True).images]
        e = place(bg, els, show, 120 - GW, (y0 + y1) // 2, masks, ink, LEFT)
        for i, m in enumerate(masks):
            im, fg = e.on.copy(), Image.new('RGB', e.on.size, ink)
            if e.y + im.height > LINE:
                fg.paste(BK, (0, max(0, LINE - e.y), im.width, im.height))
            im.paste(fg, (0, 0), m)
            e.glyphs.images[i] = im
    return bg, els


def lean():
    c = Canvas(BK)
    tick_stroke(c, 118, 256, 52, (250, 92, 44))
    bg, els = c.done(), []
    m = scaled(R(300, 900, 100), 74, 95, 63, .17, one=5)
    place(bg, els, HOUR, 46, 82, m, (197, 204, 207), LEFT)
    place(bg, els, MINUTE, 46, 184, m, (197, 204, 207), LEFT)
    dot(bg, els, (246, 66, 62))
    return bg, els


CITIES = {0: 'LON', 1: 'PAR', 2: 'CAI', 3: 'JED', 4: 'DXB', 5: 'KHI', 6: 'DAC', 7: 'BKK', 8: 'SIN', 9: 'TYO', 10: 'SYD', 11: 'NOU', 12: 'WLG',
          13: 'TBU', -1: 'PDL', -2: 'FEN', -3: 'RIO', -4: 'SCL', -5: 'NYC', -6: 'CHI', -7: 'DEN', -8: 'LAX', -9: 'ANC', -10: 'HNL', -11: 'MDY'}


def polar_map():
    DIAL, SEA, LAND, BLUE = (9, 11, 17), (16, 19, 28), (176, 168, 180), (0, 148, 200)
    MR = 80
    c = Canvas(DIAL)
    c.rect((3, 3, 237, 277), (17, 21, 31), r=42, outline=(44, 58, 88), width=1)
    c.rect((31, 31, 209, 249), (7, 9, 14), r=30)
    c.ellipse((120 - MR, 140 - MR, 120 + MR, 140 + MR), SEA)
    # the world seen from above the North Pole, London's meridian at the top, down to 12 degrees south
    k = 2
    m = Image.new('L', (W * S * k, H * S * k), 0)
    d = ImageDraw.Draw(m)

    def at(lon, lat):
        x, y = polar((90 - lat) / 102 * MR, lon)
        return x * S * k, y * S * k
    for ring in json.load(open(os.path.join(HERE, 'land110.json'))):
        if max(p[1] for p in ring) < -12:
            continue
        pts = []
        for (x0, y0), (x1, y1) in zip(ring, ring[1:]):
            n = max(1, int(max(abs(x1 - x0), abs(y1 - y0)) / 3)) if abs(x1 - x0) < 180 else 1
            pts += [at(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n) for i in range(n)]
        d.polygon(pts, fill=255)
    disc = Image.new('L', m.size, 0)
    ImageDraw.Draw(disc).ellipse([v * S * k for v in (120 - MR, 140 - MR, 120 + MR, 140 + MR)], fill=255)
    m = ImageChops.darker(m, disc).resize(c.im.size, Image.LANCZOS)
    c.im.paste(Image.new('RGB', c.im.size, LAND), (0, 0), m)
    c.d = ImageDraw.Draw(c.im)
    LINE = (74, 74, 86)
    for lat in (60, 30, 0):
        q = (90 - lat) / 102 * MR
        c.d.ellipse([v * S for v in (120 - q, 140 - q, 120 + q, 140 + q)], outline=LINE, width=2)
    for a in range(0, 360, 30):
        c.d.line([(x * S, y * S) for x, y in (polar(8, a), polar(MR, a))], fill=LINE, width=2)
    for i in range(60):
        if i % 5:
            c.d.line([(x * S, y * S) for x, y in (ray(i * 6, 33, 28), ray(i * 6, 38, 25))], fill=(150, 154, 164), width=2)
    for i in range(12):
        if i % 3:
            c.d.line([(x * S, y * S) for x, y in (ray(i * 30, 31, 30), ray(i * 30, 38, 25))], fill=BLUE, width=10)
    # twelve o'clock is a wedge, 3, 6 and 9 are bars, white at the outer end
    c.poly([(113.5, 31), (126.5, 31), (124, 62), (116, 62)], BLUE); c.poly([(113.5, 31), (126.5, 31), (126, 37), (114, 37)], WHITE)
    c.rect((116.5, 219, 123.5, 249), BLUE); c.rect((116.5, 243, 123.5, 249), WHITE)
    c.rect((31, 136.5, 50, 143.5), BLUE); c.rect((31, 136.5, 36, 143.5), WHITE)
    c.rect((190, 136.5, 209, 143.5), BLUE); c.rect((204, 136.5, 209, 143.5), WHITE)
    fc, fn, k = R(10 * S * 2, 500), R(11 * S * 2, 700), 2
    for off in range(-12, 15):
        if off == 14 or off == -14:
            a = 180
        else:
            a = off * 90 / 7
        flip = 90 < a % 360 < 270
        turn = a + (180 if flip else 0)
        if off in CITIES:
            turned(c, ray(a, 11, 38), CITIES[off], fc, k, (188, 192, 202), turn)
        turned(c, ray(a, 23, 32), 'UTC' if off == 0 else str(off), fn, k, WHITE, turn)
    bg = c.done()

    def frame(length, w):
        def paint(d, cx, py, k):
            def bar(h, y0, y1, col):
                d.polygon([(cx, y0 * k), (cx + h * k, (y0 + 7) * k), (cx + h * k, y1 * k), (cx - h * k, y1 * k), (cx - h * k, (y0 + 7) * k)], fill=col)
            bar(w + 1.2, 1, length + 1, (24, 26, 34))
            bar(w, 2.4, length + 1, WHITE)
            bar(w - 1.8, 9, length - 14, BLUE)
            d.ellipse((cx - 7 * k, py - 7 * k, cx + 7 * k, py + 7 * k), fill=WHITE)
        return art_hand(length, 8, paint, 18, (40, 42, 52))

    def sec(d, cx, py, k):
        d.rectangle((cx - .8 * k, py - 100 * k, cx + .8 * k, py + 20 * k), fill=(255, 92, 48))
        for r, col in ((4.6, (255, 92, 48)), (1.6, (20, 20, 24))):
            d.ellipse((cx - r * k, py - r * k, cx + r * k, py + r * k), fill=col)
    return bg, [hand(HOUR, frame(52, 4.4)), hand(MINUTE, frame(84, 3.8)), hand(SECOND, art_hand(100, 20, sec, 12, SEA))]


FACES13 = [('Tile Lime', tile, ((224, 240, 88), (246, 198, 178)), (10, 9)), ('Split Grey', split, (), (10, 9)),
           ('Outline White', outline, ((240, 240, 240), False), (10, 9)), ('Tile Sage', tile, ((166, 188, 158), (98, 134, 76), (206, 62, 44)), (15, 37)),
           ('Outline Pink', outline, ((206, 134, 176), True, (206, 48, 40)), (10, 9)), ('Lean Silver', lean, (), (9, 56)), ('Polar Map', polar_map, (), (10, 9)),
           ('Split Silver', split_duo, ((246, 246, 246), (134, 134, 130), 'minute'), (10, 9)),
           ('Split Blue', split_duo, (WHITE, (28, 112, 240), 'hour'), (10, 9)),
           ('Split Orange', split_duo, (WHITE, (255, 122, 20), 'minute'), (10, 9)),
           ('Split Red', split_duo, (WHITE, (228, 32, 48), 'hour'), (10, 9)),
           ('Split Green', split_duo, ((206, 255, 216), (36, 200, 108), 'minute'), (10, 9)),
           ('Split Gold', split_duo, ((255, 238, 196), (214, 168, 82), 'hour'), (10, 9)),
           ('Split Pink', split_duo, ((255, 216, 232), (255, 92, 162), 'minute'), (10, 9)),
           ('Split Purple', split_duo, ((228, 216, 255), (140, 96, 250), 'hour'), (10, 9)),
           ('Split Cyan', split_duo, ((206, 250, 255), (18, 200, 226), 'minute'), (10, 9)),
           ('Split Sunset', split_duo, ((255, 226, 186), [(255, 168, 50), (250, 92, 84), (206, 44, 132)], 'hour'), (10, 9))]

if __name__ == '__main__':
    out = sys.argv[1]
    os.makedirs(out, exist_ok=True)
    pick = [f for f in FACES13 if len(sys.argv) < 3 or any(a in f[0] for a in sys.argv[2:])]
    sheet = Image.new('RGB', (len(pick) * 250, 3 * 290), (90, 90, 90))
    for i, (name, fn, args, (hh, mm)) in enumerate(pick):
        bg, els = fn(*args)
        assert len(els) <= 15 and all(0 <= e.x < W and 0 <= e.y < H for e in els), name
        _, size = build(bg, els, os.path.join(out, name + '.bin'), pack_bg=True)
        print(f'{name:14s} {size:7d} B  elements={len(els):2d}  ' + ('; '.join(misfit(bg, els)) or 'OK'))
        for j, s in enumerate((dict(SAMPLE, hour=hh, minute=mm, second=34), WIDE, dict(LOW, minute=31 + 4 * i, second=51))):
            sheet.paste(render(bg, els, s), (i * 250 + 5, j * 290 + 5))
    sheet.save(os.path.join(out, 'sheet.png'))
