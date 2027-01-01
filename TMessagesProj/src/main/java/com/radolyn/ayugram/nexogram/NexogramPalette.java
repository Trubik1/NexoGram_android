package com.radolyn.ayugram.nexogram;

import static com.radolyn.ayugram.nexogram.NexogramDesign.Slot.*;

import org.telegram.ui.ActionBar.Theme;

/** Display-only colour overrides. The Telegram theme tables and per-chat wallpapers stay intact. */
public final class NexogramPalette {
    private NexogramPalette() {}

    public static NexogramDesign displayDesign() {
        return NexogramMusicTheme.forDisplay(NexogramConfig.getDesign());
    }

    public static int apply(int key, int base) {
        return apply(key, base, null);
    }

    private static int base(Theme.ResourcesProvider provider, int key) {
        return provider == null ? Theme.getColor(key, null, true) : provider.getColor(key);
    }

    private static int paper(NexogramDesign d, Theme.ResourcesProvider provider) {
        return d.wallpaperSurface(base(provider, Theme.key_chat_wallpaper),
                base(provider, Theme.key_windowBackgroundWhite));
    }

    private static int panelInk(NexogramDesign d, NexogramDesign.Slot slot, int stock, Theme.ResourcesProvider provider) {
        if (!d.has(slot)) return stock;
        int panel = d.panelSurface(base(provider, Theme.key_chat_messagePanelBackground), paper(d, provider));
        return d.onSurface(slot, stock, panel, 3.0);
    }

    // Theme.getColor is a hot path. Resolve reply/voice ink only for keys that actually draw it.
    private static int secondaryText(NexogramDesign d, boolean outgoing, int background) {
        return d.bubbleText(outgoing, NexogramDesign.foreground(background), background);
    }

