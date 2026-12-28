package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.HiddenChats;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;

/** Yashirin chatlar: PIN, ro'yxat va tanlash to'liq ekranda. */
public class PicogramHiddenActivity extends BaseFragment {

    private static final int PIN = 0, NEW_PIN = 1, LIST = 2, PICK = 3;
    private static final int ADD = 1, CHANGE_PIN = 2;
    private ActionBarMenuItem addButton, pinButton;
    private ScrollView scroll;

    /** null bo'lsa PIN to'g'ri kiritilgach ro'yxat ochiladi. */
    private final Runnable onSuccess;
    private int mode;
    private FrameLayout root;
    private TextView heading, dots;
    private String typed = "", first;

    public PicogramHiddenActivity(boolean unlocked, Runnable onSuccess) {
        this.onSuccess = onSuccess;
        mode = unlocked ? LIST : HiddenChats.hasPin() ? PIN : NEW_PIN;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("Yashirin chatlar");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1 && onBack()) finishFragment();
                else if (id == ADD) show(PICK);
                else if (id == CHANGE_PIN) show(NEW_PIN);
            }
        });
        ActionBarMenu menu = actionBar.createMenu();
        pinButton = round(menu, CHANGE_PIN, R.drawable.pgi_key, "PINni o'zgartirish");
        addButton = round(menu, ADD, R.drawable.pgi_plus, "Chat qo'shish");
        root = new FrameLayout(context);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        fragmentView = root;
        show(mode);
        return fragmentView;
    }

    /** Tepadagi yumaloq, gradientli tugma. */
    private ActionBarMenuItem round(ActionBarMenu menu, int id, int icon, String description) {
        ActionBarMenuItem item = menu.addItemWithWidth(id, 0, AndroidUtilities.dp(48));
        android.widget.ImageView image = PicogramIcons.view(item.getContext(), icon, 0xFFFFFFFF);
        GradientDrawable circle = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF2F61EB, 0xFF8E2DE2});
        circle.setShape(GradientDrawable.OVAL);
        image.setBackground(circle);
        image.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8));
        item.addView(image, LayoutHelper.createFrame(38, 38, Gravity.CENTER));
        item.setContentDescription(description);
        return item;
    }

    /** Tanlash yoki PIN almashtirishdan ro'yxatga qaytadi; true bo'lsa oynani yopish mumkin. */
    private boolean onBack() {
        if (mode == PICK || mode == NEW_PIN && HiddenChats.hasPin()) {
            show(LIST);
            return false;
        }
        return true;
    }

    private void show(int next) {
        mode = next;
        typed = "";
        first = null;
        root.removeAllViews();
        scroll = null;
        int buttons = mode == LIST ? View.VISIBLE : View.GONE;
        addButton.setVisibility(buttons);
        pinButton.setVisibility(buttons);
        actionBar.setTitle(mode == PICK ? "Chat qo'shish" : "Yashirin chatlar");
        if (mode == PIN || mode == NEW_PIN) showPad();
        else showList();
    }

    private void showPad() {
        Context context = root.getContext();
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(AndroidUtilities.dp(32), AndroidUtilities.dp(16), AndroidUtilities.dp(32), AndroidUtilities.dp(32));
        root.addView(page, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        heading = label(mode == PIN ? "PIN kodni kiriting" : "Yangi PIN yarating (kamida 4 raqam)", 20);
        page.addView(heading, new LinearLayout.LayoutParams(-1, 0, 1));
        dots = label("", 32);
        page.addView(dots, new LinearLayout.LayoutParams(-1, 0, 1));

        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"⌫", "0", "OK"}};
        for (String[] line : keys) {
            LinearLayout row = new LinearLayout(context);
            for (String key : line) {
                TextView button = label(key, 28);
                GradientDrawable back = new GradientDrawable();
                back.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
                back.setCornerRadius(AndroidUtilities.dp(20));
                button.setBackground(back);
                if (key.equals("⌫")) button.setText(PicogramIcons.text(context, R.drawable.pgi_backspace, ""));
                button.setOnClickListener(v -> press(key));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
                params.setMargins(AndroidUtilities.dp(6), AndroidUtilities.dp(6), AndroidUtilities.dp(6), AndroidUtilities.dp(6));
                row.addView(button, params);
            }
            page.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
        }

        if (mode == PIN && HiddenChats.canUseFingerprint()) {
            TextView forgot = label("PIN esdan chiqdimi?", 15);
            forgot.setTextColor(0xFF2F61EB);
            forgot.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(4));
            forgot.setOnClickListener(v -> resetPin());
            page.addView(forgot, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    /** Barmoq izi / yuz tasdiqlansa yangi PIN yaratiladi; yashirin chatlar saqlanib qoladi. */
    private void resetPin() {
        if (!(getParentActivity() instanceof FragmentActivity)) return;
        FragmentActivity activity = (FragmentActivity) getParentActivity();
        new BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                if (root != null) show(NEW_PIN);
            }
        }).authenticate(new BiometricPrompt.PromptInfo.Builder()
                .setTitle("PIN kodni tiklash")
                .setNegativeButtonText("Bekor qilish")
                .build());
    }

    private void press(String key) {
        if (key.equals("⌫")) {
            if (typed.length() > 0) typed = typed.substring(0, typed.length() - 1);
        } else if (!key.equals("OK")) {
            if (typed.length() < 12) typed += key;
        } else {
            submit();
            return;
        }
        update();
    }

    private void update() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < typed.length(); i++) text.append("● ");
        dots.setText(text);
    }

    private void submit() {
        if (mode == PIN) {
            if (!HiddenChats.checkPin(typed)) {
                toast("PIN noto'g'ri");
            } else {
                unlocked();
                return;
            }
        } else if (first == null) {
            if (typed.length() < 4) {
                toast("PIN kamida 4 raqam bo'lsin");
            } else {
                first = typed;
                heading.setText("PINni takrorlang");
            }
        } else if (first.equals(typed)) {
            boolean changing = HiddenChats.hasPin();
            HiddenChats.savePin(typed);
            if (changing) {
                toast("PIN o'zgartirildi");
            }
            unlocked();
            return;
        } else {
            toast("PINlar mos kelmadi");
            show(NEW_PIN);
            return;
        }
        typed = "";
        update();
    }

    private void unlocked() {
        if (onSuccess == null) {
            show(LIST);
        } else {
            finishFragment();
            onSuccess.run();
        }
    }

    private void showList() {
        Context context = root.getContext();
        scroll = new ScrollView(context);
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page);
        root.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        java.util.ArrayList<Long> added = HiddenChats.list(currentAccount);
        if (mode == LIST) {
            for (long id : added) {
                chat(page, id, v -> openChat(id));
            }
            if (added.isEmpty()) row(page, "Chat qo'shish uchun tepadagi + tugmasini bosing", null);
            return;
        }
        row(page, "Qo'shilgan (" + added.size() + ")", null);
        for (long id : added) {
            mark(chat(page, id, v -> toggle(id, false)), R.drawable.pgi_close, 0xFFE5484D);
        }
        row(page, "Qo'shilmagan", null);
        for (TLRPC.Dialog d : MessagesController.getInstance(currentAccount).getAllDialogs()) {
            if (!(d instanceof TLRPC.TL_dialog) || HiddenChats.isHidden(currentAccount, d.id)) continue;
            long id = d.id;
            mark(chat(page, id, v -> toggle(id, true)), R.drawable.pgi_plus, 0xFF2F61EB);
        }
    }

    /** Qo'shadi yoki chiqaradi; ro'yxat joyida qoladi. */
    private void toggle(long id, boolean hide) {
        int y = scroll == null ? 0 : scroll.getScrollY();
        HiddenChats.set(currentAccount, id, hide);
        show(PICK);
        ScrollView next = scroll;
        next.post(() -> next.scrollTo(0, y));
    }

    private void mark(LinearLayout row, int icon, int color) {
        row.addView(PicogramIcons.view(row.getContext(), icon, color), LayoutHelper.createLinear(28, 28));
    }

    private void openChat(long id) {
        Bundle args = new Bundle();
        if (DialogObject.isEncryptedDialog(id)) args.putInt("enc_id", DialogObject.getEncryptedChatId(id));
        else if (id > 0) args.putLong("user_id", id);
        else args.putLong("chat_id", -id);
        presentFragment(new ChatActivity(args));
    }

    /** Chat ochiq paytida o'zgargan bo'lsa ro'yxat yangilanadi. */
    @Override
    public void onResume() {
        super.onResume();
        if (root != null && mode == LIST) show(LIST);
    }

    private void row(LinearLayout page, String text, View.OnClickListener click, int res) {
        row(page, text, click);
        TextView view = (TextView) page.getChildAt(page.getChildCount() - 1);
        view.setText(PicogramIcons.text(view.getContext(), res, text));
    }

    private void row(LinearLayout page, String text, View.OnClickListener click) {
        TextView view = new TextView(page.getContext());
        view.setText(text);
        view.setTextSize(17);
        view.setSingleLine(true);
        view.setTextColor(Theme.getColor(click == null ? Theme.key_windowBackgroundWhiteGrayText : Theme.key_windowBackgroundWhiteBlackText));
        view.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(18), AndroidUtilities.dp(20), AndroidUtilities.dp(18));
        view.setOnClickListener(click);
        page.addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    /** Profil rasmi va ism; rasm bo'lmasa Telegramdagidek harfli doira. */
    private LinearLayout chat(LinearLayout page, long id, View.OnClickListener click) {
        Context context = page.getContext();
        MessagesController controller = MessagesController.getInstance(currentAccount);
        long peer = id;
        if (DialogObject.isEncryptedDialog(id)) {
            TLRPC.EncryptedChat secret = controller.getEncryptedChat(DialogObject.getEncryptedChatId(id));
            if (secret != null) peer = secret.user_id;
        }
        TLObject object = peer > 0 ? controller.getUser(peer) : controller.getChat(-peer);

        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(8), AndroidUtilities.dp(16), AndroidUtilities.dp(8));
        row.setOnClickListener(click);

        BackupImageView photo = new BackupImageView(context);
        photo.setRoundRadius(AndroidUtilities.dp(26));
        AvatarDrawable avatar = new AvatarDrawable();
        if (object != null) {
            avatar.setInfo(currentAccount, object);
            photo.setForUserOrChat(object, avatar);
        } else {
            avatar.setInfo(id, HiddenChats.title(currentAccount, id), null);
            photo.setImageDrawable(avatar);
        }
        row.addView(photo, LayoutHelper.createLinear(52, 52));

        TextView name = new TextView(context);
        name.setText(HiddenChats.title(currentAccount, id));
        name.setTextSize(17);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        row.addView(name, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 14, 0, 12, 0));
        page.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return row;
    }

    private TextView label(String text, int size) {
        TextView view = new TextView(root.getContext());
        view.setText(text);
        view.setTextSize(size);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        return view;
    }

    private void toast(String text) {
        if (getParentActivity() != null) Toast.makeText(getParentActivity(), text, Toast.LENGTH_SHORT).show();
    }
}
