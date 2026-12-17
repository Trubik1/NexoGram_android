package com.radolyn.ayugram.nexogram;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NexogramChatAiHelper {

    public static void openChatAnalysis(
            BaseFragment fragment,
            int currentAccount,
            long dialogId,
            String peerTitle,
            ArrayList<MessageObject> loadedMessages
    ) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        Context ctx = fragment.getParentActivity();
        NexogramCloudClient cloud = NexogramCloudClient.getInstance(ctx);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setBackgroundColor(Color.parseColor("#0E1621"));

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int p16 = AndroidUtilities.dp(16);
        root.setPadding(p16, p16, p16, p16);
        scroll.addView(root);

        TextView titleTv = new TextView(ctx);
        titleTv.setText("ИИ-аналитика: " + (peerTitle != null ? peerTitle : "Чат"));
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(titleTv);

        TextView statusTv = new TextView(ctx);
        statusTv.setText("Выберите глубину анализа и нажмите «Запустить»");
        statusTv.setTextColor(Color.parseColor("#8BA0BC"));
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        statusTv.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(12));
        root.addView(statusTv);

        final int[] limitHolder = new int[]{500};
        LinearLayout depthRow = new LinearLayout(ctx);
        depthRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int cnt : new int[]{100, 500, 1000}) {
            Button b = new Button(ctx);
            b.setText(String.valueOf(cnt));
            b.setTextColor(Color.WHITE);
            b.setAllCaps(false);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(AndroidUtilities.dp(10));
            bg.setColor(cnt == 500 ? Color.parseColor("#0A95FF") : Color.parseColor("#1C2736"));
            b.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, AndroidUtilities.dp(38), 1f);
            lp.setMargins(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), 0);
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                limitHolder[0] = cnt;
                for (int i = 0; i < depthRow.getChildCount(); i++) {
                    View child = depthRow.getChildAt(i);
                    GradientDrawable d = new GradientDrawable();
                    d.setCornerRadius(AndroidUtilities.dp(10));
                    d.setColor(child == v ? Color.parseColor("#0A95FF") : Color.parseColor("#1C2736"));
                    child.setBackground(d);
                }
            });
            depthRow.addView(b);
        }
        root.addView(depthRow);

        Button runBtn = new Button(ctx);
        runBtn.setText("Запустить ИИ-анализ");
        runBtn.setTextColor(Color.WHITE);
        runBtn.setAllCaps(false);
        NexogramM3Ui.attachButtonMorph(runBtn, Color.parseColor("#0A95FF"), 0, 0, 24, 10);
        LinearLayout.LayoutParams runLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(46));
        runLp.setMargins(0, AndroidUtilities.dp(10), 0, AndroidUtilities.dp(10));
        runBtn.setLayoutParams(runLp);
        root.addView(runBtn);

        NexogramM3Ui.WavyProgressView aiWave = new NexogramM3Ui.WavyProgressView(
                ctx, Color.parseColor("#60B8FF"), Color.parseColor("#243447"));
        aiWave.setIndeterminate(true);
        aiWave.setVisibility(View.GONE);
        LinearLayout.LayoutParams waveLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(22));
        waveLp.setMargins(0, 0, 0, AndroidUtilities.dp(8));
        aiWave.setLayoutParams(waveLp);
        root.addView(aiWave);

        LinearLayout resultsContainer = new LinearLayout(ctx);
        resultsContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(resultsContainer);

        final JSONArray conversation = new JSONArray();
        final String[] sysPromptHolder = new String[]{""};
        final String[] fullReportHolder = new String[]{""};

        runBtn.setOnClickListener(v -> {
            if (TextUtils.isEmpty(cloud.getAuthToken()) || TextUtils.isEmpty(cloud.getAiApiKey())) {
                Toast.makeText(ctx, "Укажите Sync Token и AI API-ключ в Настройках Nexogram", Toast.LENGTH_LONG).show();
                return;
            }
            resultsContainer.removeAllViews();
            aiWave.setVisibility(View.VISIBLE);
            aiWave.setActive(true);
            statusTv.setText("Сбор статистики по загруженным сообщениям...");
            runBtn.setEnabled(false);

            List<MessageObject> msgs = new ArrayList<>();
            if (loadedMessages != null) {
                for (MessageObject mo : loadedMessages) {
                    if (mo == null || mo.messageOwner == null || TextUtils.isEmpty(mo.messageOwner.message)) continue;
                    msgs.add(mo);
                    if (msgs.size() >= limitHolder[0]) break;
                }
            }
            Collections.reverse(msgs);

            int myCount = 0;
            int otherCount = 0;
            long myChars = 0;
            long otherChars = 0;
            int[] hours = new int[24];
            Map<String, Integer> phraseCounts = new HashMap<>();
            Pattern urlPattern = Pattern.compile("https?://\\S+|www\\.\\S+|t\\.me/\\S+", Pattern.CASE_INSENSITIVE);
            SimpleDateFormat sdf = new SimpleDateFormat("dd.MM HH:mm", Locale.getDefault());
            StringBuilder digest = new StringBuilder();

            for (MessageObject mo : msgs) {
                String txt = mo.messageOwner.message.trim();
                String clean = urlPattern.matcher(txt).replaceAll(" ").replaceAll("\\s+", " ").trim();
                boolean out = mo.isOutOwner();
                if (out) {
                    myCount++;
                    myChars += clean.length();
                    if (!clean.isEmpty() && clean.length() <= 46) {
                        String key = clean.toLowerCase(Locale.ROOT);
                        phraseCounts.put(key, phraseCounts.getOrDefault(key, 0) + 1);
                    }
                } else {
                    otherCount++;
                    otherChars += clean.length();
                }
                long dateMs = (long) mo.messageOwner.date * 1000L;
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(dateMs);
                hours[cal.get(Calendar.HOUR_OF_DAY)]++;

                if (digest.length() < 11000) {
                    String sender = out ? "Вы" : (peerTitle != null ? peerTitle : "Собеседник");
                    digest.append("[").append(sdf.format(new Date(dateMs))).append("] ")
                            .append(sender).append(": ").append(txt).append("\n");
                }
            }

            int total = Math.max(1, msgs.size());
            int myPct = Math.round(myCount * 100f / total);
            int otherPct = 100 - myPct;

            // Card 1: Donut/Balance bar
            LinearLayout balanceCard = makeCard(ctx, "#162130", "#26384F");
            balanceCard.addView(makeLabel(ctx, "Баланс общения (" + msgs.size() + " сообщ.)", 14, true, "#FFFFFF"));
            balanceCard.addView(makeLabel(ctx,
                    "Ты: " + myCount + " (" + myPct + "%)  ·  " + (peerTitle != null ? peerTitle : "Собеседник") + ": " + otherCount + " (" + otherPct + "%)",
                    12, false, "#CBD5E1"));
            View balanceBar = new View(ctx) {
                @Override
                protected void onDraw(Canvas canvas) {
                    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                    float w = getWidth();
                    float h = getHeight();
                    p.setColor(Color.parseColor("#A855F7"));
                    canvas.drawRoundRect(new RectF(0, 0, w, h), h / 2f, h / 2f, p);
                    p.setColor(Color.parseColor("#0A95FF"));
                    canvas.drawRoundRect(new RectF(0, 0, w * (myPct / 100f), h), h / 2f, h / 2f, p);
                }
            };
            LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(10));
            bbLp.setMargins(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(4));
            balanceBar.setLayoutParams(bbLp);
            balanceCard.addView(balanceBar);
            resultsContainer.addView(balanceCard);

            // Card 2: Top phrases
            List<Map.Entry<String, Integer>> topPhrases = new ArrayList<>(phraseCounts.entrySet());
            topPhrases.sort((a, b) -> b.getValue().compareTo(a.getValue()));
            if (!topPhrases.isEmpty()) {
                LinearLayout phraseCard = makeCard(ctx, "#162130", "#26384F");
                phraseCard.addView(makeLabel(ctx, "Твои самые частые сообщения", 14, true, "#FFFFFF"));
                int maxCnt = topPhrases.get(0).getValue();
                for (int i = 0; i < Math.min(5, topPhrases.size()); i++) {
                    Map.Entry<String, Integer> e = topPhrases.get(i);
                    phraseCard.addView(makeLabel(ctx, "«" + e.getKey() + "» — " + e.getValue() + "×", 12, false, "#E2E8F0"));
                    final float ratio = e.getValue() / (float) Math.max(1, maxCnt);
                    View bar = new View(ctx) {
                        @Override
                        protected void onDraw(Canvas canvas) {
                            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                            p.setColor(Color.parseColor("#243447"));
                            canvas.drawRoundRect(new RectF(0, 0, getWidth(), getHeight()), 6, 6, p);
                            p.setColor(Color.parseColor("#38BDF8"));
                            canvas.drawRoundRect(new RectF(0, 0, getWidth() * ratio, getHeight()), 6, 6, p);
                        }
                    };
                    LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(6));
                    blp.setMargins(0, AndroidUtilities.dp(2), 0, AndroidUtilities.dp(6));
                    bar.setLayoutParams(blp);
                    phraseCard.addView(bar);
                }
                resultsContainer.addView(phraseCard);
            }

            // Card 3: Hours chart
            LinearLayout hourCard = makeCard(ctx, "#162130", "#26384F");
            hourCard.addView(makeLabel(ctx, "Активность по часам (00:00 — 23:00)", 14, true, "#FFFFFF"));
            View hourView = new View(ctx) {
                @Override
                protected void onDraw(Canvas canvas) {
                    int maxH = 1;
                    for (int hVal : hours) if (hVal > maxH) maxH = hVal;
                    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                    float w = getWidth();
                    float h = getHeight();
                    float step = w / 24f;
                    float bw = Math.max(4f, step - 4f);
                    for (int i = 0; i < 24; i++) {
                        float ratio = hours[i] / (float) maxH;
                        float bh = Math.max(4f, ratio * (h - 8));
                        p.setColor(hours[i] == maxH ? Color.parseColor("#0A95FF") : Color.parseColor("#255685"));
                        canvas.drawRoundRect(new RectF(i * step + 2, h - bh, i * step + 2 + bw, h), 4, 4, p);
                    }
                }
            };
            LinearLayout.LayoutParams hvLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, AndroidUtilities.dp(74));
            hvLp.setMargins(0, AndroidUtilities.dp(8), 0, 0);
            hourView.setLayoutParams(hvLp);
            hourCard.addView(hourView);
            resultsContainer.addView(hourCard);

            statusTv.setText("Графики построены. ИИ формирует портрет...");

            String pName = peerTitle != null ? peerTitle : "Собеседник";
            sysPromptHolder[0] = "Ты психолог-аналитик переписок. По фрагменту чата с «" + pName + "» ответь строго в 3 коротких раздела с тегами:\n"
                    + "[ЛИЧНОСТЬ]\nОпиши тип личности и стиль общения автора («Вы»), манеру речи и эмоции (3-4 предложения).\n"
                    + "[СОБЕСЕДНИК]\nОпиши стиль общения собеседника (" + pName + "), характер и отношение (3-4 предложения).\n"
                    + "[ДИНАМИКА]\nГлавные темы, кто задаёт тон и общая динамика общения (2-3 предложения).";

            try {
                while (conversation.length() > 0) conversation.remove(0);
                JSONObject userMsg = new JSONObject();
                userMsg.put("role", "user");
                userMsg.put("content", "Сообщений: " + msgs.size() + " (Ты: " + myCount + ", " + pName + ": " + otherCount + ").\nПереписка:\n" + digest);
                conversation.put(userMsg);
            } catch (Exception ignored) {}

            new Thread(() -> {
                JSONObject resp = cloud.analyzeChatAi(sysPromptHolder[0], conversation);
                AndroidUtilities.runOnUIThread(() -> {
                    runBtn.setEnabled(true);
                    aiWave.setActive(false);
                    aiWave.setVisibility(View.GONE);
                    if (!resp.optBoolean("ok", false)) {
                        String err = resp.optString("error", "Ошибка ИИ");
                        statusTv.setText("Ошибка: " + err);
                        return;
                    }
                    String reply = resp.optString("reply", "");
                    try {
                        JSONObject aMsg = new JSONObject();
                        aMsg.put("role", "assistant");
                        aMsg.put("content", reply);
                        conversation.put(aMsg);
                    } catch (Exception ignored) {}

                    statusTv.setText("Готово · Проанализировано " + msgs.size() + " сообщений");
                    fullReportHolder[0] = reply;

                    renderAiCards(ctx, resultsContainer, reply);

                    // Mini-chat question field
                    EditText qInput = new EditText(ctx);
                    qInput.setHint("Задать вопрос по этой переписке...");
                    qInput.setTextColor(Color.WHITE);
                    qInput.setHintTextColor(Color.parseColor("#64748B"));
                    resultsContainer.addView(qInput);

                    Button askBtn = new Button(ctx);
                    askBtn.setText("Спросить ИИ");
                    askBtn.setTextColor(Color.WHITE);
                    askBtn.setAllCaps(false);
                    NexogramM3Ui.attachButtonMorph(askBtn, Color.parseColor("#0A95FF"), 0, 0, 22, 10);
                    resultsContainer.addView(askBtn);

                    askBtn.setOnClickListener(av -> {
                        String q = qInput.getText().toString().trim();
                        if (TextUtils.isEmpty(q)) return;
                        qInput.setText("");
                        askBtn.setEnabled(false);
                        try {
                            JSONObject um = new JSONObject();
                            um.put("role", "user");
                            um.put("content", q);
                            conversation.put(um);
                        } catch (Exception ignored) {}
                        new Thread(() -> {
                            JSONObject r2 = cloud.analyzeChatAi(sysPromptHolder[0], conversation);
                            AndroidUtilities.runOnUIThread(() -> {
                                askBtn.setEnabled(true);
                                if (r2.optBoolean("ok", false)) {
                                    String rep2 = r2.optString("reply", "");
                                    LinearLayout ansCard = makeCard(ctx, "#162A38", "#0A95FF");
                                    ansCard.addView(makeLabel(ctx, "Вопрос: " + q, 13, true, "#60B8FF"));
                                    ansCard.addView(makeLabel(ctx, rep2, 13, false, "#E2E8F0"));
                                    resultsContainer.addView(ansCard);
                                } else {
                                    Toast.makeText(ctx, r2.optString("error", "Ошибка"), Toast.LENGTH_SHORT).show();
                                }
                            });
                        }).start();
                    });
                });
            }).start();
        });

        new AlertDialog.Builder(ctx)
                .setView(scroll)
                .setPositiveButton("Закрыть", null)
                .setNeutralButton("Копировать", (d, w) -> {
                    if (!TextUtils.isEmpty(fullReportHolder[0])) {
                        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("Nexogram AI", fullReportHolder[0]));
                            Toast.makeText(ctx, "Скопировано", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .show();
    }

    private static void renderAiCards(Context ctx, LinearLayout container, String raw) {
        int pIdx = raw.indexOf("[ЛИЧНОСТЬ]");
        int sIdx = raw.indexOf("[СОБЕСЕДНИК]");
        int dIdx = raw.indexOf("[ДИНАМИКА]");
        if (pIdx != -1 && sIdx != -1 && dIdx != -1 && pIdx < sIdx && sIdx < dIdx) {
            String pTxt = raw.substring(pIdx + 10, sIdx).trim();
            String sTxt = raw.substring(sIdx + 12, dIdx).trim();
            String dTxt = raw.substring(dIdx + 10).trim();

            LinearLayout c1 = makeCard(ctx, "#112238", "#0A95FF");
            c1.addView(makeLabel(ctx, "🧠 Твой тип личности", 14, true, "#60B8FF"));
            c1.addView(makeLabel(ctx, pTxt, 13, false, "#E2E8F0"));
            container.addView(c1);

            LinearLayout c2 = makeCard(ctx, "#0F2924", "#10B981");
            c2.addView(makeLabel(ctx, "👤 Профиль собеседника", 14, true, "#34D399"));
            c2.addView(makeLabel(ctx, sTxt, 13, false, "#E2E8F0"));
            container.addView(c2);

            LinearLayout c3 = makeCard(ctx, "#2B2212", "#F59E0B");
            c3.addView(makeLabel(ctx, "⚡ Динамика и темы", 14, true, "#FBBF24"));
            c3.addView(makeLabel(ctx, dTxt, 13, false, "#E2E8F0"));
            container.addView(c3);
        } else {
            LinearLayout c = makeCard(ctx, "#112238", "#0A95FF");
            c.addView(makeLabel(ctx, "Разбор ИИ", 14, true, "#60B8FF"));
            c.addView(makeLabel(ctx, raw.trim(), 13, false, "#E2E8F0"));
            container.addView(c);
        }
    }

    private static LinearLayout makeCard(Context ctx, String bgHex, String strokeHex) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(14);
        card.setPadding(pad, pad, pad, pad);
        NexogramM3Ui.applyLiquidGlassCard(card, Color.parseColor(bgHex), Color.parseColor(strokeHex), 20);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, AndroidUtilities.dp(10));
        card.setLayoutParams(lp);
        return card;
    }

    private static TextView makeLabel(Context ctx, String text, int sp, boolean bold, String colorHex) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(Color.parseColor(colorHex));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sp);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, AndroidUtilities.dp(4));
        return tv;
    }

    public static void summarizeUnread(BaseFragment fragment, String peerTitle, ArrayList<MessageObject> loadedMessages) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        Context ctx = fragment.getParentActivity();
        NexogramCloudClient cloud = NexogramCloudClient.getInstance(ctx);
        if (TextUtils.isEmpty(cloud.getAiApiKey())) {
            String fallback = NexogramConfig.getAiApiKey();
            if (!TextUtils.isEmpty(fallback)) {
                cloud.setAiApiKey(fallback);
                cloud.setAiProvider(NexogramConfig.getAiProvider());
            }
        }
        AlertDialog dlg = new AlertDialog.Builder(ctx)
                .setTitle("ИИ-сводка: " + (peerTitle != null ? peerTitle : "Чат"))
                .setMessage("Анализирую последние сообщения...")
                .setPositiveButton("Закрыть", null)
                .create();
        dlg.show();

        new Thread(() -> {
            try {
                JSONArray arr = new JSONArray();
                if (loadedMessages != null) {
                    int lim = Math.min(80, loadedMessages.size());
                    for (int i = lim - 1; i >= 0; i--) {
                        MessageObject mo = loadedMessages.get(i);
                        if (mo == null || mo.messageText == null) continue;
                        String txt = mo.messageText.toString().trim();
                        if (txt.isEmpty()) continue;
                        JSONObject o = new JSONObject();
                        o.put("sender", mo.isOutOwner() ? "Я" : "Собеседник");
                        o.put("text", txt.length() > 300 ? txt.substring(0, 300) : txt);
                        arr.put(o);
                    }
                }
                if (arr.length() == 0) {
                    AndroidUtilities.runOnUIThread(() -> dlg.setMessage("Нет текстовых сообщений для сводки."));
                    return;
                }
                String sys = "Ты помощник в мессенджере. Кратко перескажи суть переписки на русском языке в виде 4–5 чётких пунктов (без воды, только факты, договорённости и вопросы).";
                JSONObject res = cloud.analyzeChatAi(sys, arr);
                String out = res.optBoolean("ok", false)
                        ? res.optString("text", "Пустой ответ от ИИ")
                        : ("Ошибка ИИ: " + res.optString("error", "неизвестно"));
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        dlg.setMessage(out.trim());
                    } catch (Throwable ignored) {
                    }
                });
            } catch (Throwable t) {
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        dlg.setMessage("Ошибка: " + t.getMessage());
                    } catch (Throwable ignored) {
                    }
                });
            }
        }, "NexogramAiSummary").start();
    }

    public static void showQuickAutoReplyDialog(Context ctx, long dialogId, String peerTitle) {
        if (ctx == null) return;
        NexogramCloudClient cloud = NexogramCloudClient.getInstance(ctx);
        if (!cloud.isConfigured()) {
            Toast.makeText(ctx, "Сначала настройте URL и токен облака в Настройках Nexogram", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(18);
        box.setPadding(pad, AndroidUtilities.dp(10), pad, AndroidUtilities.dp(4));

        EditText kwIn = new EditText(ctx);
        kwIn.setHint("Ключевые слова (напр. сладких снов; пусто = любое)");
        EditText replyIn = new EditText(ctx);
        replyIn.setHint("Текст ответа (напр. И тебе сладких снов)");

        android.widget.CheckBox oneShotCb = new android.widget.CheckBox(ctx);
        oneShotCb.setText("Одноразовый (1 раз и выключить)");
        oneShotCb.setChecked(true);

        android.widget.Spinner ttlSpin = new android.widget.Spinner(ctx);
        android.widget.ArrayAdapter<String> ttlAd = new android.widget.ArrayAdapter<>(
                ctx, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"На 12 часов", "На 24 часа", "Без срока"}
        );
        ttlSpin.setAdapter(ttlAd);
        ttlSpin.setSelection(1);

        box.addView(kwIn);
        box.addView(replyIn);
        box.addView(oneShotCb);
        box.addView(ttlSpin);

        new AlertDialog.Builder(ctx)
                .setTitle("Триггер 24/7 для: " + (peerTitle != null ? peerTitle : "чат"))
                .setView(box)
                .setPositiveButton("Сохранить", (d, w) -> {
                    String reply = replyIn.getText().toString().trim();
                    if (reply.isEmpty()) {
                        Toast.makeText(ctx, "Введите текст ответа", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String kw = kwIn.getText().toString().trim();
                    boolean oneShot = oneShotCb.isChecked();
                    int pos = ttlSpin.getSelectedItemPosition();
                    int ttlH = pos == 0 ? 12 : (pos == 1 ? 24 : 0);
                    new Thread(() -> {
                        boolean ok = cloud.createAutoReply(dialogId, peerTitle != null ? peerTitle : "", kw, reply, oneShot, false, ttlH);
                        AndroidUtilities.runOnUIThread(() -> Toast.makeText(
                                ctx,
                                ok ? "Автоответ 24/7 создан!" : "Ошибка создания автоответа",
                                Toast.LENGTH_SHORT
                        ).show());
                    }).start();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }
}
