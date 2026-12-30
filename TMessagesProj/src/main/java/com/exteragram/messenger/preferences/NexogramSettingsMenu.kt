package com.exteragram.messenger.preferences

import com.exteragram.messenger.preferences.NexogramSetting.*

// Keep existing row identifiers stable when moving a setting between screens.
internal enum class NexogramSetting {
    GHOST_MASTER,
    SEND_READ,
    SEND_TYPING,
    SEND_ONLINE,
    STORY_GHOST,
    MARK_READ_AFTER_SEND,
    SCHEDULED_SEND,
    SAVE_DELETED,
    SAVE_EDITED,
    HIDE_FORWARD_AUTHOR,
    DISABLE_ADS,
    VIEW_ARCHIVE,
    CLEAR_ARCHIVE,
    CLOUD_URL,
    CLOUD_TOKEN,
    ALWAYS_ONLINE,
    TIMED_ONLINE,
    SCHEDULED_ONLINE_CLOUD,
    ONLINE_TRACKER,
    AUTO_REPLIES,
    VAULT_PIN,
    FAKE_NOTIFY,
    AI_PROVIDER,
    AI_KEY,
    AUTO_TRANSCRIBE,
    SHOW_GIFT_CAPTIONS,
    BLACK_HOLE_DELETE,
    DELETE_SHATTER_COUNT,
    BUBBLE_INPUT,
    SQUIRCLE_BUBBLES,
    MUSIC_ISLAND,
    LOCAL_PREMIUM,
    YANDEX_MUSIC_TOKEN,
    ANTI_TTL,
    ANTI_TTL_ARCHIVE,
    VOICE_RECORD_COLOR,
    CHECK_UPDATES,
    ELAPSED_TIME,
    DICTATION,
    DESIGN_STUDIO,
    QR_LOGO,
    CHAT_COLORS;

    val id: Int = ordinal + 100
}

internal enum class NexogramSection(val title: String, val hint: String, vararg val settings: NexogramSetting) {
    PRIVACY("Режим призрака", "Прочтение, набор текста и истории",
        GHOST_MASTER, SEND_READ, SEND_TYPING, SEND_ONLINE, STORY_GHOST, MARK_READ_AFTER_SEND),
    APPEARANCE("Оформление", "Студия дизайна, цвета сообщений, QR-код и эффекты",
        DESIGN_STUDIO, QR_LOGO, CHAT_COLORS,
        ELAPSED_TIME, SHOW_GIFT_CAPTIONS, BUBBLE_INPUT, SQUIRCLE_BUBBLES,
        BLACK_HOLE_DELETE, DELETE_SHATTER_COUNT, LOCAL_PREMIUM),
    CHATS("Чаты и уведомления", "Пересылка, задержка отправки и автоответы",
        HIDE_FORWARD_AUTHOR, SCHEDULED_SEND, DISABLE_ADS, AUTO_REPLIES, FAKE_NOTIFY),
    ARCHIVE("Архив и сейф", "Удалённые сообщения, правки и ПИН-код",
        SAVE_DELETED, SAVE_EDITED, VIEW_ARCHIVE, ANTI_TTL, ANTI_TTL_ARCHIVE, VAULT_PIN, CLEAR_ARCHIVE),
    ONLINE("Онлайн и расписание", "Таймер, вход по расписанию и трекер",
        ALWAYS_ONLINE, TIMED_ONLINE, SCHEDULED_ONLINE_CLOUD, ONLINE_TRACKER),
    VOICE("Голосовые и ИИ", "Диктовка, расшифровка и цвет записи",
        DICTATION, VOICE_RECORD_COLOR, AUTO_TRANSCRIBE, AI_PROVIDER, AI_KEY),
    MUSIC("Музыка", "Плеер и Яндекс Музыка",
        MUSIC_ISLAND, YANDEX_MUSIC_TOKEN),
    CLOUD("Nexogram Cloud", "Адрес сервера и подключение",
        CLOUD_URL, CLOUD_TOKEN);

    val id: Int = ordinal + 1
}
