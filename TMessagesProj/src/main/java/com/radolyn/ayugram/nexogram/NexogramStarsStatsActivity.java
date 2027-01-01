package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.radolyn.ayugram.nexogram.NexogramStarsStatsMath.Category;
import com.radolyn.ayugram.nexogram.NexogramStarsStatsMath.Entry;
import com.radolyn.ayugram.nexogram.NexogramStarsStatsMath.Summary;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.TLGen_InputPeer_inputPeerSelf;
import org.telegram.tlgen.TLGen_payments_StarsStatus;
import org.telegram.tlgen.TLMethod_payments_getStarsTransactions;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Stars.StarsIntroActivity;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** History of the current account, read from Telegram only while this fragment is open. */
public final class NexogramStarsStatsActivity extends BaseFragment {
    private static final int REFRESH = 1;
    private static final int GOLD = 0xffd99b26;
    private static final class History {
        final NexogramStarsStatsMath.Pages pages = new NexogramStarsStatsMath.Pages();
        final List<Entry> entries = new ArrayList<>();
        final Map<Category, List<TL_stars.StarsTransaction>> details = new EnumMap<>(Category.class);
        BigDecimal balance = BigDecimal.ZERO;
        boolean loaded;
    }

    private History history;
    private LinearLayout content;
    private ScrollView scroll;
    private ActionBarMenuItem refreshItem;
    private int requestId, generation;

