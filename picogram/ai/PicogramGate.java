package org.picogram.messenger;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.PicogramPremium;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.PicogramPremiumActivity;

import java.util.ArrayList;
import java.util.Locale;

/** Premium tekshiruvi va Telegram so'rovlarini Google'ga yo'naltirish. */
public class PicogramGate {

    public static boolean premium(int account) {
        return PicogramPremium.isActive(UserConfig.getInstance(account).getClientUserId());
    }

    public static boolean premium() {
        return premium(UserConfig.selectedAccount);
    }

    /** Matn tarjimasi hamma uchun bepul. */
    public static boolean translation() {
        return true;
    }

    public static void openPremium() {
        AndroidUtilities.runOnUIThread(() -> {
            BaseFragment fragment = LaunchActivity.getSafeLastFragment();
            if (fragment != null && !(fragment instanceof PicogramPremiumActivity)) {
                fragment.presentFragment(new PicogramPremiumActivity());
            }
        });
    }

    /** ConnectionsManager'dan chaqiriladi. true: so'rov Telegram serveriga yuborilmaydi. */
    public static boolean intercept(int account, TLObject request, RequestDelegate done) {
        if (done == null) return false;
        if (request instanceof @TranslateText@) {
            translate(account, (@TranslateText@) request, done);
            return true;
        }
        if (request instanceof @TranscribeAudio@) {
            transcribe(account, (@TranscribeAudio@) request, done);
            return true;
        }
        return false;
    }

    private static void translate(int account, @TranslateText@ req, RequestDelegate done) {
        final String lang = req.to_lang;
        if (req.text != null && !req.text.isEmpty()) {
            ArrayList<String> texts = new ArrayList<>();
            for (@TextWithEntities@ t : req.text) texts.add(t.text);
            translateAll(texts, lang, done);
            return;
        }
        final long dialogId = dialogId(account, req.peer);
        final ArrayList<Integer> ids = new ArrayList<>(req.id);
        MessagesStorage.getInstance(account).getStorageQueue().postRunnable(() -> {
            ArrayList<String> texts = new ArrayList<>();
            for (int id : ids) {
                TLRPC.Message m = load(account, dialogId, id);
                if (m == null) {
                    fail(done, "MSG_ID_INVALID");
                    return;
                }
                texts.add(m.message == null ? "" : m.message);
            }
            translateAll(texts, lang, done);
        });
    }

    private static void translateAll(ArrayList<String> texts, String lang, RequestDelegate done) {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                @TranslateResult@ result = new @TranslateResult@();
                for (String text : texts) {
                    @TextWithEntities@ t = new @TextWithEntities@();
                    t.text = OfflineTranslator.translate(text, lang);
                    result.result.add(t);
                }
                Utilities.stageQueue.postRunnable(() -> done.run(result, null));
            } catch (Exception e) {
                FileLog.e(e);
                fail(done, "TRANSLATE_REQ_FAILED");
            }
        });
    }

    private static void transcribe(int account, @TranscribeAudio@ req, RequestDelegate done) {
        final long dialogId = dialogId(account, req.peer);
        final int id = req.msg_id;
        MessagesStorage.getInstance(account).getStorageQueue().postRunnable(() -> {
            TLRPC.Message message = load(account, dialogId, id);
            if (message == null) {
                fail(done, "MSG_ID_INVALID");
                return;
            }
            GoogleVoiceTranscriber.transcribe(account, message, (text, error) -> {
                if (error != null) {
                    android.widget.Toast.makeText(org.telegram.messenger.ApplicationLoader.applicationContext, error, android.widget.Toast.LENGTH_LONG).show();
                    fail(done, "TRANSCRIPTION_FAILED");
                    return;
                }
                @TranscribedAudio@ result = new @TranscribedAudio@();
                result.transcription_id = Utilities.random.nextLong();
                result.text = text;
                result.pending = false;
                Utilities.stageQueue.postRunnable(() -> done.run(result, null));
            });
        });
    }

    private static long dialogId(int account, TLRPC.InputPeer peer) {
        if (peer == null) return 0;
        if (peer.user_id != 0) return peer.user_id;
        if (peer.chat_id != 0) return -peer.chat_id;
        if (peer.channel_id != 0) return -peer.channel_id;
        return UserConfig.getInstance(account).getClientUserId();
    }

    /** Faqat storage oqimida. */
    private static TLRPC.Message load(int account, long dialogId, int id) {
        SQLiteCursor cursor = null;
        try {
            cursor = MessagesStorage.getInstance(account).getDatabase().queryFinalized(
                    String.format(Locale.US, "SELECT data FROM messages_v2 WHERE uid = %d AND mid = %d", dialogId, id));
            if (!cursor.next()) return null;
            NativeByteBuffer data = cursor.byteBufferValue(0);
            if (data == null) return null;
            TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
            if (message != null) message.readAttachPath(data, UserConfig.getInstance(account).getClientUserId());
            data.reuse();
            return message;
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        } finally {
            if (cursor != null) cursor.dispose();
        }
    }

    private static void fail(RequestDelegate done, String text) {
        TLRPC.TL_error error = new TLRPC.TL_error();
        error.code = 400;
        error.text = text;
        Utilities.stageQueue.postRunnable(() -> done.run(null, error));
    }
}
