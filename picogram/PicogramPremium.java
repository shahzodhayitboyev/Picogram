package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Picogram Premium: holat Firestore'da, Stars va admin ruxsati bot orqali. */
public class PicogramPremium {

    public static final String[] PLANS = {"d7", "d30", "d90", "d90tg", "d180tg", "d365tg"};
    public static final String[] TITLES = {"7 kunlik", "30 kunlik", "3 oylik", "3 oylik + Telegram Premium", "6 oylik + Telegram Premium", "12 oylik + Telegram Premium"};
    public static final int[] DAYS = {7, 30, 90, 90, 180, 365};
    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final long FOREVER = 4102444800000L; // 2100-yil
    private static final String OWNER = "@ADMIN_ID@";

    /** Egasi (ADMIN_TELEGRAM_ID): doimiy Premium. */
    public static boolean isOwner(long userId) {
        return OWNER.equals(String.valueOf(userId));
    }

    private static final String API = "@API_URL@";
    private static final String BOT = "@BOT@";

    public static String storeUrl() {
        return API + "/";
    }

    public static boolean botEnabled() {
        return BOT.length() > 0 || starsEnabled();
    }

    private static volatile String botName = BOT;

    /** Bot nomi berilmagan bo'lsa, serverdan o'zi so'rab oladi. */
    private static void botName(Utilities.Callback<String> done) {
        async(() -> {
            if (botName.isEmpty()) {
                botName = new JSONObject(PicogramCloud.read(PicogramCloud.open(API + "/api/bot"))).getString("username");
            }
            return botName;
        }, done);
    }

    /** Botga adm_ID yuboradi; server yuboruvchi admin ekanini Telegram ID'sidan biladi. */
    public static void claimAdmin(int account, String uid, Utilities.Callback<Boolean> done) {
        toBot(account, "/start adm_" + uid, done);
    }

    /** Admindan so'rash: xabar foydalanuvchi nomidan ketadi, shuning uchun ID'ni soxtalab bo'lmaydi. */
    public static void requestAdmin(int account, String plan, Utilities.Callback<Boolean> done) {
        toBot(account, "/start prem_" + plan, done);
    }

    private static boolean trialShown;

    /** Birinchi kirishda 7 kunlik bepul Premium taklifi. Xabar faqat foydalanuvchi bosganda ketadi. */
    public static void offerTrial(android.app.Activity activity, int account) {
        long userId = UserConfig.getInstance(account).getClientUserId();
        String key = "trial_" + userId;
        if (activity == null || userId == 0 || trialShown || !botEnabled() || prefs().getBoolean(key, false) || isActive(userId)) return;
        trialShown = true;
        new org.telegram.ui.ActionBar.AlertDialog.Builder(activity)
                .setTitle("🎁 7 kun bepul Premium")
                .setMessage("Picogram Premium 7 kunga sovg'a. Olish uchun botimizga sizning nomingizdan /start xabari yuboriladi.")
                .setPositiveButton("Olish", (dialog, which) -> toBot(account, "/start trial", ok -> {
                    if (!Boolean.TRUE.equals(ok)) {
                        trialShown = false;
                        return;
                    }
                    prefs().edit().putBoolean(key, true).apply();
                    // bot yozib bo'lgach, holat qayta o'qiladi
                    for (int delay : new int[]{3000, 10000}) {
                        AndroidUtilities.runOnUIThread(() -> load(userId, state -> {}), delay);
                    }
                }))
                .setNegativeButton("Keyinroq", null)
                .show();
    }

    private static void toBot(int account, String text, Utilities.Callback<Boolean> done) {
        botName(name -> {
            if (name == null || name.isEmpty()) done.run(false);
            else send(account, name, text, done);
        });
    }

    private static void send(int account, String name, String text, Utilities.Callback<Boolean> done) {
        org.telegram.tgnet.TLRPC.TL_contacts_resolveUsername resolve = new org.telegram.tgnet.TLRPC.TL_contacts_resolveUsername();
        resolve.username = name;
        org.telegram.tgnet.ConnectionsManager.getInstance(account).sendRequest(resolve, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (!(response instanceof org.telegram.tgnet.TLRPC.TL_contacts_resolvedPeer)
                    || ((org.telegram.tgnet.TLRPC.TL_contacts_resolvedPeer) response).users.isEmpty()) {
                done.run(false);
                return;
            }
            org.telegram.tgnet.TLRPC.TL_contacts_resolvedPeer peer = (org.telegram.tgnet.TLRPC.TL_contacts_resolvedPeer) response;
            MessagesController.getInstance(account).putUsers(peer.users, false);
            MessagesStorage.getInstance(account).putUsersAndChats(peer.users, peer.chats, true, true);
            SendMessagesHelper.getInstance(account).sendMessage(
                    SendMessagesHelper.SendMessageParams.of(text, peer.users.get(0).id));
            done.run(true);
        }));
    }
    public static final int[] STARS = {50, 150, 400, 1400, 2200, 3700}; // standart; admin botdan o'zgartiradi (settings/stars)

    public static boolean starsEnabled() {
        return API.startsWith("https://");
    }

    /** Vercel serveridan Stars hisobi havolasi; xato bo'lsa null. */
    public static void invoice(long userId, String plan, Utilities.Callback<String> done) {
        async(() -> {
            HttpURLConnection c = PicogramCloud.open(API + "/api/invoice");
            PicogramCloud.send(c, "application/json", new JSONObject().put("plan", plan).put("userId", String.valueOf(userId)).toString());
            return new JSONObject(PicogramCloud.read(c)).getString("url");
        }, done);
    }

    public static class State {
        public String uid = "", status = "";
        public boolean admin;
        public long until;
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
            try {
                JSONObject prices = get("/settings/stars");
                if (prices != null) {
                    for (int i = 0; i < PLANS.length; i++) {
                        JSONObject v = prices.getJSONObject("fields").optJSONObject(PLANS[i]);
                        if (v != null) STARS[i] = v.optInt("integerValue", STARS[i]);
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            s.admin = get("/admins/" + s.uid) != null;
            if (isOwner(userId)) {
                // boshqalar ham ko'rishi uchun Firebase'ga bir marta yoziladi
                if (s.admin && s.until < FOREVER) {
                    post(":commit", new JSONObject().put("writes", new JSONArray().put(untilWrite(userId, FOREVER))));
                }
                s.until = FOREVER;
            }
            JSONObject request = get("/bot_requests/" + userId);
            if (request != null) s.status = string(request.getJSONObject("fields"), "status");
            // Premium yozuvi tayyor bo'lgach, tanlangan bezaklar qayta yuboriladi
            if (s.until > System.currentTimeMillis()) PicogramCloud.publish(userId);
            return s;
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
}
