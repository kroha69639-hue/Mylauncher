package com.youvpn.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Saved servers: name + raw WireGuard config text. */
public class Store {
    public static class Server {
        public String name, conf;
        Server(String n, String c) { name = n; conf = c; }
    }

    private final SharedPreferences sp;
    public Store(Context c) { sp = c.getSharedPreferences("youvpn", Context.MODE_PRIVATE); }

    public List<Server> all() {
        List<Server> l = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("servers", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new Server(o.getString("n"), o.getString("c")));
            }
        } catch (Exception ignored) {}
        return l;
    }

    private void save(List<Server> l) {
        try {
            JSONArray a = new JSONArray();
            for (Server s : l) a.put(new JSONObject().put("n", s.name).put("c", s.conf));
            sp.edit().putString("servers", a.toString()).apply();
        } catch (Exception ignored) {}
    }

    public void add(String name, String conf) {
        List<Server> l = all();
        l.add(new Server(name, conf));
        save(l);
        if (sp.getInt("sel", -1) < 0) select(0);
    }

    public void remove(int i) {
        List<Server> l = all();
        if (i < 0 || i >= l.size()) return;
        l.remove(i);
        save(l);
        int s = sp.getInt("sel", -1);
        if (s >= l.size() || s == i) select(l.isEmpty() ? -1 : 0);
        else if (s > i) select(s - 1);
    }

    public int selected() { return sp.getInt("sel", -1); }
    public void select(int i) { sp.edit().putInt("sel", i).apply(); }
}
