package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Message;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;

/** Long-press preview. The header, clipboard, system browser and chooser follow the same page. */
public final class NexogramLinkPreview extends BottomSheet {
    private final WebView web;
    private final NexogramPreviewNavigation navigation;
    private final NexogramM3Ui.WavyProgressView progress;
    private final TextView domain, title, warning;
    private final ImageView back;
    private boolean released;
    private long legacyGesture;

    public static void show(Context ctx, String rawUrl, Theme.ResourcesProvider provider) {
        if (ctx == null || !NexogramUrlCleaner.isSafePreviewUrl(rawUrl)) return;
        String url = clean(rawUrl.trim());
        NexogramLinkPreview preview = null;
        try {
            preview = new NexogramLinkPreview(ctx, url, provider);
            preview.show();
            preview.web.loadUrl(url);
        } catch (RuntimeException error) {
            // Some Android installations have no usable WebView provider.
            FileLog.e(error);
            if (preview != null) {
                preview.releaseWeb();
                preview.dismiss();
            }
            Browser.openInExternalBrowser(ctx, url, false);
        }
    }

    private static String clean(String url) {
        return NexogramConfig.isNoReferralEnabled() ? NexogramUrlCleaner.clean(url) : url;
    }

    private NexogramLinkPreview(Context ctx, String url, Theme.ResourcesProvider provider) {
        super(ctx, false, provider);
        final boolean dark = Theme.isCurrentThemeDark();
        int bg = Theme.getColor(Theme.key_dialogBackground, provider);
        int primary = Theme.getColor(Theme.key_dialogTextBlack, provider);
        int secondary = Theme.getColor(Theme.key_dialogTextGray3, provider);
        int accent = NexogramConfig.getDesign().color(NexogramDesign.Slot.ACCENT,
                Theme.getColor(Theme.key_featuredStickers_addButton, provider));
        setBackgroundColor(bg);
        fixNavigationBar(bg);
        setCanDismissWithSwipe(false);
        setAllowNestedScroll(false);
        navigation = new NexogramPreviewNavigation(url);

        // Telegram can use a dark palette while the Android activity is still in light mode.
        Context themed = new ContextThemeWrapper(ctx, dark
                ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        web = new WebView(themed);
        web.setBackgroundColor(bg);
        configure(web.getSettings(), dark);

        LinearLayout root = new LinearLayout(ctx) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int available = MeasureSpec.getSize(heightSpec);
                if (MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED) {
                    available = getResources().getDisplayMetrics().heightPixels;
                }
                int height = Math.round(available * (available < dp(500) ? 0.94f : 0.78f));
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = new LinearLayout(ctx);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(6), dp(6), dp(6), dp(4));
        back = icon(ctx, R.drawable.ic_ab_back, R.string.Back, accent, this::onBackPressed);
        header.addView(back, dp(48), dp(48));
        LinearLayout labels = new LinearLayout(ctx);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(4), 0, dp(4), 0);
        domain = label(ctx, primary, 16);
        domain.setTypeface(AndroidUtilities.bold());
        labels.addView(domain);
        title = label(ctx, secondary, 13);
        title.setText(url);
        labels.addView(title);
        header.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(icon(ctx, R.drawable.msg_close, R.string.Close, secondary, this::dismiss), dp(48), dp(48));
        root.addView(header, -1, -2);

