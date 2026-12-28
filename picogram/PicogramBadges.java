package org.telegram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.PicogramCloud;
import org.telegram.messenger.PicogramColors;
import org.telegram.messenger.PicogramPremium;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.WeakHashMap;

/** Ism yonidagi Picogram belgilari va ular bosilganda chiqadigan ma'lumot oynasi. */
public class PicogramBadges {

    public static final String[] STYLES = {"Tasdiq", "Toj", "Olmos", "Chaqmoq", "Yurak", "Alanga", "Yarim oy", "Uchqun", "Yulduz"};
    public static final int FOUNDER = -2, VERIFIED = -1; // 0 va undan katta: premium belgi turi

    private static final WeakHashMap<View, Long> owners = new WeakHashMap<>();

    static {
        PicogramCloud.changed = () -> {
            for (java.util.Map.Entry<View, Long> e : new ArrayList<>(owners.entrySet())) {
                View view = e.getKey();
                if (view instanceof SimpleTextView) apply((SimpleTextView) view, e.getValue());
            }
        };
    }

    public static ArrayList<Integer> of(long userId, View view) {
        ArrayList<Integer> list = new ArrayList<>(3);
        if (userId <= 0) return list;
        boolean own = userId == UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        if (PicogramPremium.isOwner(userId)) list.add(FOUNDER);
        if (PicogramCloud.verified(userId, view)) list.add(VERIFIED);
        boolean premium = own || PicogramPremium.isOwner(userId) ? PicogramPremium.isActive(userId) : PicogramCloud.premiumUntil(userId, view) > System.currentTimeMillis();
        int picked = own ? PicogramColors.badgeStyle() : PicogramCloud.styleOf(userId, view)[1];
        if (premium || PicogramCloud.owns(userId, "badge", picked, view)) {
            int style = own ? PicogramColors.badgeStyle() : PicogramCloud.styleOf(userId, view)[1];
            if (style < 0 || style >= STYLES.length) style = 0;
            // admin tasdig'i bo'lsa, bir xil galochka ikki marta chiqmasin
            if (style != 0 || !list.contains(VERIFIED)) list.add(style);
        }
        return list;
    }

    /** Rasmiy belgisi bor joyga tegilmaydi; holat serverdan kelguncha ikki marta qayta tekshiriladi. */
    public static void attach(SimpleTextView view, long userId) {
        if (view == null) return;
        owners.put(view, userId);
        apply(view, userId);
        for (int delay : new int[]{1500, 5000}) {
            view.postDelayed(() -> {
                Long current = owners.get(view);
                if (current != null && current == userId) apply(view, userId);
            }, delay);
        }
    }

    /** Chat ro'yxati: ism yonida chizadi. */
    public static void drawInList(Canvas canvas, View cell, long userId, float nameRight, float maxRight, float top) {
        ArrayList<Integer> list = of(userId, cell);
        if (list.isEmpty()) return;
        int size = AndroidUtilities.dp(18), gap = AndroidUtilities.dp(3);
        float width = list.size() * (size + gap);
        int left = Math.round(Math.min(nameRight, maxRight - width)) + gap;
        for (int kind : list) {
            Icon icon = new Icon(kind);
            icon.setBounds(left, Math.round(top), left + size, Math.round(top) + size);
            icon.draw(canvas);
            left += size + gap;
        }
    }

