package org.telegram.ui.Components;

import org.junit.Test;
import org.telegram.messenger.MediaDataController;
import org.telegram.tgnet.TLRPC;

import static org.junit.Assert.*;

public class MediaSenderFilterTest {
    @Test public void filterCoversOnlySharedMessages() {
        for (int tab : new int[]{SharedMediaLayout.TAB_PHOTOVIDEO, SharedMediaLayout.TAB_FILES,
                SharedMediaLayout.TAB_LINKS, SharedMediaLayout.TAB_AUDIO, SharedMediaLayout.TAB_VOICE,
                SharedMediaLayout.TAB_GIF, SharedMediaLayout.TAB_POLL}) {
            assertTrue(MediaSenderFilter.supportsTab(tab));
        }
        for (int tab : new int[]{-1, SharedMediaLayout.TAB_STORIES, SharedMediaLayout.TAB_GROUPUSERS,
                SharedMediaLayout.TAB_GIFTS, SharedMediaLayout.TAB_SAVED_DIALOGS, SharedMediaLayout.TAB_COMMON_GROUPS}) {
            assertFalse(MediaSenderFilter.supportsTab(tab));
        }
    }

    @Test public void pollTabDoesNotIndexTheStoriesOrPhotoArray() {
        int data = MediaSenderFilter.dataForTab(SharedMediaLayout.TAB_POLL);
        assertEquals(MediaDataController.MEDIA_POLL, data);
        assertEquals(data, MediaSenderFilter.requestType(data, SharedMediaLayout.FILTER_VIDEOS_ONLY));
    }

    @Test public void photoAndVideoRequestsShareOneBucketButKeepTheirFilter() {
        int photos = MediaSenderFilter.requestType(0, SharedMediaLayout.FILTER_PHOTOS_ONLY);
        int videos = MediaSenderFilter.requestType(0, SharedMediaLayout.FILTER_VIDEOS_ONLY);
        assertEquals(MediaDataController.MEDIA_PHOTOS_ONLY, photos);
        assertEquals(MediaDataController.MEDIA_VIDEOS_ONLY, videos);
        assertEquals(0, MediaSenderFilter.dataForRequest(photos));
        assertEquals(0, MediaSenderFilter.dataForRequest(videos));
        assertEquals(MediaDataController.MEDIA_FILE,
                MediaSenderFilter.requestType(SharedMediaLayout.TAB_FILES, SharedMediaLayout.FILTER_PHOTOS_ONLY));
    }

    @Test public void staleResponsesCannotReplaceTheNextSelection() {
        TLRPC.User author = new TLRPC.TL_user();
        author.id = 7_000_000_001L;
        MediaSenderFilter all = new MediaSenderFilter(null, 12);
        MediaSenderFilter first = new MediaSenderFilter(author, 13);
        MediaSenderFilter next = new MediaSenderFilter(new TLRPC.TL_user(), 14);
        assertFalse(all.active());
        assertEquals(0L, all.id());
        assertEquals(author.id, first.id());
        assertTrue(first.accepts(13, 1, 1));
        assertFalse(first.accepts(12, 1, 1));
        assertFalse(next.accepts(13, 1, 1));
        assertFalse(next.accepts(14, 1, 2));
        assertFalse(all.accepts(14, 2, 2));
        assertFalse(all.accepts(12, 0, 3));
    }
}
