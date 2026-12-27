package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

/** Profil bezagi. 11 va undan yuqori ranglar faqat Picogram Premium uchun. */
public class PicogramColors {

    public static final String[] NAMES = {
            "Yo'q", "Okean", "Quyosh botishi", "Shimol yog'dusi", "Binafsha tun", "Shaftoli",
            "Zumrad", "Alanga", "Pushti orzu", "Oltin", "Kosmos",
            "Yoqut ⭐", "Neon ⭐", "Oltin tun ⭐", "Muz ⭐"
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
            {0xff8e0038, 0xffff1f5a},
            {0xff00ffa3, 0xffdc1fff},
            {0xff14100a, 0xffd4a017},
            {0xff83a4d4, 0xffb6fbff}
    };

    private static int selected = -1;

    public static int selected() {
        if (selected < 0) {
            selected = ApplicationLoader.applicationContext.getSharedPreferences("picogram_color", Context.MODE_PRIVATE)
                    .getInt("color", 0);
        }
        return selected;
    }

    public static void save(int value) {
        selected = value;
        ApplicationLoader.applicationContext.getSharedPreferences("picogram_color", Context.MODE_PRIVATE)
                .edit().putInt("color", value).apply();
        PicogramCloud.publish(UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId(), value);
    }

    public static final int FIRST_PREMIUM = 11;

    private static int[] colors(int i) {
        return i > 0 && i < COLORS.length ? COLORS[i] : null;
    }

    public static final String[] RINGS = {"Oltin", "Kamalak", "O'chiq"};
    public static final String[] OPTIONS = {"Jonli fon", "Yulduzchalar"};

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_color", Context.MODE_PRIVATE);
    }

    public static int ring() {
        return prefs().getInt("ring", 0);
    }

    public static void saveRing(int value) {
        prefs().edit().putInt("ring", value).apply();
    }

    public static boolean option(int i) {
        return prefs().getBoolean("option" + i, true);
    }

    public static void toggle(int i) {
        prefs().edit().putBoolean("option" + i, !option(i)).apply();
    }

    /** Tanlash tugmalari uchun rang juftligi. */
    public static int[] swatch(int i) {
        int[] c = colors(i);
        return c == null ? new int[]{0xff9aa0a6, 0xff9aa0a6} : c.clone();
    }

    /** Premium fon: rang (bo'lsa), jonli siljish va miltillovchi yulduzchalar. */
    public static void paintBackground(Canvas canvas, int width, int height, int index, boolean live, boolean stars, View view) {
        long time = android.os.SystemClock.uptimeMillis();
        int[] c = colors(index);
        if (c != null) {
            float shift = live ? (float) Math.sin(time / 1200.0) * width / 2f : 0;
            paint.setShader(new LinearGradient(shift, 0, width + shift, height, alpha(c[0], 0x80), alpha(c[1], 0x80), Shader.TileMode.MIRROR));
            canvas.drawRect(0, 0, width, height, paint);
        }
        if (stars) {
            paint.setShader(null);
            for (int i = 0; i < 18; i++) {
                float x = width * ((i * 61 % 97) / 97f);
                float y = height * ((i * 37 % 89) / 89f);
                float glow = live ? (float) Math.abs(Math.sin(time / 700.0 + i)) : 0.7f;
                paint.setColor(0x00fff2b0 | (int) (60 + 180 * glow) << 24);
                float r = AndroidUtilities.dp(1) + AndroidUtilities.dp(3) * glow;
                canvas.drawRect(x - r, y - r / 6, x + r, y + r / 6, paint);
                canvas.drawRect(x - r / 6, y - r, x + r / 6, y + r, paint);
            }
        }
        if (live && (c != null || stars)) view.postInvalidateOnAnimation();
    }

    private static int alpha(int color, int a) {
        return color & 0x00ffffff | a << 24;
    }

    /** Sozlamalar sahifasi: sarlavha foni va avatar halqasi. */
    public static void decorate(View header, View avatar) {
        PicogramCloud.refreshOwn(UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId(), selected());
        long me = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        boolean vip = PicogramPremium.isActive(me);
        int[] c = colors(selected() >= FIRST_PREMIUM && !vip ? 0 : selected());
        if (c == null && vip) {
            header.setBackground(null);
            avatar.setForeground(premiumRing());
            return;
        }
        if (c == null) {
            header.setBackground(null);
            avatar.setForeground(null);
            return;
        }
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{alpha(c[0], 0x80), alpha(c[1], 0x80)});
        float r = AndroidUtilities.dp(28);
        back.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        header.setBackground(back);

        if (vip) {
            avatar.setForeground(premiumRing());
            return;
        }
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setStroke(AndroidUtilities.dp(3), c[1]);
        avatar.setForeground(ring);
    }

    private static Drawable premiumRing() {
        if (ring() == 2) return null;
        final boolean rainbow = ring() == 1;
        return new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(Canvas canvas) {
                float cx = getBounds().exactCenterX(), cy = getBounds().exactCenterY();
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(AndroidUtilities.dp(4));
                p.setColor(0xffffc83d);
                p.setShader(rainbow ? new SweepGradient(cx, cy, new int[]{0xffff1f5a, 0xffffd200, 0xff38ef7d, 0xff2575fc, 0xffdc1fff, 0xffff1f5a}, null) : null);
                canvas.drawCircle(cx, cy, getBounds().width() / 2f - AndroidUtilities.dp(2), p);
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

    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** Profil sahifasining yuqori qismi: o'zimniki telefondan, boshqalarniki serverdan. */
    public static void draw(Canvas canvas, int width, int height, int account, long userId, View view) {
        if (userId <= 0) return;
        boolean own = userId == UserConfig.getInstance(account).getClientUserId();
        int index = own ? selected() : PicogramCloud.colorOf(userId, view);
        boolean vip = own ? PicogramPremium.isActive(userId) : PicogramCloud.premiumUntil(userId, view) > System.currentTimeMillis();
        if (index >= FIRST_PREMIUM && !vip) index = 0;
        if (!vip && colors(index) == null) return;
        // jonli fon kuchsiz telefonlarda o'chiq; tanlovlar faqat o'z telefonida
        boolean live = vip && SharedConfig.getDevicePerformanceClass() != SharedConfig.PERFORMANCE_CLASS_LOW
                && (!own || option(0));
        paintBackground(canvas, width, height, index, live, vip && (!own || option(1)), view);
    }
}
