"""Рисует собственный шрифт XSans (моноширинный штрих с круглыми концами).
Запуск: python3 make_font.py <выходной.ttf>
Буквы строчные = заглавные (шрифт «капсом»), поддерживаются латиница, кириллица, цифры, знаки."""
import math
import sys
from shapely.geometry import LineString, Point
from shapely.ops import unary_union
from shapely.geometry.polygon import orient
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.ttGlyphPen import TTGlyphPen

SW = 84          # толщина штриха
LEFT = 34        # отступ слева
GAP = 76         # отступ справа
B, T = 42, 658   # нижняя и верхняя линии (центры штрихов)


def arc(cx, cy, rx, ry, a0, a1, n=28):
    return [(cx + rx * math.cos(math.radians(a0 + (a1 - a0) * i / n)),
             cy + ry * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


def ell(cx, cy, rx, ry):
    return arc(cx, cy, rx, ry, 0, 360, 48)


def dot(x, y):
    return [(x, y), (x, y + 0.1)]


def bowl_right(x0, ytop, ybot, xr):
    """Скобка-«пузырь» справа от x0: верх ytop, низ ybot."""
    r = (ytop - ybot) / 2
    cy = ybot + r
    return [(x0, ytop)] + arc(xr - r, cy, r, r, 90, -90, 20) + [(x0, ybot)]


G = {}


def g(ch, w, *strokes):
    G[ch] = (w, [s for s in strokes])


# ----- латиница
g('A', 620, [(45, B), (310, T), (575, B)], [(140, 250), (480, 250)])
g('B', 430, [(70, B), (70, T)], bowl_right(70, T, 356, 330), bowl_right(70, 356, B, 360))
g('C', 560, arc(300, 350, 245, 308, 40, 320))
g('D', 600, [(70, B), (70, T), (270, T)] + arc(270, 350, 262, 308, 90, -90) + [(70, B)])
g('E', 500, [(440, T), (70, T), (70, B), (440, B)], [(70, 350), (380, 350)])
g('F', 480, [(70, B), (70, T), (440, T)], [(70, 360), (380, 360)])
g('G', 600, arc(305, 350, 250, 308, 40, 360), [(555, 350), (320, 350)])
g('H', 580, [(70, B), (70, T)], [(510, B), (510, T)], [(70, 350), (510, 350)])
g('I', 140, [(70, B), (70, T)])
g('J', 500, [(430, T), (430, 230)] + arc(260, 230, 170, 188, 0, -165, 20))
g('K', 540, [(70, B), (70, T)], [(480, T), (70, 300)], [(200, 400), (490, B)])
g('L', 470, [(70, T), (70, B), (440, B)])
g('M', 720, [(70, B), (70, T), (360, 250), (650, T), (650, B)])
g('N', 580, [(70, B), (70, T), (510, B), (510, T)])
g('O', 620, ell(310, 350, 265, 308))
g('P', 490, [(70, B), (70, T)], bowl_right(70, T, 322, 440))
g('Q', 620, ell(310, 350, 265, 308), [(390, 190), (560, 20)])
g('R', 520, [(70, B), (70, T)], bowl_right(70, T, 322, 440), [(260, 322), (500, B)])
g('S', 540, arc(280, 502, 210, 156, 20, 270) + arc(275, 198, 225, 156, 90, -160))
g('T', 560, [(40, T), (520, T)], [(280, T), (280, B)])
g('U', 580, [(70, T), (70, 250)] + arc(290, 250, 220, 208, 180, 360) + [(510, T)])
g('V', 600, [(40, T), (300, B), (560, T)])
g('W', 820, [(40, T), (200, B), (410, 500), (620, B), (780, T)])
g('X', 580, [(50, T), (530, B)], [(530, T), (50, B)])
g('Y', 580, [(40, T), (290, 330), (540, T)], [(290, 330), (290, B)])
g('Z', 540, [(60, T), (480, T), (60, B), (480, B)])
# ----- кириллица (непохожие на латиницу)
g('Б', 540, [(450, T), (70, T), (70, B)], bowl_right(70, 380, B, 440))
g('Г', 480, [(70, B), (70, T), (440, T)])
g('Д', 680, [(70, B), (70, 150), (610, 150), (610, B)], [(205, 150), (205, T), (475, T), (475, 150)])
g('Ж', 880, [(440, B), (440, T)], [(70, T), (440, 350), (70, B)], [(810, T), (440, 350), (810, B)])
g('З', 520, arc(250, 507, 190, 151, 150, -90) + arc(255, 199, 205, 157, 90, -150))
g('И', 580, [(70, T), (70, B)], [(510, T), (510, B)], [(510, T), (70, B)])
g('Й', 580, [(70, T), (70, B)], [(510, T), (510, B)], [(510, T), (70, B)], arc(290, 790, 120, 55, 200, 340, 12))
g('Л', 620, [(60, B), (260, T), (550, T), (550, B)])
g('П', 580, [(70, B), (70, T), (510, T), (510, B)])
g('У', 580, [(40, T), (290, 280)], [(540, T), (160, B)])
g('Ф', 720, [(360, B), (360, T)], ell(360, 350, 280, 190))
g('Ц', 640, [(70, T), (70, 130), (520, 130), (520, T)], [(520, 130), (520, B)])
g('Ч', 560, [(70, T), (70, 480), (150, 380), (280, 350), (490, 350)], [(490, T), (490, B)])
g('Ш', 840, [(70, T), (70, B), (770, B), (770, T)], [(420, T), (420, B)])
g('Щ', 860, [(70, T), (70, 130), (760, 130), (760, T)], [(415, T), (415, 130)], [(760, 130), (760, B)])
g('Ъ', 640, [(30, T), (200, T), (200, B)], bowl_right(200, 350, B, 470)[0:0] or [(200, 350), (350, 350)] + arc(350, 196, 154, 154, 90, -90, 20) + [(200, B)])
g('Ы', 780, [(70, T), (70, B)], [(70, 350), (220, 350)] + arc(220, 196, 154, 154, 90, -90, 20) + [(70, B)], [(710, T), (710, B)])
g('Ь', 520, [(70, T), (70, B)], [(70, 350), (240, 350)] + arc(240, 196, 154, 154, 90, -90, 20) + [(70, B)])
g('Э', 540, arc(250, 350, 235, 308, 140, -140), [(130, 350), (480, 350)])
g('Ю', 880, [(70, T), (70, B)], [(70, 350), (240, 350)], ell(580, 350, 240, 308))
g('Я', 560, [(490, B), (490, T), (280, T)] + arc(280, 490, 168, 168, 90, 270) + [(490, 322)], [(280, 322), (70, B)])
# ----- цифры
g('0', 520, ell(260, 350, 215, 308))
g('1', 420, [(70, 510), (260, T), (260, B)])
g('2', 520, arc(260, 480, 190, 178, 160, -40) + [(60, B), (460, B)])
g('3', 520, arc(250, 507, 190, 151, 150, -90) + arc(255, 199, 205, 157, 90, -150))
g('4', 540, [(370, B), (370, T), (40, 200), (500, 200)])
g('5', 520, [(450, T), (110, T), (90, 385)] + arc(250, 235, 215, 193, 125, -140, 24))
g('6', 520, [(450, 640), (300, T), (130, 470), (55, 300), (55, 235)], ell(265, 235, 210, 193))
g('7', 520, [(50, T), (480, T), (200, B)])
g('8', 520, ell(260, 505, 175, 153), ell(260, 198, 210, 156))
g('9', 520, [(70, 60), (225, B), (400, 220), (470, 400), (470, 465)], ell(255, 465, 210, 193))
# ----- знаки
g(' ', 260)
g('.', 140, dot(70, B))
g(',', 160, [(80, B), (50, -70)])
g(':', 140, dot(70, B), dot(70, 400))
g(';', 160, [(80, 400), (80, 401)], [(80, B), (50, -70)])
g('!', 140, [(70, T), (70, 230)], dot(70, B))
g('?', 480, arc(240, 490, 185, 168, 160, -60) + [(300, 340), (240, 250), (240, 200)], dot(240, B))
g('-', 380, [(60, 350), (320, 350)])
g('+', 440, [(60, 350), (380, 350)], [(220, 190), (220, 510)])
g('=', 440, [(60, 450), (380, 450)], [(60, 250), (380, 250)])
g('_', 520, [(20, 0), (500, 0)])
g('/', 400, [(40, B), (340, T)])
g('(', 280, arc(300, 350, 170, 330, 120, 240, 16))
g(')', 280, arc(-20, 350, 170, 330, -60, 60, 16))
g('<', 440, [(380, 520), (60, 350), (380, 180)])
g('>', 440, [(60, 520), (380, 350), (60, 180)])
g("'", 160, [(70, T), (70, 520)])
g('"', 300, [(70, T), (70, 520)], [(220, T), (220, 520)])
g('*', 420, [(210, 330), (210, 630)], [(70, 400), (350, 560)], [(70, 560), (350, 400)])
g('%', 760, ell(190, 540, 105, 105), ell(570, 160, 105, 105), [(80, B), (680, T)])
g('x', 580, [(50, T), (530, B)], [(530, T), (50, B)])


def outline(strokes):
    shapes = []
    for s in strokes:
        pts = [(x, y) for x, y in s]
        if len(pts) < 2:
            continue
        shapes.append(LineString(pts).buffer(SW / 2, quad_segs=10, cap_style=1, join_style=1))
    return unary_union(shapes) if shapes else None


def to_glyph(geom, dx):
    pen = TTGlyphPen(None)
    if geom is not None:
        polys = [geom] if geom.geom_type == 'Polygon' else list(geom.geoms)
        for p in polys:
            p = orient(p, sign=-1.0)   # внешний контур по часовой, дырки против
            for ring in [p.exterior] + list(p.interiors):
                pts = [(round(x + dx), round(y)) for x, y in list(ring.coords)[:-1]]
                # упрощение: убрать повторяющиеся точки
                clean = [pts[0]]
                for q in pts[1:]:
                    if q != clean[-1]:
                        clean.append(q)
                if len(clean) < 3:
                    continue
                pen.moveTo(clean[0])
                for q in clean[1:]:
                    pen.lineTo(q)
                pen.closePath()
    return pen.glyph()


def main(out):
    order = ['.notdef']
    glyphs = {}
    cmap = {}
    adv = {}
    empty = TTGlyphPen(None).glyph()
    glyphs['.notdef'] = to_glyph(outline([[(60, B), (60, T), (400, T), (400, B), (60, B)]]), 0)
    adv['.notdef'] = (520, 0)
    names = {}
    for ch, (w, strokes) in G.items():
        name = 'uni%04X' % ord(ch)
        geom = outline(strokes)
        glyphs[name] = to_glyph(geom, LEFT)
        adv[name] = (w + LEFT + GAP, 0)
        cmap[ord(ch)] = name
        order.append(name)
        # строчная = заглавная
        if ch.lower() != ch.upper():
            for alt in (ch.lower(),):
                cmap[ord(alt)] = name
    # Ё и ё
    if 'Е' not in G and 'E' in G:
        pass
    # кириллица, совпадающая с латиницей
    same = {'А': 'A', 'В': 'B', 'Е': 'E', 'К': 'K', 'М': 'M', 'Н': 'H', 'О': 'O',
            'Р': 'P', 'С': 'C', 'Х': 'X', 'Т': 'T'}
    for cyr, lat in same.items():
        cmap[ord(cyr)] = 'uni%04X' % ord(lat)
        cmap[ord(cyr.lower())] = 'uni%04X' % ord(lat)
    # Ё = Е + две точки
    w, strokes = G['E']
    name = 'uni0401'
    glyphs[name] = to_glyph(outline(strokes + [dot(170, 790), dot(340, 790)]), LEFT)
    adv[name] = (w + LEFT + GAP, 0)
    cmap[0x0401] = name
    cmap[0x0451] = name
    order.append(name)
    # заглавные кириллические, которые есть в G, получают и строчные коды
    for ch in list(G):
        if ord(ch) >= 0x0410:
            cmap[ord(ch.lower())] = 'uni%04X' % ord(ch)

    fb = FontBuilder(1000, isTTF=True)
    fb.setupGlyphOrder(order)
    fb.setupCharacterMap({k: v for k, v in cmap.items() if v in glyphs})
    fb.setupGlyf({n: glyphs[n] for n in order})
    fb.setupHorizontalMetrics({n: (adv[n][0], 0) for n in order})
    fb.setupHorizontalHeader(ascent=900, descent=-200)
    fb.setupNameTable({'familyName': 'XSans', 'styleName': 'Regular',
                       'uniqueFontIdentifier': 'XSans-Regular', 'fullName': 'XSans Regular',
                       'psName': 'XSans-Regular', 'version': 'Version 1.0',
                       'copyright': 'XSans, original font made for the XSize mod'})
    fb.setupOS2(sTypoAscender=900, sTypoDescender=-200, usWinAscent=1000, usWinDescent=300,
                sxHeight=700, sCapHeight=700)
    fb.setupPost()
    fb.save(out)
    print('глифов:', len(order), 'символов:', len(cmap))


if __name__ == '__main__':
    main(sys.argv[1])
