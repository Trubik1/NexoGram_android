package com.radolyn.ayugram.nexogram;

import static com.radolyn.ayugram.nexogram.NexogramDesignUi.*;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.radolyn.ayugram.nexogram.NexogramDesign.Slot;
import com.radolyn.ayugram.nexogram.NexogramStudioSession.Section;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

/** The dialog owns its temporary value. Dismissing it never mutates a theme or QR scene. */
public final class NexogramColorPicker {
    private static final int[] SPECTRUM = {
            0xffff0000, 0xffffff00, 0xff00ff00, 0xff00ffff, 0xff0000ff, 0xffff00ff, 0xffff0000
    };
    private final float[] hsv = new float[3];
    private final NexogramDesignSlider[] bars = new NexogramDesignSlider[3];
    private final TextView[] values = new TextView[3];
    private final GradientDrawable swatch = new GradientDrawable();
    private final int surface, text, secondary;
    private final EditText hex;
    private final TextView error;
    private final Utilities.Callback<Integer> preview;
    private final AlertDialog dialog;
    private final ImageView copy, pin;
    private final NexogramSwatchStrip strip;
    private final int original;
    private final TextView visibleTone;
    private final NexogramDesignPreview chat;
    private final Slot selectedSlot;
    private boolean updating, edited;
    private int current;

    static void open(BaseFragment parent, NexogramStudioSession session, Section page, Slot slot,
                     Utilities.Callback<Integer> apply) {
        Context context = parent.getParentActivity();
        if (context == null) return;
        NexogramDesignPreview sample = new NexogramDesignPreview(context);
        sample.showCamera(slot == Slot.VIDEO || slot == Slot.RING);
        String inherit = slot.parent == null ? null
                : LocaleController.formatString(R.string.NexogramStudioFollow, label(slot.parent));
        new NexogramColorPicker(parent, label(slot), resolved(session.value(), slot), sample, 146,
                color -> sample.bind(session.preview(slot, color), page, session.shape()), apply, inherit, session.value(), slot);
    }

