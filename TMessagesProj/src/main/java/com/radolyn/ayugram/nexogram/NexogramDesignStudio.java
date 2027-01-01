package com.radolyn.ayugram.nexogram;

import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramDesignUi.*;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.radolyn.ayugram.nexogram.NexogramStudioSession.Section;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.Utilities;
import org.telegram.ui.CameraScanActivity;
import org.telegram.ui.LaunchActivity;
import org.telegram.ui.QrShare.QrScanOverlay;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.RLottieImageView;

import java.util.ArrayList;
import java.util.EnumMap;

/** One draft across all tabs. Only Apply writes to NexogramConfig. */
public final class NexogramDesignStudio extends BaseFragment {
    private static final int UNDO = 1, REDO = 2;
    private static final int MATCH = -1, WRAP = -2;
    private final NexogramStudioSession session = new NexogramStudioSession(
            NexogramConfig.getDesign(), NexogramConfig.getExpressiveShape());
    private final EnumMap<Section, NexogramChoiceChip> tabs = new EnumMap<>(Section.class);
    private final ArrayList<Runnable> bindings = new ArrayList<>();
    private Section section;
    private ActionBarMenuItem undo, redo;
    private final EnumMap<Section, Integer> offsets = new EnumMap<>(Section.class);
    private NexogramDesignPreview preview;
    private HorizontalScrollView tabStrip;
    private ScrollView scroll;
    private LinearLayout items;
    private ImageView resetMenu;
    private TextView compare, apply;
    private boolean leaving;
    private boolean imported;

    private static final int THEME_PICK_IMAGE = 8170, THEME_CAMERA = 8171;
    private int imageRequest;

    void importTheme(NexogramThemeShare snapshot) {
        if (isFinished || leaving) return;
        imageRequest++;
        session.importTheme(snapshot);
        imported = true;
        if (scroll != null) offsets.put(section, scroll.getScrollY());
        offsets.remove(Section.CHAT);
        section = Section.CHAT;
        if (items != null) {
            populate(true);
            centerTab(true);
            if (!session.isDirty()) NexogramPng.toast(items.getContext(), getString(R.string.NexogramStudioAlreadyActive));
        }
    }

    private void importScanned(String value) {
        if (isFinished || leaving || getParentActivity() == null) return;
        NexogramThemeShare theme = NexogramThemeShare.decode(value);
        if (theme != null) importTheme(theme);
        else NexogramPng.toast(getParentActivity(), getString(R.string.NexogramStudioMissingQr));
    }

    public static boolean openLink(LaunchActivity activity, Uri uri) {
        if (uri == null || !"nexogram".equals(uri.getScheme()) || !"theme".equals(uri.getHost())) return false;
        NexogramThemeShare theme = NexogramThemeShare.decode(uri.toString());
        if (theme == null) {
            NexogramPng.toast(activity, getString(R.string.NexogramStudioInvalidLink));
        } else if (activity.getActionBarLayout().getLastFragment() instanceof NexogramDesignStudio current
                && !current.leaving && !current.isFinished) {
            current.importTheme(theme);
        } else {
            NexogramDesignStudio studio = new NexogramDesignStudio(Section.CHAT);
            studio.importTheme(theme);
            activity.presentFragment(studio, false, false);
        }
        return true;
    }

