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
