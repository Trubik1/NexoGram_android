package com.radolyn.ayugram.nexogram;

import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramDesignUi.*;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.radolyn.ayugram.nexogram.NexogramStudioSession.Section;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;

import java.util.ArrayList;
import java.util.EnumMap;

/** One draft across all tabs. Only Apply writes to NexogramConfig. */
public final class NexogramDesignStudio extends BaseFragment {
    private static final int UNDO = 1;
    private static final int MATCH = -1, WRAP = -2;
    private final NexogramStudioSession session = new NexogramStudioSession(NexogramConfig.getDesign());
    private final EnumMap<Section, NexogramChoiceChip> tabs = new EnumMap<>(Section.class);
    private final ArrayList<Runnable> bindings = new ArrayList<>();
    private Section section;
    private ActionBarMenuItem undo;
    private NexogramDesignPreview preview;
    private HorizontalScrollView tabStrip;
    private ScrollView scroll;
    private LinearLayout items;
    private TextView resetAll, apply;
    private boolean leaving;

    public NexogramDesignStudio() { this(Section.PALETTE); }

    public NexogramDesignStudio(Section section) {
        this.section = section;
    }

    public static String summary() {
        NexogramDesign value = NexogramConfig.getDesign();
        Preset preset = value.preset();
        if (preset != null) return label(preset);
        return getString(value.isCustomized() ? R.string.NexogramStudioOwn : R.string.NexogramStudioDefault);
    }

