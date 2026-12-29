package org.telegram.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.PicogramPremium;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stars.StarsController;

/** Premium: 1) imkoniyatlar, 2) tarif tanlash. */
public class PicogramPremiumSheet {

    private static final int GOLD = 0xffd9a520;

    public static void show(BaseFragment fragment) {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        long me = UserConfig.getInstance(fragment.getCurrentAccount()).getClientUserId();
        if (PicogramPremium.isOwner(me)) { // egaga admin paneli kerak
            fragment.presentFragment(new PicogramPremiumActivity());
            return;
        }
        LinearLayout page = page(context);
        ImageView logo = new ImageView(context);
        logo.setImageResource(R.drawable.picogram_premium_gold);
        page.addView(logo, LayoutHelper.createLinear(110, 110, Gravity.CENTER_HORIZONTAL, 0, 18, 0, 0));
        text(page, "Picogram Premium", 24, true, true, 12);
        boolean active = PicogramPremium.isActive(me);
        long left = active ? (PicogramPremium.until(me) - System.currentTimeMillis()) / 86400000L + 1 : 0;
        text(page, active ? "Faol: " + left + " kun qoldi" : "Obuna bo'ling va qo'shimcha imkoniyatlardan bahramand bo'ling.", 15, false, true, 8);
        feature(page, R.drawable.msg_translate, "Rasmdagi matn", "Aniqlash, nusxalash va tarjima");
        feature(page, R.drawable.pgi_chat, "Nutqni matnga", "Ovozli xabarlarni internetsiz matnga o'giring");
        feature(page, R.drawable.msg_theme, "Profil bezagi", "Rang, belgi, effekt va avatar halqasi");
        feature(page, R.drawable.msg_edit, "Ism yonidagi yozuv", "10 belgigacha, rang-barang va yaltiroq");
        feature(page, R.drawable.msg_fave, "Maxsus ikonkalar", "7 ta qo'shimcha ilova ikonkasi");

        BottomSheet sheet = sheet(context, page);
        button(page, active ? "Muddatni uzaytirish" : "Davom etish", v -> {
            sheet.dismiss();
            plans(fragment);
        });
        if (active) {
            link(page, "Profilni bezash", v -> {
                sheet.dismiss();
                fragment.presentFragment(PicogramPremiumActivity.style());
            });
        }
        fragment.showDialog(sheet);
        PicogramPremium.load(me, state -> {
            if (state != null && state.admin) {
                link(page, "Admin paneli", v -> {
                    sheet.dismiss();
                    fragment.presentFragment(new PicogramPremiumActivity());
                });
            }
        });
    }

