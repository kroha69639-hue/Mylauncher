package com.telegaq.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Все данные telegaq. Пока сервер не подключён, хранится на телефоне.
 * Позже этот класс заменим на работу с сервером — экраны менять не придётся.
 */
public class Store {

    public static final String SAVED = "saved";   // «Избранное»
    public static final String BOT = "bot";       // встроенный бот-помощник

    public static class Contact {
        public String id, name, email;
        public Contact(String id, String name, String email) {
            this.id = id; this.name = name; this.email = email;
        }
    }

    public static class Message {
        public boolean out;
        public String text;
        public long time;
        public Message(boolean out, String text, long time) {
            this.out = out; this.text = text; this.time = time;
        }
    }

    public static class Call {
        public String contactId, name, status;
        public boolean outgoing;
        public long time;
    }

    private final SharedPreferences sp;

    public Store(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("telegaq", Context.MODE_PRIVATE);
    }

    // ---------- аккаунт ----------
    public boolean isLoggedIn() { return sp.getBoolean("logged_in", false); }
    public String email()       { return sp.getString("email", ""); }
    public String firstName()   { return sp.getString("first", ""); }
    public String lastName()    { return sp.getString("last", ""); }
    public String username()    { return sp.getString("username", ""); }

    public String fullName() {
        String n = (firstName() + " " + lastName()).trim();
        return n.isEmpty() ? email() : n;
    }

    public void setEmail(String e) { sp.edit().putString("email", e).apply(); }

    public void saveProfile(String first, String last, String username) {
        sp.edit().putString("first", first).putString("last", last)
                .putString("username", username).putBoolean("logged_in", true).apply();
    }

    public void logout() { sp.edit().clear().apply(); }

    // ---------- код подтверждения ----------
    public String newCode() {
        String code = String.valueOf(10000 + new java.util.Random().nextInt(90000));
        sp.edit().putString("code", code).putLong("code_time", System.currentTimeMillis()).apply();
        return code;
    }

    public boolean checkCode(String code) {
        long age = System.currentTimeMillis() - sp.getLong("code_time", 0);
        return age < 10 * 60 * 1000 && code.equals(sp.getString("code", "#"));
    }

    // ---------- контакты ----------
    public List<Contact> contacts() {
        List<Contact> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("contacts", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                list.add(new Contact(o.getString("id"), o.getString("name"), o.optString("email")));
            }
        } catch (Exception ignored) {}
        Collections.sort(list, (x, y) -> x.name.compareToIgnoreCase(y.name));
        return list;
    }

    public Contact contact(String id) {
        if (SAVED.equals(id)) return new Contact(SAVED, "Избранное", "");
        if (BOT.equals(id)) return new Contact(BOT, "telegaq Бот", "");
        for (Contact c : contacts()) if (c.id.equals(id)) return c;
        return null;
    }

    public Contact addContact(String name, String email) {
        try {
            JSONArray a = new JSONArray(sp.getString("contacts", "[]"));
            JSONObject o = new JSONObject();
            String id = "c" + System.currentTimeMillis();
            o.put("id", id).put("name", name).put("email", email);
            a.put(o);
            sp.edit().putString("contacts", a.toString()).apply();
            return new Contact(id, name, email);
        } catch (Exception e) {
            return null;
        }
    }

    public void deleteContact(String id) {
        try {
            JSONArray a = new JSONArray(sp.getString("contacts", "[]"));
            JSONArray b = new JSONArray();
            for (int i = 0; i < a.length(); i++)
                if (!a.getJSONObject(i).getString("id").equals(id)) b.put(a.get(i));
            sp.edit().putString("contacts", b.toString()).remove("msg_" + id).apply();
        } catch (Exception ignored) {}
    }

    // ---------- сообщения ----------
    public List<Message> messages(String chatId) {
        List<Message> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("msg_" + chatId, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                list.add(new Message(o.getBoolean("out"), o.getString("text"), o.getLong("time")));
            }
        } catch (Exception ignored) {}
        return list;
    }

    public void addMessage(String chatId, boolean out, String text) {
        try {
            JSONArray a = new JSONArray(sp.getString("msg_" + chatId, "[]"));
            JSONObject o = new JSONObject();
            o.put("out", out).put("text", text).put("time", System.currentTimeMillis());
            a.put(o);
            sp.edit().putString("msg_" + chatId, a.toString()).apply();
        } catch (Exception ignored) {}
    }

    public void deleteMessage(String chatId, int index) {
        try {
            JSONArray a = new JSONArray(sp.getString("msg_" + chatId, "[]"));
            if (index >= 0 && index < a.length()) a.remove(index);
            sp.edit().putString("msg_" + chatId, a.toString()).apply();
        } catch (Exception ignored) {}
    }

    /** Чаты для главного экрана: все, где есть сообщения, новые сверху. */
    public List<String> chatIds() {
        List<String> ids = new ArrayList<>();
        ids.add(SAVED);
        for (Contact c : contacts()) if (!messages(c.id).isEmpty()) ids.add(c.id);
        Collections.sort(ids, (x, y) -> Long.compare(lastTime(y), lastTime(x)));
        return ids;
    }

    private long lastTime(String id) {
        List<Message> m = messages(id);
        return m.isEmpty() ? 0 : m.get(m.size() - 1).time;
    }

    // ---------- звонки ----------
    public void addCall(Contact c, boolean outgoing, String status) {
        try {
            JSONArray a = new JSONArray(sp.getString("calls", "[]"));
            JSONObject o = new JSONObject();
            o.put("id", c.id).put("name", c.name).put("out", outgoing)
                    .put("status", status).put("time", System.currentTimeMillis());
            a.put(o);
            sp.edit().putString("calls", a.toString()).apply();
        } catch (Exception ignored) {}
    }

    public List<Call> calls() {
        List<Call> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("calls", "[]"));
            for (int i = a.length() - 1; i >= 0; i--) {
                JSONObject o = a.getJSONObject(i);
                Call c = new Call();
                c.contactId = o.getString("id");
                c.name = o.getString("name");
                c.outgoing = o.getBoolean("out");
                c.status = o.getString("status");
                c.time = o.getLong("time");
                list.add(c);
            }
        } catch (Exception ignored) {}
        return list;
    }

    // ---------- время ----------
    public static String time(long t) {
        Calendar now = Calendar.getInstance();
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        if (now.get(Calendar.YEAR) == c.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)) {
            return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(t));
        }
        return new SimpleDateFormat("d MMM", new Locale("ru")).format(new Date(t));
    }

    public static String clock(long t) {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(t));
    }
}
