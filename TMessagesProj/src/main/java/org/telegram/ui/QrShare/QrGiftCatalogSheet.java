package org.telegram.ui.QrShare;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.radolyn.ayugram.nexogram.NexogramChoiceChip;
import com.radolyn.ayugram.nexogram.NexogramDesign;
import com.radolyn.ayugram.nexogram.NexogramPalette;
import com.radolyn.ayugram.nexogram.NexogramQrLayout;
import com.radolyn.ayugram.nexogram.NexogramQrGiftQuery;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import android.text.TextWatcher;
import org.telegram.ui.Stars.StarsController;

import java.util.ArrayList;
import java.util.HashSet;

/** Browsing or applying a decoration never opens a purchase flow. */
final class QrGiftCatalogSheet {
    private final int account;
    private final ConnectionsManager connections;
    private final Utilities.Callback<TL_stars.StarGift> choose;
    private final BottomSheet sheet;
    private final EditTextBoldCursor search;
    private final TextView status;
    private final NexogramChoiceChip all, collectibles;
    private final RecyclerView grid;
    private final int primary, secondary, accent;
    private final ArrayList<TL_stars.StarGift> catalog = new ArrayList<>();
    private final ArrayList<TL_stars.StarGift> items = new ArrayList<>();
    private final HashSet<Long> shown = new HashSet<>();
    private final Runnable request = this::loadPage;
    private NexogramQrGiftQuery query = new NexogramQrGiftQuery("");
    private NexogramQrGiftQuery.Pages pages;
    private int generation, catalogRequest, searchRequest;
    private boolean uniqueOnly, closed, catalogFailed, pageFailed, waiting;

