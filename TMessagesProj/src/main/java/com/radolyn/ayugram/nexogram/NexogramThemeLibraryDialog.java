package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.radolyn.ayugram.nexogram.NexogramDesign.Slot;
import com.radolyn.ayugram.nexogram.NexogramThemeLibrary.Entry;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

import static com.radolyn.ayugram.nexogram.NexogramDesign.*;
import static com.radolyn.ayugram.nexogram.NexogramDesignUi.*;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.formatString;
import static org.telegram.messenger.LocaleController.getString;

/** All operations except opening a snapshot affect the local shelf only. Opening edits the Studio draft. */
final class NexogramThemeLibraryDialog {
    private final NexogramDesignStudio studio;
    private final NexogramStudioSession session;
    private final Context context;
    private final TextView subtitle;
    private final ImageView add, palette;
    private String stored;
    private NexogramThemeLibrary library;

    NexogramThemeLibraryDialog(NexogramDesignStudio studio, NexogramStudioSession session, Context context) {
        this.studio = studio;
        this.session = session;
        this.context = context;
        subtitle = label(context, "", 14, secondary(), false);
        subtitle.setSingleLine();
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        add = icon(R.drawable.msg_add, getString(R.string.NexogramStudioLibraryNew));
        palette = icon(R.drawable.msg_palette, null);
        load();
    }

    private void load() {
        stored = NexogramConfig.themeLibraryData();
        library = NexogramThemeLibrary.read(stored);
    }

    private ImageView icon(int resource, String description) {
        ImageView view = new ImageView(context);
        view.setImageResource(resource);
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setColorFilter(secondary());
        if (description != null) {
            view.setContentDescription(description);
            view.setBackground(Theme.createRadSelectorDrawable(alpha(text(), 24), 24, 24));
        } else {
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        return view;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout row() {
        LinearLayout view = new LinearLayout(context);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setMinimumHeight(dp(64));
        view.setPaddingRelative(dp(8), dp(4), dp(6), dp(4));
        return view;
    }

    View launcher() {
        LinearLayout row = row();
        row.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(18), surface(), blend(surface(), text(), .08f)));
        row.addView(palette, dp(44), dp(48));
        LinearLayout labels = column();
        labels.setPaddingRelative(dp(6), 0, dp(4), 0);
        labels.addView(label(context, getString(R.string.NexogramStudioLibrary), 16, text(), true));
        labels.addView(subtitle, -1, -2);
        row.addView(labels, weight());
        row.addView(add, dp(48), dp(48));
        add.setOnClickListener(v -> {
            load();
            if (library.isFull()) show();
            else name(null);
        });
        row.setOnClickListener(v -> show());
        return row;
    }

    void refresh() {
        int accent = readable(resolved(session.value(), Slot.ACCENT), surface(), 3);
        add.setColorFilter(accent);
        palette.setColorFilter(accent);
        add.setVisibility(library.isFull() ? View.GONE : View.VISIBLE);
        String status = library.entries().isEmpty() ? getString(R.string.NexogramStudioLibraryNew)
                : getString(R.string.NexogramStudioLibraryOnDevice) + " · " + library.entries().size();
        for (Entry entry : library.entries()) {
            if (entry.matches(session.value(), session.shape())) {
                status = entry.name;
                break;
            }
        }
        subtitle.setText(status);
    }

