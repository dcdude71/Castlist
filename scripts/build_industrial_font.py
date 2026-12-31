#!/usr/bin/env python3
"""Builds the engraved lettering of the Industrial player style.

Run from the repository root:
    uv run --with fonttools==4.60.1 --with shapely==2.1.2 scripts/build_industrial_font.py
"""
import math
import unicodedata

from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen
from shapely.geometry import LineString, Point
from shapely.ops import unary_union

# Cap height is 84 units, from -42 (top) to 42 (baseline). Points are "x,y"; a trailing * rounds
# that corner, ";" starts a new stroke and "z" closes it.
STROKES = {
    'A': '-29,42 -4,-42 4,-42 29,42;-23,22 23,22',
    'B': '-26,0 26,0* 26,-42* -26,-42 -26,42 26,42* 26,0* 8,0',
    'C': '26,-29 26,-42* -26,-42* -26,42* 26,42* 26,29',
    'D': '-26,-42 26,-42* 26,42* -26,42z',
    'E': '27,-42 -26,-42 -26,42 27,42;-26,0 23,0',
    'F': '29,-42 -26,-42 -26,42;-26,0 22,0',
    'G': '26,-29 26,-42* -26,-42* -26,42* 26,42* 26,0 4,0',
    'H': '-26,-42 -26,42;26,-42 26,42;-26,0 26,0',
    'I': '0,-42 0,42',
    'J': '-23,29 -23,42* 23,42* 23,-42',
    'K': '-26,-42 -26,42;-26,0 -8,0;26,-42 -8,0 26,42',
    'L': '-23,-42 -23,42 24,42',
    'M': '-36,42 -36,-42 -29,-42 -4,42 4,42 29,-42 36,-42 36,42',
    'N': '-26,42 -26,-42 -19,-42 19,42 26,42 26,-42',
    'O': '0,-42 26,-42* 26,42* -26,42* -26,-42* 0,-42',
    'P': '-26,42 -26,-42 26,-42* 26,0* -26,0',
    'Q': '0,-42 26,-42* 26,34;14,40 -26,40* -26,-42* 0,-42;9,21 27,41',
    'R': '-26,42 -26,-42 26,-42* 26,1* -26,1;8,1 26,1* 26,42',
    'S': '26,-29 26,-42* -26,-42* -26,0* 26,0* 26,42* -26,42* -26,29',
    'T': '-26,-42 26,-42;0,-42 0,42',
    'U': '-26,-42 -26,42* 26,42* 26,-42',
    'V': '-29,-42 -4,42 4,42 29,-42',
    'W': '-39,-42 -24,42 -17,42 -4,-42 4,-42 17,42 24,42 39,-42',
    'X': '-26,-42 26,42;26,-42 -26,42',
    'Y': '-27,-42 0,1 27,-42;0,1 0,42',
    'Z': '-26,-42 26,-42 -26,42 26,42',
    '0': '0,-42 24,-42* 24,42* -24,42* -24,-42* 0,-42',
    '1': '-10,-42 9,-42 9,42',
    '2': '-25,-28 -25,-42* 25,-42* 25,-13 -25,28 -25,42 25,42',
    '3': '-25,-42 25,-42* 25,0* -11,0;8,0 25,0* 25,42* -25,42',
    '4': '-25,-42 -25,14 25,14;8,-4 8,42',
    '5': '20,-42 -22,-42 -22,-7 25,-7* 25,42* -23,42',
    '6': '2,-42 -25,4 -25,42* 25,42* 25,-6* -16,-6',
    '7': '-25,-42 25,-42 25,-38 -14,42',
    '8': '0,-42 25,-42* 25,0* -25,0* -25,-42* 0,-42;0,0 25,0* 25,42* -25,42* -25,0* 0,0',
    '9': '-2,42 25,-4 25,-42* -25,-42* -25,6* 16,6',
    ',': '2,38 -6,54',
    ';': '2,38 -6,54;0,-6 0,-5.9',
    '?': '-24,-24 -24,-42* 24,-42* 24,-4* 0,-4 0,14;0,42 0,41.9',
    '"': '-10,-42 -10,-28;10,-42 10,-28',
    '%': '18,-42 -18,42;-20,-42 -20,-28;20,28 20,42',
    '\u00b0': '0,-42 10,-42* 10,-20* -10,-20* -10,-42* 0,-42',
    ':': '0,-18 0,-17.9;0,24 0,24.1',
    '.': '0,42 0,41.9',
    '\u00b7': '0,0 0,0.1',
    '\u2022': '-3,0 3,0;0,-3 0,3',
    '-': '-18,0 18,0',
    '\u2013': '-22,0 22,0',
    '\u2014': '-32,0 32,0',
    '/': '16,-46 -16,46',
    '\\': '-16,-46 16,46',
    '|': '0,-46 0,46',
    '_': '-26,42 26,42',
    "'": '0,-42 0,-28',
    '+': '-20,0 20,0;0,-20 0,20',
    '=': '-20,-10 20,-10;-20,12 20,12',
    '*': '0,-42 0,-14;-12,-35 12,-21;12,-35 -12,-21',
    '<': '18,-22 -18,0 18,22',
    '>': '-18,-22 18,0 -18,22',
    '(': '10,-46 -8,-28 -8,28 10,46',
    ')': '-10,-46 8,-28 8,28 -10,46',
    '[': '10,-46 -8,-46 -8,46 10,46',
    ']': '-10,-46 8,-46 8,46 -10,46',
    '#': '-10,-34 -16,34;16,-34 10,34;-26,-12 28,-12;-28,12 26,12',
    '!': '0,-42 0,14;0,42 0,41.9',
    '&': '26,42 -20,-20 -20,-42* 10,-42* 10,-18 -26,14 -26,42* 8,42* 26,16',
    '@': '12,12 12,-14* -10,-14* -10,12* 26,12* 26,-42* -26,-42* -26,42* 22,42',
    '$': '26,-29 26,-42* -26,-42* -26,0* 26,0* 26,42* -26,42* -26,29;0,-54 0,54',
    '\u20ac': '26,-29 26,-42* -16,-42* -16,42* 26,42* 26,29;-30,-9 12,-9;-30,10 12,10',
    '\u00a3': '24,-29 24,-42* -12,-42* -12,42;-26,42 26,42;-26,2 12,2',
    '\u00c6': '36,-42 0,-42 -36,42;0,-42 0,42 36,42;0,0 30,0;-26,20 0,20',
    '\u0152': '40,-42 -34,-42* -34,42* 40,42;4,-42 4,42;4,0 34,0',
    '\u00d8': '0,-42 26,-42* 26,42* -26,42* -26,-42* 0,-42;20,-54 -20,54',
    '\u0141': '-23,-42 -23,42 24,42;-36,8 0,-12',
    '\u0110': '-26,-42 26,-42* 26,42* -26,42z;-38,0 0,0',
    '\u00de': '-26,-42 -26,42;-26,-24 26,-24* 26,20* -26,20',
    '\u1e9e': '-26,42 -26,-42* 24,-42 2,-8 26,-8* 26,42* 0,42',
    '\u00bf': '24,24 24,42* -24,42* -24,4* 0,4 0,-14;0,-42 0,-41.9',
    '\u00a1': '0,42 0,-14;0,-42 0,-41.9',
}
MARKS = {
    '\u0300': '5,-60 -9,-72',
    '\u0301': '-5,-60 9,-72',
    '\u0302': '-13,-60 0,-72 13,-60',
    '\u0303': '-15,-62 -5,-69 5,-63 15,-70',
    '\u0304': '-14,-65 14,-65',
    '\u0306': '-13,-72 -6,-62 6,-62 13,-72',
    '\u0307': '0,-66 0,-65.9',
    '\u0308': '-12,-66 -12,-65.9;12,-66 12,-65.9',
    '\u030a': '-7,-74 7,-74 7,-61 -7,-61z',
    '\u030b': '-12,-60 -3,-72;6,-60 15,-72',
    '\u030c': '-13,-72 0,-60 13,-72',
    '\u0326': '2,56 -4,66',
    '\u0327': '2,44 -5,62',
    '\u0328': '10,44 2,58 12,62',
}
ALIASES = {
    '\u2019': "'", '\u2018': "'", '`': "'", '\u00b4': "'", '\u201c': '"', '\u201d': '"', '\u201e': '"',
    '\u00ab': '"', '\u00bb': '"', '\u2010': '-', '\u2011': '-', '\u2212': '-', '\u30fb': '\u00b7',
    '\u00df': '\u1e9e', '\u0131': 'I',
}
SPACES = {' ': 34, '\u00a0': 34, '\u202f': 20, '\u2009': 20}
RADIUS, GAP, SCALE, UPM = 9.5, 13, 700 / 84, 1000
ASCENT, DESCENT = 1000, 230


