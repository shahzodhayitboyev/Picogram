package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.PicogramColors;
import org.telegram.messenger.PicogramPremium;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/** Premium sahifasi; admin=true bo'lsa admin paneli. */
public class PicogramPremiumActivity extends BaseFragment {

    private static final int PICK_RECEIPT = 9911;

    private final boolean admin;
    private PicogramPremium.State state;
    private LinearLayout page;
    private int selected = 1;
    private boolean busy;

    public PicogramPremiumActivity() {
        this(false);
    }

    private PicogramPremiumActivity(boolean admin) {
        this.admin = admin;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(admin ? "Premium admin" : "Picogram Premium");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(32));
        scroll.addView(page);
        fragmentView = scroll;
        load();
        return fragmentView;
    }

    private void load() {
        page.removeAllViews();
        text("Yuklanmoqda…", 15, false);
        PicogramPremium.load(getUserConfig().getClientUserId(), result -> {
            if (page == null) return;
            page.removeAllViews();
            state = result;
            if (result == null) {
                text("Firebase'ga ulanib bo'lmadi", 15, false);
                button("Qayta urinish", v -> load());
            } else if (admin) {
                showAdmin();
            } else {
                showUser();
            }
        });
    }

    private void showUser() {
        image(R.drawable.pgp_hero);
        text("Picogram Premium", 24, true);
        text("Bu Telegram Premium emas, alohida obuna.", 14, false);
        boolean active = state.until > System.currentTimeMillis();
        boolean owner = PicogramPremium.isOwner(getUserConfig().getClientUserId());
        if (owner && !state.admin) text("Admin panelini ochish uchun Firestore'da admins/{Qurilma ID} hujjatini yarating (ID pastda)", 14, false);
        text(owner ? "✅ Doimiy Premium" : active ? "✅ Faol (" + ((state.until - System.currentTimeMillis()) / 86400000L + 1) + " kun qoldi): " + new java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.US).format(new java.util.Date(state.until)) + " gacha"
                : "Obuna faol emas", 16, true);
        if ("pending".equals(state.status)) text("⏳ Chekingiz tekshirilmoqda", 15, false);
        if ("rejected".equals(state.status)) text("❌ Oxirgi so'rov rad etildi", 15, false);

        showStyle(active || owner);

        TextView[] plans = new TextView[PicogramPremium.PLANS.length];
        for (int i = 0; i < plans.length; i++) {
            final int index = i;
            plans[i] = button("", v -> {
                selected = index;
                mark(plans);
            });
        }
        mark(plans);

        if (state.info.isEmpty()) {
            text("To'lov ma'lumoti hali kiritilmagan", 14, false);
        } else {
            text(state.info, 16, false).setTextIsSelectable(true);
            button("Ma'lumotni nusxalash", v -> {
                if (AndroidUtilities.addToClipboard(state.info)) toast("Nusxalandi");
            });
            button("To'ladim, chek yuklash", v -> {
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.setType("image/*");
                startActivityForResult(intent, PICK_RECEIPT);
            });
        }
        button("Holatni yangilash", v -> load());
        if (state.admin) button("Admin paneli", v -> presentFragment(new PicogramPremiumActivity(true)));
        // admin bo'lish uchun Firebase Console'da admins/{shu ID} hujjati yaratiladi
        text("Qurilma ID (bosib nusxalash): " + state.uid, 11, false).setOnClickListener(v -> {
            if (AndroidUtilities.addToClipboard(state.uid)) toast("Nusxalandi");
        });
    }

    /** Profil ko'rinishi: jonli namuna, ranglar, effektlar. Premiumsiz faqat namuna. */
    private void showStyle(boolean premium) {
        text("Profil ko'rinishi", 18, true);
        final int[] shown = {PicogramColors.selected()};
        View preview = new View(page.getContext()) {
            @Override
            protected void onDraw(Canvas canvas) {
                PicogramColors.paintBackground(canvas, getWidth(), getHeight(), shown[0],
                        !premium || PicogramColors.option(0), !premium || PicogramColors.option(1), this);
            }
        };
        page.addView(preview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 130, 0, 8, 0, 0));
        TextView name = text("", 14, false);
        name.setText(PicogramColors.NAMES[shown[0]]);

        LinearLayout row = null;
        for (int i = 0; i < PicogramColors.NAMES.length; i++) {
            if (i % 5 == 0) {
                row = new LinearLayout(page.getContext());
                add(row);
            }
            final int index = i;
            TextView dot = new TextView(page.getContext());
            dot.setGravity(Gravity.CENTER);
            dot.setText(i >= PicogramColors.FIRST_PREMIUM ? "⭐" : i == 0 ? "✕" : "");
            GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR, PicogramColors.swatch(i));
            back.setShape(GradientDrawable.OVAL);
            dot.setBackground(back);
            dot.setContentDescription(PicogramColors.NAMES[i]);
            dot.setOnClickListener(v -> {
                shown[0] = index;
                name.setText(PicogramColors.NAMES[index]);
                preview.invalidate();
                if (index >= PicogramColors.FIRST_PREMIUM && !premium) {
                    toast("Bu rang Premium bilan ochiladi");
                } else {
                    PicogramColors.save(index);
                }
            });
            row.addView(dot, LayoutHelper.createLinear(46, 46, 6, 0, 6, 0));
        }

        for (int i = 0; i < PicogramColors.OPTIONS.length; i++) {
            final int option = i;
            TextView view = button("", null);
            view.setText(PicogramColors.OPTIONS[i] + ": " + (PicogramColors.option(i) ? "yoniq" : "o'chiq"));
            view.setOnClickListener(v -> {
                if (!premium) {
                    toast("Premium kerak");
                    return;
                }
                PicogramColors.toggle(option);
                view.setText(PicogramColors.OPTIONS[option] + ": " + (PicogramColors.option(option) ? "yoniq" : "o'chiq"));
                preview.invalidate();
            });
        }
        TextView ring = button("", null);
        ring.setText("Avatar halqasi: " + PicogramColors.RINGS[PicogramColors.ring()]);
        ring.setOnClickListener(v -> {
            if (!premium) {
                toast("Premium kerak");
                return;
            }
            PicogramColors.saveRing((PicogramColors.ring() + 1) % PicogramColors.RINGS.length);
            ring.setText("Avatar halqasi: " + PicogramColors.RINGS[PicogramColors.ring()]);
        });
    }

    private void mark(TextView[] plans) {
        for (int i = 0; i < plans.length; i++) {
            plans[i].setText((i == selected ? "●  " : "○  ") + PicogramPremium.TITLES[i] + " — " + state.sums[i] + " so'm");
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != PICK_RECEIPT || resultCode != Activity.RESULT_OK || data == null || data.getData() == null || busy || page == null) return;
        busy = true;
        toast("Chek yuklanmoqda…");
        String name = UserObject.getUserName(getUserConfig().getCurrentUser());
        PicogramPremium.submit(getUserConfig().getClientUserId(), name, PicogramPremium.PLANS[selected], data.getData(), ok -> {
            busy = false;
            toast(ok != null ? "Chek yuborildi" : "Chek yuborilmadi");
            if (ok != null && page != null) load();
        });
    }

    private void showAdmin() {
        text("Karta va narxlar", 18, true);
        EditText info = input("Karta raqami va egasi", state.info, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText[] sums = new EditText[state.sums.length];
        for (int i = 0; i < sums.length; i++) {
            text(PicogramPremium.TITLES[i] + " narxi, so'm", 13, false);
            sums[i] = input("", String.valueOf(state.sums[i]), InputType.TYPE_CLASS_NUMBER);
        }
        button("Saqlash", v -> {
            int[] values = new int[sums.length];
            for (int i = 0; i < sums.length; i++) values[i] = (int) number(sums[i]);
            PicogramPremium.saveSettings(info.getText().toString().trim(), values, ok -> toast(ok != null ? "Saqlandi" : "Saqlanmadi"));
        });

        text("Qo'lda berish", 18, true);
        EditText id = input("Telegram ID", "", InputType.TYPE_CLASS_NUMBER);
        EditText days = input("Kun (0 = olib qo'yish)", "", InputType.TYPE_CLASS_NUMBER);
        button("Bajarish", v -> {
            if (number(id) <= 0 || days.length() == 0 || number(days) > 36500) {
                toast("ID va kunni to'g'ri kiriting");
                return;
            }
            PicogramPremium.grant(number(id), (int) number(days), ok -> toast(ok != null ? "Bajarildi" : "Bajarilmadi"));
        });

        text("Kutayotgan cheklar", 18, true);
        button("Yangilash", v -> load());
        PicogramPremium.pending(list -> {
            if (page == null) return;
            if (list == null || list.isEmpty()) {
                text(list == null ? "Yuklab bo'lmadi" : "So'rov yo'q", 14, false);
                return;
            }
            for (PicogramPremium.Request r : list) {
                int plan = java.util.Arrays.asList(PicogramPremium.PLANS).indexOf(r.plan);
                if (plan < 0) continue;
                text(r.name + "\nID: " + r.tg + "\n" + PicogramPremium.TITLES[plan] + " — " + state.sums[plan] + " so'm", 15, true);
                try {
                    byte[] bytes = Base64.decode(r.receipt, Base64.DEFAULT);
                    ImageView view = new ImageView(page.getContext());
                    view.setAdjustViewBounds(true);
                    view.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
                    page.addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
                } catch (Exception e) {
                    text("Chek rasmi buzilgan", 14, false);
                }
                button("✅ Tasdiqlash (avval bankni tekshiring)", v -> decide(r, true));
                button("❌ Rad etish", v -> decide(r, false));
            }
        });
    }

    private void decide(PicogramPremium.Request r, boolean approve) {
        if (busy) return;
        busy = true;
        PicogramPremium.decide(r, approve, ok -> {
            busy = false;
            toast(ok != null ? "Bajarildi" : "Bajarilmadi, ro'yxatni yangilang");
            if (page != null) load();
        });
    }

    private static long number(EditText field) {
        try {
            return Long.parseLong(field.getText().toString().trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void add(View view) {
        page.addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
    }

    private void image(int res) {
        ImageView view = new ImageView(page.getContext());
        view.setAdjustViewBounds(true);
        view.setImageResource(res);
        add(view);
    }

    private TextView text(String value, int size, boolean bold) {
        TextView view = new TextView(page.getContext());
        view.setText(value);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        add(view);
        return view;
    }

    private EditText input(String hint, String value, int type) {
        EditText view = new EditText(page.getContext());
        view.setHint(hint);
        view.setInputType(type);
        view.setText(value);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        view.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        add(view);
        return view;
    }

    private TextView button(String value, View.OnClickListener click) {
        TextView view = text(value, 16, true);
        GradientDrawable back = new GradientDrawable();
        back.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        back.setCornerRadius(AndroidUtilities.dp(14));
        view.setBackground(back);
        view.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14));
        view.setOnClickListener(click);
        return view;
    }

    private void toast(String value) {
        if (getParentActivity() != null) Toast.makeText(getParentActivity(), value, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onFragmentDestroy() {
        page = null;
        super.onFragmentDestroy();
    }
}
