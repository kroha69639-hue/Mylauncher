package com.dulik;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.Random;

/** Рисование деталей новогодней загрузки (Java2D, один раз): дед мороз, подарки, логотип, фон. Всё запекается в спрайты ARGB. */
final class XmasArt {
    private XmasArt() {}

    static final int RED = 0xD7263D, DRED = 0x9E1B30, FUR = 0xF6F7FB, SKIN = 0xF1B497, BELT = 0x1D1A24, GOLD = 0xF6C945, BOOT = 0x25202D;
    static final int[] GIFT = {0xE8444F, 0x2FBF71, 0x3E8BFF, 0xB76BFF, 0xF6C945};
    static final int[] GIFT_RIB = {0xFFE27A, 0xFFFFFF, 0xFFE27A, 0xFFE27A, 0xE8444F};

    static boolean blink; static double hatSway;
    static Color c(int rgb) { return new Color(rgb); }
    static Color c(int rgb, double a) { return new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, (int) Math.round(Math.max(0, Math.min(1, a)) * 255)); }
    static Color mix(int a, int b, double t) { return new Color((int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t), (int) ((a & 255) * (1 - t) + (b & 255) * t)); }

    static BufferedImage canvas(int w, int h) { return new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB); }
    static Graphics2D gfx(BufferedImage im) {
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        return g;
    }
    static LoadArt.Sprite sprite(BufferedImage im) {
        LoadArt.Sprite sp = new LoadArt.Sprite(im.getWidth(), im.getHeight());
        im.getRGB(0, 0, sp.w, sp.h, sp.px, 0, sp.w);
        return sp;
    }
    static LoadArt.Sprite flipV(LoadArt.Sprite s) {
        LoadArt.Sprite o = new LoadArt.Sprite(s.w, s.h);
        for (int y = 0; y < s.h; y++) System.arraycopy(s.px, y * s.w, o.px, (s.h - 1 - y) * s.w, s.w);
        return o;
    }

    private static RoundRectangle2D rr(double x, double y, double w, double h, double r) { return new RoundRectangle2D.Double(x, y, w, h, r, r); }

    // ===================================================================== ДЕД МОРОЗ
    /** Параметры позы. Единицы — рост Деда Мороза = 1. */
    static final class Pose {
        final double rot, hipY, legF, legB, kneeF, kneeB, arm, arm2, head; final boolean dizzy;
        Pose(double rot, double hipY, double legF, double legB, double kneeF, double kneeB, double arm, double arm2, double head) {
            this.rot = rot; this.hipY = hipY; this.legF = legF; this.legB = legB; this.kneeF = kneeF; this.kneeB = kneeB; this.arm = arm; this.arm2 = arm2; this.head = head; dizzy = false;
        }
    }
    static final Pose[] POSES = {
        new Pose(-4, 0.36, 40, -30, 6, 55, 78, 88, 0),     // 0 бег: шаг вперёд
        new Pose(-2, 0.375, 8, -6, 25, 25, 80, 90, 0),     // 1 бег: проходная
        new Pose(-4, 0.36, -30, 40, 55, 6, 88, 78, 0),     // 2 бег: другой шаг
        new Pose(-2, 0.375, -6, 8, 25, 25, 80, 90, 0),     // 3 бег: проходная
        new Pose(-14, 0.37, 62, -14, 4, 24, 96, 112, -6),  // 4 поскользнулся: нога вылетела
        new Pose(-52, 0.52, 70, 44, 6, 10, 150, 170, -12), // 5 в воздухе
        new Pose(-82, 0.40, 84, 66, 4, 8, 160, 176, -10),  // 6 падает на спину
        new Pose(-92, 0.155, 50, 30, 4, 14, 40, 70, -4),   // 7 лежит
    };

    static LoadArt.Sprite santa(double h, int pose) {
        int W = (int) Math.ceil(h * 1.9), H = (int) Math.ceil(h * 1.6);
        BufferedImage im = canvas(W, H); Graphics2D g = gfx(im);
        Pose P = POSES[pose];
        g.translate(W * 0.5, H * 0.82); g.scale(h, h);
        g.translate(0, -P.hipY); g.rotate(Math.toRadians(P.rot));
        // задняя рука и задняя нога
        arm(g, P.arm2, true); leg(g, P.legB, P.kneeB, true);
        torso(g);
        leg(g, P.legF, P.kneeF, false);
        head(g, P.head);
        arm(g, P.arm, false);
        g.dispose(); return sprite(im);
    }

    /** Сидящий дед мороз машет рукой и качает ногами. Точка (W/2, H*0.6) — «сиденье». frame 0..n-1 — цикл. */
    static LoadArt.Sprite santaSit(double h, int frame, int n) {
        int W = (int) Math.ceil(h * 1.7), H = (int) Math.ceil(h * 1.5);
        double t = frame * 2 * Math.PI / n, wave = Math.max(0, Math.sin(t)); wave = Math.sqrt(wave);
        double armA = 30 + (116 - 30) * wave + 20 * wave * Math.sin(t * 9);
        double look = 5 * Math.sin(t * 2) + (frame >= n / 2 ? 6 * Math.sin(t * 3) : 0);
        Pose P = new Pose(-3 + 1.2 * Math.sin(t * 2), 0.085, 90 + 5 * Math.sin(t * 2), 84 - 4 * Math.sin(t * 2), 86 + 18 * Math.sin(t * 2), 92 - 18 * Math.sin(t * 2), armA, 22 + 6 * Math.sin(t * 2), look);
        blink = frame % (n / 3) == n / 6 || frame % (n / 3) == n / 6 + 1; hatSway = 9 * Math.sin(t * 2 - 0.9);
        BufferedImage im = canvas(W, H); Graphics2D g = gfx(im);
        g.translate(W * 0.5, H * 0.6); g.scale(h, h); g.translate(0, -P.hipY); g.rotate(Math.toRadians(P.rot));
        arm(g, P.arm2, true); leg(g, P.legB, P.kneeB, true); torso(g); leg(g, P.legF, P.kneeF, false); head(g, P.head); arm(g, P.arm, false);
        g.dispose(); blink = false; hatSway = 0; return sprite(im);
    }

    private static void leg(Graphics2D g, double ang, double knee, boolean back) {
        AffineTransform t = g.getTransform();
        g.translate(back ? -0.03 : 0.04, 0.0); g.rotate(Math.toRadians(-ang));
        Color pants = back ? c(DRED) : c(RED);
        g.setColor(pants); g.fill(rr(-0.052, -0.02, 0.104, 0.205, 0.08));
        g.translate(0, 0.17); g.rotate(Math.toRadians(knee));
        g.setColor(pants); g.fill(rr(-0.048, -0.02, 0.096, 0.17, 0.07));
        // меховая манжета и сапог
        g.translate(0, 0.12);
        g.setColor(c(FUR)); g.fill(rr(-0.062, -0.01, 0.124, 0.045, 0.04));
        g.setColor(back ? mix(BOOT, 0x000000, 0.25) : c(BOOT));
        Path2D b = new Path2D.Double(); b.moveTo(-0.055, 0.03); b.lineTo(0.055, 0.03); b.lineTo(0.06, 0.1); b.curveTo(0.15, 0.105, 0.17, 0.15, 0.12, 0.17); b.lineTo(-0.058, 0.17); b.closePath();
        g.fill(b);
        g.setColor(c(0xFFFFFF, 0.14)); g.fill(rr(-0.04, 0.045, 0.02, 0.1, 0.02));
        g.setTransform(t);
    }

    private static void torso(Graphics2D g) {
        // куртка
        Path2D body = new Path2D.Double();
        body.moveTo(-0.15, 0.04); body.curveTo(-0.22, -0.12, -0.19, -0.3, -0.08, -0.37);
        body.lineTo(0.08, -0.37); body.curveTo(0.2, -0.3, 0.23, -0.1, 0.15, 0.04); body.closePath();
        g.setPaint(new GradientPaint(-0.2f, 0f, c(RED), 0.22f, 0f, c(DRED))); g.fill(body);
        g.setColor(c(0xFF7A8C, 0.30)); g.fill(new Ellipse2D.Double(-0.15, -0.28, 0.1, 0.16));
        // мех снизу и по центру
        g.setColor(c(FUR)); g.fill(rr(-0.17, 0.0, 0.34, 0.06, 0.05)); g.fill(rr(-0.022, -0.34, 0.044, 0.38, 0.03));
        // ремень
        g.setColor(c(BELT)); g.fill(rr(-0.185, -0.11, 0.37, 0.065, 0.02));
        g.setColor(c(GOLD)); g.fill(rr(-0.042, -0.118, 0.084, 0.08, 0.02)); g.setColor(c(BELT)); g.fill(rr(-0.024, -0.098, 0.048, 0.04, 0.012));
    }

    private static void head(Graphics2D g, double tilt) {
        AffineTransform t = g.getTransform();
        g.translate(0.03, -0.40); g.rotate(Math.toRadians(tilt));
        // лицо
        g.setColor(c(SKIN)); g.fill(new Ellipse2D.Double(-0.085, -0.115, 0.17, 0.15));
        g.setColor(c(0xFF8E8E, 0.35)); g.fill(new Ellipse2D.Double(0.01, -0.035, 0.05, 0.035));
        // борода
        Path2D beard = new Path2D.Double();
        beard.moveTo(-0.095, -0.05); beard.curveTo(-0.13, 0.08, -0.04, 0.2, 0.05, 0.19); beard.curveTo(0.13, 0.18, 0.115, 0.04, 0.09, -0.05);
        beard.curveTo(0.04, -0.01, -0.04, -0.01, -0.095, -0.05); beard.closePath();
        g.setColor(c(FUR)); g.fill(beard);
        g.setStroke(new BasicStroke(0.006f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(c(0xC9D2EA, 0.55)); g.draw(new Line2D.Double(-0.03, 0.06, -0.03, 0.15));
        // усы, нос, глаз, бровь
        g.setColor(c(FUR)); g.fill(new Ellipse2D.Double(-0.01, -0.035, 0.12, 0.055));
        g.setColor(c(0xE98F86)); g.fill(new Ellipse2D.Double(0.075, -0.06, 0.04, 0.04));
        g.setColor(c(0x1D1A24));
        if (blink) { g.setStroke(new BasicStroke(0.007f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(new Line2D.Double(0.026, -0.071, 0.046, -0.071)); }
        else { g.fill(new Ellipse2D.Double(0.03, -0.08, 0.014, 0.018)); g.setColor(c(0xFFFFFF, 0.9)); g.fill(new Ellipse2D.Double(0.0335, -0.0785, 0.005, 0.005)); }
        // улыбка: открытый рот под усами и румяная щека
        { Path2D m = new Path2D.Double(); m.moveTo(0.038, 0.024); m.quadTo(0.066, 0.062, 0.1, 0.02); m.quadTo(0.066, 0.036, 0.038, 0.024); m.closePath();
          g.setColor(c(0x5A1620)); g.fill(m); g.setColor(c(0xE0626E)); g.fill(new Ellipse2D.Double(0.055, 0.036, 0.026, 0.012));
          g.setStroke(new BasicStroke(0.005f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(c(0x1D1A24, 0.7)); g.draw(new java.awt.geom.Arc2D.Double(0.03, 0.002, 0.08, 0.05, 200, 140, java.awt.geom.Arc2D.OPEN));
          g.setColor(c(0xFF7A86, 0.45)); g.fill(new Ellipse2D.Double(0.0, -0.045, 0.045, 0.03)); }
        g.setStroke(new BasicStroke(0.008f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(c(0xDDE3F5)); g.draw(new Line2D.Double(0.022, -0.1, 0.055, -0.095));
        // шапка
        Path2D hat = new Path2D.Double();
        hat.moveTo(-0.1, -0.085); hat.curveTo(-0.1, -0.22, -0.02, -0.29, 0.07, -0.27); hat.curveTo(0.0, -0.3, -0.12, -0.2, -0.13, -0.1); hat.lineTo(-0.1, -0.085);
        hat.reset(); hat.moveTo(-0.1, -0.075); hat.curveTo(-0.105, -0.21, -0.02, -0.285, 0.085, -0.255); hat.curveTo(0.11, -0.2, 0.1, -0.12, 0.095, -0.075); hat.closePath();
        g.setPaint(new GradientPaint(-0.1f, -0.2f, c(RED), 0.1f, -0.1f, c(DRED))); g.fill(hat);
        // хвост шапки с помпоном назад
        Path2D tail = new Path2D.Double(); tail.moveTo(-0.05, -0.25); tail.curveTo(-0.14, -0.3, -0.2, -0.24, -0.22, -0.14); tail.lineTo(-0.185, -0.14); tail.curveTo(-0.17, -0.21, -0.12, -0.25, -0.03, -0.215); tail.closePath();
        AffineTransform ht = g.getTransform(); g.rotate(Math.toRadians(hatSway), -0.05, -0.25);
        g.setColor(c(RED)); g.fill(tail);
        g.setColor(c(FUR)); g.fill(new Ellipse2D.Double(-0.255, -0.17, 0.065, 0.065)); g.setTransform(ht);
        g.setColor(c(FUR)); g.fill(rr(-0.115, -0.1, 0.23, 0.05, 0.04));
        g.setTransform(t);
    }

    private static void arm(Graphics2D g, double ang, boolean back) {
        AffineTransform t = g.getTransform();
        g.translate(0.02, -0.31); g.rotate(Math.toRadians(-ang));
        g.setColor(back ? c(DRED) : c(RED)); g.fill(rr(-0.045, -0.03, 0.09, 0.21, 0.08));
        g.setColor(c(FUR)); g.fill(rr(-0.052, 0.16, 0.104, 0.04, 0.04));
        g.setColor(back ? c(0xDADDEA) : c(FUR)); g.fill(new Ellipse2D.Double(-0.05, 0.19, 0.1, 0.09));
        g.setTransform(t);
    }

    // ===================================================================== ПОДАРКИ
    /** Подарок: центр коробки в начале координат, низ в +0.5s. */
    private static void drawGift(Graphics2D g, double s, int idx, boolean body, boolean lid) {
        int col = GIFT[idx], rib = GIFT_RIB[idx];
        if (body) {
            g.setPaint(new GradientPaint(0, (float) (-0.3 * s), mix(col, 0xFFFFFF, 0.18), 0, (float) (0.5 * s), mix(col, 0x000000, 0.28))); g.fill(rr(-0.44 * s, -0.3 * s, 0.88 * s, 0.8 * s, 0.06 * s));
            g.setColor(c(rib)); g.fill(new Rectangle2D.Double(-0.075 * s, -0.3 * s, 0.15 * s, 0.8 * s));
            g.setColor(c(0xFFFFFF, 0.18)); g.fill(new Rectangle2D.Double(-0.42 * s, -0.28 * s, 0.05 * s, 0.76 * s));
        }
        if (lid) {
            g.setPaint(new GradientPaint(0, (float) (-0.5 * s), mix(col, 0xFFFFFF, 0.3), 0, (float) (-0.28 * s), mix(col, 0x000000, 0.12))); g.fill(rr(-0.5 * s, -0.5 * s, s, 0.24 * s, 0.07 * s));
            g.setColor(c(rib)); g.fill(new Rectangle2D.Double(-0.075 * s, -0.5 * s, 0.15 * s, 0.24 * s));
            // бант
            for (int sd = -1; sd <= 1; sd += 2) {
                AffineTransform t = g.getTransform(); g.translate(sd * 0.13 * s, -0.58 * s); g.rotate(sd * 0.55);
                g.setColor(c(rib)); g.fill(new Ellipse2D.Double(-0.15 * s, -0.095 * s, 0.3 * s, 0.19 * s));
                g.setColor(mix(rib, 0x000000, 0.18)); g.fill(new Ellipse2D.Double(-0.085 * s, -0.055 * s, 0.17 * s, 0.11 * s)); g.setTransform(t);
            }
            g.setColor(c(rib)); g.fill(new Ellipse2D.Double(-0.06 * s, -0.63 * s, 0.12 * s, 0.1 * s));
        }
    }
    /** part: 0 целый, 1 коробка без крышки, 2 крышка. angle в градусах. */
    static LoadArt.Sprite gift(double s, int idx, double angle, int part) {
        int n = (int) Math.ceil(s * 2.3); BufferedImage im = canvas(n, n); Graphics2D g = gfx(im);
        g.translate(n / 2.0, n / 2.0); g.rotate(Math.toRadians(angle));
        drawGift(g, s, idx, part != 2, part != 1);
        g.dispose(); return sprite(im);
    }

    static LoadArt.Sprite star(double r, int rgb) {
        int n = (int) Math.ceil(r * 2.6); BufferedImage im = canvas(n, n); Graphics2D g = gfx(im); g.translate(n / 2.0, n / 2.0);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), (float) (r * 1.25), new float[]{0f, 1f}, new Color[]{c(rgb, 0.55), c(rgb, 0)})); g.fill(new Ellipse2D.Double(-r * 1.25, -r * 1.25, r * 2.5, r * 2.5));
        Path2D p = new Path2D.Double(); for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + i * Math.PI / 5, rr = i % 2 == 0 ? r : r * 0.42; if (i == 0) p.moveTo(Math.cos(a) * rr, Math.sin(a) * rr); else p.lineTo(Math.cos(a) * rr, Math.sin(a) * rr); } p.closePath();
        g.setColor(c(rgb)); g.fill(p); g.dispose(); return sprite(im);
    }
    static LoadArt.Sprite confetti(int rgb, double a, double w, double h) {
        int n = (int) Math.ceil(Math.hypot(w, h)) + 2; BufferedImage im = canvas(n, n); Graphics2D g = gfx(im); g.translate(n / 2.0, n / 2.0); g.rotate(a);
        g.setColor(c(rgb)); g.fill(new Rectangle2D.Double(-w / 2, -h / 2, w, h)); g.dispose(); return sprite(im);
    }
    static LoadArt.Sprite glow(double r, int rgb, double a) {
        int n = (int) Math.ceil(r * 2) + 2; BufferedImage im = canvas(n, n); Graphics2D g = gfx(im); g.translate(n / 2.0, n / 2.0);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), (float) r, new float[]{0f, 0.35f, 1f}, new Color[]{c(rgb, a), c(rgb, a * 0.4), c(rgb, 0)})); g.fill(new Ellipse2D.Double(-r, -r, 2 * r, 2 * r));
        g.dispose(); return sprite(im);
    }

    // ===================================================================== ЛОГОТИП
    /** Эмблема: шестиугольный «ледяной кристалл» с буквой D, искрой внутри и бантом подарка сверху. Квадрат S×S, центр — центр эмблемы. */
    static LoadArt.Sprite logo(double S, int accent) {
        int n = (int) Math.ceil(S); BufferedImage im = canvas(n, n); Graphics2D g = gfx(im);
        g.translate(n / 2.0, n / 2.0 + S * 0.02); double R = S * 0.34;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), (float) (S * 0.5), new float[]{0f, 0.5f, 1f}, new Color[]{c(accent, 0.38), c(accent, 0.12), c(accent, 0)})); g.fill(new Ellipse2D.Double(-S * 0.5, -S * 0.5, S, S));
        Path2D hex = hex(R, 0.12), in1 = hex(R * 0.9, 0.12), in2 = hex(R * 0.83, 0.12);
        g.setPaint(new GradientPaint((float) (-R), (float) (-R), c(0x8B6CFF), (float) R, (float) R, c(0x12D6F2))); g.fill(hex);
        g.setPaint(new GradientPaint(0, (float) (-R), c(0xFFFFFF, 0.55), 0, (float) (R * 0.2), c(0xFFFFFF, 0.0))); g.fill(in1);
        g.setPaint(new GradientPaint(0, (float) (-R * 0.8), c(0x1B1636), 0, (float) (R * 0.8), c(0x0A0818))); g.fill(in2);
        // грани кристалла (тонкие блики)
        g.setStroke(new BasicStroke((float) (S * 0.004f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(c(0xFFFFFF, 0.08));
        for (int i = 0; i < 6; i++) { double a = -Math.PI / 2 + i * Math.PI / 3; g.draw(new Line2D.Double(0, 0, Math.cos(a) * R * 0.83, Math.sin(a) * R * 0.83)); }
        // буква D
        Path2D d = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        d.moveTo(-0.40 * R, -0.52 * R); d.lineTo(0.02 * R, -0.52 * R); d.curveTo(0.68 * R, -0.52 * R, 0.68 * R, 0.52 * R, 0.02 * R, 0.52 * R); d.lineTo(-0.40 * R, 0.52 * R); d.closePath();
        d.moveTo(-0.19 * R, -0.31 * R); d.lineTo(0.0 * R, -0.31 * R); d.curveTo(0.36 * R, -0.31 * R, 0.36 * R, 0.31 * R, 0.0 * R, 0.31 * R); d.lineTo(-0.19 * R, 0.31 * R); d.closePath();
        g.setPaint(new GradientPaint(0, (float) (-0.5 * R), c(0xFFFFFF), 0, (float) (0.5 * R), mix(0xBFD4FF, accent, 0.3))); g.fill(d);
        // искра внутри буквы
        sparkle(g, 0.07 * R, 0.0, R * 0.2, GOLD);
        sparkle(g, 0.62 * R, -0.42 * R, R * 0.08, 0xFFFFFF);
        // бант подарка сверху
        g.translate(0, -R * 1.0);
        for (int sd = -1; sd <= 1; sd += 2) {
            AffineTransform t = g.getTransform(); g.translate(sd * R * 0.2, -R * 0.06); g.rotate(sd * 0.6);
            g.setPaint(new GradientPaint(0, (float) (-R * 0.13), c(0xFF6A78), 0, (float) (R * 0.13), c(0xC21F38))); g.fill(new Ellipse2D.Double(-R * 0.26, -R * 0.14, R * 0.52, R * 0.28));
            g.setColor(c(0x7A0F22, 0.7)); g.fill(new Ellipse2D.Double(-R * 0.14, -R * 0.07, R * 0.28, R * 0.14)); g.setTransform(t);
        }
        g.setColor(c(0xFF4E60)); g.fill(new Ellipse2D.Double(-R * 0.1, -R * 0.14, R * 0.2, R * 0.2)); g.setColor(c(0xFFFFFF, 0.5)); g.fill(new Ellipse2D.Double(-R * 0.06, -R * 0.11, R * 0.07, R * 0.06));
        g.dispose(); return sprite(im);
    }
    private static Path2D hex(double R, double round) {
        Path2D p = new Path2D.Double();
        for (int i = 0; i < 6; i++) { double a = -Math.PI / 2 + i * Math.PI / 3; double x = Math.cos(a) * R, y = Math.sin(a) * R; if (i == 0) p.moveTo(x, y); else p.lineTo(x, y); }
        p.closePath(); return p;
    }
    private static void sparkle(Graphics2D g, double cx, double cy, double r, int rgb) {
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx, cy), (float) (r * 1.6), new float[]{0f, 1f}, new Color[]{c(rgb, 0.6), c(rgb, 0)})); g.fill(new Ellipse2D.Double(cx - r * 1.6, cy - r * 1.6, r * 3.2, r * 3.2));
        Path2D p = new Path2D.Double(); p.moveTo(cx, cy - r); p.curveTo(cx + r * 0.08, cy - r * 0.08, cx + r * 0.08, cy - r * 0.08, cx + r, cy); p.curveTo(cx + r * 0.08, cy + r * 0.08, cx + r * 0.08, cy + r * 0.08, cx, cy + r);
        p.curveTo(cx - r * 0.08, cy + r * 0.08, cx - r * 0.08, cy + r * 0.08, cx - r, cy); p.curveTo(cx - r * 0.08, cy - r * 0.08, cx - r * 0.08, cy - r * 0.08, cx, cy - r); p.closePath();
        g.setColor(c(rgb)); g.fill(p);
    }

    // ===================================================================== ФОН
    static LoadArt.Sprite background(int W, int H, double iceY, int seed) {
        BufferedImage im = canvas(W, H); Graphics2D g = gfx(im); Random rnd = new Random(seed);
        g.setPaint(new GradientPaint(0, 0, c(0x02030A), 0, (float) iceY, c(0x1A2B63))); g.fill(new Rectangle2D.Double(0, 0, W, iceY));
        // луна
        double mx = W * 0.8, my = H * 0.2, mr = H * 0.07;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(mx, my), (float) (mr * 5), new float[]{0f, 0.2f, 1f}, new Color[]{c(0xCFE0FF, 0.35), c(0x9DB8FF, 0.12), c(0x9DB8FF, 0)})); g.fill(new Ellipse2D.Double(mx - mr * 5, my - mr * 5, mr * 10, mr * 10));
        g.setPaint(new GradientPaint((float) (mx - mr), (float) (my - mr), c(0xFFFFFF), (float) (mx + mr), (float) (my + mr), c(0xBFD0F0))); g.fill(new Ellipse2D.Double(mx - mr, my - mr, mr * 2, mr * 2));
        g.setColor(c(0xAFC0E0, 0.5)); g.fill(new Ellipse2D.Double(mx - mr * 0.4, my - mr * 0.3, mr * 0.35, mr * 0.3)); g.fill(new Ellipse2D.Double(mx + mr * 0.15, my + mr * 0.2, mr * 0.28, mr * 0.25));
        // далёкие ёлки (два слоя)
        for (int layer = 0; layer < 2; layer++) {
            int col = layer == 0 ? 0x0A1230 : 0x060B1F; double base = iceY + (layer == 0 ? H * 0.004 : H * 0.012), hh = H * (layer == 0 ? 0.11 : 0.15);
            for (double x = -20; x < W + 40; x += H * (layer == 0 ? 0.035 : 0.05) * (0.7 + rnd.nextDouble() * 0.8)) {
                double th = hh * (0.5 + rnd.nextDouble() * 0.7), tw = th * 0.38; Path2D t = new Path2D.Double(); t.moveTo(x, base - th);
                for (int k = 1; k <= 3; k++) { double yy = base - th + th * k / 3.0, ww = tw * k / 3.0; t.lineTo(x + ww * 0.55, yy - th * 0.04); t.lineTo(x + ww * 0.3, yy - th * 0.04); t.lineTo(x + ww, yy); }
                t.lineTo(x - tw, base); t.closePath(); g.setColor(c(col)); g.fill(t); g.fill(new Rectangle2D.Double(x - 2, base - 3, 4, 6));
            }
        }
        // лёд
        g.setPaint(new GradientPaint(0, (float) iceY, c(0x4A82C0), 0, H, c(0x0B1C3C))); g.fill(new Rectangle2D.Double(0, iceY, W, H - iceY));
        g.setPaint(new GradientPaint(0, (float) iceY, c(0xFFFFFF, 0.35), 0, (float) (iceY + H * 0.04), c(0xFFFFFF, 0))); g.fill(new Rectangle2D.Double(0, iceY, W, H * 0.04));
        // отражение луны
        g.setPaint(new GradientPaint(0, (float) iceY, c(0xDDE9FF, 0.5), 0, H, c(0xDDE9FF, 0))); g.fill(new Rectangle2D.Double(mx - mr * 0.6, iceY, mr * 1.2, H - iceY));
        // блики и трещины
        for (int i = 0; i < 60; i++) {
            double y = iceY + Math.pow(rnd.nextDouble(), 1.6) * (H - iceY), x = rnd.nextDouble() * W, len = W * (0.02 + rnd.nextDouble() * 0.12) * (0.4 + (y - iceY) / (H - iceY));
            g.setStroke(new BasicStroke((float) (1 + (y - iceY) / (H - iceY) * 2.2), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(c(0xFFFFFF, 0.05 + rnd.nextDouble() * 0.12)); g.draw(new Line2D.Double(x, y, x + len, y));
        }
        g.setStroke(new BasicStroke(1.2f)); g.setColor(c(0xFFFFFF, 0.08));
        for (int i = 0; i < 9; i++) { double x = rnd.nextDouble() * W, y = iceY + H * 0.04 + rnd.nextDouble() * (H - iceY - H * 0.06); Path2D p = new Path2D.Double(); p.moveTo(x, y); for (int k = 0; k < 4; k++) { x += (rnd.nextDouble() - 0.3) * W * 0.04; y += (rnd.nextDouble() - 0.5) * H * 0.02; p.lineTo(x, y); } g.draw(p); }
        // виньетка
        g.setPaint(new RadialGradientPaint(new Point2D.Double(W / 2.0, H * 0.55), (float) (Math.max(W, H) * 0.75), new float[]{0.45f, 1f}, new Color[]{c(0x000000, 0), c(0x000000, 0.72)})); g.fill(new Rectangle2D.Double(0, 0, W, H));
        g.dispose(); return sprite(im);
    }

    /** Надпись с мягким свечением. Шрифт системный (Dialog), поддерживает кириллицу. */
    static LoadArt.Sprite label(String s, double px, int rgb, int glow) {
        java.awt.Font f = new java.awt.Font("Dialog", java.awt.Font.BOLD, Math.max(8, (int) px));
        BufferedImage m = canvas(8, 8); Graphics2D mg = gfx(m); mg.setFont(f); java.awt.FontMetrics fm = mg.getFontMetrics(); int tw = fm.stringWidth(s), th = fm.getHeight(); mg.dispose();
        int pad = (int) (px * 0.6), W = tw + pad * 2, H = th + pad * 2;
        BufferedImage im = canvas(W, H); Graphics2D g = gfx(im); g.setFont(f);
        for (int i = 6; i >= 1; i--) { g.setColor(c(glow, 0.05 + 0.02 * (7 - i))); g.setStroke(new BasicStroke((float) (i * px * 0.05), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            java.awt.font.GlyphVector gv = f.createGlyphVector(g.getFontRenderContext(), s); g.translate(pad, pad + fm.getAscent()); g.draw(gv.getOutline()); g.translate(-pad, -(pad + fm.getAscent())); }
        g.setPaint(new GradientPaint(0, pad, c(0xFFFFFF), 0, pad + th, c(rgb))); g.drawString(s, pad, pad + fm.getAscent());
        g.dispose(); return sprite(im);
    }
}
