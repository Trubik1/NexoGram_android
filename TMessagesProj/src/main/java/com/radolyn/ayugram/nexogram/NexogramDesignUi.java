package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.radolyn.ayugram.nexogram.NexogramDesign.Level;
import com.radolyn.ayugram.nexogram.NexogramDesign.Preset;
import com.radolyn.ayugram.nexogram.NexogramDesign.Slot;
import com.radolyn.ayugram.nexogram.NexogramStudioSession.Section;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

final class NexogramDesignUi {
    private NexogramDesignUi() {}

    static int base(int key) {
        // Read the underlying Telegram color even when previewing a reset of an applied override.
        return Theme.getColor(key, null, true);
    }

    static int theme(Slot slot) {
        switch (slot) {
            case ACCENT: return base(Theme.key_windowBackgroundWhiteBlueText);
            case BUTTONS: return base(Theme.key_chats_actionBackground);
            case SLIDERS: return base(Theme.key_switchTrackChecked);
            case CHIPS: return base(Theme.key_glass_tabSelectedText);
            case VOICE: return base(Theme.key_chat_messagePanelVoiceBackground);
            case VIDEO: return base(Theme.key_chat_messagePanelVoiceBackground);
            case RING: return base(Theme.key_chat_messagePanelVoiceBackground);
            case WAVE: return base(Theme.key_chat_messagePanelVoiceBackground);
            case RECORD_CONTROLS: return base(Theme.key_chat_recordVoiceCancel);
            case DICTATION: return base(Theme.key_chat_messagePanelSend);
            case INPUT_ICONS: return base(Theme.key_chat_messagePanelIcons);
            case CURSOR: return base(Theme.key_chat_messagePanelCursor);
            case SEND: return base(Theme.key_chat_messagePanelSend);
            case FOCUS: return base(Theme.key_chat_messagePanelCursor);
            case INPUT_SCROLL: return base(Theme.key_chat_messagePanelCursor);
            case CHAT_SCROLL: return base(Theme.key_windowBackgroundWhiteGrayText2);
            case INCOMING: return base(Theme.key_chat_inBubble);
            case INCOMING_TEXT: return base(Theme.key_chat_messageTextIn);
            case OUTGOING: return base(Theme.key_chat_outBubble);
            case OUTGOING_TEXT: return base(Theme.key_chat_messageTextOut);
            case GLASS: return base(Theme.key_windowBackgroundWhite);
            case WALLPAPER: return base(Theme.key_chat_wallpaper) | 0xff000000;
            default: throw new AssertionError(slot);
        }
    }

    static int resolved(NexogramDesign design, Slot slot) {
        return design.color(slot, theme(slot));
    }

    static int wallpaper(NexogramDesign design) {
        return design.wallpaperSurface(base(Theme.key_chat_wallpaper), surface());
    }

    static int panel(NexogramDesign design) {
        return design.panelSurface(base(Theme.key_chat_messagePanelBackground), wallpaper(design));
    }

    static boolean hasDisplayTone(Slot slot) {
        switch (slot) {
            case INCOMING_TEXT: case OUTGOING_TEXT: case INPUT_ICONS: case CURSOR:
            case INPUT_SCROLL: case CHAT_SCROLL: case WAVE: case RECORD_CONTROLS:
            case FOCUS: case DICTATION: return true;
            default: return false;
        }
    }

    static int displayTone(NexogramDesign design, Slot slot) {
        if (!hasDisplayTone(slot)) return resolved(design, slot);
        if (slot == Slot.INCOMING_TEXT || slot == Slot.OUTGOING_TEXT) {
            boolean outgoing = slot == Slot.OUTGOING_TEXT;
            int color = design.bubble(outgoing, theme(outgoing ? Slot.OUTGOING : Slot.INCOMING), false);
            return design.bubbleTextOn(outgoing, theme(slot), NexogramDesign.over(color, wallpaper(design)));
        }
        int surface = slot == Slot.CHAT_SCROLL ? wallpaper(design) : panel(design);
        return design.onSurface(slot, theme(slot), surface, 3.0);
    }

    static int surface() { return base(Theme.key_windowBackgroundWhite); }
    static int text() { return base(Theme.key_windowBackgroundWhiteBlackText); }
    static int secondary() {
        return NexogramDesign.readable(base(Theme.key_windowBackgroundWhiteGrayText2), surface(), 4.5);
    }

    static int alpha(int color, int alpha) {
        return (color & 0x00ffffff) | (alpha << 24);
    }

    static TextView label(Context context, String value, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    }

    static int icon(Section value) {
        switch (value) {
            case PALETTE: return R.drawable.msg_palette;
            case RECORDING: return R.drawable.msg_voicechat;
            case INPUT: return R.drawable.msg_edit;
            case CHAT: return R.drawable.msg_message;
            case GLASS_PANEL: return R.drawable.msg_theme;
            default: throw new AssertionError(value);
        }
    }