        progress = new NexogramM3Ui.WavyProgressView(ctx, accent, ColorUtils.setAlphaComponent(secondary, 48));
        progress.setIndeterminate(false);
        root.addView(progress, -1, dp(8));
        warning = new TextView(ctx);
        warning.setTextColor(primary);
        warning.setTextSize(14);
        warning.setPadding(dp(16), dp(10), dp(16), dp(10));
        warning.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        warning.setBackgroundColor(ColorUtils.setAlphaComponent(accent, dark ? 42 : 22));
        warning.setVisibility(View.GONE);
        root.addView(warning, -1, -2);
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout actions = new LinearLayout(ctx);
        actions.setGravity(Gravity.CENTER);
        actions.setPadding(dp(6), dp(4), dp(6), dp(6));
        action(actions, R.drawable.msg_copy, R.string.Copy, R.string.CopyLink, primary, () -> {
            AndroidUtilities.addToClipboard(navigation.current());
            if (Build.VERSION.SDK_INT < 33) toast(R.string.LinkCopied);
        });
        action(actions, R.drawable.msg_shareout, R.string.LinkActionShare, R.string.ShareLink, primary, () -> {
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, navigation.current());
            try {
                ctx.startActivity(Intent.createChooser(send, getString(R.string.ShareLink)));
            } catch (ActivityNotFoundException | SecurityException error) {
                toast(R.string.ErrorOccurred);
            }
        });
        action(actions, R.drawable.msg_openin, R.string.Open, R.string.OpenInSystemBrowser2, accent, () -> {
            if (Browser.openInExternalBrowser(ctx, navigation.current(), false)) dismiss();
            else toast(R.string.ErrorOccurred);
        });
        root.addView(actions, -1, -2);
        installClients();
        updateHeader();
        setCustomView(root);
        setOnDismissListener(dialog -> releaseWeb());
    }

    @SuppressLint("SetJavaScriptEnabled")
    @SuppressWarnings("deprecation")
    private static void configure(WebSettings settings, boolean dark) {
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        if (Build.VERSION.SDK_INT >= 33) {
            settings.setAlgorithmicDarkeningAllowed(dark);
        } else if (Build.VERSION.SDK_INT >= 29) {
            settings.setForceDark(dark ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void installClients() {
        if (Build.VERSION.SDK_INT < 24) {
            web.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_UP) legacyGesture = SystemClock.uptimeMillis();
                return false;
            });
        }
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int value) {
                if (released) return;
                boolean loading = value < 100 && warning.getVisibility() != View.VISIBLE;
                progress.setVisibility(loading ? View.VISIBLE : View.INVISIBLE);
                progress.setActive(loading);
                progress.setProgress(Math.max(0.06f, value / 100f));
            }

            @Override public void onReceivedTitle(WebView view, String text) {
                if (!released && !TextUtils.isEmpty(text)) title.setText(text.trim());
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (!request.isForMainFrame()) return !NexogramUrlCleaner.isSafePreviewUrl(url);
                return intercept(url, request.hasGesture(), Build.VERSION.SDK_INT >= 24 && request.isRedirect());
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                boolean tap = legacyGesture > 0 && SystemClock.uptimeMillis() - legacyGesture < 900;
                legacyGesture = 0;
                return intercept(url, tap, false);
            }

            @Override public void onPageStarted(WebView view, String url, Bitmap icon) {
                if (released) return;
                if (!navigation.started(url)) {
                    stop(NexogramUrlCleaner.isSafePreviewUrl(url)
                            ? R.string.NexogramLinkRedirectLimit : R.string.NexogramLinkBlocked);
                    return;
                }
                title.setText(url);
                warning.setVisibility(View.GONE);
                updateHeader();
            }

            @Override public void doUpdateVisitedHistory(WebView view, String url, boolean reload) {
                if (released) return;
                navigation.visited(clean(url));
                updateHeader();
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (!released) updateHeader();
            }

            @Override public void onTooManyRedirects(WebView view, Message cancel, Message proceed) {
                cancel.sendToTarget();
                stop(R.string.NexogramLinkRedirectLimit);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    if (error.getErrorCode() == ERROR_REDIRECT_LOOP) {
                        stop(R.string.NexogramLinkRedirectLimit);
                    } else {
                        stop(R.string.ErrorOccurred);
                    }
                }
            }

            @Override public void onReceivedError(WebView view, int code, String description, String failingUrl) {
                if (code == ERROR_REDIRECT_LOOP) stop(R.string.NexogramLinkRedirectLimit);
                else stop(R.string.ErrorOccurred);
            }

            @Override public void onReceivedSslError(WebView view, android.webkit.SslErrorHandler handler, android.net.http.SslError error) {
                handler.cancel();
                stop(R.string.ErrorOccurred);
            }
        });
    }

    private boolean intercept(String url, boolean gesture, boolean redirect) {
        if (released || !NexogramUrlCleaner.isSafePreviewUrl(url)) return true;
        if (!navigation.request(gesture, redirect)) {
            stop(R.string.NexogramLinkRedirectLimit);
            return true;
        }
        String cleaned = clean(url);
        if (cleaned.equals(url)) return false;
        web.loadUrl(cleaned);
        return true;
    }

    private void stop(int reason) {
        if (released || !navigation.stopOnce()) return;
        web.stopLoading();
        progress.setActive(false);
        progress.setVisibility(View.INVISIBLE);
        warning.setText(getString(reason));
        warning.setVisibility(View.VISIBLE);
        updateHeader();
    }

    private void updateHeader() {
        domain.setText(NexogramUrlCleaner.extractHost(navigation.current()));
        boolean enabled = canNavigateBackInSheet();
        back.setEnabled(enabled);
        back.setAlpha(enabled ? 1f : 0.32f);
    }

    private boolean canNavigateBackInSheet() {
        return !released && web != null && web.canGoBack();
    }

    @Override public void onBackPressed() {
        if (canNavigateBackInSheet()) {
            web.stopLoading();
            navigation.userNavigation();
            warning.setVisibility(View.GONE);
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private void releaseWeb() {
        if (released) return;
        released = true;
        progress.setActive(false);
        web.stopLoading();
        web.setWebChromeClient(null);
        web.setWebViewClient(null);
        if (web.getParent() instanceof ViewGroup parent) parent.removeView(web);
        web.destroy();
    }

    private void toast(int text) {
        Toast.makeText(getContext(), getString(text), Toast.LENGTH_SHORT).show();
    }

    private static TextView label(Context context, int color, float size) {
        TextView view = new TextView(context);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setSingleLine();
        view.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        return view;
    }

    private static ImageView icon(Context ctx, int drawable, int description, int color, Runnable listener) {
        ImageView view = new ImageView(ctx);
        view.setContentDescription(getString(description));
        view.setImageResource(drawable);
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setColorFilter(color);
        view.setBackground(Theme.createSelectorDrawable(ColorUtils.setAlphaComponent(color, 28), 1));
        view.setOnClickListener(v -> listener.run());
        return view;
    }

    private static void action(LinearLayout row, int icon, int text, int description, int color, Runnable listener) {
        TextView button = label(row.getContext(), color, 13);
        button.setGravity(Gravity.CENTER);
        button.setText(getString(text));
        button.setContentDescription(getString(description));
        Drawable image = row.getContext().getDrawable(icon).mutate();
        image.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        image.setBounds(0, 0, dp(22), dp(22));
        button.setCompoundDrawables(null, image, null, null);
        button.setCompoundDrawablePadding(dp(3));
        button.setBackground(Theme.createSelectorDrawable(ColorUtils.setAlphaComponent(color, 28), 2));
        button.setOnClickListener(v -> listener.run());
        button.setMinHeight(dp(54));
        row.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
    }
}
