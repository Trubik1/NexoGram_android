package org.telegram.ui.Components;

import org.telegram.messenger.MediaDataController;
import org.telegram.tgnet.TLRPC;

/** Maps a shared-media tab to its storage bucket and to the requested Telegram filter. */
final class MediaSenderFilter {
    final TLRPC.User user;
    final int guid;

    MediaSenderFilter(TLRPC.User user, int guid) {
        this.user = user;
        this.guid = guid;
    }

    long id() {
        return user == null ? 0 : user.id;
    }

    boolean active() {
        return user != null;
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