    @Override public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(false);
        actionBar.setTitle(getString(R.string.NexogramStarsTitle));
        refreshItem = actionBar.createMenu().addItem(REFRESH, R.drawable.msg_retry);
        refreshItem.setContentDescription(getString(R.string.Refresh));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
                else if (id == REFRESH) refresh();
            }
        });
        scroll = new ScrollView(context);
        scroll.setBackgroundColor(color(Theme.key_windowBackgroundGray));
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(24));
        scroll.addView(content, -1, -2);
        fragmentView = scroll;
        refresh();
        return fragmentView;
    }

    private void cancelLoad() {
        generation++;
        if (requestId != 0) getConnectionsManager().cancelRequest(requestId, true);
        requestId = 0;
    }

    @Override public void onFragmentDestroy() {
        cancelLoad();
        history = null;
        super.onFragmentDestroy();
    }

    private void refresh() {
        cancelLoad();
        scroll.scrollTo(0, 0);
        showLoading(content.getContext());
        load(new History());
    }

    private void load(History target) {
        if (requestId != 0 || !target.pages.hasMore()) return;
        target.pages.beginBatch();
        refreshItem.setEnabled(false);
        refreshItem.setAlpha(0.45f);
        fetch(target, generation);
    }

    private void fetch(History target, int version) {
        TLMethod_payments_getStarsTransactions req = new TLMethod_payments_getStarsTransactions();
        req.peer = new TLGen_InputPeer_inputPeerSelf();
        req.offset = target.pages.offset();
        req.limit = 100;
        requestId = getConnectionsManager().sendRequest(req, (response, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (generation != version || getContext() == null) return;
                    requestId = 0;
                    boolean success = error == null && response instanceof TLGen_payments_StarsStatus;
                    if (success) {
                        TLGen_payments_StarsStatus status = (TLGen_payments_StarsStatus) response;
                        append(target, status);
                        if (target.pages.advance((status.flags & 1) != 0, status.next_offset)) {
                            fetch(target, version);
                            return;
                        }
                    }
                    // If the first request of a refresh failed, retain the previous report.
                    boolean failedRefresh = !success && !target.loaded;
                    if (!failedRefresh || history == null) history = target;
                    refreshItem.setEnabled(true);
                    refreshItem.setAlpha(1f);
                    render(!success, failedRefresh);
                }));
        getConnectionsManager().bindRequestToGuid(requestId, getClassGuid());
    }

    private void append(History target, TLGen_payments_StarsStatus status) {
        getMessagesController().putUsers(status.users, false);
        getMessagesController().putChats(status.chats, false);
        if (!target.loaded && status.balance != null) {
            target.balance = NexogramStarsStatsMath.amount(status.balance.amount, status.balance.nanos);
        }
        target.loaded = true;
        if (status.history == null) return;
        for (TL_stars.StarsTransaction tx : status.history) {
            if (tx == null || tx.amount == null || tx.failed || tx.pending
                    || !target.pages.include(tx.id, tx.refund)) continue;
            org.telegram.tlgen.TLGen_User user = tx.peer != null && tx.peer.peer != null && tx.peer.peer.user_id != 0
                    ? getMessagesController().getUser(tx.peer.peer.user_id) : null;
            Category category = NexogramStarsStatsMath.classify(
                    tx.gift || tx.stargift != null || tx.stargift_upgrade || tx.stargift_resale || tx.stargift_auction_bid
                            || tx.stargift_prepaid_upgrade || tx.stargift_drop_original_details,
                    tx.reaction, tx.subscription, tx.paid_message || tx.paid_messages > 0
                            || tx.extended_media != null && !tx.extended_media.isEmpty(),
                    tx.premium_gift, tx.bot_payload != null || user != null && user.bot);
            Entry entry = new Entry(tx.amount.amount, tx.amount.nanos, tx.date, category, tx.refund);
            target.entries.add(entry);
            if (entry.isExpense(category)) {
                target.details.computeIfAbsent(category, k -> new ArrayList<>()).add(tx);
            }
        }
    }

    private int color(int key) {
        return Theme.getColor(key, getResourceProvider());
    }

    private void showLoading(Context ctx) {
        content.removeAllViews();
        int accent = GOLD;
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(20), dp(48), dp(20), dp(48));
        FrameLayout badge = NexogramExpressive.animatedBadge(
                ctx, NexogramConfig.getExpressiveShape(), 64,
                ColorUtils.setAlphaComponent(accent, 36),
                R.raw.nexogram_me_wavy_spinner, 38, accent);
        box.addView(badge, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView tv = makeText(ctx, getString(R.string.NexogramStarsLoading), 14.5f, false,
                color(Theme.key_windowBackgroundWhiteGrayText2));
        tv.setPadding(0, dp(12), 0, 0);
        box.addView(tv, new LinearLayout.LayoutParams(-2, -2));
        content.addView(box, -1, -2);
    }

    private void render(boolean failed, boolean failedRefresh) {
        Context ctx = content.getContext();
        content.removeAllViews();
        int bg = color(Theme.key_windowBackgroundWhite);
        int primary = color(Theme.key_windowBackgroundWhiteBlackText);
        int secondary = color(Theme.key_windowBackgroundWhiteGrayText2);
        int accent = NexogramPalette.displayDesign().color(NexogramDesign.Slot.ACCENT,
                color(Theme.key_featuredStickers_addButton));
        int heading = NexogramDesign.readable(accent, bg, 4.5);
        if (history.loaded) {
            Summary summary = NexogramStarsStatsMath.aggregate(history.entries);
            LinearLayout hero = makeCard(ctx, bg, ColorUtils.setAlphaComponent(GOLD, 64));
            LinearLayout top = new LinearLayout(ctx);
            top.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout badge = NexogramExpressive.animatedBadge(ctx, NexogramConfig.getExpressiveShape(), 48,
                    ColorUtils.setAlphaComponent(GOLD, 40), R.raw.nexogram_me_sparkles, 28, GOLD);
            top.addView(badge, dp(48), dp(48));
            LinearLayout meta = new LinearLayout(ctx);
            meta.setOrientation(LinearLayout.VERTICAL);
            meta.setPaddingRelative(dp(12), 0, 0, 0);
            meta.addView(makeText(ctx, getString(R.string.NexogramStarsBalance), 14, false, secondary));
            meta.addView(makeText(ctx, stars(history.balance), 24, true, primary));
            top.addView(meta, new LinearLayout.LayoutParams(0, -2, 1));
            hero.addView(top);
            if (summary.transactionCount > 0) {
                addMetric(hero, R.string.NexogramStarsSpent, summary.spent, primary, secondary);
                addMetric(hero, R.string.NexogramStarsReceived, summary.received, primary, secondary);
                addMetric(hero, R.string.NexogramStarsRefunded, summary.refunded, primary, secondary);
                TextView count = makeText(ctx, LocaleController.formatString(R.string.NexogramStarsCount,
                        summary.transactionCount), 13, false, secondary);
                count.setPadding(0, dp(12), 0, 0);
                hero.addView(count);
            }
            if (history.pages.hasMore() || history.pages.repeated()) {
                hero.addView(makeText(ctx, getString(R.string.NexogramStarsPartial), 13, false, secondary));
            }
            content.addView(hero, cardLp(12));

            List<Map.Entry<Category, BigDecimal>> categories = summary.topCategories();
            if (!categories.isEmpty()) {
                LinearLayout card = makeCard(ctx, bg, ColorUtils.setAlphaComponent(primary, 18));
                card.addView(makeText(ctx, getString(R.string.NexogramStarsCategories), 16, true, heading));
                BigDecimal max = categories.get(0).getValue();
                for (Map.Entry<Category, BigDecimal> item : categories) {
                    Category category = item.getKey();
                    View row = barRow(ctx, categoryName(category), stars(item.getValue()),
                            NexogramStarsStatsMath.fraction(item.getValue(), max), GOLD, primary, true);
                    row.setOnClickListener(v -> showCategory(category));
                    card.addView(row);
                }
                content.addView(card, cardLp(12));

                LinearLayout months = makeCard(ctx, bg, ColorUtils.setAlphaComponent(primary, 18));
                months.addView(makeText(ctx, getString(R.string.NexogramStarsMonths), 16, true, heading));
                BigDecimal maxMonth = Collections.max(summary.spentByMonth.values());
                int fill = NexogramDesign.readable(accent, bg, 3.0);
                for (Map.Entry<String, BigDecimal> item : summary.spentByMonth.entrySet()) {
                    months.addView(barRow(ctx, monthTitle(item.getKey()), stars(item.getValue()),
                            NexogramStarsStatsMath.fraction(item.getValue(), maxMonth), fill, primary, false));
                }
                content.addView(months, cardLp(12));
            } else if (!failed && !history.pages.repeated() && !history.pages.hasMore()) {
                note(summary.transactionCount == 0 ? R.string.NexogramStarsEmpty : R.string.NexogramStarsNoExpenses, primary);
            }
        }
        if (failed || history.pages.repeated()) {
            note(failedRefresh ? R.string.NexogramStarsFailure : failed ? R.string.NexogramStarsIncomplete
                    : R.string.NexogramStarsLoop, primary);
        }
        if (failed || history.pages.hasMore() || history.pages.repeated()) {
            boolean restart = failedRefresh || history.pages.repeated();
            int action = restart ? R.string.Refresh : failed ? R.string.Retry : R.string.NexogramStarsMore;
            TextView more = makeText(ctx, getString(action), 15, true, heading);
            more.setGravity(Gravity.CENTER);
            more.setMinHeight(dp(50));
            more.setPadding(dp(12), dp(8), dp(12), dp(8));
            NexogramM3Ui.applyLiquidGlassCard(more, bg, ColorUtils.setAlphaComponent(heading, 42), 16);
            more.setOnClickListener(v -> {
                if (restart) {
                    refresh();
                } else {
                    more.setText(getString(R.string.NexogramStarsLoading));
                    more.setEnabled(false);
                    load(history);
                }
            });
            content.addView(more, -1, -2);
        }
    }

    private static CharSequence stars(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(LocaleController.getInstance().getCurrentLocale());
        format.setMaximumFractionDigits(9);
        return StarsIntroActivity.replaceStars("⭐ " + format.format(amount));
    }

    private static String monthTitle(String key) {
        Locale locale = LocaleController.getInstance().getCurrentLocale();
        if ("ru".equals(locale.getLanguage())) return NexogramStarsStatsMath.monthLabel(key);
        String[] names = java.text.DateFormatSymbols.getInstance(locale).getShortMonths();
        return names[Integer.parseInt(key.substring(5)) - 1] + " " + key.substring(0, 4);
    }

    private void note(int message, int color) {
        TextView view = makeText(content.getContext(), getString(message), 15, false, color);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(16), dp(20), dp(16), dp(20));
        content.addView(view, -1, -2);
    }

    private static String categoryName(Category category) {
        switch (category) {
            case GIFT: return getString(R.string.NexogramStarsCategoryGift);
            case REACTION: return getString(R.string.NexogramStarsCategoryReaction);
            case SUBSCRIPTION: return getString(R.string.NexogramStarsCategorySubscription);
            case PAID_MEDIA: return getString(R.string.NexogramStarsCategoryPaid);
            case BOT_SERVICE: return getString(R.string.NexogramStarsCategoryService);
            case PREMIUM: return "Premium";
            default: return getString(R.string.NexogramStarsCategoryOther);
        }
    }

    private void showCategory(Category category) {
        Context ctx = getContext();
        if (ctx == null || history == null) return;
        List<TL_stars.StarsTransaction> items = history.details.get(category);
        if (items == null || items.isEmpty()) return;
        BottomSheet sheet = new BottomSheet(ctx, false, getResourceProvider());
        sheet.setCanDismissWithSwipe(false);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = new LinearLayout(ctx);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPaddingRelative(dp(20), dp(6), dp(6), dp(8));
        TextView title = makeText(ctx, LocaleController.formatString(R.string.NexogramStarsCategoryDetail,
                categoryName(category)), 18, true, color(Theme.key_dialogTextBlack));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView close = new ImageView(ctx);
        close.setImageResource(R.drawable.msg_close);
        close.setColorFilter(color(Theme.key_dialogTextGray3));
        close.setScaleType(ImageView.ScaleType.CENTER);
        close.setContentDescription(getString(R.string.Close));
        close.setBackground(Theme.createSelectorDrawable(color(Theme.key_listSelector), 1));
        close.setOnClickListener(v -> sheet.dismiss());
        header.addView(close, dp(48), dp(48));
        root.addView(header, -1, -2);
        // Recycle Telegram's own transaction cells, even for very large categories.
        ListView list = new ListView(ctx) {
            @Override protected void onMeasure(int width, int height) {
                int limit = Math.round(getResources().getDisplayMetrics().heightPixels * 0.62f);
                if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED) {
                    limit = Math.min(limit, MeasureSpec.getSize(height));
                }
                super.onMeasure(width, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
            }
        };
        list.setDivider(null);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public TL_stars.StarsTransaction getItem(int i) { return items.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View convert, ViewGroup parent) {
                StarsIntroActivity.StarsTransactionView row = convert instanceof StarsIntroActivity.StarsTransactionView reused
                        ? reused : new StarsIntroActivity.StarsTransactionView(ctx, currentAccount, getResourceProvider());
                row.set(getItem(i), false, i < getCount() - 1);
                return row;
            }
        });
        list.setOnItemClickListener((parent, view, position, id) ->
                StarsIntroActivity.showTransactionSheet(ctx, false, 0, currentAccount, items.get(position), getResourceProvider()));
        root.addView(list, -1, -2);
        sheet.setCustomView(root);
        showDialog(sheet);
    }

    private static void addMetric(LinearLayout card, int label, BigDecimal value, int primary, int secondary) {
        LinearLayout row = labels(card.getContext(), getString(label), stars(value), secondary, primary);
        row.setPadding(0, dp(9), 0, 0);
        card.addView(row, -1, -2);
    }

    private static LinearLayout labels(Context ctx, String label, CharSequence amount, int text, int value) {
        TextView number = makeText(ctx, amount, 15, true, value);
        LinearLayout row = new LinearLayout(ctx) {
            @Override protected void onMeasure(int width, int height) {
                if (MeasureSpec.getMode(width) != MeasureSpec.UNSPECIFIED) {
                    int limit = Math.round(MeasureSpec.getSize(width) * 0.56f);
                    if (number.getMaxWidth() != limit) number.setMaxWidth(limit);
                }
                super.onMeasure(width, height);
            }
        };
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = makeText(ctx, label, 15, false, text);
        name.setPaddingRelative(0, 0, dp(8), 0);
        number.setGravity(Gravity.END);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(number, new LinearLayout.LayoutParams(-2, -2));
        return row;
    }

    private static LinearLayout barRow(Context ctx, String left, CharSequence right, float ratio,
                                       int barColor, int textColor, boolean clickable) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(12), 0, dp(8));
        LinearLayout top = labels(ctx, left, right, textColor, textColor);
        if (clickable) {
            ImageView arrow = new ImageView(ctx);
            arrow.setImageResource(R.drawable.arrow_more);
            arrow.setColorFilter(ColorUtils.setAlphaComponent(textColor, 140));
            arrow.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            if (LocaleController.isRTL) arrow.setScaleX(-1);
            top.addView(arrow, dp(18), dp(18));
            row.setBackground(Theme.createSelectorDrawable(ColorUtils.setAlphaComponent(textColor, 22), 2));
            row.setFocusable(true);
        }
        row.addView(top, -1, -2);

        LinearLayout track = new LinearLayout(ctx);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setWeightSum(1f);
        track.setBackground(roundBar(ColorUtils.setAlphaComponent(barColor, 34)));
        View fill = new View(ctx);
        fill.setBackground(roundBar(barColor));
        track.addView(fill, new LinearLayout.LayoutParams(0, -1, ratio));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(7));
        lp.topMargin = dp(6);
        row.addView(track, lp);
        return row;
    }

    private static GradientDrawable roundBar(int color) {
        GradientDrawable bar = new GradientDrawable();
        bar.setCornerRadius(dp(4));
        bar.setColor(color);
        return bar;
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

    private static TextView makeText(Context ctx, CharSequence text, float sp, boolean bold, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(sp);
        if (bold) tv.setTypeface(AndroidUtilities.bold());
        tv.setTextColor(color);
        return tv;
    }
}
