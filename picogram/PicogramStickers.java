package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

/** Picogram stiker to'plamini har bir akkauntga bir marta o'zi o'rnatadi. */
public class PicogramStickers {
    private static final String SET = "picogram50v3_by_";
    private static final java.util.HashSet<Integer> tried = new java.util.HashSet<>();

    public static void install(int account) {
        long user = UserConfig.getInstance(account).getClientUserId();
        SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences("picogram_stickers", Context.MODE_PRIVATE);
        String url = PicogramPremium.storeUrl();
        // o'chirib tashlagan odamga qayta o'rnatilmaydi
        if (user == 0 || prefs.getBoolean("set_" + user, false) || !url.startsWith("https://") || !tried.add(account)) return;
        Utilities.globalQueue.postRunnable(() -> {
            try (java.io.InputStream in = new java.net.URL(url + "api/bot").openStream();
                 java.util.Scanner scanner = new java.util.Scanner(in, "UTF-8").useDelimiter("\\A")) {
                TLRPC.TL_inputStickerSetShortName set = new TLRPC.TL_inputStickerSetShortName();
                set.short_name = SET + new JSONObject(scanner.next()).getString("username");
                TLRPC.TL_messages_installStickerSet req = new TLRPC.TL_messages_installStickerSet();
                req.stickerset = set;
                ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                    if (error != null) return; // keyingi ishga tushirishda yana urinadi
                    prefs.edit().putBoolean("set_" + user, true).apply();
                    MediaDataController.getInstance(account).loadStickers(MediaDataController.TYPE_IMAGE, false, true);
                }));
            } catch (Exception e) {
                FileLog.e(e);
            }
        });
    }
}
