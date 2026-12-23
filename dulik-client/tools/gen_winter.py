"""Рисует текстуры пака Winter: сундуки-подарки и мечи-леденцы. Запуск: python3 gen_winter.py <папка assets/minecraft/textures>"""
import sys, os, random
from PIL import Image

OUT = sys.argv[1]
os.makedirs(OUT + "/entity/chest", exist_ok=True); os.makedirs(OUT + "/item", exist_ok=True)

RED = [(197, 38, 38), (176, 28, 32), (150, 20, 28)]      # свет / середина / тень
RIB = [(255, 214, 80), (232, 180, 40), (190, 140, 24)]
WHITE = (248, 248, 252)

def shade(c, k): return tuple(max(0, min(255, int(v * k))) for v in c)

def fill(im, x, y, w, h, c):
    for yy in range(y, y + h):
        for xx in range(x, x + w):
            if 0 <= xx < im.width and 0 <= yy < im.height: im.putpixel((xx, yy), c + (255,))

def face(im, x, y, w, h, base, band_v=None, band_h=None, k=1.0, snow=False, seed=0):
    """Грань коробки: фон, вертикальная и/или горизонтальная лента (в пикселях от левого/верхнего края грани), рамка потемнее."""
    rnd = random.Random(seed)
    fill(im, x, y, w, h, shade(base, k))
    for yy in range(h):
        for xx in range(w):
            if rnd.random() < 0.05: im.putpixel((x + xx, y + yy), shade(base, k * 1.12) + (255,))
    if band_v:
        bx, bw = band_v
        for yy in range(h):
            for xx in range(bx, bx + bw):
                c = RIB[1] if xx == bx + bw // 2 else RIB[0] if xx == bx else RIB[2] if xx == bx + bw - 1 else RIB[1]
                im.putpixel((x + xx, y + yy), shade(c, k) + (255,))
    if band_h:
        by, bh = band_h
        for yy in range(by, by + bh):
            for xx in range(w):
                c = RIB[0] if yy == by else RIB[2] if yy == by + bh - 1 else RIB[1]
                im.putpixel((x + xx, y + yy), shade(c, k) + (255,))
    for xx in range(w):
        for yy in (0, h - 1): px = im.getpixel((x + xx, y + yy)); im.putpixel((x + xx, y + yy), tuple(int(v * 0.86) for v in px[:3]) + (255,))
    for yy in range(h):
        for xx in (0, w - 1): px = im.getpixel((x + xx, y + yy)); im.putpixel((x + xx, y + yy), tuple(int(v * 0.86) for v in px[:3]) + (255,))

def chest(name, width, double, trapped=False):
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    base = (176, 28, 32) if not trapped else (150, 36, 80)    # ловушка — малиновая
    W = width; D = 14
    cx = (W // 2) - 1 if not double else None
    # левая сторона раскладки: top (D,0), bottom (D+W,0); sides y=D..D+5 ; верхние/нижние боковые: left (0..D) front (D..D+W) right (D+W..2D+W) back (2D+W..2D+2W)
    xs = {"left": 0, "front": D, "right": D + W, "back": 2 * D + W}
    wd = {"left": D, "front": W, "right": D, "back": W}
    for part, y0, hh in (("lid", 0, 5), ("base", 19, 10)):
        ty = y0 + 14 if part == "lid" else y0 + 14
        for fname in ("left", "front", "right", "back"):
            x = xs[fname]; w = wd[fname]; k = {"left": 0.9, "front": 1.0, "right": 0.82, "back": 0.9}[fname]
            if double: face(im, x, ty if part == "lid" else 33, w, hh, base, band_h=(hh // 2 - 1, 3), k=k, seed=hash((name, part, fname)) & 255)
            else:
                bw = 3; face(im, x, ty if part == "lid" else 33, w, hh, base, band_v=((w - bw) // 2, bw), k=k, seed=hash((name, part, fname)) & 255)
        # top / bottom
        ytop = 0 if part == "lid" else 19
        if double: face(im, D, ytop, W, D, base, band_h=(D // 2 - 1, 3), k=1.12)
        else:
            face(im, D, ytop, W, D, base, band_v=((W - 3) // 2, 3), band_h=(D // 2 - 1, 3), k=1.12)
            # бант в центре крышки
            if part == "lid":
                for (dx, dy) in ((-2, -1), (2, -1), (-2, 0), (2, 0), (-1, -2), (1, -2)):
                    im.putpixel((D + W // 2 + dx, D // 2 + dy), RIB[0] + (255,))
        face(im, D + W, ytop, W, D, base, k=0.7)
    # замок: золотая застёжка (лента-бант спереди)
    lw = 1 if double else 2
    for fx, fy, fw, fh in ((1, 0, lw, 1), (1 + lw, 0, lw, 1), (0, 1, 1, 4), (1, 1, lw, 4), (1 + lw, 1, 1, 4), (2 + lw, 1, lw, 4)):
        fill(im, fx, fy, fw, fh, RIB[0])
    im.putpixel((1, 2), RIB[2] + (255,))
    im.save(f"{OUT}/entity/chest/{name}.png")

for n, trapped in (("normal", False), ("christmas", False), ("trapped", True)):
    chest(n, 14, False, trapped); chest(n + "_left", 15, True, trapped); chest(n + "_right", 15, True, trapped)

# ---- мечи-леденцы 16x16
TIER = {"wooden": (160, 110, 60), "stone": (130, 130, 134), "iron": (225, 225, 230), "golden": (252, 218, 70), "diamond": (80, 230, 220), "netherite": (88, 70, 96)}
RC = (222, 32, 48); RD = (160, 16, 30); OUTL = (110, 8, 22)

def cane(tier):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0)); body = []
    for i in range(10):          # диагональ из левого нижнего угла к правому верхнему
        body.append((2 + i, 13 - i))
    hook = [(12, 3), (13, 2), (14, 2), (15, 3), (15, 4)]    # крюк леденца
    path = body + hook
    def put(x, y, c):
        if 0 <= x < 16 and 0 <= y < 16: im.putpixel((x, y), c + (255,))
    for i, (x, y) in enumerate(path):                        # контур
        for dx in (-1, 0, 1, 2):
            for dy in (-1, 0, 1, 2):
                if (dx in (-1, 2)) or (dy in (-1, 2)):
                    if im.getpixel((x + dx, y + dy))[3] == 0 if 0 <= x + dx < 16 and 0 <= y + dy < 16 else False: put(x + dx, y + dy, OUTL)
    for i, (x, y) in enumerate(path):
        stripe = (i // 2) % 2 == 0
        c1 = RC if stripe else WHITE; c2 = RD if stripe else (214, 214, 224)
        put(x, y, c1); put(x + 1, y, c1); put(x, y + 1, c1); put(x + 1, y + 1, c2)
    # блик
    for i in range(1, 9, 3): put(path[i][0], path[i][1], (255, 255, 255) if (i // 2) % 2 else (255, 140, 150))
    # бант цвета ступени рядом с «рукоятью»
    t = TIER[tier]; tl = tuple(min(255, int(v * 1.25)) for v in t); td = tuple(int(v * 0.7) for v in t)
    bx, by = path[2]
    for dx, dy, c in ((-1, 0, t), (0, -1, tl), (2, -1, t), (3, 0, td), (-1, 2, td), (3, 2, t), (1, 1, tl), (0, 2, t), (2, 2, td)): put(bx + dx, by + dy, c)
    im.save(f"{OUT}/item/{tier}_sword.png")

for t in TIER: cane(t)
print("ok")
