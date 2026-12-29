package org.telegram.messenger;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;

/** Ilova shrifti: 0 standart, 1 Plus Jakarta Sans, 2 Be Vietnam Pro. */
public class PicogramFonts {

    public static final String[] NAMES = {"Standart", "Plus Jakarta Sans", "Be Vietnam Pro"};
    private static int selected = -1;

    public static int selected() {
        if (selected < 0) {
            Context context = ApplicationLoader.applicationContext;
            if (context == null) return 0;
            selected = context.getSharedPreferences("picogram_font", Context.MODE_PRIVATE).getInt("font", 0);
        }
        return selected;
    }

    public static void save(int value) {
        ApplicationLoader.applicationContext.getSharedPreferences("picogram_font", Context.MODE_PRIVATE)
                .edit().putInt("font", value).commit();
    }

    private static String prefix() {
        return selected() == 2 ? "fonts/pg_v_" : "fonts/pg_j_";
    }

    public static Typeface regular() {
        return selected() == 0 ? null : AndroidUtilities.getTypeface(prefix() + "regular.ttf");
    }

    /** Telegramning qalin va yotiq shriftlarini tanlangan shriftga almashtiradi. */
    public static String map(String path) {
        if (selected() == 0 || path == null) return path;
        switch (path) {
            case "fonts/rmedium.ttf": return prefix() + "semibold.ttf";
            case "fonts/rmediumitalic.ttf": return prefix() + "semibolditalic.ttf";
            case "fonts/rextrabold.ttf": return prefix() + "extrabold.ttf";
            case "fonts/ritalic.ttf": return prefix() + "italic.ttf";
            default: return path;
        }
    }

    public static void apply(Activity activity) {
        if (selected() == 1) activity.getTheme().applyStyle(R.style.PicogramFontJakarta, true);
        if (selected() == 2) activity.getTheme().applyStyle(R.style.PicogramFontVietnam, true);
    }
}
