"""Рисует всё оформление X Craft: логотип, фон, иконку, полосу загрузки.
Запуск: python3 make_art.py <папка_вывода>"""
import math
import random
import sys
from PIL import Image, ImageDraw, ImageFilter

OUT = sys.argv[1] if len(sys.argv) > 1 else "."

# ---------- пиксельный шрифт 5x7 ----------
GLYPHS = {
    "X": ["110011", "110011", "011110", "001100", "011110", "110011", "110011"],
    "C": ["011111", "111111", "110000", "110000", "110000", "111111", "011111"],
    "R": ["111110", "111111", "110011", "111110", "111100", "110110", "110011"],
    "A": ["011110", "111111", "110011", "111111", "111111", "110011", "110011"],
    "F": ["111111", "111111", "110000", "111110", "111110", "110000", "110000"],
    "T": ["111111", "111111", "001100", "001100", "001100", "001100", "001100"],
    " ": ["00", "00", "00", "00", "00", "00", "00"],
}


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3]) + ((c[3],) if len(c) == 4 else ())


def block(draw, x, y, s, base, rnd):
    """Один «блок» с объёмом: светлый верх/лево, тёмный низ/право, шум."""
    jitter = rnd.uniform(0.92, 1.08)
    c = shade(base, jitter)
    draw.rectangle([x, y, x + s - 1, y + s - 1], fill=c)
    e = max(1, s // 8)
    draw.rectangle([x, y, x + s - 1, y + e - 1], fill=shade(c, 1.25))
    draw.rectangle([x, y, x + e - 1, y + s - 1], fill=shade(c, 1.12))
    draw.rectangle([x, y + s - e, x + s - 1, y + s - 1], fill=shade(c, 0.65))
    draw.rectangle([x + s - e, y, x + s - 1, y + s - 1], fill=shade(c, 0.75))
    # мелкие «пиксели» текстуры
    for _ in range(3):
        px = x + rnd.randrange(e, max(e + 1, s - 2 * e))
        py = y + rnd.randrange(e, max(e + 1, s - 2 * e))
        d = max(1, s // 6)
        draw.rectangle([px, py, px + d - 1, py + d - 1], fill=shade(c, rnd.choice([0.85, 1.12])))


def text_logo(text, cell, pad=None):
    """Логотип из блоков: верхний ряд каждой буквы — «трава», ниже — «камень»."""
    rnd = random.Random(7)
    gap = 1
    cols = sum(len(GLYPHS[ch][0]) + gap for ch in text) - gap
    pad = pad if pad is not None else cell
    w, h = cols * cell + pad * 2, 7 * cell + pad * 2
    img = Image.new("RGBA", (w, h + cell), (0, 0, 0, 0))
    # тень
    sh = Image.new("RGBA", img.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(sh)
    d = ImageDraw.Draw(img)
    cx = pad
    letter_i = 0
    for ch in text:
        g = GLYPHS[ch]
        for gy, row in enumerate(g):
            for gx, bit in enumerate(row):
                if bit != "1":
                    continue
                x, y = cx + gx * cell, pad + gy * cell
                sd.rectangle([x + cell // 3, y + cell // 3, x + cell + cell // 3, y + cell + cell // 3],
                             fill=(0, 0, 0, 150))
        cx += (len(g[0]) + gap) * cell
    img = Image.alpha_composite(img, sh.filter(ImageFilter.GaussianBlur(cell / 4)))
    d = ImageDraw.Draw(img)
    cx = pad
    for ch in text:
        g = GLYPHS[ch]
        is_x = ch == "X"
        for gy, row in enumerate(g):
            for gx, bit in enumerate(row):
                if bit != "1":
                    continue
                x, y = cx + gx * cell, pad + gy * cell
                if is_x:
                    base = (60, 200, 255, 255) if gy < 2 else (25, 140, 230, 255)   # алмазная «X»
                else:
                    top = gy == 0 or g[gy - 1][gx] != "1"
                    base = (106, 176, 60, 255) if top else (128, 128, 128, 255)
                    if not top and gy >= 5:
                        base = (110, 110, 112, 255)
                block(d, x, y, cell, base, rnd)
        cx += (len(g[0]) + gap) * cell
    return img


# ---------- фон: блочный пейзаж ----------
def landscape(w, h, bs, seed=3, darken=0.0):
    rnd = random.Random(seed)
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    # небо
    for y in range(h):
        t = y / h
        c = (int(70 + 110 * t), int(140 + 80 * t), int(230 + 20 * t))
        d.line([(0, y), (w, y)], fill=c)
    # солнце
    sx, sy, ss = int(w * 0.78), int(h * 0.16), bs * 3
    d.rectangle([sx - bs // 2, sy - bs // 2, sx + ss + bs // 2, sy + ss + bs // 2], fill=(255, 240, 190))
    d.rectangle([sx, sy, sx + ss, sy + ss], fill=(255, 253, 225))
    # облака
    for _ in range(7):
        cx, cy = rnd.randrange(-bs * 4, w), rnd.randrange(bs, int(h * 0.35))
        for i in range(rnd.randrange(3, 7)):
            for j in range(rnd.randrange(1, 3)):
                d.rectangle([cx + i * bs, cy + j * bs, cx + (i + 1) * bs, cy + (j + 1) * bs], fill=(250, 252, 255))
    cols = w // bs + 2
    rows = h // bs + 2

    def height(i, far):
        a = 0.55 if far else 0.68
        v = (math.sin(i * 0.11 + seed) * 3 + math.sin(i * 0.037 + 1.7) * 5 + math.sin(i * 0.23) * 1.2)
        return int(rows * a + v)

    # дальние горы (бледные)
    for i in range(cols):
        top = height(i, True) - 6
        for j in range(top, rows):
            c = (120, 150, 185) if j > top else (150, 180, 205)
            d.rectangle([i * bs, j * bs, (i + 1) * bs - 1, (j + 1) * bs - 1], fill=c)
    # ближний рельеф
    trees = []
    for i in range(cols):
        top = height(i, False)
        for j in range(top, rows):
            if j == top:
                base = (95, 168, 52)
            elif j < top + 3:
                base = (134, 96, 62)
            else:
                base = rnd.choice([(125, 125, 125)] * 12 + [(60, 60, 60), (200, 170, 140)])
            block(d, i * bs, j * bs, bs, base, rnd)
        if rnd.random() < 0.09 and 2 < i < cols - 3:
            trees.append((i, top))
    for (i, top) in trees:
        hgt = rnd.randrange(3, 6)
        for k in range(1, hgt + 1):
            block(d, i * bs, (top - k) * bs, bs, (110, 80, 50), rnd)
        for li in range(-2, 3):
            for lj in range(-2, 1):
                if abs(li) == 2 and lj == -2:
                    continue
                block(d, (i + li) * bs, (top - hgt + lj) * bs, bs, (55, 130, 45), rnd)
        block(d, i * bs, (top - hgt - 3) * bs, bs, (55, 130, 45), rnd)
    if darken:
        img = Image.blend(img, Image.new("RGB", img.size, (10, 15, 25)), darken)
    return img


def main():
    import os
    os.makedirs(OUT, exist_ok=True)

    logo = text_logo("X CRAFT", 24)
    logo.save(f"{OUT}/header.png")
    # заголовок движка (меню до выбора игры) — по пропорциям оригинала
    text_logo("X CRAFT", 12, pad=6).save(f"{OUT}/menu_header.png")

    landscape(1920, 1080, 40, darken=0.15).save(f"{OUT}/background.png")

    # фон экрана первой распаковки на Android + логотип по центру
    splash = landscape(1080, 1920, 54, seed=5, darken=0.35)
    lg = text_logo("X CRAFT", 26)
    k = 900 / lg.width
    lg = lg.resize((900, int(lg.height * k)), Image.NEAREST)
    splash.paste(lg, ((1080 - lg.width) // 2, 520), lg)
    splash.save(f"{OUT}/splash.png")

    # иконка: блок травы с синей X
    rnd = random.Random(1)
    ic = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
    d = ImageDraw.Draw(ic)
    d.rounded_rectangle([0, 0, 511, 511], 96, fill=(134, 96, 62, 255))
    for y in range(8):
        for x in range(8):
            base = (95, 168, 52, 255) if y < 2 or (y == 2 and x % 3 == 0) else (134, 96, 62, 255)
            block(d, x * 64, y * 64, 64, base, rnd)
    mask = Image.new("L", (512, 512), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, 511, 511], 96, fill=255)
    ic.putalpha(mask)
    xg = text_logo("X", 56, pad=0)
    ic.paste(xg, ((512 - xg.width) // 2, 70), xg)
    ic.save(f"{OUT}/icon512.png")
    ic.resize((192, 192), Image.LANCZOS).save(f"{OUT}/ic_launcher.png")
    ic.resize((128, 128), Image.LANCZOS).save(f"{OUT}/icon.png")
    ic.resize((384, 384), Image.LANCZOS).save(f"{OUT}/logo.png")

    # полоса загрузки 256x48
    rnd = random.Random(2)
    bar = Image.new("RGBA", (256, 48), (0, 0, 0, 0))
    d = ImageDraw.Draw(bar)
    for i in range(16):
        block(d, i * 16, 8, 16, (95, 190, 60, 255), rnd)
        block(d, i * 16, 24, 16, (70, 150, 45, 255), rnd)
    bar.save(f"{OUT}/progress_bar.png")
    bg = Image.new("RGBA", (256, 48), (0, 0, 0, 0))
    d = ImageDraw.Draw(bg)
    d.rectangle([0, 4, 255, 43], fill=(20, 20, 20, 230))
    for i in range(16):
        block(d, i * 16, 8, 16, (60, 60, 64, 255), rnd)
        block(d, i * 16, 24, 16, (48, 48, 52, 255), rnd)
    bg.save(f"{OUT}/progress_bar_bg.png")


if __name__ == "__main__":
    main()
