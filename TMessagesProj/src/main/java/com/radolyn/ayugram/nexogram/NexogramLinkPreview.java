package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;

/**
 * In-app sandboxed Link Preview popup sheet (#1435): opens on long-press of any HTTP(S) URL
 * without leaving Telegram, with Material Expressive wavy loading bar, domain header,
 * Copy / Open in browser / Close controls, and automatic No-Referral URL cleaning.
 */
public final class NexogramLinkPreview {

    private NexogramLinkPreview() {}

    @SuppressLint("SetJavaScriptEnabled")
    public static void show(Context ctx, String rawUrl, Theme.ResourcesProvider provider) {
        if (ctx == null || rawUrl == null) return;
        final String url = NexogramConfig.isNoReferralEnabled() ? NexogramUrlCleaner.clean(rawUrl) : rawUrl;
        if (!NexogramUrlCleaner.isSafePreviewUrl(url)) {
            Browser.openUrl(ctx, url);
            return;
        }

        final boolean dark = Theme.isCurrentThemeDark();
        final int bg = Theme.getColor(Theme.key_dialogBackground, provider);
        final int textPri = Theme.getColor(Theme.key_dialogTextBlack, provider);
        final int textSec = Theme.getColor(Theme.key_dialogTextGray3, provider);
        final int accent = NexogramConfig.getDesign().color(NexogramDesign.Slot.ACCENT,
                Theme.getColor(Theme.key_featuredStickers_addButton, provider));

        final BottomSheet sheet = new BottomSheet(ctx, false, provider);
        sheet.setApplyBottomPadding(false);
        sheet.setBackgroundColor(bg);
        sheet.fixNavigationBar(bg);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);

        // Header bar with domain chip + action icons
        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14), dp(10), dp(10), dp(8));

        FrameLayout iconBadge = NexogramExpressive.shapeBadge(
                ctx, NexogramConfig.getExpressiveShape(), 34,
                ColorUtils.setAlphaComponent(accent, dark ? 44 : 28),
                R.drawable.msg_link2, accent);
        header.addView(iconBadge, new LinearLayout.LayoutParams(dp(34), dp(34)));

        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPaddingRelative(dp(10), 0, dp(6), 0);

        final TextView domainTv = new TextView(ctx);
        domainTv.setText(NexogramUrlCleaner.extractHost(url));
        domainTv.setTextSize(14.5f);
        domainTv.setTypeface(AndroidUtilities.bold());
        domainTv.setTextColor(textPri);
        domainTv.setSingleLine();
        titleCol.addView(domainTv);

        final TextView pageTitleTv = new TextView(ctx);
        pageTitleTv.setText(url);
        pageTitleTv.setTextSize(11.5f);
        pageTitleTv.setTextColor(textSec);
        pageTitleTv.setSingleLine();
        pageTitleTv.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        titleCol.addView(pageTitleTv);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        header.addView(actionIcon(ctx, R.drawable.msg_copy, textPri, () -> {
            AndroidUtilities.addToClipboard(url);
            Toast.makeText(ctx, "Ссылка скопирована", Toast.LENGTH_SHORT).show();
        }));
        header.addView(actionIcon(ctx, R.drawable.msg_openin, accent, () -> {
            sheet.dismiss();
            Browser.openUrl(ctx, url);
        }));
        header.addView(actionIcon(ctx, R.drawable.msg_close, textSec, sheet::dismiss));
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        // Material Expressive wavy progress indicator while page loads
        final NexogramM3Ui.WavyProgressView progress = new NexogramM3Ui.WavyProgressView(
                ctx, accent, ColorUtils.setAlphaComponent(textSec, 50));
        progress.setIndeterminate(false);
        progress.setProgress(0.08f);
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(10)));

        // Sandboxed WebView
        final WebView webView = new WebView(ctx);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        ws.setSupportZoom(true);
        ws.setBuiltInZoomControls(true);
        ws.setDisplayZoomControls(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress >= 100) {
                    progress.setProgress(1f);
                    progress.setActive(false);
                    progress.setVisibility(View.GONE);
                } else {
                    progress.setVisibility(View.VISIBLE);
                    progress.setActive(true);
                    progress.setProgress(Math.max(0.08f, newProgress / 100f));
                }
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (title != null && !title.trim().isEmpty()) {
                    pageTitleTv.setText(title.trim());
                }
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String target = request.getUrl() != null ? request.getUrl().toString() : "";
                if (!NexogramUrlCleaner.isSafePreviewUrl(target)) {
                    return true;
                }
                if (NexogramConfig.isNoReferralEnabled()) {
                    String cleaned = NexogramUrlCleaner.clean(target);
                    if (!cleaned.equals(target)) {
                        view.loadUrl(cleaned);
                        return true;
                    }
                }
                return false;
            }
        });

        int height = Math.round(ctx.getResources().getDisplayMetrics().heightPixels * 0.68f);
        FrameLayout webWrap = new FrameLayout(ctx);
        webWrap.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        root.addView(webWrap, new LinearLayout.LayoutParams(-1, Math.max(dp(320), height)));

        sheet.setCustomView(root);
        sheet.setOnDismissListener(d -> {
            try {
                webView.stopLoading();
                webView.loadUrl("about:blank");
                webView.destroy();
            } catch (Throwable ignored) {}
        });
        sheet.show();
        webView.loadUrl(url);
    }

    private static ImageView actionIcon(Context ctx, int iconRes, int tint, Runnable onClick) {
        ImageView iv = new ImageView(ctx);
        iv.setImageResource(iconRes);
        iv.setColorFilter(tint);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(ColorUtils.setAlphaComponent(tint, 18));
        iv.setBackground(bg);
        iv.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
        lp.setMarginStart(dp(6));
        iv.setLayoutParams(lp);
        return iv;
    }
}
