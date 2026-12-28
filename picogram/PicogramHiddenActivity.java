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

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.HiddenChats;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;

/** Yashirin chatlar: PIN, ro'yxat va tanlash to'liq ekranda. */
public class PicogramHiddenActivity extends BaseFragment {

    private static final int PIN = 0, NEW_PIN = 1, LIST = 2, PICK = 3;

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
            }
        });
        root = new FrameLayout(context);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        fragmentView = root;
        show(mode);
        return fragmentView;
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
                button.setOnClickListener(v -> press(key));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
                params.setMargins(AndroidUtilities.dp(6), AndroidUtilities.dp(6), AndroidUtilities.dp(6), AndroidUtilities.dp(6));
                row.addView(button, params);
            }
            page.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
        }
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
                show(LIST);
            } else {
                unlocked();
            }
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
        ScrollView scroll = new ScrollView(context);
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page);
        root.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        if (mode == LIST) {
            row(page, "➕  Chat yashirish", v -> show(PICK));
            row(page, "🔑  PINni o'zgartirish", v -> show(NEW_PIN));
            for (long id : HiddenChats.list(currentAccount)) {
                chat(page, id, v -> actions(id));
            }
            if (HiddenChats.list(currentAccount).isEmpty()) row(page, "Hozircha yashirin chat yo'q", null);
        } else {
            row(page, "Yashirish uchun chatni tanlang", null);
            for (TLRPC.Dialog d : MessagesController.getInstance(currentAccount).getAllDialogs()) {
                if (!(d instanceof TLRPC.TL_dialog) || HiddenChats.isHidden(currentAccount, d.id)) continue;
                long id = d.id;
                chat(page, id, v -> {
                    HiddenChats.set(currentAccount, id, true);
                    show(LIST);
                });
            }
        }
    }

    private void actions(long id) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(HiddenChats.title(currentAccount, id));
        builder.setItems(new CharSequence[]{"Ochish", "Yashirinlikdan chiqarish"}, (dialog, which) -> {
            if (which == 1) {
                HiddenChats.set(currentAccount, id, false);
                show(LIST);
                return;
            }
            Bundle args = new Bundle();
            if (DialogObject.isEncryptedDialog(id)) args.putInt("enc_id", DialogObject.getEncryptedChatId(id));
            else if (id > 0) args.putLong("user_id", id);
            else args.putLong("chat_id", -id);
            presentFragment(new ChatActivity(args));
        });
        showDialog(builder.create());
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
    private void chat(LinearLayout page, long id, View.OnClickListener click) {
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
        row.addView(name, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 14, 0, 0, 0));
        page.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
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
