package org.telegram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.PicogramColors;
import org.telegram.messenger.PicogramPlus;
import org.telegram.messenger.PicogramPremium;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stars.StarsController;

/** Premium sahifasi; admin=true bo'lsa admin paneli. */
public class PicogramPremiumActivity extends BaseFragment {

    private static final int MAIN = 0, ADMIN = 1, STYLE = 2;

    private final int mode;
    private PicogramPremium.State state;
    private LinearLayout page;
    private boolean busy;
    private boolean claimed;
    private int method; // 0: tanlanmagan, 1: Stars, 2: admin

    private TextView heading(String value) {
        TextView view = text(value, 17, true);
        view.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(14), 0, 0);
        return view;
    }

    /** Oq, burchaklari yumaloq guruh. */
    private LinearLayout group() {
        LinearLayout group = new LinearLayout(page.getContext());
        group.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable back = new GradientDrawable();
        back.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        back.setCornerRadius(AndroidUtilities.dp(16));
        group.setBackground(back);
        group.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4));
        add(group);
        return group;
    }

    private void icon(TextView view, int res) {
        view.setText(PicogramIcons.text(view.getContext(), res, view.getText()));
    }

    /** Chat menyusidan: Premium berish va foydalanuvchiga xabar yuborish. */
    public static void grantFromChat(BaseFragment fragment, long userId) {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        final String[] names = {"7 kun", "30 kun", "90 kun", "Cheksiz"};
        final int[] days = {7, 30, 90, 36500};
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Picogram Premium berish");
        builder.setItems(names, (dialog, which) -> PicogramPremium.grant(userId, days[which], ok -> {
            if (ok != null) {
                SendMessagesHelper.getInstance(fragment.getCurrentAccount()).sendMessage(SendMessagesHelper.SendMessageParams.of(
                        "⭐ Picogram: Sizga Premium berildi! Muddat: " + names[which], userId));
            }
            if (fragment.getParentActivity() != null) {
                Toast.makeText(fragment.getParentActivity(), ok != null ? "Premium berildi"
                        : "Berilmadi: avval Premium sahifasida admin huquqini yoqing", Toast.LENGTH_LONG).show();
            }
        }));
        fragment.showDialog(builder.create());
    }

    /** "Profil bezagi" sahifasi (profil menyusidan). */
    public static PicogramPremiumActivity style() {
        return new PicogramPremiumActivity(STYLE);
    }

    /** "Profil bezagi" sahifasi, darhol "Yozuv" bo'limida. */
    public static PicogramPremiumActivity tagStyle() {
        PicogramPremiumActivity page = new PicogramPremiumActivity(STYLE);
        page.tab = 4;
        return page;
    }

    public PicogramPremiumActivity() {
        this(MAIN);
    }

    private PicogramPremiumActivity(int mode) {
        this.mode = mode;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(mode == ADMIN ? "Premium admin" : mode == STYLE ? "Profil bezagi" : "Picogram Premium");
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
                note("Ulanib bo'lmadi. Internetni tekshiring.");
                button("Qayta urinish", v -> load());
            } else if (mode == ADMIN) {
                showAdmin();
            } else if (mode == STYLE) {
                showStyle(state.until > System.currentTimeMillis());
            } else {
                showUser();
            }
        });
    }

    private static final int GOLD = 0xffd9a520;
    private int tab; // bezak sahifasi: 0 rang, 1 belgi, 2 effekt, 3 halqa

    private void showUser() {
        long me = getUserConfig().getClientUserId();
        boolean owner = PicogramPremium.isOwner(me);
        boolean active = owner || state.until > System.currentTimeMillis();
        long left = (state.until - System.currentTimeMillis()) / 86400000L + 1;

        hero(owner ? "Doimiy faol" : active ? "Faol, " + left + " kun qoldi" : "Ko'proq imkoniyat, o'zingizga xos profil");
        if (!owner && "pending".equals(state.status)) note("So'rovingiz adminda. Javob bot orqali keladi.");
        if (!owner) gold(button(active ? "Muddatni uzaytirish" : "Premium olish", v -> PicogramPremiumSheet.plans(this)));

        LinearLayout profile = section("PROFIL");
        row(profile, "Profil bezagi", "Rang, belgi, effekt, halqa va shaxsiy yozuv", "Ochish",
                v -> presentFragment(new PicogramPremiumActivity(STYLE)));

        row(profile, "Ism yonidagi yozuv", "10 belgigacha, rang-barang va yaltiroq", "Ochish",
                v -> presentFragment(tagStyle()));

        LinearLayout chat = section("CHAT");
        row(chat, "Rasmdagi matn", "Rasm xabari menyusida", null, null);
        row(chat, "Ovozni matnga", "Ovozli xabarni internetsiz o'qing", null, null);
        row(chat, "Tayyor javoblar va raqam nusxalash", "Javoblar yozish panelida, raqam chat menyusida", null, null);
        setting(chat, "Soniyali vaqt", "Masalan, 14:05:32", "seconds", active);
        setting(chat, "Qo'ng'iroqdan oldin so'rash", "Tasodifiy qo'ng'iroqdan saqlaydi", "call", active);

        LinearLayout app = section("ILOVA");
        row(app, "7 ta maxsus ikonka", "Chat sozlamalari, Ilova ikonkasi", null, null);

        if (state.admin) {
            row(section("BOSHQARUV"), "Admin paneli", "Premium berish va olib qo'yish", "Ochish",
                    v -> presentFragment(new PicogramPremiumActivity(ADMIN)));
        } else if (owner) {
            // ega Telegram akkauntidan taniladi, hech narsa kiritish shart emas
            if (!claimed) {
                claimed = true;
                note("Admin paneli yoqilmoqda…");
                PicogramPremium.claimAdmin(currentAccount, state.uid, ok -> AndroidUtilities.runOnUIThread(() -> {
                    if (page != null) load();
                }, ok ? 6000 : 0));
            } else {
                button("Admin panelini qayta yoqish", v -> {
                    claimed = false;
                    load();
                });
            }
        }
    }

    /** Qora fonda oltin logotip: ikkala mavzuda bir xil. */
    private void hero(String status) {
        Context context = page.getContext();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xff2a2110, 0xff0d0b07});
        back.setCornerRadius(AndroidUtilities.dp(24));
        back.setStroke(AndroidUtilities.dp(1), 0x66d9a520);
        card.setBackground(back);
        card.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(28), AndroidUtilities.dp(20), AndroidUtilities.dp(26));
        android.widget.ImageView logo = new android.widget.ImageView(context);
        logo.setImageResource(R.drawable.picogram_premium_gold);
        card.addView(logo, LayoutHelper.createLinear(92, 92));
        TextView title = label("Picogram Premium", 24, 0xfff6dc8f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 0));
        TextView sub = label(status, 14, 0xffb9ad92);
        sub.setGravity(Gravity.CENTER);
        card.addView(sub, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
        add(card);
    }

    private TextView label(String value, int size, int color) {
        TextView view = new TextView(page.getContext());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private LinearLayout section(String title) {
        TextView head = text(title, 12, true);
        head.setTextColor(GOLD);
        head.setLetterSpacing(0.14f);
        head.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(16), 0, 0);
        return group();
    }

    /** Nom, bitta qisqa izoh va o'ngda ixtiyoriy amal. */
    private LinearLayout row(LinearLayout group, String title, String about, String action, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(group.getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(11), AndroidUtilities.dp(16), AndroidUtilities.dp(11));
        LinearLayout texts = new LinearLayout(group.getContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(label(title, 16, Theme.getColor(Theme.key_windowBackgroundWhiteBlackText)));
        texts.addView(label(about, 13, Theme.getColor(Theme.key_windowBackgroundWhiteGrayText)));
        row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        if (action != null) row.addView(label(action, 14, GOLD));
        if (click != null) row.setOnClickListener(click);
        group.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return row;
    }

    private void setting(LinearLayout group, String title, String about, String key, boolean active) {
        android.widget.Switch toggle = new android.widget.Switch(group.getContext());
        toggle.setClickable(false);
        toggle.setChecked(active && PicogramPlus.on(key));
        row(group, title, about, null, v -> {
            if (!active) {
                PicogramPremiumSheet.plans(this);
                return;
            }
            PicogramPlus.put(key, !PicogramPlus.on(key));
            toggle.setChecked(PicogramPlus.on(key));
        }).addView(toggle);
    }

    private void note(String value) {
        TextView view = text(value, 14, false);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        view.setPadding(AndroidUtilities.dp(16), 0, AndroidUtilities.dp(16), 0);
    }

    private void gold(TextView view) {
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xfff6d365, 0xffc8901c});
        back.setCornerRadius(AndroidUtilities.dp(14));
        view.setBackground(back);
        view.setTextColor(0xff241a05);
    }

    private GradientDrawable chip(boolean on) {
        GradientDrawable back = new GradientDrawable();
        back.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        back.setCornerRadius(AndroidUtilities.dp(12));
        if (on) back.setStroke(AndroidUtilities.dp(2), GOLD);
        return back;
    }

    /** Uch ustunli tanlov jadvali. */
    private void grid(LinearLayout box, String[] names, int current, Drawable[] icons, org.telegram.messenger.Utilities.Callback<Integer> pick) {
        TextView[] views = new TextView[names.length];
        LinearLayout line = null;
        for (int i = 0; i < names.length; i++) {
            if (i % 3 == 0) {
                line = new LinearLayout(box.getContext());
                line.setWeightSum(3);
                box.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
            }
            final int index = i;
            TextView view = label(names[i].replace("⭐", "").trim(), 13, Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            view.setGravity(Gravity.CENTER);
            view.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(12), AndroidUtilities.dp(4), AndroidUtilities.dp(12));
            if (icons != null) {
                icons[i].setBounds(0, 0, AndroidUtilities.dp(30), AndroidUtilities.dp(30));
                view.setCompoundDrawables(null, icons[i], null, null);
                view.setCompoundDrawablePadding(AndroidUtilities.dp(6));
            }
            view.setBackground(chip(i == current));
            view.setOnClickListener(v -> {
                for (int k = 0; k < views.length; k++) views[k].setBackground(chip(k == index));
                pick.run(index);
            });
            views[i] = view;
            line.addView(view, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, i % 3 == 2 ? 0 : 8, 0));
        }
    }

    /** Ranglar: 6 ustun, doiralar doim bir xil o'lchamda. */
    private void colors(LinearLayout box, String title, int from, int to, int current, org.telegram.messenger.Utilities.Callback<Integer> pick, java.util.List<View> all) {
        TextView head = label(title, 13, Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        box.addView(head, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 4, 12, 0, 0));
        LinearLayout line = null;
        for (int i = from; i < to; i++) {
            if ((i - from) % 6 == 0) {
                line = new LinearLayout(box.getContext());
                line.setWeightSum(6);
                box.addView(line, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
            }
            final int index = i;
            android.widget.FrameLayout cell = new android.widget.FrameLayout(box.getContext());
            View dot = new View(box.getContext());
            dot.setBackground(dot(i, i == current));
            dot.setContentDescription(PicogramColors.NAMES[i]);
            dot.setTag(i);
            dot.setOnClickListener(v -> {
                for (View other : all) other.setBackground(dot((Integer) other.getTag(), other == v));
                pick.run(index);
            });
            all.add(dot);
            cell.addView(dot, LayoutHelper.createFrame(42, 42, Gravity.CENTER));
            line.addView(cell, LayoutHelper.createLinear(0, 46, 1f));
        }
    }

    /** Profil ko'rinishi: namuna va bitta ochiq bo'lim. Premiumsiz sinab ko'rish mumkin, saqlanmaydi. */
    private void showStyle(boolean premium) {
        final Context context = page.getContext();
        final long me = getUserConfig().getClientUserId();
        // {rang, belgi, effekt, halqa}
        final int[] shown = {PicogramColors.selected(), PicogramColors.badgeStyle(), PicogramColors.effect(), PicogramColors.ring()};
        final Drawable[] ring = {PicogramColors.premiumRing(shown[3])};
        final String[] tag = {PicogramColors.tag(me)};
        final String userName = UserObject.getUserName(getUserConfig().getCurrentUser());

        View preview = new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(Canvas canvas) {
                int w = getWidth(), h = getHeight();
                Path clip = new Path();
                clip.addRoundRect(0, 0, w, h, AndroidUtilities.dp(20), AndroidUtilities.dp(20), Path.Direction.CW);
                canvas.save();
                canvas.clipPath(clip);
                canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                PicogramColors.paintBackground(canvas, w, h, shown[0], !premium || PicogramColors.option(0), shown[2], this);
                int size = AndroidUtilities.dp(84), left = (w - size) / 2, top = AndroidUtilities.dp(22);
                paint.setColor(0xff3b93ee);
                canvas.drawCircle(w / 2f, top + size / 2f, size / 2f, paint);
                paint.setColor(0xffffffff);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextSize(AndroidUtilities.dp(34));
                if (!userName.isEmpty()) {
                    canvas.drawText(userName.substring(0, userName.offsetByCodePoints(0, 1)), w / 2f, top + size / 2f + AndroidUtilities.dp(12), paint);
                }
                if (ring[0] != null) {
                    ring[0].setBounds(left, top, left + size, top + size);
                    ring[0].draw(canvas);
                    postInvalidateOnAnimation();
                }
                paint.setTextSize(AndroidUtilities.dp(19));
                paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                String name = userName.length() > 22 ? userName.substring(0, 22) + "…" : userName;
                float y = top + size + AndroidUtilities.dp(32);
                canvas.drawText(name, w / 2f - AndroidUtilities.dp(12), y, paint);
                PicogramBadges.Icon icon = new PicogramBadges.Icon(shown[1]);
                int x = (int) (w / 2f - AndroidUtilities.dp(12) + paint.measureText(name) / 2f) + AndroidUtilities.dp(5);
                icon.setBounds(x, (int) y - AndroidUtilities.dp(17), x + AndroidUtilities.dp(22), (int) y + AndroidUtilities.dp(5));
                if (PicogramColors.badgeVisible(me)) icon.draw(canvas);
                if (!tag[0].isEmpty()) {
                    PicogramBadges.drawTag(canvas, tag[0], x + AndroidUtilities.dp(27), (int) y - AndroidUtilities.dp(17), AndroidUtilities.dp(22), this);
                }
                canvas.restore();
            }
        };
        page.addView(preview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 170));
        org.telegram.messenger.PicogramCloud.owns(me, "badge", 0, null); // oldindan yuklash

        LinearLayout tabs = new LinearLayout(context);
        add(tabs);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        add(box);
        if (!premium) {
            note("Sinab ko'ring. Saqlash uchun Premium kerak, oddiy ranglar bepul.");
            gold(button("Premium olish", v -> PicogramPremiumSheet.plans(this)));
        }

        final String[] titles = {"Rang", "Belgi", "Effekt", "Halqa", "Yozuv"};
        final TextView[] heads = new TextView[titles.length];
        final Runnable[] fill = {null};
        fill[0] = () -> {
            for (int i = 0; i < heads.length; i++) {
                heads[i].setTextColor(i == tab ? GOLD : Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            }
            box.removeAllViews();
            if (tab == 0) {
                java.util.List<View> all = new java.util.ArrayList<>();
                org.telegram.messenger.Utilities.Callback<Integer> pick = i -> {
                    shown[0] = i;
                    preview.invalidate();
                    if (i < PicogramColors.FIRST_PREMIUM || premium || org.telegram.messenger.PicogramCloud.owns(me, "color", i, null)) PicogramColors.save(i);
                };
                colors(box, "Bepul", 0, PicogramColors.FIRST_PREMIUM, shown[0], pick, all);
                colors(box, "Premium", PicogramColors.FIRST_PREMIUM, PicogramColors.NAMES.length, shown[0], pick, all);
                TextView live = label("", 14, GOLD);
                live.setGravity(Gravity.CENTER);
                live.setPadding(0, AndroidUtilities.dp(16), 0, AndroidUtilities.dp(4));
                Runnable name = () -> live.setText(PicogramColors.OPTIONS[0] + ": " + (PicogramColors.option(0) ? "yoniq" : "o'chiq"));
                name.run();
                live.setOnClickListener(v -> {
                    if (!premium) {
                        PicogramPremiumSheet.plans(this);
                        return;
                    }
                    PicogramColors.toggle(0);
                    name.run();
                    preview.invalidate();
                });
                box.addView(live, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            } else if (tab == 1) {
                android.widget.Switch visible = new android.widget.Switch(context);
                visible.setText("Belgini ko'rsatish");
                visible.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                visible.setChecked(PicogramColors.badgeVisible(me));
                visible.setPadding(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12));
                visible.setOnCheckedChangeListener((v, on) -> {
                    PicogramColors.saveBadgeVisible(on);
                    preview.invalidate();
                });
                box.addView(visible, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                if (PicogramPremium.isOwner(me)) {
                    TextView founder = label("", 15, GOLD);
                    founder.setGravity(Gravity.CENTER);
                    founder.setPadding(0, AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12));
                    Runnable show = () -> founder.setText("Asoschi belgisi: "
                            + (PicogramColors.founderHidden(me) ? "yashirilgan" : "ko'rinadi") + " (bosib o'zgartiring)");
                    show.run();
                    founder.setOnClickListener(v -> {
                        PicogramColors.saveFounderHidden(!PicogramColors.founderHidden(me));
                        show.run();
                    });
                    box.addView(founder, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
                }
                Drawable[] icons = new Drawable[PicogramBadges.STYLES.length];
                for (int i = 0; i < icons.length; i++) icons[i] = new PicogramBadges.Icon(i);
                grid(box, PicogramBadges.STYLES, shown[1], icons, i -> {
                    shown[1] = i;
                    preview.invalidate();
                    if (premium || org.telegram.messenger.PicogramCloud.owns(me, "badge", i, null)) PicogramColors.saveBadgeStyle(i);
                });
            } else if (tab == 2) {
                grid(box, PicogramColors.EFFECTS, shown[2], null, i -> {
                    shown[2] = i;
                    preview.invalidate();
                    if (premium || org.telegram.messenger.PicogramCloud.owns(me, "effect", i, null)) PicogramColors.saveEffect(i);
                });
            } else if (tab == 4) {
                EditText field = new EditText(context);
                field.setHint("10 tagacha harf");
                field.setSingleLine(true);
                field.setGravity(Gravity.CENTER);
                field.setText(PicogramColors.tag(me));
                field.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                field.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
                field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(10),
                        (source, start, end, dest, from, to) -> {
                            for (int i = start; i < end; i++) {
                                char c = source.charAt(i);
                                if (!Character.isLetterOrDigit(c) && c != ' ' && "'‘’ʻʼ`".indexOf(c) < 0) return "";
                            }
                            return null;
                        }});
                field.addTextChangedListener(new android.text.TextWatcher() {
                    @Override
                    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override
                    public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override
                    public void afterTextChanged(android.text.Editable s) {
                        tag[0] = s.toString().trim();
                        preview.invalidate();
                    }
                });
                box.addView(field, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 12));
                TextView save = label("Saqlash", 16, 0);
                save.setGravity(Gravity.CENTER);
                save.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14));
                gold(save);
                save.setOnClickListener(v -> {
                    if (!premium) {
                        PicogramPremiumSheet.plans(this);
                    } else if (!PicogramColors.tagAllowed(tag[0])) {
                        toast("Bu so'zni ishlatib bo'lmaydi");
                    } else {
                        PicogramColors.saveTag(tag[0]);
                        toast(tag[0].isEmpty() ? "Yozuv olib tashlandi" : "Saqlandi");
                    }
                });
                box.addView(save, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            } else {
                grid(box, PicogramColors.RINGS, shown[3], null, i -> {
                    shown[3] = i;
                    ring[0] = PicogramColors.premiumRing(i);
                    preview.invalidate();
                    if (premium || org.telegram.messenger.PicogramCloud.owns(me, "ring", i, null)) PicogramColors.saveRing(i);
                });
            }
        };
        for (int i = 0; i < titles.length; i++) {
            final int index = i;
            heads[i] = label(titles[i], 15, 0);
            heads[i].setGravity(Gravity.CENTER);
            heads[i].setTypeface(Typeface.DEFAULT_BOLD);
            heads[i].setPadding(0, AndroidUtilities.dp(10), 0, AndroidUtilities.dp(10));
            heads[i].setOnClickListener(v -> {
                tab = index;
                fill[0].run();
            });
            tabs.addView(heads[i], LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        }
        fill[0].run();
    }

    private GradientDrawable dot(int index, boolean on) {
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR, PicogramColors.swatch(index));
        back.setShape(GradientDrawable.OVAL);
        if (on) back.setStroke(AndroidUtilities.dp(3), GOLD);
        return back;
    }

    private void showAdmin() {
        text("Qo'lda berish", 18, true);
        EditText id = input("Foydalanuvchi raqami", "", InputType.TYPE_CLASS_NUMBER);
        EditText days = input("Kun (0 = olib qo'yish)", "", InputType.TYPE_CLASS_NUMBER);
        button("Bajarish", v -> {
            if (number(id) <= 0 || days.length() == 0 || number(days) > 36500) {
                toast("Raqam va kunni to'g'ri kiriting");
                return;
            }
            PicogramPremium.grant(number(id), (int) number(days), ok -> toast(ok != null ? "Bajarildi" : "Bajarilmadi"));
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
        view.setGravity(Gravity.CENTER);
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
