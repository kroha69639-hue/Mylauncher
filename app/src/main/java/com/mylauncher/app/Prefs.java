package com.mylauncher.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Все настройки лаунчера в одном месте. */
public class Prefs {

    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE);
    }

    public int getRamMb()            { return sp.getInt("ram_mb", 1024); }
    public void setRamMb(int v)      { sp.edit().putInt("ram_mb", v).apply(); }

    public int getScalePercent()     { return sp.getInt("scale", 100); }
    public void setScalePercent(int v) { sp.edit().putInt("scale", v).apply(); }

    public boolean getShowFps()      { return sp.getBoolean("fps", false); }
    public void setShowFps(boolean v){ sp.edit().putBoolean("fps", v).apply(); }

    public boolean getShowSnapshots(){ return sp.getBoolean("snapshots", false); }
    public void setShowSnapshots(boolean v) { sp.edit().putBoolean("snapshots", v).apply(); }

    public String getLastVersion()   { return sp.getString("last_version", null); }
    public void setLastVersion(String v) { sp.edit().putString("last_version", v).apply(); }

    /** Ник аккаунта Microsoft (заполнится на этапе входа). */
    public String getAccountName()   { return sp.getString("account_name", null); }
    public void setAccountName(String v) { sp.edit().putString("account_name", v).apply(); }
}