    public static void openQr(BaseFragment parent, int initial, Utilities.Callback<Integer> apply) {
        Context context = parent.getParentActivity();
        if (context == null) return;
        FrameLayout sample = new FrameLayout(context);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setOrientation(GradientDrawable.Orientation.TL_BR);
        sample.setBackground(bg);
        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.msg_qrcode);
        icon.setPadding(dp(7), dp(7), dp(7), dp(7));
        icon.setBackground(Theme.createRoundRectDrawable(dp(11), Color.WHITE));
        sample.addView(icon, new FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER));
        new NexogramColorPicker(parent, getString(R.string.NexogramStudioQrColor), initial, sample, 84,
                color -> {
                    int[] palette = NexogramQrColorLogic.fromArgb(color);
                    bg.setColors(new int[]{palette[0], palette[1]});
                    icon.setColorFilter(palette[2]);
                }, apply, null, NexogramConfig.getDesign(), null);
    }

    private NexogramColorPicker(BaseFragment parent, String title, int initial, View sample, int sampleHeight,
                                 Utilities.Callback<Integer> preview, Utilities.Callback<Integer> apply,
                                 String inherit, NexogramDesign design, Slot slot) {
        boolean studio = slot != null;
        original = studio ? design.raw(slot) : initial | 0xff000000;
        Context context = sample.getContext();
        this.preview = preview;
        Theme.ResourcesProvider provider = parent.getResourceProvider();
        surface = Theme.getColor(Theme.key_dialogBackground, provider);
        text = Theme.getColor(Theme.key_dialogTextBlack, provider);
        secondary = NexogramDesign.readable(Theme.getColor(Theme.key_dialogTextGray, provider), surface, 4.5);
        int accent = NexogramDesign.readable(Theme.getColor(Theme.key_dialogTextBlue2, provider), surface, 4.5);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        // Keep the preview in view until the user actually chooses to type a HEX value.
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        root.setPadding(dp(20), 0, dp(20), dp(4));
        root.addView(sample, -1, dp(sampleHeight));
        selectedSlot = slot;
        chat = studio ? (NexogramDesignPreview) sample : null;
        if (studio && hasDisplayTone(slot)) {
            visibleTone = label(context, "", 13, secondary, false);
            visibleTone.setPadding(dp(4), dp(6), dp(4), 0);
            root.addView(visibleTone, -1, -2);
        } else {
            visibleTone = null;
        }
        if (!studio) {
            TextView detail = label(context, getString(R.string.NexogramStudioQrHint), 14, secondary, false);
            detail.setPadding(0, dp(9), 0, 0);
            root.addView(detail, -1, -2);
        }
        LinearLayout code = new LinearLayout(context);
        code.setGravity(Gravity.CENTER_VERTICAL);
        code.setPadding(0, dp(6), 0, dp(6));
        root.addView(code, -1, -2);
        copy = new ImageView(context);
        swatch.setShape(GradientDrawable.OVAL);
        swatch.setStroke(dp(1), alpha(text, 60));
        copy.setBackground(new InsetDrawable(swatch, dp(5)));
        copy.setImageResource(R.drawable.msg_copy);
        copy.setScaleType(ImageView.ScaleType.CENTER);
        copy.setOnClickListener(v -> {
            String value = NexogramDesign.hex(current);
            AndroidUtilities.addToClipboard(value);
            NexogramPng.toast(context, LocaleController.formatString(R.string.NexogramStudioCopiedHex, value));
        });
        code.addView(copy, dp(48), dp(48));
        hex = new EditText(context);
        hex.setSingleLine();
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hex.setImeOptions(EditorInfo.IME_ACTION_DONE);
        hex.setHint("#215FC7");
        hex.setTextColor(text);
        hex.setHintTextColor(secondary);
        hex.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        hex.setTypeface(Typeface.MONOSPACE);
        hex.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        hex.setSelectAllOnFocus(true);
        hex.setContentDescription(getString(R.string.NexogramStudioHex));
        hex.setBackground(Theme.createRoundRectDrawable(dp(12), alpha(text, 15)));
        hex.setPadding(dp(12), dp(8), dp(12), dp(8));
        hex.setMinHeight(dp(48));
        hex.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            if (NexogramDesign.parseHex(v.getText().toString()) != 0) {
                org.telegram.messenger.AndroidUtilities.hideKeyboard(v);
                root.requestFocus();
            }
            return true;
        });
        LinearLayout.LayoutParams params = weight();
        params.setMarginStart(dp(4));
        code.addView(hex, params);
        pin = new ImageView(context);
        pin.setScaleType(ImageView.ScaleType.CENTER);
        pin.setBackground(Theme.createRadSelectorDrawable(alpha(accent, 24), 24, 24));
        code.addView(pin, dp(48), dp(48));
        error = label(context, getString(R.string.NexogramStudioBadHex), 14,
                NexogramDesign.readable(0xffcf3348, surface, 4.5), false);
        error.setVisibility(View.GONE);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(error, -1, -2);
        strip = new NexogramSwatchStrip(context, design, surface, color -> {
            edited = true;
            Color.colorToHSV(color, hsv);
            update(color, false);
            AndroidUtilities.hideKeyboard(hex);
            root.requestFocus();
        });
        root.addView(strip, -1, dp(48));
        pin.setOnClickListener(v -> {
            if (!NexogramConfig.updateSwatches(current, true)) {
                NexogramPng.toast(context, getString(R.string.NexogramStudioPinFull));
                return;
            }
            strip.reload();
            refreshActions();
        });

        final int[] labels = {R.string.NexogramStudioHue, R.string.NexogramStudioSaturation,
                R.string.NexogramStudioBrightness};
        for (int i = 0; i < bars.length; i++) {
            final int channel = i;
            String name = getString(labels[i]);
            LinearLayout row = new LinearLayout(context);
            row.addView(label(context, name, 14, text, true), weight());
            values[i] = label(context, "", 14, secondary, false);
            row.addView(values[i], -2, -2);
            root.addView(row, -1, -2);
            NexogramDesignSlider bar = bars[i] = new NexogramDesignSlider(context, name, i == 0 ? 360 : 100);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    if (updating || !fromUser) return;
                    edited = true;
                    hsv[channel] = channel == 0 ? progress : progress / 100f;
                    update(Color.HSVToColor(hsv), false);
                }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            root.addView(bar, -1, dp(44));
        }

        dialog = new AlertDialog.Builder(context, provider)
                .setTitle(title).setView(root)
                .setPositiveButton(getString(R.string.Done), (d, which) -> {
                    if (edited) NexogramConfig.updateSwatches(current, false);
                    if (edited || !studio) apply.run(NexogramSwatches.selection(original, current, edited));
                })
                .setNegativeButton(getString(R.string.Cancel), null).create();
        if (studio) {
            if (inherit != null) option(root, inherit, accent, () -> apply.run(NexogramDesign.INHERIT));
            option(root, getString(R.string.NexogramStudioDefault), accent, () -> apply.run(NexogramDesign.THEME));
        }
        hex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (updating) return;
                int color = NexogramDesign.parseHex(s.toString());
                setValid(color != 0);
                if (color == 0) return;
                edited = true;
                Color.colorToHSV(color, hsv);
                update(color, true);
            }
        });
        Color.colorToHSV(initial, hsv);
        if (parent.showDialog(dialog) == null) return;
        update(initial | 0xff000000, false);
    }

    private void option(LinearLayout root, String title, int accent, Runnable action) {
        TextView button = label(root.getContext(), title, 15, accent, true);
        button.setPadding(dp(8), dp(8), dp(8), dp(8));
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setBackground(Theme.createRadSelectorDrawable(alpha(accent, 28), 14, 14));
        button.setOnClickListener(v -> {
            action.run();
            dialog.dismiss();
        });
        root.addView(button, -1, -2);
    }

    private void setValid(boolean ok) {
        error.setVisibility(ok ? View.GONE : View.VISIBLE);
        copy.setEnabled(ok);
        pin.setEnabled(ok);
        copy.setAlpha(ok ? 1f : .45f);
        pin.setAlpha(ok ? 1f : .45f);
        View done = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        if (done == null) return;
        done.setEnabled(ok);
        done.setAlpha(ok ? 1f : .45f);
    }

    private void refreshActions() {
        boolean pinned = strip.pinned(current);
        if (pin.getDrawable() == null || pin.isSelected() != pinned) {
            pin.setSelected(pinned);
            pin.setImageResource(pinned ? R.drawable.msg_unfave : R.drawable.msg_fave);
            pin.setContentDescription(getString(pinned ? R.string.NexogramStudioUnpinColor : R.string.NexogramStudioPinColor));
        }
        pin.setColorFilter(pinned ? NexogramDesign.readable(current, surface, 3) : secondary);
        copy.setColorFilter(NexogramDesign.foreground(current));
        copy.setContentDescription(LocaleController.formatString(R.string.NexogramStudioCopyHex, NexogramDesign.hex(current)));
        strip.highlight(current);
    }

    private void update(int color, boolean typing) {
        updating = true;
        current = color;
        swatch.setColor(color);
        refreshActions();
        setValid(true);
        if (!typing) {
            hex.setText(NexogramDesign.hex(color));
            hex.setSelection(hex.length());
        }
        for (int i = 0; i < bars.length; i++) {
            int value = Math.round(i == 0 ? hsv[0] : hsv[i] * 100f);
            bars[i].setProgress(value);
            values[i].setText(value + (i == 0 ? "°" : "%"));
        }
        int hue = NexogramQrColorLogic.hsvToRgb(hsv[0], 1, 1);
        int bright = NexogramQrColorLogic.hsvToRgb(hsv[0], hsv[1], 1);
        bars[0].colors(hue, surface, SPECTRUM);
        bars[1].colors(bright, surface, Color.WHITE, hue);
        bars[2].colors(color, surface, Color.BLACK, bright);
        updating = false;
        preview.run(NexogramSwatches.selection(original, color, edited));
        if (visibleTone != null) {
            int shown = chat.displayTone(selectedSlot);
            visibleTone.setText(LocaleController.formatString(shown == color
                    ? R.string.NexogramStudioDisplayExact : R.string.NexogramStudioDisplayAdjusted,
                    NexogramDesign.hex(shown)));
        }
    }
}