def corner(point, other):
    length = math.dist(point, other)
    k = min(RADIUS, length / 2) / length
    return point[0] + (other[0] - point[0]) * k, point[1] + (other[1] - point[1]) * k


def lines(strokes):
    for stroke in strokes.split(';'):
        closed = stroke.endswith('z')
        tokens = stroke.rstrip('z').split()
        points = [tuple(float(v) for v in t.rstrip('*').split(',')) for t in tokens]
        path = []
        for i, point in enumerate(points):
            if not tokens[i].endswith('*') or i in (0, len(points) - 1):
                path.append(point)
                continue
            a, b = corner(point, points[i - 1]), corner(point, points[i + 1])
            for step in range(9):
                t = step / 8
                path.append(tuple((1 - t) ** 2 * a[n] + 2 * t * (1 - t) * (0.1 * (a[n] + b[n]) / 2 + 0.9 * point[n])
                                  + t ** 2 * b[n] for n in (0, 1)))
        if closed:
            path.append(path[0])
        yield path


def shape(strokes, pen):
    parts = []
    for path in lines(strokes):
        line = LineString(path)
        round_line = line.buffer(pen / 2, quad_segs=6) if line.length > 0.5 else Point(path[0]).buffer(pen * .57, 8)
        parts.append(round_line)
    return unary_union(parts).simplify(0.08)