    static void plans(BaseFragment fragment) {
        Context context = fragment.getParentActivity();
        if (context == null) return;
        int account = fragment.getCurrentAccount();
        long me = UserConfig.getInstance(account).getClientUserId();
        LinearLayout page = page(context);
        text(page, "Obuna rejalari", 22, true, true, 22);
        text(page, "Rejani tanlang va \"Obuna bo'lish\" tugmasini bosing.", 14, false, true, 8);

        final int[] selected = {1};
        final boolean stars = PicogramPremium.starsEnabled();
        final boolean[] busy = {false};
        TextView[] dots = new TextView[4];
        TextView[] prices = new TextView[4];
        TextView[] months = new TextView[3]; // Telegram Premium muddati: PLANS[3..5]
        final int[] combo = {3};
        final TextView[] buy = {null}, ask = {null};
        Runnable update = () -> {
            for (int i = 0; i < dots.length; i++) {
                boolean on = i == Math.min(selected[0], 3);
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(on ? GOLD : 0);
                circle.setStroke(AndroidUtilities.dp(2), on ? GOLD : Theme.getColor(Theme.key_dialogTextHint));
                dots[i].setBackground(circle);
                dots[i].setText(on ? "✓" : "");
                prices[i].setText(PicogramPremium.STARS[i == 3 ? combo[0] : i] + " ⭐");
            }
            for (int i = 0; i < months.length; i++) {
                if (months[i] == null) continue;
                GradientDrawable chip = new GradientDrawable();
                chip.setCornerRadius(AndroidUtilities.dp(14));
                boolean on = selected[0] == i + 3;
                chip.setColor(on ? 0x33d9a520 : 0);
                chip.setStroke(AndroidUtilities.dp(1), combo[0] == i + 3 ? GOLD : Theme.getColor(Theme.key_dialogTextHint));
                months[i].setBackground(chip);
            }
            buy[0].setText(stars ? "Obuna bo'lish (" + PicogramPremium.STARS[selected[0]] + " ⭐)" : "So'rov yuborish");
            ask[0].setVisibility(stars && selected[0] < 3 ? View.VISIBLE : View.GONE);
        };

        for (int i = 0; i < 4; i++) {
            final int index = i;
            if (!stars && i == 3) { // Telegram Premium faqat Stars bilan
                dots[i] = new TextView(context);
                prices[i] = new TextView(context);
                continue;
            }
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, AndroidUtilities.dp(9), 0, AndroidUtilities.dp(9));
            dots[i] = new TextView(context);
            dots[i].setGravity(Gravity.CENTER);
            dots[i].setTextColor(0xffffffff);
            row.addView(dots[i], LayoutHelper.createLinear(24, 24, 0, 0, 14, 0));
            ImageView icon = new ImageView(context);
            icon.setImageResource(i == 3 ? R.drawable.pgi_star : R.drawable.picogram_premium_gold);
            if (i == 3) icon.setColorFilter(0xff9b6bf2);
            row.addView(icon, LayoutHelper.createLinear(36, 36, 0, 0, 12, 0));
            TextView name = new TextView(context);
            name.setText(i == 3 ? "Picogram + Telegram Premium" : "Picogram Premium\nMuddati: " + PicogramPremium.TITLES[i]);
            name.setTextSize(15);
            name.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            row.addView(name, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
            prices[i] = new TextView(context);
            prices[i].setTextSize(14);
            prices[i].setTextColor(Theme.getColor(Theme.key_dialogTextHint));
            row.addView(prices[i], LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            row.setOnClickListener(v -> {
                selected[0] = index == 3 ? combo[0] : index;
                update.run();
            });
            page.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));
        }

