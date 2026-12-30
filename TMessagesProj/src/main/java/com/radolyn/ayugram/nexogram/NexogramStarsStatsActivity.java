package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.radolyn.ayugram.nexogram.NexogramStarsStatsMath.Category;
import com.radolyn.ayugram.nexogram.NexogramStarsStatsMath.Entry;
import com.radolyn.ayugram.nexogram.NexogramStarsStatsMath.Summary;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Stars Stats (#1381): aggregates Telegram Stars transactions by category & month
 * using Telegram's native TL_payments_getStarsTransactions API.
 */
public final class NexogramStarsStatsActivity extends BaseFragment {

    private LinearLayout content;
    private boolean destroyed;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(false);
        actionBar.setTitle("Статистика Stars");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        int bg = Theme.getColor(Theme.key_windowBackgroundGray);
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(bg);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(24));
        scroll.addView(content, -1, -2);
        fragmentView = scroll;

        showLoading(context);
        fetchTransactions("", new ArrayList<>(), 0);
        return scroll;
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        super.onFragmentDestroy();
    }

    private void showLoading(Context ctx) {
        content.removeAllViews();
        int accent = 0xFFD99B26;
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(20), dp(48), dp(20), dp(48));
        FrameLayout badge = NexogramExpressive.animatedBadge(
                ctx, NexogramConfig.getExpressiveShape(), 64,
                ColorUtils.setAlphaComponent(accent, 36),
                R.raw.nexogram_me_wavy_spinner, 38, accent);
        box.addView(badge, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView tv = makeText(ctx, "Загружаю транзакции Stars…", 14.5f, false,
                Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        tv.setPadding(0, dp(12), 0, 0);
        box.addView(tv, new LinearLayout.LayoutParams(-2, -2));
        content.addView(box, -1, -2);
    }

    private void fetchTransactions(String offset, List<Entry> collected, int pages) {
        TL_stars.TL_payments_getStarsTransactions req = new TL_stars.TL_payments_getStarsTransactions();
        req.peer = new TLRPC.TL_inputPeerSelf();
        req.offset = offset == null ? "" : offset;
        req.limit = 100;
        ConnectionsManager.getInstance(currentAccount).sendRequest(req, (response, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (destroyed || getContext() == null) return;
                    if (error != null || !(response instanceof TL_stars.StarsStatus)) {
                        renderError(getContext(), error != null ? error.text : "Не удалось загрузить историю Stars");
                        return;
                    }
                    TL_stars.StarsStatus status = (TL_stars.StarsStatus) response;
                    if (status.history != null) {
                        for (TL_stars.StarsTransaction tx : status.history) {
                            long stars = tx.amount != null ? tx.amount.amount : 0L;
                            boolean isBot = tx.peer instanceof TL_stars.TL_starsTransactionPeer;
                            Category cat = NexogramStarsStatsMath.classify(
                                    tx.gift || tx.stargift_upgrade || tx.stargift_resale || tx.stargift_auction_bid,
                                    tx.reaction,
                                    tx.subscription,
                                    tx.paid_message || !tx.extended_media.isEmpty(),
                                    tx.premium_gift,
                                    isBot || tx.bot_payload != null
                            );
                            collected.add(new Entry(stars, tx.date, cat, tx.refund));
                        }
                    }
                    String next = status.next_offset;
                    if (next != null && !next.isEmpty() && !next.equals(offset) && pages < 5) {
                        fetchTransactions(next, collected, pages + 1);
                    } else {
                        long balance = status.balance != null ? status.balance.amount : 0L;
                        renderSummary(getContext(), balance, NexogramStarsStatsMath.aggregate(collected));
                    }
                }));
    }

    private void renderError(Context ctx, String message) {
        content.removeAllViews();
        TextView tv = makeText(ctx, message, 14.5f, false,
                Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(20), dp(48), dp(20), dp(48));
        content.addView(tv, -1, -2);
    }

    private void renderSummary(Context ctx, long balance, Summary summary) {
        content.removeAllViews();
        final boolean dark = Theme.isCurrentThemeDark();
        final int cardBg = Theme.getColor(Theme.key_windowBackgroundWhite);
        final int textPri = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        final int textSec = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);
        final int gold = 0xFFD99B26;
        final int accent = NexogramConfig.getDesign().color(NexogramDesign.Slot.ACCENT,
                Theme.getColor(Theme.key_featuredStickers_addButton));

        // Hero balance & total spent card
        LinearLayout hero = makeCard(ctx, cardBg, ColorUtils.setAlphaComponent(gold, 60));
        LinearLayout heroTop = new LinearLayout(ctx);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout badge = NexogramExpressive.animatedBadge(
                ctx, NexogramConfig.getExpressiveShape(), 48,
                ColorUtils.setAlphaComponent(gold, dark ? 48 : 30),
                R.raw.nexogram_me_sparkles, 28, gold);
        heroTop.addView(badge, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout hMeta = new LinearLayout(ctx);
        hMeta.setOrientation(LinearLayout.VERTICAL);
        hMeta.setPaddingRelative(dp(12), 0, 0, 0);
        hMeta.addView(makeText(ctx, "Баланс: " + balance + " ★", 20f, true, textPri));
        hMeta.addView(makeText(ctx, "Всего транзакций: " + summary.transactionCount, 12.5f, false, textSec));
        heroTop.addView(hMeta, new LinearLayout.LayoutParams(0, -2, 1f));
        hero.addView(heroTop);

        LinearLayout kpiRow = new LinearLayout(ctx);
        kpiRow.setOrientation(LinearLayout.HORIZONTAL);
        kpiRow.setPadding(0, dp(14), 0, 0);
        kpiRow.addView(kpiTile(ctx, "Потрачено", summary.totalSpent + " ★", 0xFFE55353, dark), kpiLp(0));
        kpiRow.addView(kpiTile(ctx, "Получено", summary.totalReceived + " ★", 0xFF2EA043, dark), kpiLp(8));
        kpiRow.addView(kpiTile(ctx, "Возвраты", summary.totalRefunded + " ★", gold, dark), kpiLp(8));
        hero.addView(kpiRow);
        content.addView(hero, cardLp(12));

        // Category breakdown
        LinearLayout catCard = makeCard(ctx, cardBg, ColorUtils.setAlphaComponent(textPri, 18));
        catCard.addView(makeText(ctx, "По категориям", 14f, true, accent));
        List<Map.Entry<Category, Long>> cats = summary.topCategories();
        if (cats.isEmpty()) {
            TextView empty = makeText(ctx, "Трат Stars пока нет", 13.5f, false, textSec);
            empty.setPadding(0, dp(8), 0, 0);
            catCard.addView(empty);
        } else {
            long max = Math.max(1L, cats.get(0).getValue());
            for (Map.Entry<Category, Long> entry : cats) {
                catCard.addView(barRow(ctx, entry.getKey().title, entry.getValue() + " ★",
                        entry.getValue() / (float) max, gold, textPri, textSec));
            }
        }
        content.addView(catCard, cardLp(12));

        // Monthly spending breakdown
        LinearLayout monthCard = makeCard(ctx, cardBg, ColorUtils.setAlphaComponent(textPri, 18));
        monthCard.addView(makeText(ctx, "По месяцам", 14f, true, accent));
        if (summary.spentByMonth.isEmpty()) {
            TextView empty = makeText(ctx, "Нет данных по месяцам", 13.5f, false, textSec);
            empty.setPadding(0, dp(8), 0, 0);
            monthCard.addView(empty);
        } else {
            long maxM = 1L;
            for (long v : summary.spentByMonth.values()) maxM = Math.max(maxM, v);
            for (Map.Entry<String, Long> entry : summary.spentByMonth.entrySet()) {
                monthCard.addView(barRow(ctx, entry.getKey(), entry.getValue() + " ★",
                        entry.getValue() / (float) maxM, accent, textPri, textSec));
            }
        }
        content.addView(monthCard, cardLp(12));
    }

    private static LinearLayout makeCard(Context ctx, int bg, int stroke) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        NexogramM3Ui.applyLiquidGlassCard(card, bg, stroke, 20);
        return card;
    }

    private static LinearLayout.LayoutParams cardLp(int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(bottomDp);
        return lp;
    }

    private static LinearLayout.LayoutParams kpiLp(int startDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMarginStart(dp(startDp));
        return lp;
    }

    private static LinearLayout kpiTile(Context ctx, String label, String value, int color, boolean dark) {
        LinearLayout tile = new LinearLayout(ctx);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(ColorUtils.setAlphaComponent(color, dark ? 38 : 22));
        tile.setBackground(bg);
        tile.addView(makeText(ctx, label, 11f, false, color));
        TextView val = makeText(ctx, value, 14.5f, true, dark ? 0xFFFFFFFF : 0xFF111827);
        val.setPadding(0, dp(2), 0, 0);
        tile.addView(val);
        return tile;
    }

    private static LinearLayout barRow(Context ctx, String left, String right, float ratio,
                                       int barColor, int textPri, int textSec) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(10), 0, 0);

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(makeText(ctx, left, 13.5f, false, textPri), new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(makeText(ctx, right, 13.5f, true, textSec), new LinearLayout.LayoutParams(-2, -2));
        row.addView(top);

        FrameLayout track = new FrameLayout(ctx);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(4));
        trackBg.setColor(ColorUtils.setAlphaComponent(barColor, 34));
        track.setBackground(trackBg);

        View fill = new View(ctx);
        GradientDrawable fillBg = new GradientDrawable();
        fillBg.setCornerRadius(dp(4));
        fillBg.setColor(barColor);
        fill.setBackground(fillBg);
        track.addView(fill, new FrameLayout.LayoutParams(Math.max(dp(6), Math.round(dp(260) * Math.max(0.03f, Math.min(1f, ratio)))), dp(7)));

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, dp(7));
        tlp.topMargin = dp(5);
        row.addView(track, tlp);
        return row;
    }

    private static TextView makeText(Context ctx, String text, float sp, boolean bold, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(sp);
        if (bold) tv.setTypeface(AndroidUtilities.bold());
        tv.setTextColor(color);
        return tv;
    }
}
