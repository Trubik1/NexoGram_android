package com.radolyn.ayugram.nexogram;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Full-screen swipeable "Итоги чата" (Year-in-Review / Yandex Music Wrapped style)
 * story viewer with top progress segments, left/right tap & swipe navigation,
 * cohesive rich-dark slide palettes, interactive weekday/month bars, and PNG/text share.
 */
public final class NexogramChatWrappedDialog {

    private static final int[][] SLIDE_GRADIENTS = new int[][]{
            {0xFF0D0D11, 0xFF0D0D11}, // Intro (Yandex Black + Yellow)
            {0xFF101114, 0xFF101114}, // Balance (Editorial Split)
            {0xFF23133A, 0xFF160B26}, // Replies (Deep Violet + Acid Lime)
            {0xFF1442FF, 0xFF0D2ECC}, // Streak (Cobalt Blue)
            {0xFF081818, 0xFF051010}, // Hours (Deep Mint Equalizer)
            {0xFF16120F, 0xFF0E0B09}, // Weekdays (Warm Charcoal + Orange)
            {0xFF211C14, 0xFF120F0A}, // Months (Warm Espresso + Gold)
            {0xFFD2FF33, 0xFFC5F228}, // Top words/emojis (Light Acid Lime)
            {0xFFF4F1EA, 0xFFEBE6DC}, // Outro (Archival Warm Paper)
            {0xFFE85D04, 0xFFC9184A}  // Style & rhythm (Sunset Poster)
    };

    private static final int[] SLIDE_ACCENTS = new int[]{
            0xFFFFCC00,
            0xFFFF5A36,
            0xFFD2FF33,
            0xFFFFFFFF,
            0xFF2BFFB5,
            0xFFFF8C42,
            0xFFFFCC00,
            0xFF0D0D11,
            0xFF111215,
            0xFFFFFFFF
    };

    private NexogramChatWrappedDialog() {
    }

    public static void show(
            Context ctx,
            NexogramChatAiHelper.ChatReport report,
            String shareText,
            Runnable onAppend,
            Runnable onNewAnalysis
    ) {
        if (ctx == null || report == null) return;
        final String peer = TextUtils.isEmpty(report.title) ? "Чат" : report.title;
        final boolean hasReplies = report.myReplySamples > 0 || report.otherReplySamples > 0;
        boolean anyMedia = false;
        for (int i = 0; i < 8; i++) {
            if (report.myMedia[i] + report.otherMedia[i] > 0) {
                anyMedia = true;
                break;
            }
        }
        final boolean hasMonthly = report.monthlyTrend != null && report.monthlyTrend.size() >= 2;
        final boolean hasMyPhrases = report.myTopPhrases != null && !report.myTopPhrases.isEmpty();
        final boolean hasOtherPhrases = report.otherTopPhrases != null && !report.otherTopPhrases.isEmpty();
        final boolean hasStyle = (report.myStarts + report.otherStarts > 0)
                || (report.myMaxMono + report.otherMaxMono > 0)
                || (report.myQuestions + report.otherQuestions > 0);
        final boolean hasWords = (report.topWords != null && !report.topWords.isEmpty())
                || (report.topEmojis != null && !report.topEmojis.isEmpty());
        final boolean hasLongest = report.longestLen > 0 && !TextUtils.isEmpty(report.longestText);

        final List<NexogramWrappedSlideBuilder.SlideMeta> slides = NexogramWrappedSlideBuilder.buildOrder(
                hasReplies, hasStyle, anyMedia, hasMonthly, hasMyPhrases, hasOtherPhrases, hasWords, hasLongest
        );
        final int totalSlides = slides.size();
        final int[] curIdx = new int[]{0};

        Dialog dialog = new Dialog(ctx, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout root = new FrameLayout(ctx) {
            private final Paint gradPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private float downX = 0f;
            private float downY = 0f;
            private long downTime = 0L;

            @Override
            protected void onDraw(Canvas canvas) {
                int w = getWidth();
                int h = getHeight();
                if (w > 0 && h > 0) {
                    int kind = slides.get(NexogramWrappedSlideBuilder.clampIndex(curIdx[0], totalSlides)).kind;
                    int[] colors = SLIDE_GRADIENTS[kind % SLIDE_GRADIENTS.length];
                    gradPaint.setShader(new LinearGradient(0, 0, w * 0.4f, h, colors[0], colors[1], Shader.TileMode.CLAMP));
                    canvas.drawRect(0, 0, w, h, gradPaint);
                    gradPaint.setShader(null);
                }
                super.onDraw(canvas);
            }

            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = ev.getX();
                    downY = ev.getY();
                    downTime = System.currentTimeMillis();
                } else if (ev.getAction() == MotionEvent.ACTION_UP) {
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (Math.abs(dx) > AndroidUtilities.dp(56) && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                        return true;
                    }
                }
                return super.onInterceptTouchEvent(ev);
            }

            @Override
            public boolean onTouchEvent(MotionEvent ev) {
                if (ev.getAction() == MotionEvent.ACTION_UP) {
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (Math.abs(dx) > AndroidUtilities.dp(56) && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                        Runnable go = (Runnable) getTag(dx < 0 ? 0x7F010002 : 0x7F010001);
                        if (go != null) go.run();
                        return true;
                    }
                    long dt = System.currentTimeMillis() - downTime;
                    if (dt < 260 && Math.abs(dx) < AndroidUtilities.dp(18) && Math.abs(dy) < AndroidUtilities.dp(18)) {
                        int action = NexogramWrappedSlideBuilder.resolveTapAction(ev.getX() / Math.max(1f, getWidth()));
                        Runnable go = (Runnable) getTag(action > 0 ? 0x7F010002 : 0x7F010001);
                        if (go != null) go.run();
                        return true;
                    }
                }
                return true;
            }
        };
        root.setWillNotDraw(false);

