package com.dulik;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

public abstract class Module {
    public final String name, category, desc;
    public boolean on; public int key = -1;
    public final List<Setting> settings = new ArrayList<>();

    protected Module(String name, String category, String desc) { this.name = name; this.category = category; this.desc = desc; }
    protected <T extends Setting> T add(T s) { settings.add(s); return s; }

    public void toggle() { setOn(!on); }
    public void setOn(boolean v) {
        if (v == on) return; on = v;
        Minecraft mc = Minecraft.getInstance();
        if (v) onEnable(mc); else onDisable(mc);
    }
    protected void onEnable(Minecraft mc) {}
    protected void onDisable(Minecraft mc) {}
    /** В начале тика: расчёт цели и поворота. */
    public void pre(Minecraft mc) {}
    /** В конце тика (после отправки пакета позиции): удар. */
    public void tick(Minecraft mc) {}
}