    private void show() {
        if (studio.getParentActivity() == null) return;
        load();
        refresh();
        LinearLayout list = column();
        list.setPadding(dp(14), 0, dp(14), dp(6));
        AlertDialog dialog = new AlertDialog.Builder(context, studio.getResourceProvider())
                .setTitle(getString(R.string.NexogramStudioLibrary))
                .setView(list).setNegativeButton(getString(R.string.Close), null).create();
        int background = Theme.getColor(Theme.key_dialogBackground);
        int ink = Theme.getColor(Theme.key_dialogTextBlack);
        int muted = readable(Theme.getColor(Theme.key_dialogTextGray), background, 4.5);
        int hint = library.isFull() ? R.string.NexogramStudioLibraryFull : library.entries().isEmpty()
                ? R.string.NexogramStudioLibraryEmpty : R.string.NexogramStudioLibraryHelp;
        TextView help = label(context, getString(hint), 14, muted, false);
        help.setPadding(dp(8), 0, dp(8), dp(12));
        list.addView(help, -1, -2);
        if (library.entries().isEmpty()) {
            NexogramDesignPreview preview = new NexogramDesignPreview(context);
            preview.bind(session.value(), NexogramStudioSession.Section.CHAT, session.shape());
            list.addView(preview, -1, dp(156));
        }
        if (!library.isFull()) {
            int color = resolved(session.value(), Slot.BUTTONS);
            TextView save = label(context, getString(R.string.NexogramStudioLibraryNew), 15, foreground(color), true);
            save.setGravity(Gravity.CENTER);
            save.setMinHeight(dp(48));
            save.setPadding(dp(12), dp(8), dp(12), dp(8));
            save.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), color, blend(color, foreground(color), .12f)));
            save.setOnClickListener(v -> {
                dialog.dismiss();
                name(null);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, dp(6), 0, dp(12));
            list.addView(save, lp);
        }
        for (Entry entry : library.entries()) {
            LinearLayout row = row();
            boolean current = entry.matches(session.value(), session.shape());
            int tint = resolved(entry.theme.design, Slot.ACCENT);
            int base = current ? blend(background, tint, .12f) : background;
            row.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(16), base, blend(base, ink, .08f)));
            row.setSelected(current);
            row.addView(new Tile(context, entry.theme, base), dp(56), dp(48));
            LinearLayout labels = column();
            labels.setPaddingRelative(dp(12), 0, dp(4), 0);
            TextView title = label(context, entry.name, 16, readable(ink, base, 4.5), true);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(title, -1, -2);
            String caption = current ? getString(R.string.NexogramStudioLibraryCurrent)
                    : label(entry.theme.shape) + " · " + hex(tint);
            labels.addView(label(context, caption, 13, readable(current ? tint : muted, base, 4.5), current));
            row.addView(labels, weight());
            ImageView more = icon(R.drawable.ic_ab_other, formatString(R.string.NexogramStudioLibraryMore, entry.name));
            more.setColorFilter(readable(muted, base, 3));
            more.setOnClickListener(v -> {
                dialog.dismiss();
                actions(entry);
            });
            row.addView(more, dp(48), dp(48));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                studio.importTheme(entry.theme);
            });
            list.addView(row, -1, -2);
        }
        studio.showDialog(dialog);
    }

    private void actions(Entry entry) {
        CharSequence[] commands = {getString(R.string.NexogramStudioLibraryShare), getString(R.string.Rename),
                getString(R.string.NexogramStudioLibraryUpdate), getString(R.string.Delete)};
        int[] icons = {R.drawable.msg_share, R.drawable.msg_edit, R.drawable.msg_reset, R.drawable.msg_delete};
        studio.showDialog(new AlertDialog.Builder(context, studio.getResourceProvider())
                .setTitle(entry.name).setItems(commands, icons, (d, index) -> {
                    d.dismiss();
                    switch (index) {
                        case 0: NexogramThemeCard.show(context, entry.theme.design, entry.theme.shape); break;
                        case 1: name(entry); break;
                        case 2: confirm(entry, false); break;
                        case 3: confirm(entry, true); break;
                    }
                }).setNegativeButton(getString(R.string.Cancel), (d, index) -> show()).create());
    }

    private NexogramThemeShare draft() {
        return NexogramThemeShare.capture(session.value(), session.shape());
    }

    private void confirm(Entry entry, boolean delete) {
        int title = delete ? R.string.Delete : R.string.NexogramStudioLibraryUpdate;
        int message = delete ? R.string.NexogramStudioLibraryAskDelete : R.string.NexogramStudioLibraryAskUpdate;
        NexogramThemeShare snapshot = draft();
        studio.showDialog(new AlertDialog.Builder(context, studio.getResourceProvider())
                .setTitle(getString(title)).setMessage(formatString(message, entry.name))
                .setPositiveButton(getString(title), (d, index) -> {
                    if (delete) library.delete(entry);
                    else library.update(entry, snapshot);
                    persist();
                })
                .setNegativeButton(getString(R.string.Cancel), (d, index) -> show()).create());
    }

    private void name(Entry entry) {
        LinearLayout form = column();
        form.setPadding(dp(20), 0, dp(20), dp(6));
        int background = Theme.getColor(Theme.key_dialogBackground);
        int muted = readable(Theme.getColor(Theme.key_dialogTextGray), background, 4.5);
        EditText input = new EditText(context);
        input.setHint(getString(R.string.NexogramStudioLibraryName));
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        input.setHintTextColor(muted);
        input.setSingleLine();
        input.setMinHeight(dp(52));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4 * NexogramThemeLibrary.MAX_NAME)});
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        if (entry != null) {
            input.setText(entry.name);
            input.selectAll();
        }
        form.addView(input, -1, -2);
        TextView hint = label(context, getString(R.string.NexogramStudioLibraryNameHint), 14, muted, false);
        hint.setPadding(0, dp(6), 0, 0);
        form.addView(hint, -1, -2);
        NexogramThemeShare snapshot = draft();
        AlertDialog dialog = new AlertDialog.Builder(context, studio.getResourceProvider())
                .setTitle(getString(entry == null ? R.string.NexogramStudioLibraryNew : R.string.Rename))
                .setView(form).setPositiveButton(getString(R.string.Save), null)
                .setNegativeButton(getString(R.string.Cancel), null).create();
        if (studio.showDialog(dialog) == null) return;
        View save = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        save.setOnClickListener(v -> {
            String name = input.getText().toString();
            NexogramThemeLibrary.Result result = entry == null ? library.add(name, snapshot) : library.rename(entry, name);
            if (result != NexogramThemeLibrary.Result.OK) {
                int message = result == NexogramThemeLibrary.Result.EXISTS ? R.string.NexogramStudioLibraryConflict
                        : result == NexogramThemeLibrary.Result.FULL ? R.string.NexogramStudioLibraryFull
                        : R.string.NexogramStudioLibraryInvalid;
                input.setError(getString(message));
                return;
            }
            AndroidUtilities.hideKeyboard(input);
            dialog.dismiss();
            persist();
        });
        input.setOnEditorActionListener((v, action, event) ->
                action == EditorInfo.IME_ACTION_DONE && save.performClick());
        input.requestFocus();
        input.post(() -> {
            if (input.isAttachedToWindow()) AndroidUtilities.showKeyboard(input);
        });
    }

    private void persist() {
        if (!NexogramConfig.setThemeLibrary(stored, library)) {
            NexogramPng.toast(context, getString(R.string.NexogramStudioLibraryChanged));
        }
        show();
    }

    /** A literal mini chat, including the saved silhouette, radius, overlay and opacity. */
    private static final class Tile extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape;
        private final int paper, accent, incoming, outgoing, outline;
        private final float radius;

        Tile(Context context, NexogramThemeShare theme, int surface) {
            super(context);
            NexogramDesign d = theme.design;
            shape = NexogramShapePath.fit(theme.shape, new RectF(37, 5, 51, 19));
            accent = resolved(d, Slot.ACCENT);
            int overlay = d.wallpaperOverlay();
            int base = blend(surface, accent, .07f);
            paper = blend(base, overlay | 0xff000000, (overlay >>> 24) / 255f);
            incoming = d.bubble(false, theme(Slot.INCOMING), false);
            outgoing = d.bubble(true, theme(Slot.OUTGOING), false);
            outline = alpha(foreground(paper), 48);
            radius = .22f * d.bubbleRadiusDp(SharedConfig.bubbleRadius);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.scale(getWidth() / 56f, getHeight() / 48f);
            rounded(canvas, 1, 1, 55, 47, 12, paper);
            rounded(canvas, 6, 12, 32, 22, radius, incoming);
            rounded(canvas, 18, 26, 50, 37, radius, outgoing);
            p.setStyle(Paint.Style.FILL);
            p.setColor(accent);
            canvas.drawPath(shape, p);
            canvas.restore();
        }

        private void rounded(Canvas canvas, float left, float top, float right, float bottom, float r, int color) {
            p.setColor(color);
            p.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(left, top, right, bottom, r, r, p);
            p.setColor(outline);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(.7f);
            canvas.drawRoundRect(left, top, right, bottom, r, r, p);
        }
    }
}