    public static int apply(int key, int base, Theme.ResourcesProvider provider) {
        NexogramDesign d = displayDesign();
        if (!d.isCustomized()) return base;
        if (key == Theme.key_chat_inBubble || key == Theme.key_chat_inBubbleSelected)
            return d.bubble(false, base, key == Theme.key_chat_inBubbleSelected);
        if (key == Theme.key_chat_outBubble || key == Theme.key_chat_outBubbleSelected)
            return d.bubble(true, base, key == Theme.key_chat_outBubbleSelected);
        if (key == Theme.key_chat_messageTextOut || key == Theme.key_chat_messageTextIn) {
            boolean outgoing = key == Theme.key_chat_messageTextOut;
            if (!d.has(outgoing ? OUTGOING : INCOMING) && !d.has(outgoing ? OUTGOING_TEXT : INCOMING_TEXT)
                    && d.level(NexogramDesign.Level.BUBBLE_OPACITY) < 0) return base;
            int stock = d.has(outgoing ? OUTGOING : INCOMING) ? 0
                    : base(provider, outgoing ? Theme.key_chat_outBubble : Theme.key_chat_inBubble);
            int background = d.bubble(outgoing, stock, false);
            if ((background >>> 24) < 255) background = NexogramDesign.over(background, paper(d, provider));
            return d.bubbleTextOn(outgoing, base, background);
        }
        if (d.has(OUTGOING)) {
            if (key == Theme.key_chat_outBubbleGradient1 || key == Theme.key_chat_outBubbleGradient2
                    || key == Theme.key_chat_outBubbleGradient3 || key == Theme.key_chat_outBubbleGradientAnimated) return 0;

            int outBg = d.color(OUTGOING, 0);
            if (key == Theme.key_chat_messageLinkOut)
                return NexogramDesign.readable(base, outBg, 4.5);
            if (key == Theme.key_chat_outBubbleGradientSelectedOverlay)
                return (NexogramDesign.foreground(outBg) & 0x00ffffff) | (0x24 << 24);
            if (key == Theme.key_chat_outTimeText || key == Theme.key_chat_outTimeSelectedText
                    || key == Theme.key_chat_outSentCheck || key == Theme.key_chat_outSentCheckSelected
                    || key == Theme.key_chat_outSentCheckRead || key == Theme.key_chat_outSentCheckReadSelected
                    || key == Theme.key_chat_outSentClock || key == Theme.key_chat_outSentClockSelected
                    || key == Theme.key_chat_outAudioDurationText || key == Theme.key_chat_outViews
                    || key == Theme.key_chat_outViewsSelected || key == Theme.key_chat_outMenu
                    || key == Theme.key_chat_outMenuSelected)
                return NexogramDesign.readable(base, outBg, 3.5);
            if (key == Theme.key_chat_outReplyLine || key == Theme.key_chat_outReplyLine2
                    || key == Theme.key_chat_outReplyNameText || key == Theme.key_chat_outForwardedNameText
                    || key == Theme.key_chat_outFileNameText || key == Theme.key_chat_outVoiceSeekbarFill
                    || key == Theme.key_chat_outLoader || key == Theme.key_chat_outLoaderSelected)
                return NexogramDesign.readable(secondaryText(d, true, outBg), outBg, 4.0);
            if (key == Theme.key_chat_outReplyMessageText || key == Theme.key_chat_outReplyMediaMessageText
                    || key == Theme.key_chat_outReplyMediaMessageSelectedText)
                return NexogramDesign.readable(NexogramDesign.blend(secondaryText(d, true, outBg), outBg, 0.22f), outBg, 3.5);
            if (key == Theme.key_chat_outVoiceSeekbar || key == Theme.key_chat_outVoiceSeekbarSelected)
                return (secondaryText(d, true, outBg) & 0x00ffffff) | (0x5e << 24);
        }
        if (d.has(INCOMING)) {
            int inBg = d.color(INCOMING, 0);
            if (key == Theme.key_chat_messageLinkIn)
                return NexogramDesign.readable(base, inBg, 4.5);
            if (key == Theme.key_chat_inBubbleSelectedOverlay)
                return (NexogramDesign.foreground(inBg) & 0x00ffffff) | (0x20 << 24);
            if (key == Theme.key_chat_inTimeText || key == Theme.key_chat_inTimeSelectedText
                    || key == Theme.key_chat_inAudioDurationText || key == Theme.key_chat_inViews
                    || key == Theme.key_chat_inViewsSelected || key == Theme.key_chat_inMenu
                    || key == Theme.key_chat_inMenuSelected)
                return NexogramDesign.readable(base, inBg, 3.5);
            if (key == Theme.key_chat_inReplyLine || key == Theme.key_chat_inReplyNameText
                    || key == Theme.key_chat_inForwardedNameText || key == Theme.key_chat_inFileNameText
                    || key == Theme.key_chat_inVoiceSeekbarFill || key == Theme.key_chat_inLoader
                    || key == Theme.key_chat_inLoaderSelected)
                return NexogramDesign.readable(secondaryText(d, false, inBg), inBg, 4.0);
            if (key == Theme.key_chat_inReplyMessageText || key == Theme.key_chat_inReplyMediaMessageText)
                return NexogramDesign.readable(NexogramDesign.blend(secondaryText(d, false, inBg), inBg, 0.22f), inBg, 3.5);
            if (key == Theme.key_chat_inVoiceSeekbar || key == Theme.key_chat_inVoiceSeekbarSelected)
                return (secondaryText(d, false, inBg) & 0x00ffffff) | (0x5e << 24);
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
        if (d.has(ACCENT)) {
            if (key == Theme.key_dialogTextBlue || key == Theme.key_dialogTextBlue2 || key == Theme.key_dialogTextBlue4)
                return d.onSurface(ACCENT, base, base(provider, Theme.key_dialogBackground), 4.5);
            if (key == Theme.key_windowBackgroundWhiteBlueText || key == Theme.key_windowBackgroundWhiteBlueText2
                    || key == Theme.key_windowBackgroundWhiteBlueText3 || key == Theme.key_windowBackgroundWhiteBlueText4
                    || key == Theme.key_windowBackgroundWhiteBlueText5 || key == Theme.key_windowBackgroundWhiteBlueText6
                    || key == Theme.key_windowBackgroundWhiteBlueText7 || key == Theme.key_windowBackgroundWhiteBlueHeader
                    || key == Theme.key_windowBackgroundWhiteBlueIcon)
                return d.onSurface(ACCENT, base, base(provider, Theme.key_windowBackgroundWhite),
                        key == Theme.key_windowBackgroundWhiteBlueIcon ? 3.0 : 4.5);
        }
        if (key == Theme.key_chat_messagePanelCursor) return panelInk(d, CURSOR, base, provider);
        return base;
    }

    /** Composer-only keys such as glass_defaultIcon also exist outside the input panel. */
    public static int composer(int key, int base, boolean video) {
        return composer(key, base, video, null);
    }

    public static int composer(int key, int base, boolean video, Theme.ResourcesProvider provider) {
        NexogramDesign d = displayDesign();
        if (key == Theme.key_chat_messagePanelVoiceBackground) return d.color(video ? VIDEO : VOICE, base);
        if (key == Theme.key_chat_recordVoiceCancel || key == Theme.key_chat_messagePanelVoiceLock
                || key == Theme.key_chat_messagePanelVoiceDelete || key == Theme.key_chat_recordedVoicePlayPause)
            return panelInk(d, RECORD_CONTROLS, base, provider);
        if (key == Theme.key_chat_recordedVoiceProgress || key == Theme.key_chat_recordedVoiceDot)
            return panelInk(d, WAVE, base, provider);
        if (key == Theme.key_chat_messagePanelSend) return d.color(SEND, base);
        if (key == Theme.key_chat_messagePanelCursor) return panelInk(d, CURSOR, base, provider);
        if (key == Theme.key_chat_messagePanelIcons || key == Theme.key_glass_defaultIcon)
            return panelInk(d, INPUT_ICONS, base, provider);
        return base;
    }

    public static int recording(boolean video, int base) {
        return displayDesign().color(video ? VIDEO : VOICE, base);
    }

    public static int recordingIcon(boolean video, int base) {
        int background = recording(video, 0);
        return background == 0 ? base : NexogramDesign.foreground(background);
    }

    public static int focus(boolean listening) {
        return panelInk(displayDesign(), listening ? DICTATION : FOCUS, 0, null);
    }

    public static int control(int base) {
        return panelInk(displayDesign(), RECORD_CONTROLS, base, null);
    }

    public static int wave(int base) {
        return panelInk(displayDesign(), WAVE, base, null);
    }

    public static int send(int base) {
        return displayDesign().color(SEND, base);
    }

    public static int inputIcon(int base) {
        return panelInk(displayDesign(), INPUT_ICONS, base, null);
    }

    public static int chips(int accent, int background) {
        NexogramDesign d = displayDesign();
        return NexogramDesign.readable(d.color(CHIPS, accent), background, 4.5);
    }
}
