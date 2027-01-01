package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

import com.radolyn.ayugram.nexogram.NexogramChoiceChip;
import com.radolyn.ayugram.nexogram.NexogramPalette;

import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.MediaSenderFilter.Kind;

import java.util.EnumMap;

/** The sender picker and the active type chip share the same choices. */
final class MediaTypeChips extends HorizontalScrollView {
    private final EnumMap<Kind, NexogramChoiceChip> chips = new EnumMap<>(Kind.class);

    MediaTypeChips(Context context, Theme.ResourcesProvider resources, boolean voice,
                   Kind current, Utilities.Callback<Kind> select) {
        super(context);
        setHorizontalScrollBarEnabled(false);
        setClipToPadding(false);
        setPadding(dp(16), dp(2), dp(16), dp(6));
        LinearLayout row = new LinearLayout(context);
        addView(row, LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        int base = Theme.getColor(Theme.key_dialogBackground, resources);
        int text = Theme.getColor(Theme.key_dialogTextBlack, resources);
        int accent = NexogramPalette.chips(Theme.getColor(Theme.key_dialogTextBlue2, resources), base);
        Kind[] choices = voice ? new Kind[]{Kind.BOTH, Kind.VOICE, Kind.ROUND}
                : new Kind[]{Kind.BOTH, Kind.PHOTO, Kind.VIDEO};
        for (Kind kind : choices) {
            NexogramChoiceChip chip = new NexogramChoiceChip(context, title(kind), icon(kind), false);
            chip.colors(accent, base, text);
            chip.checked(current == kind, false);
            chip.setOnClickListener(v -> {
                for (Kind choice : choices) chips.get(choice).checked(choice == kind, true);
                center(chip, true);
                select.run(kind);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
            if (row.getChildCount() != 0) lp.setMarginStart(dp(6));
            row.addView(chip, lp);
            chips.put(kind, chip);
        }
        post(() -> center(chips.get(current), false));
    }

    private void center(NexogramChoiceChip chip, boolean animated) {
        if (chip == null) return;
        int target = chip.getLeft() - (getWidth() - getPaddingLeft() - getPaddingRight() - chip.getWidth()) / 2;
        if (animated && NexogramChoiceChip.motionEnabled()) smoothScrollTo(target, 0);
        else scrollTo(target, 0);
    }

    static void show(BaseFragment parent, boolean voice, Kind current, Utilities.Callback<Kind> select) {
        if (parent == null || parent.getParentActivity() == null) return;
        Theme.ResourcesProvider provider = parent.getResourceProvider();
        BottomSheet sheet = new BottomSheet(parent.getParentActivity(), false, provider);
        sheet.setTitle(getString(R.string.SharedMediaType), true);
        sheet.setCustomView(new MediaTypeChips(sheet.getContext(), provider, voice, current, picked -> {
            sheet.dismiss();
            select.run(picked);
        }));
        parent.showDialog(sheet);
    }

    static int icon(Kind kind) {
        switch (kind) {
            case VOICE: return R.drawable.msg_filled_data_voice;
            case ROUND: return R.drawable.input_video;
            case PHOTO: return R.drawable.msg_photos;
            case VIDEO: return R.drawable.msg_video;
            default: return 0;
        }
    }

    static String title(Kind kind) {
        switch (kind) {
            case VOICE: return getString(R.string.SharedMediaVoiceNotes);
            case ROUND: return getString(R.string.SharedMediaRoundVideos);
            case PHOTO: return getString(R.string.SharedMediaPhotoType);
            case VIDEO: return getString(R.string.SharedMediaVideoType);
            default: return getString(R.string.SharedMediaAnyType);
        }
    }
}
