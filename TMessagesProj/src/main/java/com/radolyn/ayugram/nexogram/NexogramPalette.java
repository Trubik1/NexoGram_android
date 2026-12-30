package com.radolyn.ayugram.nexogram;

import static com.radolyn.ayugram.nexogram.NexogramDesign.Slot.*;

import org.telegram.ui.ActionBar.Theme;

/** Display-only colour overrides. The Telegram theme tables and per-chat wallpapers stay intact. */
public final class NexogramPalette {
    private NexogramPalette() {}

    public static int apply(int key, int base) {
        NexogramDesign d = NexogramConfig.getDesign();
        if (!d.isCustomized()) return base;
        if (key == Theme.key_chat_inBubble || key == Theme.key_chat_inBubbleSelected)
            return d.bubble(false, base, key == Theme.key_chat_inBubbleSelected);
        if (key == Theme.key_chat_outBubble || key == Theme.key_chat_outBubbleSelected)
            return d.bubble(true, base, key == Theme.key_chat_outBubbleSelected);
        if (d.has(OUTGOING)) {
            if (key == Theme.key_chat_outBubbleGradient1 || key == Theme.key_chat_outBubbleGradient2
                    || key == Theme.key_chat_outBubbleGradient3 || key == Theme.key_chat_outBubbleGradientAnimated) return 0;
            if (key == Theme.key_chat_messageTextOut || key == Theme.key_chat_messageLinkOut)
                return NexogramDesign.readable(base, d.color(OUTGOING, 0), 4.5);
            if (key == Theme.key_chat_outTimeText || key == Theme.key_chat_outTimeSelectedText
                    || key == Theme.key_chat_outSentCheck || key == Theme.key_chat_outSentCheckSelected
                    || key == Theme.key_chat_outSentCheckRead || key == Theme.key_chat_outSentCheckReadSelected
                    || key == Theme.key_chat_outSentClock || key == Theme.key_chat_outSentClockSelected
                    || key == Theme.key_chat_outAudioDurationText)
                return NexogramDesign.readable(base, d.color(OUTGOING, 0), 3.5);
        }
        if (d.has(INCOMING)) {
            if (key == Theme.key_chat_messageTextIn || key == Theme.key_chat_messageLinkIn)
                return NexogramDesign.readable(base, d.color(INCOMING, 0), 4.5);
            if (key == Theme.key_chat_inTimeText || key == Theme.key_chat_inTimeSelectedText
                    || key == Theme.key_chat_inAudioDurationText)
                return NexogramDesign.readable(base, d.color(INCOMING, 0), 3.5);
        }

        if (key == Theme.key_chats_actionBackground || key == Theme.key_featuredStickers_addButton)
            return d.color(BUTTONS, base);
        if (d.has(BUTTONS)) {
            if (key == Theme.key_chats_actionPressedBackground || key == Theme.key_featuredStickers_addButtonPressed)
                return NexogramDesign.blend(d.color(BUTTONS, base), 0xff000000, 0.13f);
            if (key == Theme.key_chats_actionIcon || key == Theme.key_featuredStickers_buttonText)
                return NexogramDesign.foreground(d.color(BUTTONS, base));
            if (key == Theme.key_dialogButton)
                return NexogramDesign.readable(d.color(BUTTONS, base), Theme.getColor(Theme.key_dialogBackground), 4.5);
        }
        if (key == Theme.key_player_progress || key == Theme.key_switchTrackChecked
                || key == Theme.key_switchTrackBlueChecked || key == Theme.key_radioBackgroundChecked
                || key == Theme.key_dialogRadioBackgroundChecked) return d.color(SLIDERS, base);
        if (key == Theme.key_chats_unreadCounter || key == Theme.key_chats_tabUnreadActiveBackground)
            return d.color(CHIPS, base);
        if (key == Theme.key_chats_unreadCounterText && d.has(CHIPS))
            return NexogramDesign.foreground(d.color(CHIPS, base));
        if (d.has(CHIPS) && (key == Theme.key_glass_tabSelected || key == Theme.key_glass_tabSelectedText
                || key == Theme.key_actionBarTabActiveText || key == Theme.key_actionBarTabLine
                || key == Theme.key_profile_tabSelectedText || key == Theme.key_profile_tabSelectedLine)) {
            int surface = Theme.getColor(Theme.key_windowBackgroundWhite);
            int color = d.color(CHIPS, base);
            return NexogramDesign.readable(color, NexogramDesign.blend(surface, color, .15f), 4.5);
        }
        if (d.has(ACCENT) && (key == Theme.key_dialogTextBlue2 || key == Theme.key_windowBackgroundWhiteBlueText)) {
            int surface = key == Theme.key_dialogTextBlue2 ? Theme.key_dialogBackground : Theme.key_windowBackgroundWhite;
            return NexogramDesign.readable(d.color(ACCENT, base), Theme.getColor(surface), 4.5);
        }
        if (key == Theme.key_chat_messagePanelCursor) return d.color(CURSOR, base);
        return base;
    }

    /** Composer-only keys such as glass_defaultIcon also exist outside the input panel. */
    public static int composer(int key, int base, boolean video) {
        NexogramDesign d = NexogramConfig.getDesign();
        if (key == Theme.key_chat_messagePanelVoiceBackground) return d.color(video ? VIDEO : VOICE, base);
        if (key == Theme.key_chat_recordVoiceCancel || key == Theme.key_chat_messagePanelVoiceLock
                || key == Theme.key_chat_messagePanelVoiceDelete || key == Theme.key_chat_recordedVoicePlayPause)
            return d.color(RECORD_CONTROLS, base);
        if (key == Theme.key_chat_recordedVoiceProgress || key == Theme.key_chat_recordedVoiceDot)
            return d.color(WAVE, base);
        if (key == Theme.key_chat_messagePanelSend) return d.color(SEND, base);
        if (key == Theme.key_chat_messagePanelCursor) return d.color(CURSOR, base);
        if (key == Theme.key_chat_messagePanelIcons || key == Theme.key_glass_defaultIcon)
            return d.color(INPUT_ICONS, base);
        return base;
    }

    public static int recording(boolean video, int base) {
        return NexogramConfig.getDesign().color(video ? VIDEO : VOICE, base);
    }

    public static int recordingIcon(boolean video, int base) {
        int background = recording(video, 0);
        return background == 0 ? base : NexogramDesign.foreground(background);
    }

    public static int control(int base) {
        return NexogramConfig.getDesign().color(RECORD_CONTROLS, base);
    }

    public static int wave(int base) {
        return NexogramConfig.getDesign().color(WAVE, base);
    }

    public static int send(int base) {
        return NexogramConfig.getDesign().color(SEND, base);
    }

    public static int inputIcon(int base) {
        return NexogramConfig.getDesign().color(INPUT_ICONS, base);
    }

    public static int chips(int accent, int background) {
        NexogramDesign d = NexogramConfig.getDesign();
        return NexogramDesign.readable(d.color(CHIPS, accent), background, 4.5);
    }
}
