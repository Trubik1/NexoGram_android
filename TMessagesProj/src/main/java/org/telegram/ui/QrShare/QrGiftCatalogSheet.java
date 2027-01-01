package org.telegram.ui.QrShare;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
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
import com.radolyn.ayugram.nexogram.NexogramQrGiftPages;
import com.radolyn.ayugram.nexogram.NexogramQrGiftQuery;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DocumentObject;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLMethod;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Stars.StarsController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/** Browsing or applying a decoration never opens a purchase flow. */
final class QrGiftCatalogSheet {
    private final int account;
    private final ConnectionsManager connections;
    private final Utilities.Callback<TL_stars.StarGift> choose;
    private final BottomSheet sheet;
    private final EditTextBoldCursor search;
    private final TextView title, hint, status, modelBar;
    private final HorizontalScrollView strip;
    private final QrGiftModelLoader modelLoader;
    private final ArrayList<TL_stars.StarGift> owned;
    private final ArrayList<TL_stars.StarGift> modelTiles = new ArrayList<>();
    private final HashMap<Long, QrGiftModels.Results> modelCache = new HashMap<>();
    private TL_stars.StarGift collection;
    private QrGiftModels.Results models;
    private android.os.Parcelable listPosition;
    private boolean changingSearch, loadingModels, modelsFailed, throttled, modelsThrottled;
    private boolean restartOnReturn, marketSkipped, singleCollections;
    private final NexogramChoiceChip all, collectibles;
    private final RecyclerView grid;
    private final int primary, secondary, accent;
    private final ArrayList<TL_stars.StarGift> catalog = new ArrayList<>();
    private final ArrayList<TL_stars.StarGift> items = new ArrayList<>();
    private final HashSet<String> shown = new HashSet<>();
    private final Runnable request = this::loadPage;
    private NexogramQrGiftQuery query = new NexogramQrGiftQuery("");
    private NexogramQrGiftPages pages;
    private int generation, catalogRequest, searchRequest;
    private boolean uniqueOnly, closed, catalogFailed, pageFailed, waiting;

