package com.dulik;

/** Настройка модуля: ползунок, список или переключатель. */
public final class Setting {
    public enum Type { NUM, MODE, BOOL }
    public final String name; public final Type type;
    public double val, min, max, step; public int idx; public String[] opts; public boolean on;

    private Setting(String n, Type t) { name = n; type = t; }
    public static Setting num(String n, double min, double max, double def, double step) { Setting s = new Setting(n, Type.NUM); s.min = min; s.max = max; s.val = def; s.step = step; return s; }
    public static Setting mode(String n, int def, String... o) { Setting s = new Setting(n, Type.MODE); s.opts = o; s.idx = def; return s; }
    public static Setting bool(String n, boolean def) { Setting s = new Setting(n, Type.BOOL); s.on = def; return s; }
    public double d() { return val; }
    public int i() { return idx; }
    public boolean b() { return on; }
    public String text() {
        return switch (type) { case NUM -> step >= 1 ? String.valueOf((int) Math.round(val)) : String.format(java.util.Locale.ROOT, step >= 0.1 ? "%.1f" : "%.2f", val); case MODE -> opts[idx]; case BOOL -> on ? "Вкл" : "Выкл"; };
    }
}
