package org.telegram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ReplacementSpan;
import android.widget.ImageView;

/** Emoji o'rniga haqiqiy vektor ikonkalar. */
public class PicogramIcons {

    /** Matn oldiga ikonka qo'yadi; rangi matn rangi bilan bir xil. Ikonka 3 ta belgi o'rnini egallaydi. */
    public static SpannableStringBuilder text(Context context, int res, CharSequence text) {
        SpannableStringBuilder out = new SpannableStringBuilder("*  ").append(text);
        out.setSpan(new Icon(context.getResources().getDrawable(res).mutate()), 0, 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return out;
    }

    public static ImageView view(Context context, int res, int color) {
        ImageView image = new ImageView(context);
        image.setImageResource(res);
        image.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        image.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        return image;
    }

    private static class Icon extends ReplacementSpan {
        private final Drawable icon;

        Icon(Drawable icon) {
            this.icon = icon;
        }

        @Override
        public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            if (fm != null) paint.getFontMetricsInt(fm);
            return Math.round(paint.getTextSize() * 1.15f);
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
            int size = Math.round(paint.getTextSize() * 1.15f);
            int middle = y + Math.round((paint.ascent() + paint.descent()) / 2);
            icon.setColorFilter(paint.getColor(), PorterDuff.Mode.SRC_IN);
            icon.setBounds((int) x, middle - size / 2, (int) x + size, middle + size / 2);
            icon.draw(canvas);
        }
    }
}
