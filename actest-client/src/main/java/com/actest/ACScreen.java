package com.actest;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

public class ACScreen extends Screen {
    private static final String[] CATS = {"Бой", "Движение", "Мир"};
    public ACScreen() { super(Component.literal("ACTest")); }

    private static final class Slider extends AbstractSliderButton {
        private final Module m;
        Slider(int x, int y, int w, int h, Module m) {
            super(x, y, w, h, Component.empty(), (m.val - m.min) / (m.max - m.min)); this.m = m; updateMessage();
        }
        @Override protected void updateMessage() { setMessage(Component.literal(m.valName + ": " + String.format("%.2f", m.val))); }
        @Override protected void applyValue() { m.val = m.min + value * (m.max - m.min); }
    }

    @Override protected void init() {
        int colW = 210, gap = 10, x0 = (width - (colW * CATS.length + gap * (CATS.length - 1))) / 2;
        for (int c = 0; c < CATS.length; c++) {
            int x = x0 + c * (colW + gap), y = 40;
            for (Module m : ModuleManager.ALL) {
                if (!m.category.equals(CATS[c])) continue;
                addRenderableWidget(Button.builder(label(m), b -> { m.toggle(); b.setMessage(label(m)); }).bounds(x, y, 130, 18).build());
                addRenderableWidget(Button.builder(Component.literal(m.smart ? "Умный" : "Грубый"), b -> { m.smart = !m.smart; b.setMessage(Component.literal(m.smart ? "Умный" : "Грубый")); }).bounds(x + 134, y, 76, 18).build());
                y += 20;
                if (m.max > m.min) { addRenderableWidget(new Slider(x, y, colW, 14, m)); y += 16; }
                y += 6;
            }
        }
    }
    private static Component label(Module m) { return Component.literal((m.on ? "§a[ВКЛ] §f" : "§7[выкл] §f") + m.name); }

    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        g.drawCenteredString(font, Component.literal("ACTest — тест античита (правый Shift — меню)"), width / 2, 12, 0xFFFFFFFF);
        int colW = 210, gap = 10, x0 = (width - (colW * CATS.length + gap * (CATS.length - 1))) / 2;
        for (int c = 0; c < CATS.length; c++) g.drawString(font, "§l" + CATS[c], x0 + c * (colW + gap), 28, 0xFFB66DFF);
    }
    @Override public boolean isPauseScreen() { return false; }
}
