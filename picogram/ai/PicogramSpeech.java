package org.picogram.messenger;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.widget.EditText;
import android.widget.Toast;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.AlertDialog;

import java.util.ArrayList;

/** Mikrofonga gapirib, matnni yozish maydoniga qo'yish (bepul). */
public class PicogramSpeech {

    private static final String[] NAMES = {"O'zbekcha", "Русский", "English", "Türkçe", "Қазақша", "Тоҷикӣ", "العربية", "한국어", "Deutsch"};
    private static final String[] CODES = {"uz-UZ", "ru-RU", "en-US", "tr-TR", "kk-KZ", "tg-TJ", "ar-SA", "ko-KR", "de-DE"};

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_speech", Context.MODE_PRIVATE);
    }

    public static void pickLanguage(Activity activity) {
        if (activity == null) return;
        new AlertDialog.Builder(activity)
                .setTitle("Gapirish tili")
                .setItems(NAMES, (dialog, which) -> prefs().edit().putString("lang", CODES[which]).apply())
                .show();
    }

    public static void listen(Activity activity, EditText field) {
        if (activity == null || field == null) return;
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 9904);
            toast("Mikrofonga ruxsat bering va tugmani qayta bosing");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(activity)) {
            toast("Telefonda nutqni aniqlash xizmati yo'q (Google ilovasini o'rnating yoki yoqing)");
            return;
        }
        SpeechRecognizer recognizer = SpeechRecognizer.createSpeechRecognizer(activity);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Gapiring…")
                .setMessage("Tinglanyapti")
                .setNegativeButton("Bekor qilish", null)
                .setOnDismissListener(d -> recognizer.destroy())
                .show();
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {}
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onEvent(int type, Bundle params) {}
            @Override public void onPartialResults(Bundle partial) {}

            @Override
            public void onResults(Bundle results) {
                ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (list != null && !list.isEmpty()) {
                    int start = Math.max(0, Math.min(field.getSelectionStart(), field.getSelectionEnd()));
                    int end = Math.max(start, Math.max(field.getSelectionStart(), field.getSelectionEnd()));
                    field.getText().replace(start, end, list.get(0));
                }
                dialog.dismiss();
            }

            @Override
            public void onError(int error) {
                String text = error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT
                        ? "Internet yo'q yoki sust"
                        : error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                        ? "Nutq eshitilmadi, qayta urinib ko'ring"
                        : error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                        ? "Mikrofon ruxsati yo'q"
                        : "Nutqni aniqlab bo'lmadi (kod " + error + "). Tilni almashtirib ko'ring";
                toast(text);
                dialog.dismiss();
            }
        });
        recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, prefs().getString("lang", CODES[0])));
    }

    private static void toast(String text) {
        Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_LONG).show();
    }
}
