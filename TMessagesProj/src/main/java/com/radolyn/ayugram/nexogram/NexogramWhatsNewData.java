package com.radolyn.ayugram.nexogram;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure patch notes & interactive QA checklist model for Nexogram "Что нового".
 * Zero Android dependencies so every invariant is unit-tested on the JVM.
 */
public final class NexogramWhatsNewData {

    public enum Action {
        NONE,
        DESIGN_STUDIO,
        CHAT_COLORS,
        STARS_STATS,
        PRIVACY,
        CHATS,
        MUSIC,
        VOICE,
        ARCHIVE
    }

    public static final class CheckItem {
        public final String id;
        public final String tag;
        public final String title;
        public final String howToCheck;
        public final Action action;

        public CheckItem(String id, String tag, String title, String howToCheck, Action action) {
            this.id = id;
            this.tag = tag;
            this.title = title;
            this.howToCheck = howToCheck;
            this.action = action == null ? Action.NONE : action;
        }
    }

    public static final class PatchRelease {
        public final int versionCode;
        public final String versionName;
        public final String date;
        public final String headline;
        public final List<CheckItem> items;

        public PatchRelease(int versionCode, String versionName, String date, String headline, CheckItem... items) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.date = date;
            this.headline = headline;
            this.items = Collections.unmodifiableList(Arrays.asList(items));
        }
    }

    private static final List<PatchRelease> RELEASES = Collections.unmodifiableList(Arrays.asList(
            new PatchRelease(
                    73545, "13.4.6", "01.01.2027",
                    "Шеринг тем, анти-дубликат новостей, новый Wrapped и Студия 2.0",
                    new CheckItem(
                            "73545_theme_share", "НОВОЕ",
                            "Шеринг и импорт тем по ссылке / QR (nexogram://theme/...)",
                            "Оформление → Студия дизайна → «Поделиться» (QR-карточка) или вставь/открой ссылку темы — покажет превью до применения.",
                            Action.DESIGN_STUDIO
                    ),
                    new CheckItem(
                            "73545_theme_lib", "НОВОЕ",
                            "Локальная библиотека тем и закреплённые палитры",
                            "Студия дизайна: сохраняй свои темы по имени, сравнивай «до/после», пользуйся Undo/Redo и сбросом отдельной вкладки.",
                            Action.DESIGN_STUDIO
                    ),
                    new CheckItem(
                            "73545_feed_digest", "НОВОЕ",
                            "Умная сводка каналов (анти-дубликат + фильтр рекламы)",
                            "Чаты и уведомления → «Сводка каналов». Одинаковые новости склеиваются в 1 карточку, реклама скрывается, есть ИИ-выжимка.",
                            Action.CHATS
                    ),
                    new CheckItem(
                            "73545_wrapped_v2", "ДИЗАЙН",
                            "Новый постерный дизайн «Итоги чата» (без слопа)",
                            "Открой любой чат → ⋮ → «Анализ чата». Листай слайды, смотри графики активности и экспортируй приватную PNG-карточку.",
                            Action.NONE
                    ),
                    new CheckItem(
                            "73545_delete_fx", "АПГРЕЙД",
                            "5 доработанных анимаций удаления + скорость",
                            "Оформление → «Анимация удаления». Проверь все эффекты и настройку скорости прямо на живом превью.",
                            Action.NONE
                    ),
                    new CheckItem(
                            "73545_contrast_fix", "ФИКС",
                            "Контраст пузырей, диктовки и защита Write Lock",
                            "Проверь читаемость текста на ярких/тёмных пузырях и в «Режим призрака → Тихие часы для замка отправки».",
                            Action.PRIVACY
                    )
            ),
            new PatchRelease(
                    73535, "13.4.6", "31.12.2026",
                    "«Что нового», нативный Opus VoiceGram и тихие часы",
                    new CheckItem(
                            "73535_whats_new", "НОВОЕ",
                            "Экран «Что нового» с чеклистом проверок",
                            "Отмечай пункты галочками, жми «Открыть», чтобы сразу перейти к фиче. После обновы откроется сам 1 раз.",
                            Action.NONE
                    ),
                    new CheckItem(
                            "73535_voicegram_opus", "АПГРЕЙД",
                            "VoiceGram отправляет настоящий Ogg Opus",
                            "Тап по аудио, видео или кружку → «В голосовое (VoiceGram)». Сообщение должно прилететь именно как ГС с волной.",
                            Action.NONE
                    ),
                    new CheckItem(
                            "73535_link_preview", "АПГРЕЙД",
                            "Link Preview: тёмная тема, «Назад» и лимит редиректов",
                            "Зажми любую ссылку в чате → «Предпросмотр ссылки». Попробуй кнопку «Поделиться» и жест «Назад» по истории.",
                            Action.CHATS
                    ),
                    new CheckItem(
                            "73535_music_theme", "АПГРЕЙД",
                            "Music Theme: догрузка обложек и приоритет акцента",
                            "Музыка → «Цвет из обложки трека» → выбери «Приоритет Студии» или «Приоритет обложки» и включи трек.",
                            Action.MUSIC
                    ),
                    new CheckItem(
                            "73535_stars_stats", "АПГРЕЙД",
                            "Stars Stats: ровные графики, русские месяцы и детали",
                            "Оформление → «Статистика Stars». Тапни по категории, чтобы увидеть расходы, и проверь кнопку «Обновить».",
                            Action.STARS_STATS
                    ),
                    new CheckItem(
                            "73535_write_lock_quiet", "НОВОЕ",
                            "Тихие часы и защита пересылки в Chat Write Lock",
                            "Режим призрака → «Тихие часы для замка отправки». В нужном чате: ⋮ → «Замок отправки» → «Только в тихие часы».",
                            Action.PRIVACY
                    )
            ),
            new PatchRelease(
                    73525, "13.4.6", "30.12.2026",
                    "Дизайн Material Expressive и 6 новых функций",
                    new CheckItem(
                            "73525_me_design", "ДИЗАЙН",
                            "15 анимаций и 9 форм Material Expressive",
                            "Оформление → «Студия дизайна» → «Палитра». Попереключай формы (Печенье, Клевер, Цветок, Кристалл…).",
                            Action.DESIGN_STUDIO
                    ),
                    new CheckItem(
                            "73525_bubble_pairs", "ДИЗАЙН",
                            "Цвета своих/чужих сообщений, текст и скругление",
                            "Оформление → «Цвета сообщений». Проверь 6 готовых пар пузырей и ползунок скругления углов (4–22 dp).",
                            Action.CHAT_COLORS
                    ),
                    new CheckItem(
                            "73525_no_referral", "НОВОЕ",
                            "No Referral (очистка реферальных и utm-ссылок)",
                            "Включено по умолчанию в «Режим призрака». Открой ссылку с ?start= или ?utm_source= и проверь адрес.",
                            Action.PRIVACY
                    ),
                    new CheckItem(
                            "73525_write_lock", "НОВОЕ",
                            "Замок отправки в меню чата",
                            "Открой любой чат → ⋮ → «Замок отправки» (1 ч, 3 ч, до 08:00 или навсегда) и попробуй отправить сообщение.",
                            Action.NONE
                    ),
                    new CheckItem(
                            "73525_link_preview_base", "НОВОЕ",
                            "Встроенный предпросмотр ссылок",
                            "Зажми ссылку в чате → «Предпросмотр ссылки» (переключатель в «Чаты и уведомления»).",
                            Action.CHATS
                    ),
                    new CheckItem(
                            "73525_stars_base", "НОВОЕ",
                            "Статистика Telegram Stars",
                            "Оформление → «Статистика Stars». Показывает баланс, траты, возвраты и разбивку по категориям.",
                            Action.STARS_STATS
                    )
            ),
            new PatchRelease(
                    73515, "13.4.6", "30.12.2026",
                    "Исправления Призрака, галочек, выделения и недавние чаты",
                    new CheckItem(
                            "73515_ghost_last_seen", "ФИКС",
                            "Режим призрака больше не светит «был в сети»",
                            "Включи Призрак и проверь свой статус со второго аккаунта.",
                            Action.PRIVACY
                    ),
                    new CheckItem(
                            "73515_one_check", "ФИКС",
                            "Исправлена залипшая одна галочка",
                            "Выключи Призрак и открой непрочитанный чат — сообщение должно стать прочитанным (2 галочки).",
                            Action.PRIVACY
                    ),
                    new CheckItem(
                            "73515_delete_selection", "ФИКС",
                            "Сброс выделения после удаления сообщений",
                            "Выдели пару сообщений и удали — галочки выделения сбоку должны сразу пропасть.",
                            Action.NONE
                    ),
                    new CheckItem(
                            "73515_native_asr", "ФИКС",
                            "Нативная расшифровка Telegram 13.4.6",
                            "Открой голосовое сообщение и проверь расшифровку без лишней загрузки модели.",
                            Action.VOICE
                    ),
                    new CheckItem(
                            "73515_recent_chats", "НОВОЕ",
                            "Меню недавних чатов",
                            "Зажми вкладку «Чаты» внизу экрана — откроется список последних чатов для быстрого перехода.",
                            Action.NONE
                    )
            )
    ));

    private NexogramWhatsNewData() {}

    public static List<PatchRelease> releases() {
        return RELEASES;
    }

    public static PatchRelease latestRelease() {
        return RELEASES.get(0);
    }

    /** Normalizes BuildConfig.VERSION_CODE (e.g. 7352) to published APK code (e.g. 73525). */
    public static int normalizeVersionCode(int rawCode) {
        if (rawCode <= 0) return 0;
        return rawCode < 10_000 ? rawCode * 10 + 5 : rawCode;
    }

    public static boolean shouldAutoShow(int currentCode, int lastSeenCode) {
        int current = normalizeVersionCode(currentCode);
        int lastSeen = normalizeVersionCode(lastSeenCode);
        return current > 0 && current > lastSeen;
    }

    public static PatchRelease releaseForVersion(int rawCode) {
        int code = normalizeVersionCode(rawCode);
        for (PatchRelease r : RELEASES) {
            if (r.versionCode == code) return r;
        }
        return RELEASES.get(0);
    }

    public static int checkedCount(PatchRelease release, Set<String> checkedIds) {
        if (release == null || checkedIds == null || checkedIds.isEmpty()) return 0;
        int n = 0;
        for (CheckItem item : release.items) {
            if (checkedIds.contains(item.id)) n++;
        }
        return n;
    }

    public static float progressFraction(PatchRelease release, Set<String> checkedIds) {
        if (release == null || release.items.isEmpty()) return 0f;
        return checkedCount(release, checkedIds) / (float) release.items.size();
    }

    public static List<String> parseServerChangelogLines(String raw) {
        if (raw == null || raw.trim().isEmpty()) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (String line : raw.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            while (trimmed.startsWith("-") || trimmed.startsWith("•") || trimmed.startsWith("*")) {
                trimmed = trimmed.substring(1).trim();
            }
            if (!trimmed.isEmpty()) out.add(trimmed);
        }
        return out;
    }

    public static Set<String> decodeCheckedSet(String raw) {
        Set<String> set = new HashSet<>();
        if (raw == null || raw.trim().isEmpty()) return set;
        for (String part : raw.split(",")) {
            String id = part.trim();
            if (!id.isEmpty()) set.add(id);
        }
        return set;
    }

    public static String encodeCheckedSet(Set<String> ids) {
        if (ids == null || ids.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String id : ids) {
            if (id == null || id.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(id.trim());
        }
        return sb.toString();
    }
}
