package org.picogram.messenger;

import android.content.Intent;
import android.provider.CalendarContract;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.LaunchActivity;

import java.util.Calendar;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Xabardan eslatma va yuborishdan oldin tasdiqlash. */
public class PicogramExtras {

    private static final int BIG_GROUP = 200;
    private static final long BIG_FILE = 50L * 1024 * 1024;
    private static final Set<Object> confirmed = Collections.newSetFromMap(new WeakHashMap<>());

    /** Telefon taqvimida eslatma ochadi: ruxsat ham, fon xizmati ham kerak emas. */
    public static void remind(BaseFragment fragment, MessageObject message) {
        if (fragment == null || message == null || fragment.getParentActivity() == null) return;
        CharSequence value = message.messageOwner.message;
        String text = value == null || value.length() == 0 ? "Picogram xabari" : value.toString();
        new AlertDialog.Builder(fragment.getParentActivity())
                .setTitle("Qachon eslatilsin?")
                .setItems(new CharSequence[]{"1 soatdan keyin", "3 soatdan keyin", "Ertaga soat 9:00"}, (dialog, which) -> {
                    Calendar time = Calendar.getInstance();
                    if (which == 2) {
                        time.add(Calendar.DAY_OF_YEAR, 1);
                        time.set(Calendar.HOUR_OF_DAY, 9);
                        time.set(Calendar.MINUTE, 0);
                    } else {
                        time.add(Calendar.HOUR_OF_DAY, which == 0 ? 1 : 3);
                    }
                    Intent intent = new Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                            .putExtra(CalendarContract.Events.TITLE, text.length() > 80 ? text.substring(0, 80) + "…" : text)
                            .putExtra(CalendarContract.Events.DESCRIPTION, text)
                            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, time.getTimeInMillis())
                            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, time.getTimeInMillis() + 15 * 60 * 1000);
                    try {
                        fragment.getParentActivity().startActivity(intent);
                    } catch (Exception e) {
                        FileLog.e(e);
                        Toast.makeText(ApplicationLoader.applicationContext, "Taqvim ilovasi topilmadi", Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    /** true: hozircha yuborilmaydi, avval tasdiq so'raladi. */
    public static boolean hold(int account, SendMessagesHelper.SendMessageParams params) {
        if (params == null || params.retryMessageObject != null || confirmed.remove(params)) return false;
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) return false;
        boolean bigFile = params.document != null && params.document.size >= BIG_FILE;
        TLRPC.Chat chat = params.peer < 0 ? MessagesController.getInstance(account).getChat(-params.peer) : null;
        boolean bigGroup = chat != null && chat.participants_count >= BIG_GROUP
                && (params.document != null || params.photo != null
                || params.message != null && !params.message.startsWith("/"));
        if (!bigFile && !bigGroup) return false;
        BaseFragment fragment = LaunchActivity.getSafeLastFragment();
        if (fragment == null || fragment.getParentActivity() == null) return false;
        String question = bigGroup
                ? "\"" + chat.title + "\" guruhida " + chat.participants_count + " a'zo bor. Yuborilsinmi?"
                : "Fayl hajmi " + AndroidUtilities.formatFileSize(params.document.size) + ". Yuborilsinmi?";
        boolean[] send = {false};
        new AlertDialog.Builder(fragment.getParentActivity())
                .setTitle("Tasdiqlang")
                .setMessage(question)
                .setPositiveButton("Yuborish", (dialog, which) -> {
                    send[0] = true;
                    confirmed.add(params);
                    SendMessagesHelper.getInstance(account).sendMessage(params);
                })
                .setNegativeButton("Bekor qilish", null)
                .setOnDismissListener(dialog -> {
                    // matn yo'qolmasin
                    if (!send[0] && params.message != null && !params.message.isEmpty()) {
                        AndroidUtilities.addToClipboard(params.message);
                        Toast.makeText(ApplicationLoader.applicationContext, "Yuborilmadi. Matn nusxalab qo'yildi", Toast.LENGTH_LONG).show();
                    }
                })
                .show();
        return true;
    }
}
