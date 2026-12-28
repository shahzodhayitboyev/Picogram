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

    private void toggle(LinearLayout group, int res, int color, String title, String about, String key, boolean active) {
        TextCheckCell cell = new TextCheckCell(group.getContext());
        cell.setTextAndValueAndCheck(title, about, active && PicogramPlus.on(key), true, true);
        cell.setOnClickListener(v -> {
            if (!active) {
                toast("Bu Premium bilan ochiladi");
                return;
            }
            PicogramPlus.put(key, !PicogramPlus.on(key));
            cell.setChecked(PicogramPlus.on(key));
        });
        LinearLayout row = new LinearLayout(group.getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(badge(group.getContext(), res, color), LayoutHelper.createLinear(42, 42, 14, 0, 0, 0));
        row.addView(cell, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        group.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    /** Rangli kvadrat ichidagi ikonka. */
    private View badge(Context context, int res, int color) {
        android.widget.ImageView image = PicogramIcons.view(context, res, color);
        image.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10));
        GradientDrawable back = new GradientDrawable();
        back.setColor((color & 0x00ffffff) | 0x2a000000);
        back.setCornerRadius(AndroidUtilities.dp(12));
        image.setBackground(back);
        return image;
    }

    private void icon(TextView view, int res) {
        view.setText(PicogramIcons.text(view.getContext(), res, view.getText()));
    }

    /** Chat menyusidan: Premium berish va foydalanuvchiga xabar yuborish. */
    public static void grantFromChat(BaseFragment fragment, long userId) {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        final String[] names = {"7 kun", "30 kun", "365 kun", "Cheksiz"};
        final int[] days = {7, 30, 365, 36500};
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

    private void showUser() {
        long me = getUserConfig().getClientUserId();
        boolean owner = PicogramPremium.isOwner(me);
        boolean active = owner || state.until > System.currentTimeMillis();

        hero(owner, active);

        if (!owner && "pending".equals(state.status)) {
            note("So'rovingiz adminga yetib bordi. Javob bot orqali keladi.");
            icon(button("Tekshirib ko'rish", v -> load()), R.drawable.pgi_refresh);
        } else if (!owner && "rejected".equals(state.status)) {
            note("Oxirgi so'rov qabul qilinmadi. Qayta urinib ko'rishingiz mumkin.");
        }

        icon(heading("Profilingizni bezang"), R.drawable.pgi_sparkle);
        LinearLayout looks = group();
        feature(looks, R.drawable.pgi_sparkle, 0xff8e2de2, "Ism yonida belgi", "Toj, olmos, chaqmoq va yana 5 xil");
        feature(looks, R.drawable.pgi_snow, 0xff2f61eb, "Jonli fon", "Qor, yulduz, yurak, kometa yog'ib turadi");
        feature(looks, R.drawable.pgi_ring, 0xffff7a18, "Avatar halqasi", "Olov, olmos, yulduzli orbita va boshqalar");
        gradient(button(active ? "Bezaklarni tanlash  →" : "Bepul sinab ko'rish  →",
                v -> presentFragment(new PicogramPremiumActivity(STYLE))));

        icon(heading("Chatda qulaylik"), R.drawable.pgi_chat);
        LinearLayout tools = group();
        feature(tools, R.drawable.pgi_chat, 0xff22b573, "Tayyor javoblar", "Chatda ⋮ tugmasini bosing va javobni tanlang");
        feature(tools, R.drawable.pgi_hash, 0xff5b6ee1, "Raqamni nusxalash", "Chatda ⋮ tugmasini bosing → Raqamni nusxalash");
        toggle(tools, R.drawable.pgi_clock, 0xffff7a18, "Soniyali vaqt", "Xabar vaqti 14:05:32 ko'rinishida", "seconds", active);
        toggle(tools, R.drawable.pgi_phone, 0xff22b573, "Qo'ng'iroqdan oldin so'rash", "Adashib qo'ng'iroq qilib yubormaysiz", "call", active);

        if (!owner) {
            icon(heading(active ? "Muddatni uzaytirish" : "Premiumni yoqish"), active ? R.drawable.pgi_clock : R.drawable.pgi_star);
            boolean stars = PicogramPremium.starsEnabled();
            if (stars) {
                option(R.drawable.pgi_star, "Stars bilan", "To'laysiz va darhol yoqiladi", method == 1, v -> choose(1));
                if (method == 1) showStars();
            }
            option(R.drawable.pgi_person, "Admindan so'rash", "So'rov yuborasiz, admin javob beradi", method == 2, v -> choose(2));
            if (method == 2) showAskAdmin();
        }

        if (state.admin) {
            heading("Boshqaruv");
            icon(button("Admin paneli", v -> presentFragment(new PicogramPremiumActivity(ADMIN))), R.drawable.pgi_shield);
        } else if (owner) {
            // ega Telegram akkauntidan taniladi, hech narsa kiritish shart emas
            if (!claimed) {
                claimed = true;
                note("Admin paneli yoqilmoqda…");
                PicogramPremium.claimAdmin(currentAccount, state.uid, ok -> AndroidUtilities.runOnUIThread(() -> {
                    if (page != null) load();
                }, ok ? 6000 : 0));
            } else {
                note("Admin paneli hali yoqilmadi. Birozdan keyin qayta urinib ko'ring.");
                TextView retry = button("Qayta urinish", v -> {
                    claimed = false;
                    load();
                });
                icon(retry, R.drawable.pgi_refresh);
            }
        }
    }

    /** Yuqoridagi katta rangli karta. */
    private void hero(boolean owner, boolean active) {
        LinearLayout card = new LinearLayout(page.getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(gradientBack(22));
        card.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(22), AndroidUtilities.dp(20), AndroidUtilities.dp(22));

        card.addView(PicogramIcons.view(card.getContext(), R.drawable.pgi_crown, 0xffffffff), LayoutHelper.createLinear(64, 64));
        line(card, "Picogram Premium", 24, true, 4);
        line(card, active ? "Hammasi ochiq. Zavqlaning!" : "Profilingiz boshqalardan ajralib tursin", 15, false, 6);

        long left = (state.until - System.currentTimeMillis()) / 86400000L + 1;
        TextView pill = line(card, owner ? "Doimiy faol" : active ? "Faol · " + left + " kun qoldi" : "Hali yoqilmagan", 14, true, 14);
        GradientDrawable back = new GradientDrawable();
        back.setColor(0x33ffffff);
        back.setCornerRadius(AndroidUtilities.dp(20));
        icon(pill, active ? R.drawable.pgi_check : R.drawable.pgi_lock);
        pill.setBackground(back);
        pill.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(7), AndroidUtilities.dp(16), AndroidUtilities.dp(7));
        add(card);
    }

    private TextView line(LinearLayout parent, String value, int size, boolean bold, int top) {
        TextView view = new TextView(parent.getContext());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(0xffffffff);
        view.setGravity(Gravity.CENTER);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        parent.addView(view, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, top, 0, 0));
        return view;
    }

    /** Bitta imkoniyat: rangli belgi, nom va qisqa izoh. */
    private void feature(LinearLayout group, int res, int color, String title, String about) {
        Context context = group.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));

        row.addView(badge(context, res, color), LayoutHelper.createLinear(42, 42, 0, 0, 14, 0));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(context);
        name.setText(title);
        name.setTextSize(16);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        texts.addView(name);
        TextView sub = new TextView(context);
        sub.setText(about);
        sub.setTextSize(13);
        sub.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        texts.addView(sub);
        row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        group.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private void note(String value) {
        TextView view = text(value, 14, false);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        view.setPadding(AndroidUtilities.dp(6), 0, AndroidUtilities.dp(6), 0);
    }

    private GradientDrawable gradientBack(int radius) {
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xff2f61eb, 0xff8e2de2});
        back.setCornerRadius(AndroidUtilities.dp(radius));
        return back;
    }

    private void gradient(TextView view) {
        view.setBackground(gradientBack(14));
        view.setTextColor(0xffffffff);
    }

    /** Ikki qatorli tanlov kartasi; tanlangani ko'k hoshiyali. */
    private void option(int res, String title, String about, boolean selected, View.OnClickListener click) {
        TextView view = button(title + "\n" + about, click);
        android.text.SpannableStringBuilder value = PicogramIcons.text(view.getContext(), res, title + "\n" + about);
        value.setSpan(new RelativeSizeSpan(0.82f), title.length() + 3, value.length(), 0);
        value.setSpan(new ForegroundColorSpan(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText)), title.length() + 3, value.length(), 0);
        view.setText(value);
        view.setBackground(chip(selected));
    }

    private void showStars() {
        int best = 0;
        for (int i = 1; i < PicogramPremium.PLANS.length; i++) {
            if ((long) PicogramPremium.STARS[i] * PicogramPremium.DAYS[best] < (long) PicogramPremium.STARS[best] * PicogramPremium.DAYS[i]) best = i;
        }
        for (int i = 0; i < PicogramPremium.PLANS.length; i++) {
            final int plan = i;
            TextView view = button(PicogramPremium.TITLES[i] + "  ·  " + PicogramPremium.STARS[i] + " Stars"
                    + (i == best ? "  ·  Eng tejamkor" : ""), v -> buyStars(plan));
            icon(view, R.drawable.pgi_star);
            if (i == best) gradient(view);
        }
    }

    private void buyStars(int plan) {
        if (busy) return;
        busy = true;
        toast("Kutib turing…");
        PicogramPremium.invoice(getUserConfig().getClientUserId(), PicogramPremium.PLANS[plan], url -> {
            if (url == null || page == null) {
                busy = false;
                toast("Stars hisobini ochib bo'lmadi");
                return;
            }
            // Telegramning o'z to'lov oynasi ilova ichida ochiladi
            TLRPC.TL_inputInvoiceSlug invoice = new TLRPC.TL_inputInvoiceSlug();
            int dollar = url.lastIndexOf('$');
            invoice.slug = url.substring(dollar >= 0 ? dollar + 1 : url.lastIndexOf('/') + 1);
            TLRPC.TL_payments_getPaymentForm request = new TLRPC.TL_payments_getPaymentForm();
            request.invoice = invoice;
            ConnectionsManager.getInstance(currentAccount).sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                busy = false;
                if (page == null) return;
                if (!(response instanceof TLRPC.TL_payments_paymentFormStars)) {
                    toast("To'lov oynasini ochib bo'lmadi");
                    return;
                }
                StarsController.getInstance(currentAccount).openPaymentForm(null, invoice, (TLRPC.TL_payments_paymentFormStars) response, () -> {}, status -> {
                    if ("paid".equals(status)) {
                        AndroidUtilities.runOnUIThread(() -> {
                            if (page != null) load();
                        }, 4000);
                    }
                });
            }));
        });
    }

    private void choose(int value) {
        method = method == value ? 0 : value;
        // internetdan qayta yuklamasdan, faqat sahifani qayta chizadi
        page.removeAllViews();
        showUser();
    }

    private void showAskAdmin() {
        if (!PicogramPremium.botEnabled()) {
            note("Bu usul hozircha ishlamayapti");
            return;
        }
        note("Necha kunlik kerak? So'rov bot orqali adminga boradi.");
        for (int i = 0; i < PicogramPremium.PLANS.length; i++) {
            final int plan = i;
            button(PicogramPremium.TITLES[i] + "  ·  so'rash", v -> askAdmin(plan));
        }
    }

    private void askAdmin(int plan) {
        if (busy) return;
        busy = true;
        toast("So'rov yuborilmoqda…");
        PicogramPremium.requestAdmin(currentAccount, PicogramPremium.PLANS[plan], ok -> {
            if (!ok) {
                busy = false;
                toast("Botga ulanib bo'lmadi");
                return;
            }
            // bot so'rovni yozib ulgurishi uchun biroz kutiladi
            AndroidUtilities.runOnUIThread(() -> {
                busy = false;
                method = 0;
                if (page != null) load();
            }, 4000);
        });
    }

    private interface Pick {
        void run(int index);
    }

    /** Gorizontal tanlov qatori; tanlangani ko'k hoshiya bilan belgilanadi. */
    private void chips(String title, String[] names, int current, Drawable[] icons, Pick pick) {
        heading(title);
        HorizontalScrollView scroll = new HorizontalScrollView(page.getContext());
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(page.getContext());
        scroll.addView(row);
        add(scroll);
        TextView[] views = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            TextView view = new TextView(page.getContext());
            view.setText(names[i]);
            view.setTextSize(13);
            view.setGravity(Gravity.CENTER);
            view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            view.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(14), AndroidUtilities.dp(10));
            if (icons != null) {
                icons[i].setBounds(0, 0, AndroidUtilities.dp(32), AndroidUtilities.dp(32));
                view.setCompoundDrawables(null, icons[i], null, null);
                view.setCompoundDrawablePadding(AndroidUtilities.dp(4));
            }
            view.setBackground(chip(i == current));
            view.setOnClickListener(v -> {
                for (int k = 0; k < views.length; k++) views[k].setBackground(chip(k == index));
                pick.run(index);
            });
            views[i] = view;
            row.addView(view, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        }
    }

    private GradientDrawable chip(boolean on) {
        GradientDrawable back = new GradientDrawable();
        back.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        back.setCornerRadius(AndroidUtilities.dp(14));
        if (on) back.setStroke(AndroidUtilities.dp(2), 0xff2f61eb);
        return back;
    }

    /** Profil ko'rinishi: jonli namuna va tanlovlar. Premiumsiz sinab ko'rish mumkin, saqlanmaydi. */
    private void showStyle(boolean premium) {
        final Context context = page.getContext();
        // {rang, belgi, effekt, halqa}
        final int[] shown = {PicogramColors.selected(), PicogramColors.badgeStyle(), PicogramColors.effect(), PicogramColors.ring()};
        final Drawable[] ring = {PicogramColors.premiumRing(shown[3])};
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

                int size = AndroidUtilities.dp(96), left = (w - size) / 2, top = AndroidUtilities.dp(28);
                paint.setColor(0xff3b93ee);
                canvas.drawCircle(w / 2f, top + size / 2f, size / 2f, paint);
                paint.setColor(0xffffffff);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextSize(AndroidUtilities.dp(38));
                if (!userName.isEmpty()) {
                    canvas.drawText(userName.substring(0, userName.offsetByCodePoints(0, 1)), w / 2f, top + size / 2f + AndroidUtilities.dp(13), paint);
                }
                if (ring[0] != null) {
                    ring[0].setBounds(left, top, left + size, top + size);
                    ring[0].draw(canvas);
                    postInvalidateOnAnimation();
                }

                paint.setTextSize(AndroidUtilities.dp(20));
                paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
                String name = userName.length() > 22 ? userName.substring(0, 22) + "…" : userName;
                float y = top + size + AndroidUtilities.dp(36);
                float nameWidth = paint.measureText(name);
                canvas.drawText(name, w / 2f - AndroidUtilities.dp(12), y, paint);
                PicogramBadges.Icon icon = new PicogramBadges.Icon(shown[1]);
                int x = (int) (w / 2f - AndroidUtilities.dp(12) + nameWidth / 2f) + AndroidUtilities.dp(5);
                icon.setBounds(x, (int) y - AndroidUtilities.dp(17), x + AndroidUtilities.dp(22), (int) y + AndroidUtilities.dp(5));
                icon.draw(canvas);
                canvas.restore();
            }
        };
        page.addView(preview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 200, 0, 0, 0, 0));
        if (!premium) text("Sinab ko'ring: saqlash uchun Premium yoki Store'dan xarid kerak (oddiy ranglar bepul).", 14, false);

        org.telegram.messenger.PicogramCloud.owns(getUserConfig().getClientUserId(), "badge", 0, null); // oldindan yuklash
        heading("Fon rangi");
        TextView name = text(PicogramColors.NAMES[shown[0]], 14, false);
        TextView[] dots = new TextView[PicogramColors.NAMES.length];
        LinearLayout row = null;
        for (int i = 0; i < dots.length; i++) {
            if (i % 6 == 0) {
                row = new LinearLayout(context);
                row.setWeightSum(1f); // oxirgi qatordagi doiralar cho'zilib ketmasin
                add(row);
            }
            final int index = i;
            TextView dot = new TextView(context);
            dot.setGravity(Gravity.CENTER);
            dot.setTextColor(0xffffffff);
            dot.setBackground(dot(i, i == shown[0]));
            dot.setText(i >= PicogramColors.FIRST_PREMIUM || i == 0
                    ? PicogramIcons.text(context, i == 0 ? R.drawable.pgi_close : R.drawable.pgi_star, "") : "");
            dot.setContentDescription(PicogramColors.NAMES[i]);
            dot.setOnClickListener(v -> {
                for (int k = 0; k < dots.length; k++) dots[k].setBackground(dot(k, k == index));
                shown[0] = index;
                name.setText(PicogramColors.NAMES[index]);
                preview.invalidate();
                if (index < PicogramColors.FIRST_PREMIUM || premium || org.telegram.messenger.PicogramCloud.owns(getUserConfig().getClientUserId(), "color", index, null)) PicogramColors.save(index);
            });
            dots[i] = dot;
            row.addView(dot, LayoutHelper.createLinear(44, 44, 1f / 6, Gravity.CENTER, 3, 0, 3, 0));
        }

        Drawable[] icons = new Drawable[PicogramBadges.STYLES.length];
        for (int i = 0; i < icons.length; i++) icons[i] = new PicogramBadges.Icon(i);
        chips("Ism yonidagi belgi", PicogramBadges.STYLES, shown[1], icons, index -> {
            shown[1] = index;
            preview.invalidate();
            if (premium || org.telegram.messenger.PicogramCloud.owns(getUserConfig().getClientUserId(), "badge", index, null)) PicogramColors.saveBadgeStyle(index);
        });
        chips("Effekt", PicogramColors.EFFECTS, shown[2], null, index -> {
            shown[2] = index;
            preview.invalidate();
            if (premium || org.telegram.messenger.PicogramCloud.owns(getUserConfig().getClientUserId(), "effect", index, null)) PicogramColors.saveEffect(index);
        });
        chips("Avatar halqasi", PicogramColors.RINGS, shown[3], null, index -> {
            shown[3] = index;
            ring[0] = PicogramColors.premiumRing(index);
            preview.invalidate();
            if (premium || org.telegram.messenger.PicogramCloud.owns(getUserConfig().getClientUserId(), "ring", index, null)) PicogramColors.saveRing(index);
        });

        TextView live = button("", null);
        live.setText(PicogramColors.OPTIONS[0] + ": " + (PicogramColors.option(0) ? "yoniq" : "o'chiq"));
        live.setOnClickListener(v -> {
            if (!premium) {
                toast("Premium kerak");
                return;
            }
            PicogramColors.toggle(0);
            live.setText(PicogramColors.OPTIONS[0] + ": " + (PicogramColors.option(0) ? "yoniq" : "o'chiq"));
            preview.invalidate();
        });
    }

    private GradientDrawable dot(int index, boolean on) {
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR, PicogramColors.swatch(index));
        back.setShape(GradientDrawable.OVAL);
        if (on) back.setStroke(AndroidUtilities.dp(3), Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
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