    static String hint(Section value) {
        switch (value) {
            case PALETTE: return getString(R.string.NexogramStudioHintPalette);
            case RECORDING: return getString(R.string.NexogramStudioHintRecording);
            case INPUT: return getString(R.string.NexogramStudioHintInput);
            case CHAT: return getString(R.string.NexogramStudioHintChat);
            case GLASS_PANEL: return getString(R.string.NexogramStudioHintGlass);
            default: throw new AssertionError(value);
        }
    }

    static String label(Slot value) {
        switch (value) {
            case ACCENT: return getString(R.string.NexogramStudioAccent);
            case BUTTONS: return getString(R.string.NexogramStudioButtons);
            case SLIDERS: return getString(R.string.NexogramStudioSliders);
            case CHIPS: return getString(R.string.NexogramStudioChips);
            case VOICE: return getString(R.string.NexogramStudioVoice);
            case VIDEO: return getString(R.string.NexogramStudioVideo);
            case RING: return getString(R.string.NexogramStudioRing);
            case WAVE: return getString(R.string.NexogramStudioWave);
            case RECORD_CONTROLS: return getString(R.string.NexogramStudioRecordControls);
            case DICTATION: return getString(R.string.NexogramStudioDictation);
            case INPUT_ICONS: return getString(R.string.NexogramStudioInputIcons);
            case CURSOR: return getString(R.string.NexogramStudioCursor);
            case SEND: return getString(R.string.NexogramStudioSend);
            case FOCUS: return getString(R.string.NexogramStudioFocus);
            case INPUT_SCROLL: return getString(R.string.NexogramStudioInputScroll);
            case CHAT_SCROLL: return getString(R.string.NexogramStudioChatScroll);
            case INCOMING: return getString(R.string.NexogramStudioIncoming);
            case INCOMING_TEXT: return getString(R.string.NexogramStudioIncomingText);
            case OUTGOING: return getString(R.string.NexogramStudioOutgoing);
            case OUTGOING_TEXT: return getString(R.string.NexogramStudioOutgoingText);
            case GLASS: return getString(R.string.NexogramStudioGlass);
            case WALLPAPER: return getString(R.string.NexogramStudioWallpaper);
            default: throw new AssertionError(value);
        }
    }

    static String label(Level value) {
        switch (value) {
            case DENSITY: return getString(R.string.NexogramStudioDensity);
            case BLUR: return getString(R.string.NexogramStudioBlur);
            case WALLPAPER_STRENGTH: return getString(R.string.NexogramStudioWallpaperStrength);
            case BUBBLE_OPACITY: return getString(R.string.NexogramStudioBubbleOpacity);
            case BUBBLE_RADIUS: return getString(R.string.NexogramStudioBubbleRadius);
            default: throw new AssertionError(value);
        }
    }

    static String label(Preset value) {
        switch (value) {
            case SAPPHIRE: return getString(R.string.NexogramStudioSapphire);
            case CEDAR: return getString(R.string.NexogramStudioCedar);
            case GARNET: return getString(R.string.NexogramStudioGarnet);
            case AMETHYST: return getString(R.string.NexogramStudioAmethyst);
            case GRAPHITE: return getString(R.string.NexogramStudioGraphite);
            default: throw new AssertionError(value);
        }
    }

    private static boolean isRussian() {
        try {
            LocaleController.LocaleInfo info = LocaleController.getInstance().getCurrentLocaleInfo();
            return info != null && info.shortName != null && info.shortName.startsWith("ru");
        } catch (Throwable ignored) {
            return true;
        }
    }

    static String label(NexogramDesign.BubblePair pair) {
        return isRussian() ? pair.titleRu : pair.titleEn;
    }

    static String label(NexogramDesign.Shape shape) {
        return isRussian() ? shape.titleRu : shape.titleEn;
    }

    static String label(Section value) {
        switch (value) {
            case PALETTE: return getString(R.string.NexogramStudioPalette);
            case RECORDING: return getString(R.string.NexogramStudioRecording);
            case INPUT: return getString(R.string.NexogramStudioInput);
            case CHAT: return getString(R.string.NexogramStudioChat);
            case GLASS_PANEL: return getString(R.string.NexogramStudioGlassPanel);
            default: throw new AssertionError(value);
        }
    }

    static String status(NexogramDesign design, Slot slot) {
        int raw = design.raw(slot);
        if (raw != NexogramDesign.INHERIT && raw != NexogramDesign.THEME) return NexogramDesign.hex(raw);
        if (raw == NexogramDesign.INHERIT && slot.parent != null) {
            return LocaleController.formatString(R.string.NexogramStudioFollow, label(slot.parent));
        }
        if (slot == Slot.INCOMING_TEXT || slot == Slot.OUTGOING_TEXT) {
            return getString(R.string.NexogramStudioAutoContrast);
        }
        return getString(R.string.NexogramStudioDefault);
    }
}