    QrGiftCatalogSheet(BaseFragment parent, int currentAccount, Utilities.Callback<TL_stars.StarGift> onChosen) {
        account = currentAccount;
        connections = ConnectionsManager.getInstance(account);
        choose = onChosen;
        Context context = parent.getParentActivity();
        Theme.ResourcesProvider provider = parent.getResourceProvider();
        primary = Theme.getColor(Theme.key_dialogTextBlack, provider);
        int surface = Theme.getColor(Theme.key_dialogBackground, provider);
        secondary = NexogramDesign.readable(Theme.getColor(Theme.key_dialogTextGray3, provider), surface, 4.5);
        accent = NexogramPalette.chips(Theme.getColor(Theme.key_dialogTextBlue2, provider), surface);
        TextView title = label(context, 20, primary);
        TextView hint = label(context, 14, secondary);
        LinearLayout root = new LinearLayout(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int height = MeasureSpec.getSize(heightSpec);
                boolean compact = MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED
                        && NexogramQrLayout.compact(Math.round(height / AndroidUtilities.density),
                        getResources().getConfiguration().fontScale);
                title.setVisibility(compact ? GONE : VISIBLE);
                hint.setVisibility(compact ? GONE : VISIBLE);
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(6), dp(16), dp(4));
        title.setTypeface(AndroidUtilities.bold());
        title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        title.setMinHeight(dp(40));
        root.addView(title, LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT);
        title.setText(getString(R.string.NexogramQrCatalog));
        hint.setGravity(Gravity.START);
        hint.setText(getString(R.string.NexogramQrCatalogHint));
        root.addView(hint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        search = new EditTextBoldCursor(context);
        search.setSingleLine(true);
        search.setTextSize(16);
        search.setTextColor(primary);
        search.setHintTextColor(secondary);
        search.setCursorColor(accent);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setHint(getString(R.string.NexogramQrGiftSearch));
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(180)});
        FrameLayout input = new FrameLayout(context);
        GradientDrawable searchBg = surface(primary, 16, 16);
        input.setBackground(searchBg);
        search.setBackground(null);
        search.setPaddingRelative(dp(14), 0, dp(44), 0);
        search.setOnFocusChangeListener((v, focused) -> searchBg.setStroke(dp(1.5f),
                focused ? accent : 0));
        input.addView(search, LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT);
        ImageView clear = new ImageView(context);
        clear.setScaleType(ImageView.ScaleType.CENTER);
        clear.setImageResource(R.drawable.msg_close);
        clear.setColorFilter(secondary);
        clear.setContentDescription(getString(R.string.Clear));
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> search.setText(""));
        input.addView(clear, LayoutHelper.createFrame(44, 44, Gravity.END | Gravity.CENTER_VERTICAL));
        root.addView(input, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
        HorizontalScrollView strip = new HorizontalScrollView(context);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setFillViewport(true);
        LinearLayout tabs = new LinearLayout(context);
        tabs.setGravity(Gravity.CENTER_HORIZONTAL);
        all = new NexogramChoiceChip(context, getString(R.string.NexogramQrGiftsAll), R.drawable.menu_gift, false);
        collectibles = new NexogramChoiceChip(context, getString(R.string.NexogramQrGiftsUnique),
                R.drawable.msg_premium_liststar, false);
        all.colors(accent, surface, primary);
        collectibles.colors(accent, surface, primary);
        all.setOnClickListener(v -> changeTab(false));
        collectibles.setOnClickListener(v -> changeTab(true));
        tabs.addView(all, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 3, 0));
        tabs.addView(collectibles, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 1f, 3, 0, 0, 0));
        strip.addView(tabs, LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        root.addView(strip, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 5));
        GridLayoutManager layout = new GridLayoutManager(context, 3);
        grid = new RecyclerView(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = Math.round(MeasureSpec.getSize(widthSpec) / AndroidUtilities.density);
                int cols = NexogramQrLayout.columns(width, getResources().getConfiguration().fontScale, false);
                if (cols != layout.getSpanCount()) layout.setSpanCount(cols);
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        grid.setLayoutManager(layout);
        grid.setItemAnimator(null);
        grid.setClipToPadding(false);
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrollStateChanged(@NonNull RecyclerView recycler, int state) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING) AndroidUtilities.hideKeyboard(search);
            }
        });
        grid.setAdapter(new GiftAdapter());
        root.addView(grid, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT,
                Math.round(Math.min(380, Math.max(168, AndroidUtilities.displaySize.y * 0.41f / AndroidUtilities.density))), 1f));
        status = label(context, 14, accent);
        status.setMinHeight(dp(48));
        status.setGravity(Gravity.CENTER);
        status.setPadding(dp(4), dp(6), dp(4), dp(6));
        root.addView(status, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        sheet = new BottomSheet.Builder(context, true, provider).setCustomView(root).create();
        sheet.setOnDismissListener(this::dispose);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                restart(true);
            }
        });
        search.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            AndroidUtilities.hideKeyboard(search);
            restart(false);
            return true;
        });
        catalog.addAll(StarsController.getInstance(account).gifts);
        parent.showDialog(sheet);
        loadCatalog();
    }

    private void changeTab(boolean onlyUnique) {
        if (uniqueOnly == onlyUnique) return;
        uniqueOnly = onlyUnique;
        restart(false);
    }

    private void loadCatalog() {
        if (closed || catalogRequest != 0) return;
        catalogFailed = false;
        catalogRequest = connections.sendRequest(new TL_stars.getStarGifts(), (response, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (closed) return;
                    catalogRequest = 0;
                    if (response instanceof TL_stars.TL_starGifts) {
                        catalog.clear();
                        catalog.addAll(((TL_stars.TL_starGifts) response).gifts);
                    }
                    catalogFailed = catalog.isEmpty();
                    if (query.slug == null && !query.invalidLink) {
                restart(false);
            } else if (query.slug != null && !uniqueOnly) {
                // A regular gift may have a numbered title. Keep an exact lookup in flight.
                int start = items.size();
                for (TL_stars.StarGift gift : catalog) {
                    if (query.matches(gift.title, gift.slug)) append(gift);
                }
                if (items.size() > start) grid.getAdapter().notifyItemRangeInserted(start, items.size() - start);
                render();
            }
                }));
        restart(false);
    }

    private void restart(boolean debounce) {
        if (closed) return;
        cancelSearch();
        query = new NexogramQrGiftQuery(search.getText().toString());
        pages = new NexogramQrGiftQuery.Pages();
        pageFailed = false;
        items.clear();
        shown.clear();
        all.checked(!uniqueOnly, all.isLaidOut());
        collectibles.checked(uniqueOnly, collectibles.isLaidOut());
        if (!uniqueOnly) {
            for (TL_stars.StarGift gift : catalog) {
                if (query.matches(gift.title, gift.slug)) append(gift);
            }
        }
        waiting = !query.invalidLink && (uniqueOnly || !query.text.isEmpty())
                && (!query.text.isEmpty() || !catalog.isEmpty());
        if (!waiting) pages.advance(null);
        grid.getAdapter().notifyDataSetChanged();
        render();
        grid.scrollToPosition(0);
        if (waiting) AndroidUtilities.runOnUIThread(request, debounce ? 320 : 0);
    }

    private void loadPage() {
        if (closed || searchRequest != 0 || pages.next() == null) return;
        final TLObject req;
        if (query.slug != null) {
            TL_stars.getUniqueStarGift exact = new TL_stars.getUniqueStarGift();
            exact.slug = query.slug;
            req = exact;
        } else {
            // Search by collection even when a user types the compact slug prefix.
            ArrayList<Long> ids = new ArrayList<>();
            for (TL_stars.StarGift gift : catalog) {
                if (gift.availability_resale > 0 && query.matches(gift.title, gift.slug)) ids.add(gift.id);
            }
            if (ids.size() == 1) {
                TL_stars.getResaleStarGifts one = new TL_stars.getResaleStarGifts();
                one.gift_id = ids.get(0);
                one.limit = 30;
                one.offset = pages.next();
                req = one;
            } else {
                TL_stars.getResaleStarGiftsMerged merged = new TL_stars.getResaleStarGiftsMerged();
                merged.gift_ids.addAll(ids);
                merged.query = ids.isEmpty() ? query.text : "";
                merged.limit = 30;
                merged.offset = pages.next();
                req = merged;
            }
        }
        int expected = generation;
        waiting = true;
        pageFailed = false;
        render();
        searchRequest = connections.sendRequest(req, (result, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (closed || expected != generation) return;
            searchRequest = 0;
            waiting = false;
            int start = items.size();
            if (result instanceof TL_stars.TL_payments_uniqueStarGift) {
                append(((TL_stars.TL_payments_uniqueStarGift) result).gift);
                pages.advance(null);
            } else if (result instanceof TL_stars.resaleStarGifts) {
                TL_stars.resaleStarGifts page = (TL_stars.resaleStarGifts) result;
                for (TL_stars.StarGift gift : page.gifts) append(gift);
                pages.advance(page.next_offset);
            } else if (error != null && error.code == 400 && query.slug != null) {
                pages.advance(null);
            } else {
                pageFailed = true;
            }
            if (items.size() > start) grid.getAdapter().notifyItemRangeInserted(start, items.size() - start);
            render();
        }));
    }

    private void append(TL_stars.StarGift gift) {
        if (gift == null || gift.getDocument() == null || !shown.add(gift.id)) return;
        items.add(gift);
    }

    private void render() {
        status.setOnClickListener(null);
        status.setClickable(false);
        status.setTextColor(secondary);
        status.setBackground(null);
        if (query.invalidLink) {
            status.setText(getString(R.string.NexogramQrGiftMissing));
        } else if (waiting || catalogRequest != 0 && items.isEmpty() && query.slug == null) {
            status.setText(getString(R.string.Loading));
        } else if (pageFailed || catalogFailed && query.text.isEmpty()) {
            status.setText(getString(R.string.NexogramQrGiftRetry));
            status.setTextColor(accent);
            status.setBackground(Theme.createRadSelectorDrawable(Theme.multAlpha(accent, .14f), 18, 18));
            status.setOnClickListener(v -> {
                if (pageFailed) loadPage();
                else loadCatalog();
            });
        } else if (pages.next() != null) {
            status.setText(getString(R.string.ShowMore));
            status.setTextColor(accent);
            status.setBackground(Theme.createRadSelectorDrawable(Theme.multAlpha(accent, .14f), 18, 18));
            status.setOnClickListener(v -> loadPage());
        } else if (items.isEmpty()) {
            status.setText(getString(R.string.NexogramQrGiftMissing));
        } else {
            status.setText(getString(R.string.NexogramQrGiftPick));
        }
    }

    private void cancelSearch() {
        generation++;
        AndroidUtilities.cancelRunOnUIThread(request);
        if (searchRequest != 0) connections.cancelRequest(searchRequest, true);
        searchRequest = 0;
    }

    private void dispose() {
        closed = true;
        cancelSearch();
        if (catalogRequest != 0) connections.cancelRequest(catalogRequest, true);
        AndroidUtilities.hideKeyboard(search);
    }

    private TextView label(Context context, int size, int color) {
        TextView view = new TextView(context);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setGravity(Gravity.CENTER);
        return view;
    }


    private static GradientDrawable surface(int color, int alpha, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ColorUtils.setAlphaComponent(color, alpha));
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    private final class GiftAdapter extends RecyclerView.Adapter<Tile> {
        @NonNull @Override public Tile onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Tile(new LinearLayout(parent.getContext()));
        }

        @Override public void onBindViewHolder(@NonNull Tile tile, int position) {
            tile.bind(items.get(position));
        }

        @Override public int getItemCount() {
            return items.size();
        }
    }

    private final class Tile extends RecyclerView.ViewHolder {
        private final BackupImageView image;
        private final TextView name;

        Tile(LinearLayout tile) {
            super(tile);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(18),
                    ColorUtils.setAlphaComponent(primary, 12), ColorUtils.setAlphaComponent(accent, 36)));
            tile.setPadding(dp(4), dp(8), dp(4), dp(8));
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            tile.setLayoutParams(lp);
            image = new BackupImageView(tile.getContext());
            image.getImageReceiver().setCurrentAccount(account);
            image.getImageReceiver().setAspectFit(true);
            tile.addView(image, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 76));
            name = label(tile.getContext(), 14, primary);
            name.setMaxLines(2);
            name.setMinLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tile.addView(name, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        void bind(TL_stars.StarGift gift) {
            TLRPC.Document document = gift.getDocument();
            image.getImageReceiver().setImage(ImageLocation.getForDocument(document), "84_84_firstframe",
                    DocumentObject.getSvgThumb(document, Theme.key_dialogTextBlack, 0.18f), "tgs", gift, 1);
            String title = gift.title;
            if (TextUtils.isEmpty(title)) {
                title = !TextUtils.isEmpty(gift.slug) ? gift.slug : "★ " + gift.stars;
            } else if (gift.num > 0) {
                title += " #" + gift.num;
            }
            name.setText(title);
            itemView.setContentDescription(title);
            itemView.setOnClickListener(v -> {
                if (closed) return;
                choose.run(gift);
                sheet.dismiss();
            });
        }
    }
}
