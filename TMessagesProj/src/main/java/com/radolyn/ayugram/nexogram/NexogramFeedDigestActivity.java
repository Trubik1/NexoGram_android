package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import static org.telegram.messenger.AndroidUtilities.dp;
import static com.radolyn.ayugram.nexogram.NexogramFeedDigestMath.*;

public final class NexogramFeedDigestActivity extends BaseFragment {
    private List<Post> posts = Collections.emptyList();
    private List<Card> cards = Collections.emptyList(), visible = Collections.emptyList();
    private EditText search;
    private TextView status, ai, day, week, ads;
    private ListView list;
    private boolean weekly, hideAds = true, loaded;
    private volatile int generation;
    private int revision;

    @Override public View createView(Context context) {
        actionBar.setTitle("Сводка каналов");
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.createMenu().addItem(1, R.drawable.msg_retry).setContentDescription("Обновить");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
                if (id == 1) load();
            }
        });
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        root.setPadding(dp(16), dp(8), dp(16), 0);
        search = new EditText(context);
        search.setSingleLine();
        search.setTextSize(16);
        search.setHint("Поиск по тексту и каналам");
        search.setHintTextColor(NexogramDesignUi.secondary());
        search.setTextColor(NexogramDesignUi.text());
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) { if (loaded) filter(); }
        });
        root.addView(search, -1, dp(48));
        HorizontalScrollView strip = new HorizontalScrollView(context);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(context);
        strip.addView(row);
        day = label(context, "Сегодня", 15);
        week = label(context, "7 дней", 15);
        ads = label(context, "", 15);
        day.setOnClickListener(v -> { weekly = false; regroup(); });
        week.setOnClickListener(v -> { weekly = true; regroup(); });
        ads.setOnClickListener(v -> { hideAds = !hideAds; regroup(); });
        for (TextView chip : new TextView[]{day, week, ads}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(44));
            lp.setMarginEnd(dp(8));
            chip.setPadding(dp(16), 0, dp(16), 0);
            chip.setGravity(Gravity.CENTER);
            row.addView(chip, lp);
        }
        root.addView(strip);
        status = label(context, "", 14);
        status.setPadding(0, dp(10), 0, dp(10));
        root.addView(status);
        list = new ListView(context);
        list.setDivider(null);
        list.setDividerHeight(dp(8));
        list.setAdapter(new Stories());
        list.setOnItemClickListener((parent, view, position, id) -> open(visible.get(position).first));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        ai = label(context, "Выжать главное через ИИ", 16);
        ai.setGravity(Gravity.CENTER);
        ai.setOnClickListener(v -> summarize());
        chip(ai, true);
        root.addView(ai, -1, dp(52));
        fragmentView = root;
        load();
        return root;
    }

    private static TextView label(Context context, String value, int size) {
        TextView text = new TextView(context);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(NexogramDesignUi.text());
        return text;
    }

    private void chip(TextView view, boolean selected) {
        int bg = selected ? Theme.getColor(Theme.key_featuredStickers_addButton) : NexogramDesignUi.surface();
        int fg = NexogramDesign.foreground(bg);
        view.setTextColor(fg);
        view.setSelected(selected);
        view.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), bg, NexogramDesign.blend(bg, fg, .12f)));
    }

    private void open(Post p) {
        Bundle args = new Bundle();
        args.putLong("chat_id", p.channel);
        args.putInt("message_id", p.id);
        presentFragment(new ChatActivity(args));
    }

    private final class Stories extends BaseAdapter {
        public int getCount() { return visible.size(); }
        public Card getItem(int i) { return visible.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View old, ViewGroup parent) {
            Context c = parent.getContext();
            LinearLayout row = (LinearLayout) old;
            if (row == null) {
                row = new LinearLayout(c);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(dp(16), dp(16), dp(16), dp(8));
                row.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(20),
                        NexogramDesignUi.surface(), Theme.getColor(Theme.key_windowBackgroundGray)));
                TextView heading = label(c, "", 15);
                heading.setTypeface(Typeface.DEFAULT_BOLD);
                heading.setSingleLine();
                heading.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(heading, -1, -2);
                TextView body = label(c, "", 16);
                body.setPadding(0, dp(8), 0, dp(8));
                body.setMaxLines(7);
                body.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(body, -1, -2);
                TextView sources = label(c, "", 14);
                sources.setGravity(Gravity.CENTER);
                sources.setPadding(dp(12), 0, dp(12), 0);
                sources.setFocusable(false);
                row.addView(sources, -2, dp(40));
            }
            Card card = getItem(i);
            String date = android.text.format.DateFormat.format("dd.MM · HH:mm", card.first.date * 1000L).toString();
            ((TextView) row.getChildAt(0)).setText(date + "   " + card.first.source);
            ((TextView) row.getChildAt(1)).setText(card.first.text);
            TextView badge = (TextView) row.getChildAt(2);
            badge.setVisibility(card.sources.size() > 1 ? View.VISIBLE : View.GONE);
            badge.setTextColor(NexogramDesign.foreground(Theme.getColor(Theme.key_windowBackgroundGray)));
            badge.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(20),
                    Theme.getColor(Theme.key_windowBackgroundGray), NexogramDesignUi.surface()));
            badge.setText("В " + card.sources.size() + " каналах  ›");
            badge.setOnClickListener(v -> {
                List<Post> sources = new ArrayList<>(card.sources.values());
                String[] names = new String[sources.size()];
                for (int j = 0; j < names.length; j++) names[j] = sources.get(j).source;
                showDialog(new AlertDialog.Builder(c).setTitle("Источники")
                        .setItems(names, (dialog, which) -> open(sources.get(which))).create());
            });
            return row;
        }
    }

    private void load() {
        int request = ++generation;
        loaded = false;
        regroup();
        Map<Long, String> channels = new LinkedHashMap<>();
        for (TLRPC.Dialog dialog : getMessagesController().getAllDialogs()) {
            if (dialog.id >= 0) continue;
            TLRPC.Chat chat = getMessagesController().getChat(-dialog.id);
            if (chat != null && ChatObject.isChannel(chat) && !chat.megagroup && !ChatObject.isNotInChat(chat)) {
                channels.put(chat.id, chat.title);
            }
        }
        MessagesStorage storage = getMessagesStorage();
        int now = getConnectionsManager().getCurrentTime();
        storage.getStorageQueue().postRunnable(() -> {
            List<Post> buffer = new ArrayList<>();
            try {
                // Use the covering (uid,date,mid) index before reading potentially large message blobs.
                if (!channels.isEmpty()) {
                    StringBuilder ids = new StringBuilder();
                    for (long channel : channels.keySet()) {
                        if (ids.length() > 0) ids.append(',');
                        ids.append(-channel);
                    }
                    SQLiteCursor cursor = storage.getDatabase().queryFinalized(
                            "SELECT mid,date,data,uid FROM messages_v2 WHERE rowid IN (SELECT rowid FROM messages_v2 "
                            + "WHERE uid IN (" + ids + ") AND date BETWEEN ? AND ? AND mid>0 "
                            + "ORDER BY date DESC,mid DESC LIMIT 2000)", now - 7 * 86400, now);
                    try {
                        while (cursor.next()) {
                            if (generation != request) return;
                            long channel = -cursor.longValue(3);
                            NativeByteBuffer data = cursor.byteBufferValue(2);
                            if (data == null) continue;
                            try {
                                TLRPC.Message m = TLRPC.Message.TLdeserialize(data, data.readInt32(true), false);
                                if (m == null || m.action != null || TextUtils.isEmpty(m.message)) continue;
                                int id = cursor.intValue(0);
                                String origin = channel + ":" + id;
                                if (m.fwd_from != null && m.fwd_from.channel_post > 0 && m.fwd_from.from_id != null
                                        && m.fwd_from.from_id.channel_id != 0) {
                                    origin = m.fwd_from.from_id.channel_id + ":" + m.fwd_from.channel_post;
                                }
                                StringBuilder links = new StringBuilder();
                                for (TLRPC.MessageEntity entity : m.entities) {
                                    if (entity.url != null) links.append(entity.url).append(' ');
                                }
                                buffer.add(new Post(channel, id, cursor.intValue(1), channels.get(channel),
                                        m.message, origin, links.toString()));
                            } finally {
                                data.reuse();
                            }
                        }
                    } finally {
                        cursor.dispose();
                    }
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (request != generation) return;
                    loaded = true;
                    posts = buffer;
                    regroup();
                });
            } catch (Exception e) {
                FileLog.e(e);
                AndroidUtilities.runOnUIThread(() -> {
                    if (request == generation) status.setText("Не удалось прочитать кэш. Нажмите «Обновить»");
                });
            }
        });
    }

    private void regroup() {
        int ticket = ++revision;
        chip(day, !weekly);
        chip(week, weekly);
        chip(ads, hideAds);
        ads.setText(hideAds ? "Без рекламы" : "С рекламой");
        status.setText("Собираем сводку…");
        ai.setEnabled(false);
        ai.setAlpha(.5f);
        cards = visible = Collections.emptyList();
        ((Stories) list.getAdapter()).notifyDataSetChanged();
        if (!loaded) return;
        long since = getConnectionsManager().getCurrentTime() - (weekly ? 7 : 1) * 86400L;
        boolean hide = hideAds;
        List<Post> snapshot = posts;
        Utilities.globalQueue.postRunnable(() -> {
            List<Card> result = group(snapshot, since, hide);
            AndroidUtilities.runOnUIThread(() -> {
                if (ticket != revision) return;
                cards = result;
                filter();
            });
        });
    }

    private void filter() {
        visible = search(cards, search.getText().toString());
        ai.setEnabled(!visible.isEmpty());
        ai.setAlpha(ai.isEnabled() ? 1f : .5f);
        status.setText(posts.isEmpty() ? "Нет постов в кэше. Откройте каналы и обновите сводку."
                : visible.isEmpty() ? "Нет совпадений" : (weekly ? "7 дней" : "24 часа") + "  ·  Из кэша  ·  " + visible.size());
        ((Stories) list.getAdapter()).notifyDataSetChanged();
        list.setSelection(0);
    }

    private void summarize() {
        List<Card> selected = visible;
        int count = Math.min(30, selected.size());
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Сводка через ИИ")
                .setMessage("Отправить текст последних постов (" + count + ") через NexoGram Cloud выбранному ИИ?")
                .setNegativeButton("Отмена", null).setPositiveButton("Отправить", (d, w) -> {
                    StringBuilder prompt = new StringBuilder();
                    for (int i = 0; i < count; i++) {
                        Post post = selected.get(i).first;
                        prompt.append(post.source).append(" — ").append(post.text, 0, Math.min(600, post.text.length())).append("\n\n");
                    }
                    NexogramChatAiHelper.summarizeFeed(this, prompt.toString());
                }).create());
    }

    @Override public void onFragmentDestroy() {
        generation++;
        revision++;
        super.onFragmentDestroy();
    }
}