    QrGiftCatalogSheet(BaseFragment parent, int currentAccount, ArrayList<TL_stars.StarGift> ownedGifts,
                       Utilities.Callback<TL_stars.StarGift> onChosen) {
        owned = ownedGifts;
        account = currentAccount;
        connections = ConnectionsManager.getInstance(account);
        modelLoader = new QrGiftModelLoader(connections);
        choose = onChosen;
        Context context = parent.getParentActivity();
        Theme.ResourcesProvider provider = parent.getResourceProvider();
        primary = Theme.getColor(Theme.key_dialogTextBlack, provider);
        int surface = Theme.getColor(Theme.key_dialogBackground, provider);
        secondary = NexogramDesign.readable(Theme.getColor(Theme.key_dialogTextGray3, provider), surface, 4.5);
        accent = NexogramPalette.chips(Theme.getColor(Theme.key_dialogTextBlue2, provider), surface);
        title = label(context, 20, primary);
        hint = label(context, 14, secondary);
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
        strip = new HorizontalScrollView(context);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setFillViewport(true);
        LinearLayout tabs = new LinearLayout(context);
        tabs.setGravity(Gravity.CENTER_HORIZONTAL);
        all = new NexogramChoiceChip(context, getString(R.string.NexogramQrGiftsAll), R.drawable.menu_gift, false);
        collectibles = new NexogramChoiceChip(context, getString(R.string.NexogramQrGiftsUnique), 0, false);
        collectibles.setCompoundDrawablePadding(dp(6));
        collectibles.setCompoundDrawablesRelative(QrStarDrawable.create(context, 20), null, null, null);
        all.colors(accent, surface, primary);
        collectibles.colors(accent, surface, primary);
        all.setOnClickListener(v -> changeTab(false));
        collectibles.setOnClickListener(v -> changeTab(true));
        tabs.addView(all, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 3, 0));
        tabs.addView(collectibles, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 1f, 3, 0, 0, 0));
        strip.addView(tabs, LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT);
        root.addView(strip, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 5));
        modelBar = label(context, 16, primary);
        modelBar.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        modelBar.setTypeface(AndroidUtilities.bold());
        modelBar.setSingleLine();
        modelBar.setEllipsize(TextUtils.TruncateAt.END);
        modelBar.setMinHeight(dp(48));
        modelBar.setPaddingRelative(dp(8), 0, dp(12), 0);
        android.graphics.drawable.Drawable back = context.getResources().getDrawable(R.drawable.ic_ab_back, context.getTheme()).mutate();
        back.setAutoMirrored(true);
        back.setTint(accent);
        back.setBounds(0, 0, dp(22), dp(22));
        modelBar.setCompoundDrawablesRelative(back, null, null, null);
        modelBar.setCompoundDrawablePadding(dp(10));
        modelBar.setBackground(Theme.createRadSelectorDrawable(Theme.multAlpha(accent, .14f), 18, 18));
        modelBar.setOnClickListener(v -> leaveModels());
        modelBar.setVisibility(View.GONE);
        root.addView(modelBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 3));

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
        sheet = new BottomSheet(context, true, provider) {
            @Override public void onBackPressed() {
                if (collection != null) leaveModels();
                else super.onBackPressed();
            }
        };
        sheet.setCustomView(root);
        sheet.setOnDismissListener(this::dispose);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                if (changingSearch) return;
                if (collection != null) filterModels();
                else restart(true);
            }
        });
        search.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            AndroidUtilities.hideKeyboard(search);
            if (collection != null) filterModels();
            else restart(false);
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
        catalogRequest = connections.sendRequest(new TLMethod_payments_getStarGifts(), (response, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (closed) return;
                    catalogRequest = 0;
                    if (response instanceof TLGen_payments_StarGifts_starGifts && !((TLGen_payments_StarGifts_starGifts) response).gifts.isEmpty()) {
                        catalog.clear();
                        catalog.addAll(((TLGen_payments_StarGifts_starGifts) response).gifts);
                    }
                    catalogFailed = catalog.isEmpty();
                    if (collection != null) {
                        restartOnReturn = true;
                    } else if (query.slug == null) {
                        restart(false);
                    } else if (!uniqueOnly) {
                        // A numbered title may match an ordinary gift. Do not interrupt an exact slug lookup.
                        int start = items.size();
                        for (TL_stars.StarGift gift : catalog) {
                            if (query.matches(gift.title, gift.slug)) append(gift);
                        }
                        notifyAdded(start);
                    }
                }));
        restart(false);
    }

    private void restart(boolean debounce) {
        if (closed || collection != null) return;
        cancelSearch();
        query = new NexogramQrGiftQuery(search.getText().toString());
        pageFailed = throttled = marketSkipped = showingCollections = false;
        items.clear();
        shown.clear();
        hint.setText(getString(uniqueOnly ? R.string.NexogramQrGiftListings : R.string.NexogramQrCatalogHint));
        all.checked(!uniqueOnly, all.isLaidOut());
        collectibles.checked(uniqueOnly, collectibles.isLaidOut());

        ArrayList<Long> ids = new ArrayList<>();
        boolean browse = uniqueOnly || !query.text.isEmpty();
        if (!query.invalidLink) {
            for (TL_stars.StarGift gift : catalog) {
                if (!query.matches(gift.title, gift.slug)) continue;
                if (!uniqueOnly) append(gift);
                if (browse && query.slug == null && gift.availability_resale > 0) ids.add(gift.id);
            }
            if (browse) {
                for (TL_stars.StarGift gift : owned) {
                    if (query.matches(gift.title, gift.slug)) append(gift);
                }
            }
        }
        int limit = singleCollections ? 1 :
                MessagesController.getInstance(account).config.stargiftsMergedResaleCollectionsLimit.get();
        pages = new NexogramQrGiftPages(ids, limit);
        // Never send an empty id vector. An exact NFT link does not depend on the catalog.
        waiting = query.slug != null || pages.hasMore();
        if (!waiting) appendAvailableModels();
        grid.getAdapter().notifyDataSetChanged();
        grid.scrollToPosition(0);
        render();
        if (waiting) AndroidUtilities.runOnUIThread(request, debounce ? 320 : 0);
    }

    private void loadPage() {
        if (closed || collection != null || searchRequest != 0 || throttled) return;
        final TLMethod<?> req;
        if (query.slug != null) {
            TLMethod_payments_getUniqueStarGift exact = new TLMethod_payments_getUniqueStarGift();
            exact.slug = query.slug;
            req = exact;
        } else {
            if (!pages.hasMore()) return;
            req = QrGiftModels.marketRequest(pages);
        }
        int expected = generation;
        waiting = true;
        pageFailed = marketSkipped = false;
        render();
        searchRequest = connections.sendRequest(req, (result, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (closed || expected != generation || collection != null) return;
            searchRequest = 0;
            waiting = false;
            int start = items.size();
            if (result instanceof TLGen_payments_UniqueStarGift) {
                append(((TLGen_payments_UniqueStarGift) result).gift);
            } else if (result instanceof TL_stars.resaleStarGifts) {
                TL_stars.resaleStarGifts page = (TL_stars.resaleStarGifts) result;
                for (TL_stars.StarGift gift : page.gifts) append(gift);
                pages.advance(page.next_offset);
                marketSkipped = items.size() == start;
            } else if (QrGiftModelLoader.throttled(error)) {
                throttled = true;
            } else if (req instanceof TLMethod_payments_getResaleStarGiftsMerged && pages.useSingleCollections()) {
                // Older servers can reject grouped requests. Retry once with a single collection.
                singleCollections = true;
                loadPage();
                return;
            } else if (error != null && error.code == 400) {
                if (query.slug == null) {
                    // A removed collection must not block all later ones.
                    pages.advance(null);
                    marketSkipped = true;
                }
            } else {
                pageFailed = true;
            }
            notifyAdded(start);
        }));
    }

    private void notifyAdded(int start) {
        if (!waiting) appendAvailableModels();
        if (items.size() > start) grid.getAdapter().notifyItemRangeInserted(start, items.size() - start);
        render();
    }

    private void append(TL_stars.StarGift gift) {
        if (gift == null || gift.getDocument() == null || gift.burned || !shown.add(QrGiftModels.key(gift))) return;
        items.add(gift);
    }

    private void showModels(TL_stars.StarGift gift) {
        if (closed || collection != null) return;
        AndroidUtilities.hideKeyboard(search);
        listPosition = grid.getLayoutManager().onSaveInstanceState();
        restartOnReturn = waiting;
        cancelSearch();
        collection = gift;
        title.setText(getString(R.string.NexogramQrGiftModels));
        hint.setText(getString(R.string.NexogramQrGiftModelHint));
        CharSequence label = giftLabel(gift);
        modelBar.setText(label);
        modelBar.setContentDescription(getString(R.string.NexogramQrGiftCollections) + ", " + label);
        strip.setVisibility(View.GONE);
        modelBar.setVisibility(View.VISIBLE);
        search.setHint(getString(R.string.NexogramQrGiftModelSearch));
        setSearch("");
        loadModels();
    }

    private void setSearch(String value) {
        changingSearch = true;
        search.setText(value);
        search.setSelection(value.length());
        changingSearch = false;
    }

    private void loadModels() {
        TL_stars.StarGift gift = collection;
        if (gift == null || closed) return;
        models = modelCache.get(gift.id);
        loadingModels = models == null;
        modelsFailed = modelsThrottled = false;
        filterModels();
        if (!loadingModels) return;
        modelLoader.load(gift.id, 0, (result, failed, limited) -> {
            if (closed || collection != gift) return;
            loadingModels = false;
            modelsFailed = failed;
            modelsThrottled = limited;
            models = result;
            if (!failed && !result.isEmpty()) modelCache.put(gift.id, result);
            filterModels();
        });
    }

    private void filterModels() {
        if (closed || collection == null) return;
        NexogramQrGiftQuery filter = new NexogramQrGiftQuery(search.getText().toString());
        modelTiles.clear();
        if (filter.text.isEmpty() || filter.matches(getString(R.string.NexogramQrGiftOriginal), null)) {
            modelTiles.add(collection);
        }
        if (models != null) {
            for (QrGiftModels.Variant variant : models.list()) {
                if (filter.matches(variant.title, null)) modelTiles.add(variant);
            }
        }
        grid.getAdapter().notifyDataSetChanged();
        grid.scrollToPosition(0);
        render();
    }

    private void leaveModels() {
        if (collection == null || closed) return;
        AndroidUtilities.hideKeyboard(search);
        modelLoader.cancel();
        collection = null;
        models = null;
        modelTiles.clear();
        title.setText(getString(R.string.NexogramQrCatalog));
        hint.setText(getString(uniqueOnly ? R.string.NexogramQrGiftListings : R.string.NexogramQrCatalogHint));
        strip.setVisibility(View.VISIBLE);
        modelBar.setVisibility(View.GONE);
        search.setHint(getString(R.string.NexogramQrGiftSearch));
        setSearch(query.text);
        if (restartOnReturn) restart(false);
        else {
            grid.getAdapter().notifyDataSetChanged();
            render();
        }
        if (listPosition != null) grid.getLayoutManager().onRestoreInstanceState(listPosition);
        listPosition = null;
    }
    /** A collection can have valid gift models even without a single active resale listing. */
    private boolean showingCollections;

    private void appendAvailableModels() {
        if (!uniqueOnly || !items.isEmpty() || query.slug != null || query.invalidLink
                || pages.hasMore() && !pageFailed && !throttled) return;
        for (TL_stars.StarGift gift : catalog) {
            if (QrGiftModels.hasModels(gift) && query.matches(gift.title, gift.slug)) append(gift);
        }
        showingCollections = !items.isEmpty();
    }

    private void render() {
        status.setOnClickListener(null);
        status.setClickable(false);
        status.setTextColor(secondary);
        status.setBackground(null);
        if (collection != null) {
            if (loadingModels) status.setText(getString(R.string.Loading));
            else if (modelsThrottled) status.setText(getString(R.string.NexogramQrGiftLimited));
            else if (modelsFailed) action(R.string.NexogramQrGiftModelsRetry, this::loadModels);
            else if (modelTiles.isEmpty()) status.setText(getString(R.string.NexogramQrGiftModelMissing));
            else if (models == null || models.isEmpty()) status.setText(getString(R.string.NexogramQrGiftModelOnlyBase));
            else if (models.partial) status.setText(getString(R.string.NexogramQrGiftSamples));
            else status.setText(getString(R.string.NexogramQrGiftPick));
        } else if (query.invalidLink) {
            status.setText(getString(R.string.NexogramQrGiftMissing));
        } else if (waiting || catalogRequest != 0 && items.isEmpty() && query.slug == null) {
            status.setText(getString(R.string.Loading));
        } else if (throttled) {
            status.setText(getString(R.string.NexogramQrGiftLimited));
        } else if (pageFailed) {
            action(R.string.NexogramQrGiftRetry, this::loadPage);
        } else if (catalogFailed && query.slug == null) {
            action(R.string.NexogramQrGiftRetry, this::loadCatalog);
        } else if (pages.hasMore()) {
            action(marketSkipped ? R.string.NexogramQrGiftSkip : R.string.ShowMore, this::loadPage);
        } else if (showingCollections) {
            status.setText(getString(R.string.NexogramQrGiftBrowse));
        } else if (items.isEmpty() && uniqueOnly && query.text.isEmpty()) {
            status.setText(getString(R.string.NexogramQrGiftOptions));
        } else if (items.isEmpty()) {
            status.setText(getString(R.string.NexogramQrGiftMissing));
        } else {
            status.setText(getString(R.string.NexogramQrGiftPick));
        }
    }

    private void action(int label, Runnable run) {
        status.setText(getString(label));
        status.setTextColor(accent);
        status.setBackground(Theme.createRadSelectorDrawable(Theme.multAlpha(accent, .14f), 18, 18));
        status.setOnClickListener(v -> run.run());
    }

    private CharSequence giftLabel(TL_stars.StarGift gift) {
        if (!TextUtils.isEmpty(gift.title)) {
            return gift.num > 0 ? gift.title + " #" + gift.num : gift.title;
        }
        if (!TextUtils.isEmpty(gift.slug)) return gift.slug;
        if (gift instanceof QrGiftModels.Variant) return "#" + gift.getDocument().id;
        if (gift.stars > 0) return QrStarDrawable.amount(search.getContext(), gift.stars);
        return getString(R.string.NexogramQrGiftOriginal);
    }

    private CharSequence subtitle(TL_stars.StarGift gift) {
        if (collection != null) return null;
        if (QrGiftModels.hasModels(gift)) return getString(R.string.NexogramQrGiftChooseModel);
        if (gift instanceof TL_stars.TL_starGiftUnique) {
            for (TLGen_StarGiftAttribute attr : gift.attributes) {
                if (attr instanceof TLGen_StarGiftAttribute_starGiftAttributeModel) return attr.name;
            }
        }
        return null;
    }

    private void cancelSearch() {
        generation++;
        AndroidUtilities.cancelRunOnUIThread(request);
        if (searchRequest != 0) connections.cancelRequest(searchRequest, true);
        searchRequest = 0;
    }

    private void dispose() {
        closed = true;
        modelLoader.cancel();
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
            tile.bind((collection == null ? items : modelTiles).get(position));
        }

        @Override public int getItemCount() {
            return collection == null ? items.size() : modelTiles.size();
        }
    }

    private final class Tile extends RecyclerView.ViewHolder {
        private final BackupImageView image;
        private final TextView name, caption;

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
            caption = label(tile.getContext(), 13, secondary);
            caption.setSingleLine();
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tile.addView(caption, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        }

        void bind(TL_stars.StarGift gift) {
            TLRPC.Document document = gift.getDocument();
            image.getImageReceiver().setImage(ImageLocation.getForDocument(document), "84_84_firstframe",
                    DocumentObject.getSvgThumb(document, Theme.key_dialogTextBlack, 0.18f), "tgs", gift, 1);
            CharSequence label = gift == collection ? getString(R.string.NexogramQrGiftOriginal) : giftLabel(gift);
            CharSequence detail = subtitle(gift);
            boolean hasDetail = !TextUtils.isEmpty(detail);
            name.setMinLines(hasDetail ? 1 : 2);
            name.setMaxLines(hasDetail ? 1 : 2);
            name.setText(label);
            caption.setVisibility(hasDetail ? View.VISIBLE : View.GONE);
            caption.setText(detail);
            caption.setTextColor(QrGiftModels.hasModels(gift) ? accent : secondary);
            itemView.setContentDescription(hasDetail ? label + ", " + detail : label);
            itemView.setOnClickListener(v -> {
                if (closed) return;
                if (collection == null && QrGiftModels.hasModels(gift)) {
                    showModels(gift);
                } else {
                    choose.run(gift);
                    sheet.dismiss();
                }
            });
        }
    }
}
