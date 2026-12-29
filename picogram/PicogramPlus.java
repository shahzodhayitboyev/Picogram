package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.EditText;
import android.widget.Toast;

import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;

/** Picogram Premium'ning kundalik funksiyalari. */
public class PicogramPlus {

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_plus", Context.MODE_PRIVATE);
    }

    private static final java.util.WeakHashMap<android.view.View, Boolean> panels = new java.util.WeakHashMap<>();

    /** Yozish maydonining o'ng chetidagi kichik tugmalar: tayyor javoblar va mikrofon. */
    public static void panelButtons(org.telegram.ui.Components.ChatActivityEnterView enter, Runnable replies, Runnable mic, Runnable language) {
        if (enter == null || panels.put(enter, true) != null) return;
        int size = AndroidUtilities.dp(34);
        android.widget.ImageView[] buttons = {
                button(enter.getContext(), R.drawable.msg_edit, "Tayyor javoblar", replies),
                button(enter.getContext(), R.drawable.input_mic, "Gapirib yozish", mic)};
        buttons[1].setOnLongClickListener(v -> {
            language.run();
            return true;
        });
        enter.getViewTreeObserver().addOnPreDrawListener(() -> {
            android.widget.EditText field = enter.getEditField();
            if (field == null || !(field.getParent() instanceof android.widget.FrameLayout)) return true;
            android.widget.FrameLayout parent = (android.widget.FrameLayout) field.getParent();
            if (field.getPaddingRight() < size * 2) {
                field.setPadding(field.getPaddingLeft(), field.getPaddingTop(), size * 2, field.getPaddingBottom());
            }
            for (int i = 0; i < buttons.length; i++) {
                android.widget.ImageView button = buttons[i];
                if (button.getParent() != parent) {
                    if (button.getParent() != null) ((android.view.ViewGroup) button.getParent()).removeView(button);
                    parent.addView(button, new android.widget.FrameLayout.LayoutParams(size, size));
                }
                button.setX(field.getX() + field.getWidth() - size * (buttons.length - i));
                button.setY(field.getY() + field.getHeight() - size - AndroidUtilities.dp(5));
                button.setAlpha(field.getAlpha());
                button.setVisibility(field.getVisibility());
            }
            return true;
        });
    }

    private static android.widget.ImageView button(Context context, int icon, String description, Runnable click) {
        android.widget.ImageView button = new android.widget.ImageView(context);
        button.setImageResource(icon);
        button.setColorFilter(org.telegram.ui.ActionBar.Theme.getColor(org.telegram.ui.ActionBar.Theme.key_chat_messagePanelIcons));
        button.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        int pad = AndroidUtilities.dp(7);
        button.setPadding(pad, pad, pad, pad);
        button.setContentDescription(description);
        button.setOnClickListener(v -> click.run());
        return button;
    }

    public static boolean premium() {
        return PicogramPremium.isActive(UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId());
    }

    public static boolean on(String key) {
        return prefs().getBoolean(key, false);
    }

    public static void put(String key, boolean value) {
        prefs().edit().putBoolean(key, value).apply();
    }

    /** Xabar vaqti: yoqilgan bo'lsa soniyalari bilan. */
    public static String time(long millis) {
        LocaleController locale = LocaleController.getInstance();
        return on("seconds") && premium()
                ? locale.getFormatterDayWithSeconds().format(millis)
                : locale.getFormatterDay().format(millis);
    }

    private static ArrayList<String> replies() {
        ArrayList<String> list = new ArrayList<>();
        int count = prefs().getInt("count", -1);
        if (count < 0) {
            list.add("Assalomu alaykum!");
            list.add("Hozir bandman, keyinroq yozaman.");
            list.add("Rahmat!");
        }
        for (int i = 0; i < count; i++) list.add(prefs().getString("reply" + i, ""));
        return list;
    }

    private static void save(ArrayList<String> list) {
        SharedPreferences.Editor editor = prefs().edit().putInt("count", list.size());
        for (int i = 0; i < list.size(); i++) editor.putString("reply" + i, list.get(i));
        editor.apply();
    }

    /** Tanlangan matn yozish maydoniga qo'yiladi (o'zi yuborilmaydi). */
    public static void showReplies(BaseFragment fragment, Utilities.Callback<String> pick) {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        ArrayList<String> list = replies();
        ArrayList<CharSequence> items = new ArrayList<>(list);
        items.add("➕  Yangi qo'shish");
        if (!list.isEmpty()) items.add("🗑  O'chirish");
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Tayyor javoblar");
        builder.setItems(items.toArray(new CharSequence[0]), (dialog, which) -> {
            if (which < list.size()) pick.run(list.get(which));
            else if (which == list.size()) AndroidUtilities.runOnUIThread(() -> add(fragment), 200);
            else AndroidUtilities.runOnUIThread(() -> remove(fragment), 200);
        });
        fragment.showDialog(builder.create());
    }

    private static void add(BaseFragment fragment) {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        EditText input = new EditText(context);
        input.setHint("Javob matni");
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        input.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Yangi tayyor javob");
        builder.setView(input);
        builder.setPositiveButton("Saqlash", (dialog, which) -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty()) return;
            ArrayList<String> list = replies();
            list.add(text);
            save(list);
            Toast.makeText(context, "Saqlandi", Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Bekor qilish", null);
        fragment.showDialog(builder.create());
    }

    private static void remove(BaseFragment fragment) {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        ArrayList<String> list = replies();
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Qaysi biri o'chirilsin?");
        builder.setItems(list.toArray(new CharSequence[0]), (dialog, which) -> {
            list.remove(which);
            save(list);
        });
        fragment.showDialog(builder.create());
    }
}