        if (stars) {
            LinearLayout chips = new LinearLayout(context);
            final String[] names = {"3 oy", "6 oy", "12 oy"};
            for (int i = 0; i < names.length; i++) {
                final int plan = i + 3;
                months[i] = new TextView(context);
                months[i].setText(names[i]);
                months[i].setTextSize(13);
                months[i].setGravity(Gravity.CENTER);
                months[i].setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
                months[i].setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(6));
                months[i].setOnClickListener(v -> {
                    selected[0] = combo[0] = plan;
                    update.run();
                });
                chips.addView(months[i], LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, i < 2 ? 8 : 0, 0));
            }
            page.addView(chips, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 38, 0, 0, 0));
        }

        BottomSheet sheet = sheet(context, page);
        buy[0] = button(page, "", v -> {
            if (busy[0]) return;
            busy[0] = true;
            if (stars) pay(account, me, selected[0], busy, sheet);
            else request(account, selected[0], busy, sheet);
        });
        ask[0] = link(page, "Stars yo'qmi? Admindan so'rash", v -> {
            if (busy[0]) return;
            busy[0] = true;
            request(account, selected[0], busy, sheet);
        });
        update.run();
        fragment.showDialog(sheet);
        PicogramPremium.load(me, state -> update.run()); // joriy narxlar
    }

    private static void request(int account, int plan, boolean[] busy, BottomSheet sheet) {
        if (!PicogramPremium.botEnabled()) {
            busy[0] = false;
            toast("Bu usul hozircha ishlamayapti");
            return;
        }
        PicogramPremium.requestAdmin(account, PicogramPremium.PLANS[plan], ok -> {
            busy[0] = false;
            if (ok) sheet.dismiss();
            toast(ok ? "So'rov yuborildi. Javob bot orqali keladi." : "Botga ulanib bo'lmadi");
        });
    }

    /** Telegramning to'lov oynasi shu yerda ochiladi, bot chatiga kirilmaydi. */
    private static void pay(int account, long me, int plan, boolean[] busy, BottomSheet sheet) {
        toast("Kutib turing…");
        PicogramPremium.invoice(me, PicogramPremium.PLANS[plan], url -> {
            if (url == null) {
                busy[0] = false;
                toast("Stars hisobini ochib bo'lmadi");
                return;
            }
            TLRPC.TL_inputInvoiceSlug invoice = new TLRPC.TL_inputInvoiceSlug();
            int dollar = url.lastIndexOf('$');
            invoice.slug = url.substring(dollar >= 0 ? dollar + 1 : url.lastIndexOf('/') + 1);
            TLRPC.TL_payments_getPaymentForm request = new TLRPC.TL_payments_getPaymentForm();
            request.invoice = invoice;
            ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                busy[0] = false;
                if (!(response instanceof TLRPC.TL_payments_paymentFormStars)) {
                    toast("To'lov oynasini ochib bo'lmadi");
                    return;
                }
                sheet.dismiss();
                StarsController.getInstance(account).openPaymentForm(null, invoice, (TLRPC.TL_payments_paymentFormStars) response, () -> {}, status -> {
                    if ("paid".equals(status)) {
                        AndroidUtilities.runOnUIThread(() -> PicogramPremium.load(me, state -> {}), 4000);
                    }
                });
            }));
        });
    }

    private static void toast(String value) {
        Toast.makeText(org.telegram.messenger.ApplicationLoader.applicationContext, value, Toast.LENGTH_LONG).show();
    }

    private static LinearLayout page(Context context) {
        LinearLayout page = new LinearLayout(context);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(AndroidUtilities.dp(20), 0, AndroidUtilities.dp(20), AndroidUtilities.dp(12));
        return page;
    }

    private static BottomSheet sheet(Context context, LinearLayout page) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(context);
        scroll.addView(page);
        BottomSheet.Builder builder = new BottomSheet.Builder(context);
        builder.setCustomView(scroll);
        return builder.create();
    }

    private static TextView text(LinearLayout page, String value, int size, boolean bold, boolean center, int top) {
        TextView view = new TextView(page.getContext());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        if (center) view.setGravity(Gravity.CENTER);
        page.addView(view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, top, 0, 0));
        return view;
    }

    private static void feature(LinearLayout page, int res, String title, String about) {
        Context context = page.getContext();
        LinearLayout row = new LinearLayout(context);
        ImageView icon = new ImageView(context);
        icon.setImageResource(res);
        icon.setColorFilter(Theme.getColor(Theme.key_dialogTextBlack));
        row.addView(icon, LayoutHelper.createLinear(28, 28, 0, 2, 16, 0));
        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        text(texts, title, 15, true, false, 0);
        text(texts, about, 13, false, false, 2).setTextColor(Theme.getColor(Theme.key_dialogTextHint));
        row.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        page.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 0));
    }

    private static TextView button(LinearLayout page, String value, View.OnClickListener click) {
        TextView view = text(page, value, 16, true, true, 20);
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xfff6d365, 0xffc8901c});
        back.setCornerRadius(AndroidUtilities.dp(10));
        view.setBackground(back);
        view.setTextColor(0xff241a05);
        view.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14));
        view.setOnClickListener(click);
        return view;
    }

    private static TextView link(LinearLayout page, String value, View.OnClickListener click) {
        TextView view = text(page, value, 14, false, true, 6);
        view.setTextColor(Theme.getColor(Theme.key_dialogTextHint));
        view.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8));
        view.setOnClickListener(click);
        return view;
    }
}