        // Top progress bars + header
        LinearLayout topArea = new LinearLayout(ctx);
        topArea.setOrientation(LinearLayout.VERTICAL);
        topArea.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(8));

        LinearLayout segmentsRow = new LinearLayout(ctx);
        segmentsRow.setOrientation(LinearLayout.HORIZONTAL);
        final View[] segViews = new View[totalSlides];
        for (int i = 0; i < totalSlides; i++) {
            View seg = new View(ctx);
            GradientDrawable sg = new GradientDrawable();
            sg.setCornerRadius(AndroidUtilities.dp(2));
            sg.setColor(i == 0 ? Color.WHITE : 0x44FFFFFF);
            seg.setBackground(sg);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(3), 1f);
            if (i < totalSlides - 1) slp.rightMargin = AndroidUtilities.dp(4);
            segViews[i] = seg;
            segmentsRow.addView(seg, slp);
        }
        topArea.addView(segmentsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(3)));

        LinearLayout headerRow = new LinearLayout(ctx);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, AndroidUtilities.dp(12), 0, 0);

        TextView eyebrowTv = makeText(ctx, slides.get(0).eyebrow, 12.5f, true, 0xCCFFFFFF);
        eyebrowTv.setLetterSpacing(0.12f);
        headerRow.addView(eyebrowTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView counterTv = makeText(ctx, "1 / " + totalSlides, 12.5f, false, 0x99FFFFFF);
        counterTv.setPadding(0, 0, AndroidUtilities.dp(12), 0);
        headerRow.addView(counterTv);

        TextView closeX = makeText(ctx, "Закрыть", 13.5f, true, Color.WHITE);
        closeX.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        GradientDrawable xBg = new GradientDrawable();
        xBg.setCornerRadius(AndroidUtilities.dp(14));
        xBg.setColor(0x28FFFFFF);
        closeX.setBackground(xBg);
        closeX.setOnClickListener(v -> dialog.dismiss());
        headerRow.addView(closeX);
        topArea.addView(headerRow);

        // Slide container
        FrameLayout slideHost = new FrameLayout(ctx);
        FrameLayout.LayoutParams hostLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        hostLp.topMargin = AndroidUtilities.dp(74);
        hostLp.bottomMargin = AndroidUtilities.dp(72);
        root.addView(slideHost, hostLp);
        root.addView(topArea, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Bottom minimal controls
        LinearLayout bottomBar = new LinearLayout(ctx);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(16));

        TextView prevBtn = makeNavPill(ctx, "Назад", 0x22FFFFFF, Color.WHITE);
        TextView shareBtn = makeNavPill(ctx, "PNG", 0xFF3390EC, Color.WHITE);
        TextView nextBtn = makeNavPill(ctx, "Дальше", 0x38FFFFFF, Color.WHITE);

        LinearLayout.LayoutParams bLp1 = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(44), 1f);
        bLp1.rightMargin = AndroidUtilities.dp(6);
        LinearLayout.LayoutParams bLp2 = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(44), 0.9f);
        bLp2.rightMargin = AndroidUtilities.dp(6);
        LinearLayout.LayoutParams bLp3 = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(44), 1f);
        bottomBar.addView(prevBtn, bLp1);
        bottomBar.addView(shareBtn, bLp2);
        bottomBar.addView(nextBtn, bLp3);
        root.addView(bottomBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        final Runnable[] renderHolder = new Runnable[1];
        renderHolder[0] = () -> {
            int idx = NexogramWrappedSlideBuilder.clampIndex(curIdx[0], totalSlides);
            curIdx[0] = idx;
            NexogramWrappedSlideBuilder.SlideMeta meta = slides.get(idx);
            int accent = SLIDE_ACCENTS[meta.kind % SLIDE_ACCENTS.length];
            boolean light = NexogramWrappedSlideBuilder.isLightSlide(meta.kind);
            int mutedFg = light ? 0xAD0D0D11 : 0xB8FFFFFF;
            int segActive = light ? 0xFF0D0D11 : Color.WHITE;
            int segInactive = light ? 0x330D0D11 : 0x3DFFFFFF;
            int pillBg = light ? 0x240D0D11 : 0x28FFFFFF;
            int pillFg = light ? 0xFF0D0D11 : Color.WHITE;

            eyebrowTv.setText(meta.eyebrow);
            eyebrowTv.setTextColor(mutedFg);
            counterTv.setText(NexogramWrappedSlideBuilder.formatSlideCounter(idx, totalSlides));
            counterTv.setTextColor(mutedFg);
            closeX.setTextColor(pillFg);
            GradientDrawable cxBg = new GradientDrawable();
            cxBg.setCornerRadius(AndroidUtilities.dp(14));
            cxBg.setColor(pillBg);
            closeX.setBackground(cxBg);

            prevBtn.setTextColor(pillFg);
            prevBtn.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                    AndroidUtilities.dp(14), pillBg, ColorUtils.blendARGB(pillBg, pillFg, 0.14f)));
            prevBtn.setAlpha(idx == 0 ? 0.35f : 1f);

            int nextBg = light ? 0xFF111215 : accent;
            int nextFg = light ? 0xFFFFCC00 : 0xFF0D0D11;
            nextBtn.setTextColor(nextFg);
            nextBtn.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                    AndroidUtilities.dp(14), nextBg, ColorUtils.blendARGB(nextBg, Color.WHITE, 0.14f)));
            nextBtn.setText(idx == totalSlides - 1 ? "Готово" : "Дальше");

            for (int i = 0; i < totalSlides; i++) {
                GradientDrawable sg = new GradientDrawable();
                sg.setCornerRadius(AndroidUtilities.dp(2));
                sg.setColor(i <= idx ? segActive : segInactive);
                segViews[i].setBackground(sg);
            }

            View slideView = buildSlideView(ctx, dialog, report, peer, meta.kind, accent, shareText, onAppend, onNewAnalysis);
            slideHost.removeAllViews();
            slideView.setAlpha(0f);
            slideView.setTranslationY(AndroidUtilities.dp(18));
            slideHost.addView(slideView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            slideView.animate().alpha(1f).translationY(0f).setDuration(260).start();
            root.invalidate();
        };

        Runnable goPrev = () -> {
            if (curIdx[0] > 0) {
                curIdx[0]--;
                renderHolder[0].run();
            }
        };
        Runnable goNext = () -> {
            if (curIdx[0] < totalSlides - 1) {
                curIdx[0]++;
                renderHolder[0].run();
            } else {
                dialog.dismiss();
            }
        };
        root.setTag(0x7F010001, goPrev);
        root.setTag(0x7F010002, goNext);
        prevBtn.setOnClickListener(v -> goPrev.run());
        nextBtn.setOnClickListener(v -> goNext.run());
        shareBtn.setOnClickListener(v -> {
            Toast.makeText(ctx, "Готовлю карточку PNG...", Toast.LENGTH_SHORT).show();
            NexogramChatShareCard.shareAsPng(ctx, report, Theme.isCurrentThemeDark());
        });

        dialog.setContentView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(0xFF0A0C12));
            win.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        }
        renderHolder[0].run();
        dialog.show();
    }

    private static View buildSlideView(
            Context ctx,
            Dialog dialog,
            NexogramChatAiHelper.ChatReport r,
            String peer,
            int kind,
            int accent,
            String shareText,
            Runnable onAppend,
            Runnable onNewAnalysis
    ) {
        ScrollView sv = new ScrollView(ctx);
        sv.setFillViewport(true);
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_VERTICAL);
        col.setPadding(AndroidUtilities.dp(24), AndroidUtilities.dp(12), AndroidUtilities.dp(24), AndroidUtilities.dp(18));
        sv.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int total = Math.max(1, r.totalMsgs);
        int myPct = Math.round(r.myCount * 100f / total);
        int otherPct = 100 - myPct;

        switch (kind) {
            case NexogramWrappedSlideBuilder.KIND_INTRO: {
                String badge = NexogramWrappedSlideBuilder.describePace(r.nightMsgs, r.totalMsgs, r.maxStreakDays);
                col.addView(makeChip(ctx, badge, accent));
                TextView title = makeText(ctx, peer, 38, true, Color.WHITE);
                title.setPadding(0, AndroidUtilities.dp(16), 0, AndroidUtilities.dp(8));
                col.addView(title);
                TextView big = makeText(ctx, NexogramChatStatsMath.formatCountSpaced(r.totalMsgs), 56, true, accent);
                col.addView(big);
                col.addView(makeText(ctx, "сообщений разобрано локально", 18, false, 0xCCFFFFFF));

                LinearLayout kpiGrid = new LinearLayout(ctx);
                kpiGrid.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams kglp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                kglp.topMargin = AndroidUtilities.dp(22);
                kpiGrid.addView(makeMiniCard(ctx, "АКТИВНЫХ ДНЕЙ", NexogramChatStatsMath.formatCountSpaced(r.totalActiveDays), accent),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                View g1 = new View(ctx);
                kpiGrid.addView(g1, new LinearLayout.LayoutParams(AndroidUtilities.dp(8), 1));
                kpiGrid.addView(makeMiniCard(ctx, "МАКС. СЕРИЯ", r.maxStreakDays + " дн.", accent),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                View g2 = new View(ctx);
                kpiGrid.addView(g2, new LinearLayout.LayoutParams(AndroidUtilities.dp(8), 1));
                String topDp = NexogramChatStatsMath.formatDayPartSummary(r.dayParts);
                String dpShort = topDp.contains(" · ") ? topDp.substring(0, topDp.indexOf(" · ")) : topDp;
                kpiGrid.addView(makeMiniCard(ctx, "ВРЕМЯ СУТОК", dpShort, accent),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                col.addView(kpiGrid, kglp);

                SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
                String dt = r.savedAtMs > 0 ? ("Сохранено " + sdf.format(new Date(r.savedAtMs))) : "";
                if (!dt.isEmpty()) {
                    TextView dtv = makeText(ctx, dt + " · листай вправо", 13.5f, false, 0x88FFFFFF);
                    dtv.setPadding(0, AndroidUtilities.dp(18), 0, 0);
                    col.addView(dtv);
                }
                break;
            }
            case NexogramWrappedSlideBuilder.KIND_BALANCE: {
                String leader = r.myCount > r.otherCount
                        ? "Чаще пишете вы"
                        : (r.otherCount > r.myCount ? ("Чаще пишет " + peer) : "Полное равенство");
                col.addView(makeText(ctx, leader, 30, true, Color.WHITE));
                col.addView(makeText(ctx, myPct + "%  /  " + otherPct + "%", 46, true, accent));

                View bar = new View(ctx) {
                    @Override
                    protected void onDraw(Canvas canvas) {
                        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                        float h = getHeight();
                        p.setColor(0x33FFFFFF);
                        canvas.drawRoundRect(new RectF(0, 0, getWidth(), h), h / 2f, h / 2f, p);
                        p.setColor(accent);
                        canvas.drawRoundRect(new RectF(0, 0, getWidth() * (myPct / 100f), h), h / 2f, h / 2f, p);
                    }
                };
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(16));
                blp.setMargins(0, AndroidUtilities.dp(18), 0, AndroidUtilities.dp(20));
                col.addView(bar, blp);

                int myAvg = r.myCount > 0 ? (int) (r.myChars / r.myCount) : 0;
                int otAvg = r.otherCount > 0 ? (int) (r.otherChars / r.otherCount) : 0;
                col.addView(makeStatLine(ctx, "Вы", NexogramChatStatsMath.formatCountSpaced(r.myCount) + " сообщ. · ср. " + myAvg + " симв."));
                col.addView(makeStatLine(ctx, peer, NexogramChatStatsMath.formatCountSpaced(r.otherCount) + " сообщ. · ср. " + otAvg + " симв."));
                col.addView(makeStatLine(ctx, "Длина сообщений", NexogramChatStatsMath.formatAvgCharsComparison(r.myChars, r.myCount, r.otherChars, r.otherCount, peer)));
                if (r.myQuestions + r.otherQuestions > 0) {
                    col.addView(makeStatLine(ctx, "Вопросы (?)", r.myQuestions + " / " + r.otherQuestions));
                }
                if (r.myExclamations + r.otherExclamations > 0) {
                    col.addView(makeStatLine(ctx, "Восклицания (!)", r.myExclamations + " / " + r.otherExclamations));
                }
                break;
            }
            case NexogramWrappedSlideBuilder.KIND_REPLIES: {
                String faster = (r.myReplySamples > 0 && r.otherReplySamples > 0)
                        ? (r.myReplyMedSec < r.otherReplyMedSec ? "Вы отвечаете быстрее" : ("Быстрее отвечает " + peer))
                        : "Скорость ответа";
                col.addView(makeText(ctx, faster, 30, true, Color.WHITE));
                long heroSec = r.myReplyMedSec > 0 ? r.myReplyMedSec : r.otherReplyMedSec;
                col.addView(makeText(ctx, fmtSec(heroSec), 50, true, accent));
                col.addView(makeText(ctx, "медиана ответа", 16, false, 0xAAFFFFFF));
                View sp = new View(ctx);
                col.addView(sp, new LinearLayout.LayoutParams(1, AndroidUtilities.dp(22)));
                if (r.myReplySamples > 0) {
                    col.addView(makeStatLine(ctx, "Вы (среднее / медиана)", fmtSec(r.myReplyAvgSec) + " / " + fmtSec(r.myReplyMedSec)));
                }
                if (r.otherReplySamples > 0) {
                    col.addView(makeStatLine(ctx, peer, fmtSec(r.otherReplyAvgSec) + " / " + fmtSec(r.otherReplyMedSec)));
                }
                if (r.myReplySamples > 0 && r.otherReplySamples > 0) {
                    col.addView(makeStatLine(ctx, "Сравнение", NexogramChatStatsMath.formatReplySpeedComparison(r.myReplyMedSec, r.otherReplyMedSec, peer)));
                }
                break;
            }
            case NexogramWrappedSlideBuilder.KIND_STYLE: {
                String initSummary = NexogramChatStatsMath.formatInitiatorSummary(r.myStarts, r.otherStarts, peer);
                col.addView(makeText(ctx, initSummary, 28, true, Color.WHITE));
                int startsTot = Math.max(1, r.myStarts + r.otherStarts);
                int myStartPct = Math.round(r.myStarts * 100f / startsTot);
                View sBar = new View(ctx) {
                    @Override
                    protected void onDraw(Canvas canvas) {
                        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                        float h = getHeight();
                        p.setColor(0x33FFFFFF);
                        canvas.drawRoundRect(new RectF(0, 0, getWidth(), h), h / 2f, h / 2f, p);
                        p.setColor(accent);
                        canvas.drawRoundRect(new RectF(0, 0, getWidth() * (myStartPct / 100f), h), h / 2f, h / 2f, p);
                    }
                };
                LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(14));
                sblp.setMargins(0, AndroidUtilities.dp(16), 0, AndroidUtilities.dp(20));
                col.addView(sBar, sblp);

                col.addView(makeStatLine(ctx, "Инициатор (после паузы 4ч+)", r.myStarts + " / " + r.otherStarts));
                col.addView(makeStatLine(ctx, "Макс. монолог подряд", "Вы " + r.myMaxMono + " · " + peer + " " + r.otherMaxMono));
                if (r.myQuestions + r.otherQuestions > 0) {
                    col.addView(makeStatLine(ctx, "Вопросов задано", "Вы " + r.myQuestions + " · " + peer + " " + r.otherQuestions));
                }
                if (r.myExclamations + r.otherExclamations > 0) {
                    col.addView(makeStatLine(ctx, "Эмоций (!)", "Вы " + r.myExclamations + " · " + peer + " " + r.otherExclamations));
                }
                break;
            }
            case NexogramWrappedSlideBuilder.KIND_STREAK: {
                col.addView(makeText(ctx, r.maxStreakDays + " дн.", 60, true, accent));
                col.addView(makeText(ctx, "самая длинная серия подряд", 20, false, Color.WHITE));
                View sp = new View(ctx);
                col.addView(sp, new LinearLayout.LayoutParams(1, AndroidUtilities.dp(24)));
                col.addView(makeStatLine(ctx, "Активных дней", NexogramChatStatsMath.formatCountSpaced(r.totalActiveDays)));
                col.addView(makeStatLine(ctx, "В среднем", NexogramChatStatsMath.formatEngagementRate(r.totalActiveDays, r.totalMsgs)));
                if (r.bestDayCount > 0) {
                    col.addView(makeStatLine(ctx, "Рекордный день", r.bestDayLabel + " (" + NexogramChatStatsMath.formatCountSpaced(r.bestDayCount) + ")"));
                }
                if (r.maxPauseSec > 0) {
                    col.addView(makeStatLine(ctx, "Самая долгая пауза", fmtSec(r.maxPauseSec)));
                }
                break;
            }
            case NexogramWrappedSlideBuilder.KIND_HOURS: {
                final int[] hours = r.hours != null && r.hours.length == 24 ? r.hours : new int[24];
                int peakH = 0;
                for (int i = 1; i < 24; i++) if (hours[i] > hours[peakH]) peakH = i;
                col.addView(makeText(ctx, String.format(Locale.US, "%02d:00", peakH), 60, true, accent));
                col.addView(makeText(ctx, "час вашего пика (" + NexogramChatStatsMath.formatPercent(hours[peakH], total) + ")", 18, false, Color.WHITE));
                col.addView(makeText(ctx, "Ночью (00–06): " + NexogramChatStatsMath.formatPercent(r.nightMsgs, total) + " · " + NexogramChatStatsMath.formatNightOwlScore(r.nightMsgs, total), 14, false, 0xAAFFFFFF));

                final int fPeak = peakH;
                View chart = new View(ctx) {
                    @Override
                    protected void onDraw(Canvas canvas) {
                        int max = 1;
                        for (int v : hours) if (v > max) max = v;
                        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                        float step = getWidth() / 24f;
                        float bw = Math.max(4f, step - 4f);
                        float h = getHeight();
                        for (int i = 0; i < 24; i++) {
                            float bh = Math.max(6f, (hours[i] / (float) max) * (h - 6f));
                            p.setColor(i == fPeak ? accent : 0x33FFFFFF);
                            canvas.drawRoundRect(new RectF(i * step + 2f, h - bh, i * step + 2f + bw, h), 6f, 6f, p);
                        }
                    }
                };
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(130));
                clp.topMargin = AndroidUtilities.dp(24);
                col.addView(chart, clp);

                int[] dp = r.dayParts != null && r.dayParts.length == 4 ? r.dayParts : new int[4];
                float[] dpPcts = NexogramChatStatsMath.buildPercentages(dp);
                LinearLayout dpRow = new LinearLayout(ctx);
                dpRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams dplp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dplp.topMargin = AndroidUtilities.dp(18);
                for (int i = 0; i < 4; i++) {
                    if (i > 0) {
                        dpRow.addView(new View(ctx), new LinearLayout.LayoutParams(AndroidUtilities.dp(6), 1));
                    }
                    dpRow.addView(makeMiniCard(ctx,
                            NexogramChatStatsMath.formatDayPartLabel(i).toUpperCase(Locale.getDefault()),
                            Math.round(dpPcts[i]) + "%", accent),
                            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                col.addView(dpRow, dplp);
                break;
            }
            case NexogramWrappedSlideBuilder.KIND_WEEKDAYS: {
                final int[] wds = r.weekdays != null && r.weekdays.length == 7 ? r.weekdays : new int[7];
                final float[] pcts = NexogramChatStatsMath.buildPercentages(wds);
                int peakWd = 0;
                int maxWd = 1;
                for (int i = 0; i < 7; i++) {
                    if (wds[i] > wds[peakWd]) peakWd = i;
                    if (wds[i] > maxWd) maxWd = wds[i];
                }
                col.addView(makeText(ctx, NexogramChatStatsMath.formatWeekdayLong(peakWd), 34, true, Color.WHITE));
                final TextView detailTv = makeText(ctx, NexogramChatStatsMath.formatWeekdaySummary(wds, peakWd), 15, true, accent);
                detailTv.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(22));
                col.addView(detailTv);

                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.BOTTOM);
                final View[] bars = new View[7];
                final TextView[] pTvs = new TextView[7];
                final TextView[] dTvs = new TextView[7];
                for (int i = 0; i < 7; i++) {
                    final int idx = i;
                    LinearLayout item = new LinearLayout(ctx);
                    item.setOrientation(LinearLayout.VERTICAL);
                    item.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);

                    TextView ptv = makeText(ctx, Math.round(pcts[i]) + "%", 11.5f, i == peakWd, i == peakWd ? accent : 0xAAFFFFFF);
                    ptv.setPadding(0, 0, 0, AndroidUtilities.dp(4));
                    pTvs[i] = ptv;
                    item.addView(ptv);

                    View b = new View(ctx);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setCornerRadius(AndroidUtilities.dp(9));
                    gd.setColor(i == peakWd ? accent : 0x30FFFFFF);
                    b.setBackground(gd);
                    int bh = Math.max(AndroidUtilities.dp(12), Math.round((wds[i] / (float) maxWd) * AndroidUtilities.dp(110)));
                    bars[i] = b;
                    item.addView(b, new LinearLayout.LayoutParams(AndroidUtilities.dp(30), bh));

                    TextView dtv = makeText(ctx, NexogramChatStatsMath.formatWeekdayShort(i), 13, i == peakWd, i == peakWd ? Color.WHITE : 0xAAFFFFFF);
                    dtv.setPadding(0, AndroidUtilities.dp(6), 0, 0);
                    dTvs[i] = dtv;
                    item.addView(dtv);

                    item.setOnClickListener(v -> {
                        detailTv.setText(NexogramChatStatsMath.formatWeekdaySummary(wds, idx));
                        for (int k = 0; k < 7; k++) {
                            boolean act = k == idx;
                            GradientDrawable d = new GradientDrawable();
                            d.setCornerRadius(AndroidUtilities.dp(9));
                            d.setColor(act ? accent : 0x30FFFFFF);
                            bars[k].setBackground(d);
                            pTvs[k].setTextColor(act ? accent : 0xAAFFFFFF);
                            dTvs[k].setTextColor(act ? Color.WHITE : 0xAAFFFFFF);
                        }
                    });
                    row.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
                }
                col.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(168)));
                TextView hint = makeText(ctx, "Нажмите на любой день для сравнения", 12.5f, false, 0x80FFFFFF);
                hint.setPadding(0, AndroidUtilities.dp(14), 0, 0);
                col.addView(hint);
                break;
            }
            case NexogramWrappedSlideBuilder.KIND_MONTHS: {
                final int mCnt = r.monthlyTrend.size();
                final String[] mLabels = new String[mCnt];
                final int[] mCounts = new int[mCnt];
                int maxMo = 1;
                for (int i = 0; i < mCnt; i++) {
                    mLabels[i] = r.monthlyTrend.get(i).label;
                    mCounts[i] = r.monthlyTrend.get(i).count;
                    if (mCounts[i] > maxMo) maxMo = mCounts[i];
                }
                col.addView(makeText(ctx, NexogramChatStatsMath.formatRussianMonthLong(mLabels[mCnt - 1]), 30, true, Color.WHITE));
                final TextView mDetail = makeText(ctx, NexogramChatStatsMath.formatMonthSummary(mLabels, mCounts, mCnt - 1), 15, true, accent);
                mDetail.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(22));
                col.addView(mDetail);

                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.BOTTOM);
                final View[] bars = new View[mCnt];
                final TextView[] lbls = new TextView[mCnt];
                int bwDp = mCnt <= 4 ? 42 : (mCnt <= 6 ? 30 : 18);
                for (int i = 0; i < mCnt; i++) {
                    final int idx = i;
                    LinearLayout item = new LinearLayout(ctx);
                    item.setOrientation(LinearLayout.VERTICAL);
                    item.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);

                    View b = new View(ctx);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setCornerRadius(AndroidUtilities.dp(8));
                    gd.setColor(i == mCnt - 1 ? accent : 0x30FFFFFF);
                    b.setBackground(gd);
                    int bh = Math.max(AndroidUtilities.dp(10), Math.round((mCounts[i] / (float) maxMo) * AndroidUtilities.dp(116)));
                    bars[i] = b;
                    item.addView(b, new LinearLayout.LayoutParams(AndroidUtilities.dp(bwDp), bh));

                    String sLbl = mCnt <= 6
                            ? NexogramChatStatsMath.formatRussianMonthShort(mLabels[i])
                            : NexogramChatStatsMath.formatRussianMonthShort(mLabels[i]).split(" ")[0];
                    TextView lt = makeText(ctx, sLbl, mCnt <= 6 ? 12 : 10, i == mCnt - 1, i == mCnt - 1 ? Color.WHITE : 0xAAFFFFFF);
                    lt.setPadding(0, AndroidUtilities.dp(6), 0, 0);
                    lbls[i] = lt;
                    item.addView(lt);

                    item.setOnClickListener(v -> {
                        mDetail.setText(NexogramChatStatsMath.formatMonthSummary(mLabels, mCounts, idx));
                        for (int k = 0; k < mCnt; k++) {
                            boolean act = k == idx;
                            GradientDrawable d = new GradientDrawable();
                            d.setCornerRadius(AndroidUtilities.dp(8));
                            d.setColor(act ? accent : 0x30FFFFFF);
                            bars[k].setBackground(d);
                            lbls[k].setTextColor(act ? Color.WHITE : 0xAAFFFFFF);
                        }
                    });
                    row.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
                }
                col.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(156)));
                break;
            }
            case NexogramWrappedSlideBuilder.KIND_TOP: {
                col.addView(makeText(ctx, "Словарь года", 30, true, 0xFF0D0D11));
                View sp = new View(ctx);
                col.addView(sp, new LinearLayout.LayoutParams(1, AndroidUtilities.dp(14)));
                if (r.myTopPhrases != null && !r.myTopPhrases.isEmpty()) {
                    col.addView(makeText(ctx, "ВЫ ЧАЩЕ ВСЕГО ПИШЕТЕ", 11.5f, true, 0xAA0D0D11));
                    for (int i = 0; i < Math.min(3, r.myTopPhrases.size()); i++) {
                        NexogramChatAiHelper.CountItem it = r.myTopPhrases.get(i);
                        col.addView(makeStatLineLight(ctx, "«" + it.label + "»", it.count + "×"));
                    }
                }
                if (r.otherTopPhrases != null && !r.otherTopPhrases.isEmpty()) {
                    TextView h = makeText(ctx, peer.toUpperCase(Locale.getDefault()), 11.5f, true, 0xAA0D0D11);
                    h.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(4));
                    col.addView(h);
                    for (int i = 0; i < Math.min(3, r.otherTopPhrases.size()); i++) {
                        NexogramChatAiHelper.CountItem it = r.otherTopPhrases.get(i);
                        col.addView(makeStatLineLight(ctx, "«" + it.label + "»", it.count + "×"));
                    }
                }
                if (r.topWords != null && !r.topWords.isEmpty()) {
                    TextView h = makeText(ctx, "ТОП СЛОВ", 11.5f, true, 0xAA0D0D11);
                    h.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(4));
                    col.addView(h);
                    StringBuilder wb = new StringBuilder();
                    for (int i = 0; i < Math.min(6, r.topWords.size()); i++) {
                        if (i > 0) wb.append(" · ");
                        wb.append(r.topWords.get(i).label).append(" (").append(r.topWords.get(i).count).append(")");
                    }
                    col.addView(makeText(ctx, wb.toString(), 15, true, 0xFF0D0D11));
                }
                if (r.topEmojis != null && !r.topEmojis.isEmpty()) {
                    TextView eh = makeText(ctx, "ТОП ЭМОДЗИ", 11.5f, true, 0xAA0D0D11);
                    eh.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(4));
                    col.addView(eh);
                    StringBuilder eb = new StringBuilder();
                    for (int i = 0; i < Math.min(6, r.topEmojis.size()); i++) {
                        if (i > 0) eb.append("   ");
                        eb.append(r.topEmojis.get(i).label).append(" ").append(r.topEmojis.get(i).count);
                    }
                    col.addView(makeText(ctx, eb.toString(), 16, true, 0xFF0D0D11));
                }
                if (r.longestLen > 0 && !TextUtils.isEmpty(r.longestText)) {
                    TextView lh = makeText(ctx, "РЕКОРД ДЛИНЫ (" + r.longestLen + " симв. · " + r.longestAuthor + ")", 11.5f, true, 0xAA0D0D11);
                    lh.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(4));
                    col.addView(lh);
                    String preview = r.longestText.replace('\n', ' ');
                    if (preview.length() > 110) preview = preview.substring(0, 110) + "…";
                    col.addView(makeText(ctx, "«" + preview + "»", 13.5f, false, 0xCC0D0D11));
                }
                break;
            }
            case NexogramWrappedSlideBuilder.KIND_OUTRO: {
                col.addView(makeText(ctx, "Поделиться итогами", 32, true, 0xFF111215));
                TextView sub = makeText(ctx, "Отправьте коллекционный постер PNG или дополните отчёт новыми сообщениями", 15, false, 0xAA111215);
                sub.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(24));
                col.addView(sub);

                TextView pngBtn = makeNavPill(ctx, "Поделиться постером (PNG)", 0xFF111215, 0xFFFFCC00);
                pngBtn.setOnClickListener(v -> {
                    Toast.makeText(ctx, "Готовлю постер PNG...", Toast.LENGTH_SHORT).show();
                    NexogramChatShareCard.shareAsPng(ctx, r, Theme.isCurrentThemeDark());
                });
                col.addView(pngBtn, makeActionLp());

                TextView txtBtn = makeNavPill(ctx, "Поделиться текстом", 0x1A111215, 0xFF111215);
                txtBtn.setOnClickListener(v -> {
                    try {
                        Intent send = new Intent(Intent.ACTION_SEND);
                        send.setType("text/plain");
                        send.putExtra(Intent.EXTRA_SUBJECT, "Итоги чата: " + peer);
                        send.putExtra(Intent.EXTRA_TEXT, shareText);
                        ctx.startActivity(Intent.createChooser(send, "Поделиться итогами"));
                    } catch (Throwable t) {
                        Toast.makeText(ctx, "Не удалось открыть меню отправки", Toast.LENGTH_SHORT).show();
                    }
                });
                col.addView(txtBtn, makeActionLp());

                TextView copyBtn = makeNavPill(ctx, "Скопировать текст", 0x18111215, 0xFF111215);
                copyBtn.setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Nexogram Chat Report", shareText));
                        Toast.makeText(ctx, "Скопировано", Toast.LENGTH_SHORT).show();
                    }
                });
                col.addView(copyBtn, makeActionLp());

                if (onAppend != null) {
                    TextView updBtn = makeNavPill(ctx, "Обновить (только новые)", 0x18111215, 0xFF111215);
                    updBtn.setOnClickListener(v -> {
                        dialog.dismiss();
                        onAppend.run();
                    });
                    col.addView(updBtn, makeActionLp());
                }
                if (onNewAnalysis != null) {
                    TextView reBtn = makeNavPill(ctx, "Пересчитать заново", 0x10111215, 0xAA111215);
                    reBtn.setOnClickListener(v -> {
                        dialog.dismiss();
                        onNewAnalysis.run();
                    });
                    col.addView(reBtn, makeActionLp());
                }
                break;
            }
        }
        return sv;
    }

    private static LinearLayout.LayoutParams makeActionLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(48));
        lp.bottomMargin = AndroidUtilities.dp(10);
        return lp;
    }

    private static TextView makeChip(Context ctx, String text, int accent) {
        TextView tv = makeText(ctx, text.toUpperCase(Locale.getDefault()), 12, true, accent);
        tv.setLetterSpacing(0.08f);
        tv.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(6), AndroidUtilities.dp(12), AndroidUtilities.dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(16));
        bg.setColor(ColorUtils.setAlphaComponent(accent, 34));
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tv.setLayoutParams(lp);
        return tv;
    }

    private static LinearLayout makeStatLineLight(Context ctx, String label, String value) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(14));
        bg.setColor(0x140D0D11);
        row.setBackground(bg);

        TextView l = makeText(ctx, label, 14, false, 0xCC0D0D11);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = makeText(ctx, value, 14.5f, true, 0xFF0D0D11);
        v.setPadding(AndroidUtilities.dp(10), 0, 0, 0);
        row.addView(v);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = AndroidUtilities.dp(8);
        row.setLayoutParams(lp);
        return row;
    }

    private static LinearLayout makeStatLine(Context ctx, String label, String value) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(14));
        bg.setColor(0x16FFFFFF);
        row.setBackground(bg);

        TextView l = makeText(ctx, label, 14, false, 0xCCFFFFFF);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = makeText(ctx, value, 14.5f, true, Color.WHITE);
        v.setPadding(AndroidUtilities.dp(10), 0, 0, 0);
        row.addView(v);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = AndroidUtilities.dp(8);
        row.setLayoutParams(lp);
        return row;
    }

    private static View makeMiniCard(Context ctx, String label, String value, int accent) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(AndroidUtilities.dp(14));
        bg.setColor(0x16FFFFFF);
        card.setBackground(bg);

        TextView l = makeText(ctx, label, 10f, true, accent);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(l);

        TextView v = makeText(ctx, value, 16f, true, Color.WHITE);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setPadding(0, AndroidUtilities.dp(4), 0, 0);
        card.addView(v);
        return card;
    }

    private static TextView makeNavPill(Context ctx, String text, int bgColor, int txtColor) {
        TextView tv = makeText(ctx, text, 14, true, txtColor);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                AndroidUtilities.dp(14), bgColor, ColorUtils.blendARGB(bgColor, Color.WHITE, 0.14f)));
        return tv;
    }

    private static TextView makeText(Context ctx, String text, float dpSize, boolean bold, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, dpSize);
        tv.setTextColor(color);
        if (bold) {
            tv.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        }
        return tv;
    }

    private static String fmtSec(long sec) {
        if (sec < 60) return Math.max(1L, sec) + " сек";
        if (sec < 3600) return (sec / 60) + " мин " + (sec % 60) + " сек";
        if (sec < 86400) return (sec / 3600) + " ч " + ((sec % 3600) / 60) + " мин";
        return (sec / 86400) + " дн";
    }
}
