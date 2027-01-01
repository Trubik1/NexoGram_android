package com.radolyn.ayugram.nexogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Telegram 13.3-style "Расшифровка звука" settings sheet matching the user's reference screenshots.
 */
public final class NexogramDictationSettingsSheet {

    private static final String[][] LANG_PACKS = new String[][]{
            {"auto", "Автоопределение", ""},
            {"en", "Английский", "31,9 MB"},
            {"ru", "Русский", "31,9 MB"},
            {"uk", "Украинский", "31,9 MB"},
            {"be", "Белорусский", "35,1 MB"}
    };

    private NexogramDictationSettingsSheet() {
    }

    public static void show(Context ctx, Theme.ResourcesProvider resourcesProvider, Runnable onChanged) {
        if (ctx == null) return;
        final boolean dark = Theme.isCurrentThemeDark();
        final int bg = dark ? 0xFF0E1621 : 0xFFF2F4F7;
        final int card = dark ? 0xFF17212B : 0xFFFFFFFF;
        final int stroke = dark ? 0x1AFFFFFF : 0x14000000;
        final int textPri = dark ? 0xFFFFFFFF : 0xFF111827;
        final int textSec = dark ? 0xFF8E9FB2 : 0xFF6B7280;
        final NexogramDesign design = NexogramConfig.getDesign();
        final int rawAccent = design.color(NexogramDesign.Slot.VOICE,
                design.color(NexogramDesign.Slot.ACCENT, 0xFF2EA6FF));
        final int accent = NexogramDesign.readable(rawAccent, card, 3.6);
        final int divider = dark ? 0x18FFFFFF : 0x12000000;

        BottomSheet sheet = new BottomSheet(ctx, false, resourcesProvider);
        sheet.setBackgroundColor(bg);
        sheet.fixNavigationBar(bg);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setBackgroundColor(bg);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(14), dp(16), dp(22));
        scroll.addView(root);

        // Hero Material Expressive voice badge + title
        android.widget.FrameLayout heroBadge = NexogramExpressive.animatedBadge(
                ctx, NexogramConfig.getExpressiveShape(), 52,
                ColorUtils.setAlphaComponent(accent, dark ? 48 : 30),
                R.raw.nexogram_me_voice, 30, accent);
        LinearLayout.LayoutParams hbLp = LayoutHelper.createLinear(52, 52, Gravity.CENTER_HORIZONTAL, 0, 2, 0, 10);
        root.addView(heroBadge, hbLp);

        TextView title = makeTv(ctx, "Расшифровка звука", 20, true, textPri);
        title.setGravity(Gravity.CENTER);
        root.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // 1. Info card (Dictation / Subtitles / Privacy + "Подробнее >")
        LinearLayout infoCard = makeCard(ctx, card, stroke);
        addInfoRow(ctx, infoCard, R.drawable.input_mic, "Диктовка",
                "Голосовой ввод сообщения и отправка текстом.", textPri, textSec);
        addInfoRow(ctx, infoCard, R.drawable.msg_translate, "Субтитры",
                "Локальная расшифровка голосовых и кружков.", textPri, textSec);
        LinearLayout privacyRow = addInfoRow(ctx, infoCard, R.drawable.ic_lock_white, "Полная конфиденциальность",
                "Все данные обрабатываются на устройстве. Подробнее >", textPri, textSec);
        privacyRow.setOnClickListener(v -> showPrivacySheet(ctx, resourcesProvider));
        root.addView(infoCard, cardLp(12));

