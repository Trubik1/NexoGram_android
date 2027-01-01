package com.radolyn.ayugram.nexogram;

/**
 * Pure policy helpers for AyuGram/Nexogram Spy (deleted messages, edit history)
 * and Anti-TTL self-destructing media handling.
 */
public final class NexogramSpyPolicy {

    private NexogramSpyPolicy() {
    }

    /**
     * Incoming deletion events must keep the message visible in chat whenever
     * Save Deleted Messages is enabled and the message is not a scheduled draft.
     * Previously, checking !archiveDb.isMessageDeleted(...) caused a race where
     * MessagesController/MessagesStorage saved the key first and ChatActivity
     * immediately erased it via clearDeletedMark(...) and deleted the row.
     */
    public static boolean shouldKeepDeletedMessage(boolean saveDeletedEnabled, boolean isScheduled) {
        return saveDeletedEnabled && !isScheduled;
    }

    /**
     * Decide whether an existing archive row for a deleted message should be replaced
     * by a newer saveDeleted call: never overwrite non-empty text/media metadata with empty values.
     */
    public static boolean shouldOverwriteDeletedEntry(
            String existingText,
            String existingMediaKind,
            String newText,
            String newMediaKind
    ) {
        boolean hasExisting = !isBlank(existingText) || !isBlank(existingMediaKind);
        boolean hasNew = !isBlank(newText) || !isBlank(newMediaKind);
        if (!hasExisting) {
            return true;
        }
        if (!hasNew) {
            return false;
        }
        // Prefer the richer payload if existing text is empty and new text is non-empty,
        // or if media kind was missing before.
        if (isBlank(existingText) && !isBlank(newText)) {
            return true;
        }
        return isBlank(existingMediaKind) && !isBlank(newMediaKind);
    }

    /**
     * Only record an edit when the feature is enabled and the text actually changed.
     * Avoid recording brand-new messages (where oldText is null/empty and it wasn't an edit).
     */
    public static boolean shouldSaveEdit(boolean saveEditedEnabled, String oldText, String newText) {
        if (!saveEditedEnabled) {
            return false;
        }
        String safeOld = oldText == null ? "" : oldText;
        String safeNew = newText == null ? "" : newText;
        if (safeOld.isEmpty() && safeNew.isEmpty()) {
            return false;
        }
        return !safeOld.equals(safeNew);
    }

    public static String resolveMediaKind(
            boolean isPhoto,
            boolean isRoundVideo,
            boolean isVoice,
            boolean isGif,
            boolean isVideo,
            boolean isDocument,
            boolean hasOtherMedia
    ) {
        if (isPhoto) return "photo";
        if (isRoundVideo) return "round";
        if (isVoice) return "voice";
        if (isGif) return "gif";
        if (isVideo) return "video";
        if (isDocument) return "document";
        if (hasOtherMedia) return "media";
        return "";
    }

    public static boolean shouldSaveAntiTtl(boolean antiTtlEnabled, int mediaTtlSeconds, int ownerTtl) {
        if (!antiTtlEnabled) {
            return false;
        }
        return mediaTtlSeconds > 0 || ownerTtl > 0;
    }

    public static boolean shouldPreventLocalShowOnceDelete(boolean antiTtlEnabled) {
        return antiTtlEnabled;
    }

    public static String extensionForMedia(String fileName, boolean isVideoOrRound, boolean isVoice) {
        if (fileName != null && !fileName.isEmpty()) {
            String normalized = fileName;
            if (normalized.endsWith(".enc")) {
                normalized = normalized.substring(0, normalized.length() - 4);
            }
            int dot = normalized.lastIndexOf('.');
            if (dot >= 0 && dot < normalized.length() - 1) {
                String ext = normalized.substring(dot).toLowerCase(java.util.Locale.ROOT);
                if (ext.length() <= 6) {
                    return ext;
                }
            }
        }
        if (isVideoOrRound) {
            return ".mp4";
        }
        if (isVoice) {
            return ".ogg";
        }
        return ".jpg";
    }

    public static String mimeTypeForFileName(String fileName) {
        if (fileName == null) {
            return "image/*";
        }
        String lower = fileName.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".enc")) {
            lower = lower.substring(0, lower.length() - 4);
        }
        if (lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".webm") || lower.endsWith(".mkv")) {
            return "video/*";
        }
        if (lower.endsWith(".ogg") || lower.endsWith(".opus") || lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".wav")) {
            return "audio/*";
        }
        return "image/*";
    }

    public static String pickExistingSecretPath(
            String attachPath,
            boolean attachExists,
            String basePath,
            boolean baseExists,
            String encPath,
            boolean encExists
    ) {
        if (!isBlank(attachPath) && attachExists) {
            return attachPath;
        }
        if (!isBlank(basePath) && baseExists) {
            return basePath;
        }
        if (!isBlank(encPath) && encExists) {
            return encPath;
        }
        return null;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
