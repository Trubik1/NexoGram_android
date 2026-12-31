package com.radolyn.ayugram.nexogram;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import com.radolyn.ayugram.nexogram.NexogramChatAiHelper.ChatReport;
import com.radolyn.ayugram.nexogram.NexogramChatAiHelper.CountItem;
import static com.radolyn.ayugram.nexogram.NexogramWrappedSlideBuilder.*;

/** Single 4:5 poster composition for the pager and full-resolution PNG. */
public final class NexogramChatShareCard {
    static final int WIDTH = 1080, HEIGHT = 1350;
    private static final String[] DAYS = {"понедельникам","вторникам","средам","четвергам","пятницам","субботам","воскресеньям"};
    private static final NexogramDesign.Shape[] SHAPES = {NexogramDesign.Shape.GEM, NexogramDesign.Shape.ARCH,
            NexogramDesign.Shape.CLOVER_8, NexogramDesign.Shape.FLOWER, NexogramDesign.Shape.COOKIE_6};

    private NexogramChatShareCard() {}

    public static void shareAsPng(Context context, ChatReport report, boolean dark) {
        if (context == null || report == null) return;
        NexogramPng.export(context, "NexoChat", false, () -> render(report, dark));
    }

    public static Bitmap render(ChatReport r, boolean dark) {
        return new Poster(r, new SlideMeta(KIND_INTRO, "ИТОГИ ЧАТА"), 0, 1, false,
                dark ? KIND_INTRO : KIND_OUTRO).bitmap();
    }

    private static String number(long value) {
        return String.format(Locale.US, "%,d", value).replace(',', ' ');
    }

    private static CountItem first(List<CountItem> items) {
        return items == null || items.isEmpty() ? null : items.get(0);
    }

    private static String time(long sec) {
        return sec < 86400 ? duration(sec) : number(sec / 86400) + " " + days(sec / 86400);
    }

    private static Typeface font(String asset, String fallback) {
        Typeface face = AndroidUtilities.getTypeface(asset);
        return face != null ? face : Typeface.create(fallback, Typeface.NORMAL);
    }

    static final class Poster {
        final String title, label, value, caption, left, right, counter;
        private final Typeface display = font(AndroidUtilities.TYPEFACE_ROBOTO_EXTRA_BOLD, "sans-serif-black");
        private final Typeface medium = font(AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM, "sans-serif-medium");
        private final int ink, muted;
        private final Path shape;
        private final LinearGradient background;
        private final Chart chart;
        private final float balance;

        Poster(ChatReport r, SlideMeta slide, int index, int total, boolean hidden) {
            this(r, slide, index, total, hidden, slide.kind);
        }

