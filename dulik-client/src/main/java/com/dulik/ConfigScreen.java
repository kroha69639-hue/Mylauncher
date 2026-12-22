package com.dulik;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Окно конфигов: список файлов, поле имени, Сохранить / Загрузить / Удалить. */
public class ConfigScreen extends Screen {
    private final Screen parent; private EditBox box; private String msg = ""; private List<String> files = List.of();
    private int px, py, pw = 210, ph = 190, bx, by, lx, ly, lw; private static final int ROW = 15, MAXR = 7;

    public ConfigScreen(Screen parent) { super(Component.literal("config")); this.parent = parent; }

    @Override protected void init() {
        px = width / 2 - pw / 2; py = height / 2 - ph / 2; bx = px + 10; by = py + 28; lx = px + 10; ly = py + 82; lw = pw - 20;
        box = new EditBox(font, bx, by, pw - 20, 16, Component.literal("name")); box.setMaxLength(24); box.setValue(Config.last.isEmpty() ? "my" : Config.last);
        addRenderableWidget(box); setInitialFocus(box); files = Config.list();
    }
    private int[] btn(int i) { int w = (pw - 20 - 8) / 3; return new int[]{px + 10 + i * (w + 4), py + 52, w, 17}; }
    private static final String[] BL = {"сохранить", "загрузить", "удалить"};

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        final int s = Draw.gs(), acc = Theme.acc();
        g.fillGradient(0, 0, width, height, 0xCC2B2B30, 0xEE0A0A0C);
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        Draw.rrPx(g, (px - 1) * s, (py - 1) * s, (pw + 2) * s, (ph + 2) * s, 6 * s, acc & 0x00FFFFFF | 0x99000000);
        Draw.rrPx(g, px * s, py * s, pw * s, ph * s, 5 * s, 0xEE17141F);
        for (int i = 0; i < 3; i++) { int[] b = btn(i); Draw.rrPx(g, b[0] * s, b[1] * s, b[2] * s, b[3] * s, 4 * s, Draw.in(mx, my, b[0], b[1], b[2], b[3]) ? 0xFF2B2538 : 0xFF1B1824); }
        int rows = Math.min(MAXR, files.size());
        for (int i = 0; i < rows; i++) { int ry = ly + i * ROW; Draw.rrPx(g, lx * s, ry * s, lw * s, (ROW - 2) * s, 4 * s, Draw.in(mx, my, lx, ry, lw, ROW - 2) ? 0xFF2B2538 : 0xFF1B1824); }
        g.pose().popMatrix();
        Draw.text(g, "Конфиги", width / 2 - Draw.tw("Конфиги") / 2, py + 8, 0xFFE9E9F2);
        super.render(g, mx, my, dt);
        for (int i = 0; i < 3; i++) { int[] b = btn(i); Draw.text(g, BL[i], b[0] + b[2] / 2 - Draw.tw(BL[i]) / 2, b[1] + 5, 0xFFFFFFFF); }
        Draw.text(g, "файлы (клик — выбрать, двойной — загрузить):", lx, ly - 11, 0xFF8F8BA3);
        for (int i = 0; i < rows; i++) { String n = files.get(i); Draw.text(g, n, lx + 6, ly + i * ROW + 3, n.equals(Config.last) ? acc : 0xFFC4C0D2); }
        if (!msg.isEmpty()) Draw.text(g, msg, px + 10, py + ph - 14, 0xFFA9A5BA);
    }

    private void act(int i) {
        String n = box.getValue();
        switch (i) {
            case 0 -> msg = Config.save(n) ? "сохранено: " + Config.clean(n) : "имя: буквы, цифры, _ и -";
            case 1 -> msg = Config.load(n) ? "загружено: " + Config.clean(n) : "нет такого конфига";
            default -> msg = Config.delete(n) ? "удалено: " + Config.clean(n) : "нет такого конфига";
        }
        files = Config.list();
    }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() == 0) {
            for (int i = 0; i < 3; i++) { int[] b = btn(i); if (Draw.in(e.x(), e.y(), b[0], b[1], b[2], b[3])) { act(i); return true; } }
            int rows = Math.min(MAXR, files.size());
            for (int i = 0; i < rows; i++) if (Draw.in(e.x(), e.y(), lx, ly + i * ROW, lw, ROW - 2)) { box.setValue(files.get(i)); if (dbl) act(1); return true; }
        }
        return super.mouseClicked(e, dbl);
    }
    @Override public boolean keyPressed(KeyEvent e) { if (e.key() == 257 || e.key() == 335) { act(0); return true; } return super.keyPressed(e); }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
