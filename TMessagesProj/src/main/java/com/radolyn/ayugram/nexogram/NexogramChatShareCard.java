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
    private static final Typeface DISPLAY = Typeface.create("sans-serif-black", Typeface.NORMAL);
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final String[] DAYS = {"Понедельник","Вторник","Среда","Четверг","Пятница","Суббота","Воскресенье"};
    private static final NexogramDesign.Shape[] SHAPES = {NexogramDesign.Shape.GEM, NexogramDesign.Shape.ARCH,
            NexogramDesign.Shape.CLOVER_8, NexogramDesign.Shape.FLOWER, NexogramDesign.Shape.COOKIE_6};

    private NexogramChatShareCard() {}

    public static void shareAsPng(Context context, ChatReport report, boolean dark) {
        if (context == null || report == null) return;
        NexogramPng.export(context, "NexoChat", false, () -> render(report, dark));
    }

    public static Bitmap render(ChatReport r, boolean dark) {
        return new Poster(r, new SlideMeta(KIND_INTRO, "ИТОГИ ЧАТА"), 0, 1).bitmap();
    }

    private static String number(long value) {
        return String.format(Locale.US, "%,d", value).replace(',', ' ');
    }

    private static CountItem first(List<CountItem> items) {
        return items == null || items.isEmpty() ? null : items.get(0);
    }

    private static String reply(int count, long seconds) {
        return count == 0 ? "Нет данных" : duration(seconds);
    }

    static final class Poster {
        final String title, label, value, caption, left, right, counter;
        final int kind;
        private final Path shape;
        private final LinearGradient background;

        Poster(ChatReport r, SlideMeta slide, int index, int total) {
            kind = slide.kind;
            title = TextUtils.isEmpty(r.title) ? "Чат" : r.title;
            label = slide.eyebrow;
            counter = total > 1 ? formatSlideCounter(index, total) : "NEXOGRAM";
            shape = silhouette(SHAPES[kind % SHAPES.length]);
            background = new LinearGradient(0, 0, WIDTH, HEIGHT, tone(kind, 0), tone(kind, 1), Shader.TileMode.CLAMP);
            switch (kind) {
                case KIND_BALANCE:
                    value = Math.round(100.0 * r.myCount / Math.max(1, r.totalMsgs)) + "%";
                    caption = "Ваша доля сообщений";
                    left = "Вы";
                    right = number(r.myCount) + " из " + number(r.totalMsgs);
                    break;
                case KIND_REPLIES:
                    boolean mine = r.myReplySamples > 0;
                    value = duration(mine ? r.myReplyMedSec : r.otherReplyMedSec);
                    caption = mine ? "Ваш ответ · медиана" : "Ответ собеседника · медиана";
                    left = mine ? "Собеседник" : "Вы";
                    right = mine ? reply(r.otherReplySamples, r.otherReplyMedSec) : "Нет данных";
                    break;
                case KIND_STYLE:
                    value = number(r.myQuestions + r.otherQuestions);
                    caption = "Вопросов в переписке";
                    left = "Вы начали диалог";
                    right = number(r.myStarts) + " раз";
                    break;
                case KIND_STREAK:
                    value = number(r.maxStreakDays);
                    caption = "Дней подряд на связи";
                    left = "Самая долгая пауза";
                    right = duration(r.maxPauseSec);
                    break;
                case KIND_HOURS:
                    int hour = peak(r.hours);
                    value = String.format(Locale.ROOT, "%02d:00", hour);
                    caption = "Самый активный час";
                    left = "Сообщений за этот час";
                    right = number(r.hours[hour]);
                    break;
                case KIND_WEEKDAYS:
                    int day = peak(r.weekdays);
                    value = number(r.weekdays[day]);
                    caption = "Сообщений · " + DAYS[day].toLowerCase(Locale.ROOT);
                    left = "Доля переписки";
                    right = Math.round(100.0 * r.weekdays[day] / Math.max(1, r.totalMsgs)) + "%";
                    break;
                case KIND_MONTHS:
                    CountItem best = r.monthlyTrend.get(0);
                    for (CountItem month : r.monthlyTrend) if (month.count > best.count) best = month;
                    value = number(best.count);
                    caption = "Сообщений за лучший месяц";
                    left = "Пик активности";
                    right = NexogramStarsStatsMath.monthLabel(best.label);
                    break;
                case KIND_TOP:
                    CountItem item = first(r.topWords);
                    if (item == null) item = first(r.myTopPhrases);
                    if (item == null) item = first(r.otherTopPhrases);
                    if (item != null) {
                        value = number(item.count);
                        caption = "Повторений в переписке";
                        left = "Чаще всего";
                        right = item.label;
                    } else if (r.longestLen > 0) {
                        value = number(r.longestLen);
                        caption = "Знаков в одном сообщении";
                        left = "Самое длинное";
                        right = r.longestDate;
                    } else {
                        int media = 0;
                        for (int i = 1; i < r.myMedia.length; i++) media += r.myMedia[i] + r.otherMedia[i];
                        value = number(media);
                        caption = "Медиа и вложения";
                        left = "Всего сообщений";
                        right = number(r.totalMsgs);
                    }
                    break;
                case KIND_OUTRO:
                    value = number(r.totalActiveDays);
                    caption = "Дней с сообщениями";
                    left = describePace(r.nightMsgs, r.totalMsgs, r.maxStreakDays);
                    right = number(r.totalMsgs) + " сообщ.";
                    break;
                default:
                    value = number(r.totalMsgs);
                    caption = "Сообщений в чате";
                    left = "Дней на связи";
                    right = number(r.totalActiveDays);
            }
        }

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
            p.setColor(tone(kind, 2));
            c.drawPath(shape, p);
            int ink = tone(kind, 3), muted = tone(kind, 4);
            p.setColor(muted);
            p.setStrokeWidth(1);
            c.drawLine(72, 152, 1008, 152, p);
            c.drawLine(72, 1064, 1008, 1064, p);
            line(c, p, label, 104, 35, 680, muted, false);
            line(c, p, counter, 104, 35, 240, muted, true);
            line(c, p, title, 248, 56, 936, ink, false);
            line(c, p, value, 768, 384, 928, ink, false);
            line(c, p, caption, 896, 64, 936, ink, false);
            line(c, p, left, 1152, 42, 500, muted, false);
            line(c, p, right, 1152, 46, 408, ink, true);
            line(c, p, "NexoGram", 1280, 40, 400, ink, false);
            line(c, p, "Итоги чата", 1280, 36, 448, muted, true);
        }

        private static void line(Canvas canvas, TextPaint p, String raw, int y, int size,
                                 int width, int color, boolean end) {
            String text = raw == null ? "" : raw.replace('\n', ' ').replace('\r', ' ');
            p.setColor(color);
            p.setTextAlign(end ? Paint.Align.RIGHT : Paint.Align.LEFT);
            p.setTypeface(size > 100 ? DISPLAY : MEDIUM);
            p.setLetterSpacing(size > 100 ? -.055f : size == 35 ? .065f : -.012f);
            p.setTextSize(size);
            if (p.measureText(text) > width) {
                p.setTextSize(Math.max(34, size * (width - 4f) / p.measureText(text)));
                text = TextUtils.ellipsize(text, p, width, TextUtils.TruncateAt.END).toString();
            }
            canvas.drawText(text, end ? 1008 : 72, y, p);
        }
    }

    // Bundled static paths use Lottie in/out tangents relative to each vertex.
    private static Path silhouette(NexogramDesign.Shape shape) {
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
            transform.setRectToRect(bounds, new RectF(368, 296, 1168, 1032), Matrix.ScaleToFit.CENTER);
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