        private Poster(ChatReport r, SlideMeta slide, int index, int total, boolean hidden, int palette) {
            int kind = slide.kind;
            title = chatTitle(r.title, hidden);
            label = slide.eyebrow;
            counter = total > 1 ? formatSlideCounter(index, total) : "NEXOGRAM";
            ink = tone(palette, 3);
            muted = tone(palette, 4);
            background = new LinearGradient(0, 0, WIDTH, HEIGHT, tone(palette, 0), tone(palette, 1), Shader.TileMode.CLAMP);
            shapeColor = tone(palette, 2);
            chart = Chart.of(kind, r);
            balance = kind == KIND_BALANCE && r.totalMsgs > 0 ? Math.max(0, Math.min(1, r.myCount / (float)r.totalMsgs)) : -1;
            shape = silhouette(SHAPES[kind % SHAPES.length], chart != null);
            switch (kind) {
                case KIND_BALANCE:
                    value = Math.round(Math.max(0, balance) * 100) + "%";
                    caption = "сообщений от вас";
                    left = "Вы отправили";
                    right = number(r.myCount) + " из " + number(r.totalMsgs);
                    break;
                case KIND_REPLIES:
                    boolean mine = r.myReplySamples > 0;
                    value = time(mine ? r.myReplyMedSec : r.otherReplyMedSec);
                    caption = mine ? "ваш ответ · медиана" : "ответ собеседника · медиана";
                    left = mine ? "Собеседник" : "Вы";
                    right = mine && r.otherReplySamples > 0 ? time(r.otherReplyMedSec) : "Нет данных";
                    break;
                case KIND_STYLE:
                    long questions = (long)r.myQuestions + r.otherQuestions;
                    if (questions > 0) {
                        value = number(questions);
                        caption = messages(questions) + " с вопросами";
                    } else {
                        int longest = Math.max(r.myMaxMono, r.otherMaxMono);
                        value = number(longest);
                        caption = messages(longest) + " подряд";
                    }
                    left = "Вы начали диалог";
                    right = number(r.myStarts) + " " + word(r.myStarts, "раз", "раза", "раз");
                    break;
                case KIND_STREAK:
                    value = number(r.maxStreakDays);
                    caption = days(r.maxStreakDays) + " подряд на связи";
                    left = "Самая долгая пауза";
                    right = r.maxPauseSec > 0 ? time(r.maxPauseSec) : "Нет данных";
                    break;
                case KIND_HOURS:
                    int hour = peak(r.hours);
                    value = String.format(Locale.ROOT, "%02d:00", hour);
                    caption = "самый активный час";
                    left = "Сообщений за этот час";
                    right = number(r.hours[hour]);
                    break;
                case KIND_WEEKDAYS:
                    int day = peak(r.weekdays);
                    value = number(r.weekdays[day]);
                    caption = messages(r.weekdays[day]) + " по " + DAYS[day];
                    left = "Доля переписки";
                    right = Math.round(100.0 * r.weekdays[day] / Math.max(1, r.totalMsgs)) + "%";
                    break;
                case KIND_MONTHS:
                    CountItem best = r.monthlyTrend.get(0);
                    for (CountItem month : r.monthlyTrend) if (month.count > best.count) best = month;
                    value = number(best.count);
                    caption = messages(best.count) + " за лучший месяц";
                    left = "Пик активности";
                    right = NexogramStarsStatsMath.monthLabel(best.label);
                    break;
                case KIND_TOP:
                    CountItem item = first(r.topWords);
                    if (item == null) item = first(r.myTopPhrases);
                    if (item == null) item = first(r.otherTopPhrases);
                    if (item != null && !hidden) {
                        value = number(item.count);
                        caption = word(item.count, "раз", "раза", "раз") + " в переписке";
                        left = "Чаще всего";
                        right = "«" + item.label + "»";
                    } else if (r.longestLen > 0) {
                        value = number(r.longestLen);
                        caption = word(r.longestLen, "знак", "знака", "знаков") + " в одном сообщении";
                        left = "Всего сообщений";
                        right = number(r.totalMsgs);
                    } else {
                        long media = 0;
                        for (int i = 1; i < r.myMedia.length; i++) media += (long) r.myMedia[i] + r.otherMedia[i];
                        value = number(media);
                        caption = "медиа и ссылки";
                        left = "Всего сообщений";
                        right = number(r.totalMsgs);
                    }
                    break;
                case KIND_OUTRO:
                    value = number(r.totalActiveDays);
                    caption = days(r.totalActiveDays) + " с сообщениями";
                    left = describePace(r.nightMsgs, r.totalMsgs, r.maxStreakDays);
                    right = number(r.totalMsgs) + " " + messages(r.totalMsgs);
                    break;
                default:
                    value = number(r.totalMsgs);
                    caption = messages(r.totalMsgs) + " в чате";
                    left = "Дней на связи";
                    right = number(r.totalActiveDays);
            }
        }

        private final int shapeColor;

        Bitmap bitmap() {
            Bitmap image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
            draw(new Canvas(image));
            return image;
        }

