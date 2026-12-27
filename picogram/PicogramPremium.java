package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Picogram Premium faqat Firestore orqali (server va botsiz). */
public class PicogramPremium {

    public static final String[] PLANS = {"d7", "d30", "d365"};
    public static final String[] TITLES = {"7 kun", "30 kun", "365 kun"};
    public static final int[] DAYS = {7, 30, 365};
    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final long FOREVER = 4102444800000L; // 2100-yil
    private static final String OWNER = "@ADMIN_ID@";

    /** Egasi (ADMIN_TELEGRAM_ID): doimiy Premium. */
    public static boolean isOwner(long userId) {
        return OWNER.equals(String.valueOf(userId));
    }

    public static class State {
        public String uid = "", info = "", status = "";
        public final int[] sums = {5000, 15000, 120000};
        public boolean admin;
        public long until;
    }

    public static class Request {
        public String uid, tg, name, plan, receipt, updateTime;
    }

    private interface Job<T> {
        T run() throws Exception;
    }

    /** Fonda bajaradi; xato bo'lsa null. Callback UI oqimida. */
    private static <T> void async(Job<T> job, Utilities.Callback<T> done) {
        PicogramCloud.worker.execute(() -> {
            T result = null;
            try {
                result = job.run();
            } catch (Throwable e) {
                FileLog.e(e);
            }
            T value = result;
            AndroidUtilities.runOnUIThread(() -> done.run(value));
        });
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_premium", Context.MODE_PRIVATE);
    }

    public static long until(long userId) {
        if (isOwner(userId)) return FOREVER;
        return Math.max(prefs().getLong("until_" + userId, 0), PicogramCloud.premiumUntil(userId, null));
    }

    public static boolean isActive(long userId) {
        return until(userId) > System.currentTimeMillis();
    }

    // ---- REST (faqat worker oqimida)

    private static HttpURLConnection connect(String path) throws Exception {
        HttpURLConnection c = PicogramCloud.open("https://firestore.googleapis.com/v1/" + PicogramCloud.DOCS + path);
        c.setRequestProperty("Authorization", "Bearer " + PicogramCloud.token());
        return c;
    }

    private static JSONObject get(String path) throws Exception {
        HttpURLConnection c = connect(path);
        return c.getResponseCode() == 404 ? null : new JSONObject(PicogramCloud.read(c));
    }

    private static String post(String action, JSONObject body) throws Exception {
        HttpURLConnection c = connect(action);
        PicogramCloud.send(c, "application/json", body.toString());
        return PicogramCloud.read(c);
    }

    private static JSONObject str(String value) throws Exception {
        return new JSONObject().put("stringValue", value);
    }

    private static String string(JSONObject fields, String key) {
        JSONObject v = fields == null ? null : fields.optJSONObject(key);
        return v == null ? "" : v.optString("stringValue");
    }

