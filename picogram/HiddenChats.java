package org.telegram.messenger;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.collection.LongSparseArray;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Picogram: PIN bilan himoyalangan yashirin chatlar (faqat shu qurilmada). */
public class HiddenChats {

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_hidden", Context.MODE_PRIVATE);
    }

    private static String key(int account) {
        return "ids_" + UserConfig.getInstance(account).getClientUserId();
    }

    private static Set<String> ids(int account) {
        return new HashSet<>(prefs().getStringSet(key(account), new HashSet<>()));
    }

    /** Xotiradagi kesh: har safar qayta o'qib, matnga aylantirmaslik uchun. */
    private static final ConcurrentHashMap<String, Set<Long>> cache = new ConcurrentHashMap<>();

    private static Set<Long> hidden(int account) {
        String key = key(account);
        Set<Long> result = cache.get(key);
        if (result == null) {
            result = new HashSet<>();
            for (String id : prefs().getStringSet(key, new HashSet<>())) result.add(Long.parseLong(id));
            cache.put(key, result);
        }
        return result;
    }

    public static boolean isHidden(int account, long dialogId) {
        return hidden(account).contains(dialogId);
    }

    private static void set(int account, long dialogId, boolean hidden) {
        Set<String> s = ids(account);
        if (hidden) s.add(Long.toString(dialogId)); else s.remove(Long.toString(dialogId));
        prefs().edit().putStringSet(key(account), s).commit();
        cache.remove(key(account));
        MessagesController controller = MessagesController.getInstance(account);
        controller.sortDialogs(null);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload);
    }

    public static void filterDialogs(int account, ArrayList<TLRPC.Dialog> list) {
        if (list == null || list.isEmpty()) return;
        Set<Long> s = hidden(account);
        if (!s.isEmpty()) list.removeIf(d -> s.contains(d.id));
    }

    public static ArrayList<MessageObject> filterMessages(int account, ArrayList<MessageObject> list) {
        if (list == null || hidden(account).isEmpty()) return list;
        ArrayList<MessageObject> result = new ArrayList<>(list);
        result.removeIf(m -> isHidden(account, m.getDialogId()));
        return result;
    }

    public static void filterUnread(int account, LongSparseArray<Integer> dialogs, ArrayList<TLRPC.Message> messages, ArrayList<MessageObject> push) {
        Set<Long> s = hidden(account);
        if (s.isEmpty()) return;
        for (long id : s) {
            if (dialogs != null) dialogs.remove(id);
        }
        if (messages != null) messages.removeIf(m -> isHidden(account, MessageObject.getDialogId(m)));
        if (push != null) push.removeIf(m -> isHidden(account, m.getDialogId()));
    }

    public static void filterSearch(int account, ArrayList<Object> result, ArrayList<CharSequence> names) {
        if (result == null) return;
        for (int i = result.size() - 1; i >= 0; i--) {
            Object o = result.get(i);
            long id = 0;
            if (o instanceof TLRPC.User) id = ((TLRPC.User) o).id;
            else if (o instanceof TLRPC.Chat) id = -((TLRPC.Chat) o).id;
            else if (o instanceof TLRPC.EncryptedChat) id = DialogObject.makeEncryptedDialogId(((TLRPC.EncryptedChat) o).id);
            if (id != 0 && isHidden(account, id)) {
                result.remove(i);
                if (names != null && i < names.size()) names.remove(i);
            }
        }
    }

    private static String hash(String pin) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(("picogram:" + pin).getBytes("UTF-8"));
            return android.util.Base64.encodeToString(d, android.util.Base64.NO_WRAP);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void askPin(BaseFragment fragment, Runnable onSuccess) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        String saved = prefs().getString("pin", null);
        EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        input.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(12), AndroidUtilities.dp(24), AndroidUtilities.dp(12));
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle(saved == null ? "Yangi PIN yarating (kamida 4 raqam)" : "PIN kodni kiriting");
        b.setView(input);
        b.setPositiveButton("OK", (dialog, which) -> {
            String pin = input.getText().toString();
            if (saved == null && pin.length() >= 4) {
                prefs().edit().putString("pin", hash(pin)).apply();
                onSuccess.run();
            } else if (saved != null && saved.equals(hash(pin))) {
                onSuccess.run();
            } else {
                Toast.makeText(activity, "PIN noto'g'ri", Toast.LENGTH_SHORT).show();
            }
        });
        b.setNegativeButton("Bekor qilish", null);
        fragment.showDialog(b.create());
    }

    public static boolean canUseFingerprint() {
        return BiometricManager.from(ApplicationLoader.applicationContext).canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
    }

    static void withPin(BaseFragment fragment, Runnable onSuccess) {
        askPin(fragment, onSuccess);
    }

    public static void open(BaseFragment fragment) {
        Runnable show = () -> showList(fragment);
        Activity activity = fragment.getParentActivity();
        if (!(activity instanceof FragmentActivity) || prefs().getString("pin", null) == null
                || !PicogramTools.fingerprintEnabled() || !canUseFingerprint()) {
            askPin(fragment, show);
            return;
        }
        BiometricPrompt prompt = new BiometricPrompt((FragmentActivity) activity, ContextCompat.getMainExecutor(activity), new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                show.run();
            }

            @Override
            public void onAuthenticationError(int code, CharSequence message) {
                if (code == BiometricPrompt.ERROR_NEGATIVE_BUTTON || code == BiometricPrompt.ERROR_LOCKOUT
                        || code == BiometricPrompt.ERROR_LOCKOUT_PERMANENT) {
                    askPin(fragment, show);
                }
            }
        });
        prompt.authenticate(new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Yashirin chatlar")
                .setNegativeButtonText("PIN kiritish")
                .build());
    }

    private static String title(int account, long id) {
        MessagesController c = MessagesController.getInstance(account);
        if (DialogObject.isEncryptedDialog(id)) {
            TLRPC.EncryptedChat e = c.getEncryptedChat(DialogObject.getEncryptedChatId(id));
            TLRPC.User u = e == null ? null : c.getUser(e.user_id);
            return u == null ? "Maxfiy chat" : "Maxfiy: " + UserObject.getUserName(u);
        }
        if (id > 0) {
            TLRPC.User u = c.getUser(id);
            return u == null ? "Chat " + id : UserObject.getUserName(u);
        }
        TLRPC.Chat chat = c.getChat(-id);
        return chat == null ? "Guruh " + id : chat.title;
    }

    private static void showList(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) return;
        int account = fragment.getCurrentAccount();
        ArrayList<Long> list = new ArrayList<>();
        for (String s : ids(account)) list.add(Long.parseLong(s));
        CharSequence[] names = new CharSequence[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = title(account, list.get(i));
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle("Yashirin chatlar");
        if (names.length == 0) {
            b.setMessage("Hozircha bo'sh. Chat qo'shish uchun + ni bosing.");
        } else {
            b.setItems(names, (dialog, which) -> actions(fragment, list.get(which), names[which]));
        }
        b.setPositiveButton("+", (dialog, which) -> showPicker(fragment));
        b.setNegativeButton("Yopish", null);
        b.setNeutralButton("PINni o'zgartirish", (dialog, which) -> changePin(fragment));
        fragment.showDialog(b.create());
    }

    private static EditText pinField(Activity activity, String hint) {
        EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        input.setHint(hint);
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        input.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        input.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(12), AndroidUtilities.dp(24), AndroidUtilities.dp(12));
        return input;
    }

    private static void changePin(BaseFragment fragment) {
        AndroidUtilities.runOnUIThread(() -> {
            Activity activity = fragment.getParentActivity();
            if (activity == null) return;
            EditText first = pinField(activity, "Yangi PIN (kamida 4 raqam)");
            EditText second = pinField(activity, "Yangi PINni takrorlang");
            LinearLayout layout = new LinearLayout(activity);
            layout.setOrientation(LinearLayout.VERTICAL);
            layout.addView(first);
            layout.addView(second);
            AlertDialog.Builder b = new AlertDialog.Builder(activity);
            b.setTitle("PINni o'zgartirish");
            b.setView(layout);
            b.setPositiveButton("Saqlash", (dialog, which) -> {
                String pin = first.getText().toString();
                String message;
                if (pin.length() < 4) {
                    message = "PIN kamida 4 raqam bo'lsin";
                } else if (!pin.equals(second.getText().toString())) {
                    message = "PINlar mos kelmadi";
                } else {
                    prefs().edit().putString("pin", hash(pin)).apply();
                    message = "PIN o'zgartirildi";
                }
                Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
            });
            b.setNegativeButton("Bekor qilish", null);
            fragment.showDialog(b.create());
        }, 200);
    }

    private static void showPicker(BaseFragment fragment) {
        AndroidUtilities.runOnUIThread(() -> {
            Activity activity = fragment.getParentActivity();
            if (activity == null) return;
            int account = fragment.getCurrentAccount();
            ArrayList<Long> list = new ArrayList<>();
            ArrayList<CharSequence> names = new ArrayList<>();
            for (TLRPC.Dialog d : MessagesController.getInstance(account).getAllDialogs()) {
                if (!(d instanceof TLRPC.TL_dialog) || isHidden(account, d.id)) continue;
                list.add(d.id);
                names.add(title(account, d.id));
            }
            AlertDialog.Builder b = new AlertDialog.Builder(activity);
            b.setTitle("Yashirish uchun tanlang");
            b.setItems(names.toArray(new CharSequence[0]), (dialog, which) -> {
                set(account, list.get(which), true);
                AndroidUtilities.runOnUIThread(() -> showList(fragment), 200);
            });
            b.setNegativeButton("Bekor qilish", null);
            fragment.showDialog(b.create());
        }, 200);
    }

    private static void actions(BaseFragment fragment, long id, CharSequence name) {
        AndroidUtilities.runOnUIThread(() -> {
            Activity activity = fragment.getParentActivity();
            if (activity == null) return;
            AlertDialog.Builder b = new AlertDialog.Builder(activity);
            b.setTitle(name);
            b.setItems(new CharSequence[]{"Ochish", "Yashirinlikdan chiqarish"}, (dialog, which) -> {
                if (which == 1) {
                    set(fragment.getCurrentAccount(), id, false);
                    return;
                }
                Bundle args = new Bundle();
                if (DialogObject.isEncryptedDialog(id)) args.putInt("enc_id", DialogObject.getEncryptedChatId(id));
                else if (id > 0) args.putLong("user_id", id);
                else args.putLong("chat_id", -id);
                fragment.presentFragment(new ChatActivity(args));
            });
            fragment.showDialog(b.create());
        }, 200);
    }
}
