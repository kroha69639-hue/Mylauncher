package com.actest;

import net.minecraft.client.Minecraft;

/** Базовый модуль: включён/выключен, режим «умный обход» и одно числовое значение. */
public abstract class Module {
    public final String name, category, desc, valName;
    public boolean on; public int mode; public String[] modes = {"Умный", "Грубый"};
    public boolean smart() { return mode == 0; }
    public double val, min, max;

    protected Module(String name, String category, String desc, String valName, double min, double max, double def) {
        this.name = name; this.category = category; this.desc = desc; this.valName = valName;
        this.min = min; this.max = max; this.val = def;
    }

    public void toggle() { setOn(!on); }
    public void setOn(boolean v) {
        if (v == on) return; on = v;
        Minecraft mc = Minecraft.getInstance();
        if (v) onEnable(mc); else onDisable(mc);
    }
    protected void onEnable(Minecraft mc) {}
    protected void onDisable(Minecraft mc) {}
    public void tick(Minecraft mc) {}
}