    private static SimpleDateFormat utc() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f;
    }

    private static long readUntil(long tg) throws Exception {
        JSONObject doc = get("/premium_public/" + tg);
        return doc == null ? 0 : utc().parse(doc.getJSONObject("fields").getJSONObject("until").getString("timestampValue")).getTime();
    }

    private static JSONObject write(String path, JSONObject fields) throws Exception {
        return new JSONObject().put("update", new JSONObject().put("name", PicogramCloud.DOCS + path).put("fields", fields));
    }

    private static JSONObject untilWrite(long tg, long until) throws Exception {
        return write("/premium_public/" + tg, new JSONObject()
                .put("until", new JSONObject().put("timestampValue", utc().format(new Date(until)) + "Z")));
    }

    // ---- foydalanuvchi

    public static void load(long userId, Utilities.Callback<State> done) {
        async(() -> {
            PicogramCloud.token();
            State s = new State();
            s.uid = PicogramCloud.prefs().getString("uid", "");
            s.until = readUntil(userId);
            prefs().edit().putLong("until_" + userId, s.until).apply();
            PicogramCloud.forgetPremium(userId);
            JSONObject settings = get("/settings/payment");
            if (settings != null) {
                JSONObject fields = settings.getJSONObject("fields");
                s.info = string(fields, "info");
                for (int i = 0; i < PLANS.length; i++) {
                    JSONObject v = fields.optJSONObject(PLANS[i]);
                    if (v != null) s.sums[i] = v.optInt("integerValue", s.sums[i]);
                }
            }
            s.admin = get("/admins/" + s.uid) != null;
            if (isOwner(userId)) {
                // boshqalar ham ko'rishi uchun Firebase'ga bir marta yoziladi
                if (s.admin && s.until < FOREVER) {
                    post(":commit", new JSONObject().put("writes", new JSONArray().put(untilWrite(userId, FOREVER))));
                }
                s.until = FOREVER;
            }
            JSONObject request = get("/requests/" + s.uid);
            if (request != null && String.valueOf(userId).equals(string(request.getJSONObject("fields"), "tg"))) {
                s.status = string(request.getJSONObject("fields"), "status");
            }
            return s;
        }, done);
    }

    public static void submit(long userId, String name, String plan, Uri image, Utilities.Callback<Boolean> done) {
        async(() -> {
            Bitmap bitmap = ImageLoader.loadBitmap(null, image, 1280, 1280, true);
            String receipt = "";
            // Firestore hujjati 1 MB dan oshmasligi kerak
            for (int quality = 80; quality >= 20; quality -= 20) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out);
                receipt = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
                if (receipt.length() < 700000) break;
            }
            PicogramCloud.token();
            String uid = PicogramCloud.prefs().getString("uid", "");
            JSONObject fields = new JSONObject()
                    .put("tg", str(String.valueOf(userId)))
                    .put("name", str(name.length() > 60 ? name.substring(0, 60) : name))
                    .put("plan", str(plan))
                    .put("receipt", str(receipt))
                    .put("status", str("pending"));
            JSONObject request = write("/requests/" + uid, fields).put("updateTransforms", new JSONArray()
                    .put(new JSONObject().put("fieldPath", "t").put("setToServerValue", "REQUEST_TIME")));
            post(":commit", new JSONObject().put("writes", new JSONArray().put(request)));
            return true;
        }, done);
    }

    // ---- admin (huquqni Firestore qoidalari tekshiradi)

    public static void pending(Utilities.Callback<ArrayList<Request>> done) {
        async(() -> {
            JSONObject query = new JSONObject()
                    .put("from", new JSONArray().put(new JSONObject().put("collectionId", "requests")))
                    .put("where", new JSONObject().put("fieldFilter", new JSONObject()
                            .put("field", new JSONObject().put("fieldPath", "status"))
                            .put("op", "EQUAL").put("value", str("pending"))))
                    .put("limit", 10);
            JSONArray rows = new JSONArray(post(":runQuery", new JSONObject().put("structuredQuery", query)));
            ArrayList<Request> list = new ArrayList<>();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject doc = rows.getJSONObject(i).optJSONObject("document");
                if (doc == null) continue;
                JSONObject fields = doc.getJSONObject("fields");
                Request r = new Request();
                r.uid = doc.getString("name").substring(doc.getString("name").lastIndexOf('/') + 1);
                r.updateTime = doc.getString("updateTime");
                r.tg = string(fields, "tg");
                r.name = string(fields, "name");
                r.plan = string(fields, "plan");
                r.receipt = string(fields, "receipt");
                list.add(r);
            }
            return list;
        }, done);
    }

    /** Tasdiqlash va muddat bitta commit'da: ikki marta bosilsa qayta qo'shilmaydi. */
    public static void decide(Request r, boolean approve, Utilities.Callback<Boolean> done) {
        async(() -> {
            JSONObject status = write("/requests/" + r.uid, new JSONObject().put("status", str(approve ? "approved" : "rejected")))
                    .put("updateMask", new JSONObject().put("fieldPaths", new JSONArray().put("status")))
                    .put("currentDocument", new JSONObject().put("updateTime", r.updateTime));
            JSONArray writes = new JSONArray().put(status);
            if (approve) {
                long tg = Long.parseLong(r.tg);
                int days = DAYS[java.util.Arrays.asList(PLANS).indexOf(r.plan)];
                writes.put(untilWrite(tg, Math.max(System.currentTimeMillis(), readUntil(tg)) + days * DAY));
            }
            post(":commit", new JSONObject().put("writes", writes));
            return true;
        }, done);
    }

    /** days > 0: qo'shish; 0: olib qo'yish. */
    public static void grant(long tg, int days, Utilities.Callback<Boolean> done) {
        async(() -> {
            long until = days == 0 ? 0 : Math.max(System.currentTimeMillis(), readUntil(tg)) + days * DAY;
            post(":commit", new JSONObject().put("writes", new JSONArray().put(untilWrite(tg, until))));
            PicogramCloud.forgetPremium(tg);
            return true;
        }, done);
    }

    public static void saveSettings(String info, int[] sums, Utilities.Callback<Boolean> done) {
        async(() -> {
            JSONObject fields = new JSONObject().put("info", str(info));
            for (int i = 0; i < PLANS.length; i++) {
                fields.put(PLANS[i], new JSONObject().put("integerValue", String.valueOf(sums[i])));
            }
            post(":commit", new JSONObject().put("writes", new JSONArray().put(write("/settings/payment", fields))));
            return true;
        }, done);
    }
}
