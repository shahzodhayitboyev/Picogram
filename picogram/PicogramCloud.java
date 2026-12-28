package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Profil ranglarini Firestore orqali ulashish (REST, qo'shimcha kutubxonasiz). */
public class PicogramCloud {

    private static final String KEY = "@API_KEY@";
    static final String DOCS = "projects/@PROJECT_ID@/databases/(default)/documents";
    private static final long CACHE_MS = 10 * 60 * 1000;

    static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final ConcurrentHashMap<Long, int[]> styles = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Long> checked = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Boolean> verified = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Long> verifiedChecked = new ConcurrentHashMap<>();
    private static final HashSet<Long> refreshed = new HashSet<>();

    private static String token;
    private static long tokenUntil;

    /** Hujjat maydonlari; hujjat yo'q bo'lsa null. Faqat worker oqimida. */
    private static JSONObject fields(String path) throws Exception {
        HttpURLConnection c = open("https://firestore.googleapis.com/v1/" + DOCS + "/" + path);
        c.setRequestProperty("Authorization", "Bearer " + token());
        return c.getResponseCode() == 404 ? null : new JSONObject(read(c)).getJSONObject("fields");
    }

    private static int number(JSONObject fields, String key) {
        JSONObject v = fields == null ? null : fields.optJSONObject(key);
        return v == null ? 0 : v.optInt("integerValue");
    }

    /** Boshqa foydalanuvchining bezagi {rang, belgi, effekt, halqa}; yuklanguncha nollar. */
    public static int[] styleOf(long userId, View view) {
        Long last = checked.get(userId);
        if (last == null || System.currentTimeMillis() - last > CACHE_MS) {
            checked.put(userId, System.currentTimeMillis());
            worker.execute(() -> {
                try {
                    JSONObject f = fields("colors/" + userId);
                    styles.put(userId, new int[]{number(f, "color"), number(f, "badge"), number(f, "effect"), number(f, "ring")});
                    if (view != null) view.postInvalidate();
                } catch (Exception e) {
                    FileLog.e(e);
                }
            });
        }
        int[] value = styles.get(userId);
        return value == null ? new int[4] : value;
    }

    /** badges/{id}: admin bot orqali beriladigan Picogram tasdig'i. */
    public static boolean verified(long userId, View view) {
        Long last = verifiedChecked.get(userId);
        if (userId > 0 && (last == null || System.currentTimeMillis() - last > CACHE_MS)) {
            verifiedChecked.put(userId, System.currentTimeMillis());
            worker.execute(() -> {
                try {
                    JSONObject f = fields("badges/" + userId);
                    JSONObject v = f == null ? null : f.optJSONObject("verified");
                    verified.put(userId, v != null && v.optBoolean("booleanValue"));
                    if (view != null) view.postInvalidate();
                } catch (Exception e) {
                    FileLog.e(e);
                }
            });
        }
        return Boolean.TRUE.equals(verified.get(userId));
    }

    private static final ConcurrentHashMap<Long, Long> premium = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Long> premiumChecked = new ConcurrentHashMap<>();

    /** premium_public/{id}: obuna tugash vaqti (ms). Hali yuklanmagan bo'lsa 0. */
    public static long premiumUntil(long userId, View view) {
        Long last = premiumChecked.get(userId);
        if (userId > 0 && (last == null || System.currentTimeMillis() - last > CACHE_MS)) {
            premiumChecked.put(userId, System.currentTimeMillis());
            worker.execute(() -> {
                try {
                    HttpURLConnection c = open("https://firestore.googleapis.com/v1/" + DOCS + "/premium_public/" + userId);
                    c.setRequestProperty("Authorization", "Bearer " + token());
                    long until = 0;
                    if (c.getResponseCode() != 404) {
                        String time = new JSONObject(read(c)).getJSONObject("fields").getJSONObject("until").getString("timestampValue");
                        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US);
                        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                        until = f.parse(time).getTime();
                    }
                    premium.put(userId, until);
                    if (view != null) view.postInvalidate();
                } catch (Exception e) {
                    FileLog.e(e);
                }
            });
        }
        Long value = premium.get(userId);
        return value == null ? 0 : value;
    }

    public static void forgetPremium(long userId) {
        premium.remove(userId);
    }

    /** Har ishga tushishda bir marta yozuvni yangilaydi (30 kunlik egalik muddati uzayadi). */
    public static synchronized void refreshOwn(long userId) {
        if (userId > 0 && (PicogramColors.selected() > 0 || PicogramPremium.isActive(userId)) && refreshed.add(userId)) publish(userId);
    }

    public static void publish(long userId) {
        if (userId <= 0) return;
        worker.execute(() -> {
            try {
                String bearer = token();
                // Premiumsiz faqat oddiy ranglar yoziladi (qoidalar boshqasini rad etadi)
                boolean vip = PicogramPremium.isActive(userId);
                int color = PicogramColors.selected();
                JSONObject fields = new JSONObject()
                        .put("uid", new JSONObject().put("stringValue", prefs().getString("uid", "")))
                        .put("color", integer(!vip && color >= PicogramColors.FIRST_PREMIUM ? 0 : color))
                        .put("badge", integer(vip ? PicogramColors.badgeStyle() : 0))
                        .put("effect", integer(vip ? PicogramColors.effect() : 0))
                        .put("ring", integer(vip ? PicogramColors.ring() : 0));
                JSONObject write = new JSONObject()
                        .put("update", new JSONObject().put("name", DOCS + "/colors/" + userId).put("fields", fields))
                        .put("updateTransforms", new JSONArray().put(new JSONObject()
                                .put("fieldPath", "t").put("setToServerValue", "REQUEST_TIME")));
                HttpURLConnection c = open("https://firestore.googleapis.com/v1/" + DOCS + ":commit");
                c.setRequestProperty("Authorization", "Bearer " + bearer);
                send(c, "application/json", new JSONObject().put("writes", new JSONArray().put(write)).toString());
                read(c);
            } catch (Exception e) {
                FileLog.e(e);
            }
        });
    }

    /** Statistika: kuniga bir marta faqat Telegram ID va server vaqti yoziladi. */
    public static void ping(long userId) {
        if (userId <= 0) return;
        String key = "ping_" + userId;
        long day = System.currentTimeMillis() / 86400000L;
        if (prefs().getLong(key, 0) == day) return;
        prefs().edit().putLong(key, day).apply();
        worker.execute(() -> {
            try {
                String bearer = token();
                try {
                    stamp(bearer, "installs/" + userId, true); // faqat birinchi marta o'tadi
                } catch (Exception ignore) {
                }
                stamp(bearer, "active/" + userId, false);
            } catch (Exception e) {
                prefs().edit().remove(key).apply();
                FileLog.e(e);
            }
        });
    }

    private static void stamp(String bearer, String path, boolean onlyNew) throws Exception {
        JSONObject write = new JSONObject()
                .put("update", new JSONObject().put("name", DOCS + "/" + path).put("fields", new JSONObject()))
                .put("updateTransforms", new JSONArray().put(new JSONObject()
                        .put("fieldPath", "t").put("setToServerValue", "REQUEST_TIME")));
        if (onlyNew) write.put("currentDocument", new JSONObject().put("exists", false));
        HttpURLConnection c = open("https://firestore.googleapis.com/v1/" + DOCS + ":commit");
        c.setRequestProperty("Authorization", "Bearer " + bearer);
        send(c, "application/json", new JSONObject().put("writes", new JSONArray().put(write)).toString());
        read(c);
    }

    private static JSONObject integer(int value) throws Exception {
        return new JSONObject().put("integerValue", String.valueOf(value));
    }

    static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_cloud", Context.MODE_PRIVATE);
    }

    /** Anonim Firebase hisobi. Faqat worker oqimida chaqiriladi. */
    static String token() throws Exception {
        if (token != null && System.currentTimeMillis() < tokenUntil) return token;
        String refresh = prefs().getString("refresh", null);
        JSONObject r;
        if (refresh == null) {
            HttpURLConnection c = open("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=" + KEY);
            send(c, "application/json", "{\"returnSecureToken\":true}");
            r = new JSONObject(read(c));
            prefs().edit().putString("refresh", r.getString("refreshToken")).putString("uid", r.getString("localId")).apply();
            token = r.getString("idToken");
        } else {
            HttpURLConnection c = open("https://securetoken.googleapis.com/v1/token?key=" + KEY);
            send(c, "application/x-www-form-urlencoded", "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(refresh, "UTF-8"));
            r = new JSONObject(read(c));
            prefs().edit().putString("refresh", r.getString("refresh_token")).putString("uid", r.getString("user_id")).apply();
            token = r.getString("id_token");
        }
        tokenUntil = System.currentTimeMillis() + 50 * 60 * 1000;
        return token;
    }

    static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        return c;
    }

    static void send(HttpURLConnection c, String type, String body) throws Exception {
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", type);
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.getBytes("UTF-8"));
        }
    }

    static String read(HttpURLConnection c) throws Exception {
        int code = c.getResponseCode();
        if (code >= 300) throw new Exception("Picogram cloud HTTP " + code);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        }
    }
}