def extent(strokes):
    xs = [p[0] for path in lines(strokes) for p in path]
    return min(xs), max(xs)


def draw(outline, shift):
    pen = TTGlyphPen(None)
    polygons = getattr(outline, 'geoms', [outline])
    for polygon in polygons:
        for ring, clockwise in [(polygon.exterior, True)] + [(r, False) for r in polygon.interiors]:
            coords = [(round((x + shift) * SCALE), round((42 - y) * SCALE)) for x, y in ring.coords[:-1]]
            area = sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(coords, coords[1:] + coords[:1]))
            if (area < 0) != clockwise:
                coords.reverse()
            pen.moveTo(coords[0])
            for c in coords[1:]:
                pen.lineTo(c)
            pen.closePath()
    return pen.glyph()


def characters():
    result = {c: (s, None) for c, s in STROKES.items()}
    for code in list(range(0xC0, 0x250)) + list(range(0x1E00, 0x1F00)):
        parts = unicodedata.normalize('NFD', chr(code).upper())
        if len(parts) > 1 and parts[0] in STROKES and all(m in MARKS for m in parts[1:]):
            composed = unicodedata.normalize('NFC', parts)
            if len(composed) == 1:
                result[composed] = (STROKES[parts[0]], parts[1:])
    return result


def build(style, pen, path):
    glyphs, metrics, cmap = {}, {}, {}
    empty = TTGlyphPen(None).glyph()
    glyphs['.notdef'], metrics['.notdef'] = empty, (500, 0)

    def add(char, glyph, width):
        name = 'uni%04X' % ord(char)
        glyphs[name], metrics[name] = glyph, (round(width * SCALE), 0)
        cmap[ord(char)] = name

    for char, width in SPACES.items():
        add(char, empty, width)
    for char, (strokes, marks) in characters().items():
        low, high = extent(strokes)
        width = high - low + 14 + GAP
        shift = width / 2 - (low + high) / 2
        outline = shape(strokes, pen)
        for mark in marks or '':
            outline = outline.union(shape(MARKS[mark], pen * .86))
        add(char, draw(outline, shift), width)
        lower = char.lower()
        if len(lower) == 1 and lower != char:
            cmap[ord(lower)] = cmap[ord(char)]
    for alias, char in ALIASES.items():
        cmap[ord(alias)] = cmap[ord(char)]

    font = FontBuilder(UPM, isTTF=True)
    font.setupGlyphOrder(list(glyphs))
    font.setupCharacterMap(cmap)
    font.setupGlyf(glyphs)
    glyf = font.font['glyf']
    font.setupHorizontalMetrics({n: (w, getattr(glyf[n], 'xMin', 0) or 0) for n, (w, _) in metrics.items()})
    font.setupHorizontalHeader(ascent=ASCENT, descent=-DESCENT)
    font.setupNameTable({'familyName': 'Castlist Industrial', 'styleName': style,
                         'copyright': 'Part of Castlist, GPL-3.0'})
    font.setupOS2(sTypoAscender=ASCENT, sTypoDescender=-DESCENT, usWinAscent=ASCENT + 60, usWinDescent=DESCENT,
                  sCapHeight=700, sxHeight=700, usWeightClass=700 if style == 'Bold' else 400)
    font.setupPost()
    font.font['head'].created = font.font['head'].modified = 3870000000
    font.font.recalcTimestamp = False
    font.save(path)
    print(path, len(glyphs), 'glyphs', len(cmap), 'characters')


build('Regular', 11, 'app/src/main/res/font/industrial_regular.ttf')
build('Bold', 14, 'app/src/main/res/font/industrial_bold.ttf')
