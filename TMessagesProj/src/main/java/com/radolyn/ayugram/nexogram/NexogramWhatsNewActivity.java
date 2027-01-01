package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.radolyn.ayugram.nexogram.preferences.NexogramPreferencesActivity;
import com.radolyn.ayugram.nexogram.NexogramWhatsNewData.Action;
import com.radolyn.ayugram.nexogram.NexogramWhatsNewData.CheckItem;
import com.radolyn.ayugram.nexogram.NexogramWhatsNewData.PatchRelease;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Interactive "Что нового" screen with per-patch QA testing checklist,
 * one-tap jumps to each new feature, progress bar, and full release history.
 */
public final class NexogramWhatsNewActivity extends BaseFragment {

    private static final String PREFS = "nexogram_whats_new";
    private static final String KEY_LAST_SEEN = "last_seen_version";
    private static final String KEY_CHECKED = "checked_item_ids";

    private final Set<Integer> expandedVersions = new HashSet<>();
    private LinearLayout rootList;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int currentBuildCode() {
        return NexogramWhatsNewData.normalizeVersionCode(org.telegram.messenger.SharedConfig.buildVersion());
    }

    public static boolean hasUnseenPatchNotes() {
        int seen = prefs().getInt(KEY_LAST_SEEN, 0);
        return NexogramWhatsNewData.shouldAutoShow(currentBuildCode(), seen);
    }

    public static void markCurrentSeen() {
        prefs().edit().putInt(KEY_LAST_SEEN, currentBuildCode()).apply();
    }

    public static Set<String> getCheckedIds() {
        return NexogramWhatsNewData.decodeCheckedSet(prefs().getString(KEY_CHECKED, ""));
    }

    private static void saveCheckedIds(Set<String> ids) {
        prefs().edit().putString(KEY_CHECKED, NexogramWhatsNewData.encodeCheckedSet(ids)).apply();
    }

    public static String menuSubtext() {
        PatchRelease latest = NexogramWhatsNewData.latestRelease();
        int done = NexogramWhatsNewData.checkedCount(latest, getCheckedIds());
        int total = latest.items.size();
        String base = "Патч #" + currentBuildCode() + " · проверено " + done + "/" + total;
        return hasUnseenPatchNotes() ? "НОВОЕ · " + base : base;
    }

    /** Opens "Что нового" once after updating to a newer build, never nagging twice. */
    public static void maybeAutoOpen(BaseFragment host) {
        if (host == null || host.getParentActivity() == null || !hasUnseenPatchNotes()) return;
        if (host.presentFragment(new NexogramWhatsNewActivity())) {
            markCurrentSeen();
        }
    }

    @Override
    public View createView(Context context) {
        markCurrentSeen();
        expandedVersions.add(NexogramWhatsNewData.latestRelease().versionCode);
        expandedVersions.add(currentBuildCode());

        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(false);
        actionBar.setTitle("Что нового");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        int bg = Theme.getColor(Theme.key_windowBackgroundGray);
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(bg);
        rootList = new LinearLayout(context);
        rootList.setOrientation(LinearLayout.VERTICAL);
        rootList.setPadding(dp(16), dp(14), dp(16), dp(28));
        scroll.addView(rootList, -1, -2);
        fragmentView = scroll;

        rebuild(context);
        return scroll;
    }

    private void rebuild(Context ctx) {
        if (rootList == null) return;
        rootList.removeAllViews();

        final boolean dark = Theme.isCurrentThemeDark();
        final int cardBg = Theme.getColor(Theme.key_windowBackgroundWhite);
        final int textPri = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        final int textSec = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2);
        final int accent = NexogramPalette.displayDesign().color(
                NexogramDesign.Slot.ACCENT,
                Theme.getColor(Theme.key_featuredStickers_addButton));
        final Set<String> checked = getCheckedIds();
        final PatchRelease latest = NexogramWhatsNewData.latestRelease();
        final int doneCount = NexogramWhatsNewData.checkedCount(latest, checked);
        final int totalCount = latest.items.size();

