package com.exteragram.messenger.preferences

import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.exteragram.messenger.preferences.NexogramSetting as ItemId
import com.radolyn.ayugram.nexogram.NexogramAntiTtlHelper
import com.radolyn.ayugram.nexogram.NexogramArchiveClient
import com.radolyn.ayugram.nexogram.NexogramArchiveView
import com.radolyn.ayugram.nexogram.NexogramDictationSettingsSheet
import com.radolyn.ayugram.nexogram.NexogramVoiceColorLogic
import com.radolyn.ayugram.nexogram.NexogramChoiceChip
import com.radolyn.ayugram.nexogram.NexogramDesign
import com.radolyn.ayugram.nexogram.NexogramDesignStudio
import com.radolyn.ayugram.nexogram.NexogramStudioSession
import org.telegram.ui.QrShare.QrSapphire
import com.radolyn.ayugram.nexogram.NexogramCloudClient
import com.radolyn.ayugram.nexogram.NexogramChatWriteLock
import com.radolyn.ayugram.nexogram.NexogramConfig
import com.radolyn.ayugram.nexogram.NexogramFakeNotifyHelper
import com.radolyn.ayugram.nexogram.NexogramUpdater
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class NexogramPreferencesActivity private constructor(
    private val section: NexogramSection?
) : BasePreferencesActivity() {

    constructor() : this(null)

    override fun getTitle(): String = section?.title ?: "Nexogram & AyuGram"

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        if (section == null) {
            items.add(settingRow(ItemId.WHATS_NEW))
            items.add(UItem.asShadow())
            items.add(UItem.asHeader("Приложение"))
            for (page in NexogramSection.entries) {
                if (page == NexogramSection.ONLINE) {
                    items.add(UItem.asShadow())
                    items.add(UItem.asHeader("Сервисы"))
                }
                val icon = when (page) {
                    NexogramSection.PRIVACY -> R.drawable.msg_secret
                    NexogramSection.APPEARANCE -> R.drawable.msg_palette
                    NexogramSection.CHATS -> R.drawable.msg_message
                    NexogramSection.ARCHIVE -> R.drawable.msg_archive
                    NexogramSection.ONLINE -> R.drawable.msg_recent
                    NexogramSection.VOICE -> R.drawable.msg_voicechat
                    NexogramSection.MUSIC -> R.drawable.msg_filled_data_music
                    NexogramSection.CLOUD -> R.drawable.msg_link
                }
                items.add(uButton(page.id, page.title, icon, subtext = page.hint))
            }
            items.add(UItem.asShadow())
            items.add(settingRow(ItemId.CHECK_UPDATES))
            items.add(UItem.asShadow())
            return
        }

        for (setting in section.settings) {
            if (setting == ItemId.DELETE_SHATTER_COUNT && NexogramConfig.getDeleteAnimationStyle() != NexogramConfig.DELETE_ANIM_SHATTER) continue
            when (setting) {
                ItemId.SEND_READ -> items.add(UItem.asShadow("Режим призрака временно скрывает прочтение, набор текста и статус в сети. После выключения вернутся ваши настройки."))
                ItemId.ELAPSED_TIME -> startGroup(items, "Сообщения и статус")
                ItemId.BLACK_HOLE_DELETE -> startGroup(items, "Удаление сообщений")
                ItemId.LOCAL_PREMIUM -> startGroup(items, "Профиль")
                ItemId.AUTO_REPLIES -> startGroup(items, "Автоматизация")
                ItemId.ANTI_TTL -> startGroup(items, "Исчезающие медиа")
                ItemId.VAULT_PIN -> startGroup(items, "Сейф")
                ItemId.CLEAR_ARCHIVE -> items.add(UItem.asShadow())
                ItemId.SCHEDULED_ONLINE_CLOUD -> startGroup(items, "Nexogram Cloud")
                ItemId.AUTO_TRANSCRIBE -> startGroup(items, "Расшифровка и ИИ")
                else -> Unit
            }
            items.add(settingRow(setting))
        }
        val hint = when (section) {
            NexogramSection.APPEARANCE -> "Локальный Premium меняет доступное на устройстве оформление. Подписка Telegram остаётся прежней."
            NexogramSection.ONLINE -> "При включении постоянного онлайна режим призрака выключится."
            NexogramSection.CLOUD -> "Адрес и токен нужны для подключения к серверу Nexogram."
            else -> null
        }
        items.add(if (hint == null) UItem.asShadow() else UItem.asShadow(hint))
    }

    private fun startGroup(items: ArrayList<UItem>, title: String) {
        items.add(UItem.asShadow())
        items.add(UItem.asHeader(title))
    }

    private fun settingRow(setting: ItemId): UItem {
        val id = setting.id
        fun toggle(title: String, on: Boolean) = UItem.asCheck(id, title).setChecked(on)
        fun action(title: String, value: String) = UItem.asButton(id, title, value)
        fun configured(present: Boolean) = if (present) "Настроен" else "Не задан"
        return when (setting) {
            ItemId.GHOST_MASTER -> toggle("Режим призрака", NexogramConfig.isGhostModeEnabled())
            ItemId.SEND_READ -> toggle("Отправлять отметки о прочтении", NexogramConfig.isSendReadPackets())
                .setEnabled(!NexogramConfig.isGhostModeEnabled())
            ItemId.SEND_TYPING -> toggle("Показывать набор текста и запись", NexogramConfig.isSendUploadProgress())
                .setEnabled(!NexogramConfig.isGhostModeEnabled())
            ItemId.SEND_ONLINE -> toggle("Показывать статус «В сети»", NexogramConfig.isSendOnlinePackets())
                .setEnabled(!NexogramConfig.isGhostModeEnabled() && !NexogramConfig.isAlwaysOnlineActiveNow())
            ItemId.STORY_GHOST -> toggle("Скрывать просмотр историй", NexogramConfig.isStoryGhostMode())
            ItemId.MARK_READ_AFTER_SEND -> toggle("Отмечать чат прочитанным после ответа", NexogramConfig.isMarkReadAfterSend())
            ItemId.NO_REFERRAL -> toggle("Очищать реферальные и трекинг-ссылки", NexogramConfig.isNoReferralEnabled())
            ItemId.WRITE_LOCK_QUIET -> uButton(id, "Тихие часы для замка отправки",
                R.drawable.msg_permissions, subtext = NexogramChatWriteLock.quietHoursSummary())

            ItemId.DESIGN_STUDIO -> uButton(id, getString(R.string.NexogramStudioTitle),
                R.drawable.msg_palette, subtext = NexogramDesignStudio.summary())
            ItemId.CHAT_COLORS -> uButton(id, getString(R.string.NexogramStudioQuickChatColors),
                R.drawable.msg_message, subtext = getString(R.string.NexogramStudioQuickChatColorsHint))
            ItemId.STARS_STATS -> uButton(id, getString(R.string.NexogramStarsTitle),
                R.drawable.settings_stars, subtext = getString(R.string.NexogramStarsHint))
            ItemId.QR_LOGO -> uButton(id, getString(R.string.NexogramQrLogo),
                R.drawable.msg_qrcode, subtext = "Sapphire · " + NexogramConfig.getQrStyle().title)
            ItemId.ELAPSED_TIME -> UItem.asCheck(id, getString(R.string.NexogramElapsedTime),
                getString(R.string.NexogramElapsedTimeHint), true).setChecked(NexogramConfig.isElapsedTimeEnabled())
            ItemId.SHOW_GIFT_CAPTIONS -> toggle("Подписи под подарками", NexogramConfig.isShowGiftCaptions())
            ItemId.BUBBLE_INPUT -> toggle("Поле ввода пузырём", NexogramConfig.isBubbleInputEnabled())
            ItemId.SQUIRCLE_BUBBLES -> toggle("Сглаженные углы сообщений", NexogramConfig.isSquircleBubblesEnabled())
            ItemId.BLACK_HOLE_DELETE -> action("Анимация удаления", getDeleteAnimationLabel(NexogramConfig.getDeleteAnimationStyle()))
            ItemId.DELETE_SHATTER_COUNT -> action("Количество осколков", NexogramConfig.getDeleteShatterCount().toString())
            ItemId.LOCAL_PREMIUM -> toggle("Локальный Premium", NexogramConfig.isLocalPremiumEnabled())

            ItemId.HIDE_FORWARD_AUTHOR -> toggle("Пересылать без автора по умолчанию", NexogramConfig.isHideAuthorOnForward())
            ItemId.LINK_PREVIEW -> toggle(getString(R.string.NexogramLinkPreviewToggle), NexogramConfig.isLinkPreviewEnabled())
            ItemId.SCHEDULED_SEND -> toggle("Задерживать отправку на 10 секунд", NexogramConfig.isUseScheduledMessages())
            ItemId.DISABLE_ADS -> toggle("Отключить рекламу в каналах", NexogramConfig.isDisableAds())
            ItemId.AUTO_REPLIES -> UItem.asButton(id, "Автоответы и триггеры")
            ItemId.FAKE_NOTIFY -> UItem.asButton(id, "Запланировать тестовое уведомление")

            ItemId.SAVE_DELETED -> toggle("Сохранять удалённые сообщения", NexogramConfig.isSaveDeletedMessages())
            ItemId.SAVE_EDITED -> toggle("Сохранять историю правок", NexogramConfig.isSaveEditedMessages())
            ItemId.VIEW_ARCHIVE -> action(getString(R.string.NexogramArchiveTitle), getString(R.string.NexogramArchiveSyncHint))
            ItemId.ANTI_TTL -> toggle("Сохранять исчезающие медиа", NexogramConfig.isAntiTtlEnabled())
            ItemId.ANTI_TTL_ARCHIVE -> action("Сохранённые медиа", NexogramAntiTtlHelper.getSavedCount().toString())
            ItemId.VAULT_PIN -> action("ПИН-код сейфа", configured(NexogramConfig.hasVaultPin()))
            ItemId.CLEAR_ARCHIVE -> UItem.asButton(id, R.drawable.msg_delete, "Очистить локальный архив").red()

            ItemId.ALWAYS_ONLINE -> toggle("Всегда онлайн", NexogramConfig.isAlwaysOnlineActiveNow())
            ItemId.TIMED_ONLINE -> action("Таймер онлайна", NexogramConfig.getAlwaysOnlineStatusSummary())
            ItemId.SCHEDULED_ONLINE_CLOUD -> UItem.asButton(id, "Вход по расписанию")
            ItemId.ONLINE_TRACKER -> UItem.asButton(id, "Трекер онлайна")

            ItemId.DICTATION -> UItem.asButton(id, "Диктовка и язык распознавания")
            ItemId.VOICE_RECORD_COLOR -> action("Цвет записи", NexogramVoiceColorLogic.formatVoiceColorLabel(NexogramConfig.getVoiceRecordColor()))
            ItemId.AUTO_TRANSCRIBE -> toggle("Расшифровывать голосовые через ИИ", NexogramConfig.isAutoTranscribeVoice())
            ItemId.AI_PROVIDER -> action("Провайдер ИИ", NexogramConfig.getAiProvider())
            ItemId.AI_KEY -> action("API-ключ", configured(NexogramConfig.getAiApiKey().isNotEmpty()))

            ItemId.MUSIC_ISLAND -> toggle("Музыкальный островок", NexogramConfig.isMusicIslandEnabled())
            ItemId.MUSIC_THEME -> uButton(id, getString(R.string.NexogramMusicTitle),
                R.drawable.msg_palette, subtext = getString(musicModes[musicMode()]))
            ItemId.YANDEX_MUSIC_TOKEN -> action("Яндекс Музыка", if (NexogramConfig.getYandexMusicToken().isNotEmpty()) "Подключено" else "Подключить")
            ItemId.CLOUD_URL -> action("Адрес сервера", NexogramConfig.getCloudUrl())
            ItemId.CLOUD_TOKEN -> action("Токен облака", configured(NexogramConfig.getCloudToken().isNotEmpty()))
            ItemId.FEED_DIGEST -> uButton(id, "Сводка каналов", R.drawable.msg_message,
                subtext = "Новости без повторов за сутки или неделю")
            ItemId.WHATS_NEW -> uButton(id, "Что нового",
                R.drawable.msg_info, subtext = com.radolyn.ayugram.nexogram.NexogramWhatsNewActivity.menuSubtext())
            ItemId.CHECK_UPDATES -> UItem.asButton(id, R.drawable.msg_download, "Проверить обновления")
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (!item.enabled) return
        if (section == null) {
            val page = NexogramSection.entries.firstOrNull { it.id == item.id }
            if (page != null) {
                presentFragment(NexogramPreferencesActivity(page))
                return
            }
        }
        val itemId = ItemId.entries.firstOrNull { it.id == item.id } ?: return
        when (itemId) {
            ItemId.GHOST_MASTER -> {
                NexogramConfig.setGhostModeEnabled(!NexogramConfig.isGhostModeEnabled())
                listView.adapter?.update(true)
            }
            ItemId.SEND_READ -> {
                NexogramConfig.setSendReadPackets(!NexogramConfig.isSendReadPacketsRaw())
                listView.adapter?.update(true)
            }
            ItemId.SEND_TYPING -> {
                NexogramConfig.setSendUploadProgress(!NexogramConfig.isSendUploadProgressRaw())
                listView.adapter?.update(true)
            }
            ItemId.SEND_ONLINE -> {
                NexogramConfig.setSendOnlinePackets(!NexogramConfig.isSendOnlinePacketsRaw())
                listView.adapter?.update(true)
            }
            ItemId.STORY_GHOST -> {
                NexogramConfig.setStoryGhostMode(!NexogramConfig.isStoryGhostMode())
                listView.adapter?.update(true)
            }
            ItemId.MARK_READ_AFTER_SEND -> {
                NexogramConfig.setMarkReadAfterSend(!NexogramConfig.isMarkReadAfterSend())
                listView.adapter?.update(true)
            }
            ItemId.SCHEDULED_SEND -> {
                NexogramConfig.setUseScheduledMessages(!NexogramConfig.isUseScheduledMessages())
                listView.adapter?.update(true)
            }
            ItemId.SAVE_DELETED -> {
                NexogramConfig.setSaveDeletedMessages(!NexogramConfig.isSaveDeletedMessages())
                NexogramArchiveClient.request(currentAccount, true)
                listView.adapter?.update(true)
            }
            ItemId.SAVE_EDITED -> {
                NexogramConfig.setSaveEditedMessages(!NexogramConfig.isSaveEditedMessages())
                NexogramArchiveClient.request(currentAccount, true)
                listView.adapter?.update(true)
            }
            ItemId.HIDE_FORWARD_AUTHOR -> {
                NexogramConfig.setHideAuthorOnForward(!NexogramConfig.isHideAuthorOnForward())
                listView.adapter?.update(true)
            }
            ItemId.DISABLE_ADS -> {
                NexogramConfig.setDisableAds(!NexogramConfig.isDisableAds())
                listView.adapter?.update(true)
            }
            ItemId.VIEW_ARCHIVE -> NexogramArchiveView.open(this, 0L)
            ItemId.CLEAR_ARCHIVE -> NexogramArchiveView.confirmClear(this, false)
            ItemId.CLOUD_URL -> showInputDialog("URL облачного сервера", NexogramConfig.getCloudUrl(), false) { v ->
                NexogramConfig.setCloudUrl(v)
                NexogramCloudClient.getInstance(parentActivity).setServerUrl(v)
                NexogramArchiveClient.request(currentAccount, true)
                listView.adapter?.update(true)
            }
            ItemId.CLOUD_TOKEN -> showInputDialog("Токен сервера (SYNC_AUTH_TOKEN)", NexogramConfig.getCloudToken(), true) { v ->
                NexogramConfig.setCloudToken(v)
                NexogramCloudClient.getInstance(parentActivity).setAuthToken(v)
                NexogramArchiveClient.request(currentAccount, true)
                listView.adapter?.update(true)
            }
            ItemId.ALWAYS_ONLINE -> {
                val next = !NexogramConfig.isAlwaysOnlineActiveNow()
                val wasGhost = NexogramConfig.isGhostModeEnabled()
                NexogramConfig.setAlwaysOnline24x7(next)
                if (next && wasGhost) {
                    Toast.makeText(parentActivity, "Режим призрака выключен для онлайна", Toast.LENGTH_SHORT).show()
                }
                listView.adapter?.update(true)
            }
            ItemId.TIMED_ONLINE -> showTimedOnlineDialog()
            ItemId.SCHEDULED_ONLINE_CLOUD -> showScheduledOnlineCloudDialog()
            ItemId.ONLINE_TRACKER -> showOnlineTrackerDialog()
            ItemId.AUTO_REPLIES -> showAutoRepliesDialog()
            ItemId.VAULT_PIN -> showInputDialog("ПИН-код Секретного Сейфа (мин. 4 цифры)", "", true) { v ->
                if (v.length >= 4) {
                    NexogramConfig.setVaultPin(v)
                    Toast.makeText(parentActivity, "ПИН-код Сейфа сохранён", Toast.LENGTH_SHORT).show()
                    listView.adapter?.update(true)
                } else {
                    Toast.makeText(parentActivity, "Минимум 4 цифры", Toast.LENGTH_SHORT).show()
                }
            }
            ItemId.FAKE_NOTIFY -> showFakeNotifyDialog()
            ItemId.AI_PROVIDER -> {
                val providers = arrayOf("gemini", "openai", "groq", "openrouter", "deepseek")
                AlertDialog.Builder(parentActivity)
                    .setTitle("Провайдер ИИ")
                    .setItems(providers) { _, which ->
                        val chosen = providers[which]
                        NexogramConfig.setAiProvider(chosen)
                        context?.let { NexogramCloudClient.getInstance(it).setAiProvider(chosen) }
                        listView.adapter?.update(true)
                    }
                    .show()
            }
            ItemId.AI_KEY -> showInputDialog("API-ключ ИИ", NexogramConfig.getAiApiKey(), true) { v ->
                val trimmed = v.trim()
                NexogramConfig.setAiApiKey(trimmed)
                val ctx = context
                if (ctx != null) {
                    val cloud = NexogramCloudClient.getInstance(ctx)
                    cloud.setAiApiKey(trimmed)
                    cloud.setAiProvider(NexogramConfig.getAiProvider())
                    if (trimmed.isNotEmpty()) {
                        Toast.makeText(ctx, "Проверяю API-ключ...", Toast.LENGTH_SHORT).show()
                        Thread {
                            try {
                                val msgs = org.json.JSONArray()
                                val m = org.json.JSONObject()
                                m.put("role", "user")
                                m.put("content", "Ответь одним словом: ОК")
                                msgs.put(m)
                                val res = cloud.analyzeChatAi("Проверка ключа.", msgs)
                                val ok = res.optBoolean("ok", false)
                                val err = res.optString("error", "Неизвестная ошибка")
                                AndroidUtilities.runOnUIThread {
                                    val msg = if (ok) "API-ключ валиден и подключён!" else "Ключ невалиден: $err"
                                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                                }
                            } catch (t: Throwable) {
                                AndroidUtilities.runOnUIThread {
                                    Toast.makeText(ctx, "Ошибка проверки: ${t.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }.start()
                    }
                }
                listView.adapter?.update(true)
            }
            ItemId.AUTO_TRANSCRIBE -> {
                NexogramConfig.setAutoTranscribeVoice(!NexogramConfig.isAutoTranscribeVoice())
                listView.adapter?.update(true)
            }
            ItemId.ELAPSED_TIME -> {
                NexogramConfig.setElapsedTimeEnabled(!NexogramConfig.isElapsedTimeEnabled())
                listView.adapter?.update(true)
            }
            ItemId.SHOW_GIFT_CAPTIONS -> {
                NexogramConfig.setShowGiftCaptions(!NexogramConfig.isShowGiftCaptions())
                listView.adapter?.update(true)
            }
            ItemId.BLACK_HOLE_DELETE -> {
                showDeleteAnimationPicker()
            }
            ItemId.DELETE_SHATTER_COUNT -> {
                showShatterCountDialog()
            }
            ItemId.BUBBLE_INPUT -> {
                NexogramConfig.setBubbleInputEnabled(!NexogramConfig.isBubbleInputEnabled())
                listView.adapter?.update(true)
            }
            ItemId.SQUIRCLE_BUBBLES -> {
                val next = !NexogramConfig.isSquircleBubblesEnabled()
                NexogramConfig.setSquircleBubblesEnabled(next)
                org.telegram.messenger.SharedConfig.bubbleRadius = if (next) 18 else 12
                org.telegram.messenger.SharedConfig.saveConfig()
                listView.adapter?.update(true)
            }
            ItemId.MUSIC_ISLAND -> {
                NexogramConfig.setMusicIslandEnabled(!NexogramConfig.isMusicIslandEnabled())
                listView.adapter?.update(true)
            }
            ItemId.LOCAL_PREMIUM -> {
                NexogramConfig.setLocalPremiumEnabled(!NexogramConfig.isLocalPremiumEnabled())
                listView.adapter?.update(true)
            }
            ItemId.YANDEX_MUSIC_TOKEN -> {
                com.radolyn.ayugram.nexogram.NexogramYandexMusicHelper.showTokenDialog(parentActivity) {
                    listView.adapter?.update(true)
                }
            }
            ItemId.ANTI_TTL -> {
                NexogramConfig.setAntiTtlEnabled(!NexogramConfig.isAntiTtlEnabled())
                listView.adapter?.update(true)
            }
            ItemId.ANTI_TTL_ARCHIVE -> {
                NexogramAntiTtlHelper.showSavedTtlDialog(parentActivity)
            }
            ItemId.DICTATION -> NexogramDictationSettingsSheet.show(parentActivity ?: return, resourceProvider) {
                listView.adapter?.update(true)
            }
            ItemId.DESIGN_STUDIO -> presentFragment(NexogramDesignStudio())
            ItemId.CHAT_COLORS -> presentFragment(NexogramDesignStudio(NexogramStudioSession.Section.CHAT))
            ItemId.STARS_STATS -> presentFragment(com.radolyn.ayugram.nexogram.NexogramStarsStatsActivity())
            ItemId.NO_REFERRAL -> NexogramConfig.setNoReferralEnabled(!NexogramConfig.isNoReferralEnabled())
            ItemId.WRITE_LOCK_QUIET -> showWriteLockQuietHoursDialog()
            ItemId.LINK_PREVIEW -> NexogramConfig.setLinkPreviewEnabled(!NexogramConfig.isLinkPreviewEnabled())
            ItemId.MUSIC_THEME -> showMusicThemeDialog()
            ItemId.QR_LOGO -> QrSapphire.show(this) { listView.adapter?.update(true) }
            ItemId.VOICE_RECORD_COLOR -> presentFragment(NexogramDesignStudio(NexogramStudioSession.Section.RECORDING))
            ItemId.FEED_DIGEST -> presentFragment(com.radolyn.ayugram.nexogram.NexogramFeedDigestActivity())
            ItemId.WHATS_NEW -> presentFragment(com.radolyn.ayugram.nexogram.NexogramWhatsNewActivity())
            ItemId.CHECK_UPDATES -> {
                val act = parentActivity
                if (act != null) {
                    NexogramUpdater.checkForUpdates(act, false)
                }
            }
        }
        listView.adapter?.update(true)
    }

    private val musicModes = intArrayOf(R.string.NexogramMusicOff, R.string.NexogramMusicAuto, R.string.NexogramMusicOverride)

    private fun musicMode(): Int = when {
        !NexogramConfig.isMusicThemeEnabled() -> 0
        NexogramConfig.isMusicThemeOverrideEnabled() -> 2
        else -> 1
    }

    private fun showMusicThemeDialog() {
        val ctx = parentActivity ?: return
        val selected = musicMode()
        val hints = intArrayOf(R.string.NexogramMusicOffInfo, R.string.NexogramMusicAutoInfo, R.string.NexogramMusicOverrideInfo)
        val rows = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val builder = AlertDialog.Builder(ctx, resourceProvider)
            .setTitle(getString(R.string.NexogramMusicTitle))
            .setView(rows)
            .setNegativeButton(getString(R.string.Cancel), null)
        musicModes.forEachIndexed { index, title ->
            val row = org.telegram.ui.Cells.RadioButtonCell(ctx, true)
            row.setTextAndValue(getString(title), getString(hints[index]), index < musicModes.lastIndex, index == selected)
            row.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourceProvider), 2))
            row.setOnClickListener {
                builder.dismissRunnable.run()
                NexogramConfig.setMusicTheme(index != 0, index == 2)
                listView.adapter?.update(true)
            }
            rows.addView(row)
        }
        showDialog(builder.create())
    }

    private fun showWriteLockQuietHoursDialog() {
        val ctx = parentActivity ?: return
        val hours = intArrayOf(NexogramChatWriteLock.getQuietStartHour(), NexogramChatWriteLock.getQuietEndHour())
        val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val enabled = org.telegram.ui.Cells.TextCheckCell(ctx, 18, true, resourceProvider).apply {
            setTextAndCheck("Включить расписание", NexogramChatWriteLock.isQuietHoursEnabled(), true)
            setOnClickListener { setChecked(!isChecked) }
        }
        root.addView(enabled)
        val labels = arrayOf("Начало", "Конец")
        val pad = AndroidUtilities.dp(18f)
        for (index in hours.indices) {
            val row = android.widget.TextView(ctx).apply {
                setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
                textSize = 16f
                setPadding(pad, 0, pad, 0)
                minHeight = AndroidUtilities.dp(48f)
                gravity = android.view.Gravity.CENTER_VERTICAL
                background = Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourceProvider), 2)
            }
            fun update() {
                row.text = String.format(java.util.Locale.ROOT, "%s    %02d:00", labels[index], hours[index])
            }
            update()
            row.setOnClickListener {
                val choices = Array(24) { String.format(java.util.Locale.ROOT, "%02d:00", it) }
                org.telegram.ui.Components.AlertsCreator.createSingleChoiceDialog(ctx, choices, labels[index], hours[index]) { _, hour ->
                    if (hour == hours[1 - index]) {
                        Toast.makeText(ctx, "Начало и конец должны отличаться", Toast.LENGTH_SHORT).show()
                    } else {
                        hours[index] = hour
                        enabled.setChecked(true)
                        update()
                    }
                }.show()
            }
            root.addView(row)
        }
        root.addView(android.widget.TextView(ctx).apply {
            text = "Сейчас под замком · ${NexogramChatWriteLock.getLockedCount()}. В меню чата выберите «Только в тихие часы». Время местное."
            textSize = 14f
            setTextColor(Theme.getColor(Theme.key_dialogTextGray3, resourceProvider))
            setPadding(pad, pad / 2, pad, pad)
        })
        showDialog(AlertDialog.Builder(ctx, resourceProvider)
            .setTitle("Тихие часы для замка отправки")
            .setView(root)
            .setNegativeButton(getString(R.string.Cancel), null)
            .setPositiveButton(getString(R.string.Save)) { _, _ ->
                NexogramChatWriteLock.setQuietHours(hours[0], hours[1])
                NexogramChatWriteLock.setQuietHoursEnabled(enabled.isChecked)
                listView.adapter?.update(true)
            }.create())
    }

    private fun showFakeNotifyDialog() {
        val ctx = parentActivity ?: return
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        val pad = AndroidUtilities.dp(18f)
        box.setPadding(pad, AndroidUtilities.dp(8f), pad, AndroidUtilities.dp(4f))

        val senderInput = EditText(ctx)
        senderInput.hint = "Имя отправителя"
        val textInput = EditText(ctx)
        textInput.hint = "Текст уведомления"
        val delayInput = EditText(ctx)
        delayInput.hint = "Через сколько секунд (напр. 10)"
        delayInput.inputType = InputType.TYPE_CLASS_NUMBER
        delayInput.setText("10")

        box.addView(senderInput)
        box.addView(textInput)
        box.addView(delayInput)

        AlertDialog.Builder(ctx)
            .setTitle("Искусственное уведомление")
            .setView(box)
            .setPositiveButton("Запланировать") { _, _ ->
                val sender = senderInput.text.toString().trim().ifEmpty { "Nexogram" }
                val msg = textInput.text.toString().trim().ifEmpty { "Новое сообщение" }
                val sec = delayInput.text.toString().trim().toLongOrNull()?.coerceAtLeast(1L) ?: 10L
                val triggerSec = (System.currentTimeMillis() / 1000L) + sec
                val cloud = NexogramCloudClient.getInstance(ctx)
                if (cloud.isConfigured) {
                    Thread {
                        val serverId = cloud.createFakeNotification(sender, msg, "", triggerSec)
                        val localId = if (serverId > 0L) serverId else System.nanoTime()
                        if (serverId > 0L) {
                            cloud.ackFakeNotification(serverId, "android")
                        }
                        NexogramFakeNotifyHelper.scheduleLocalNotification(ctx, localId, sender, msg, "", triggerSec)
                    }.start()
                } else {
                    NexogramFakeNotifyHelper.scheduleLocalNotification(ctx, System.nanoTime(), sender, msg, "", triggerSec)
                }
                Toast.makeText(ctx, "Уведомление через $sec сек", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showInputDialog(title: String, initial: String, secret: Boolean, onSave: (String) -> Unit) {
        val ctx = parentActivity ?: return
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        val pad = AndroidUtilities.dp(18f)
        box.setPadding(pad, AndroidUtilities.dp(8f), pad, AndroidUtilities.dp(4f))
        val input = EditText(ctx)
        input.setText(initial)
        input.setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
        input.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText))
        if (secret) {
            input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        box.addView(input)
        AlertDialog.Builder(ctx)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Сохранить") { _, _ -> onSave(input.text.toString().trim()) }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showTimedOnlineDialog() {
        val ctx = parentActivity ?: return
        val options = arrayOf(
            "На 20 минут",
            "На 1 час",
            "На 3 часа",
            "На 5 часов",
            "Своё время (в минутах)...",
            "Постоянно (пока не выключу)",
            "Выключить онлайн-режим"
        )
        AlertDialog.Builder(ctx)
            .setTitle("Режим «В сети»")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> NexogramConfig.setAlwaysOnlineTimed(20L * 60_000L)
                    1 -> NexogramConfig.setAlwaysOnlineTimed(60L * 60_000L)
                    2 -> NexogramConfig.setAlwaysOnlineTimed(180L * 60_000L)
                    3 -> NexogramConfig.setAlwaysOnlineTimed(300L * 60_000L)
                    4 -> {
                        showInputDialog("Минут в сети (например, 45)", "30", false) { raw ->
                            val mins = raw.toLongOrNull() ?: 0L
                            if (mins > 0L) {
                                NexogramConfig.setAlwaysOnlineTimed(mins * 60_000L)
                                Toast.makeText(ctx, "Онлайн на $mins мин", Toast.LENGTH_SHORT).show()
                                listView.adapter?.update(true)
                            }
                        }
                        return@setItems
                    }
                    5 -> NexogramConfig.setAlwaysOnline24x7(true)
                    6 -> NexogramConfig.setAlwaysOnline24x7(false)
                }
                Toast.makeText(ctx, NexogramConfig.getAlwaysOnlineStatusSummary(), Toast.LENGTH_SHORT).show()
                listView.adapter?.update(true)
            }
            .show()
    }

    private fun showOnlineTrackerDialog() {
        val ctx = parentActivity ?: return
        val cloud = NexogramCloudClient.getInstance(ctx)
        if (!cloud.isConfigured) {
            Toast.makeText(ctx, "Сначала настройте URL и токен облака", Toast.LENGTH_SHORT).show()
            return
        }
        val pad = AndroidUtilities.dp(18f)
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, AndroidUtilities.dp(8f), pad, AndroidUtilities.dp(8f))
        }
        val loading = android.widget.TextView(ctx).apply {
            text = "Загрузка списка с сервера..."
            textSize = 13f
            setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
        }
        container.addView(loading)
        val scroll = android.widget.ScrollView(ctx).apply { addView(container) }

        AlertDialog.Builder(ctx)
            .setTitle("Трекер онлайна (24/7)")
            .setView(scroll)
            .setPositiveButton("Добавить ID") { _, _ -> showAddTrackedUserDialog() }
            .setNegativeButton("Закрыть", null)
            .show()

        lateinit var reload: () -> Unit
        reload = {
            Thread {
                val raw = cloud.onlineTrackerJson
                AndroidUtilities.runOnUIThread {
                    container.removeAllViews()
                    if (raw == null) {
                        container.addView(android.widget.TextView(ctx).apply {
                            text = "Не удалось загрузить данные с сервера"
                            setTextColor(0xFFE53935.toInt())
                        })
                        return@runOnUIThread
                    }
                    try {
                        val obj = org.json.JSONObject(raw)
                        val tracked = obj.optJSONArray("tracked")
                        val events = obj.optJSONArray("events")
                        if (tracked != null && tracked.length() > 0) {
                            container.addView(android.widget.TextView(ctx).apply {
                                text = "Отслеживаются:"
                                textSize = 13f
                                setTypeface(AndroidUtilities.bold())
                                setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
                                setPadding(0, 0, 0, AndroidUtilities.dp(6f))
                            })
                            for (i in 0 until tracked.length()) {
                                val u = tracked.getJSONObject(i)
                                val uid = u.optLong("user_id")
                                val lbl = u.optString("label", "User").ifEmpty { "User" }
                                val row = LinearLayout(ctx).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    gravity = android.view.Gravity.CENTER_VERTICAL
                                    setPadding(0, AndroidUtilities.dp(4f), 0, AndroidUtilities.dp(4f))
                                }
                                row.addView(android.widget.TextView(ctx).apply {
                                    text = "$lbl (ID $uid)"
                                    textSize = 14f
                                    setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
                                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                                row.addView(android.widget.TextView(ctx).apply {
                                    text = "✕"
                                    textSize = 16f
                                    setTextColor(0xFFE53935.toInt())
                                    setPadding(AndroidUtilities.dp(10f), AndroidUtilities.dp(4f), AndroidUtilities.dp(4f), AndroidUtilities.dp(4f))
                                    setOnClickListener {
                                        Thread {
                                            val ok = cloud.untrackOnlineTrackerUser(uid)
                                            AndroidUtilities.runOnUIThread {
                                                if (ok) reload() else Toast.makeText(ctx, "Ошибка удаления", Toast.LENGTH_SHORT).show()
                                            }
                                        }.start()
                                    }
                                })
                                container.addView(row)
                            }
                        } else {
                            container.addView(android.widget.TextView(ctx).apply {
                                text = "Пока нет отслеживаемых пользователей."
                                textSize = 13f
                                setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                            })
                        }
                        if (events != null && events.length() > 0) {
                            val sb = StringBuilder("\nПоследние события:\n")
                            val lim = Math.min(12, events.length())
                            val fmt = java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault())
                            for (i in 0 until lim) {
                                val e = events.getJSONObject(i)
                                val ts = e.optLong("observed_at_unix", 0L) * 1000L
                                sb.append("• ID ").append(e.optLong("user_id"))
                                    .append(" → ").append(e.optString("status", ""))
                                    .append(" (").append(fmt.format(java.util.Date(ts))).append(")\n")
                            }
                            container.addView(android.widget.TextView(ctx).apply {
                                text = sb.toString().trim()
                                textSize = 12.5f
                                setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                                setPadding(0, AndroidUtilities.dp(8f), 0, 0)
                            })
                        }
                    } catch (_: Throwable) {
                        container.addView(android.widget.TextView(ctx).apply {
                            text = "Ошибка разбора ответа сервера"
                            setTextColor(0xFFE53935.toInt())
                        })
                    }
                }
            }.start()
        }
        reload()
    }

    private fun showAddTrackedUserDialog() {
        val ctx = parentActivity ?: return
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        val pad = AndroidUtilities.dp(18f)
        box.setPadding(pad, AndroidUtilities.dp(8f), pad, AndroidUtilities.dp(4f))

        val uidInput = EditText(ctx)
        uidInput.hint = "User ID (например, 123456789)"
        uidInput.inputType = InputType.TYPE_CLASS_NUMBER
        val lblInput = EditText(ctx)
        lblInput.hint = "Имя / метка (необязательно)"
        box.addView(uidInput)
        box.addView(lblInput)

        AlertDialog.Builder(ctx)
            .setTitle("Отслеживать пользователя")
            .setView(box)
            .setPositiveButton("Добавить") { _, _ ->
                val uid = uidInput.text.toString().trim().toLongOrNull() ?: 0L
                val lbl = lblInput.text.toString().trim()
                if (uid <= 0L) {
                    Toast.makeText(ctx, "Введите корректный User ID", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                Thread {
                    val ok = NexogramCloudClient.getInstance(ctx).addOnlineTrackerUser(uid, lbl)
                    AndroidUtilities.runOnUIThread {
                        Toast.makeText(ctx, if (ok) "Добавлено в трекер 24/7" else "Ошибка добавления", Toast.LENGTH_SHORT).show()
                    }
                }.start()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showAutoRepliesDialog() {
        val ctx = parentActivity ?: return
        val cloud = NexogramCloudClient.getInstance(ctx)
        if (!cloud.isConfigured) {
            Toast.makeText(ctx, "Сначала настройте URL и токен облака", Toast.LENGTH_SHORT).show()
            return
        }
        val pad = AndroidUtilities.dp(18f)
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, AndroidUtilities.dp(8f), pad, AndroidUtilities.dp(8f))
        }
        container.addView(android.widget.TextView(ctx).apply {
            text = "Загрузка правил с сервера..."
            textSize = 13f
            setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
        })
        val scroll = android.widget.ScrollView(ctx).apply { addView(container) }

        AlertDialog.Builder(ctx)
            .setTitle("Автоответы 24/7")
            .setView(scroll)
            .setPositiveButton("Только новые чаты") { _, _ ->
                showInputDialog("Автоответ новым чатам (24ч)", "Сейчас занят, отвечу позже", false) { txt ->
                    if (txt.isEmpty()) return@showInputDialog
                    Thread {
                        val ok = cloud.createAutoReply(0L, "Новые чаты", "", txt, false, true, 24)
                        AndroidUtilities.runOnUIThread {
                            Toast.makeText(ctx, if (ok) "Правило для новых чатов создано!" else "Ошибка", Toast.LENGTH_SHORT).show()
                        }
                    }.start()
                }
            }
            .setNegativeButton("Закрыть", null)
            .show()

        lateinit var reload: () -> Unit
        reload = {
            Thread {
                val raw = cloud.listAutoRepliesJson()
                AndroidUtilities.runOnUIThread {
                    container.removeAllViews()
                    if (raw == null) {
                        container.addView(android.widget.TextView(ctx).apply {
                            text = "Не удалось загрузить правила с сервера"
                            setTextColor(0xFFE53935.toInt())
                        })
                        return@runOnUIThread
                    }
                    try {
                        val arr = org.json.JSONObject(raw).optJSONArray("rules")
                        if (arr != null && arr.length() > 0) {
                            for (i in 0 until arr.length()) {
                                val r = arr.getJSONObject(i)
                                val id = r.optLong("id")
                                val enabled = r.optBoolean("enabled")
                                val tgt = if (r.optBoolean("only_new_chats")) "Новые чаты" else r.optString("target_label", "Чат").ifEmpty { "Чат" }
                                val kw = r.optString("keywords", "")
                                val header = if (kw.isNotEmpty()) "$tgt ($kw)" else tgt
                                val card = LinearLayout(ctx).apply {
                                    orientation = LinearLayout.VERTICAL
                                    setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(8f))
                                }
                                val topRow = LinearLayout(ctx).apply {
                                    orientation = LinearLayout.HORIZONTAL
                                    gravity = android.view.Gravity.CENTER_VERTICAL
                                }
                                topRow.addView(android.widget.TextView(ctx).apply {
                                    text = header
                                    textSize = 14f
                                    setTypeface(AndroidUtilities.bold())
                                    setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
                                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                                topRow.addView(android.widget.TextView(ctx).apply {
                                    text = if (enabled) "ВКЛ" else "ВЫКЛ"
                                    textSize = 12f
                                    setTypeface(AndroidUtilities.bold())
                                    setTextColor(if (enabled) 0xFF2E7D32.toInt() else Theme.getColor(Theme.key_dialogTextGray3))
                                    setPadding(AndroidUtilities.dp(8f), AndroidUtilities.dp(4f), AndroidUtilities.dp(8f), AndroidUtilities.dp(4f))
                                    setOnClickListener {
                                        Thread {
                                            val ok = cloud.toggleAutoReply(id, !enabled)
                                            AndroidUtilities.runOnUIThread {
                                                if (ok) reload() else Toast.makeText(ctx, "Ошибка", Toast.LENGTH_SHORT).show()
                                            }
                                        }.start()
                                    }
                                })
                                topRow.addView(android.widget.TextView(ctx).apply {
                                    text = "✕"
                                    textSize = 15f
                                    setTextColor(0xFFE53935.toInt())
                                    setPadding(AndroidUtilities.dp(8f), AndroidUtilities.dp(4f), AndroidUtilities.dp(2f), AndroidUtilities.dp(4f))
                                    setOnClickListener {
                                        Thread {
                                            val ok = cloud.deleteAutoReply(id)
                                            AndroidUtilities.runOnUIThread {
                                                if (ok) reload() else Toast.makeText(ctx, "Ошибка удаления", Toast.LENGTH_SHORT).show()
                                            }
                                        }.start()
                                    }
                                })
                                card.addView(topRow)
                                card.addView(android.widget.TextView(ctx).apply {
                                    text = "→ " + r.optString("reply_text", "")
                                    textSize = 13f
                                    setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                                })
                                container.addView(card)
                            }
                        } else {
                            container.addView(android.widget.TextView(ctx).apply {
                                text = "Активных правил пока нет. Триггер для конкретного человека удобно ставить прямо в меню чата (⋮ → Автоответчик 24/7)."
                                textSize = 13f
                                setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                            })
                        }
                    } catch (_: Throwable) {
                        container.addView(android.widget.TextView(ctx).apply {
                            text = "Ошибка разбора ответа"
                            setTextColor(0xFFE53935.toInt())
                        })
                    }
                }
            }.start()
        }
        reload()
    }

    private fun getDeleteAnimationLabel(style: Int): String = when (style) {
        NexogramConfig.DELETE_ANIM_OFF -> "Отключено"
        NexogramConfig.DELETE_ANIM_THANOS -> "Распад в пыль"
        NexogramConfig.DELETE_ANIM_SHATTER -> "Кристальные осколки"
        NexogramConfig.DELETE_ANIM_PEEL -> "Отклеивание стикера"
        NexogramConfig.DELETE_ANIM_BLOCKS -> "Пиксельные блоки"
        NexogramConfig.DELETE_ANIM_SAND -> "Гравитационный песок"
        NexogramConfig.DELETE_ANIM_DROP -> "Капля"
        NexogramConfig.DELETE_ANIM_FOLD -> "Гармошка"
        NexogramConfig.DELETE_ANIM_VORTEX -> "Воронка"
        NexogramConfig.DELETE_ANIM_SURF -> "Прибой"
        NexogramConfig.DELETE_ANIM_CRT -> "Кинескоп"
        else -> "Кристальные осколки"
    }

    private fun showDeleteAnimationPicker() {
        val ctx = context ?: return
        val options = arrayOf(
            "Отключено" to "Обычное мгновенное исчезновение без эффекта.",
            "Распад в пыль" to "Сообщение рассыпается на пылинки слева направо.",
            "Кристальные осколки" to "Пузырь разбивается на стеклянные треугольники с бликом.",
            "Отклеивание стикера" to "Сообщение сворачивается и отклеивается с тенью.",
            "Пиксельные блоки" to "Крупные квадратные тайлы разлетаются и падают вниз.",
            "Гравитационный песок" to "Сообщение осыпается снизу вверх, как мелкий песок.",
            getDeleteAnimationLabel(NexogramConfig.DELETE_ANIM_DROP) to "Края плавно стягиваются в каплю у нижнего угла.",
            getDeleteAnimationLabel(NexogramConfig.DELETE_ANIM_FOLD) to "Пузырь складывается по шести сгибам и исчезает.",
            getDeleteAnimationLabel(NexogramConfig.DELETE_ANIM_VORTEX) to "Центр закручивается первым и увлекает края за собой.",
            getDeleteAnimationLabel(NexogramConfig.DELETE_ANIM_SURF) to "Гребень волны проходит по тексту и уносит его.",
            getDeleteAnimationLabel(NexogramConfig.DELETE_ANIM_CRT) to "Вспышка сжимается в тонкую линию и гаснет в точке."
        )
        var selected = NexogramConfig.getDeleteAnimationStyle().coerceIn(0, options.lastIndex)
        val pad = AndroidUtilities.dp(18f)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, AndroidUtilities.dp(10f), pad, AndroidUtilities.dp(4f))
        }

        val background = Theme.getColor(Theme.key_dialogBackground)
        val ink = Theme.getColor(Theme.key_dialogTextBlack)
        val muted = NexogramDesign.readable(Theme.getColor(Theme.key_dialogTextGray3), background, 4.5)
        val accent = NexogramDesign.readable(Theme.getColor(Theme.key_featuredStickers_addButton), background, 3.0)
        var speed = NexogramConfig.getDeleteAnimationSpeed()
        val motion = NexogramChoiceChip.motionEnabled()
        val deleteHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, AndroidUtilities.dp(10f))
        }
        val deleteBadge = com.radolyn.ayugram.nexogram.NexogramExpressive.animatedBadge(
            ctx, NexogramConfig.getExpressiveShape(), 38,
            androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 34),
            R.raw.nexogram_me_delete, 22, accent
        )
        deleteHeader.addView(deleteBadge, LinearLayout.LayoutParams(AndroidUtilities.dp(38f), AndroidUtilities.dp(38f)).apply {
            marginEnd = AndroidUtilities.dp(10f)
        })
        val effectName = android.widget.TextView(ctx).apply {
            textSize = 16f
            typeface = AndroidUtilities.bold()
            setTextColor(ink)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        deleteHeader.addView(effectName, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val time = android.widget.TextView(ctx).apply {
            textSize = 14f
            setTextColor(muted)
        }
        deleteHeader.addView(time)
        root.addView(deleteHeader)

        val preview = com.radolyn.ayugram.nexogram.NexogramDeletePreviewView(ctx, selected)
        preview.contentDescription = "Повторить анимацию удаления"
        root.addView(preview, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            AndroidUtilities.dp(100f)
        ))

        val descTv = android.widget.TextView(ctx).apply {
            textSize = 14f
            minLines = 2
            setTextColor(muted)
            setPadding(0, AndroidUtilities.dp(8f), 0, AndroidUtilities.dp(6f))
        }
        root.addView(descTv)

        // Horizontal choices keep the preview in sight and avoid two vertical scroll views
        // competing for the same gesture in landscape and split-screen.
        fun strip(choices: LinearLayout) = android.widget.HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            addView(choices)
            root.addView(this, LinearLayout.LayoutParams(-1, -2))
        }
        fun chip(row: LinearLayout, title: String): NexogramChoiceChip {
            val item = NexogramChoiceChip(ctx, title, 0, false).apply {
                colors(accent, background, ink)
                minHeight = AndroidUtilities.dp(48f)
            }
            row.addView(item, LinearLayout.LayoutParams(-2, -2).apply {
                if (row.childCount > 0) marginStart = AndroidUtilities.dp(6f)
            })
            return item
        }
        val choices = LinearLayout(ctx)
        val styles = strip(choices)
        val rows = options.map { chip(choices, it.first) }
        val tempo = LinearLayout(ctx).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        val speeds = strip(tempo)
        tempo.addView(android.widget.TextView(ctx).apply {
            text = "Темп"
            textSize = 14f
            setTextColor(muted)
        })
        val rates = listOf(75 to "0,75×", 100 to "1×", 125 to "1,25×", 150 to "1,5×")
        val buttons = rates.map { chip(tempo, it.second) }

        fun refreshRows(animate: Boolean) {
            val canPlay = selected != NexogramConfig.DELETE_ANIM_OFF && motion
            effectName.text = options[selected].first
            time.text = if (canPlay) "${preview.durationMs} мс" else ""
            descTv.text = if (!motion && selected != NexogramConfig.DELETE_ANIM_OFF)
                "Анимации отключены в системе." else options[selected].second
            preview.isClickable = canPlay
            preview.contentDescription = if (canPlay) "Повторить анимацию удаления" else "Образец сообщения"
            speeds.visibility = if (canPlay) View.VISIBLE else View.GONE
            rows.forEachIndexed { index, item -> item.checked(index == selected, animate) }
            buttons.forEachIndexed { index, item -> item.checked(rates[index].first == speed, animate) }
            val chosen = rows[selected]
            styles.post {
                val x = chosen.left - (styles.width - chosen.width) / 2
                if (animate && motion) styles.smoothScrollTo(x, 0) else styles.scrollTo(x, 0)
            }
            val rate = buttons[rates.indexOfFirst { it.first == speed }.coerceAtLeast(0)]
            speeds.post { speeds.scrollTo(rate.left - (speeds.width - rate.width) / 2, 0) }
        }
        rows.forEachIndexed { index, item ->
            item.setOnClickListener {
                selected = index
                preview.setStyle(index)
                refreshRows(true)
            }
        }
        buttons.forEachIndexed { index, item ->
            item.setOnClickListener {
                speed = rates[index].first
                preview.setSpeed(speed)
                refreshRows(true)
            }
        }
        refreshRows(false)
        AlertDialog.Builder(ctx)
            .setTitle("Анимация удаления сообщений")
            .setView(root)
            .setPositiveButton("Выбрать") { _, _ ->
                NexogramConfig.setDeleteAnimation(selected, speed)
                listView.adapter?.update(true)
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun showShatterCountDialog() {
        val ctx = context ?: return
        val pad = AndroidUtilities.dp(20f)
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, AndroidUtilities.dp(12f), pad, AndroidUtilities.dp(4f))
        }
        var current = NexogramConfig.getDeleteShatterCount()
        val valueTv = android.widget.TextView(ctx).apply {
            text = "Осколков: $current"
            textSize = 15f
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            setPadding(0, 0, 0, AndroidUtilities.dp(10f))
        }
        val seekBar = android.widget.SeekBar(ctx).apply {
            max = (120 - 12) / 2
            progress = ((current - 12) / 2).coerceIn(0, max)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                    current = 12 + p * 2
                    valueTv.text = "Осколков: $current"
                }
                override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {}
            })
        }
        container.addView(valueTv)
        container.addView(seekBar)

        val dlg = AlertDialog.Builder(ctx)
            .setTitle("Количество осколков")
            .setView(container)
            .setPositiveButton("Сохранить") { _, _ ->
                NexogramConfig.setDeleteShatterCount(current)
                listView.adapter?.update(true)
            }
            .setNegativeButton("Отмена", null)
            .create()
        dlg.show()
    }

    private fun showScheduledOnlineCloudDialog() {
        val ctx = parentActivity ?: return
        val client = NexogramCloudClient.getInstance(ctx)
        if (!client.isConfigured) {
            Toast.makeText(ctx, "Сначала настройте URL и токен облака", Toast.LENGTH_SHORT).show()
            return
        }

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AndroidUtilities.dp(18f), AndroidUtilities.dp(12f), AndroidUtilities.dp(18f), AndroidUtilities.dp(8f))
        }

        val infoTv = android.widget.TextView(ctx).apply {
            text = "Сервер сам выйдет в сеть от вашего аккаунта в нужное время, даже если телефон выключен."
            textSize = 13f
            setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
            setPadding(0, 0, 0, AndroidUtilities.dp(10f))
        }
        root.addView(infoTv)

        var selectedDurationSec = 180
        val durRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val durButtons = mutableListOf<android.widget.TextView>()
        val durations = listOf(30 to "30 сек", 180 to "3 мин", 300 to "5 мин", 900 to "15 мин")
        val refreshDurUi = {
            for (idx in durations.indices) {
                val active = durations[idx].first == selectedDurationSec
                val tv = durButtons[idx]
                val bg = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = AndroidUtilities.dp(10f).toFloat()
                    setColor(if (active) Theme.getColor(Theme.key_featuredStickers_addButton) else Theme.getColor(Theme.key_windowBackgroundGray))
                }
                tv.background = bg
                tv.setTextColor(if (active) Theme.getColor(Theme.key_featuredStickers_buttonText) else Theme.getColor(Theme.key_dialogTextBlack))
            }
        }
        for ((sec, label) in durations) {
            val tv = android.widget.TextView(ctx).apply {
                text = label
                textSize = 12.5f
                typeface = AndroidUtilities.bold()
                gravity = android.view.Gravity.CENTER
                setPadding(AndroidUtilities.dp(8f), AndroidUtilities.dp(8f), AndroidUtilities.dp(8f), AndroidUtilities.dp(8f))
                setOnClickListener {
                    selectedDurationSec = sec
                    refreshDurUi()
                }
            }
            durButtons.add(tv)
            durRow.addView(tv, org.telegram.ui.Components.LayoutHelper.createLinear(0, 34, 1f, 3, 0, 3, 0))
        }
        refreshDurUi()
        root.addView(durRow, org.telegram.ui.Components.LayoutHelper.createLinear(org.telegram.ui.Components.LayoutHelper.MATCH_PARENT, 36, 0f, 0f, 0f, 12f))

        val tasksContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        val statusTv = android.widget.TextView(ctx).apply {
            text = "Загрузка расписания с сервера..."
            textSize = 13f
            setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
            setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(6f))
        }
        tasksContainer.addView(statusTv)
        val tasksScroll = android.widget.ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = true
            addView(tasksContainer)
        }
        val maxScrollH = AndroidUtilities.dp(240f)
        root.addView(tasksScroll, org.telegram.ui.Components.LayoutHelper.createLinear(
            org.telegram.ui.Components.LayoutHelper.MATCH_PARENT,
            org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT,
            0f, 0f, 0f, 8f
        ).also { lp ->
            tasksScroll.post {
                if (tasksScroll.height > maxScrollH) {
                    lp.height = maxScrollH
                    tasksScroll.layoutParams = lp
                }
            }
        })

        lateinit var reloadTasks: () -> Unit
        reloadTasks = {
            Thread {
                val raw = client.listScheduledOnlineJson()
                AndroidUtilities.runOnUIThread {
                    tasksContainer.removeAllViews()
                    if (raw == null) {
                        val errTv = android.widget.TextView(ctx).apply {
                            text = "Не удалось загрузить расписание с сервера"
                            textSize = 13f
                            setTextColor(0xFFE53935.toInt())
                        }
                        tasksContainer.addView(errTv)
                        return@runOnUIThread
                    }
                    try {
                        val arr = org.json.JSONObject(raw).optJSONArray("tasks")
                        if (arr == null || arr.length() == 0) {
                            val emptyTv = android.widget.TextView(ctx).apply {
                                text = "Запланированных входов пока нет"
                                textSize = 13f
                                setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
                            }
                            tasksContainer.addView(emptyTv)
                            return@runOnUIThread
                        }
                        val tz = java.util.TimeZone.getDefault()
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val taskId = obj.optLong("id")
                            val execAt = obj.optLong("execute_at_unix")
                            val dur = obj.optLong("duration_sec", 15)
                            val st = obj.optString("status", "pending")
                            val lbl = obj.optString("label", "")

                            val row = LinearLayout(ctx).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = android.view.Gravity.CENTER_VERTICAL
                                setPadding(AndroidUtilities.dp(10f), AndroidUtilities.dp(8f), AndroidUtilities.dp(10f), AndroidUtilities.dp(8f))
                                background = android.graphics.drawable.GradientDrawable().apply {
                                    cornerRadius = AndroidUtilities.dp(12f).toFloat()
                                    setColor(Theme.getColor(Theme.key_windowBackgroundGray))
                                }
                            }
                            val textTv = android.widget.TextView(ctx).apply {
                                text = com.radolyn.ayugram.nexogram.NexogramScheduledOnlineLogic.formatTaskSummary(execAt, dur, st, lbl, tz)
                                textSize = 12.5f
                                setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
                            }
                            row.addView(textTv, org.telegram.ui.Components.LayoutHelper.createLinear(0, org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0))
                            val delTv = android.widget.TextView(ctx).apply {
                                text = "Удалить"
                                textSize = 12.5f
                                typeface = AndroidUtilities.bold()
                                setTextColor(0xFFE53935.toInt())
                                setPadding(AndroidUtilities.dp(6f), AndroidUtilities.dp(4f), AndroidUtilities.dp(6f), AndroidUtilities.dp(4f))
                                setOnClickListener {
                                    Thread {
                                        val ok = client.deleteScheduledOnline(taskId)
                                        AndroidUtilities.runOnUIThread {
                                            if (ok) reloadTasks() else Toast.makeText(ctx, "Ошибка удаления", Toast.LENGTH_SHORT).show()
                                        }
                                    }.start()
                                }
                            }
                            row.addView(delTv)
                            tasksContainer.addView(row, org.telegram.ui.Components.LayoutHelper.createLinear(org.telegram.ui.Components.LayoutHelper.MATCH_PARENT, org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 6f))
                        }
                    } catch (e: Exception) {
                        val parseErr = android.widget.TextView(ctx).apply {
                            text = "Ошибка разбора ответа сервера"
                            textSize = 13f
                            setTextColor(0xFFE53935.toInt())
                        }
                        tasksContainer.addView(parseErr)
                    }
                }
            }.start()
        }

        val submitSchedule = { execUnixSec: Long, label: String ->
            val err = com.radolyn.ayugram.nexogram.NexogramScheduledOnlineLogic.validate(
                execUnixSec, System.currentTimeMillis() / 1000L, selectedDurationSec
            )
            if (err != null) {
                Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
            } else {
                Thread {
                    val ok = client.createScheduledOnline(execUnixSec, selectedDurationSec, label)
                    AndroidUtilities.runOnUIThread {
                        if (ok) {
                            Toast.makeText(ctx, "Запланировано на сервере", Toast.LENGTH_SHORT).show()
                            reloadTasks()
                        } else {
                            Toast.makeText(ctx, "Не удалось запланировать на сервере", Toast.LENGTH_SHORT).show()
                        }
                    }
                }.start()
            }
        }

        val presetsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val btn4am = android.widget.TextView(ctx).apply {
            text = "В 04:00"
            textSize = 13f
            typeface = AndroidUtilities.bold()
            gravity = android.view.Gravity.CENTER
            setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = AndroidUtilities.dp(12f).toFloat()
                setColor(Theme.getColor(Theme.key_featuredStickers_addButton))
            }
            setOnClickListener {
                val atSec = com.radolyn.ayugram.nexogram.NexogramScheduledOnlineLogic.computeNextOccurrenceSec(
                    4, 0, System.currentTimeMillis(), java.util.TimeZone.getDefault()
                )
                submitSchedule(atSec, "04:00")
            }
        }
        val btnPick = android.widget.TextView(ctx).apply {
            text = "Выбрать время..."
            textSize = 13f
            typeface = AndroidUtilities.bold()
            gravity = android.view.Gravity.CENTER
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = AndroidUtilities.dp(12f).toFloat()
                setColor(Theme.getColor(Theme.key_windowBackgroundGray))
            }
            setOnClickListener {
                val cal = java.util.Calendar.getInstance()
                cal.add(java.util.Calendar.HOUR_OF_DAY, 1)
                android.app.DatePickerDialog(ctx, { _, y, m, d ->
                    cal.set(y, m, d)
                    android.app.TimePickerDialog(ctx, { _, hh, mm ->
                        cal.set(java.util.Calendar.HOUR_OF_DAY, hh)
                        cal.set(java.util.Calendar.MINUTE, mm)
                        cal.set(java.util.Calendar.SECOND, 0)
                        submitSchedule(cal.timeInMillis / 1000L, String.format(java.util.Locale.US, "%02d:%02d", hh, mm))
                    }, cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), true).show()
                }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
            }
        }
        presetsRow.addView(btn4am, org.telegram.ui.Components.LayoutHelper.createLinear(0, 40, 1f, 0, 0, 4, 0))
        presetsRow.addView(btnPick, org.telegram.ui.Components.LayoutHelper.createLinear(0, 40, 1.3f, 4, 0, 0, 0))
        root.addView(presetsRow, org.telegram.ui.Components.LayoutHelper.createLinear(org.telegram.ui.Components.LayoutHelper.MATCH_PARENT, 40, 0f, 12f, 0f, 4f))

        reloadTasks()

        AlertDialog.Builder(ctx)
            .setTitle("Вход по расписанию (Cloud)")
            .setView(root)
            .setPositiveButton("Закрыть", null)
            .show()
    }

    companion object {
        @JvmStatic
        fun openSection(name: String): NexogramPreferencesActivity {
            val section = NexogramSection.entries.firstOrNull { it.name == name }
            return NexogramPreferencesActivity(section)
        }
    }
}