        // 2. Toggle: Live transcription while recording
        LinearLayout liveCard = makeCard(ctx, card, stroke);
        Switch liveSwitch = addToggleRow(ctx, liveCard, "Расшифровка во время записи",
                NexogramConfig.isLiveDictationEnabled(), textPri, accent);
        liveSwitch.setOnCheckedChangeListener((b, checked) -> {
            NexogramConfig.setLiveDictationEnabled(checked);
            if (onChanged != null) onChanged.run();
        });
        root.addView(liveCard, cardLp(4));
        root.addView(makeTv(ctx, "Позволяет отправлять текст вместо голосового сообщения.", 12.5f, false, textSec),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 12, 2, 12, 14));

        // 3. Languages card
        LinearLayout langCard = makeCard(ctx, card, stroke);
        LinearLayout langHeaderRow = new LinearLayout(ctx);
        langHeaderRow.setOrientation(LinearLayout.HORIZONTAL);
        langHeaderRow.setGravity(Gravity.CENTER_VERTICAL);
        langHeaderRow.setPadding(dp(14), dp(12), dp(14), dp(6));
        TextView langHeader = makeTv(ctx, "Языки", 13.5f, true, accent);
        langHeaderRow.addView(langHeader, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        org.telegram.ui.Components.RLottieImageView dlDots = NexogramExpressive.lottieIcon(
                ctx, R.raw.nexogram_me_bounce_dots, 26, accent, true);
        dlDots.setVisibility(NexogramLocalVoiceModel.isDownloading() ? View.VISIBLE : View.GONE);
        langHeaderRow.addView(dlDots, LayoutHelper.createLinear(26, 18));
        langCard.addView(langHeaderRow);

        final Runnable[] rebuildLangs = new Runnable[1];
        LinearLayout langList = new LinearLayout(ctx);
        langList.setOrientation(LinearLayout.VERTICAL);
        langCard.addView(langList);

        rebuildLangs[0] = () -> {
            langList.removeAllViews();
            String selected = NexogramConfig.getDictationLanguage();
            boolean modelReady = NexogramLocalVoiceModel.isTinyAsrReady();
            boolean downloading = NexogramLocalVoiceModel.isDownloading();
            dlDots.setVisibility(downloading ? View.VISIBLE : View.GONE);

            for (int i = 0; i < LANG_PACKS.length; i++) {
                final String code = LANG_PACKS[i][0];
                final String label = LANG_PACKS[i][1];
                final String size = LANG_PACKS[i][2];
                boolean isSel = code.equals(selected);
                boolean isAuto = "auto".equals(code);
                boolean supportsTiny = "en".equals(code) || "ru".equals(code) || "uk".equals(code);

                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(14), dp(10), dp(14), dp(10));

                LinearLayout txtCol = new LinearLayout(ctx);
                txtCol.setOrientation(LinearLayout.VERTICAL);
                txtCol.addView(makeTv(ctx, label, 15, isSel, textPri));
                if (!isAuto) {
                    String sub = supportsTiny
                            ? (modelReady ? "Загружен · " + size : size)
                            : (size + " · скоро");
                    txtCol.addView(makeTv(ctx, sub, 12.5f, false, textSec));
                }
                row.addView(txtCol, new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 1f));

                if (isAuto) {
                    ImageView check = new ImageView(ctx);
                    check.setImageResource(R.drawable.msg_check_s);
                    check.setColorFilter(new PorterDuffColorFilter(isSel ? accent : Color.TRANSPARENT, PorterDuff.Mode.SRC_IN));
                    row.addView(check, LayoutHelper.createLinear(22, 22));
                } else {
                    TextView pill = makeTv(ctx,
                            !supportsTiny ? "Скоро" : (isSel && modelReady ? "Выбран" : (modelReady ? "Выбрать" : (downloading ? "Загрузка…" : "Загрузить"))),
                            12.5f, true,
                            !supportsTiny ? textSec : (isSel && modelReady ? accent : Color.WHITE));
                    pill.setPadding(dp(14), dp(6), dp(14), dp(6));
                    GradientDrawable pBg = new GradientDrawable();
                    pBg.setCornerRadius(dp(16));
                    pBg.setColor(!supportsTiny ? ColorUtils.setAlphaComponent(textSec, 32)
                            : (isSel && modelReady ? ColorUtils.setAlphaComponent(accent, 36) : accent));
                    pill.setBackground(pBg);
                    if (supportsTiny && !modelReady && downloading) {
                        pill.setEnabled(false);
                        pill.setAlpha(0.55f);
                    }
                    pill.setOnClickListener(v -> {
                        if (!supportsTiny) {
                            Toast.makeText(ctx, "Белорусский пакет TinyASR пока в подготовке", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (modelReady) {
                            NexogramConfig.setDictationLanguage(code);
                            if (onChanged != null) onChanged.run();
                            rebuildLangs[0].run();
                            return;
                        }
                        if (NexogramLocalVoiceModel.isDownloading()) {
                            Toast.makeText(ctx, "Модель уже загружается…", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        pill.setText("0%");
                        pill.setEnabled(false);
                        NexogramLocalVoiceModel.downloadModelAsync(new NexogramLocalVoiceModel.DownloadCallback() {
                            @Override
                            public void onProgress(int percent, long downloadedBytes, long totalBytes) {
                                AndroidUtilities.runOnUIThread(() -> pill.setText(percent + "%"));
                            }

                            @Override
                            public void onComplete(boolean success, String error) {
                                AndroidUtilities.runOnUIThread(() -> {
                                    if (success) {
                                        NexogramConfig.setDictationLanguage(code);
                                        Toast.makeText(ctx, "Модель TinyASR загружена", Toast.LENGTH_SHORT).show();
                                    } else {
                                        Toast.makeText(ctx, "Ошибка загрузки: " + error, Toast.LENGTH_LONG).show();
                                    }
                                    if (onChanged != null) onChanged.run();
                                    rebuildLangs[0].run();
                                });
                            }
                        });
                    });
                    row.addView(pill);
                }

                row.setOnClickListener(v -> {
                    if (isAuto || (supportsTiny && modelReady)) {
                        NexogramConfig.setDictationLanguage(code);
                        if (onChanged != null) onChanged.run();
                        rebuildLangs[0].run();
                    }
                });
                langList.addView(row);
                if (i < LANG_PACKS.length - 1) {
                    View d = new View(ctx);
                    d.setBackgroundColor(divider);
                    langList.addView(d, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 14, 0, 0, 0));
                }
            }

            if (modelReady || NexogramLocalVoiceModel.isWhisperReady()) {
                View d = new View(ctx);
                d.setBackgroundColor(divider);
                langList.addView(d, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 14, 0, 0, 0));
                TextView delTv = makeTv(ctx, "Удалить все модели", 14.5f, false, 0xFFEF5350);
                delTv.setPadding(dp(14), dp(12), dp(14), dp(12));
                delTv.setOnClickListener(v -> {
                    NexogramLocalVoiceModel.deleteModel();
                    Toast.makeText(ctx, "Локальные модели удалены", Toast.LENGTH_SHORT).show();
                    if (onChanged != null) onChanged.run();
                    rebuildLangs[0].run();
                });
                langList.addView(delTv);
            }
        };
        rebuildLangs[0].run();
        root.addView(langCard, cardLp(14));

        // 4. Voice transcription engine radio card
        LinearLayout modeCard = makeCard(ctx, card, stroke);
        TextView modeHeader = makeTv(ctx, "Расшифровка голосовых сообщений", 13.5f, true, accent);
        modeHeader.setPadding(dp(14), dp(12), dp(14), dp(4));
        modeCard.addView(modeHeader);

        RadioButton rbDevice = new RadioButton(ctx);
        rbDevice.setText("На устройстве (TinyASR)");
        rbDevice.setTextColor(textPri);
        rbDevice.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        rbDevice.setPadding(dp(6), dp(10), dp(14), dp(10));
        rbDevice.setButtonTintList(android.content.res.ColorStateList.valueOf(accent));

        RadioButton rbCloud = new RadioButton(ctx);
        rbCloud.setText("В облаке (ИИ / API-ключ)");
        rbCloud.setTextColor(textPri);
        rbCloud.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        rbCloud.setPadding(dp(6), dp(10), dp(14), dp(10));
        rbCloud.setButtonTintList(android.content.res.ColorStateList.valueOf(accent));

        boolean isCloud = NexogramConfig.isVoiceTranscribeCloudMode();
        rbDevice.setChecked(!isCloud);
        rbCloud.setChecked(isCloud);

        LinearLayout r1 = new LinearLayout(ctx);
        r1.setPadding(dp(10), 0, dp(10), 0);
        r1.addView(rbDevice, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        LinearLayout r2 = new LinearLayout(ctx);
        r2.setPadding(dp(10), 0, dp(10), dp(4));
        r2.addView(rbCloud, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        rbDevice.setOnClickListener(v -> {
            rbDevice.setChecked(true);
            rbCloud.setChecked(false);
            NexogramConfig.setVoiceTranscribeCloudMode(false);
        });
        rbCloud.setOnClickListener(v -> {
            rbCloud.setChecked(true);
            rbDevice.setChecked(false);
            NexogramConfig.setVoiceTranscribeCloudMode(true);
        });
        modeCard.addView(r1);
        View mDiv = new View(ctx);
        mDiv.setBackgroundColor(divider);
        modeCard.addView(mDiv, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 14, 0, 0, 0));
        modeCard.addView(r2);
        root.addView(modeCard, cardLp(14));

        // 5. Split paragraphs toggle (>300 chars)
        LinearLayout paraCard = makeCard(ctx, card, stroke);
        Switch paraSwitch = addToggleRow(ctx, paraCard, "Деление на абзацы",
                NexogramConfig.isDictationSplitParagraphs(), textPri, accent);
        paraSwitch.setOnCheckedChangeListener((b, checked) -> NexogramConfig.setDictationSplitParagraphs(checked));
        root.addView(paraCard, cardLp(4));
        root.addView(makeTv(ctx, "Если включено, продиктованные сообщения длиннее 300 символов разбиваются на абзацы для удобства чтения.",
                12.5f, false, textSec),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 12, 2, 12, 4));

        sheet.setCustomView(scroll);
        sheet.show();
    }

    public static void showPrivacySheet(Context ctx, Theme.ResourcesProvider resourcesProvider) {
        if (ctx == null) return;
        boolean dark = Theme.isCurrentThemeDark();
        int bg = dark ? 0xFF17212B : 0xFFFFFFFF;
        int textPri = dark ? 0xFFFFFFFF : 0xFF111827;
        int textSec = dark ? 0xFF8E9FB2 : 0xFF6B7280;
        int accent = 0xFF2EA6FF;

        BottomSheet sheet = new BottomSheet(ctx, false, resourcesProvider);
        sheet.setBackgroundColor(bg);
        sheet.fixNavigationBar(bg);

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(22), dp(22), dp(20));

        ImageView mic = new ImageView(ctx);
        mic.setScaleType(ImageView.ScaleType.CENTER);
        mic.setImageResource(R.drawable.input_mic);
        mic.setColorFilter(new PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN));
        GradientDrawable micBg = new GradientDrawable();
        micBg.setShape(GradientDrawable.OVAL);
        micBg.setColor(accent);
        mic.setBackground(micBg);
        box.addView(mic, LayoutHelper.createLinear(68, 68, Gravity.CENTER_HORIZONTAL, 0, 4, 0, 16));

        TextView t = makeTv(ctx, "Конфиденциально по умолчанию", 20, true, textPri);
        t.setGravity(Gravity.CENTER);
        box.addView(t, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        TextView sub = makeTv(ctx, "Голосовые сообщения превращаются в текст прямо на вашем устройстве.", 14, false, textSec);
        sub.setGravity(Gravity.CENTER);
        box.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 18));

        addInfoRow(ctx, box, R.drawable.ic_lock_white, "Полная конфиденциальность",
                "Расшифровка выполняется прямо на устройстве — данные никуда не передаются.", textPri, textSec);
        addInfoRow(ctx, box, R.drawable.msg_info, "Модели от Telegram",
                "Открытые оффлайн-модели TinyASR от команды Telegram.", textPri, textSec);
        addInfoRow(ctx, box, R.drawable.msg_download, "Компактные языковые пакеты",
                "Пакет RU/EN/UK занимает около 34 МБ. Ненужные можно удалить в любой момент.", textPri, textSec);

        TextView okBtn = makeTv(ctx, "ОК", 15, true, Color.WHITE);
        okBtn.setGravity(Gravity.CENTER);
        okBtn.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                dp(14), accent, ColorUtils.blendARGB(accent, Color.BLACK, 0.16f)));
        okBtn.setOnClickListener(v -> sheet.dismiss());
        box.addView(okBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 14, 0, 0));

        sheet.setCustomView(box);
        sheet.show();
    }

    private static LinearLayout makeCard(Context ctx, int fill, int stroke) {
        LinearLayout ll = new LinearLayout(ctx);
        ll.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(16));
        gd.setColor(fill);
        gd.setStroke(Math.max(1, dp(0.6f)), stroke);
        ll.setBackground(gd);
        return ll;
    }

    private static LinearLayout.LayoutParams cardLp(int bottomDp) {
        return LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, bottomDp);
    }

    private static LinearLayout addInfoRow(Context ctx, LinearLayout parent, int iconRes, String title, String subtitle, int textPri, int textSec) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));

        ImageView iv = new ImageView(ctx);
        iv.setImageResource(iconRes);
        iv.setColorFilter(new PorterDuffColorFilter(textSec, PorterDuff.Mode.SRC_IN));
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        row.addView(iv, LayoutHelper.createLinear(24, 24, 0, 2, 14, 0));

        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(makeTv(ctx, title, 15, true, textPri));
        col.addView(makeTv(ctx, subtitle, 13, false, textSec));
        row.addView(col, new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 1f));

        parent.addView(row);
        return row;
    }

    private static Switch addToggleRow(Context ctx, LinearLayout parent, String label, boolean checked, int textPri, int accent) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(10), dp(12), dp(10));
        row.addView(makeTv(ctx, label, 15, false, textPri), new LinearLayout.LayoutParams(0, LayoutHelper.WRAP_CONTENT, 1f));
        Switch sw = new Switch(ctx);
        sw.setChecked(checked);
        sw.getThumbDrawable().setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN);
        sw.getTrackDrawable().setColorFilter(checked ? accent : 0x558899AA, PorterDuff.Mode.SRC_IN);
        sw.setOnCheckedChangeListener((b, c) -> sw.getTrackDrawable().setColorFilter(c ? accent : 0x558899AA, PorterDuff.Mode.SRC_IN));
        row.addView(sw);
        parent.addView(row);
        return sw;
    }

    private static TextView makeTv(Context ctx, String text, float dpSize, boolean bold, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, dpSize);
        if (bold) tv.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        return tv;
    }
}
