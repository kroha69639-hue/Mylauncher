package com.dulik;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Окно смены аккаунта: ввести ник или выбрать из сохранённых. */
public class AccountScreen extends Screen {
    private final Screen parent; private EditBox box; private String msg = "";
    private int bx, by, bw, bh, ax, ay, aw, ah, lx, ly, lw;
    private static final int ROW = 16;

    public AccountScreen(Screen parent) { super(Component.literal("account")); this.parent = parent; }

    @Override protected void init() {
        int pw = 190; bx = width / 2 - pw / 2 + 10; by = height / 2 - 62; bw = pw - 70; bh = 16;
        box = new EditBox(font, bx, by, bw, bh, Component.literal("nick"));
        box.setMaxLength(16); box.setValue(Account.name());
        addRenderableWidget(box); setInitialFocus(box);
        ax = bx + bw + 6; ay = by; aw = 44; ah = bh;
        lx = width / 2 - pw / 2 + 10; ly = by + 40; lw = pw - 20;
    }

    private void apply(String n) { msg = Account.set(n, true) ? "ник: " + n : "ник: 3-16 символов, A-Z a-z 0-9 _"; if (box != null && Account.valid(n)) box.setValue(n); }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        final int s = Draw.gs(), acc = Theme.acc();
        g.fillGradient(0, 0, width, height, 0xCC2B2B30, 0xEE0A0A0C);
        int pw = 190, rows = Math.min(6, Account.SAVED.size()), ph = 112 + rows * ROW, px = width / 2 - pw / 2, py = height / 2 - 80;
        g.pose().pushMatrix(); g.pose().scale(1f / s, 1f / s);
        Draw.rrPx(g, (px - 1) * s, (py - 1) * s, (pw + 2) * s, (ph + 2) * s, 6 * s, acc & 0x00FFFFFF | 0x99000000);
        Draw.rrPx(g, px * s, py * s, pw * s, ph * s, 5 * s, 0xEE17141F);
        boolean hov = Draw.in(mx, my, ax, ay, aw, ah);
        Draw.rrPx(g, ax * s, ay * s, aw * s, ah * s, 4 * s, hov ? 0xFF2B2538 : 0xFF1B1824);
        for (int i = 0; i < rows; i++) {
            int ry = ly + i * ROW; boolean h = Draw.in(mx, my, lx, ry, lw, ROW - 2);
            Draw.rrPx(g, lx * s, ry * s, lw * s, (ROW - 2) * s, 4 * s, h ? 0xFF2B2538 : 0xFF1B1824);
        }
        g.pose().popMatrix();
        Draw.text(g, "Аккаунт", width / 2 - Draw.tw("Аккаунт") / 2, py + 8, 0xFFE9E9F2);
        Draw.text(g, "Сейчас: " + Account.name(), px + 10, py + 22, 0xFFA9A5BA);
        super.render(g, mx, my, dt);
        Draw.text(g, "войти", ax + aw / 2 - Draw.tw("войти") / 2, ay + 4, 0xFFFFFFFF);
        Draw.text(g, "сохранённые:", lx, ly - 11, 0xFF8F8BA3);
        for (int i = 0; i < rows; i++) {
            String n = Account.SAVED.get(i); int ry = ly + i * ROW;
            Draw.text(g, n, lx + 6, ry + 3, n.equals(Account.current) ? acc : 0xFFC4C0D2);
            Draw.text(g, "x", lx + lw - 10, ry + 3, 0xFF8F8BA3);
        }
        if (!msg.isEmpty()) Draw.text(g, msg, px + 10, py + ph - 14, 0xFFA9A5BA);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() == 0) {
            if (Draw.in(e.x(), e.y(), ax, ay, aw, ah)) { apply(box.getValue().trim()); return true; }
            int rows = Math.min(6, Account.SAVED.size());
            for (int i = 0; i < rows; i++) {
                int ry = ly + i * ROW;
                if (Draw.in(e.x(), e.y(), lx, ry, lw, ROW - 2)) {
                    String n = Account.SAVED.get(i);
                    if (e.x() > lx + lw - 16) { Account.remove(n); msg = "удалён: " + n; } else apply(n);
                    return true;
                }
            }
        }
        return super.mouseClicked(e, dbl);
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == 257 || e.key() == 335) { apply(box.getValue().trim()); return true; }
        return super.keyPressed(e);
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
