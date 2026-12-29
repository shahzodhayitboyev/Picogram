package org.picogram.messenger;

import android.content.Context;
import java.util.ArrayList;
import org.telegram.ui.ActionBar.Theme;
import android.widget.TextView;
import android.widget.ListView;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.view.ViewGroup;
import android.view.View;
import android.text.TextWatcher;
import android.text.Editable;
import android.content.SharedPreferences;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DispatchQueue;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.Locale;

/** Ovozli xabar -> 16 kHz mono PCM -> whisper.cpp (qurilmaning o'zida). */
public class GoogleVoiceTranscriber {

    private static final int RATE = 16000, BYTES_PER_SECOND = RATE * 2;
    private static final DispatchQueue queue = new DispatchQueue("picogramWhisper");

    /** Whisper qo'llaydigan tillar. */
    private static final String[] LANGUAGES = ("uz ru en tr ar ko kk tg tk az tt ba fa ps ur hi bn pa gu mr ne sa sd si "
            + "ta te kn ml as zh yue ja vi th lo my km bo mn id ms jw su tl haw mi de nl af fr es pt it ca gl eu "
            + "oc br ro la el sq sr hr bs sl mk bg uk be pl cs sk hu lt lv et fi sv no nn da is fo cy mt lb he yi am "
            + "sw so ha yo sn ln mg ht ka hy").split(" ");

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_stt", Context.MODE_PRIVATE);
    }

    /** Tanlangan til, aks holda ilova tili; Whisper bilmasa "auto". */
    public static String language() {
        String saved = prefs().getString("whisper_lang", "");
        if (!saved.isEmpty()) return saved;
        Locale locale = LocaleController.getInstance().getCurrentLocale();
        if (locale == null) locale = Locale.getDefault();
        String base = locale.getLanguage().split("[-_]")[0].toLowerCase(Locale.US);
        if (base.equals("iw")) base = "he";
        if (base.equals("in")) base = "id";
        if (base.equals("jv")) base = "jw";
        if (base.equals("fil")) base = "tl";
        if (base.equals("nb")) base = "no";
        for (String code : LANGUAGES) if (code.equals(base)) return code;
        return "auto";
    }

    /** Ixcham oyna: qidiruv, oxirgi 3 til, keyin qolganlari. */
    public static void pickLanguage(BaseFragment fragment, Runnable after) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        Context context = fragment.getParentActivity();

        EditText search = new EditText(context);
        search.setHint("Tilni qidirish");
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        search.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));

        final ArrayList<String> codes = new ArrayList<>();
        final ArrayList<String> titles = new ArrayList<>();
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(context, android.R.layout.simple_list_item_1, titles) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                view.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
                view.setTextSize(15);
                view.setMinHeight(AndroidUtilities.dp(40));
                view.setMinimumHeight(AndroidUtilities.dp(40));
                return view;
            }
        };
        Runnable filter = () -> {
            String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            codes.clear();
            titles.clear();
            ArrayList<String> recent = recent();
            if (query.isEmpty()) {
                for (String code : recent) {
                    codes.add(code);
                    titles.add("★ " + name(code));
                }
                codes.add("");
                titles.add("Ilova tiliga mos");
                if (!recent.contains("auto")) {
                    codes.add("auto");
                    titles.add(name("auto"));
                }
            }
            for (String code : LANGUAGES) {
                Locale l = Locale.forLanguageTag(code);
                String text = (name(code) + " " + l.getDisplayLanguage() + " " + l.getDisplayLanguage(Locale.ENGLISH) + " " + code).toLowerCase(Locale.ROOT);
                if (query.isEmpty() ? !recent.contains(code) : text.contains(query)) {
                    codes.add(code);
                    titles.add(name(code));
                }
            }
            adapter.notifyDataSetChanged();
        };

        ListView list = new ListView(context);
        list.setAdapter(adapter);
        list.setDivider(null);
        list.setOnTouchListener((v, event) -> {
            v.getParent().requestDisallowInterceptTouchEvent(true);
            return false;
        });
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(16), 0, AndroidUtilities.dp(16), 0);
        layout.addView(search, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        layout.addView(list, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(240)));

        AlertDialog.Builder b = new AlertDialog.Builder(context);
        b.setTitle("Matnga o'girish tili");
        b.setView(layout);
        b.setNegativeButton("Yopish", null);
        AlertDialog dialog = b.create();
        list.setOnItemClickListener((parent, view, position, id) -> {
            select(codes.get(position));
            dialog.dismiss();
            if (after != null) AndroidUtilities.runOnUIThread(after, 200);
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                filter.run();
            }
        });
        filter.run();
        fragment.showDialog(dialog);
    }

    private static String name(String code) {
        if (code.equals("auto")) return "Ovozdan o'zi aniqlasin";
        Locale l = Locale.forLanguageTag(code);
        return l.getDisplayLanguage(l);
    }

    private static ArrayList<String> recent() {
        ArrayList<String> list = new ArrayList<>();
        for (String code : prefs().getString("recent", "").split(",")) if (!code.isEmpty()) list.add(code);
        return list;
    }

    private static void select(String code) {
        ArrayList<String> list = recent();
        if (!code.isEmpty()) {
            list.remove(code);
            list.add(0, code);
            while (list.size() > 3) list.remove(list.size() - 1);
        }
        prefs().edit().putString("whisper_lang", code).putString("recent", android.text.TextUtils.join(",", list)).apply();
    }

    /** Xabar menyusidan: til tanlanadi, natija oynada ko'rsatiladi. */
    public static void pickAndShow(BaseFragment fragment, MessageObject message) {
        if (message == null) return;
        if (!PicogramGate.premium(message.currentAccount)) {
            PicogramGate.openPremium();
            return;
        }
        final TLRPC.Message owner = message.messageOwner;
        final int account = message.currentAccount;
        pickLanguage(fragment, () -> {
            toast("Matnga o'girilmoqda…");
            transcribe(account, owner, (text, error) -> {
                if (fragment.getParentActivity() == null) return;
                if (error != null) {
                    toast(error);
                    return;
                }
                AlertDialog.Builder b = new AlertDialog.Builder(fragment.getParentActivity());
                b.setTitle(language());
                b.setMessage(text);
                b.setPositiveButton("Nusxalash", (d, w) -> AndroidUtilities.addToClipboard(text));
                b.setNegativeButton("Yopish", null);
                fragment.showDialog(b.create());
            });
        });
    }

    private static void toast(String text) {
        Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_LONG).show();
    }

    /** done(matn, xato) UI oqimida. */
    public static void transcribe(int account, TLRPC.Message message, Utilities.Callback2<String, String> done) {
        if (!PicogramGate.premium(account)) {
            AndroidUtilities.runOnUIThread(() -> {
                PicogramGate.openPremium();
                done.run(null, "Picogram Premium kerak");
            });
            return;
        }
        final String lang = language();
        AndroidUtilities.runOnUIThread(() -> {
            File found = message.attachPath == null || message.attachPath.isEmpty() ? null : new File(message.attachPath);
            if (found == null || !found.exists()) found = FileLoader.getInstance(account).getPathToMessage(message);
            if (found == null || !found.exists()) {
                done.run(null, "Avval ovozli xabarni yuklab oling");
                return;
            }
            final File audio = found;
            WhisperModels.ensure((model, modelError) -> {
                if (model == null) {
                    done.run(null, modelError);
                    return;
                }
                queue.postRunnable(() -> {
                    String text = null, error = null;
                    try {
                        float[] samples = toFloat(decode(audio));
                        Whisper.load();
                        int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors()));
                        byte[] result = Whisper.run(model.getAbsolutePath(), samples, lang, threads);
                        if (result == null) throw new IOException("Model ishlamadi (xotira yetmasligi mumkin)");
                        text = new String(result, "UTF-8").trim();
                        if (text.isEmpty()) error = "Nutq aniqlanmadi (" + lang + ")";
                    } catch (Throwable e) {
                        FileLog.e(e);
                        error = e.getMessage() == null ? "Matnga o'girib bo'lmadi" : e.getMessage();
                    }
                    final String t = text, err = error;
                    AndroidUtilities.runOnUIThread(() -> done.run(t, err));
                });
            });
        });
    }

    private static float[] toFloat(byte[] pcm) {
        ShortBuffer in = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
        // whisper 1 soniyadan qisqa audioni o'tkazib yuboradi: oxiri sukut bilan to'ldiriladi
        float[] out = new float[Math.max(in.remaining(), RATE + RATE / 10)];
        for (int i = 0, n = in.remaining(); i < n; i++) out[i] = in.get(i) / 32768f;
        return out;
    }

    /** Avval tizimning standart dekoderi, xato bo'lsa dasturiy dekoderlar. */
    private static byte[] decode(File file) throws IOException {
        Exception failure = null;
        for (String name : new String[]{null, "c2.android.opus.decoder", "OMX.google.opus.decoder"}) {
            try {
                return decode(file, name);
            } catch (Exception e) {
                FileLog.e(e);
                failure = e;
            }
        }
        throw new IOException("Audio o'qilmadi: " + failure.getMessage());
    }

    /** Tizim kodeki bilan (Ogg/Opus, dumaloq video uchun AAC) 16 kHz mono 16-bit PCM. */
    private static byte[] decode(File file, String decoder) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try {
            extractor.setDataSource(file.getAbsolutePath());
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                if (f.getString(MediaFormat.KEY_MIME).startsWith("audio/")) {
                    extractor.selectTrack(i);
                    format = f;
                    break;
                }
            }
            if (format == null) throw new IOException("Audio topilmadi");
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (decoder != null && !mime.equals("audio/opus")) throw new IOException("Opus emas");
            codec = decoder == null ? MediaCodec.createDecoderByType(mime) : MediaCodec.createByCodecName(decoder);
            codec.configure(format, null, null, 0);
            codec.start();
            int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            int channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            long phase = 0, sum = 0;
            int count = 0, idle = 0;
            while (true) {
                if (!inputDone) {
                    int in = codec.dequeueInputBuffer(10000);
                    if (in >= 0) {
                        int size = extractor.readSampleData(codec.getInputBuffer(in), 0);
                        if (size < 0) {
                            codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(in, 0, size, extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int index = codec.dequeueOutputBuffer(info, 10000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = codec.getOutputFormat().getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    channels = codec.getOutputFormat().getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                } else if (index >= 0) {
                    idle = 0;
                    ByteBuffer buffer = codec.getOutputBuffer(index);
                    buffer.position(info.offset).limit(info.offset + info.size);
                    ShortBuffer samples = buffer.slice().order(ByteOrder.nativeOrder()).asShortBuffer();
                    while (samples.remaining() >= channels) {
                        int mono = 0;
                        for (int c = 0; c < channels; c++) mono += samples.get();
                        sum += mono / channels;
                        count++;
                        phase += RATE;
                        if (phase >= rate) {
                            int value = (int) (sum / count);
                            for (; phase >= rate; phase -= rate) {
                                out.write(value);
                                out.write(value >> 8);
                            }
                            sum = 0;
                            count = 0;
                        }
                    }
                    codec.releaseOutputBuffer(index, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                    if (out.size() > 10 * 60 * BYTES_PER_SECOND) throw new IOException("Xabar juda uzun");
                } else if (inputDone && ++idle > 500) {
                    throw new IOException("Dekoder javob bermadi");
                }
            }
            return out.toByteArray();
        } finally {
            if (codec != null) codec.release();
            extractor.release();
        }
    }
}
