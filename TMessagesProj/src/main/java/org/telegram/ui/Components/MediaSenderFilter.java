package org.telegram.ui.Components;

import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.SharedVoiceFilter;
import org.telegram.tgnet.TLRPC;

/** Maps a shared-media tab to its storage bucket and to the requested Telegram filter. */
final class MediaSenderFilter {
    final TLRPC.User user;
    final int guid;
    final SharedVoiceFilter voiceFilter;

    MediaSenderFilter(TLRPC.User user, int guid) {
        this(user, guid, SharedVoiceFilter.BOTH);
    }

    private MediaSenderFilter(TLRPC.User user, int guid, SharedVoiceFilter voiceFilter) {
        this.user = user;
        this.guid = guid;
        this.voiceFilter = voiceFilter;
    }

    MediaSenderFilter forVoice(SharedVoiceFilter filter, int voiceGuid) {
        return filter == SharedVoiceFilter.BOTH ? this : new MediaSenderFilter(user, voiceGuid, filter);
    }

    long id() {
        return user == null ? 0 : user.id;
    }

    boolean active() {
        return user != null || voiceFilter != SharedVoiceFilter.BOTH;
    }

    boolean showsSender(int tab) {
        return user != null && supportsTab(tab);
    }

    /** Links have no local search. A newly reset files/music page may have no valid cursor yet. */
    static int searchOffset(int tab, int lastMessageId) {
        if (tab != SharedMediaLayout.TAB_FILES && tab != SharedMediaLayout.TAB_AUDIO) return 0;
        return lastMessageId > 0 && lastMessageId != Integer.MAX_VALUE ? lastMessageId : 0;
    }

    boolean accepts(int responseGuid, int requestIndex, int currentIndex) {
        return guid == responseGuid && requestIndex == currentIndex;
    }

    static boolean supportsTab(int tab) {
        return tab >= SharedMediaLayout.TAB_PHOTOVIDEO && tab <= SharedMediaLayout.TAB_GIF || tab == SharedMediaLayout.TAB_POLL;
    }

    static int dataForTab(int tab) {
        return tab == SharedMediaLayout.TAB_POLL ? MediaDataController.MEDIA_POLL : tab;
    }

    static int dataForRequest(int type) {
        return type == MediaDataController.MEDIA_PHOTOS_ONLY || type == MediaDataController.MEDIA_VIDEOS_ONLY
                ? MediaDataController.MEDIA_PHOTOVIDEO : type;
    }

    static int requestType(int dataType, int photoFilter) {
        if (dataType != MediaDataController.MEDIA_PHOTOVIDEO) return dataType;
        if (photoFilter == SharedMediaLayout.FILTER_PHOTOS_ONLY) return MediaDataController.MEDIA_PHOTOS_ONLY;
        if (photoFilter == SharedMediaLayout.FILTER_VIDEOS_ONLY) return MediaDataController.MEDIA_VIDEOS_ONLY;
        return MediaDataController.MEDIA_PHOTOVIDEO;
    }
}
