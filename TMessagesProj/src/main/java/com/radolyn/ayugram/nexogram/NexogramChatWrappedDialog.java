package com.radolyn.ayugram.nexogram;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import androidx.viewpager.widget.PagerAdapter;
import androidx.viewpager.widget.ViewPager;
import java.util.ArrayList;
import java.util.List;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import static org.telegram.messenger.AndroidUtilities.dp;
import static com.radolyn.ayugram.nexogram.NexogramChatShareCard.Poster;
import static com.radolyn.ayugram.nexogram.NexogramWrappedSlideBuilder.*;

public final class NexogramChatWrappedDialog {
    private NexogramChatWrappedDialog() {}

    public static void show(
            Context ctx,
            NexogramChatAiHelper.ChatReport report,
            String shareText,
            Runnable onAppend,
            Runnable onNewAnalysis
    ) {
        if (ctx == null || report == null) return;
        final boolean hasReplies = report.myReplySamples > 0 || report.otherReplySamples > 0;
        boolean anyMedia = false;
        for (int i = 1; i < 8; i++) {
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
        final boolean hasWords = (report.topWords != null && !report.topWords.isEmpty());
        final boolean hasLongest = report.longestLen > 0 && !TextUtils.isEmpty(report.longestText);

        final List<NexogramWrappedSlideBuilder.SlideMeta> slides = NexogramWrappedSlideBuilder.buildOrder(
                hasReplies, hasStyle, anyMedia, hasMonthly, hasMyPhrases, hasOtherPhrases, hasWords, hasLongest
        );
        final int totalSlides = slides.size();

        Dialog dialog = new Dialog(ctx, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(0xff111214);
        root.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout header = new LinearLayout(ctx);
        addAction(header, "Закрыть", dialog::dismiss);
        TextView counter = addAction(header, formatSlideCounter(0, totalSlides), null);
        ViewPager pager = new ViewPager(ctx);
        Poster[] pages = new Poster[totalSlides];
        boolean[] hidden = {false};
        final AlertDialog[] menuDialog = new AlertDialog[1];
        dialog.setOnDismissListener(d -> {
            if (menuDialog[0] != null && menuDialog[0].isShowing()) {
                menuDialog[0].dismiss();
            }
            menuDialog[0] = null;
        });
        TextView more = addAction(header, "Ещё", null);
        more.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), 0xff25272a, 0xff393c40));
        more.setOnClickListener(v -> {
            List<String> options = new ArrayList<>();
            List<Runnable> handlers = new ArrayList<>();
            options.add(hidden[0] ? "Показать название и цитаты" : "Скрыть название и цитаты");
            handlers.add(() -> {
                hidden[0] = !hidden[0];
                java.util.Arrays.fill(pages, null);
                pager.getAdapter().notifyDataSetChanged();
                more.setText(hidden[0] ? "Без имён" : "Ещё");
                more.setContentDescription(hidden[0] ? "Меню. Название и цитаты скрыты" : "Ещё");
            });
            String text = hidden[0] ? safeSummary(report.totalMsgs, report.myCount, report.totalActiveDays,
                    report.maxStreakDays) : shareText;
            options.add(hidden[0] ? "Поделиться только цифрами" : "Поделиться текстом");
            handlers.add(() -> NexogramPng.send(ctx, new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, text)));
            options.add(hidden[0] ? "Скопировать только цифры" : "Скопировать текст");
            handlers.add(() -> {
                AndroidUtilities.addToClipboard(text);
                NexogramPng.toast(ctx, "Текст скопирован");
            });
            if (onAppend != null) {
                options.add("Добавить новые сообщения");
                handlers.add(() -> { dialog.dismiss(); onAppend.run(); });
            }
            if (onNewAnalysis != null) {
                options.add("Пересчитать заново");
                handlers.add(() -> { dialog.dismiss(); onNewAnalysis.run(); });
            }
            if (menuDialog[0] != null && menuDialog[0].isShowing()) menuDialog[0].dismiss();
            menuDialog[0] = new AlertDialog.Builder(ctx).setTitle("Итоги чата")
                    .setItems(options.toArray(new String[0]), (d, i) -> handlers.get(i).run()).show();
        });
        root.addView(header, -1, -2);

        pager.setPageMargin(dp(8));
        pager.setAdapter(new PagerAdapter() {
            @Override public int getCount() { return totalSlides; }
            @Override public int getItemPosition(Object object) { return POSITION_NONE; }
            @Override public boolean isViewFromObject(View view, Object item) { return item == view; }
            @Override public void destroyItem(ViewGroup parent, int position, Object item) {
                parent.removeView((View) item);
            }
            @Override public Object instantiateItem(ViewGroup parent, int position) {
                if (pages[position] == null) pages[position] = new Poster(report, slides.get(position), position, totalSlides, hidden[0]);
                Poster poster = pages[position];
                View page = new View(ctx) {
                    private float down = -1;
                    @Override public boolean onTouchEvent(MotionEvent event) {
                        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) down = event.getX();
                        return super.onTouchEvent(event);
                    }

                    @Override public boolean performClick() {
                        super.performClick();
                        int delta = down < 0 ? 1 : resolveTapAction(down / Math.max(1, getWidth()));
                        down = -1;
                        pager.setCurrentItem(clampIndex(position + delta, totalSlides), NexogramChoiceChip.motionEnabled());
                        return true;
                    }

                    @Override protected void onDraw(Canvas canvas) {
                        float scale = Math.min(getWidth() / (float) NexogramChatShareCard.WIDTH,
                                getHeight() / (float) NexogramChatShareCard.HEIGHT);
                        canvas.save();
                        canvas.translate((getWidth() - scale * NexogramChatShareCard.WIDTH) / 2f,
                                (getHeight() - scale * NexogramChatShareCard.HEIGHT) / 2f);
                        canvas.scale(scale, scale);
                        canvas.clipRect(0, 0, NexogramChatShareCard.WIDTH, NexogramChatShareCard.HEIGHT);
                        poster.draw(canvas);
                        canvas.restore();
                    }
                };
                page.setClickable(true);
                page.setContentDescription(poster.title + ". " + poster.label + ". " + poster.value
                        + ". " + poster.caption + ". " + poster.left + ". " + poster.right);
                parent.addView(page);
                return page;
            }
        });
        root.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1));
        Indicator indicator = new Indicator(ctx, pager, totalSlides);
        root.addView(indicator, -1, dp(48));
        pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override public void onPageScrolled(int position, float offset, int pixels) {
                indicator.progress = scrollProgress(position, offset, totalSlides);
                indicator.invalidate();
            }

            @Override public void onPageSelected(int position) {
                counter.setText(formatSlideCounter(position, totalSlides));
                indicator.setProgress(Math.round(indicator.getMax() * scrollProgress(position, 0, totalSlides)));
            }
        });

        LinearLayout footer = new LinearLayout(ctx);
        addAction(footer, "Сохранить", () -> export(ctx, pages[pager.getCurrentItem()], true));
        addAction(footer, "Поделиться", () -> export(ctx, pages[pager.getCurrentItem()], false));
        root.addView(footer, -1, -2);
        dialog.setContentView(root);
        dialog.show();
        dialog.getWindow().setLayout(-1, -1);
    }

    private static void export(Context ctx, Poster page, boolean save) {
        if (page != null) NexogramPng.export(ctx, "NexoWrapped", save, page::bitmap);
    }

    private static TextView addAction(LinearLayout row, String text, Runnable click) {
        TextView button = new TextView(row.getContext());
        button.setGravity(Gravity.CENTER);
        button.setText(text);
        button.setTextColor(0xfff6f2e9);
        button.setTextSize(15);
        button.setMinHeight(dp(48));
        if (click != null) {
            button.setOnClickListener(v -> click.run());
            button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(24), 0xff25272a, 0xff393c40));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(4), 0, dp(4), dp(8));
        row.addView(button, lp);
        return button;
    }

    private static final class Indicator extends SeekBar {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int count;
        private float progress;

        Indicator(Context ctx, ViewPager pager, int count) {
            super(ctx);
            this.count = count;
            setMax(1000);
            setContentDescription("Страница итогов");
            setLayoutDirection(LAYOUT_DIRECTION_LTR);
            setBackground(null);
            setOnSeekBarChangeListener(new OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int index, boolean fromUser) {
                    if (fromUser) pager.setCurrentItem(pageAt(index / (float) bar.getMax(), count), false);
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            int inset = Math.max(dp(12), (w - dp(28) * (count - 1)) / 2);
            setPadding(inset, 0, inset, 0);
        }

        @Override protected void onDraw(Canvas c) {
            float start = getPaddingLeft();
            float step = (getWidth() - start - getPaddingRight()) / Math.max(1, count - 1);
            float y = getHeight() / 2f;
            paint.setColor(0xff77797b);
            for (int i = 0; i < count; i++) c.drawCircle(start + i * step, y, dp(2), paint);
            float x = start + progress * step * (count - 1);
            paint.setColor(0xfff6f2e9);
            c.drawRoundRect(x - dp(8), y - dp(3), x + dp(8), y + dp(3), dp(3), dp(3), paint);
        }
    }
}