        // Hero card with animated Material Expressive badge + testing progress
        LinearLayout hero = makeCard(ctx, cardBg, ColorUtils.setAlphaComponent(accent, 64));
        LinearLayout heroTop = new LinearLayout(ctx);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout badge = NexogramExpressive.animatedBadge(
                ctx, NexogramConfig.getExpressiveShape(), 48,
                ColorUtils.setAlphaComponent(accent, dark ? 48 : 30),
                R.raw.nexogram_me_sparkles, 28, accent);
        heroTop.addView(badge, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout heroMeta = new LinearLayout(ctx);
        heroMeta.setOrientation(LinearLayout.VERTICAL);
        heroMeta.setPaddingRelative(dp(12), 0, 0, 0);
        heroMeta.addView(makeText(ctx, "Nexogram " + BuildVars.BUILD_VERSION_STRING, 19f, true, textPri));
        heroMeta.addView(makeText(ctx, "Установлен патч #" + currentBuildCode() + " · отмечай, что уже проверил",
                12.5f, false, textSec));
        heroTop.addView(heroMeta, new LinearLayout.LayoutParams(0, -2, 1f));
        hero.addView(heroTop);

        NexogramM3Ui.WavyProgressView bar = new NexogramM3Ui.WavyProgressView(
                ctx, accent, ColorUtils.setAlphaComponent(textSec, 56));
        bar.setIndeterminate(false);
        bar.setProgress(NexogramWhatsNewData.progressFraction(latest, checked));
        bar.setActive(doneCount < totalCount);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(18));
        barLp.topMargin = dp(14);
        hero.addView(bar, barLp);

        LinearLayout progressRow = new LinearLayout(ctx);
        progressRow.setOrientation(LinearLayout.HORIZONTAL);
        progressRow.setGravity(Gravity.CENTER_VERTICAL);
        progressRow.setPadding(0, dp(4), 0, 0);
        String progressText = doneCount == totalCount
                ? "Всё проверено (" + doneCount + "/" + totalCount + ")!"
                : "Проверено: " + doneCount + " из " + totalCount + " в последнем патче";
        progressRow.addView(makeText(ctx, progressText, 12.5f, true, doneCount == totalCount ? 0xFF2EA043 : textSec),
                new LinearLayout.LayoutParams(0, -2, 1f));
        if (doneCount > 0) {
            TextView resetBtn = makeText(ctx, "Сбросить", 12.5f, true, accent);
            resetBtn.setPadding(dp(8), dp(4), dp(4), dp(4));
            resetBtn.setOnClickListener(v -> {
                Set<String> next = getCheckedIds();
                for (CheckItem item : latest.items) next.remove(item.id);
                saveCheckedIds(next);
                rebuild(ctx);
            });
            progressRow.addView(resetBtn, new LinearLayout.LayoutParams(-2, -2));
        }
        hero.addView(progressRow);
        rootList.addView(hero, cardLp(14));

