package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

/** Chatlar ro'yxatidagi mahalliy "Reels bot" kartochkasi (Telegram serveriga bormaydi). */
public class PicogramReelsCard extends RecyclerView.ItemDecoration implements RecyclerView.OnItemTouchListener {

    private final BaseFragment fragment;
    private final RecyclerView list;
    private final int folder;
    private final Rect card = new Rect();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final GestureDetector gestures;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("picogram_reels", Context.MODE_PRIVATE);
    }

    public static void attach(BaseFragment fragment, View view) {
        if (view == null) return;
        view.post(() -> scan(fragment, view));
    }

    private static void scan(BaseFragment fragment, View view) {
        if (view instanceof org.telegram.ui.Components.RecyclerListView) {
            RecyclerView list = (RecyclerView) view;
            if (list.getTag(R.id.picogram_reels) == null) {
                PicogramReelsCard card = new PicogramReelsCard(fragment, list);
                list.setTag(R.id.picogram_reels, card);
                list.addItemDecoration(card);
                list.addOnItemTouchListener(card);
            } else {
                list.invalidateItemDecorations();
            }
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) scan(fragment, group.getChildAt(i));
        }
    }

    private PicogramReelsCard(BaseFragment fragment, RecyclerView list) {
        this.fragment = fragment;
        this.list = list;
        folder = fragment.getArguments() == null ? 0 : fragment.getArguments().getInt("folderId", 0);
        gestures = new GestureDetector(list.getContext(), new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                fragment.presentFragment(new org.telegram.ui.PicogramReelsActivity());
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                menu();
            }
        });
    }

    /** Kartochka qaysi qator ustida turadi; bu ro'yxatda ko'rinmasa -1. */
    private int position() {
        if (prefs().getBoolean("archived", false) != (folder == 1)) return -1;
        MessagesController controller = MessagesController.getInstance(fragment.getCurrentAccount());
        int pos = folder == 0 && !controller.getDialogs(1).isEmpty() ? 1 : 0;
        if (!prefs().getBoolean("pinned", true)) {
            // qadalganlar ro'yxat boshida turadi: har kadrda hamma chatni aylanmaymiz
            for (TLRPC.Dialog d : controller.getDialogs(folder)) {
                if (d instanceof TLRPC.TL_dialogFolder) continue;
                if (!d.pinned) break;
                pos++;
            }
        }
        return pos;
    }

    @Override
    public void getItemOffsets(Rect out, View view, RecyclerView parent, RecyclerView.State state) {
        int pos = position();
        if (pos >= 0 && parent.getChildAdapterPosition(view) == pos && view instanceof org.telegram.ui.Cells.DialogCell) {
            out.top = AndroidUtilities.dp(72);
        }
    }

    @Override
    public void onDraw(Canvas canvas, RecyclerView parent, RecyclerView.State state) {
        card.setEmpty();
        int pos = position();
        if (pos < 0) return;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (parent.getChildAdapterPosition(child) != pos || !(child instanceof org.telegram.ui.Cells.DialogCell)) continue;
            int top = (int) (child.getTop() + child.getTranslationY()) - AndroidUtilities.dp(72);
            card.set(0, top, parent.getWidth(), top + AndroidUtilities.dp(72));
            paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            canvas.drawRect(card, paint);
            paint.setColor(0xff7b3ff2);
            float cy = card.exactCenterY();
            canvas.drawCircle(AndroidUtilities.dp(38), cy, AndroidUtilities.dp(27), paint);
            paint.setColor(0xffffffff);
            paint.setTextSize(AndroidUtilities.dp(22));
            canvas.drawText("▶", AndroidUtilities.dp(31), cy + AndroidUtilities.dp(8), paint);
            paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            paint.setTextSize(AndroidUtilities.dp(16));
            paint.setFakeBoldText(true);
            canvas.drawText(prefs().getBoolean("pinned", true) ? "Reels bot  📌" : "Reels bot", AndroidUtilities.dp(76), cy - AndroidUtilities.dp(4), paint);
            paint.setFakeBoldText(false);
            paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            paint.setTextSize(AndroidUtilities.dp(14));
            canvas.drawText("Reels havolasini yuboring", AndroidUtilities.dp(76), cy + AndroidUtilities.dp(18), paint);
        }
    }

    private void menu() {
        boolean pinned = prefs().getBoolean("pinned", true);
        boolean archived = folder == 1;
        CharSequence[] items = {pinned ? "Pindan olish" : "Pin qilish", archived ? "Arxivdan chiqarish" : "Arxivlash"};
        AlertDialog.Builder b = new AlertDialog.Builder(list.getContext());
        b.setTitle("Reels bot");
        b.setItems(items, (dialog, which) -> {
            if (which == 0) {
                prefs().edit().putBoolean("pinned", !pinned).apply();
            } else if (!archived && MessagesController.getInstance(fragment.getCurrentAccount()).getDialogs(1).isEmpty()) {
                // bo'sh arxiv ro'yxatda ko'rinmaydi: kartochka yo'qolib qolmasin
                android.widget.Toast.makeText(list.getContext(), "Avval arxivga biror chat qo'shing", android.widget.Toast.LENGTH_LONG).show();
                return;
            } else {
                prefs().edit().putBoolean("archived", !archived).apply();
            }
            list.invalidateItemDecorations();
        });
        fragment.showDialog(b.create());
    }

    @Override
    public boolean onInterceptTouchEvent(RecyclerView rv, MotionEvent e) {
        boolean hit = e.getActionMasked() == MotionEvent.ACTION_DOWN && card.contains((int) e.getX(), (int) e.getY());
        if (hit) gestures.onTouchEvent(e);
        return hit;
    }

    @Override
    public void onTouchEvent(RecyclerView rv, MotionEvent e) {
        gestures.onTouchEvent(e);
    }

    @Override
    public void onRequestDisallowInterceptTouchEvent(boolean disallow) {
    }
}
