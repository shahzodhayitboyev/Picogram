package org.picogram.messenger;

import org.json.JSONArray;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Norasmiy Google Translate (gtx) orqali tarjima. */
public class GoogleTranslator {

    private static final int CHUNK = 1200;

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

    /** Bloklaydi: faqat fon oqimida chaqiring. Emoji va yangi qatorlar saqlanadi. */
    public static String translate(String text, String lang) throws Exception {
        if (text == null || text.trim().isEmpty()) return text == null ? "" : text;
        String code = googleCode(lang);
        String result = chunked(text, code);
        if (signature(result).equals(signature(text))) return result;
        // Google biror narsani yo'qotgan: emoji va \n lar ajratilib, faqat matn tarjima qilinadi
        StringBuilder out = new StringBuilder();
        int from = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            if (cp != '\n' && !isEmoji(text, i)) {
                i += Character.charCount(cp);
                continue;
            }
            out.append(chunked(text.substring(from, i), code));
            int end = i + Character.charCount(cp);
            while (cp != '\n' && end < text.length()) {
                int next = text.codePointAt(end);
                if (next != 0x200D && next != 0xFE0F && next != 0x20E3 && !(next >= 0xE0020 && next <= 0xE007F) && !isEmoji(text, end)) break;
                end += Character.charCount(next);
            }
            out.append(text, i, end);
            i = from = end;
        }
        return out.append(chunked(text.substring(from), code)).toString();
    }

    private static boolean isEmoji(String s, int i) {
        int cp = s.codePointAt(i);
        if (cp >= 0x1F000 && cp <= 0x1FAFF) return true;
        if ((cp >= 0x2300 && cp <= 0x23FF) || (cp >= 0x2600 && cp <= 0x27BF) || (cp >= 0x2B00 && cp <= 0x2BFF)) return true;
        int next = i + Character.charCount(cp);
        return next < s.length() && (s.charAt(next) == 0xFE0F || s.charAt(next) == 0x20E3);
    }

    /** Yangi qatorlar soni va emojilar to'plami. */
    private static String signature(String s) {
        java.util.ArrayList<Integer> list = new java.util.ArrayList<>();
        for (int i = 0; i < s.length(); i += Character.charCount(s.codePointAt(i))) {
            if (s.charAt(i) == '\n' || isEmoji(s, i)) list.add(s.codePointAt(i));
        }
        java.util.Collections.sort(list);
        return list.toString();
    }

    /** Uzun matn bo'laklanadi; chekkadagi bo'shliqlar o'z joyida qoladi. */
    private static String chunked(String text, String code) throws Exception {
        StringBuilder out = new StringBuilder();
        for (int start = 0; start < text.length(); ) {
            int end = Math.min(text.length(), start + CHUNK);
            if (end < text.length()) {
                int cut = Math.max(text.lastIndexOf('\n', end - 1), text.lastIndexOf(' ', end - 1));
                if (cut > start) end = cut + 1;
                else if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
            }
            String part = text.substring(start, end);
            int head = 0, tail = part.length();
            while (tail > 0 && Character.isWhitespace(part.charAt(tail - 1))) tail--;
            while (head < tail && Character.isWhitespace(part.charAt(head))) head++;
            out.append(part, 0, head);
            if (head < tail) out.append(request(part.substring(head, tail), code));
            out.append(part.substring(tail));
            start = end;
        }
        return out.toString();
    }

    private static String googleCode(String lang) {
        String l = lang.replace('_', '-');
        String base = l.split("-")[0].toLowerCase(java.util.Locale.US);
        if (base.equals("zh")) return l.contains("TW") || l.contains("Hant") || l.contains("HK") ? "zh-TW" : "zh-CN";
        if (base.equals("he")) return "iw";
        if (base.equals("nb")) return "no";
        if (base.equals("fil")) return "tl";
        if (base.equals("in")) return "id";
        return base;
    }

    private static volatile long primaryBlockedUntil;

    private static String request(String text, String lang) throws Exception {
        String query = "&sl=auto&tl=" + URLEncoder.encode(lang, "UTF-8");
        String q = "&q=" + URLEncoder.encode(text, "UTF-8");
        if (System.currentTimeMillis() >= primaryBlockedUntil) {
            try {
                JSONArray parts = new JSONArray(get("https://translate.googleapis.com/translate_a/single?client=gtx"
                        + query + "&dt=t" + q)).getJSONArray(0);
                StringBuilder out = new StringBuilder();
                for (int i = 0; i < parts.length(); i++) {
                    JSONArray p = parts.getJSONArray(i);
                    if (!p.isNull(0)) out.append(p.getString(0));
                }
                return out.toString();
            } catch (Exception e) {
                FileLog.e(e);
                // 429 bo'lsa bir daqiqa asosiy manzilga urinilmaydi
                if (String.valueOf(e.getMessage()).contains("429")) primaryBlockedUntil = System.currentTimeMillis() + 60_000;
            }
        }
        // javob: [["matn","ru"]] yoki ["matn"]
        JSONArray a = new JSONArray(get("https://clients5.google.com/translate_a/t?client=dict-chrome-ex" + query + q));
        Object first = a.get(0);
        return first instanceof JSONArray ? ((JSONArray) first).getString(0) : a.getString(0);
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("translate HTTP " + code);
            return read(c.getInputStream());
        } finally {
            c.disconnect();
        }
    }

    static String read(InputStream in) throws IOException {
        try (InputStream stream = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            for (int n; (n = stream.read(buffer)) != -1; ) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        }
    }
}