        void draw(Canvas c) {
            TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            p.setShader(background);
            c.drawRect(0, 0, WIDTH, HEIGHT, p);
            p.setShader(null);
            p.setColor(shapeColor);
            c.drawPath(shape, p);
            p.setColor(muted);
            p.setStrokeWidth(1);
            c.drawLine(72, 152, 1008, 152, p);
            c.drawLine(72, 1080, 1008, 1080, p);
            line(c, p, label, 104, 38, 680, muted, false);
            line(c, p, counter, 104, 38, 240, muted, true);
            title(c, p);

            int lift = chart != null ? 88 : 0;
            line(c, p, value, 768 - lift, 384, 928, ink, false);
            line(c, p, caption, 896 - lift, 64, 936, ink, false);
            if (chart != null) chart.draw(c, p, medium, ink, muted);
            if (balance >= 0) {
                float edge = 72 + 936 * balance;
                p.setColor((muted & 0x00ffffff) | 0x5c000000);
                c.drawRoundRect(72, 984, 1008, 1000, 8, 8, p);
                p.setColor(ink);
                if (balance > 0) c.drawRoundRect(72, 984, edge, 1000, 8, 8, p);
            }
            details(c, p);
            line(c, p, "NexoGram", 1280, 42, 400, ink, false);
            line(c, p, "Итоги чата", 1280, 38, 448, muted, true);
        }

        private void title(Canvas c, TextPaint p) {
            p.setTypeface(medium);
            p.setLetterSpacing(0);
            p.setTextSize(48);
            if (p.measureText(title) <= 936) {
                line(c, p, title, 248, 56, 936, ink, false);
                return;
            }
            p.setTextSize(42);
            int split = breakAt(title, p.breakText(title, true, 932, null));
            String rest = title.substring(split).trim();
            if (p.measureText(rest) <= 936) {
                line(c, p, title.substring(0, split).trim(), 232, 42, 936, ink, false);
                line(c, p, rest, 288, 42, 936, ink, false);
            } else {
                rest = title;
                for (int i = 0; i < 3 && !rest.isEmpty(); i++) {
                    p.setTextSize(36);
                    int end = i == 2 ? rest.length() : breakAt(rest, p.breakText(rest, true, 932, null));
                    line(c, p, rest.substring(0, end).trim(), 216 + i * 48, 36, 936, ink, false);
                    rest = rest.substring(end).trim();
                }
            }
        }

        private void details(Canvas c, TextPaint p) {
            p.setTypeface(medium);
            p.setLetterSpacing(0);
            p.setTextSize(42);
            float a = p.measureText(left), b = p.measureText(right);
            if (a + b <= 904) {
                int width = Math.round(a) + 4;
                line(c, p, left, 1172, 42, width, muted, false);
                line(c, p, right, 1172, 46, 912 - width, ink, true);
            } else if (b * 34 / 42 <= 936) {
                line(c, p, left, 1136, 36, 936, muted, false);
                line(c, p, right, 1200, 46, 936, ink, false);
            } else {
                p.setTextSize(36);
                int split = breakAt(right, p.breakText(right, true, 932, null));
                line(c, p, left, 1128, 36, 936, muted, false);
                line(c, p, right.substring(0, split).trim(), 1176, 36, 936, ink, false);
                line(c, p, right.substring(split).trim(), 1224, 36, 936, ink, false);
            }
        }

        private void line(Canvas canvas, TextPaint p, String raw, int y, int size,
                          int width, int color, boolean end) {
            String text = raw == null ? "" : raw.replace('\n', ' ').replace('\r', ' ');
            p.setColor(color);
            p.setTextAlign(end ? Paint.Align.RIGHT : Paint.Align.LEFT);
            p.setTypeface(size > 100 ? display : medium);
            p.setLetterSpacing(size > 100 ? -.037f : size == 38 ? .045f : -.012f);
            p.setTextSize(size);
            float measured = p.measureText(text);
            if (measured > width) {
                p.setTextSize(Math.max(34, size * (width - 4f) / measured));
                text = TextUtils.ellipsize(text, p, width, TextUtils.TruncateAt.END).toString();
            }
            canvas.drawText(text, end ? 1008 : 72, y, p);
        }
    }