    void pickThemeImage() {
        if (getParentActivity() == null) return;
        imageRequest++;
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, THEME_PICK_IMAGE);
        } catch (android.content.ActivityNotFoundException e) {
            NexogramPng.toast(getParentActivity(), getString(R.string.NexogramStudioNoPicker));
        }
    }

    @Override public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode != THEME_PICK_IMAGE) {
            super.onActivityResultFragment(requestCode, resultCode, data);
            return;
        }
        if (resultCode != Activity.RESULT_OK || getParentActivity() == null) return;
        Uri uri = data == null ? null : data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) {
            importScanned(null);
            return;
        }
        int request = ++imageRequest;
        Utilities.globalQueue.postRunnable(() -> {
            String found = null;
            Bitmap bitmap = null;
            try {
                bitmap = ImageLoader.loadBitmap(null, uri, 1440, 1440, true);
                if (bitmap != null) {
                    found = QrScanOverlay.readQr(bitmap, text -> NexogramThemeShare.decode(text) != null);
                }
            } catch (RuntimeException | OutOfMemoryError ignored) {
                // A revoked single-photo grant or oversized image is treated just like an unreadable QR.
            } finally {
                if (bitmap != null) bitmap.recycle();
            }
            String link = found;
            AndroidUtilities.runOnUIThread(() -> {
                if (request == imageRequest) importScanned(link);
            });
        });
    }

    void scanTheme() {
        Activity activity = getParentActivity();
        if (activity == null || isFinished) return;
        imageRequest++;
        if (activity.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{Manifest.permission.CAMERA}, THEME_CAMERA);
            return;
        }
        CameraScanActivity.showAsSheet(this, false, CameraScanActivity.TYPE_QR,
                new CameraScanActivity.CameraScanActivityDelegate() {
                    @Override public String getSubtitleText() { return getString(R.string.NexogramStudioScanHint); }
                    @Override public void didFindQr(String text) {
                        AndroidUtilities.runOnUIThread(() -> importScanned(text));
                    }
                });
    }

    @Override public void onRequestPermissionsResultFragment(int requestCode, String[] permissions, int[] results) {
        if (requestCode != THEME_CAMERA) {
            super.onRequestPermissionsResultFragment(requestCode, permissions, results);
        } else if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            scanTheme();
        } else if (getParentActivity() != null) {
            NexogramPng.toast(getParentActivity(), getString(R.string.NexogramStudioGalleryHint));
        }
    }

    public NexogramDesignStudio() { this(Section.PALETTE); }

    public NexogramDesignStudio(Section section) {
        this.section = section;
    }

    public static String summary() {
        NexogramDesign value = NexogramConfig.getDesign();
        Shape shape = NexogramConfig.getExpressiveShape();
        Preset preset = value.preset();
        String base = preset != null ? label(preset)
                : getString(value.isCustomized() ? R.string.NexogramStudioOwn : R.string.NexogramStudioDefault);
        return shape == Shape.CIRCLE ? base : base + " · " + label(shape);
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
                } else if (id == REDO && session.canRedo()) {
                    session.redo();
                    refresh(true);
                }
            }
        });
        undo = actionBar.createMenu().addItem(UNDO, R.drawable.chats_undo);
        undo.setContentDescription(getString(R.string.Undo));
        redo = actionBar.createMenu().addItem(REDO, R.drawable.chats_undo);
        redo.getIconView().setScaleX(-1f);
        redo.setContentDescription(getString(R.string.Redo));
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
                    if (NexogramChoiceChip.motionEnabled()) scroll.smoothScrollTo(0, 0);
                    else scroll.scrollTo(0, 0);
                    return;
                }
                offsets.put(section, scroll.getScrollY());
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
        resetMenu = new ImageView(context);
        resetMenu.setImageResource(R.drawable.msg_reset);
        resetMenu.setScaleType(ImageView.ScaleType.CENTER);
        resetMenu.setContentDescription(getString(R.string.NexogramStudioResetMenu));
        resetMenu.setOnClickListener(v -> chooseReset());
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        resetParams.setMarginEnd(dp(8));
        footer.addView(resetMenu, resetParams);
        compare = button(context, getString(R.string.NexogramStudioCompareShort));
        compare.setContentDescription(getString(R.string.NexogramStudioCompare));
        compare.setOnClickListener(v -> NexogramThemeCard.compare(this, session, section, preview.isCamera()));
        LinearLayout.LayoutParams first = weight();
        first.setMarginEnd(dp(8));
        footer.addView(compare, first);
        apply = button(context, getString(R.string.Apply));
        apply.setOnClickListener(v -> saveDesign());
        footer.addView(apply, weight());
        editor.addView(footer, MATCH, WRAP);
        fragmentView = root;
        populate(false);
        tabStrip.post(() -> centerTab(false));
        return root;
    }

    private void chooseReset() {
        if (getParentActivity() == null) return;
        String all = getString(R.string.NexogramStudioRestore);
        String current = LocaleController.formatString(R.string.NexogramStudioResetSection, label(section));
        CharSequence[] options = session.canReset(section) ? new CharSequence[]{current, all} : new CharSequence[]{all};
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(getString(R.string.NexogramStudioResetMenu))
                .setItems(options, (dialog, index) -> {
                    if (options.length == 2 && index == 0) session.reset(section);
                    else session.resetAll();
                    refresh(true);
                })
                .setNegativeButton(getString(R.string.Cancel), null).create());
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
            NexogramThemeLibraryDialog library = new NexogramThemeLibraryDialog(this, session, context);
            LinearLayout.LayoutParams shelf = new LinearLayout.LayoutParams(MATCH, WRAP);
            shelf.bottomMargin = dp(8);
            items.addView(library.launcher(), shelf);
            bindings.add(library::refresh);
            LinearLayout actions = new LinearLayout(context);
            TextView share = button(context, getString(R.string.NexogramStudioShare));
            TextView paste = button(context, getString(R.string.NexogramStudioImport));
            share.setOnClickListener(v -> {
                Activity a = getParentActivity();
                if (a != null && !a.isFinishing() && !a.isDestroyed()) {
                    NexogramThemeCard.show(a, session.value(), session.shape());
                }
            });
            paste.setOnClickListener(v -> {
                Activity a = getParentActivity();
                if (a != null && !a.isFinishing() && !a.isDestroyed()) {
                    NexogramThemeCard.paste(a, this);
                }
            });
            for (TextView action : new TextView[]{share, paste}) {
                action.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), surface(), blend(surface(), text(), .08f)));
                LinearLayout.LayoutParams params = weight();
                params.setMargins(dp(4), 0, dp(4), dp(8));
                actions.addView(action, params);
            }
            items.addView(actions, MATCH, WRAP);
            HorizontalScrollView choices = strip(context);
            LinearLayout row = new LinearLayout(context);
            choices.addView(row, WRAP, WRAP);
            for (Preset preset : Preset.values()) {
                NexogramChoiceChip chip = new NexogramChoiceChip(context, label(preset), 0, true);
                chip.colors(preset.accent, surface(), text());
                chip.setOnClickListener(v -> {
                    session.change(preset.applyTo(session.value()));
                    refresh(true);
                });
                addChip(row, chip);
                bindings.add(() -> chip.checked(preset.matchesPalette(session.value()), chip.isLaidOut()));
            }
            items.addView(choices, MATCH, WRAP);

            // Live Material Expressive hero badge + shape picker
            LinearLayout shapeCard = column(context);
            shapeCard.setBackground(Theme.createRoundRectDrawable(dp(20), surface()));
            shapeCard.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout shapeHeader = new LinearLayout(context);
            shapeHeader.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout badgeHolder = new FrameLayout(context);
            shapeHeader.addView(badgeHolder, dp(44), dp(44));
            LinearLayout shapeMeta = column(context);
            shapeMeta.setPaddingRelative(dp(12), 0, 0, 0);
            shapeMeta.addView(label(context, getString(R.string.NexogramStudioShapes), 15, text(), true), MATCH, WRAP);
            TextView shapeValue = label(context, "", 13, secondary(), false);
            shapeMeta.addView(shapeValue, MATCH, WRAP);
            shapeHeader.addView(shapeMeta, weight());
            shapeCard.addView(shapeHeader, MATCH, WRAP);

            HorizontalScrollView shapeStrip = strip(context);
            shapeStrip.setPadding(0, dp(10), 0, 0);
            LinearLayout shapeRow = new LinearLayout(context);
            shapeStrip.addView(shapeRow, WRAP, WRAP);
            for (Shape shape : Shape.values()) {
                LinearLayout tile = column(context);
                tile.setGravity(Gravity.CENTER_HORIZONTAL);
                tile.setPadding(dp(8), dp(8), dp(8), dp(6));
                tile.setMinimumWidth(dp(64));
                GradientDrawable tileBg = new GradientDrawable();
                tileBg.setCornerRadius(dp(14));
                tile.setBackground(tileBg);
                View silhouette = NexogramExpressive.shapeView(context, shape, 34, text());
                tile.addView(silhouette, dp(34), dp(34));
                TextView caption = label(context, label(shape), 13, secondary(), true);
                caption.setGravity(Gravity.CENTER);
                caption.setSingleLine();
                caption.setPadding(0, dp(5), 0, 0);
                tile.addView(caption, WRAP, WRAP);
                tile.setOnClickListener(v -> {
                    session.changeShape(shape);
                    refresh(true);
                });
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(WRAP, WRAP);
                tlp.setMarginStart(shapeRow.getChildCount() == 0 ? 0 : dp(6));
                shapeRow.addView(tile, tlp);
                bindings.add(() -> {
                    boolean active = session.shape() == shape;
                    int accent = resolved(session.value(), Slot.ACCENT);
                    tile.setSelected(active);
                    int background = blend(surface(), active ? accent : text(), active ? .13f : .04f);
                    int shapeTint = active ? readable(accent, background, 3.0) : secondary();
                    tileBg.setColor(background);
                    tileBg.setStroke(active ? dp(1.5f) : 0, shapeTint);
                    silhouette.getBackground().setTint(shapeTint);
                    caption.setTextColor(readable(active ? accent : secondary(), background, 4.5));
                });
            }
            shapeCard.addView(shapeStrip, MATCH, WRAP);
            LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(MATCH, WRAP);
            scLp.topMargin = dp(10);
            items.addView(shapeCard, scLp);
            final Shape[] renderedBadgeShape = new Shape[1];
            bindings.add(() -> {
                Shape current = session.shape();
                int accent = resolved(session.value(), Slot.ACCENT);
                shapeValue.setText(label(current));
                if (renderedBadgeShape[0] != current) {
                    renderedBadgeShape[0] = current;
                    badgeHolder.removeAllViews();
                    badgeHolder.addView(NexogramExpressive.animatedBadge(
                            context, current, 44, accent,
                            R.raw.nexogram_me_sparkles, 24, foreground(accent)), MATCH, MATCH);
                } else if (badgeHolder.getChildCount() > 0 && badgeHolder.getChildAt(0) instanceof FrameLayout) {
                    FrameLayout frame = (FrameLayout) badgeHolder.getChildAt(0);
                    if (frame.getChildCount() >= 2) {
                        frame.getChildAt(0).getBackground().setTint(accent);
                        if (frame.getChildAt(1) instanceof RLottieImageView) {
                            NexogramExpressive.applyTint((RLottieImageView) frame.getChildAt(1), foreground(accent));
                        }
                    }
                }
            });
        } else if (section == Section.CHAT) {
            boolean dark = Theme.isCurrentThemeDark();
            TextView pairTitle = label(context, getString(R.string.NexogramStudioBubblePairs), 13, secondary(), true);
            pairTitle.setPadding(dp(4), dp(2), dp(4), dp(6));
            items.addView(pairTitle, MATCH, WRAP);

            HorizontalScrollView pairStrip = strip(context);
            LinearLayout pairRow = new LinearLayout(context);
            pairStrip.addView(pairRow, WRAP, WRAP);
            for (BubblePair pair : BubblePair.values()) {
                LinearLayout chip = new LinearLayout(context);
                chip.setGravity(Gravity.CENTER_VERTICAL);
                chip.setPadding(dp(10), dp(8), dp(12), dp(8));
                chip.setMinimumHeight(dp(44));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(18));
                chip.setBackground(bg);

                View dotIn = new View(context);
                GradientDrawable inD = new GradientDrawable();
                inD.setShape(GradientDrawable.OVAL);
                inD.setColor(pair.incoming(dark));
                inD.setStroke(dp(1), alpha(text(), 56));
                dotIn.setBackground(inD);
                chip.addView(dotIn, dp(16), dp(16));

                View dotOut = new View(context);
                GradientDrawable outD = new GradientDrawable();
                outD.setShape(GradientDrawable.OVAL);
                outD.setColor(pair.outgoing(dark));
                outD.setStroke(dp(1), alpha(text(), 56));
                dotOut.setBackground(outD);
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(16), dp(16));
                dLp.setMarginStart(dp(-5));
                dLp.setMarginEnd(dp(8));
                chip.addView(dotOut, dLp);

                TextView title = label(context, label(pair), 13, text(), true);
                title.setSingleLine();
                chip.addView(title, WRAP, WRAP);
                chip.setOnClickListener(v -> {
                    session.change(pair.apply(session.value(), dark));
                    refresh(true);
                });
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(WRAP, WRAP);
                cp.setMarginStart(pairRow.getChildCount() == 0 ? 0 : dp(6));
                pairRow.addView(chip, cp);
                bindings.add(() -> {
                    boolean active = pair.matches(session.value(), dark);
                    int accent = resolved(session.value(), Slot.CHIPS);
                    int background = active ? blend(surface(), accent, .13f) : surface();
                    chip.setSelected(active);
                    bg.setColor(background);
                    bg.setStroke(dp(active ? 1.5f : 1f), active ? readable(accent, background, 3.0) : alpha(text(), 22));
                    title.setTextColor(active ? readable(accent, background, 4.5) : text());
                });
            }
            items.addView(pairStrip, MATCH, WRAP);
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
        Section page = section;
        int offset = offsets.getOrDefault(page, 0);
        scroll.scrollTo(0, 0);
        if (offset > 0) scroll.post(() -> {
            if (page == section && !leaving) scroll.scrollTo(0, offset);
        });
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
            int display = displayTone(design, slot);
            circle.setColor(display);
            String summary = status(design, slot);
            if (design.has(slot) && display != resolved(design, slot)) {
                summary = LocaleController.formatString(R.string.NexogramStudioDisplayPair, summary, hex(display));
            }
            value.setText(summary);
            clear.setVisibility(design.has(slot) ? View.VISIBLE : View.INVISIBLE);
        });
    }

    private static int defaultPosition(Level level) {
        switch (level) {
            case BUBBLE_OPACITY: return 100;
            case BUBBLE_RADIUS:
                return Math.max(0, Math.min(100, Math.round((SharedConfig.bubbleRadius - 4) * 100f / 18f)));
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
            String unit = level == Level.BUBBLE_RADIUS ? " dp" : "%";
            String indication = number < 0 ? getString(R.string.NexogramStudioDefault)
                    : NexogramStudioSession.percent(level, number) + unit;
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
                preview.bind(session.value(), section, session.shape());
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
        preview.bind(design, section, session.shape());
        int button = resolved(design, Slot.BUTTONS);
        int onButton = foreground(button);
        apply.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), button, blend(button, onButton, .12f)));
        apply.setTextColor(onButton);
        compare.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                dp(24), surface(), blend(surface(), text(), .08f)));
        compare.setTextColor(readable(text(), surface(), 4.5));
        resetMenu.setColorFilter(readable(text(), surface(), 3));
        resetMenu.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                dp(24), surface(), blend(surface(), text(), .08f)));
        buttons();
    }

    private void buttons() {
        enabled(undo, session.canUndo());
        enabled(redo, session.canRedo());
        enabled(compare, session.isDirty());
        enabled(resetMenu, !DEFAULT.equals(session.value()) || session.shape() != Shape.CIRCLE);
        enabled(apply, session.isDirty());
    }

    private static void enabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : .45f);
    }

    private void saveDesign() {
        if (leaving || !session.isDirty()) return;
        leaving = true;
        NexogramDesign previous = NexogramConfig.getDesign();
        Shape previousShape = NexogramConfig.getExpressiveShape();
        NexogramConfig.setDesign(session.value(), session.shape());
        Theme.refreshThemeColors(false, true);
        ThemeBind.updateAll(true, fragmentView);
        Activity activity = getParentActivity();
        if (imported && activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
            AlertDialog confirmation = new AlertDialog.Builder(activity)
                    .setTitle(getString(R.string.NexogramStudioApplied))
                    .setPositiveButton(getString(R.string.NexogramStudioKeep), null)
                    .setNegativeButton(getString(R.string.Undo), (dialog, which) -> {
                        NexogramConfig.setDesign(previous, previousShape);
                        Theme.refreshThemeColors(false, true);
                        ThemeBind.updateAll(true, fragmentView);
                    }).create();
            confirmation.setOnDismissListener(dialog -> finishFragment());
            confirmation.show();
        } else {
            finishFragment();
        }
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
