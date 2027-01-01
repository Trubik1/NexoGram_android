package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DispatchQueue2;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;

import static org.telegram.messenger.AndroidUtilities.dp;
import static com.radolyn.ayugram.nexogram.NexogramFeedDigestMath.*;

public final class NexogramFeedDigestActivity extends BaseFragment {
    private NexogramFeedReader reader;
    private DispatchQueue2 worker;
    private List<Post> posts = Collections.emptyList();
    private List<Card> visible = Collections.emptyList();
    private final Map<Long, String> channels = new HashMap<>();
    private Digest digest;
    private EditText query;
    private TextView status, ai;
    private NexogramChoiceChip day, week, ads, source;
    private ListView list;
    private final Stories adapter = new Stories();
    private boolean weekly, hideAds = true, loaded, atLimit, failed;
    private long channel;
    private int revision;
    private String appliedQuery = "";

    @Override public View createView(Context context) {
        if (worker == null) worker = new DispatchQueue2("NexoFeed", true, android.os.Process.THREAD_PRIORITY_BACKGROUND);
        actionBar.setTitle("Сводка каналов");
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.createMenu().addItem(1, R.drawable.msg_retry).setContentDescription("Обновить");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
                if (id == 1) load();
            }
        });
        LinearLayout root = column(context);
        root.setBackgroundColor(background());
        root.setPadding(dp(16), dp(8), dp(16), dp(8));
        FrameLayout searchBox = new FrameLayout(context);
        searchBox.setBackground(Theme.createRoundRectDrawable(dp(24), NexogramDesignUi.surface()));
        query = input(context, "Текст или канал");
        query.setPaddingRelative(dp(44), 0, dp(44), 0);
        searchBox.addView(query, -1, -1);
        ImageView search = icon(context, R.drawable.msg_search);
        searchBox.addView(search, new FrameLayout.LayoutParams(dp(44), -1, Gravity.START));
        ImageView clear = icon(context, R.drawable.msg_close);
        clear.setContentDescription("Очистить поиск");
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> query.setText(""));
        searchBox.addView(clear, new FrameLayout.LayoutParams(dp(44), -1, Gravity.END));
        query.addTextChangedListener(watch(() -> {
            clear.setVisibility(query.length() > 0 ? View.VISIBLE : View.GONE);
            if (digest != null) filter(true);
        }));
        root.addView(searchBox, -1, dp(48));
        HorizontalScrollView strip = new HorizontalScrollView(context);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(context);
        strip.addView(row);
        day = chip(row, "24 часа", 0);
        week = chip(row, "7 дней", 0);
        source = chip(row, "Все каналы", R.drawable.msg_channel);
        source.setMaxWidth(dp(196));
        source.setEllipsize(TextUtils.TruncateAt.END);
        ads = chip(row, "Без рекламы", 0);
        day.setOnClickListener(v -> { if (weekly) { weekly = false; regroup(); } });
        week.setOnClickListener(v -> { if (!weekly) { weekly = true; regroup(); } });
        ads.setOnClickListener(v -> { hideAds = !hideAds; regroup(); });
        source.setOnClickListener(v -> chooseChannel());
        root.addView(strip);
        status = label(context, 14);
        status.setTextColor(NexogramDesign.readable(NexogramDesignUi.secondary(), background(), 4.5));
        status.setPadding(dp(2), dp(6), dp(2), dp(12));
        root.addView(status);
        list = new ListView(context);
        list.setDivider(null);
        list.setDividerHeight(dp(8));
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (view.getTag() instanceof Post post) open(post);
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        ai = label(context, 16);
        ai.setText("Выжать главное через ИИ");
        ai.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        ai.setGravity(Gravity.CENTER);
        ai.setMinHeight(dp(52));
        ai.setOnClickListener(v -> summarize());
        int accent = NexogramDesignUi.resolved(NexogramConfig.getDesign(), NexogramDesign.Slot.BUTTONS);
        ai.setTextColor(NexogramDesign.foreground(accent));
        ai.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), accent,
                NexogramDesign.blend(accent, ai.getCurrentTextColor(), .12f)));
        LinearLayout.LayoutParams footer = new LinearLayout.LayoutParams(-1, -2);
        footer.topMargin = dp(8);
        root.addView(ai, footer);
        fragmentView = root;
        load();
        return root;
    }

    private static int background() { return Theme.getColor(Theme.key_windowBackgroundGray); }

    private static LinearLayout column(Context context) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private static TextView label(Context context, int size) {
        return NexogramDesignUi.label(context, "", size, NexogramDesignUi.text(), false);
    }

    private static EditText input(Context context, String hint) {
        EditText text = new EditText(context);
        text.setSingleLine();
        text.setTextSize(16);
        text.setHint(hint);
        text.setHintTextColor(NexogramDesignUi.secondary());
        text.setTextColor(NexogramDesignUi.text());
        text.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        text.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            AndroidUtilities.hideKeyboard(v);
            return true;
        });
        text.setBackground(null);
        return text;
    }

    private static TextWatcher watch(Runnable action) {
        return new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) { action.run(); }
        };
    }

    private static ImageView icon(Context context, int resource) {
        ImageView image = new ImageView(context);
        image.setImageResource(resource);
        image.setColorFilter(NexogramDesignUi.secondary());
        image.setScaleType(ImageView.ScaleType.CENTER);
        return image;
    }

    private static NexogramChoiceChip chip(LinearLayout row, String name, int icon) {
        NexogramChoiceChip chip = new NexogramChoiceChip(row.getContext(), name, icon, false);
        chip.colors(NexogramDesignUi.resolved(NexogramConfig.getDesign(), NexogramDesign.Slot.CHIPS),
                background(), NexogramDesignUi.text());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(48));
        params.topMargin = dp(6);
        params.setMarginEnd(dp(6));
        row.addView(chip, params);
        return chip;
    }

    private void chooseChannel() {
        Context context = getParentActivity();
        if (context == null || channels.isEmpty()) return;
        LinearLayout box = column(context);
        box.setPadding(dp(20), 0, dp(20), dp(8));
        EditText find = input(context, "Поиск канала");
        box.addView(find, -1, dp(48));
        List<Long> ids = new ArrayList<>(channels.keySet());
        ids.sort((a,b) -> channels.get(a).compareToIgnoreCase(channels.get(b)));
        List<Long> matches = new ArrayList<>();
        BaseAdapter options = new BaseAdapter() {
            public int getCount() { return matches.size(); }
            public Long getItem(int i) { return matches.get(i); }
            public long getItemId(int i) { return matches.get(i); }
            public View getView(int i, View old, ViewGroup parent) {
                TextView name = old == null ? label(context, 16) : (TextView) old;
                long id = getItemId(i);
                name.setText((channel == id ? "✓  " : "") + (id == 0 ? "Все каналы" : channels.get(id)));
                name.setSelected(channel == id);
                name.setMinHeight(dp(52));
                name.setMaxLines(2);
                name.setEllipsize(TextUtils.TruncateAt.END);
                return name;
            }
        };
        ListView choices = new ListView(context);
        choices.setAdapter(options);
        choices.setNestedScrollingEnabled(true);
        box.addView(choices, -1, Math.min(dp(320), AndroidUtilities.displaySize.y / 2));
        BottomSheet sheet = new BottomSheet.Builder(context, true).setTitle("Каналы в кэше")
                .setCustomView(box).create();
        Runnable update = () -> {
            matches.clear();
            matches.add(0L);
            String value = fold(find.getText().toString().trim());
            for (Long id : ids) if (fold(channels.get(id)).contains(value)) matches.add(id);
            options.notifyDataSetChanged();
            choices.setSelection(0);
        };
        find.addTextChangedListener(watch(update));
        update.run();
        choices.setOnItemClickListener((parent, view, position, id) -> {
            channel = id;
            sheet.dismiss();
            updateChannelChip();
            if (digest != null) filter(false);
        });
        showDialog(sheet);
    }

    private void updateChannelChip() {
        source.setEnabled(!channels.isEmpty());
        source.setText(channel == 0 ? "Все каналы" : channels.get(channel));
        source.checked(channel != 0, true);
    }

    private void open(Post p) {
        if (getParentActivity() == null) return;
        if (!NexogramFeedReader.subscribed(getMessagesController().getChat(p.channel))) {
            android.widget.Toast.makeText(getParentActivity(), "Канал больше недоступен", android.widget.Toast.LENGTH_SHORT).show();
            load();
            return;
        }
        AndroidUtilities.hideKeyboard(query);
        Bundle args = new Bundle();
        args.putLong("chat_id", p.channel);
        args.putInt("message_id", p.id);
        presentFragment(new ChatActivity(args));
    }

    private static CharSequence marked(String text, String needle) {
        if (needle.isEmpty()) return text;
        String folded = fold(text);
        if (folded.length() != text.length()) return text;
        int i = folded.indexOf(needle);
        if (i < 0) return text;
        SpannableString span = new SpannableString(text);
        span.setSpan(new StyleSpan(Typeface.BOLD), i, i + needle.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return span;
    }

    private final class Stories extends BaseAdapter {
        public int getCount() { return visible.size(); }
        public Card getItem(int i) { return visible.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View old, ViewGroup parent) {
            Context c = parent.getContext();
            StoryRow row = old == null ? new StoryRow(c) : (StoryRow) old;
            row.bind(getItem(i));
            return row;
        }
    }

    private final class StoryRow extends LinearLayout {
        final TextView name, time, body, badge;
        StoryRow(Context c) {
            super(c);
            setOrientation(VERTICAL);
            setPadding(dp(16), dp(16), dp(16), dp(8));
            setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(20),
                    NexogramDesignUi.surface(), background()));
            LinearLayout header = new LinearLayout(c);
            name = label(c, 15);
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            header.addView(name, new LayoutParams(0, -2, 1));
            time = label(c, 13);
            time.setTextColor(NexogramDesignUi.secondary());
            time.setPaddingRelative(dp(8), 0, 0, 0);
            header.addView(time, -2, -2);
            addView(header, -1, -2);
            body = label(c, 16);
            body.setPadding(0, dp(8), 0, dp(8));
            body.setMaxLines(7);
            body.setLineSpacing(dp(2), 1f);
            body.setEllipsize(TextUtils.TruncateAt.END);
            addView(body, -1, -2);
            badge = label(c, 14);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(dp(12), 0, dp(12), 0);
            badge.setFocusable(false);
            badge.setTextColor(NexogramDesign.readable(NexogramDesignUi.resolved(NexogramConfig.getDesign(),
                    NexogramDesign.Slot.CHIPS), background(), 4.5));
            badge.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(20), background(), NexogramDesignUi.surface()));
            addView(badge, -2, dp(44));
        }

        void bind(Card card) {
            Post p = card.first;
            setTag(p);
            name.setText(marked(p.source, appliedQuery));
            time.setText(android.text.format.DateFormat.format("dd.MM · HH:mm", p.date * 1000L));
            body.setText(marked(excerpt(p.text, appliedQuery), appliedQuery));
            int size = card.sources.size();
            badge.setVisibility(size > 1 ? View.VISIBLE : View.GONE);
            badge.setText("В " + size + (singular(size) ? " канале" : " каналах") + "  ›");
            badge.setOnClickListener(v -> {
                List<Post> sources = new ArrayList<>(card.sources.values());
                String[] names = new String[sources.size()];
                for (int j = 0; j < names.length; j++) names[j] = sources.get(j).source;
                showDialog(new AlertDialog.Builder(getContext()).setTitle("Источники")
                        .setItems(names, (dialog, which) -> open(sources.get(which))).create());
            });
        }
    }

    private void load() {
        if (reader != null) reader.cancel();
        loaded = false;
        failed = false;
        posts = Collections.emptyList();
        channels.clear();
        source.setEnabled(false);
        regroup();
        reader = new NexogramFeedReader(getMessagesController(), getMessagesStorage(), getConnectionsManager().getCurrentTime(),
                (data, limited) -> {
                    if (data == null) {
                        failed = true;
                        regroup();
                        return;
                    }
                    loaded = true;
                    atLimit = limited;
                    posts = data;
                    for (Post post : posts) channels.put(post.channel, post.source);
                    if (!channels.containsKey(channel)) channel = 0;
                    updateChannelChip();
                    regroup();
                });
        reader.start();
    }

    private void regroup() {
        int ticket = ++revision;
        worker.cleanupQueue();
        digest = null;
        day.checked(!weekly, true);
        week.checked(weekly, true);
        ads.checked(hideAds, true);
        ads.setText(hideAds ? "Без рекламы" : "С рекламой");
        status.setText(failed ? "Не удалось прочитать кэш. Нажмите «Обновить»" : "Собираем сводку…");
        enableAi(false);
        visible = Collections.emptyList();
        adapter.notifyDataSetChanged();
        if (!loaded) return;
        long since = getConnectionsManager().getCurrentTime() - (weekly ? 7 : 1) * 86400L;
        boolean hide = hideAds;
        List<Post> snapshot = posts;
        worker.postRunnable(() -> {
            Digest result = digest(snapshot, since, hide);
            AndroidUtilities.runOnUIThread(() -> {
                if (ticket != revision) return;
                digest = result;
                filter(false);
            });
        });
    }

    private void filter(boolean typing) {
        int ticket = ++revision;
        worker.cleanupQueue();
        String needle = fold(query.getText().toString().trim());
        long selected = channel;
        Digest snapshot = digest;
        enableAi(false);
        worker.postRunnable(() -> {
            List<Card> result = search(snapshot.cards, needle, selected);
            AndroidUtilities.runOnUIThread(() -> {
                if (ticket != revision) return;
                appliedQuery = needle;
                visible = result;
                enableAi(!visible.isEmpty());
                if (posts.isEmpty()) {
                    status.setText("Нет текстовых постов в кэше. Откройте каналы и обновите сводку.");
                } else if (needle.isEmpty() && selected == 0) {
                    status.setText(statistics(snapshot, atLimit));
                } else {
                    status.setText(visible.isEmpty() ? "Нет совпадений" : "Найдено " + visible.size() + " · из кэша");
                }
                adapter.notifyDataSetChanged();
                list.setSelection(0);
            });
        }, typing ? 120 : 0);
    }

    private void enableAi(boolean enabled) {
        ai.setEnabled(enabled);
        ai.setAlpha(enabled ? 1f : .5f);
    }

    private boolean maySummarize(Post p) {
        org.telegram.tlgen.TLGen_Chat chat = getMessagesController().getChat(p.channel);
        return NexogramFeedReader.subscribed(chat) && !getMessagesController().isChatNoForwards(chat);
    }

    private void summarize() {
        android.app.Activity activity = getParentActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        List<Post> selected = forSummary(visible);
        selected.removeIf(post -> !maySummarize(post));
        if (selected.isEmpty()) {
            android.widget.Toast.makeText(activity, "Нет доступных для отправки постов", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        showDialog(new AlertDialog.Builder(activity).setTitle("Сводка через ИИ")
                .setMessage("Отправить выбранному ИИ через NexoGram Cloud названия каналов и текст постов ("
                        + selected.size() + ")? До 600 знаков на пост. Защищённые записи пропускаются.")
                .setNegativeButton("Отмена", null).setPositiveButton("Отправить", (d, w) -> {
                    selected.removeIf(post -> !maySummarize(post));
                    if (!selected.isEmpty()) NexogramChatAiHelper.summarizeFeed(this, prompt(selected));
                }).create());
    }

    @Override public void onFragmentDestroy() {
        revision++;
        if (reader != null) reader.cancel();
        if (worker != null) worker.recycle();
        super.onFragmentDestroy();
    }
}
