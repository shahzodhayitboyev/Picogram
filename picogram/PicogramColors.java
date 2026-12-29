package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import java.util.HashMap;

/** Profil bezagi: ranglar, jonli fon, effektlar va avatar halqasi. */
public class PicogramColors {

    public static final String[] NAMES = {
            "Yo'q", "Okean", "Quyosh botishi", "Shimol yog'dusi", "Binafsha tun", "Shaftoli",
            "Zumrad", "Alanga", "Pushti orzu", "Oltin", "Kosmos",
            "Yoqut ⭐", "Neon ⭐", "Oltin tun ⭐", "Muz ⭐",
            "Galaktika ⭐", "Sakura ⭐", "Lava ⭐", "Dengiz tubi ⭐", "Kiberpank ⭐", "Shafaq ⭐",
            "Aurora ⭐", "Qirollik ⭐", "Obsidian ⭐", "Zumrad saroy ⭐", "Atirgul oltini ⭐", "Tungi okean ⭐"
    };

    private static final int[][] COLORS = {
            null,
            {0xff0077ff, 0xff00d4ff},
            {0xffff512f, 0xffdd2476},
            {0xff00c9a7, 0xff845ec2},
            {0xff6a11cb, 0xff2575fc},
            {0xffff9a8b, 0xffff6a88},
            {0xff11998e, 0xff38ef7d},
            {0xfff12711, 0xfff5af19},
            {0xffee9ca7, 0xffff5fa2},
            {0xfff7971e, 0xffffd200},
            {0xff0f2027, 0xff5b3fd1},
            {0xff8e0038, 0xffff1f5a, 0xffff8a3d},
            {0xff00ffa3, 0xffdc1fff, 0xff00c2ff},
            {0xff14100a, 0xffd4a017, 0xff7a4d00},
            {0xff83a4d4, 0xffb6fbff, 0xffd9c8ff},
            {0xff1b1247, 0xff8e2de2, 0xffff4fd8},
            {0xffff8fb1, 0xffffd6e0, 0xffc779d0},
            {0xff3a0000, 0xffff3d00, 0xffffc400},
            {0xff001f3f, 0xff0077b6, 0xff00f5d4},
            {0xffff007f, 0xff00f0ff, 0xfffcee09},
            {0xff2b1055, 0xffff5e62, 0xffffc371},
            {0xff031b34, 0xff00e5a0, 0xff7b5cff},
            {0xff1a0533, 0xff6a1b9a, 0xffffc83d},
            {0xff050505, 0xff3a3f58, 0xff9aa7ff},
            {0xff012a1f, 0xff0f9d6e, 0xffe6c65c},
            {0xff4a1c2f, 0xffd9777f, 0xffffd9b0},
            {0xff020b24, 0xff0b4f8a, 0xff39d0ff}
    };

