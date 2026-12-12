package com.telegaq.app;

import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Работа с сервером (Firebase): аккаунт, профили, контакты, чаты. */
public final class Cloud {

    public interface Done { void ok(); void fail(String error); }
    public interface Got<T> { void ok(T value); void fail(String error); }
    public interface Listen<T> { void update(T value); }

    public static class User {
        public String uid, first = "", last = "", username = "", email = "";
        public long lastSeen;
        public String name() {
            String n = (first + " " + last).trim();
            return n.isEmpty() ? (username.isEmpty() ? email : username) : n;
        }
    }

    public static class Chat {
        public String id, other, lastText = "", lastFrom = "";
        public long lastTime;
    }

    public static class Msg {
        public String id, from, text;
        public long time;
        public boolean pending;
    }

    private static final FirebaseAuth auth = FirebaseAuth.getInstance();
    private static final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private static final Map<String, User> cache = new HashMap<>();

    private Cloud() {}

    // ================================================================ аккаунт
    public static FirebaseUser user() { return auth.getCurrentUser(); }
    public static String uid() { FirebaseUser u = user(); return u == null ? null : u.getUid(); }
    public static String email() { FirebaseUser u = user(); return u == null ? "" : u.getEmail(); }

    public static void register(String email, String pass, Done d) {
        auth.createUserWithEmailAndPassword(email, pass).addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { d.fail(authError(t.getException())); return; }
            user().sendEmailVerification();
            d.ok();
        });
    }

    public static void login(String email, String pass, Done d) {
        auth.signInWithEmailAndPassword(email, pass).addOnCompleteListener(t -> {
            if (t.isSuccessful()) d.ok(); else d.fail(authError(t.getException()));
        });
    }

    public static void resetPassword(String email, Done d) {
        auth.sendPasswordResetEmail(email).addOnCompleteListener(t -> {
            if (t.isSuccessful()) d.ok(); else d.fail(authError(t.getException()));
        });
    }

    public static void resendVerification(Done d) {
        FirebaseUser u = user();
        if (u == null) { d.fail("Сначала войди"); return; }
        u.sendEmailVerification().addOnCompleteListener(t -> {
            if (t.isSuccessful()) d.ok();
            else d.fail("Подожди минуту и попробуй снова");
        });
    }

    /** Обновить данные аккаунта с сервера и узнать, подтверждена ли почта. */
    public static void checkVerified(Got<Boolean> g) {
        FirebaseUser u = user();
        if (u == null) { g.fail("Сначала войди"); return; }
        u.reload().addOnCompleteListener(t -> {
            FirebaseUser fresh = user();
            if (!t.isSuccessful() || fresh == null) g.fail(authError(t.getException()));
            else g.ok(fresh.isEmailVerified());
        });
    }

    public static void logout() {
        auth.signOut();
        cache.clear();
    }

    static String authError(Exception e) {
        if (e instanceof FirebaseAuthUserCollisionException) return "Эта почта уже зарегистрирована — попробуй войти";
        if (e instanceof FirebaseAuthWeakPasswordException) return "Пароль слишком простой: минимум 6 символов";
        if (e instanceof FirebaseAuthInvalidUserException) return "Аккаунт с такой почтой не найден";
        if (e instanceof FirebaseAuthInvalidCredentialsException) return "Неверная почта или пароль";
        if (e instanceof FirebaseNetworkException) return "Нет подключения к интернету";
        return e == null ? "Что-то пошло не так" : "Ошибка: " + e.getMessage();
    }

    static String dbError(Exception e) {
        if (e == null) return "Что-то пошло не так";
        String m = String.valueOf(e.getMessage());
        if (m.contains("PERMISSION_DENIED")) return "Нет доступа (проверь правила Firestore)";
        if (m.contains("UNAVAILABLE") || m.contains("offline")) return "Нет подключения к интернету";
        return "Ошибка: " + m;
    }

    // ================================================================ профиль
    private static User toUser(DocumentSnapshot d) {
        User u = new User();
        u.uid = d.getId();
        u.first = str(d, "first");
        u.last = str(d, "last");
        u.username = str(d, "username");
        u.email = str(d, "email");
        Timestamp ts = d.getTimestamp("lastSeen");
        u.lastSeen = ts == null ? 0 : ts.toDate().getTime();
        return u;
    }

    private static String str(DocumentSnapshot d, String k) {
        String s = d.getString(k);
        return s == null ? "" : s;
    }

    public static void getUser(String uid, boolean fresh, Got<User> g) {
        if (!fresh && cache.containsKey(uid)) { g.ok(cache.get(uid)); return; }
        db.collection("users").document(uid).get().addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { g.fail(dbError(t.getException())); return; }
            DocumentSnapshot d = t.getResult();
            if (d == null || !d.exists()) { g.ok(null); return; }
            User u = toUser(d);
            cache.put(uid, u);
            g.ok(u);
        });
    }

    public static ListenerRegistration listenUser(String uid, Listen<User> l) {
        return db.collection("users").document(uid).addSnapshotListener((d, e) -> {
            if (d != null && d.exists()) {
                User u = toUser(d);
                cache.put(uid, u);
                l.update(u);
            }
        });
    }

    /** Сохранить профиль; ник уникален — проверяем, не занят ли он. */
    public static void saveProfile(String first, String last, String username, String oldUsername, Done d) {
        String me = uid();
        String name = username.toLowerCase();
        DocumentReference unameRef = db.collection("usernames").document(name);
        unameRef.get().addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { d.fail(dbError(t.getException())); return; }
            DocumentSnapshot s = t.getResult();
            if (s != null && s.exists() && !me.equals(s.getString("uid"))) {
                d.fail("Ник @" + username + " уже занят");
                return;
            }
            WriteBatch b = db.batch();
            Map<String, Object> u = new HashMap<>();
            u.put("first", first);
            u.put("last", last);
            u.put("username", username);
            u.put("email", email());
            u.put("lastSeen", FieldValue.serverTimestamp());
            b.set(db.collection("users").document(me), u, SetOptions.merge());
            b.set(unameRef, Collections.singletonMap("uid", me));
            b.set(db.collection("emails").document(email().toLowerCase()), Collections.singletonMap("uid", me));
            if (oldUsername != null && !oldUsername.isEmpty() && !oldUsername.equalsIgnoreCase(username)) {
                b.delete(db.collection("usernames").document(oldUsername.toLowerCase()));
            }
            b.commit().addOnCompleteListener(c -> {
                if (c.isSuccessful()) d.ok(); else d.fail(dbError(c.getException()));
            });
        });
    }

    public static void touchOnline() {
        String me = uid();
        if (me == null) return;
        db.collection("users").document(me)
                .set(Collections.singletonMap("lastSeen", FieldValue.serverTimestamp()), SetOptions.merge());
    }

    // ================================================================ поиск и контакты
    /** Найти человека по почте или @нику. */
    public static void findUser(String query, Got<User> g) {
        String q = query.trim().toLowerCase();
        DocumentReference ref = q.contains("@") && !q.startsWith("@")
                ? db.collection("emails").document(q)
                : db.collection("usernames").document(q.replace("@", ""));
        ref.get().addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { g.fail(dbError(t.getException())); return; }
            DocumentSnapshot d = t.getResult();
            if (d == null || !d.exists() || d.getString("uid") == null) { g.ok(null); return; }
            getUser(d.getString("uid"), true, g);
        });
    }

    public static void addContact(User u, Done d) {
        Map<String, Object> c = new HashMap<>();
        c.put("name", u.name());
        c.put("added", FieldValue.serverTimestamp());
        db.collection("users").document(uid()).collection("contacts").document(u.uid)
                .set(c).addOnCompleteListener(t -> {
                    if (t.isSuccessful()) d.ok(); else d.fail(dbError(t.getException()));
                });
    }

    public static void deleteContact(String contactUid) {
        db.collection("users").document(uid()).collection("contacts").document(contactUid).delete();
    }

    /** Список контактов: uid → имя, по алфавиту. */
    public static ListenerRegistration listenContacts(Listen<List<String[]>> l) {
        return db.collection("users").document(uid()).collection("contacts")
                .addSnapshotListener((s, e) -> {
                    List<String[]> list = new ArrayList<>();
                    if (s != null) for (DocumentSnapshot d : s.getDocuments()) {
                        list.add(new String[]{d.getId(), str(d, "name")});
                    }
                    Collections.sort(list, (a, b) -> a[1].compareToIgnoreCase(b[1]));
                    l.update(list);
                });
    }

    // ================================================================ чаты
    public static String chatId(String other) {
        String me = uid();
        return me.compareTo(other) < 0 ? me + "_" + other : other + "_" + me;
    }

    public static ListenerRegistration listenChats(Listen<List<Chat>> l) {
        String me = uid();
        return db.collection("chats").whereArrayContains("members", me)
                .addSnapshotListener((s, e) -> {
                    List<Chat> list = new ArrayList<>();
                    if (s != null) for (DocumentSnapshot d : s.getDocuments()) {
                        Chat c = new Chat();
                        c.id = d.getId();
                        String[] p = c.id.split("_");
                        c.other = p[0].equals(me) ? (p.length > 1 ? p[1] : me) : p[0];
                        c.lastText = str(d, "lastText");
                        c.lastFrom = str(d, "lastFrom");
                        Timestamp ts = d.getTimestamp("lastTime", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
                        c.lastTime = ts == null ? 0 : ts.toDate().getTime();
                        list.add(c);
                    }
                    Collections.sort(list, (a, b) -> Long.compare(b.lastTime, a.lastTime));
                    l.update(list);
                });
    }

    public static ListenerRegistration listenMessages(String other, Listen<List<Msg>> l) {
        return db.collection("chats").document(chatId(other)).collection("messages")
                .orderBy("time", Query.Direction.ASCENDING).limitToLast(500)
                .addSnapshotListener((s, e) -> {
                    List<Msg> list = new ArrayList<>();
                    if (s != null) for (DocumentSnapshot d : s.getDocuments()) {
                        Msg m = new Msg();
                        m.id = d.getId();
                        m.from = str(d, "from");
                        m.text = str(d, "text");
                        Timestamp ts = d.getTimestamp("time", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
                        m.time = ts == null ? System.currentTimeMillis() : ts.toDate().getTime();
                        m.pending = d.getMetadata().hasPendingWrites();
                        list.add(m);
                    }
                    l.update(list);
                });
    }

    public static void send(String other, String text) {
        String me = uid();
        String id = chatId(other);
        DocumentReference chat = db.collection("chats").document(id);
        WriteBatch b = db.batch();
        Map<String, Object> c = new HashMap<>();
        c.put("members", me.equals(other) ? Collections.singletonList(me) : Arrays.asList(me, other));
        c.put("lastText", text.length() > 200 ? text.substring(0, 200) : text);
        c.put("lastFrom", me);
        c.put("lastTime", FieldValue.serverTimestamp());
        b.set(chat, c, SetOptions.merge());
        Map<String, Object> m = new HashMap<>();
        m.put("from", me);
        m.put("text", text);
        m.put("time", FieldValue.serverTimestamp());
        b.set(chat.collection("messages").document(), m);
        b.commit();   // работает и без интернета: отправится, когда сеть появится
    }

    public static void deleteMessage(String other, String msgId) {
        db.collection("chats").document(chatId(other)).collection("messages").document(msgId).delete();
    }
}
