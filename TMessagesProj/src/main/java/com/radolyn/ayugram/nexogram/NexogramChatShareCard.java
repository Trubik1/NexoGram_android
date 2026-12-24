package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Generates a clean Material Design 3 PNG summary card (1080x1350) for Chat Analysis sharing.
 */
public final class NexogramChatShareCard {

    private static final int CARD_W = 1080;
    private static final int CARD_H = 1350;

    private NexogramChatShareCard() {
    }

    public static void shareAsPng(Context ctx, NexogramChatAiHelper.ChatReport r, boolean darkTheme) {
        if (ctx == null || r == null) return;
        new Thread(() -> {
            try {
                Bitmap bmp = render(r, darkTheme);
                File out = new File(ctx.getCacheDir(), "nexogram_chat_report_" + Math.abs(r.dialogId) + ".png");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                    fos.flush();
                }
                bmp.recycle();

                Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".provider", out);
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("image/png");
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.putExtra(Intent.EXTRA_SUBJECT, "Анализ чата: " + (r.title != null ? r.title : "Чат"));
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                    try {
                        ctx.startActivity(Intent.createChooser(send, "Поделиться карточкой (PNG)"));
                    } catch (Throwable t) {
                        Toast.makeText(ctx, "Не удалось открыть меню отправки", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Throwable t) {
                org.telegram.messenger.AndroidUtilities.runOnUIThread(() ->
                        Toast.makeText(ctx, "Ошибка генерации PNG: " + t.getMessage(), Toast.LENGTH_SHORT).show()
                );
            }
        }, "NexogramReportPng").start();
    }

    public static Bitmap render(NexogramChatAiHelper.ChatReport r, boolean dark) {
        int bg = dark ? Color.parseColor("#10141A") : Color.parseColor("#F3F5F8");
        int card = dark ? Color.parseColor("#181E27") : Color.parseColor("#FFFFFF");
        int stroke = dark ? Color.parseColor("#26303E") : Color.parseColor("#E1E6EE");
        int textPri = dark ? Color.parseColor("#E8EDF4") : Color.parseColor("#18202B");
        int textSec = dark ? Color.parseColor("#95A2B5") : Color.parseColor("#5B6779");
        int accent = dark ? Color.parseColor("#7CB7FF") : Color.parseColor("#1A73E8");
        int accentMute = dark ? Color.parseColor("#3B4A5E") : Color.parseColor("#C7D4E6");
        int track = dark ? Color.parseColor("#242D3A") : Color.parseColor("#E7ECF3");

        Bitmap bmp = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        c.drawColor(bg);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);

        float pad = 64f;
        float contentW = CARD_W - pad * 2f;

        // Top subtle badge
        tp.setColor(accent);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(28f);
        c.drawText("NEXОGRAM · АНАЛИЗ ЧАТА", pad, 96f, tp);

        // Peer title
        String peer = TextUtils.isEmpty(r.title) ? "Чат" : r.title;
        if (peer.length() > 26) peer = peer.substring(0, 26) + "…";
        tp.setColor(textPri);
        tp.setTextSize(62f);
        c.drawText(peer, pad, 174f, tp);

        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        String dateStr = r.savedAtMs > 0 ? sdf.format(new Date(r.savedAtMs)) : sdf.format(new Date());
        tp.setColor(textSec);
        tp.setTypeface(Typeface.DEFAULT);
        tp.setTextSize(30f);
        c.drawText(NexogramChatStatsMath.formatCountSpaced(r.totalMsgs) + " сообщений · "
                + NexogramChatStatsMath.formatEngagementRate(r.totalActiveDays, r.totalMsgs) + " · " + dateStr, pad, 224f, tp);

        float y = 268f;

        // 1. Balance card
        float balH = 190f;
        drawCard(c, pad, y, contentW, balH, 34f, card, stroke, p);
        tp.setColor(textSec);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(26f);
        c.drawText("Баланс сообщений", pad + 40f, y + 52f, tp);

        int total = Math.max(1, r.totalMsgs);
        int myPct = Math.round(r.myCount * 100f / total);
        int otherPct = 100 - myPct;
        tp.setColor(textPri);
        tp.setTextSize(44f);
        c.drawText("Вы: " + myPct + "%", pad + 40f, y + 108f, tp);
        String rightLbl = otherPct + "%";
        float rw = tp.measureText(rightLbl);
        tp.setColor(textSec);
        c.drawText(rightLbl, pad + contentW - 40f - rw, y + 108f, tp);

