package org.picogram.messenger;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;

/** Modellarni bir marta yuklab olish (files/whisper). Ochiq metodlar UI oqimida chaqiriladi. */
public class WhisperModels {

    private static final String BASE_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/";
    private static final String[] FILES = {"ggml-tiny-q5_1.bin", "ggml-base-q5_1.bin", "ggml-small-q5_1.bin"};
    private static final long[] SIZES = {32152673L, 59707625L, 190085487L};
    private static final String[] HASHES = {
            "818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7",
            "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898",
            "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb"};
    private static final String[] NAMES = {
            "Tiny · 32 MB (tez, aniqligi past)",
            "Base · 60 MB (o'rtacha)",
            "Small · 190 MB (o'zbek uchun tavsiya, sekinroq)"};

    private static final DispatchQueue queue = new DispatchQueue("picogramDownload");
    private static final ArrayList<Utilities.Callback2<File, String>> waiting = new ArrayList<>();
    private static volatile boolean cancelled;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_stt", Context.MODE_PRIVATE);
    }

    private static File file(int i) {
        return new File(new File(ApplicationLoader.applicationContext.getFilesDir(), "whisper"), FILES[i]);
    }

    public static String currentName() {
        int i = prefs().getInt("model", -1);
        return i < 0 ? "tanlanmagan" : NAMES[i];
    }

    /** done(model fayli, xato). Model yo'q bo'lsa tanlash va yuklash oynasi chiqadi. */
    public static void ensure(Utilities.Callback2<File, String> done) {
        int i = prefs().getInt("model", -1);
        if (i >= 0 && file(i).length() == SIZES[i]) {
            done.run(file(i), null);
            return;
        }
        waiting.add(done);
        if (waiting.size() == 1) choose();
    }

    /** Sozlamalardan modelni almashtirish. */
    public static void change() {
        if (!waiting.isEmpty()) return;
        waiting.add((f, error) -> {
            if (error != null) android.widget.Toast.makeText(ApplicationLoader.applicationContext, error, android.widget.Toast.LENGTH_LONG).show();
        });
        choose();
    }

    private static Activity activity() {
        BaseFragment fragment = LaunchActivity.getSafeLastFragment();
        return fragment == null ? null : fragment.getParentActivity();
    }

    private static void finish(File file, String error) {
        ArrayList<Utilities.Callback2<File, String>> list = new ArrayList<>(waiting);
        waiting.clear();
        for (Utilities.Callback2<File, String> c : list) c.run(file, error);
    }

    private static void choose() {
        Activity activity = activity();
        if (activity == null) {
            finish(null, "Model yuklanmagan");
            return;
        }
        final boolean[] picked = {false};
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle("Oflayn model (bir marta yuklanadi)");
        b.setItems(NAMES, (dialog, which) -> {
            picked[0] = true;
            start(which);
        });
        AlertDialog dialog = b.create();
        dialog.setOnDismissListener(d -> AndroidUtilities.runOnUIThread(() -> {
            if (!picked[0]) finish(null, "Model tanlanmadi");
        }, 100));
        dialog.show();
    }

    private static void start(int i) {
        File target = file(i);
        if (target.length() == SIZES[i]) {
            prefs().edit().putInt("model", i).apply();
            finish(target, null);
            return;
        }
        Activity activity = activity();
        if (activity == null) {
            finish(null, "Yuklab bo'lmadi");
            return;
        }
        cancelled = false;
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(24), 0, AndroidUtilities.dp(24), 0);
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        TextView percent = new TextView(activity);
        percent.setText("0%");
        percent.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        layout.addView(bar);
        layout.addView(percent);
        AlertDialog.Builder b = new AlertDialog.Builder(activity);
        b.setTitle("Model yuklanmoqda");
        b.setView(layout);
        b.setNegativeButton("Bekor qilish", (d, w) -> cancelled = true);
        AlertDialog dialog = b.create();
        dialog.setCancelable(false);
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();

        queue.postRunnable(() -> {
            String error = null;
            try {
                download(i, target, p -> AndroidUtilities.runOnUIThread(() -> {
                    bar.setProgress(p);
                    percent.setText(p + "%");
                }));
            } catch (Exception e) {
                FileLog.e(e);
                error = cancelled ? "Yuklash bekor qilindi" : "Modelni yuklab bo'lmadi: " + e.getMessage();
            }
            final String result = error;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    dialog.dismiss();
                } catch (Exception e) {
                    FileLog.e(e);
                }
                if (result == null) prefs().edit().putInt("model", i).apply();
                finish(result == null ? target : null, result);
            });
        });
    }

    /** Uzilsa .part faylidan davom etadi; hajm va SHA-256 tekshiriladi. */
    private static void download(int i, File target, Utilities.Callback<Integer> progress) throws Exception {
        File dir = target.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("papka yaratilmadi");
        File part = new File(dir, FILES[i] + ".part");
        if (part.length() > SIZES[i]) part.delete();
        long have = part.length();
        if (dir.getUsableSpace() < SIZES[i] - have + 20_000_000L) throw new IOException("xotirada joy yetarli emas");
        if (have < SIZES[i]) {
            HttpURLConnection c = (HttpURLConnection) new URL(BASE_URL + FILES[i]).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            if (have > 0) c.setRequestProperty("Range", "bytes=" + have + "-");
            try {
                int code = c.getResponseCode();
                if (code != 200 && code != 206) throw new IOException("HTTP " + code);
                if (code == 200) have = 0;
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part, code == 206)) {
                    byte[] buffer = new byte[1 << 16];
                    int last = -1;
                    for (int n; (n = in.read(buffer)) != -1; ) {
                        if (cancelled) throw new IOException("bekor qilindi");
                        out.write(buffer, 0, n);
                        have += n;
                        int p = (int) (have * 100 / SIZES[i]);
                        if (p != last) progress.run(last = p);
                    }
                }
            } finally {
                c.disconnect();
            }
        }
        if (part.length() != SIZES[i]) throw new IOException("fayl to'liq emas, qayta urinib ko'ring");
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(part)) {
            byte[] buffer = new byte[1 << 16];
            for (int n; (n = in.read(buffer)) != -1; ) digest.update(buffer, 0, n);
        }
        StringBuilder hex = new StringBuilder();
        for (byte x : digest.digest()) hex.append(String.format(java.util.Locale.US, "%02x", x & 255));
        if (!hex.toString().equals(HASHES[i])) {
            part.delete();
            throw new IOException("fayl buzilgan");
        }
        if (!part.renameTo(target)) throw new IOException("faylni saqlab bo'lmadi");
        // boshqa modellar joy egallamasin
        for (int j = 0; j < FILES.length; j++) if (j != i) file(j).delete();
    }
}
