package org.telegram.messenger;

import android.graphics.Paint;
import android.text.TextPaint;

/** Tanlangan shriftni o'zi qo'yadigan TextPaint. */
public class FontPaint extends TextPaint {

    public FontPaint() {
        super();
        setTypeface(PicogramFonts.regular());
    }

    public FontPaint(int flags) {
        super(flags);
        setTypeface(PicogramFonts.regular());
    }

    public FontPaint(Paint paint) {
        super(paint);
        if (getTypeface() == null) setTypeface(PicogramFonts.regular());
    }
}