        float barX = pad + 40f;
        float barY = y + 134f;
        float barW = contentW - 80f;
        float barH = 24f;
        p.setColor(accentMute);
        c.drawRoundRect(new RectF(barX, barY, barX + barW, barY + barH), 12f, 12f, p);
        p.setColor(accent);
        c.drawRoundRect(new RectF(barX, barY, barX + barW * (myPct / 100f), barY + barH), 12f, 12f, p);

        y += balH + 22f;

        // 2. KPI Trio
        float kpiGap = 18f;
        float kpiW = (contentW - kpiGap * 2f) / 3f;
        float kpiH = 132f;
        int peakH = 0;
        if (r.hours != null) {
            for (int i = 1; i < r.hours.length; i++) if (r.hours[i] > r.hours[peakH]) peakH = i;
        }
        drawKpiTile(c, pad, y, kpiW, kpiH, "АКТ. ДНЕЙ", String.valueOf(r.totalActiveDays), card, stroke, textSec, textPri, p, tp);
        drawKpiTile(c, pad + kpiW + kpiGap, y, kpiW, kpiH, "МАКС. СТРИК", r.maxStreakDays + " дн.", card, stroke, textSec, textPri, p, tp);
        drawKpiTile(c, pad + (kpiW + kpiGap) * 2f, y, kpiW, kpiH, "ПИК АКТИВА", String.format(Locale.US, "%02d:00", peakH), card, stroke, textSec, textPri, p, tp);

        y += kpiH + 22f;

        // 2b. Style & Daypart Duo
        float duoW = (contentW - kpiGap) / 2f;
        float duoH = 122f;
        int startsTotal = Math.max(0, r.myStarts + r.otherStarts);
        String initVal = startsTotal > 0
                ? (r.myStarts >= r.otherStarts ? ("Вы · " + Math.round(r.myStarts * 100f / startsTotal) + "%")
                        : ("Собеседник · " + Math.round(r.otherStarts * 100f / startsTotal) + "%"))
                : "—";
        String monoVal = Math.max(r.myMaxMono, r.otherMaxMono) > 0
                ? ("Вы " + r.myMaxMono + " / " + r.otherMaxMono)
                : NexogramChatStatsMath.formatDayPartSummary(r.dayParts);
        drawKpiTile(c, pad, y, duoW, duoH, "ИНИЦИАТОР ДИАЛОГА", initVal, card, stroke, textSec, textPri, p, tp);
        drawKpiTile(c, pad + duoW + kpiGap, y, duoW, duoH, "МАКС. МОНОЛОГ", monoVal, card, stroke, textSec, textPri, p, tp);

        y += duoH + 22f;

        // 3. Weekdays chart with percentages
        float wdH = 248f;
        drawCard(c, pad, y, contentW, wdH, 34f, card, stroke, p);
        tp.setColor(textSec);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(26f);
        c.drawText("Активность по дням недели", pad + 40f, y + 52f, tp);

