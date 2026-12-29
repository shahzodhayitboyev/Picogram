package org.telegram.messenger;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.collection.LongSparseArray;

import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;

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

    public static void set(int account, long dialogId, boolean hidden) {
        Set<String> s = ids(account);
        if (hidden) s.add(Long.toString(dialogId)); else s.remove(Long.toString(dialogId));
        prefs().edit().putStringSet(key(account), s).commit();
        cache.remove(key(account));
        // yashirilganda oldin chiqqan bildirishnoma ham o'chadi
        if (hidden) NotificationsController.getInstance(account).removeNotificationsForDialog(dialogId);
        MessagesController controller = MessagesController.getInstance(account);
        controller.sortDialogs(null);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload);
    }

    public static void filterDialogs(int account, ArrayList<TLRPC.Dialog> list) {
        if (list == null || list.isEmpty()) return;
        Set<Long> s = hidden(account);
        if (!s.isEmpty()) list.removeIf(d -> s.contains(d.id));
    }

    public static boolean callsMuted() {
        return prefs().getBoolean("mute_calls", true);
    }

    public static boolean storiesMuted() {
        return prefs().getBoolean("mute_stories", true);
    }

    static void setCallsMuted(boolean value) {
        prefs().edit().putBoolean("mute_calls", value).apply();
    }

    static void setStoriesMuted(boolean value) {
        prefs().edit().putBoolean("mute_stories", value).apply();
    }

    public static boolean muteCall(int account, long userId) {
        return callsMuted() && isHidden(account, userId);
    }

    public static boolean muteStory(int account, long dialogId) {
        return storiesMuted() && isHidden(account, dialogId);
    }

    /** Xabarlar doim yashiriladi, istoriyalar esa sozlamaga qarab. */
    private static boolean blocks(int account, MessageObject m) {
        if (m.isStoryPush || m.isStoryReactionPush) return muteStory(account, m.getDialogId());
        return isHidden(account, m.getDialogId());
    }

    public static ArrayList<MessageObject> filterMessages(int account, ArrayList<MessageObject> list) {
        if (list == null || hidden(account).isEmpty()) return list;
        ArrayList<MessageObject> result = new ArrayList<>(list);
        result.removeIf(m -> blocks(account, m));
        return result;
    }

    public static void filterUnread(int account, LongSparseArray<Integer> dialogs, ArrayList<TLRPC.Message> messages, ArrayList<MessageObject> push) {
        Set<Long> s = hidden(account);
        if (s.isEmpty()) return;
        for (long id : s) {
            if (dialogs != null) dialogs.remove(id);
        }
        if (messages != null) messages.removeIf(m -> isHidden(account, MessageObject.getDialogId(m)));
        if (push != null) push.removeIf(m -> blocks(account, m));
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

    /** Ro'yxatdagi (chat, bot, kanal, xabar) yashirinlarini olib tashlaydi. */
    public static void prune(int account, ArrayList<?> list) {
        if (list == null || list.isEmpty() || hidden(account).isEmpty()) return;
        list.removeIf(o -> {
            long id = 0;
            if (o instanceof TLRPC.User) id = ((TLRPC.User) o).id;
            else if (o instanceof TLRPC.Chat) id = -((TLRPC.Chat) o).id;
            else if (o instanceof TLRPC.EncryptedChat) id = DialogObject.makeEncryptedDialogId(((TLRPC.EncryptedChat) o).id);
            else if (o instanceof MessageObject) id = ((MessageObject) o).getDialogId();
            else if (o instanceof TLRPC.Dialog) id = ((TLRPC.Dialog) o).id;
            else if (o instanceof TLRPC.TL_topPeer) id = DialogObject.getPeerDialogId(((TLRPC.TL_topPeer) o).peer);
            return id != 0 && isHidden(account, id);
        });
    }

    private static String hash(String pin) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(("picogram:" + pin).getBytes("UTF-8"));
            return android.util.Base64.encodeToString(d, android.util.Base64.NO_WRAP);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static boolean hasPin() {
        return prefs().getString("pin", null) != null;
    }

    public static boolean checkPin(String pin) {
        return hash(pin).equals(prefs().getString("pin", null));
    }

    public static void savePin(String pin) {
        prefs().edit().putString("pin", hash(pin)).apply();
    }

    public static ArrayList<Long> list(int account) {
        ArrayList<Long> list = new ArrayList<>();
        for (String s : ids(account)) list.add(Long.parseLong(s));
        return list;
    }

    public static boolean canUseFingerprint() {
        return BiometricManager.from(ApplicationLoader.applicationContext).canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
    }

    static void withPin(BaseFragment fragment, Runnable onSuccess) {
        fragment.presentFragment(new org.telegram.ui.PicogramHiddenActivity(false, onSuccess));
    }

    public static void open(BaseFragment fragment) {
        Runnable show = () -> fragment.presentFragment(new org.telegram.ui.PicogramHiddenActivity(true, null));
        Runnable askPin = () -> fragment.presentFragment(new org.telegram.ui.PicogramHiddenActivity(false, null));
        Activity activity = fragment.getParentActivity();
        if (!(activity instanceof FragmentActivity) || prefs().getString("pin", null) == null
                || !PicogramTools.fingerprintEnabled() || !canUseFingerprint()) {
            askPin.run();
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
                    askPin.run();
                }
            }
        });
        prompt.authenticate(new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Yashirin chatlar")
                .setNegativeButtonText("PIN kiritish")
                .build());
    }

    public static String title(int account, long id) {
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
}
