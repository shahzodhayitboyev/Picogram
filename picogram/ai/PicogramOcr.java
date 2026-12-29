package org.picogram.messenger;

import android.content.Context;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;

/** Rasmdagi matn: aniqlash, qism-qism nusxalash, tarjima (Premium). */
public class PicogramOcr {

    public static void show(BaseFragment fragment, MessageObject message) {
        if (fragment == null || message == null || fragment.getParentActivity() == null) return;
        if (!PicogramGate.premium(fragment.getCurrentAccount())) {
            PicogramGate.openPremium();
            return;
        }
        File file = null;
        if (message.messageOwner.attachPath != null && !message.messageOwner.attachPath.isEmpty()) {
            file = new File(message.messageOwner.attachPath);
        }
        if (file == null || !file.exists()) {
            file = FileLoader.getInstance(fragment.getCurrentAccount()).getPathToMessage(message.messageOwner);
        }
        if (file == null || !file.exists()) {
            toast("Avval rasmni oching va yuklab oling");
            return;
        }
        try {
            InputImage image = InputImage.fromFilePath(fragment.getParentActivity(), Uri.fromFile(file));
            TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            recognizer.process(image)
                    .addOnSuccessListener(text -> result(fragment, text))
                    .addOnFailureListener(e -> {
                        FileLog.e(e);
                        toast("Matnni aniqlab bo'lmadi. Internetni yoqib, birozdan keyin qayta urinib ko'ring");
                    })
                    .addOnCompleteListener(task -> recognizer.close());
        } catch (Exception | OutOfMemoryError e) {
            FileLog.e(e);
            toast("Rasmni ochib bo'lmadi");
        }
    }

    private static void result(BaseFragment fragment, Text text) {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        if (text.getTextBlocks().isEmpty()) {
            toast("Rasmda matn topilmadi");
            return;
        }
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(20);
        page.setPadding(pad, pad, pad, pad);
        String all = text.getText();
        link(page, "Hammasini nusxalash").setOnClickListener(v -> copy(all));
        for (Text.TextBlock block : text.getTextBlocks()) {
            body(page, block.getText());
            link(page, "Shu qismni nusxalash").setOnClickListener(v -> copy(block.getText()));
        }
        TextView translate = link(page, "Tarjima qilish");
        TextView translated = body(page, "");
        TextView copyTranslated = link(page, "Tarjimani nusxalash");
        copyTranslated.setVisibility(TextView.GONE);
        copyTranslated.setOnClickListener(v -> copy(translated.getText().toString()));
        translate.setOnClickListener(v -> {
            translated.setText("Tarjima qilinmoqda…");
            OfflineTranslator.translateAsync(all, LocaleController.getInstance().getCurrentLocale().getLanguage(), value -> {
                translated.setText(value == null ? "Tarjima qilib bo'lmadi. Internetni tekshiring." : value);
                copyTranslated.setVisibility(value == null ? TextView.GONE : TextView.VISIBLE);
            });
        });
        ScrollView scroll = new ScrollView(context);
        scroll.addView(page);
        BottomSheet.Builder builder = new BottomSheet.Builder(context);
        builder.setCustomView(scroll);
        fragment.showDialog(builder.create());
    }

    private static TextView body(LinearLayout page, String value) {
        TextView view = new TextView(page.getContext());
        view.setText(value);
        view.setTextSize(16);
        view.setTextIsSelectable(true);
        view.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        view.setPadding(0, AndroidUtilities.dp(12), 0, 0);
        page.addView(view);
        return view;
    }

    private static TextView link(LinearLayout page, String value) {
        TextView view = new TextView(page.getContext());
        view.setText(value);
        view.setTextSize(15);
        view.setTextColor(0xff2f7ff0);
        view.setPadding(0, AndroidUtilities.dp(10), 0, AndroidUtilities.dp(10));
        page.addView(view);
        return view;
    }

    private static void copy(String value) {
        AndroidUtilities.addToClipboard(value);
        toast("Nusxalandi");
    }

    private static void toast(String value) {
        Toast.makeText(ApplicationLoader.applicationContext, value, Toast.LENGTH_SHORT).show();
    }
}
