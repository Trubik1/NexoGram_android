package com.radolyn.ayugram.nexogram;

/**
 * Pure text formatting and language metadata for Telegram 13.3-style Live Dictation
 * ("Расшифровка звука"). Zero Android dependencies; covered by NexogramVoiceAndGiftTest.
 */
public final class NexogramDictationTextLogic {

    private static final int PARAGRAPH_THRESHOLD = 300;
    private static final int TARGET_PARAGRAPH_CHARS = 220;

    private NexogramDictationTextLogic() {
    }

    public static String getLanguageLabel(String code) {
        if (code == null) return "Автоопределение";
        switch (code.trim().toLowerCase()) {
            case "ru":
                return "Русский";
            case "en":
                return "Английский";
            case "uk":
                return "Украинский";
            case "be":
                return "Белорусский";
            case "auto":
            default:
                return "Автоопределение";
        }
    }

    public static String formatParagraphs(String text, boolean enabled) {
        if (text == null) return "";
        String trimmed = text.trim();
        if (!enabled || trimmed.length() <= PARAGRAPH_THRESHOLD) {
            return trimmed;
        }
        StringBuilder out = new StringBuilder(trimmed.length() + 16);
        int charsInPara = 0;
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            out.append(ch);
            charsInPara++;
            boolean sentenceEnd = ch == '.' || ch == '!' || ch == '?';
            boolean nextIsSpace = i + 1 < trimmed.length() && trimmed.charAt(i + 1) == ' ';
            if (sentenceEnd && nextIsSpace && charsInPara >= TARGET_PARAGRAPH_CHARS) {
                int remaining = trimmed.length() - i - 1;
                if (remaining >= 45) {
                    out.append("\n\n");
                    i++; // skip the space
                    charsInPara = 0;
                }
            }
        }
        return out.toString();
    }

    /**
     * Returns [start, end] character range of the newly recognized trailing words
     * for subtle blue streaming highlight inside the dictation bubble.
     */
    public static int[] computeNewTailRange(String previous, String current) {
        String prev = previous == null ? "" : previous;
        String curr = current == null ? "" : current;
        int maxPrefix = Math.min(prev.length(), curr.length());
        int idx = 0;
        while (idx < maxPrefix && prev.charAt(idx) == curr.charAt(idx)) {
            idx++;
        }
        return new int[]{idx, curr.length()};
    }

    public static String normalizeTranscriptWhitespace(String raw) {
        if (raw == null) return "";
        return raw.replace("\u200B", "").replace("\uFEFF", "").trim().replaceAll("\\s+", " ");
    }

    public static int countWords(String text) {
        String clean = normalizeTranscriptWhitespace(text);
        if (clean.isEmpty()) return 0;
        return clean.split(" ").length;
    }
}
