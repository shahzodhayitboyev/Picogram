package org.picogram.messenger;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.util.concurrent.TimeUnit;

/** Avval onlayn (Google), ulanmasa qurilmadagi ML Kit. */
public class OfflineTranslator {

    /** Bloklaydi: faqat fon oqimida. */
    public static String translate(String text, String lang) throws Exception {
        if (text == null || text.trim().isEmpty()) return text == null ? "" : text;
        try {
            String result = GoogleTranslator.translate(text, lang);
            prepare(text, lang);
            return result;
        } catch (Exception online) {
            Translator translator = create(text, lang);
            if (translator == null) throw online;
            try {
                return Tasks.await(translator.translate(text), 30, TimeUnit.SECONDS);
            } catch (Exception offline) {
                FileLog.e(offline);
                throw online;
            } finally {
                translator.close();
            }
        }
    }

    /** Natija UI oqimida; xato bo'lsa null. */
    public static void translateAsync(String text, String lang, Utilities.Callback<String> done) {
        Utilities.globalQueue.postRunnable(() -> {
            String result = null;
            try {
                result = translate(text, lang);
            } catch (Exception e) {
                FileLog.e(e);
            }
            final String value = result;
            AndroidUtilities.runOnUIThread(() -> done.run(value));
        });
    }

    /** ML Kit qo'llamaydigan til (masalan, o'zbek) bo'lsa null. */
    private static Translator create(String text, String lang) {
        try {
            String from = TranslateLanguage.fromLanguageTag(Tasks.await(
                    LanguageIdentification.getClient().identifyLanguage(text), 10, TimeUnit.SECONDS));
            String to = TranslateLanguage.fromLanguageTag(lang.split("[-_]")[0]);
            if (from == null || to == null || from.equals(to)) return null;
            return Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build());
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Keyingi offlayn holat uchun modelni Wi-Fi'da oldindan yuklab qo'yadi. */
    private static void prepare(String text, String lang) {
        Translator translator = create(text, lang);
        if (translator == null) return;
        translator.downloadModelIfNeeded(new DownloadConditions.Builder().requireWifi().build())
                .addOnCompleteListener(task -> translator.close());
    }
}