    private static final class Chart {
        final float[] bars;
        final String[] ticks;
        final int peak;

        Chart(int[] values, String[] ticks) {
            bars = heights(values);
            peak = peak(values);
            this.ticks = ticks;
        }

        static Chart of(int kind, ChatReport r) {
            if (kind == KIND_HOURS) {
                String[] hours = new String[24];
                for (int h : new int[]{0,6,12,18,23}) hours[h] = String.format(Locale.ROOT, "%02d", h);
                return new Chart(r.hours, hours);
            }
            if (kind == KIND_WEEKDAYS) {
                return new Chart(r.weekdays, new String[]{"Пн","Вт","Ср","Чт","Пт","Сб","Вс"});
            }
            if (kind == KIND_MONTHS) {
                int[] counts = new int[r.monthlyTrend.size()];
                String[] months = new String[counts.length];
                for (int i = 0; i < counts.length; i++) {
                    CountItem month = r.monthlyTrend.get(i);
                    counts[i] = month.count;
                    String date = NexogramStarsStatsMath.monthLabel(month.label);
                    months[i] = date.isEmpty() ? "" : date.substring(0, 3);
                }
                return new Chart(counts, months);
            }
            return null;
        }

        void draw(Canvas c, TextPaint p, Typeface face, int ink, int muted) {
            float step = 936f / bars.length, half = Math.min(24, step * .31f);
            p.setTypeface(face);
            p.setTextSize(34);
            p.setTextAlign(Paint.Align.CENTER);
            p.setLetterSpacing(0);
            for (int i = 0; i < bars.length; i++) {
                float center = 72 + (i + .5f) * step;
                p.setColor(i == peak ? ink : (muted & 0x00ffffff) | 0x99000000);
                float height = bars[i] <= 0 ? 2 : Math.max(8, bars[i] * 120);
                c.drawRoundRect(center - half, 976 - height, center + half, 976, 8, 8, p);
                if (ticks[i] != null) {
                    p.setColor(i == peak ? ink : muted);
                    c.drawText(ticks[i], center, 1032, p);
                }
            }
        }
    }

    // Bundled static paths use Lottie in/out tangents relative to each vertex.
    private static Path silhouette(NexogramDesign.Shape shape, boolean compact) {
        Path path = new Path();
        try {
            JSONObject data = new JSONObject(AndroidUtilities.readRes(NexogramExpressive.shapeRawRes(shape)))
                    .getJSONArray("layers").getJSONObject(0).getJSONArray("shapes").getJSONObject(0)
                    .getJSONArray("it").getJSONObject(0).getJSONObject("ks").getJSONObject("k");
            JSONArray v = data.getJSONArray("v"), in = data.getJSONArray("i"), out = data.getJSONArray("o");
            path.moveTo(x(v,0), y(v,0));
            for (int i = 0; i < v.length(); i++) {
                int j = (i + 1) % v.length();
                path.cubicTo(x(v,i)+x(out,i), y(v,i)+y(out,i), x(v,j)+x(in,j), y(v,j)+y(in,j), x(v,j), y(v,j));
            }
            path.close();
            RectF bounds = new RectF();
            path.computeBounds(bounds, true);
            Matrix transform = new Matrix();
            transform.setRectToRect(bounds, compact ? new RectF(440, 220, 1168, 844) : new RectF(368, 296, 1168, 1032), Matrix.ScaleToFit.CENTER);
            path.transform(transform);
        } catch (Exception error) {
            path.reset();
            path.addCircle(768, 664, 352, Path.Direction.CW);
        }
        return path;
    }

    private static float x(JSONArray a, int i) throws Exception { return (float) a.getJSONArray(i).getDouble(0); }
    private static float y(JSONArray a, int i) throws Exception { return (float) a.getJSONArray(i).getDouble(1); }
}
