package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.text.TextUtils;
import android.widget.LinearLayout;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tlgen.*;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Set;

/** Chat-scoped picker. Never mix global user-search results into the member list. */
final class MediaSenderSheet extends BottomSheet {
    private static final int PAGE_SIZE = 80;
    private final BaseFragment fragment;
    private final TLGen_Chat chat;
    private final long selectedId;
    private final long selfId;
    private final LinkedHashMap<Long, TLGen_User> local = new LinkedHashMap<>();
    private final LinkedHashMap<Long, TLGen_User> remote = new LinkedHashMap<>();
    private final UniversalRecyclerView list;
    private final SearchField search;
    private final Runnable load = this::loadMore;
    private String query = "";
    private int generation;
    private int requestId;
    private int offset;
    private boolean endReached;
    private boolean failed;

    MediaSenderSheet(BaseFragment fragment, long dialogId, TLGen_ChatFull info, Set<Long> authors,
                     long selectedId, Utilities.Callback<TLGen_User> select, Theme.ResourcesProvider resources,
                     int tab, MediaSenderFilter.Kind kind, Utilities.Callback<MediaSenderFilter.Kind> chooseType) {
        super(fragment.getContext(), dialogId < 0, resources);
        this.fragment = fragment;
        this.selectedId = selectedId;
        selfId = fragment.getUserConfig().getClientUserId();
        Context context = getContext();
        MessagesController controller = fragment.getMessagesController();
        chat = dialogId < 0 ? controller.getChat(-dialogId) : null;
        addLocal(fragment.getUserConfig().getCurrentUser());
        if (dialogId > 0) {
            addLocal(controller.getUser(dialogId));
        } else {
            addLocal(controller.getUser(selectedId));
            for (long id : authors) {
                addLocal(controller.getUser(id));
            }
            if (info != null && info.participants != null) {
                for (TLRPC.ChatParticipant member : info.participants.participants) {
                    addLocal(controller.getUser(member.user_id));
                }
            }
        }

        setTitle(getString(R.string.SharedMediaFrom), true);
        setCanDismissWithSwipe(false);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        boolean types = tab == SharedMediaLayout.TAB_VOICE || tab == SharedMediaLayout.TAB_PHOTOVIDEO;
        if (types) {
            content.addView(new MediaTypeChips(context, resources, tab == SharedMediaLayout.TAB_VOICE, kind, chooseType),
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        }
        if (dialogId < 0) {
            search = new SearchField(context, true, resources) {
                @Override public void onTextChange(String text) {
                    searchMembers(text);
                }
            };
            search.setHint(getString(R.string.SearchMembers));
            content.addView(search, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58));
        } else {
            search = null;
        }
        endReached = !ChatObject.isChannel(chat);
        list = new UniversalRecyclerView(context, fragment.getCurrentAccount(), fragment.getClassGuid(), true,
                this::fill, (item, view, position, x, y) -> {
                    if (item.id == R.string.Retry) {
                        loadMore();
                        return;
                    }
                    if (item.object instanceof TLGen_User || item.id == R.string.SharedMediaResetSender) {
                        dismiss();
                        select.run((TLGen_User) item.object);
                    }
                }, null, resources);
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView view, int dx, int dy) {
                if (dy > 0 && !endReached && !failed && list.getChildCount() > 0 &&
                        list.getChildAdapterPosition(list.getChildAt(list.getChildCount() - 1)) >= list.adapter.getItemCount() - 8) {
                    loadMore();
                }
            }
        });
        int available = Math.max(dp(112), AndroidUtilities.displaySize.y - dp(
                122 + (types ? 52 : 0) + (search != null ? 58 : 0)));
        int rows = dialogId < 0 && !endReached ? dp(408) : dp(local.size() * 61 + 52);
        int height = Math.min(available, Math.min(dp(432), rows));
        content.addView(list, new LinearLayout.LayoutParams(LayoutHelper.MATCH_PARENT, height));
        setCustomView(content);
        if (!endReached) {
            loadMore();
        }
    }

    private void addLocal(TLGen_User user) {
        if (user != null && user.id > 0) {
            local.put(user.id, user);
        }
    }

    private void profile(ArrayList<UItem> items, TLGen_User user) {
        UItem row = UItem.asProfileCell(user).setChecked(user.id == selectedId);
        if (user.id == selectedId) row.subtext = getString(R.string.SharedMediaSelectedAuthor);
        else if (user.id == selfId) row.subtext = getString(R.string.SharedMediaOnlyYou);
        items.add(row);
    }

    private void fill(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (query.isEmpty()) {
            items.add(UItem.asRadio(R.string.SharedMediaResetSender, getString(R.string.SharedMediaEveryone))
                    .setChecked(selectedId == 0));
        }
        int start = items.size();
        String key = query.toLowerCase(Locale.ROOT);
        String translit = LocaleController.getInstance().getTranslitString(key);
        for (TLGen_User user : local.values()) {
            if (remote.containsKey(user.id)) continue;
            String name = UserObject.getUserName(user).toLowerCase(Locale.ROOT);
            String handle = UserObject.getPublicUsername(user);
            if (key.isEmpty() || name.contains(key) || !translit.isEmpty() && LocaleController.getInstance().getTranslitString(name).contains(translit)
                    || handle != null && handle.toLowerCase(Locale.ROOT).contains(key)) {
                profile(items, user);
            }
        }
        for (TLGen_User user : remote.values()) {
            profile(items, user);
        }
        if (failed) {
            items.add(UItem.asButton(R.string.Retry, R.drawable.msg_retry, getString(R.string.Retry)));
        } else if (!endReached) {
            items.add(UItem.asFlicker(FlickerLoadingView.USERS_TYPE));
        } else if (items.size() == start) {
            items.add(UItem.asHeader(getString(R.string.NoResult)));
        }
    }

    private void searchMembers(String text) {
        String next = text.trim();
        if (next.startsWith("@")) next = next.substring(1);
        if (TextUtils.equals(next, query)) return;
        cancelSearch();
        query = next;
        remote.clear();
        offset = 0;
        failed = false;
        endReached = !ChatObject.isChannel(chat);
        list.adapter.update(false);
        list.scrollToPosition(0);
        if (!endReached) AndroidUtilities.runOnUIThread(load, 250);
    }

    private void loadMore() {
        if (endReached || requestId != 0) return;
        final int requestGeneration = generation;
        TLMethod_channels_getParticipants req = new TLMethod_channels_getParticipants();
        req.channel = MessagesController.getInputChannel(chat);
        req.filter = query.isEmpty() ? new TLGen_ChannelParticipantsFilter_channelParticipantsRecent() : new TLGen_ChannelParticipantsFilter_channelParticipantsSearch();
        req.filter.q = query;
        req.limit = PAGE_SIZE;
        req.offset = offset;
        if (failed) {
            failed = false;
            list.adapter.update(false);
        }
        requestId = fragment.getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (requestGeneration != generation) return;
            requestId = 0;
            if (error != null || !(response instanceof TLGen_channels_ChannelParticipants_channelParticipants result)) {
                failed = true;
            } else {
                MessagesController controller = fragment.getMessagesController();
                controller.putUsers(result.users, false);
                offset += result.participants.size();
                endReached = result.participants.size() < PAGE_SIZE || offset >= result.count;
                for (TLRPC.ChannelParticipant member : result.participants) {
                    long id = DialogObject.getPeerDialogId(member.peer);
                    TLGen_User user = id > 0 ? controller.getUser(id) : null;
                    if (user != null && (!query.isEmpty() || !local.containsKey(id))) {
                        remote.put(id, user);
                    }
                }
            }
            list.adapter.update(false);
        }));
        fragment.getConnectionsManager().bindRequestToGuid(requestId, fragment.getClassGuid());
    }

    private void cancelSearch() {
        ++generation;
        AndroidUtilities.cancelRunOnUIThread(load);
        if (requestId != 0) {
            fragment.getConnectionsManager().cancelRequest(requestId, true);
            requestId = 0;
        }
    }

    @Override public void dismiss() {
        cancelSearch();
        if (search != null) search.hideKeyboard();
        super.dismiss();
    }
}
