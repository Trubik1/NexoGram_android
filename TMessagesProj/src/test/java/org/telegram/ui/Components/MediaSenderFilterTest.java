package org.telegram.ui.Components;

import org.junit.Test;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.SharedVoiceFilter;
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

    @Test public void voiceScopeHasIndependentRequestsAndRetainsSender() {
        TLRPC.User user = new TLRPC.TL_user();
        user.id = 7_000_000_000L;
        MediaSenderFilter sender = new MediaSenderFilter(user, 12);
        MediaSenderFilter rounds = sender.forVoice(SharedVoiceFilter.ROUND, 13);
        assertEquals(user.id, rounds.id());
        assertTrue(rounds.active());
        assertTrue(rounds.accepts(13, 1, 1));
        assertFalse(rounds.accepts(12, 1, 1));
        assertFalse(sender.accepts(13, 1, 1));
        assertSame(SharedVoiceFilter.BOTH, sender.voiceFilter);
        assertSame(sender, sender.forVoice(SharedVoiceFilter.BOTH, 14));
    }

    @Test public void voiceTypeCanRemainActiveWhenAuthorIsCleared() {
        MediaSenderFilter all = new MediaSenderFilter(null, 25);
        MediaSenderFilter voices = all.forVoice(SharedVoiceFilter.VOICE, 26);
        assertEquals(0, voices.id());
        assertTrue(voices.active());
        assertFalse(all.active());
        assertFalse(voices.accepts(25, 1, 1));
        assertTrue(voices.voiceFilter.includes(false));
        assertFalse(voices.voiceFilter.includes(true));
    }

    @Test public void onlyUserSelectionsReserveSpaceForTheSenderChip() {
        TLRPC.User user = new TLRPC.TL_user();
        user.id = 129L;
        MediaSenderFilter sender = new MediaSenderFilter(user, 31);
        MediaSenderFilter cleared = new MediaSenderFilter(null, 32);
        assertTrue(sender.showsSender(SharedMediaLayout.TAB_FILES));
        assertTrue(sender.showsSender(SharedMediaLayout.TAB_LINKS));
        assertTrue(sender.showsSender(SharedMediaLayout.TAB_AUDIO));
        assertFalse(sender.showsSender(SharedMediaLayout.TAB_GIFTS));
        assertFalse(cleared.showsSender(SharedMediaLayout.TAB_FILES));
        assertFalse(cleared.forVoice(SharedVoiceFilter.ROUND, 33).showsSender(SharedMediaLayout.TAB_VOICE));
    }

    @Test public void activeTypeIsVisibleWithoutAnAuthorAndIsScopedToItsPage() {
        MediaSenderFilter all = new MediaSenderFilter(null, 30);
        MediaSenderFilter round = all.forVoice(SharedVoiceFilter.ROUND, 31);
        assertEquals(MediaSenderFilter.Kind.ROUND, round.kind(SharedMediaLayout.TAB_VOICE, 0));
        assertEquals(MediaSenderFilter.Kind.VOICE, all.forVoice(SharedVoiceFilter.VOICE, 32)
                .kind(SharedMediaLayout.TAB_VOICE, 0));
        assertEquals(MediaSenderFilter.Kind.BOTH, all.kind(SharedMediaLayout.TAB_VOICE, 0));
        assertEquals(MediaSenderFilter.Kind.BOTH, round.kind(SharedMediaLayout.TAB_FILES, 1));
        assertEquals(MediaSenderFilter.Kind.BOTH, round.kind(SharedMediaLayout.TAB_GIFTS, 2));
        assertEquals(MediaSenderFilter.Kind.PHOTO, round.kind(SharedMediaLayout.TAB_PHOTOVIDEO,
                SharedMediaLayout.FILTER_PHOTOS_ONLY));
        assertEquals(MediaSenderFilter.Kind.VIDEO, round.kind(SharedMediaLayout.TAB_PHOTOVIDEO,
                SharedMediaLayout.FILTER_VIDEOS_ONLY));
    }

    @Test public void clearingOnePillDoesNotClearTheOtherOrLeaveAGap() {
        TLRPC.User user = new TLRPC.TL_user();
        user.id = 42;
        MediaSenderFilter sender = new MediaSenderFilter(user, 38);
        MediaSenderFilter all = new MediaSenderFilter(null, 39);
        int voice = SharedMediaLayout.TAB_VOICE;
        assertTrue(sender.hasChips(voice, 0));
        assertTrue(all.forVoice(SharedVoiceFilter.VOICE, 40).hasChips(voice, 0));
        assertFalse(all.hasChips(voice, 0));
        assertTrue(all.hasChips(SharedMediaLayout.TAB_PHOTOVIDEO, SharedMediaLayout.FILTER_PHOTOS_ONLY));
        assertFalse(all.hasChips(SharedMediaLayout.TAB_FILES, SharedMediaLayout.FILTER_PHOTOS_ONLY));
        assertFalse(sender.hasChips(SharedMediaLayout.TAB_GIFTS, 0));
        assertEquals(SharedVoiceFilter.ROUND, MediaSenderFilter.Kind.ROUND.voice());
        assertEquals(SharedMediaLayout.FILTER_PHOTOS_AND_VIDEOS, MediaSenderFilter.Kind.BOTH.photo());
    }

    @Test public void senderChangesRestartTextSearchWithoutUsingInvalidCursors() {
        for (int type : new int[]{SharedMediaLayout.TAB_FILES, SharedMediaLayout.TAB_AUDIO}) {
            assertEquals(507, MediaSenderFilter.searchOffset(type, 507));
            assertEquals(0, MediaSenderFilter.searchOffset(type, 0));
            assertEquals(0, MediaSenderFilter.searchOffset(type, -2));
            assertEquals(0, MediaSenderFilter.searchOffset(type, Integer.MAX_VALUE));
        }
        assertEquals(0, MediaSenderFilter.searchOffset(SharedMediaLayout.TAB_LINKS, 507));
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
