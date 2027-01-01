package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.DialogObject;
import org.telegram.ui.ChatActivity;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static com.radolyn.ayugram.nexogram.NexogramArchiveDb.Entry;
import static com.radolyn.ayugram.nexogram.NexogramArchiveDb.Filter;
import static com.radolyn.ayugram.nexogram.NexogramDesignUi.label;
import static com.radolyn.ayugram.nexogram.NexogramDesignUi.secondary;
import static com.radolyn.ayugram.nexogram.NexogramDesignUi.surface;
import static com.radolyn.ayugram.nexogram.NexogramDesignUi.text;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

/** Searchable local archive. Opening it never waits for the server or reads SQLite on the main thread. */
public final class NexogramArchiveView extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private static final int SEARCH = 1, CLEAR = 2, PAGE = 50;
    private final long dialog, owner;
    private final ArrayList<Entry> rows = new ArrayList<>();
    private final EnumMap<Filter,NexogramChoiceChip> chips = new EnumMap<>(Filter.class);
    private final Runnable search = () -> load(true);
    private Filter filter = Filter.ALL;
    private String query = "";
    private int generation;
    private boolean legacy, loading, more, disposed;
    private long synced;
    private TextView status, empty;
    private View emptyWrap;
    private ProgressBar spinner;
    private NexogramChoiceChip retry, scope;
    private RecyclerView list;
    private Rows adapter;

    private NexogramArchiveView(BaseFragment parent, long dialog) {
        setCurrentAccount(parent.getCurrentAccount());
        this.dialog = dialog;
        owner = getUserConfig().getClientUserId();
    }

    public static void open(BaseFragment parent, long dialog) {
        if (parent.getParentActivity() == null || parent.getUserConfig().getClientUserId() <= 0) return;
        parent.presentFragment(new NexogramArchiveView(parent, dialog));
    }

    @Override public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) return false;
        getNotificationCenter().addObserver(this, NotificationCenter.nexogramArchiveChanged);
        return true;
    }

    @Override public void onFragmentDestroy() {
        disposed = true;
        generation++;
        AndroidUtilities.cancelRunOnUIThread(search);
        getNotificationCenter().removeObserver(this, NotificationCenter.nexogramArchiveChanged);
        super.onFragmentDestroy();
    }

    @Override public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(false);
        actionBar.setTitle(getString(R.string.NexogramArchiveTitle));
        actionBar.setCastShadows(false);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
                else if (id == CLEAR) confirmClear(NexogramArchiveView.this, legacy);
            }
        });
        ActionBarMenu menu = actionBar.createMenu();
        ActionBarMenuItem field = menu.addItem(SEARCH, R.drawable.outline_header_search).setIsSearchField(true)
                .setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                    @Override public void onTextChanged(EditText editText) { searchFor(editText.getText().toString()); }
                    @Override public void onSearchCollapse() { searchFor(""); }
                });
        field.setSearchFieldHint(getString(R.string.NexogramArchiveSearch));
        field.setContentDescription(getString(R.string.Search));
        if (dialog == 0) {
            menu.addItem(CLEAR, R.drawable.msg_delete).setContentDescription(getString(R.string.NexogramArchiveClear));
        }

        LinearLayout root = new LinearLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int inset = Math.max(0, (MeasureSpec.getSize(widthSpec) - dp(720)) / 2);
                setPadding(inset, 0, inset, 0);
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(surface());
        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPaddingRelative(dp(18), dp(6), dp(12), dp(4));
        status = label(context, "", 14, secondary(), false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        header.addView(status, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        spinner = new ProgressBar(context);
        spinner.setVisibility(View.GONE);
        header.addView(spinner, dp(24), dp(24));
        retry = new NexogramChoiceChip(context, "", R.drawable.msg_retry, false);
        retry.setMinWidth(dp(48));
        retry.setCompoundDrawablePadding(0);
        retry.setContentDescription(getString(R.string.NexogramArchiveNow));
        retry.setOnClickListener(v -> NexogramArchiveClient.request(currentAccount, true));
        header.addView(retry, WRAP_CONTENT, WRAP_CONTENT);
        root.addView(header, MATCH_PARENT, WRAP_CONTENT);

        HorizontalScrollView strip = new HorizontalScrollView(context);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setClipToPadding(false);
        strip.setPaddingRelative(dp(12), dp(2), dp(12), dp(8));
        LinearLayout line = new LinearLayout(context);
        strip.addView(line, WRAP_CONTENT, WRAP_CONTENT);
        chips.clear();
        addChip(line, Filter.ALL, R.string.NexogramArchiveAll, 0);
        addChip(line, Filter.DELETED, R.string.NexogramArchiveDeleted, R.drawable.msg_delete_filled);
        addChip(line, Filter.EDITED, R.string.NexogramArchiveEdited, R.drawable.msg_edit);
        scope = new NexogramChoiceChip(context, getString(R.string.NexogramArchiveUnassigned), R.drawable.msg_archive, false);
        scope.setVisibility(View.GONE);
        scope.setOnClickListener(v -> {
            legacy = !legacy;
            rows.clear();
            more = false;
            adapter.notifyDataSetChanged();
            empty.setText(getString(R.string.Loading));
            emptyWrap.setVisibility(View.VISIBLE);
            scope.checked(legacy, true);
            scope.setText(getString(legacy ? R.string.NexogramArchiveAccount : R.string.NexogramArchiveUnassigned));
            updateStatus();
            load(true);
        });
        line.addView(scope);
        root.addView(strip, MATCH_PARENT, WRAP_CONTENT);
        FrameLayout body = new FrameLayout(context);
        body.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        list = new RecyclerView(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setClipToPadding(false);
        list.setPadding(dp(12), dp(6), dp(12), dp(18));
        list.setItemAnimator(null);
        list.setAdapter(adapter = new Rows());
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView view, int dx, int dy) {
                if (dy > 0 && more && !loading && ((LinearLayoutManager) view.getLayoutManager())
                        .findLastVisibleItemPosition() >= rows.size() - 6) load(false);
            }
        });
        body.addView(list, MATCH_PARENT, MATCH_PARENT);
        LinearLayout emptyBox = new LinearLayout(context);
        emptyBox.setOrientation(LinearLayout.VERTICAL);
        emptyBox.setGravity(Gravity.CENTER_HORIZONTAL);
        emptyBox.setPadding(dp(24), dp(24), dp(24), dp(24));
        int emptyAccent = NexogramDesignUi.resolved(NexogramConfig.getDesign(), NexogramDesign.Slot.ACCENT);
        View emptyAnim = NexogramExpressive.animatedBadge(
                context, NexogramConfig.getExpressiveShape(), 68,
                NexogramDesignUi.alpha(emptyAccent, 26),
                R.raw.nexogram_me_dot_ring, 42, emptyAccent);
        emptyBox.addView(emptyAnim, new LinearLayout.LayoutParams(dp(68), dp(68)));
        empty = label(context, getString(R.string.Loading), 16, secondary(), false);
        empty.setPadding(0, dp(12), 0, 0);
        empty.setGravity(Gravity.CENTER);
        emptyBox.addView(empty, new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
        emptyWrap = emptyBox;
        body.addView(emptyWrap, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER));
        root.addView(body, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
        fragmentView = root;
        updateStatus();
        load(true);
        NexogramArchiveClient.request(currentAccount, false);
        return root;
    }

    private void addChip(LinearLayout line, Filter key, int name, int icon) {
        NexogramChoiceChip chip = new NexogramChoiceChip(line.getContext(), getString(name), icon, false);
        chip.checked(filter == key, false);
        chip.setOnClickListener(v -> {
            if (filter == key) return;
            filter = key;
            for (Filter f : chips.keySet()) chips.get(f).checked(f == key, true);
            load(true);
        });
        chips.put(key, chip);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
        params.setMarginEnd(dp(6));
        line.addView(chip, params);
    }

    private void searchFor(String value) {
        if (query.equals(value)) return;
        query = value;
        generation++;
        loading = true;
        AndroidUtilities.cancelRunOnUIThread(search);
        AndroidUtilities.runOnUIThread(search, value.isEmpty() ? 0 : 180);
    }

    @Override public void didReceivedNotification(int id, int account, Object... args) {
        if (disposed || status == null || currentAccount != account || (Long) args[0] != owner) return;
        updateStatus();
        if (NexogramArchiveClient.phase(owner) != NexogramArchiveClient.Phase.RUNNING || args.length > 3) load(true);
    }

    private void updateStatus() {
        NexogramArchiveClient.Phase phase = NexogramArchiveClient.phase(owner);
        boolean running = phase == NexogramArchiveClient.Phase.RUNNING;
        String line = switch (phase) {
            case ERROR -> getString(R.string.NexogramArchiveError);
            case AUTH_ERROR -> getString(R.string.NexogramArchiveAuth);
            case ADDRESS_ERROR -> getString(R.string.NexogramArchiveServer);
            case DISABLED -> getString(R.string.NexogramArchiveDisabled);
            case UNCONFIGURED -> getString(R.string.NexogramArchiveConfigure);
            case LEGACY -> getString(R.string.NexogramArchiveLegacyStatus);
            case RUNNING -> getString(R.string.NexogramArchiveRunning);
            default -> synced > 0 ? LocaleController.formatString(R.string.NexogramArchiveUpdated,
                    LocaleController.formatDateTime(synced, true)) : getString(R.string.NexogramArchiveWait);
        };
        status.setText(legacy && !running ? getString(R.string.NexogramArchiveLegacyHint) : line);
        spinner.setVisibility(running ? View.VISIBLE : View.GONE);
        retry.setVisibility(running || phase == NexogramArchiveClient.Phase.DISABLED
                || phase == NexogramArchiveClient.Phase.UNCONFIGURED ? View.GONE : View.VISIBLE);
    }

    private void load(boolean reset) {
        if (disposed || (!reset && (loading || !more))) return;
        AndroidUtilities.cancelRunOnUIThread(search);
        loading = true;
        int version = ++generation;
        int offset = reset ? 0 : rows.size();
        String term = query;
        Filter category = filter;
        long source = legacy ? 0 : owner;
        String server = NexogramArchiveClient.cloud().getServerUrl();
        Utilities.globalQueue.postRunnable(() -> {
            try {
                NexogramArchiveDb db = NexogramArchiveDb.forOwner(source);
                List<Entry> page = db.recent(dialog, category, PAGE + 1, offset, term);
                boolean unassigned = dialog == 0 && NexogramArchiveDb.forOwner(0).getTotalCount() > 0;
                long last = db.lastSync(server);
                AndroidUtilities.runOnUIThread(() -> {
                    if (disposed || version != generation || owner != getUserConfig().getClientUserId()) return;
                    loading = false;
                    boolean wasMore = more;
                    more = page.size() > PAGE;
                    if (more) page.remove(PAGE);
                    if (reset) rows.clear();
                    rows.addAll(page);
                    synced = last;
                    scope.setVisibility(unassigned || legacy ? View.VISIBLE : View.GONE);
                    updateStatus();
                    int placeholder = !term.isEmpty() ? R.string.NoResult : category == Filter.EDITED
                            ? R.string.NexogramArchiveNoEdits : R.string.NexogramArchiveNoRows;
                    empty.setText(getString(placeholder));
                    emptyWrap.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
                    if (reset) {
                        adapter.notifyDataSetChanged();
                        if (!rows.isEmpty()) list.scrollToPosition(0);
                    } else {
                        if (wasMore) adapter.notifyItemRemoved(offset);
                        adapter.notifyItemRangeInserted(offset, page.size() + (more ? 1 : 0));
                    }
                });
            } catch (RuntimeException e) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (version != generation || disposed) return;
                    loading = false;
                    if (reset) {
                        rows.clear();
                        more = false;
                        adapter.notifyDataSetChanged();
                    }
                    if (rows.isEmpty()) {
                        empty.setText(getString(R.string.NexogramArchiveDbError));
                        emptyWrap.setVisibility(View.VISIBLE);
                    } else {
                        toast(this, R.string.NexogramArchiveDbError);
                    }
                });
            }
        });
    }

    private String name(long peer) {
        if (!legacy) {
            if (peer > 0) {
                org.telegram.tlgen.TLGen_User user = getMessagesController().getUser(peer);
                if (user != null) return UserObject.getUserName(user);
            } else {
                org.telegram.tlgen.TLGen_Chat chat = getMessagesController().getChat(-peer);
                if (chat != null && !TextUtils.isEmpty(chat.title)) return chat.title;
            }
        }
        // Never resolve an unsigned, unassigned chat id as a person in the current account.
        return LocaleController.formatString(R.string.NexogramArchiveChat, Long.toString(peer));
    }

    private static String body(Entry e) {
        String content = e.text;
        if (!e.deleted) return getString(R.string.NexogramArchiveBefore) + "\n" + e.text + "\n\n"
                + getString(R.string.NexogramArchiveAfter) + "\n" + e.replacement;
        if (!e.media.isEmpty()) {
            String type = NexogramDeletedMessages.mediaLabel(e.media);
            if (!TextUtils.isEmpty(e.fileName)) type += " · " + e.fileName;
            return content.isEmpty() ? type : type + "\n" + content;
        }
        return content.isEmpty() ? getString(R.string.NexogramArchiveNoText) : content;
    }

    private static String stamp(Entry e) {
        return LocaleController.formatString(e.deleted ? R.string.NexogramArchiveTypeDeleted : R.string.NexogramArchiveTypeEdited,
                LocaleController.formatDateTime(e.observed, true));
    }

    private final class Rows extends RecyclerView.Adapter<Row> {
        @Override public int getItemCount() { return rows.size() + (more ? 1 : 0); }

        @Override public Row onCreateViewHolder(ViewGroup parent, int type) {
            return new Row(new LinearLayout(parent.getContext()));
        }

        @Override public void onBindViewHolder(Row row, int position) {
            if (position == rows.size()) {
                row.title.setText(getString(R.string.NexogramArchiveMore));
                row.title.setGravity(Gravity.CENTER);
                row.when.setVisibility(View.GONE);
                row.preview.setVisibility(View.GONE);
                row.itemView.setOnClickListener(v -> load(false));
                return;
            }
            Entry entry = rows.get(position);
            row.title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            String title = name(entry.dialog);
            if (!legacy && entry.sender != 0 && entry.sender != entry.dialog && entry.dialog < 0) {
                title = name(entry.sender) + " · " + title;
            }
            row.title.setText(title);
            row.when.setVisibility(View.VISIBLE);
            row.when.setText(stamp(entry));
            row.preview.setVisibility(View.VISIBLE);
            row.preview.setText(entry.deleted ? body(entry) : entry.text + "  →  " + entry.replacement);
            row.itemView.setOnClickListener(v -> details(NexogramArchiveView.this, legacy ? 0 : owner, entry, false));
        }
    }

    private static final class Row extends RecyclerView.ViewHolder {
        final TextView title, preview, when;

        Row(LinearLayout card) {
            super(card);
            Context context = card.getContext();
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPaddingRelative(dp(16), dp(12), dp(16), dp(12));
            card.setMinimumHeight(dp(48));
            card.setFocusable(true);
            GradientDrawable fill = new GradientDrawable();
            fill.setColor(surface());
            fill.setCornerRadius(dp(18));
            card.setBackground(fill);
            card.setForeground(Theme.createRadSelectorDrawable(Theme.getColor(Theme.key_listSelector), 18, 18));
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
            params.setMargins(0, dp(4), 0, dp(4));
            card.setLayoutParams(params);
            int accent = NexogramDesign.readable(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText), surface(), 4.5);
            title = label(context, "", 15, accent, true);
            title.setSingleLine();
            title.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(title, MATCH_PARENT, WRAP_CONTENT);
            preview = label(context, "", 16, text(), false);
            preview.setMaxLines(4);
            preview.setEllipsize(TextUtils.TruncateAt.END);
            preview.setPadding(0, dp(4), 0, dp(4));
            card.addView(preview, MATCH_PARENT, WRAP_CONTENT);
            when = label(context, "", 14, secondary(), false);
            card.addView(when, MATCH_PARENT, WRAP_CONTENT);
        }
    }

    private static void toast(BaseFragment parent, int key) {
        if (parent.getParentActivity() != null) Toast.makeText(parent.getParentActivity(), getString(key), Toast.LENGTH_SHORT).show();
    }

    public static void showMessage(BaseFragment parent, MessageObject obj) {
        long owner = parent.getUserConfig().getClientUserId();
        long did = obj.getDialogId();
        int mid = obj.getId();
        if (owner <= 0) return;
        Utilities.globalQueue.postRunnable(() -> {
            try {
                Entry entry = NexogramArchiveDb.forOwner(owner).find(did, mid);
                AndroidUtilities.runOnUIThread(() -> {
                    if (owner != parent.getUserConfig().getClientUserId() || parent.getParentActivity() == null) return;
                    if (entry == null) open(parent, did);
                    else details(parent, owner, entry, true);
                });
            } catch (RuntimeException e) {
                AndroidUtilities.runOnUIThread(() -> toast(parent, R.string.NexogramArchiveDbError));
            }
        });
    }

    private static boolean canJump(BaseFragment parent, long source, Entry entry) {
        return NexogramHistory.canJump(parent.getUserConfig().getClientUserId(), source, entry.dialog,
                entry.message, entry.deleted, NexogramConfig.isSaveDeletedMessages())
                && !DialogObject.isEncryptedDialog(entry.dialog) && !DialogObject.isFolderDialogId(entry.dialog);
    }

    private static void jump(BaseFragment parent, long source, Entry entry) {
        if (!canJump(parent, source, entry) || parent.getParentLayout() == null
                || parent.getParentLayout().getLastFragment() != parent
                || !NexogramArchiveClient.active(parent.getCurrentAccount(), source)) return;
        BaseFragment previous = parent.getParentLayout().getBackgroundFragment();
        if (previous instanceof ChatActivity chat && previous.getCurrentAccount() == parent.getCurrentAccount()
                && chat.getDialogId() == entry.dialog && chat.getChatMode() == ChatActivity.MODE_DEFAULT
                && !chat.isThreadChat()) {
            parent.finishFragment();
            chat.getNotificationCenter().doOnIdle(() -> {
                if (chat.getParentActivity() != null && canJump(chat, source, entry)) {
                    chat.scrollToMessageId(entry.message, 0, true, 0, true, 0);
                }
            });
            return;
        }
        Bundle args = new Bundle();
        if (entry.dialog > 0) args.putLong("user_id", entry.dialog);
        else args.putLong("chat_id", -entry.dialog);
        args.putInt("message_id", entry.message);
        if (!parent.getMessagesController().checkCanOpenChat(args, parent)) return;
        ChatActivity chat = new ChatActivity(args);
        chat.setCurrentAccount(parent.getCurrentAccount());
        if (!parent.presentFragment(chat)) toast(parent, R.string.NexogramArchiveMissingChat);
    }

    private static void details(BaseFragment parent, long source, Entry entry, boolean fromChat) {
        Context context = parent.getParentActivity();
        if (context == null || (source > 0 && source != parent.getUserConfig().getClientUserId())) return;
        ArrayList<CharSequence> labels = new ArrayList<>();
        ArrayList<Integer> icons = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        String content = body(entry);
        if (!fromChat && canJump(parent, source, entry)) {
            labels.add(getString(R.string.NexogramArchiveShowInChat));
            icons.add(R.drawable.msg_search);
            actions.add(() -> jump(parent, source, entry));
        }
        if (entry.deleted && source > 0 && NexogramArchiveAttachment.supported(entry.media) && !TextUtils.isEmpty(entry.origin)) {
            labels.add(getString(R.string.NexogramArchiveOpenMedia));
            icons.add(R.drawable.msg_download);
            actions.add(() -> NexogramArchiveMedia.open(parent, source, entry));
        }
        if (!entry.text.isEmpty() || !entry.replacement.isEmpty()) {
            labels.add(getString(R.string.Copy));
            icons.add(R.drawable.msg_copy);
            actions.add(() -> {
                if (AndroidUtilities.addToClipboard(entry.deleted ? entry.text : content)) toast(parent, R.string.NexogramArchiveCopied);
            });
        }
        if (fromChat) {
            labels.add(getString(R.string.NexogramArchiveJump));
            icons.add(R.drawable.msg_archive);
            actions.add(() -> open(parent, entry.dialog));
        }
        if (entry.deleted) {
            labels.add(getString(R.string.NexogramArchiveRemove));
            icons.add(R.drawable.msg_delete);
            actions.add(() -> confirmRemoval(parent, source, entry));
        }
        String info = entry.sent > 0 ? LocaleController.formatString(R.string.NexogramArchiveSent,
                LocaleController.formatDateTime(entry.sent, true)) + "\n\n" : "";
        int[] drawables = new int[icons.size()];
        for (int i = 0; i < icons.size(); i++) drawables[i] = icons.get(i);
        parent.showDialog(new AlertDialog.Builder(context, parent.getResourceProvider())
                .setTitle(stamp(entry)).setMessage(info + content)
                .setItems(labels.toArray(new CharSequence[0]), drawables, (d, which) -> {
                    if (which >= 0 && which < actions.size()) AndroidUtilities.runOnUIThread(actions.get(which));
                })
                .setNegativeButton(getString(R.string.Close), null).create());
    }

    public static void confirmClear(BaseFragment parent, boolean legacy) {
        long source = legacy ? 0 : parent.getUserConfig().getClientUserId();
        if (!legacy && source <= 0) return;
        confirmRemoval(parent, source, null);
    }

    private static void confirmRemoval(BaseFragment parent, long source, Entry entry) {
        Context context = parent.getParentActivity();
        int account = parent.getCurrentAccount();
        long owner = parent.getUserConfig().getClientUserId();
        if (context == null || owner <= 0 || (source != 0 && source != owner)) return;
        int title = entry != null ? R.string.NexogramArchiveRemove : source == 0
                ? R.string.NexogramArchiveClearLegacy : R.string.NexogramArchiveClearTitle;
        parent.showDialog(new AlertDialog.Builder(context, parent.getResourceProvider())
                .setTitle(getString(title))
                .setMessage(getString(entry == null ? R.string.NexogramArchiveClearText : R.string.NexogramArchiveRemoveConfirm))
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(entry == null ? R.string.Clear : R.string.Delete), (d, which) -> {
                    if (!NexogramArchiveClient.active(account, owner)) return;
                    Utilities.globalQueue.postRunnable(() -> {
                        try {
                            NexogramArchiveDb db = NexogramArchiveDb.forOwner(source);
                            if (entry == null) db.clearAll();
                            else db.remove(entry.dialog, entry.message);
                            AndroidUtilities.runOnUIThread(() -> {
                                if (owner != parent.getUserConfig().getClientUserId()) return;
                                if (entry == null) toast(parent, R.string.NexogramArchiveCleared);
                                if (source == 0) {
                                    NexogramArchiveClient.notifyChange(account, owner, Collections.emptySet());
                                } else {
                                    NotificationCenter.getInstance(account).postNotificationName(
                                            NotificationCenter.nexogramArchiveChanged, owner, Collections.emptySet(),
                                            entry == null ? 0L : entry.dialog, entry == null ? 0 : entry.message);
                                }
                            });
                        } catch (RuntimeException e) {
                            AndroidUtilities.runOnUIThread(() -> toast(parent, R.string.NexogramArchiveDbError));
                        }
                    });
                }).create());
    }
}