    @Override public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(false);
        actionBar.setTitle(getString(R.string.NexogramStudioTitle));
        actionBar.setCastShadows(false);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) {
                    if (onBackPressed(true)) finishFragment();
                } else if (id == UNDO && session.canUndo()) {
                    session.undo();
                    refresh(true);
                }
            }
        });
        undo = actionBar.createMenu().addItem(UNDO, R.drawable.chats_undo);
        undo.setContentDescription(getString(R.string.Undo));
        tabs.clear();
        preview = new NexogramDesignPreview(context);
        LinearLayout editor = column(context);
        LinearLayout root = new LinearLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int w = MeasureSpec.getSize(widthSpec), h = MeasureSpec.getSize(heightSpec);
                boolean side = w >= dp(720) || (w >= dp(496) && h < dp(400));
                int inset = Math.max(dp(14), (w - dp(side ? 1024 : 560)) / 2);
                setPadding(inset, dp(8), inset, dp(6));
                setOrientation(side ? HORIZONTAL : VERTICAL);
                LayoutParams sample = (LayoutParams) preview.getLayoutParams();
                LayoutParams content = (LayoutParams) editor.getLayoutParams();
                sample.width = side ? Math.min(dp(392), (w - 2 * inset) * 41 / 100) : MATCH;
                sample.height = side ? Math.max(0, Math.min(dp(245), Math.min(h - dp(16), sample.width * 2 / 3)))
                        : Math.min(dp(190), Math.max(dp(84), h * 29 / 100));
                sample.gravity = side ? Gravity.CENTER_VERTICAL : Gravity.CENTER_HORIZONTAL;
                sample.setMarginEnd(side ? dp(14) : 0);
                sample.bottomMargin = side ? 0 : dp(6);
                content.height = side ? MATCH : 0;
                content.width = side ? 0 : MATCH;
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        root.addView(preview, MATCH, dp(180));
        root.addView(editor, new LinearLayout.LayoutParams(MATCH, 0, 1));
        tabStrip = strip(context);
        LinearLayout pages = new LinearLayout(context);
        tabStrip.addView(pages, WRAP, WRAP);
        editor.addView(tabStrip, MATCH, WRAP);
        for (Section page : Section.values()) {
            NexogramChoiceChip chip = new NexogramChoiceChip(context, label(page), icon(page), false);
            chip.setOnClickListener(v -> {
                if (section == page) {
                    scroll.smoothScrollTo(0, 0);
                    return;
                }
                section = page;
                populate(true);
                centerTab(true);
            });
            tabs.put(page, chip);
            addChip(pages, chip);
        }

        scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        items = column(context);
        items.setPadding(0, dp(6), 0, dp(8));
        scroll.addView(items, MATCH, WRAP);
        editor.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));

        LinearLayout footer = new LinearLayout(context);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(0, dp(6), 0, 0);
        resetAll = button(context, getString(R.string.NexogramStudioRestore));
        resetAll.setOnClickListener(v -> {
            session.change(DEFAULT);
            refresh(true);
        });
        LinearLayout.LayoutParams first = weight();
        first.setMarginEnd(dp(8));
        footer.addView(resetAll, first);
        apply = button(context, getString(R.string.Apply));
        apply.setOnClickListener(v -> saveDesign());
        footer.addView(apply, weight());
        editor.addView(footer, MATCH, WRAP);
        fragmentView = root;
        populate(false);
        tabStrip.post(() -> centerTab(false));
        return root;
    }

    private static LinearLayout column(Context context) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private static TextView button(Context context, String title) {
        TextView view = label(context, title, 15, text(), true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(6), dp(10), dp(6), dp(10));
        view.setMinHeight(dp(48));
        return view;
    }

    private static HorizontalScrollView strip(Context context) {
        HorizontalScrollView strip = new HorizontalScrollView(context);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setOverScrollMode(View.OVER_SCROLL_NEVER);
        return strip;
    }

    private static void addChip(LinearLayout row, View view) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(WRAP, WRAP);
        params.setMarginStart(row.getChildCount() == 0 ? 0 : dp(6));
        row.addView(view, params);
    }

    private void centerTab(boolean animate) {
        NexogramChoiceChip tab = tabs.get(section);
        if (tab == null || tabStrip == null) return;
        int target = tab.getLeft() - (tabStrip.getWidth() - tab.getWidth()) / 2;
        if (animate && NexogramChoiceChip.motionEnabled()) tabStrip.smoothScrollTo(target, 0);
        else tabStrip.scrollTo(target, 0);
    }

    private void populate(boolean animate) {
        Context context = items.getContext();
        bindings.clear();
        items.animate().cancel();
        items.removeAllViews();
        if (section == Section.PALETTE) {
            HorizontalScrollView choices = strip(context);
            LinearLayout row = new LinearLayout(context);
            choices.addView(row, WRAP, WRAP);
            for (Preset preset : Preset.values()) {
                NexogramChoiceChip chip = new NexogramChoiceChip(context, label(preset), 0, true);
                chip.colors(preset.accent, surface(), text());
                chip.setOnClickListener(v -> {
                    session.change(preset.design());
                    refresh(true);
                });
                addChip(row, chip);
                bindings.add(() -> chip.checked(preset == session.value().preset(), chip.isLaidOut()));
            }
            items.addView(choices, MATCH, WRAP);
        }
        TextView hint = label(context, hint(section), 14, secondary(), false);
        hint.setPadding(dp(4), dp(6), dp(4), dp(12));
        items.addView(hint, MATCH, WRAP);
        LinearLayout card = column(context);
        card.setBackground(Theme.createRoundRectDrawable(dp(20), surface()));
        items.addView(card, MATCH, WRAP);
        for (Slot slot : section.colors) addColor(card, slot);
        for (Level level : section.sliders) addLevel(card, level);
        refresh(animate);
        scroll.scrollTo(0, 0);
        if (animate && NexogramChoiceChip.motionEnabled()) {
            items.setAlpha(.60f);
            items.setTranslationY(dp(7));
            items.animate().alpha(1).translationY(0).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator(1.7f)).start();
        } else {
            items.setAlpha(1);
            items.setTranslationY(0);
        }
    }

    private ImageView reset(Context context, String name, Runnable reset) {
        ImageView button = new ImageView(context);
        button.setImageResource(R.drawable.msg_reset);
        button.setColorFilter(secondary());
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setBackground(Theme.createRadSelectorDrawable(alpha(text(), 22), 24, 24));
        button.setContentDescription(LocaleController.formatString(R.string.NexogramStudioResetOne, name));
        button.setOnClickListener(v -> {
            reset.run();
            refresh(true);
        });
        return button;
    }

    private void divider(LinearLayout card, int left) {
        if (card.getChildCount() == 0) return;
        View line = new View(card.getContext());
        line.setBackgroundColor(alpha(text(), 20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, 1);
        lp.setMarginStart(dp(left));
        lp.setMarginEnd(dp(14));
        card.addView(line, lp);
    }

    private void addColor(LinearLayout card, Slot slot) {
        Context context = card.getContext();
        String name = label(slot);
        divider(card, 60);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(16), dp(5), dp(4), dp(5));
        row.setMinimumHeight(dp(66));
        row.setBackground(Theme.createRadSelectorDrawable(alpha(text(), 20), 18, 18));
        row.setOnClickListener(v -> NexogramColorPicker.open(this, session, section, slot, color -> {
            session.change(session.preview(slot, color));
            if (section == Section.RECORDING) preview.showCamera(slot == Slot.VIDEO || slot == Slot.RING);
            refresh(true);
        }));
        View swatch = new View(context);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setStroke(dp(1), alpha(text(), 48));
        swatch.setBackground(circle);
        row.addView(swatch, dp(30), dp(30));
        LinearLayout labels = column(context);
        labels.setPaddingRelative(dp(14), dp(4), 0, dp(4));
        labels.addView(label(context, name, 16, text(), false), MATCH, WRAP);
        TextView value = label(context, "", 14, secondary(), false);
        labels.addView(value, MATCH, WRAP);
        row.addView(labels, weight());
        ImageView clear = reset(context, name, () -> session.change(session.value().theme(slot)));
        row.addView(clear, dp(48), dp(48));
        card.addView(row, MATCH, WRAP);
        bindings.add(() -> {
            NexogramDesign design = session.value();
            circle.setColor(resolved(design, slot));
            String summary = status(design, slot);
            value.setText(summary);
            clear.setVisibility(design.has(slot) ? View.VISIBLE : View.INVISIBLE);
        });
    }

    private static int defaultPosition(Level level) {
        switch (level) {
            case BUBBLE_OPACITY: return 100;
            case WALLPAPER_STRENGTH: return 16;
            case DENSITY: return 84;
            default: return 50;
        }
    }

    private void addLevel(LinearLayout card, Level level) {
        Context context = card.getContext();
        divider(card, 16);
        String name = label(level);
        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPaddingRelative(dp(16), dp(6), dp(4), 0);
        LinearLayout labels = column(context);
        labels.addView(label(context, name, 16, text(), false), MATCH, WRAP);
        TextView value = label(context, "", 14, secondary(), false);
        labels.addView(value, MATCH, WRAP);
        header.addView(labels, weight());
        ImageView clear = reset(context, name, () -> session.setLevel(level, -1));
        header.addView(clear, dp(48), dp(48));
        card.addView(header, MATCH, WRAP);

        NexogramDesignSlider slider = new NexogramDesignSlider(context, name, 100);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(48));
        lp.setMargins(dp(10), 0, dp(10), dp(4));
        card.addView(slider, lp);
        Runnable bind = () -> {
            int number = session.value().level(level);
            int position = number < 0 ? defaultPosition(level) : number;
            if (slider.getProgress() != position) slider.setProgress(position);
            String indication = number < 0 ? getString(R.string.NexogramStudioDefault)
                    : NexogramStudioSession.percent(level, number) + "%";
            boolean available = session.isAvailable(level);
            enabled(slider, available);
            if (!available) indication = getString(R.string.NexogramStudioChooseTint);
            value.setText(indication);
            slider.setContentDescription(name + ", " + indication);
            clear.setVisibility(number < 0 ? View.INVISIBLE : View.VISIBLE);
            slider.colors(resolved(session.value(), Slot.SLIDERS), surface());
        };
        bindings.add(bind);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar s) { session.beginTracking(); }
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                session.setLevel(level, progress);
                bind.run();
                preview.bind(session.value(), section);
                buttons();
            }
            @Override public void onStopTrackingTouch(SeekBar s) {
                session.endTracking();
                buttons();
            }
        });
    }

    private void refresh(boolean animate) {
        NexogramDesign design = session.value();
        int background = Theme.getColor(Theme.key_windowBackgroundGray);
        int accent = resolved(design, Slot.CHIPS);
        for (Section key : Section.values()) {
            NexogramChoiceChip chip = tabs.get(key);
            chip.colors(accent, background, text());
            chip.checked(key == section, animate);
        }
        for (Runnable update : bindings) update.run();
        preview.bind(design, section);
        int button = resolved(design, Slot.BUTTONS);
        int onButton = foreground(button);
        apply.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), button, blend(button, onButton, .12f)));
        apply.setTextColor(onButton);
        resetAll.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                dp(24), surface(), blend(surface(), text(), .08f)));
        resetAll.setTextColor(readable(text(), surface(), 4.5));
        buttons();
    }

    private void buttons() {
        enabled(undo, session.canUndo());
        enabled(resetAll, !DEFAULT.equals(session.value()));
        enabled(apply, session.isDirty());
    }

    private static void enabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : .45f);
    }

    private void saveDesign() {
        if (leaving || !session.isDirty()) return;
        leaving = true;
        NexogramConfig.setDesign(session.value());
        Theme.refreshThemeColors(false, true);
        ThemeBind.updateAll(true, fragmentView);
        finishFragment();
    }

    @Override public boolean isSwipeBackEnabled(MotionEvent event) {
        return !session.isDirty() && super.isSwipeBackEnabled(event);
    }

    @Override public boolean onBackPressed(boolean invoked) {
        if (!super.onBackPressed(invoked)) return false;
        if (leaving || !session.isDirty() || getParentActivity() == null) return true;
        if (invoked) {
            showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                    .setTitle(getString(R.string.NexogramStudioAsk))
                    .setPositiveButton(getString(R.string.Discard), (dialog, which) -> {
                        leaving = true;
                        finishFragment();
                    })
                    .setNegativeButton(getString(R.string.Cancel), null).create());
        }
        return false;
    }

    @Override public void onThemeColorsChanged() {
        super.onThemeColorsChanged();
        if (items == null || leaving) return;
        fragmentView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        int position = scroll.getScrollY();
        populate(false);
        scroll.post(() -> scroll.scrollTo(0, position));
    }
}