        int[] wds = r.weekdays != null && r.weekdays.length == 7 ? r.weekdays : new int[7];
        float[] wdPct = NexogramChatStatsMath.buildPercentages(wds);
        int peakWd = 0;
        int maxWd = 1;
        for (int i = 0; i < 7; i++) {
            if (wds[i] > wds[peakWd]) peakWd = i;
            if (wds[i] > maxWd) maxWd = wds[i];
        }
        float chartL = pad + 44f;
        float chartW = contentW - 88f;
        float step = chartW / 7f;
        float colW = step * 0.56f;
        float baseLine = y + wdH - 58f;
        float maxBarH = 104f;
        tp.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 7; i++) {
            float cx = chartL + step * i + step / 2f;
            float bh = Math.max(12f, (wds[i] / (float) maxWd) * maxBarH);
            p.setColor(i == peakWd ? accent : track);
            c.drawRoundRect(new RectF(cx - colW / 2f, baseLine - bh, cx + colW / 2f, baseLine), 12f, 12f, p);

            tp.setColor(i == peakWd ? accent : textSec);
            tp.setTypeface(Typeface.create(Typeface.DEFAULT, i == peakWd ? Typeface.BOLD : Typeface.NORMAL));
            tp.setTextSize(22f);
            c.drawText(Math.round(wdPct[i]) + "%", cx, baseLine - bh - 12f, tp);

            tp.setColor(i == peakWd ? textPri : textSec);
            tp.setTextSize(25f);
            c.drawText(NexogramChatStatsMath.formatWeekdayShort(i), cx, y + wdH - 24f, tp);
        }
        tp.setTextAlign(Paint.Align.LEFT);

        y += wdH + 22f;

        // 4. Top words / phrases card
        float wordsH = 232f;
        drawCard(c, pad, y, contentW, wordsH, 34f, card, stroke, p);
        tp.setColor(textSec);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(26f);
        c.drawText("Топ слов в чате", pad + 40f, y + 52f, tp);

        if (r.topWords != null && !r.topWords.isEmpty()) {
            float rowY = y + 98f;
            int lim = Math.min(3, r.topWords.size());
            int maxW = Math.max(1, r.topWords.get(0).count);
            for (int i = 0; i < lim; i++) {
                NexogramChatAiHelper.CountItem it = r.topWords.get(i);
                tp.setColor(textPri);
                tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
                tp.setTextSize(30f);
                String lbl = it.label.length() > 18 ? it.label.substring(0, 18) + "…" : it.label;
                c.drawText(lbl, pad + 40f, rowY, tp);

                String cntTxt = NexogramChatStatsMath.formatCountSpaced(it.count);
                float cw = tp.measureText(cntTxt);
                tp.setColor(textSec);
                c.drawText(cntTxt, pad + contentW - 40f - cw, rowY, tp);

                float barLeft = pad + 330f;
                float barRight = pad + contentW - 150f;
                if (barRight > barLeft + 40f) {
                    float full = barRight - barLeft;
                    p.setColor(track);
                    c.drawRoundRect(new RectF(barLeft, rowY - 18f, barRight, rowY - 4f), 7f, 7f, p);
                    p.setColor(i == 0 ? accent : accentMute);
                    c.drawRoundRect(new RectF(barLeft, rowY - 18f, barLeft + full * (it.count / (float) maxW), rowY - 4f), 7f, 7f, p);
                }
                rowY += 42f;
            }
        } else {
            tp.setColor(textSec);
            tp.setTextSize(28f);
            c.drawText("Недостаточно текстовых данных", pad + 40f, y + 125f, tp);
        }

        // Footer + daypart & emoji summary
        String dpSummary = NexogramChatStatsMath.formatDayPartSummary(r.dayParts);
        StringBuilder extraLine = new StringBuilder("Ритм: ").append(dpSummary);
        if (r.topEmojis != null && !r.topEmojis.isEmpty()) {
            extraLine.append("  ·  ");
            for (int i = 0; i < Math.min(3, r.topEmojis.size()); i++) {
                if (i > 0) extraLine.append(" ");
                extraLine.append(r.topEmojis.get(i).label);
            }
        }
        tp.setColor(textSec);
        tp.setTypeface(Typeface.DEFAULT);
        tp.setTextSize(23f);
        tp.setTextAlign(Paint.Align.CENTER);
        c.drawText(extraLine.toString(), CARD_W / 2f, CARD_H - 78f, tp);
        c.drawText("Посчитано локально в Nexogram", CARD_W / 2f, CARD_H - 42f, tp);
        tp.setTextAlign(Paint.Align.LEFT);

        return bmp;
    }

    private static void drawCard(Canvas c, float x, float y, float w, float h, float r, int fill, int stroke, Paint p) {
        RectF rf = new RectF(x, y, x + w, y + h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(fill);
        c.drawRoundRect(rf, r, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(stroke);
        c.drawRoundRect(rf, r, r, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static void drawKpiTile(
            Canvas c, float x, float y, float w, float h,
            String label, String value, int card, int stroke,
            int textSec, int textPri, Paint p, Paint tp
    ) {
        drawCard(c, x, y, w, h, 30f, card, stroke, p);
        tp.setColor(textSec);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextSize(21f);
        c.drawText(label, x + 28f, y + 54f, tp);
        tp.setColor(textPri);
        tp.setTextSize(46f);
        c.drawText(value, x + 28f, y + 118f, tp);
    }
}
