package org.telegram.messenger;

import org.telegram.tgnet.TLRPC;

/** Both checkboxes share Telegram's audio bucket, but use distinct server filters. */
public enum SharedVoiceFilter {
    BOTH(true, true), VOICE(true, false), ROUND(false, true);

    public final boolean voice;
    public final boolean round;

    SharedVoiceFilter(boolean voice, boolean round) {
        this.voice = voice;
        this.round = round;
    }

    public static SharedVoiceFilter of(boolean voice, boolean round) {
        if (!voice && !round) throw new IllegalArgumentException("Select voice messages, video notes or both");
        return voice && round ? BOTH : voice ? VOICE : ROUND;
    }

    public TLRPC.MessagesFilter telegramFilter() {
        if (this == VOICE) return new TLRPC.TL_inputMessagesFilterVoice();
        if (this == ROUND) return new TLRPC.TL_inputMessagesFilterRoundVideo();
        return new TLRPC.TL_inputMessagesFilterRoundVoice();
    }

    public boolean includes(boolean isRound) {
        return isRound ? round : voice;
    }
}