    public static final int FIRST_PREMIUM = 11;
    public static final String[] RINGS = {"Oltin", "Kamalak", "O'chiq", "Neon aylanma", "Uzuqli aylanma", "Pulsatsiya",
            "Olov", "Yulduzli orbita", "Olmosli", "Shimol yog'dusi"};
    public static final String[] EFFECTS = {"Yo'q", "Yulduzlar", "Qor", "Pufakchalar", "Uchqunlar", "Yuraklar", "Kometalar", "Konfetti"};
    public static final String[] OPTIONS = {"Jonli fon"};

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_color", Context.MODE_PRIVATE);
    }

    private static long me() {
        return UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
    }

    /** Har bir akkauntning sozlamasi alohida: kalit oxirida foydalanuvchi ID. */
    private static String key(String name, long userId) {
        migrate();
        return name + "_" + userId;
    }

    /** Eski umumiy tanlov faqat hozir ochiq akkauntga o'tadi. */
    private static synchronized void migrate() {
        SharedPreferences p = prefs();
        long id = me();
        if (id <= 0 || p.getBoolean("per_account", false)) return;
        SharedPreferences.Editor e = p.edit();
        boolean old = false;
        for (String name : new String[]{"color", "ring", "effect", "badge"}) {
            if (p.contains(name)) {
                e.putInt(name + "_" + id, p.getInt(name, 0)).remove(name);
                old = true;
            }
        }
        for (String name : new String[]{"option0", "option1"}) {
            if (p.contains(name)) {
                e.putBoolean(name + "_" + id, p.getBoolean(name, true)).remove(name);
                old = true;
            }
        }
        e.putBoolean("per_account", true).putBoolean("had_shared", old).apply();
    }

    /** Ilgari umumiy sozlama bo'lgan: boshqa akkauntning serverdagi nusxasi ham yangilanishi kerak. */
    static boolean hadShared() {
        migrate();
        return prefs().getBoolean("had_shared", false);
    }

    public static int selected() {
        return selected(me());
    }

    public static int selected(long userId) {
        String k = key("color", userId);
        return prefs().getInt(k, 0);
    }

    public static void save(int value) {
        put("color", value);
    }

    public static int ring() {
        return ring(me());
    }

    public static int ring(long userId) {
        String k = key("ring", userId);
        return prefs().getInt(k, 0);
    }

    public static void saveRing(int value) {
        put("ring", value);
    }

    public static int effect() {
        return effect(me());
    }

    public static int effect(long userId) {
        String k = key("effect", userId);
        // eski "Yulduzchalar" tanlovi saqlanib qoladi
        return prefs().getInt(k, prefs().getBoolean(key("option1", userId), true) ? 1 : 0);
    }

    public static void saveEffect(int value) {
        put("effect", value);
    }

    public static int badgeStyle() {
        return badgeStyle(me());
    }

    public static int badgeStyle(long userId) {
        String k = key("badge", userId);
        return prefs().getInt(k, 0);
    }

    public static void saveBadgeStyle(int value) {
        put("badge", value);
    }

    public static boolean founderHidden(long userId) {
        String k = key("nofounder", userId);
        return prefs().getBoolean(k, false);
    }

    public static void saveFounderHidden(boolean hidden) {
        long id = me();
        String k = key("nofounder", id);
        prefs().edit().putBoolean(k, hidden).apply();
        PicogramCloud.publish(id);
    }

    /** isBadgeVisible: tanlov ("badge") saqlanadi, faqat ko'rinishi o'chadi. */
    public static boolean badgeVisible(long userId) {
        String k = key("nobadge", userId);
        return !prefs().getBoolean(k, false);
    }

    public static void saveBadgeVisible(boolean visible) {
        long id = me();
        String k = key("nobadge", id);
        prefs().edit().putBoolean(k, !visible).apply();
        PicogramCloud.publish(id);
    }

    public static String tag(long userId) {
        String k = key("tag", userId);
        return prefs().getString(k, "");
    }

    public static void saveTag(String value) {
        long id = me();
        String k = key("tag", id);
        prefs().edit().putString(k, value).apply();
        PicogramCloud.publish(id);
    }

    /** Rasmiy hisobga o'xshatib bo'lmaydi. */
    public static boolean tagAllowed(String value) {
        return value.length() <= 10 && !value.toLowerCase(java.util.Locale.ROOT).matches(".*(admin|picogram|telegram|support|official).*");
    }

    private static void put(String name, int value) {
        long id = me();
        String k = key(name, id);
        prefs().edit().putInt(k, value).apply();
        PicogramCloud.publish(id);
    }

    public static boolean option(int i) {
        return option(i, me());
    }

    private static boolean option(int i, long userId) {
        String k = key("option" + i, userId);
        return prefs().getBoolean(k, true);
    }

    public static void toggle(int i) {
        boolean value = !option(i);
        prefs().edit().putBoolean(key("option" + i, me()), value).apply();
    }

    private static int[] colors(int i) {
        return i > 0 && i < COLORS.length ? COLORS[i] : null;
    }

    /** Tanlash tugmalari uchun ranglar. */
    public static int[] swatch(int i) {
        int[] c = colors(i);
        return c == null ? new int[]{0xff9aa0a6, 0xff9aa0a6} : c.clone();
    }

    private static int alpha(int color, int a) {
        return color & 0x00ffffff | a << 24;
    }

    private static boolean lowPerformance() {
        return SharedConfig.getDevicePerformanceClass() == SharedConfig.PERFORMANCE_CLASS_LOW;
    }

    // ---- fon

    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final HashMap<Integer, RadialGradient> blobs = new HashMap<>();
    private static final Matrix matrix = new Matrix();
    private static final Path path = new Path();

    /** Gradient; jonli bo'lsa ustida suzuvchi yog'du dog'lari; eng ustida zarrachalar. */
    public static void paintBackground(Canvas canvas, int width, int height, int index, boolean live, int effect, View view) {
        if (width <= 0 || height <= 0) return;
        float t = (android.os.SystemClock.uptimeMillis() % 3600000L) / 1000f;
        int[] c = colors(index);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xff000000);
        if (c != null) {
            int[] soft = new int[c.length];
            for (int i = 0; i < c.length; i++) soft[i] = alpha(c[i], 0x80);
            paint.setShader(new LinearGradient(0, 0, width, height, soft, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, width, height, paint);
            if (live) {
                for (int i = 0; i < 4; i++) {
                    int color = c[(i + 1) % c.length];
                    RadialGradient blob = blobs.get(color);
                    if (blob == null) {
                        blob = new RadialGradient(0, 0, 1, alpha(color, 0xb0), alpha(color, 0), Shader.TileMode.CLAMP);
                        blobs.put(color, blob);
                    }
                    float radius = width * (0.55f + 0.15f * (float) Math.sin(t * 0.7f + i));
                    float x = width * (0.5f + 0.45f * (float) Math.sin(t * (0.23f + i * 0.07f) + i * 1.9f));
                    float y = height * (0.5f + 0.45f * (float) Math.cos(t * (0.17f + i * 0.05f) + i * 2.7f));
                    matrix.setScale(radius, radius);
                    matrix.postTranslate(x, y);
                    blob.setLocalMatrix(matrix);
                    paint.setShader(blob);
                    canvas.drawCircle(x, y, radius, paint);
                }
            }
        }
        paint.setShader(null);
        if (c != null && index >= FIRST_PREMIUM) luxury(canvas, width, height, live ? t : 1.5f);
        if (effect > 0 && effect < EFFECTS.length) particles(canvas, width, height, effect, live ? t : 3f);
        if (live && view != null && (c != null || effect > 0)) view.postInvalidateOnAnimation();
    }

    private static LinearGradient sheen, shade;

    /** Premium fonlar uchun: sekin o'tadigan yorug'lik nuri va pastki soya. */
    private static void luxury(Canvas canvas, int w, int h, float t) {
        if (sheen == null) {
            sheen = new LinearGradient(0, 0, 1, 0, new int[]{0x00ffffff, 0x38ffffff, 0x00ffffff}, null, Shader.TileMode.CLAMP);
            shade = new LinearGradient(0, 0, 0, 1, 0x00000000, 0x50000000, Shader.TileMode.CLAMP);
        }
        matrix.setScale(1, h);
        shade.setLocalMatrix(matrix);
        paint.setShader(shade);
        canvas.drawRect(0, 0, w, h, paint);

        float band = w * 0.35f, x = frac(t / 6f) * (w + h + band * 2) - band - h * 0.5f;
        matrix.setScale(band, 1);
        matrix.postRotate(25);
        matrix.postTranslate(x, 0);
        sheen.setLocalMatrix(matrix);
        paint.setShader(sheen);
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    private static void particles(Canvas canvas, int w, int h, int effect, float t) {
        float dp = AndroidUtilities.dpf2(1);
        int count = effect == 6 ? 5 : Math.max(16, Math.min(56, (int) (w * h / (dp * dp * 6000))));
        for (int i = 0; i < count; i++) {
            float a = frac(i * 0.618034f + 0.11f), b = frac(i * 0.754877f + 0.37f), s = frac(i * 0.569841f + 0.73f);
            float x = a * w, y = b * h;
            paint.setStyle(Paint.Style.FILL);
            switch (effect) {
                case 1: { // yulduzlar
                    float glow = (float) Math.abs(Math.sin(t * (0.8f + s) + i));
                    float r = dp * (2 + 5 * s) * (0.4f + 0.6f * glow);
                    paint.setColor(alpha(i % 3 == 0 ? 0xffffd85e : 0xffffffff, (int) (70 + 180 * glow)));
                    star(canvas, x, y, r, 4, 0.22f);
                    break;
                }
                case 2: { // qor
                    y = frac(b + t * (0.025f + 0.05f * s)) * h;
                    x += (float) Math.sin(t + i) * 14 * dp;
                    paint.setColor(alpha(0xffffffff, (int) (120 + 110 * s)));
                    canvas.drawCircle(x, y, dp * (1.5f + 3 * s), paint);
                    break;
                }
                case 3: { // pufakchalar
                    y = (1 - frac(b + t * (0.02f + 0.04f * s))) * h;
                    x += (float) Math.sin(t * 1.3f + i) * 10 * dp;
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1.4f * dp);
                    paint.setColor(0xb0ffffff);
                    float r = dp * (3 + 10 * s);
                    canvas.drawCircle(x, y, r, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(x - r / 3, y - r / 3, r / 6, paint);
                    break;
                }
                case 4: { // uchqunlar
                    float p = frac(b + t * (0.04f + 0.08f * s));
                    y = (1 - p) * h;
                    x += (float) Math.sin(t * 2 + i) * 18 * dp * p;
                    int fade = (int) (240 * (1 - p));
                    paint.setColor(alpha(0xffff7a18, fade / 3));
                    canvas.drawCircle(x, y, dp * (5 + 4 * s), paint);
                    paint.setColor(alpha(0xffffd15c, fade));
                    canvas.drawCircle(x, y, dp * (1.5f + 2 * s), paint);
                    break;
                }
                case 5: { // yuraklar
                    float p = frac(b + t * (0.02f + 0.035f * s));
                    y = (1 - p) * h;
                    x += (float) Math.sin(t + i * 2) * 16 * dp;
                    paint.setColor(alpha(i % 2 == 0 ? 0xffff4d79 : 0xffff8fab, (int) (220 * (1 - p * 0.6f))));
                    heart(canvas, x, y, dp * (4 + 7 * s));
                    break;
                }
                case 6: { // kometalar
                    float p = frac(b + t * (0.09f + 0.07f * s));
                    x = a * w + (p - 0.5f) * w;
                    y = p * h * 1.2f - 0.1f * h;
                    paint.setStrokeCap(Paint.Cap.ROUND);
                    for (int k = 0; k < 10; k++) {
                        paint.setStrokeWidth(dp * (3.2f - k * 0.28f));
                        paint.setColor(alpha(0xffffffff, 230 - k * 22));
                        canvas.drawLine(x - k * 7 * dp, y - k * 7 * dp, x - (k + 1) * 7 * dp, y - (k + 1) * 7 * dp, paint);
                    }
                    paint.setStrokeCap(Paint.Cap.BUTT);
                    break;
                }
                default: { // konfetti
                    y = frac(b + t * (0.035f + 0.05f * s)) * h;
                    int[] palette = {0xffff1f5a, 0xffffd200, 0xff38ef7d, 0xff2575fc, 0xffdc1fff};
                    paint.setColor(alpha(palette[i % palette.length], 220));
                    canvas.save();
                    canvas.rotate(t * 90 * (s + 0.3f) + i * 40, x, y);
                    float r = dp * (3 + 3 * s);
                    canvas.drawRect(x - r, y - r / 2.5f, x + r, y + r / 2.5f, paint);
                    canvas.restore();
                }
            }
        }
    }

    public static void star(Canvas canvas, float cx, float cy, float r, int points, float inner) {
        path.rewind();
        for (int k = 0; k < points * 2; k++) {
            double angle = Math.PI * k / points - Math.PI / 2;
            float radius = k % 2 == 0 ? r : r * inner;
            float x = cx + radius * (float) Math.cos(angle), y = cy + radius * (float) Math.sin(angle);
            if (k == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        canvas.drawPath(path, paint);
    }

    private static void heart(Canvas canvas, float x, float y, float r) {
        path.rewind();
        path.moveTo(x, y + r);
        path.cubicTo(x - 1.7f * r, y - 0.1f * r, x - 0.8f * r, y - 1.3f * r, x, y - 0.4f * r);
        path.cubicTo(x + 0.8f * r, y - 1.3f * r, x + 1.7f * r, y - 0.1f * r, x, y + r);
        canvas.drawPath(path, paint);
    }

    /** Butun sahifa foni: o'zimniki telefondan, boshqalarniki serverdan. opacity: ochilish animatsiyasi. */
    public static void draw(Canvas canvas, int width, int height, int account, long userId, View view, float opacity) {
        if (opacity <= 0f || userId <= 0) return;
        boolean own = userId == UserConfig.getInstance(account).getClientUserId();
        int[] style = own ? null : PicogramCloud.styleOf(userId, view);
        int index = own ? selected(userId) : style[0];
        boolean vip = own || PicogramPremium.isOwner(userId) ? PicogramPremium.isActive(userId) : PicogramCloud.premiumUntil(userId, view) > System.currentTimeMillis();
        if (index >= FIRST_PREMIUM && !vip && !org.telegram.messenger.PicogramCloud.owns(userId, "color", index, view)) index = 0;
        int effect = own ? effect(userId) : style[2];
        if (!vip && !org.telegram.messenger.PicogramCloud.owns(userId, "effect", effect, view)) effect = 0;
        if (colors(index) == null && effect == 0) return;
        boolean live = (vip || effect > 0) && !lowPerformance() && (!own || option(0, userId));
        if (opacity < 1f) canvas.saveLayerAlpha(0, 0, width, height, (int) (255 * opacity));
        else canvas.save();
        paintBackground(canvas, width, height, index, live, effect, view);
        canvas.restore();
    }

    // ---- avatar halqasi

    /** Sozlamalar sahifasi: avatar halqasi. Fon butun sahifaga draw() orqali chiziladi. */
    public static void decorate(View header, View avatar) {
        long me = me();
        PicogramCloud.refreshOwn(me);
        header.setBackground(null);
        avatar.setForeground(ringFor(PicogramPremium.isActive(me) || org.telegram.messenger.PicogramCloud.owns(me, "ring", ring(me), avatar), selected(me), ring(me)));
    }

    /** Profil sahifasidagi avatar halqasi. */
    public static void drawRing(Canvas canvas, View avatar, int account, long userId) {
        if (userId <= 0) return;
        boolean own = userId == UserConfig.getInstance(account).getClientUserId();
        int[] style = own ? null : PicogramCloud.styleOf(userId, avatar);
        boolean vip = own || PicogramPremium.isOwner(userId) ? PicogramPremium.isActive(userId) : PicogramCloud.premiumUntil(userId, avatar) > System.currentTimeMillis();
        vip = vip || org.telegram.messenger.PicogramCloud.owns(userId, "ring", own ? ring(userId) : style[3], avatar);
        Drawable ring = ringFor(vip, own ? selected(userId) : style[0], own ? ring(userId) : style[3]);
        if (ring == null) return;
        ring.setBounds(0, 0, avatar.getWidth(), avatar.getHeight());
        ring.draw(canvas);
        if (vip && !lowPerformance() && isAnimated(own ? ring(userId) : style[3])) avatar.postInvalidateOnAnimation();
    }

    private static boolean isAnimated(int style) {
        return style != 2;
    }

    private static Drawable ringFor(boolean vip, int index, int style) {
        if (vip) return premiumRing(style);
        int[] c = colors(index >= FIRST_PREMIUM ? 0 : index);
        if (c == null) return null;
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setStroke(AndroidUtilities.dp(3), c[1]);
        return ring;
    }

    public static Drawable premiumRing(final int style) {
        if (style == 2) return null;
        return new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Matrix turn = new Matrix();

            @Override
            public void draw(Canvas canvas) {
                float cx = getBounds().exactCenterX(), cy = getBounds().exactCenterY();
                float r = getBounds().width() / 2f - AndroidUtilities.dp(2);
                float t = lowPerformance() ? 0 : (android.os.SystemClock.uptimeMillis() % 3600000L) / 1000f;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(AndroidUtilities.dpf2(4));
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(0xffffc83d);
                int[] sweep = style == 1 ? new int[]{0xffff1f5a, 0xffffd200, 0xff38ef7d, 0xff2575fc, 0xffdc1fff, 0xffff1f5a}
                        : style == 3 ? new int[]{0xff00f0ff, 0x0000f0ff, 0xffff00c8, 0x00ff00c8, 0xff00f0ff}
                        : style == 4 ? new int[]{0xff2f61eb, 0xff8e2de2, 0xff00d4ff, 0xff2f61eb}
                        : style == 0 ? new int[]{0xffffe9a3, 0xffd4a017, 0xfffff6d5, 0xffb8860b, 0xffffe9a3}
                        : style == 6 ? new int[]{0xffff2a00, 0xffffc400, 0xffff6a00, 0xfffff0a0, 0xffff2a00}
                        : style == 7 ? new int[]{0xff4b2a9e, 0xff9f7bff, 0xff4b2a9e}
                        : style == 8 ? new int[]{0xffffffff, 0xff7fd8ff, 0xffd9c8ff, 0xffffffff, 0xff7fd8ff, 0xffffffff}
                        : style == 9 ? new int[]{0xff00e5a0, 0xff00b8ff, 0xff7b5cff, 0xff00e5a0}
                        : null;
                if (sweep != null) {
                    SweepGradient shader = new SweepGradient(cx, cy, sweep, null);
                    turn.setRotate(t * 120 % 360, cx, cy);
                    shader.setLocalMatrix(turn);
                    p.setShader(shader);
                }
                if (style == 4) {
                    float unit = (float) (2 * Math.PI * r / 12);
                    p.setPathEffect(new DashPathEffect(new float[]{unit * 0.7f, unit * 0.3f}, t * unit % unit));
                }
                if (style == 5) {
                    float wave = frac(t * 0.8f);
                    p.setAlpha((int) (200 * (1 - wave)));
                    p.setStrokeWidth(AndroidUtilities.dpf2(2));
                    canvas.drawCircle(cx, cy, r - AndroidUtilities.dp(6) + AndroidUtilities.dp(8) * wave, p);
                    p.setAlpha(255);
                    p.setStrokeWidth(AndroidUtilities.dpf2(3.5f));
                }
                // yumshoq yog'du, keyin asosiy halqa
                float width = p.getStrokeWidth();
                int alpha = p.getAlpha();
                float flicker = style == 6 ? 0.75f + 0.25f * (float) Math.sin(t * 9) : 1f;
                p.setStrokeWidth(width + AndroidUtilities.dpf2(3) * flicker);
                p.setAlpha(alpha / 4);
                canvas.drawCircle(cx, cy, r, p);
                p.setStrokeWidth(width);
                p.setAlpha(alpha);
                canvas.drawCircle(cx, cy, r, p);
                if (style == 7 || style == 8) sparkles(canvas, cx, cy, r, t, style, alpha);
                // sozlamalarda halqa View foreground'i: keyingi kadr shu yerda so'raladi
                if (!lowPerformance() && isAnimated(style)) invalidateSelf();
            }

            /** 7: aylanib yuruvchi yulduzlar; 8: joyida yaltirovchi olmoslar. */
            private void sparkles(Canvas canvas, float cx, float cy, float r, float t, int style, int alpha) {
                Shader shader = p.getShader();
                p.setShader(null);
                p.setPathEffect(null);
                p.setStyle(Paint.Style.FILL);
                int count = style == 7 ? 3 : 8;
                for (int i = 0; i < count; i++) {
                    double angle = 2 * Math.PI * i / count + (style == 7 ? t * 1.6 : 0);
                    float x = cx + r * (float) Math.cos(angle), y = cy + r * (float) Math.sin(angle);
                    float glow = style == 7 ? 1f : (float) Math.abs(Math.sin(t * 2 + i * 1.3f));
                    p.setColor(style == 7 ? 0xffffd85e : 0xffffffff);
                    p.setAlpha((int) (alpha * (0.35f + 0.65f * glow)));
                    float size = AndroidUtilities.dpf2(style == 7 ? 6 : 3 + 2.5f * glow);
                    path.rewind();
                    for (int k = 0; k < 8; k++) {
                        double a = Math.PI * k / 4;
                        float len = k % 2 == 0 ? size : size * 0.28f;
                        float px = x + len * (float) Math.cos(a), py = y + len * (float) Math.sin(a);
                        if (k == 0) path.moveTo(px, py);
                        else path.lineTo(px, py);
                    }
                    path.close();
                    canvas.drawPath(path, p);
                }
                p.setShader(shader);
                p.setAlpha(alpha);
            }

            @Override
            public void setAlpha(int alpha) {
                p.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(ColorFilter filter) {
                p.setColorFilter(filter);
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
    }
}