        // Release cards (latest expanded by default, older collapsible)
        List<PatchRelease> all = NexogramWhatsNewData.releases();
        for (int i = 0; i < all.size(); i++) {
            final PatchRelease rel = all.get(i);
            final boolean isLatest = i == 0;
            final boolean expanded = expandedVersions.contains(rel.versionCode);
            final int relDone = NexogramWhatsNewData.checkedCount(rel, checked);
            final int relTotal = rel.items.size();

            LinearLayout card = makeCard(ctx, cardBg,
                    ColorUtils.setAlphaComponent(isLatest ? accent : textPri, isLatest ? 56 : 18));

            LinearLayout header = new LinearLayout(ctx);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setOnClickListener(v -> {
                if (!expandedVersions.add(rel.versionCode)) {
                    expandedVersions.remove(rel.versionCode);
                }
                rebuild(ctx);
            });

            LinearLayout hText = new LinearLayout(ctx);
            hText.setOrientation(LinearLayout.VERTICAL);
            TextView verLine = makeText(ctx,
                    (isLatest ? "Последний патч · " : "") + "#" + rel.versionCode + "  (" + rel.date + ")",
                    12f, true, isLatest ? accent : textSec);
            hText.addView(verLine);
            hText.addView(makeText(ctx, rel.headline, 15.5f, true, textPri));
            header.addView(hText, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView counter = makeText(ctx, relDone + "/" + relTotal + (expanded ? "  ▲" : "  ▼"),
                    12.5f, true, relDone == relTotal ? 0xFF2EA043 : textSec);
            counter.setPaddingRelative(dp(8), 0, 0, 0);
            header.addView(counter, new LinearLayout.LayoutParams(-2, -2));
            card.addView(header);

            if (expanded) {
                for (CheckItem item : rel.items) {
                    View div = new View(ctx);
                    div.setBackgroundColor(ColorUtils.setAlphaComponent(textPri, 16));
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, 1);
                    dlp.topMargin = dp(10);
                    dlp.bottomMargin = dp(10);
                    card.addView(div, dlp);
                    card.addView(buildChecklistRow(ctx, item, checked.contains(item.id), accent, textPri, textSec, dark));
                }
            }
            rootList.addView(card, cardLp(12));
        }
    }

    private LinearLayout buildChecklistRow(Context ctx, CheckItem item, boolean isChecked,
                                           int accent, int textPri, int textSec, boolean dark) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);

        // Checkbox circle
        FrameLayout checkBox = new FrameLayout(ctx);
        GradientDrawable cbBg = new GradientDrawable();
        cbBg.setShape(GradientDrawable.OVAL);
        if (isChecked) {
            cbBg.setColor(0xFF2EA043);
        } else {
            cbBg.setColor(0x00000000);
            cbBg.setStroke(dp(1.8f), ColorUtils.setAlphaComponent(textSec, 150));
        }
        checkBox.setBackground(cbBg);
        if (isChecked) {
            ImageView tick = new ImageView(ctx);
            tick.setImageResource(R.drawable.msg_check_s);
            tick.setColorFilter(0xFFFFFFFF);
            tick.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            checkBox.addView(tick, new FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER));
        }
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        cbLp.topMargin = dp(2);
        cbLp.setMarginEnd(dp(12));
        row.addView(checkBox, cbLp);

        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);

        LinearLayout tagLine = new LinearLayout(ctx);
        tagLine.setOrientation(LinearLayout.HORIZONTAL);
        tagLine.setGravity(Gravity.CENTER_VERTICAL);

        int tagColor = tagColor(item.tag, accent);
        TextView tag = makeText(ctx, item.tag, 10f, true, tagColor);
        tag.setPadding(dp(7), dp(2), dp(7), dp(2));
        GradientDrawable tagBg = new GradientDrawable();
        tagBg.setCornerRadius(dp(8));
        tagBg.setColor(ColorUtils.setAlphaComponent(tagColor, dark ? 44 : 26));
        tag.setBackground(tagBg);
        tagLine.addView(tag, new LinearLayout.LayoutParams(-2, -2));

        TextView title = makeText(ctx, item.title, 14.5f, true, isChecked ? textSec : textPri);
        if (isChecked) {
            title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        }
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, -2, 1f);
        tLp.setMarginStart(dp(8));
        tagLine.addView(title, tLp);
        body.addView(tagLine);

        TextView checkHint = makeText(ctx, "Как проверить: " + item.howToCheck, 12.5f, false, textSec);
        checkHint.setPadding(0, dp(4), 0, 0);
        checkHint.setLineSpacing(dp(1.5f), 1f);
        body.addView(checkHint);

        if (item.action != Action.NONE) {
            TextView openBtn = makeText(ctx, "Открыть →", 12.5f, true, accent);
            openBtn.setPadding(dp(10), dp(5), dp(10), dp(5));
            GradientDrawable btnBg = new GradientDrawable();
            btnBg.setCornerRadius(dp(10));
            btnBg.setColor(ColorUtils.setAlphaComponent(accent, dark ? 38 : 22));
            openBtn.setBackground(btnBg);
            openBtn.setOnClickListener(v -> openAction(item.action));
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(-2, -2);
            bLp.topMargin = dp(8);
            body.addView(openBtn, bLp);
        }

        row.addView(body, new LinearLayout.LayoutParams(0, -2, 1f));
        row.setOnClickListener(v -> {
            Set<String> next = getCheckedIds();
            if (!next.add(item.id)) next.remove(item.id);
            saveCheckedIds(next);
            rebuild(ctx);
        });
        return row;
    }

    private void openAction(Action action) {
        switch (action) {
            case DESIGN_STUDIO:
                presentFragment(new NexogramDesignStudio());
                break;
            case CHAT_COLORS:
                presentFragment(new NexogramDesignStudio(NexogramStudioSession.Section.CHAT));
                break;
            case STARS_STATS:
                presentFragment(new NexogramStarsStatsActivity());
                break;
            case PRIVACY:
                presentFragment(NexogramPreferencesActivity.openSection("PRIVACY"));
                break;
            case CHATS:
                presentFragment(NexogramPreferencesActivity.openSection("CHATS"));
                break;
            case MUSIC:
                presentFragment(NexogramPreferencesActivity.openSection("MUSIC"));
                break;
            case VOICE:
                presentFragment(NexogramPreferencesActivity.openSection("VOICE"));
                break;
            case ARCHIVE:
                presentFragment(NexogramPreferencesActivity.openSection("ARCHIVE"));
                break;
            default:
                break;
        }
    }

    private static int tagColor(String tag, int accent) {
        if ("ФИКС".equals(tag)) return 0xFFE5734A;
        if ("ДИЗАЙН".equals(tag)) return 0xFF8B6CF6;
        if ("АПГРЕЙД".equals(tag)) return 0xFF2EA043;
        return accent;
    }

    private static LinearLayout makeCard(Context ctx, int bg, int stroke) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        NexogramM3Ui.applyLiquidGlassCard(card, bg, stroke, 20);
        return card;
    }

    private static LinearLayout.LayoutParams cardLp(int bottomDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(bottomDp);
        return lp;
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
