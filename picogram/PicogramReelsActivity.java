package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.SizeNotifierFrameLayout;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reels bot: Telegram serveriga hech narsa yubormaydigan mahalliy chat. */
public class PicogramReelsActivity extends BaseFragment {

    private static final Pattern LINK = Pattern.compile("instagram\\.com/(?:[\\w.]+/)?(?:reels?|p)/([A-Za-z0-9_-]+)");
    private final ArrayList<WebView> players = new ArrayList<>();
    private LinearLayout list;
    private ScrollView scroll;

    private SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_reels", Context.MODE_PRIVATE);
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("Reels bot");
        actionBar.setSubtitle("bot");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        SizeNotifierFrameLayout root = new SizeNotifierFrameLayout(context);
        root.setBackgroundImage(Theme.getCachedWallpaper(), Theme.isWallpaperMotion());
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        scroll = new ScrollView(context);
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8));
        scroll.addView(list);
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout panel = new LinearLayout(context);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setBackgroundColor(Theme.getColor(Theme.key_chat_messagePanelBackground));
        EditText input = new EditText(context);
        input.setHint("Reels havolasini yuboring");
        input.setBackground(null);
        input.setTextColor(Theme.getColor(Theme.key_chat_messagePanelText));
        input.setHintTextColor(Theme.getColor(Theme.key_chat_messagePanelHint));
        input.setMaxLines(4);
        input.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12));
        input.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        panel.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView send = new ImageView(context);
        send.setImageResource(R.drawable.ic_send);
        send.setColorFilter(Theme.getColor(Theme.key_chat_messagePanelSend));
        send.setScaleType(ImageView.ScaleType.CENTER);
        send.setContentDescription("Yuborish");
        send.setOnClickListener(v -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty()) return;
            input.setText("");
            save(text);
            show(context, text);
        });
        panel.addView(send, new LinearLayout.LayoutParams(AndroidUtilities.dp(52), AndroidUtilities.dp(48)));
        column.addView(panel, new LinearLayout.LayoutParams(-1, -2));

        text(context, "Salom! Instagram Reels havolasini yuboring, videoni shu yerda ko'rsataman.", false);
        String saved = prefs().getString("history", "");
        if (!saved.isEmpty()) {
            for (String line : saved.split("\n")) show(context, line);
        }
        fragmentView = root;
        return root;
    }

    /** Oxirgi 5 ta xabar saqlanadi: har bir video alohida WebView. */
    private void save(String text) {
        String all = prefs().getString("history", "") + "\n" + text.replace('\n', ' ');
        String[] lines = all.trim().split("\n");
        StringBuilder out = new StringBuilder();
        for (int i = Math.max(0, lines.length - 5); i < lines.length; i++) out.append(lines[i]).append('\n');
        prefs().edit().putString("history", out.toString().trim()).apply();
    }

    private void show(Context context, String message) {
        text(context, message, true);
        Matcher m = LINK.matcher(message);
        if (!m.find()) {
            text(context, "Bu Reels havolasi emas. Masalan: instagram.com/reel/...", false);
            return;
        }
        WebView web = new WebView(context);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request.isForMainFrame()) Browser.openUrl(view.getContext(), request.getUrl().toString());
                return request.isForMainFrame();
            }
        });
        web.loadUrl("https://www.instagram.com/reel/" + m.group(1) + "/embed/");
        players.add(web);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(AndroidUtilities.dp(300), AndroidUtilities.dp(520));
        lp.setMargins(AndroidUtilities.dp(8), AndroidUtilities.dp(3), AndroidUtilities.dp(8), AndroidUtilities.dp(3));
        list.addView(web, lp);
        down();
    }

    private void text(Context context, String value, boolean mine) {
        TextView bubble = new TextView(context);
        bubble.setText(value);
        bubble.setTextSize(16);
        bubble.setTextIsSelectable(true);
        bubble.setMaxWidth(AndroidUtilities.dp(280));
        bubble.setTextColor(Theme.getColor(mine ? Theme.key_chat_messageTextOut : Theme.key_chat_messageTextIn));
        bubble.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Theme.getColor(mine ? Theme.key_chat_outBubble : Theme.key_chat_inBubble));
        bg.setCornerRadius(AndroidUtilities.dp(16));
        bubble.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = mine ? Gravity.RIGHT : Gravity.LEFT;
        lp.setMargins(AndroidUtilities.dp(8), AndroidUtilities.dp(3), AndroidUtilities.dp(8), AndroidUtilities.dp(3));
        list.addView(bubble, lp);
        down();
    }

    private void down() {
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    @Override
    public void onResume() {
        super.onResume();
        AndroidUtilities.requestAdjustResize(getParentActivity(), classGuid);
        for (WebView w : players) w.onResume();
    }

    @Override
    public void onPause() {
        super.onPause();
        for (WebView w : players) w.onPause();
    }

    @Override
    public void onFragmentDestroy() {
        for (WebView w : players) w.destroy();
        players.clear();
        super.onFragmentDestroy();
    }
}