    /** Sozlamalar sahifasi: ism yozilgan matnni topib, belgini qo'shadi. */
    public static void attachByName(View root, long userId, String name) {
        if (root instanceof SimpleTextView) {
            CharSequence text = ((SimpleTextView) root).getText();
            if (text != null && name.equals(text.toString().trim())) attach((SimpleTextView) root, userId);
        } else if (root instanceof TextView) {
            CharSequence text = ((TextView) root).getText();
            if (text != null && name.equals(text.toString().trim())) {
                ArrayList<Integer> list = of(userId, root);
                if (list.isEmpty()) return;
                Badges badges = new Badges(userId, list);
                badges.setBounds(0, 0, badges.getIntrinsicWidth(), badges.getIntrinsicHeight());
                ((TextView) root).setCompoundDrawablePadding(AndroidUtilities.dp(4));
                ((TextView) root).setCompoundDrawables(null, null, badges, null);
            }
        } else if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) attachByName(group.getChildAt(i), userId, name);
        }
    }

    private static void apply(SimpleTextView view, long userId) {
        Drawable current = view.getRightDrawable2();
        if (current != null && !(current instanceof Badges)) return;
        ArrayList<Integer> list = of(userId, view);
        if (list.isEmpty()) {
            if (current != null) view.setRightDrawable2(null);
            return;
        }
        if (current != null && ((Badges) current).list.equals(list) && ((Badges) current).userId == userId) return;
        view.setRightDrawable2(new Badges(userId, list));
    }

    public static class Badges extends Drawable {
        private final long userId;
        private final ArrayList<Integer> list;
        private boolean pressed;
        private float downX, downY;

        Badges(long userId, ArrayList<Integer> list) {
            this.userId = userId;
            this.list = list;
        }

        @Override
        public void draw(Canvas canvas) {
            int size = getBounds().height();
            float step = list.size() > 1 ? (getBounds().width() - size) / (float) (list.size() - 1) : 0;
            for (int i = 0; i < list.size(); i++) {
                Icon icon = new Icon(list.get(i));
                int left = getBounds().left + Math.round(step * i);
                icon.setBounds(left, getBounds().top, left + size, getBounds().bottom);
                icon.draw(canvas);
            }
        }

        /** SimpleTextView.onTouchEvent'dan chaqiriladi. */
        public boolean touch(View view, MotionEvent e) {
            int pad = AndroidUtilities.dp(10);
            boolean inside = e.getX() >= getBounds().left - pad && e.getX() <= getBounds().right + pad
                    && e.getY() >= getBounds().top - pad && e.getY() <= getBounds().bottom + pad;
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                pressed = inside;
                downX = e.getX();
                downY = e.getY();
                return pressed;
            }
            if (!pressed) return false;
            if (e.getAction() == MotionEvent.ACTION_MOVE
                    && (Math.abs(e.getX() - downX) > AndroidUtilities.touchSlop || Math.abs(e.getY() - downY) > AndroidUtilities.touchSlop)) {
                pressed = false;
            } else if (e.getAction() == MotionEvent.ACTION_UP) {
                pressed = false;
                showInfo(view.getContext(), userId, list);
            } else if (e.getAction() == MotionEvent.ACTION_CANCEL) {
                pressed = false;
            }
            return true;
        }

        @Override
        public int getIntrinsicWidth() {
            return AndroidUtilities.dp(20 * list.size() + 3 * (list.size() - 1));
        }

        @Override
        public int getIntrinsicHeight() {
            return AndroidUtilities.dp(20);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Bitta belgi: gradientli shakl va oq tasvir (24x24 katakda chiziladi). */
    public static class Icon extends Drawable {
        private final int kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        public Icon(int kind) {
            this.kind = kind;
        }

        private static int[] colors(int kind) {
            switch (kind) {
                case FOUNDER: return new int[]{0xff232526, 0xff6a11cb};
                case VERIFIED: return new int[]{0xff9b4dff, 0xff6a1fe0};
                case 0: return new int[]{0xff9b4dff, 0xff6a1fe0};
                case 8: return new int[]{0xfff7971e, 0xffffc400};
                case 1: return new int[]{0xffc98a00, 0xffffb300};
                case 2: return new int[]{0xff00b4db, 0xff3a7bd5};
                case 3: return new int[]{0xff8e2de2, 0xff4a00e0};
                case 4: return new int[]{0xffff416c, 0xffff4b2b};
                case 5: return new int[]{0xfff12711, 0xfff5af19};
                case 6: return new int[]{0xff141e30, 0xff4b6cb7};
                default: return new int[]{0xff11998e, 0xff38ef7d};
            }
        }

        private void polygon(float... points) {
            path.rewind();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
            path.close();
        }

        private void seal() {
            path.rewind();
            for (int k = 0; k <= 10; k++) {
                double angle = Math.PI * k / 5 - Math.PI / 2, middle = angle - Math.PI / 10;
                float x = 12 + 10.2f * (float) Math.cos(angle), y = 12 + 10.2f * (float) Math.sin(angle);
                if (k == 0) path.moveTo(x, y);
                else path.quadTo(12 + 13.4f * (float) Math.cos(middle), 12 + 13.4f * (float) Math.sin(middle), x, y);
            }
            path.close();
        }

        @Override
        public void draw(Canvas canvas) {
            canvas.save();
            canvas.translate(getBounds().left, getBounds().top);
            canvas.scale(getBounds().width() / 24f, getBounds().height() / 24f);
            int[] c = colors(kind);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, 0, 24, 24, c[0], c[1], Shader.TileMode.CLAMP));
            if (kind == VERIFIED || kind == 0) { // tishli muhr; rangi Telegramning rasmiy belgisidan ataylab farqli
                seal();
                canvas.drawPath(path, paint);
            } else {
                canvas.drawCircle(12, 12, 11.5f, paint);
            }
            paint.setShader(null);
            paint.setColor(0xffffffff);
            switch (kind) {
                case FOUNDER:
                    stroke(canvas, 9, 8, 5, 12, 9, 16);
                    stroke(canvas, 15, 8, 19, 12, 15, 16);
                    break;
                case VERIFIED:
                case 0:
                    stroke(canvas, 7, 12.5f, 10.5f, 16, 17, 8.5f);
                    break;
                case 8:
                    path.rewind();
                    for (int k = 0; k < 10; k++) {
                        double angle = Math.PI * k / 5 - Math.PI / 2;
                        float r = k % 2 == 0 ? 7.5f : 3.4f;
                        float x = 12 + r * (float) Math.cos(angle), y = 12.4f + r * (float) Math.sin(angle);
                        if (k == 0) path.moveTo(x, y);
                        else path.lineTo(x, y);
                    }
                    path.close();
                    canvas.drawPath(path, paint);
                    break;
                case 1:
                    polygon(5.5f, 17, 5, 7.5f, 9, 11, 12, 6, 15, 11, 19, 7.5f, 18.5f, 17);
                    canvas.drawPath(path, paint);
                    break;
                case 2:
                    polygon(8, 6.5f, 16, 6.5f, 19.5f, 10.5f, 12, 18.5f, 4.5f, 10.5f);
                    canvas.drawPath(path, paint);
                    break;
                case 3:
                    polygon(13.5f, 4, 6.5f, 13.5f, 11, 13.5f, 9.5f, 20, 17.5f, 10, 12.8f, 10);
                    canvas.drawPath(path, paint);
                    break;
                case 4:
                    path.rewind();
                    path.moveTo(12, 18.5f);
                    path.cubicTo(2.5f, 12, 7, 4, 12, 9);
                    path.cubicTo(17, 4, 21.5f, 12, 12, 18.5f);
                    canvas.drawPath(path, paint);
                    break;
                case 5:
                    path.rewind();
                    path.moveTo(12, 4);
                    path.cubicTo(13, 8, 18, 9.5f, 17.5f, 14);
                    path.cubicTo(17, 21, 7, 21, 6.5f, 14);
                    path.cubicTo(6.5f, 11, 8, 10, 9, 8.5f);
                    path.cubicTo(9.5f, 11, 10.5f, 11.5f, 11, 11.5f);
                    path.cubicTo(12.5f, 9, 11, 7, 12, 4);
                    canvas.drawPath(path, paint);
                    break;
                case 6:
                    path.rewind();
                    path.moveTo(14.5f, 5);
                    path.cubicTo(3, 5, 3, 19.5f, 14.5f, 19);
                    path.cubicTo(8, 15.5f, 8, 8.5f, 14.5f, 5);
                    canvas.drawPath(path, paint);
                    break;
                default:
                    polygon(12, 4, 14, 10, 20, 12, 14, 14, 12, 20, 10, 14, 4, 12, 10, 10);
                    canvas.drawPath(path, paint);
            }
            canvas.restore();
        }

        private void stroke(Canvas canvas, float x1, float y1, float x2, float y2, float x3, float y3) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.3f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            path.rewind();
            path.moveTo(x1, y1);
            path.lineTo(x2, y2);
            path.lineTo(x3, y3);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        @Override
        public int getIntrinsicWidth() {
            return AndroidUtilities.dp(24);
        }

        @Override
        public int getIntrinsicHeight() {
            return AndroidUtilities.dp(24);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static String title(int kind) {
        return kind == FOUNDER ? "Picogram asoschisi" : kind == VERIFIED ? "Tasdiqlangan hisob" : "Picogram Premium · " + STYLES[kind];
    }

    private static String about(int kind) {
        if (kind == FOUNDER) return "Bu hisob Picogram ilovasi egasiga tegishli.";
        if (kind == VERIFIED) return "Bu hisob Picogram ma'muriyati tomonidan tasdiqlangan. Bu Telegramning rasmiy tasdiqlash belgisi emas.";
        return "Foydalanuvchi Picogram Premium obunachisi: maxsus ranglar, jonli fon, effektlar, avatar halqasi va belgidan foydalanadi. Bu Telegram Premium emas va Telegramning rasmiy tasdiqlash belgisi emas.";
    }

    private static TextView text(Context context, String value, int size, int colorKey) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(Theme.getColor(colorKey));
        return view;
    }

    private static void showInfo(Context context, long userId, ArrayList<Integer> list) {
        BottomSheet sheet = new BottomSheet(context, false);
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(8), AndroidUtilities.dp(24), AndroidUtilities.dp(16));
        for (int kind : list) {
            ImageView icon = new ImageView(context);
            icon.setImageDrawable(new Icon(kind));
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            page.addView(icon, LayoutHelper.createLinear(72, 72, Gravity.CENTER_HORIZONTAL, 0, 16, 0, 0));
            TextView title = text(context, title(kind), 20, Theme.key_dialogTextBlack);
            title.setTypeface(AndroidUtilities.bold());
            page.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));
            page.addView(text(context, about(kind), 14, Theme.key_dialogTextGray3), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
        }
        long me = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        boolean offer = userId != me && !PicogramPremium.isActive(me);
        TextView button = text(context, offer ? "Men ham Premium olaman" : "Tushunarli", 15, Theme.key_featuredStickers_buttonText);
        button.setTypeface(AndroidUtilities.bold());
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xff2f61eb, 0xff8e2de2});
        back.setCornerRadius(AndroidUtilities.dp(12));
        button.setBackground(back);
        button.setTextColor(0xffffffff);
        button.setOnClickListener(v -> {
            sheet.dismiss();
            BaseFragment fragment = LaunchActivity.getSafeLastFragment();
            if (offer && fragment != null) fragment.presentFragment(new PicogramPremiumActivity());
        });
        page.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 20, 0, 0));
        ScrollView scroll = new ScrollView(context);
        scroll.addView(page);
        sheet.setCustomView(scroll);
        sheet.setBackgroundColor(Theme.getColor(Theme.key_dialogBackground));
        sheet.show();
    }
}
