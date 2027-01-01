package com.radolyn.ayugram.nexogram.preferences

import android.content.Context
import android.text.InputType
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.radolyn.ayugram.nexogram.NexogramAntiTtlHelper
import com.radolyn.ayugram.nexogram.NexogramArchiveClient
import com.radolyn.ayugram.nexogram.NexogramArchiveView
import com.radolyn.ayugram.nexogram.NexogramChatWriteLock
import com.radolyn.ayugram.nexogram.NexogramChoiceChip
import com.radolyn.ayugram.nexogram.NexogramCloudClient
import com.radolyn.ayugram.nexogram.NexogramConfig
import com.radolyn.ayugram.nexogram.NexogramDeletePreviewView
import com.radolyn.ayugram.nexogram.NexogramDesign
import com.radolyn.ayugram.nexogram.NexogramDesignStudio
import com.radolyn.ayugram.nexogram.NexogramDictationSettingsSheet
import com.radolyn.ayugram.nexogram.NexogramExpressive
import com.radolyn.ayugram.nexogram.NexogramFakeNotifyHelper
import com.radolyn.ayugram.nexogram.NexogramFeedDigestActivity
import com.radolyn.ayugram.nexogram.NexogramRoundVideoQuality
import com.radolyn.ayugram.nexogram.NexogramScheduledOnlineLogic
import com.radolyn.ayugram.nexogram.NexogramStarsStatsActivity
import com.radolyn.ayugram.nexogram.NexogramStudioSession
import com.radolyn.ayugram.nexogram.NexogramUpdater
import com.radolyn.ayugram.nexogram.NexogramVoiceColorLogic
import com.radolyn.ayugram.nexogram.NexogramWhatsNewActivity
import com.radolyn.ayugram.nexogram.NexogramYandexMusicHelper
import com.radolyn.ayugram.nexogram.preferences.NexogramSetting as ItemId
import java.util.ArrayList
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.MessagesController
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.Utilities
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Cells.RadioButtonCell
import org.telegram.ui.Cells.TextCheckCell
import org.telegram.ui.Cells.TextDetailSettingsCell
import org.telegram.ui.Components.AlertsCreator
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.RecyclerListView
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.Components.UniversalFragment
import org.telegram.ui.Components.UniversalRecyclerView
import org.telegram.ui.QrShare.QrSapphire
import org.telegram.utils.recorder.round.RoundVideoSession
import org.telegram.utils.roundvideo.RoundVideoShapes
import org.telegram.utils.settings.SharedSettings

class NexogramPreferencesActivity private constructor(
    private val section: NexogramSection?
) : UniversalFragment() {

    constructor() : this(null)

    public override fun getTitle(): String = section?.title ?: "NexoGram"

    override fun onResume() {
        super.onResume()
        refreshSettings(false)
    }

    private fun refreshSettings(animated: Boolean = true) {
        if (!isFinished) listView?.adapter?.update(animated)
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float) = false

    // A native clickable factory keeps the subtitle separate from the value column.
    // These cells cannot leak their two-line layout to a recycled one-line TextCell.
    private object Details : UItem.UItemFactory<TextDetailSettingsCell>() {
        init { UItem.UItemFactory.setup(this) }

        fun row(rowId: Int, title: CharSequence, icon: Int, subtext: CharSequence): UItem =
            UItem.ofFactory(Details::class.java).apply {
                id = rowId
                text = title
                iconResId = icon
                this.subtext = subtext
            }

        override fun createView(
            context: Context, list: RecyclerListView?, account: Int, guid: Int,
            provider: Theme.ResourcesProvider?
        ) = TextDetailSettingsCell(context).apply {
            setMultilineDetail(true)
            valueTextView.maxLines = Int.MAX_VALUE
            minimumHeight = AndroidUtilities.dp(64f)
        }

        override fun bindView(
            view: View, item: UItem, divider: Boolean, adapter: UniversalAdapter,
            list: UniversalRecyclerView?
        ) {
            val cell = view as TextDetailSettingsCell
            cell.setTextAndValueAndIcon(item.text.toString(), item.subtext, item.iconResId, divider)
            cell.contentDescription = item.text.toString() + ". " + item.subtext
        }

        override fun contentsEquals(a: UItem, b: UItem): Boolean =
            a.itemEquals(b) && a.enabled == b.enabled
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        if (section == null) {
            items.add(settingRow(ItemId.WHATS_NEW))
            items.add(UItem.asShadow(null))
            items.add(UItem.asHeader("Приложение"))
            for (page in NexogramSection.entries) {
                if (page == NexogramSection.ONLINE) {
                    items.add(UItem.asShadow(null))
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
                items.add(Details.row(page.id, page.title, icon, subtext = page.hint))
            }
            items.add(UItem.asShadow(null))
            items.add(settingRow(ItemId.CHECK_UPDATES))
            items.add(UItem.asShadow(null))
            return
        }

        val shatter = section == NexogramSection.APPEARANCE && usesShatter()
        for (setting in section.settings) {
            if (!setting.isVisible(shatter)) continue
            when (setting) {
                ItemId.SEND_READ -> items.add(UItem.asShadow("Режим призрака временно скрывает прочтение, набор текста и статус в сети. После выключения вернутся ваши настройки."))
                ItemId.ELAPSED_TIME -> startGroup(items, "Сообщения и статус")
                ItemId.BLACK_HOLE_DELETE -> startGroup(items, "Удаление сообщений")
                ItemId.LOCAL_PREMIUM -> startGroup(items, "Профиль")
                ItemId.AUTO_REPLIES -> startGroup(items, "Автоматизация")
                ItemId.ANTI_TTL -> startGroup(items, "Исчезающие медиа")
                ItemId.VAULT_PIN -> startGroup(items, "Сейф")
                ItemId.CLEAR_ARCHIVE -> items.add(UItem.asShadow(null))
                ItemId.SCHEDULED_ONLINE_CLOUD -> startGroup(items, "Nexogram Cloud")
                ItemId.AUTO_TRANSCRIBE -> startGroup(items, "Расшифровка и ИИ")
                else -> Unit
            }
            items.add(settingRow(setting))
            if (setting == ItemId.ELAPSED_TIME) {
                items.add(UItem.asShadow(getString(R.string.NexogramPrefElapsedTimeHint)))
            } else if (setting == ItemId.ROUND_VIDEO_BAKE_SHAPE) {
                items.add(UItem.asShadow(
                    getString(R.string.NexogramRoundIphoneModeHint) + "\n\n" +
                    getString(R.string.NexogramRoundBakeShapeHint)
                ))
            }
        }
        val hint = when (section) {
            NexogramSection.APPEARANCE -> "Локальный Premium меняет доступное на устройстве оформление. Подписка Telegram остаётся прежней."
            NexogramSection.ONLINE -> "При включении постоянного онлайна режим призрака выключится."
            NexogramSection.CLOUD -> "Адрес и токен нужны для подключения к серверу Nexogram."
            else -> null
        }
        items.add(if (hint == null) UItem.asShadow(null) else UItem.asShadow(hint))
    }

    private fun usesShatter() =
        NexogramConfig.getDeleteAnimationStyle() == NexogramConfig.DELETE_ANIM_SHATTER

    private fun startGroup(items: ArrayList<UItem>, title: String) {
        items.add(UItem.asShadow(null))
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
            ItemId.WRITE_LOCK_QUIET -> Details.row(id, "Тихие часы для замка отправки",
                R.drawable.msg_permissions, subtext = NexogramChatWriteLock.quietHoursSummary())

            ItemId.DESIGN_STUDIO -> Details.row(id, getString(R.string.NexogramPrefStudioTitle),
                R.drawable.msg_palette, subtext = NexogramDesignStudio.summary())
            ItemId.CHAT_COLORS -> Details.row(id, getString(R.string.NexogramPrefStudioQuickChatColors),
                R.drawable.msg_message, subtext = getString(R.string.NexogramPrefStudioQuickChatColorsHint))
            ItemId.STARS_STATS -> Details.row(id, getString(R.string.NexogramPrefStarsTitle),
                R.drawable.settings_stars, subtext = getString(R.string.NexogramPrefStarsHint))
            ItemId.QR_LOGO -> Details.row(id, getString(R.string.NexogramPrefQrLogo),
                R.drawable.msg_qrcode, subtext = "Sapphire · " + NexogramConfig.getQrStyle().title)
            ItemId.ROUND_VIDEO_SHAPE -> Details.row(id, "Форма видеосообщений", R.drawable.msg_video,
                subtext = roundPicker?.label?.run() ?: stockShapeLabel())
            ItemId.ROUND_VIDEO_QUALITY -> Details.row(id, getString(R.string.NexogramRoundQualityTitle),
                R.drawable.msg_video, subtext = roundVideoQualitySummary())
            ItemId.ROUND_VIDEO_IPHONE_MODE -> toggle(
                getString(R.string.NexogramRoundIphoneMode),
                NexogramConfig.isRoundVideoIphoneMode()
            )
            ItemId.ROUND_VIDEO_BAKE_SHAPE -> toggle(
                getString(R.string.NexogramRoundBakeShape),
                NexogramConfig.isRoundVideoBakeShapeEnabled()
            )
            ItemId.ELAPSED_TIME -> toggle(getString(R.string.NexogramPrefElapsedTime), NexogramConfig.isElapsedTimeEnabled())
            ItemId.SHOW_GIFT_CAPTIONS -> toggle("Подписи под подарками", NexogramConfig.isShowGiftCaptions())
            ItemId.NEW_PROFILE_DESIGN -> toggle(getString(R.string.NexogramNewProfileDesign), NexogramConfig.isNewProfileDesignEnabled())
            ItemId.GIFT_MARKET -> toggle(getString(R.string.NexogramGiftMarketRow), NexogramConfig.isGiftMarketEnabled())
            ItemId.BUBBLE_INPUT -> toggle("Поле ввода пузырём", NexogramConfig.isBubbleInputEnabled())
            ItemId.SQUIRCLE_BUBBLES -> toggle("Сглаженные углы сообщений", NexogramConfig.isSquircleBubblesEnabled())
            ItemId.BLACK_HOLE_DELETE -> action("Анимация удаления", getDeleteAnimationLabel(NexogramConfig.getDeleteAnimationStyle()))
            ItemId.DELETE_SHATTER_COUNT -> action("Количество осколков", NexogramConfig.getDeleteShatterCount().toString())
            ItemId.LOCAL_PREMIUM -> toggle("Локальный Premium", NexogramConfig.isLocalPremiumEnabled())

            ItemId.HIDE_FORWARD_AUTHOR -> toggle("Пересылать без автора по умолчанию", NexogramConfig.isHideAuthorOnForward())
            ItemId.LINK_PREVIEW -> toggle(getString(R.string.NexogramPrefLinkPreviewToggle), NexogramConfig.isLinkPreviewEnabled())
            ItemId.SCHEDULED_SEND -> toggle("Задерживать отправку на 10 секунд", NexogramConfig.isUseScheduledMessages())
            ItemId.DISABLE_ADS -> toggle("Отключить рекламу в каналах", NexogramConfig.isDisableAds())
            ItemId.AUTO_REPLIES -> UItem.asButton(id, "Автоответы и триггеры")
            ItemId.FAKE_NOTIFY -> UItem.asButton(id, "Запланировать тестовое уведомление")

            ItemId.SAVE_DELETED -> toggle("Сохранять удалённые сообщения", NexogramConfig.isSaveDeletedMessages())
            ItemId.SAVE_EDITED -> toggle("Сохранять историю правок", NexogramConfig.isSaveEditedMessages())
            ItemId.VIEW_ARCHIVE -> action(getString(R.string.NexogramPrefArchiveTitle), getString(R.string.NexogramPrefArchiveSyncHint))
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
            ItemId.MUSIC_THEME -> Details.row(id, getString(R.string.NexogramPrefMusicTitle),
                R.drawable.msg_palette, subtext = getString(musicModes[musicMode().ordinal]))
            ItemId.YANDEX_MUSIC_TOKEN -> action("Яндекс Музыка", if (NexogramConfig.getYandexMusicToken().isNotEmpty()) "Подключено" else "Подключить")
            ItemId.CLOUD_URL -> action("Адрес сервера", NexogramConfig.getCloudUrl())
            ItemId.CLOUD_TOKEN -> action("Токен облака", configured(NexogramConfig.getCloudToken().isNotEmpty()))
            ItemId.FEED_DIGEST -> Details.row(id, "Сводка каналов", R.drawable.msg_message,
                subtext = "Новости без повторов за сутки или неделю")
            ItemId.WHATS_NEW -> Details.row(id, "Что нового",
                R.drawable.msg_info, subtext = NexogramWhatsNewActivity.menuSubtext())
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
        val itemId = NexogramSection.action(section, item.id) ?: return
        if (section == NexogramSection.APPEARANCE && !itemId.isVisible(usesShatter())) return
        when (itemId) {
            ItemId.GHOST_MASTER -> {
                NexogramConfig.setGhostModeEnabled(!NexogramConfig.isGhostModeEnabled())
            }
            ItemId.SEND_READ -> {
                NexogramConfig.setSendReadPackets(!NexogramConfig.isSendReadPacketsRaw())
            }
            ItemId.SEND_TYPING -> {
                NexogramConfig.setSendUploadProgress(!NexogramConfig.isSendUploadProgressRaw())
            }
            ItemId.SEND_ONLINE -> {
                NexogramConfig.setSendOnlinePackets(!NexogramConfig.isSendOnlinePacketsRaw())
            }
            ItemId.STORY_GHOST -> {
                NexogramConfig.setStoryGhostMode(!NexogramConfig.isStoryGhostMode())
            }
            ItemId.MARK_READ_AFTER_SEND -> {
                NexogramConfig.setMarkReadAfterSend(!NexogramConfig.isMarkReadAfterSend())
            }
            ItemId.SCHEDULED_SEND -> {
                NexogramConfig.setUseScheduledMessages(!NexogramConfig.isUseScheduledMessages())
            }
            ItemId.SAVE_DELETED -> {
                NexogramConfig.setSaveDeletedMessages(!NexogramConfig.isSaveDeletedMessages())
                NexogramArchiveClient.request(currentAccount, true)
            }
            ItemId.SAVE_EDITED -> {
                NexogramConfig.setSaveEditedMessages(!NexogramConfig.isSaveEditedMessages())
                NexogramArchiveClient.request(currentAccount, true)
            }
            ItemId.HIDE_FORWARD_AUTHOR -> {
                NexogramConfig.setHideAuthorOnForward(!NexogramConfig.isHideAuthorOnForward())
            }
            ItemId.DISABLE_ADS -> {
                NexogramConfig.setDisableAds(!NexogramConfig.isDisableAds())
            }
            ItemId.VIEW_ARCHIVE -> NexogramArchiveView.open(this, 0L)
            ItemId.CLEAR_ARCHIVE -> NexogramArchiveView.confirmClear(this, false)
            ItemId.CLOUD_URL -> showInputDialog("URL облачного сервера", NexogramConfig.getCloudUrl(), false) { v ->
                NexogramConfig.setCloudUrl(v)
                NexogramCloudClient.getInstance(parentActivity ?: return@showInputDialog).setServerUrl(v)
                NexogramArchiveClient.request(currentAccount, true)
            }
            ItemId.CLOUD_TOKEN -> showInputDialog("Токен сервера (SYNC_AUTH_TOKEN)", NexogramConfig.getCloudToken(), true) { v ->
                NexogramConfig.setCloudToken(v)
                NexogramCloudClient.getInstance(parentActivity ?: return@showInputDialog).setAuthToken(v)
                NexogramArchiveClient.request(currentAccount, true)
            }
            ItemId.ALWAYS_ONLINE -> {
                val next = !NexogramConfig.isAlwaysOnlineActiveNow()
                val wasGhost = NexogramConfig.isGhostModeEnabled()
                NexogramConfig.setAlwaysOnline24x7(next)
                if (next && wasGhost) {
                    Toast.makeText(parentActivity, "Режим призрака выключен для онлайна", Toast.LENGTH_SHORT).show()
                }
            }
            ItemId.TIMED_ONLINE -> showTimedOnlineDialog()
            ItemId.SCHEDULED_ONLINE_CLOUD -> showScheduledOnlineCloudDialog()
            ItemId.ONLINE_TRACKER -> showOnlineTrackerDialog()
            ItemId.AUTO_REPLIES -> showAutoRepliesDialog()
            ItemId.VAULT_PIN -> showVaultPinDialog()
            ItemId.FAKE_NOTIFY -> showFakeNotifyDialog()
            ItemId.AI_PROVIDER -> {
                val providers = arrayOf("gemini", "openai", "groq", "openrouter", "deepseek")
                AlertDialog.Builder(parentActivity ?: return, resourceProvider)
                    .setTitle("Провайдер ИИ")
                    .setItems(providers) { _, which ->
                        val chosen = providers[which]
                        NexogramConfig.setAiProvider(chosen)
                        context?.let { NexogramCloudClient.getInstance(it).setAiProvider(chosen) }
                        refreshSettings()
                    }
                    .presentDialog()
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
            }
            ItemId.AUTO_TRANSCRIBE -> {
                NexogramConfig.setAutoTranscribeVoice(!NexogramConfig.isAutoTranscribeVoice())
            }
            ItemId.ROUND_VIDEO_SHAPE -> {
                val picker = roundPicker
                if (picker == null) showStockShapePicker()
                else picker.open.run(this, Runnable { refreshSettings() })
            }
            ItemId.ROUND_VIDEO_QUALITY -> showRoundVideoQualityPicker()
            ItemId.ROUND_VIDEO_IPHONE_MODE -> {
                NexogramConfig.setRoundVideoIphoneMode(!NexogramConfig.isRoundVideoIphoneMode())
            }
            ItemId.ROUND_VIDEO_BAKE_SHAPE -> {
                NexogramConfig.setRoundVideoBakeShapeEnabled(!NexogramConfig.isRoundVideoBakeShapeEnabled())
            }
            ItemId.ELAPSED_TIME -> {
                NexogramConfig.setElapsedTimeEnabled(!NexogramConfig.isElapsedTimeEnabled())
            }
            ItemId.SHOW_GIFT_CAPTIONS -> {
                NexogramConfig.setShowGiftCaptions(!NexogramConfig.isShowGiftCaptions())
            }
            ItemId.NEW_PROFILE_DESIGN -> {
                NexogramConfig.setNewProfileDesignEnabled(!NexogramConfig.isNewProfileDesignEnabled())
            }
            ItemId.GIFT_MARKET -> {
                NexogramConfig.setGiftMarketEnabled(!NexogramConfig.isGiftMarketEnabled())
            }
            ItemId.BLACK_HOLE_DELETE -> {
                showDeleteAnimationPicker()
            }
            ItemId.DELETE_SHATTER_COUNT -> {
                showShatterCountDialog()
            }
            ItemId.BUBBLE_INPUT -> {
                NexogramConfig.setBubbleInputEnabled(!NexogramConfig.isBubbleInputEnabled())
            }
            ItemId.SQUIRCLE_BUBBLES -> {
                val next = !NexogramConfig.isSquircleBubblesEnabled()
                NexogramConfig.setSquircleBubblesEnabled(next)
                SharedConfig.bubbleRadius = if (next) 18 else 12
                MessagesController.getGlobalMainSettings().edit()
                    .putInt("bubbleRadius", SharedConfig.bubbleRadius).apply()
            }
            ItemId.MUSIC_ISLAND -> {
                NexogramConfig.setMusicIslandEnabled(!NexogramConfig.isMusicIslandEnabled())
            }
            ItemId.LOCAL_PREMIUM -> {
                NexogramConfig.setLocalPremiumEnabled(!NexogramConfig.isLocalPremiumEnabled())
            }
            ItemId.YANDEX_MUSIC_TOKEN -> {
                NexogramYandexMusicHelper.showTokenDialog(parentActivity ?: return) {
                    refreshSettings()
                }
            }
            ItemId.ANTI_TTL -> {
                NexogramConfig.setAntiTtlEnabled(!NexogramConfig.isAntiTtlEnabled())
            }
            ItemId.ANTI_TTL_ARCHIVE -> {
                NexogramAntiTtlHelper.showSavedTtlDialog(parentActivity ?: return)
            }
            ItemId.DICTATION -> NexogramDictationSettingsSheet.show(parentActivity ?: return, resourceProvider) {
            }
            ItemId.DESIGN_STUDIO -> presentFragment(NexogramDesignStudio())
            ItemId.CHAT_COLORS -> presentFragment(NexogramDesignStudio(NexogramStudioSession.Section.CHAT))
            ItemId.STARS_STATS -> presentFragment(NexogramStarsStatsActivity())
            ItemId.NO_REFERRAL -> NexogramConfig.setNoReferralEnabled(!NexogramConfig.isNoReferralEnabled())
            ItemId.WRITE_LOCK_QUIET -> showWriteLockQuietHoursDialog()
            ItemId.LINK_PREVIEW -> NexogramConfig.setLinkPreviewEnabled(!NexogramConfig.isLinkPreviewEnabled())
            ItemId.MUSIC_THEME -> showMusicThemeDialog()
            ItemId.QR_LOGO -> QrSapphire.show(this) { refreshSettings() }
            ItemId.VOICE_RECORD_COLOR -> presentFragment(NexogramDesignStudio(NexogramStudioSession.Section.RECORDING))
            ItemId.FEED_DIGEST -> presentFragment(NexogramFeedDigestActivity())
            ItemId.WHATS_NEW -> presentFragment(NexogramWhatsNewActivity())
            ItemId.CHECK_UPDATES -> {
                val act = parentActivity
                if (act != null) {
                    NexogramUpdater.checkForUpdates(act, false)
                }
            }
        }
        refreshSettings()
    }

    // Stock-only fallback. Both parts compile independently and use Telegram's
    // own preference key. The host can register the live picker at startup.
    private val stockShapes = linkedMapOf(
        RoundVideoShapes.CIRCLE to "Круг",
        RoundVideoShapes.SQUIRCLE to "Сквиркл",
        RoundVideoShapes.HEART to "Сердце",
        RoundVideoShapes.HEXAGON to "Шестиугольник"
    )

    private fun stockShapeLabel(): String {
        val id = try {
            MessagesController.getGlobalMainSettings().getInt("vm_last_shape", RoundVideoShapes.CIRCLE)
        } catch (_: ClassCastException) {
            RoundVideoShapes.CIRCLE
        }
        return stockShapes[id] ?: stockShapes.getValue(RoundVideoShapes.CIRCLE)
    }

    private fun showStockShapePicker() {
        val ctx = parentActivity ?: return
        val names = stockShapes.values.toTypedArray()
        val ids = stockShapes.keys.toIntArray()
        showDialog(AlertsCreator.createSingleChoiceDialog(
            ctx, names, "Форма видеосообщений", names.indexOf(stockShapeLabel())
        ) { _, index ->
            if (index in ids.indices) {
                MessagesController.getGlobalMainSettings().edit().putInt("vm_last_shape", ids[index]).apply()
                refreshSettings()
            }
        })
    }

    private fun roundVideoQualitySummary(): String {
        val iphone = NexogramConfig.isRoundVideoIphoneMode()
        val effective = NexogramRoundVideoQuality.effectiveResolution(
            SharedSettings.roundVideoOutputResolution.get(), iphone
        )
        val bitrate = NexogramRoundVideoQuality.effectiveBitrate(
            SharedSettings.roundVideoVideoBitrate.get(), effective.size, iphone
        )
        return if (iphone) {
            "640×960 · iPhone · " + NexogramRoundVideoQuality.bitrateLabel(bitrate)
        } else {
            NexogramRoundVideoQuality.shortLabel(effective) + " · " +
                NexogramRoundVideoQuality.bitrateLabel(bitrate)
        }
    }

    private fun showRoundVideoQualityPicker() {
        val ctx = parentActivity ?: return
        val labels = arrayOf(
            getString(R.string.NexogramRoundQuality360),
            getString(R.string.NexogramRoundQuality480),
            getString(R.string.NexogramRoundQuality640),
            getString(R.string.NexogramRoundQuality720)
        )
        val current = if (NexogramConfig.isRoundVideoIphoneMode()) {
            RoundVideoSession.OutputResolution.P640
        } else {
            SharedSettings.roundVideoOutputResolution.get()
        }
        val selected = NexogramRoundVideoQuality.presetIndex(current)
        showDialog(AlertsCreator.createSingleChoiceDialog(
            ctx, labels, getString(R.string.NexogramRoundQualityTitle), selected
        ) { _, index ->
            if (index in NexogramRoundVideoQuality.PRESETS.indices) {
                val picked = NexogramRoundVideoQuality.PRESETS[index]
                NexogramConfig.setRoundVideoIphoneMode(false)
                SharedSettings.roundVideoOutputResolution.set(picked)
                SharedSettings.roundVideoVideoBitrate.set(
                    NexogramRoundVideoQuality.recommendedBitrate(picked.size)
                )
                refreshSettings()
            }
        })
    }

    private val musicModes = intArrayOf(R.string.NexogramPrefMusicOff, R.string.NexogramPrefMusicAuto, R.string.NexogramPrefMusicOverride)

    private fun musicMode() = NexogramCoverMode.resolve(
        NexogramConfig.isMusicThemeEnabled(), NexogramConfig.isMusicThemeOverrideEnabled()
    )

    private fun AlertDialog.Builder.presentDialog() =
        this@NexogramPreferencesActivity.showDialog(create())

    private fun showMusicThemeDialog() {
        val ctx = parentActivity ?: return
        val selected = musicMode().ordinal
        val hints = intArrayOf(R.string.NexogramPrefMusicOffInfo, R.string.NexogramPrefMusicAutoInfo, R.string.NexogramPrefMusicOverrideInfo)
        val rows = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val builder = AlertDialog.Builder(ctx, resourceProvider)
            .setTitle(getString(R.string.NexogramPrefMusicTitle))
            .setView(rows)
            .setNegativeButton(getString(R.string.Cancel), null)
        musicModes.forEachIndexed { index, title ->
            val row = RadioButtonCell(ctx, true)
            row.setTextAndValue(getString(title), getString(hints[index]), index < musicModes.lastIndex, index == selected)
            row.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, resourceProvider), 2))
            row.setOnClickListener {
                builder.dismissRunnable.run()
                val mode = NexogramCoverMode.entries[index]
                NexogramConfig.setMusicTheme(mode.enabled, mode.overrideAccent)
                refreshSettings()
            }
            rows.addView(row)
        }
        showDialog(builder.create())
    }

    private fun showWriteLockQuietHoursDialog() {
        val ctx = parentActivity ?: return
        val hours = intArrayOf(NexogramChatWriteLock.getQuietStartHour(), NexogramChatWriteLock.getQuietEndHour())
        val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val enabled = TextCheckCell(ctx, 18, true, resourceProvider).apply {
            setTextAndCheck("Включить расписание", NexogramChatWriteLock.isQuietHoursEnabled(), true)
            setOnClickListener { setChecked(!isChecked) }
        }
        root.addView(enabled)
        val labels = arrayOf("Начало", "Конец")
        val pad = AndroidUtilities.dp(18f)
        for (index in hours.indices) {
            val row = TextView(ctx).apply {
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
                AlertsCreator.createSingleChoiceDialog(ctx, choices, labels[index], hours[index]) { _, hour ->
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
        root.addView(TextView(ctx).apply {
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
                refreshSettings()
            }.create())
    }

    private fun dialogInput(ctx: Context) = EditTextBoldCursor(ctx).apply {
        setTextColor(getThemedColor(Theme.key_dialogTextBlack))
        setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText))
        setCursorColor(getThemedColor(Theme.key_dialogInputFieldActivated))
        background = Theme.createEditTextDrawable(
            ctx, getThemedColor(Theme.key_dialogInputField), getThemedColor(Theme.key_dialogInputFieldActivated)
        )
        minHeight = AndroidUtilities.dp(48f)
        textSize = 16f
    }

    private fun showFakeNotifyDialog() {
        val ctx = parentActivity ?: return
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        val pad = AndroidUtilities.dp(18f)
        box.setPadding(pad, AndroidUtilities.dp(8f), pad, AndroidUtilities.dp(4f))

        val senderInput = dialogInput(ctx)
        senderInput.hint = "Имя отправителя"
        val textInput = dialogInput(ctx)
        textInput.hint = "Текст уведомления"
        val delayInput = dialogInput(ctx)
        delayInput.hint = "Через сколько секунд (напр. 10)"
        delayInput.inputType = InputType.TYPE_CLASS_NUMBER
        delayInput.setText("10")

        box.addView(senderInput)
        box.addView(textInput)
        box.addView(delayInput)

        AlertDialog.Builder(ctx, resourceProvider)
            .setTitle("Искусственное уведомление")
            .setView(box)
            .setPositiveButton("Запланировать") { _, _ ->
                val sender = senderInput.text.toString().trim().ifEmpty { "Nexogram" }
                val msg = textInput.text.toString().trim().ifEmpty { "Новое сообщение" }
                val sec = delayInput.text.toString().trim().toLongOrNull()?.coerceAtLeast(1L) ?: 10L
                val now = System.currentTimeMillis() / 1000L
                if (sec > Long.MAX_VALUE / 1000L - now) {
                    Toast.makeText(ctx, "Слишком большая задержка", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val triggerSec = now + sec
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
            .presentDialog()
    }

    private fun showVaultPinDialog() {
        val ctx = parentActivity ?: return
        val field = dialogInput(ctx).apply {
            hint = "Не менее 4 цифр"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setSingleLine()
            isSaveEnabled = false
        }
        val pad = AndroidUtilities.dp(18f)
        val box = LinearLayout(ctx).apply {
            setPadding(pad, 0, pad, pad)
            addView(field, LinearLayout.LayoutParams(-1, -2))
        }
        val dialog = AlertDialog.Builder(ctx, resourceProvider)
            .setTitle("ПИН-код сейфа")
            .setView(box)
            .setNegativeButton(getString(R.string.Cancel), null)
            .setPositiveButton(getString(R.string.Save), null)
            .create()
        showDialog(dialog) ?: return
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE)?.setOnClickListener {
            val pin = field.text.toString()
            if (!NexogramSettingsMenu.validPin(pin)) {
                field.error = "Введите не менее 4 цифр"
            } else {
                NexogramConfig.setVaultPin(pin)
                dialog.dismiss()
                refreshSettings()
            }
        }
    }

    private fun showInputDialog(title: String, initial: String, secret: Boolean, onSave: (String) -> Unit) {
        val ctx = parentActivity ?: return
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        val pad = AndroidUtilities.dp(18f)
        box.setPadding(pad, AndroidUtilities.dp(8f), pad, AndroidUtilities.dp(4f))
        val input = dialogInput(ctx)
        input.setText(initial)
        if (secret) {
            input.isSaveEnabled = false
            input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        box.addView(input)
        AlertDialog.Builder(ctx, resourceProvider)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Сохранить") { _, _ -> onSave(input.text.toString().trim()) }
            .setNegativeButton("Отмена", null)
            .presentDialog()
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
        AlertDialog.Builder(ctx, resourceProvider)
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
                            if (mins > 0L && mins <= (Long.MAX_VALUE - System.currentTimeMillis()) / 60_000L) {
                                NexogramConfig.setAlwaysOnlineTimed(mins * 60_000L)
                                Toast.makeText(ctx, "Онлайн на $mins мин", Toast.LENGTH_SHORT).show()
                                refreshSettings()
                            } else {
                                Toast.makeText(ctx, "Введите корректное число минут", Toast.LENGTH_SHORT).show()
                            }
                        }
                        return@setItems
                    }
                    5 -> NexogramConfig.setAlwaysOnline24x7(true)
                    6 -> NexogramConfig.setAlwaysOnline24x7(false)
                }
                Toast.makeText(ctx, NexogramConfig.getAlwaysOnlineStatusSummary(), Toast.LENGTH_SHORT).show()
                refreshSettings()
            }
            .presentDialog()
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
        val loading = TextView(ctx).apply {
            text = "Загрузка списка с сервера..."
            textSize = 14f
            setTextColor(getThemedColor(Theme.key_dialogTextGray3))
        }
        container.addView(loading)

        AlertDialog.Builder(ctx, resourceProvider)
            .setTitle("Трекер онлайна (24/7)")
            .setView(container)
            .setPositiveButton("Добавить ID") { _, _ -> showAddTrackedUserDialog() }
            .setNegativeButton("Закрыть", null)
            .presentDialog() ?: return

        lateinit var reload: () -> Unit
        reload = reloadList@{
            if (isFinished || !container.isAttachedToWindow) return@reloadList
            Thread {
                val raw = cloud.onlineTrackerJson
                AndroidUtilities.runOnUIThread {
                    if (isFinished || !container.isAttachedToWindow) return@runOnUIThread
                    container.removeAllViews()
                    if (raw == null) {
                        container.addView(TextView(ctx).apply {
                            text = "Не удалось загрузить данные с сервера"
                            setTextColor(getThemedColor(Theme.key_text_RedRegular))
                        })
                        return@runOnUIThread
                    }
                    try {
                        val obj = org.json.JSONObject(raw)
                        val tracked = obj.optJSONArray("tracked")
                        val events = obj.optJSONArray("events")
                        if (tracked != null && tracked.length() > 0) {
                            container.addView(TextView(ctx).apply {
                                text = "Отслеживаются:"
                                textSize = 14f
                                setTypeface(AndroidUtilities.bold())
                                setTextColor(getThemedColor(Theme.key_dialogTextBlack))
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
                                row.addView(TextView(ctx).apply {
                                    text = "$lbl (ID $uid)"
                                    textSize = 14f
                                    setTextColor(getThemedColor(Theme.key_dialogTextBlack))
                                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                                row.addView(TextView(ctx).apply {
                                    text = "✕"
                                    contentDescription = "Убрать из трекера $lbl"
                                    gravity = android.view.Gravity.CENTER
                                    minWidth = AndroidUtilities.dp(48f)
                                    minHeight = AndroidUtilities.dp(48f)
                                    background = Theme.createRadSelectorDrawable(getThemedColor(Theme.key_listSelector), 12, 12)
                                    textSize = 16f
                                    setTextColor(getThemedColor(Theme.key_text_RedRegular))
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
                            container.addView(TextView(ctx).apply {
                                text = "Пока нет отслеживаемых пользователей."
                                textSize = 14f
                                setTextColor(getThemedColor(Theme.key_dialogTextGray3))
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
                            container.addView(TextView(ctx).apply {
                                text = sb.toString().trim()
                                textSize = 14f
                                setTextColor(getThemedColor(Theme.key_dialogTextGray3))
                                setPadding(0, AndroidUtilities.dp(8f), 0, 0)
                            })
                        }
                    } catch (_: Throwable) {
                        container.addView(TextView(ctx).apply {
                            text = "Ошибка разбора ответа сервера"
                            setTextColor(getThemedColor(Theme.key_text_RedRegular))
                        })
                    }
                }
            }.start()
        }
        container.post { reload() }
    }

    private fun showAddTrackedUserDialog() {
        val ctx = parentActivity ?: return
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        val pad = AndroidUtilities.dp(18f)
        box.setPadding(pad, AndroidUtilities.dp(8f), pad, AndroidUtilities.dp(4f))

        val uidInput = dialogInput(ctx)
        uidInput.hint = "User ID (например, 123456789)"
        uidInput.inputType = InputType.TYPE_CLASS_NUMBER
        val lblInput = dialogInput(ctx)
        lblInput.hint = "Имя / метка (необязательно)"
        box.addView(uidInput)
        box.addView(lblInput)

        AlertDialog.Builder(ctx, resourceProvider)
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
            .presentDialog()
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
        container.addView(TextView(ctx).apply {
            text = "Загрузка правил с сервера..."
            textSize = 14f
            setTextColor(getThemedColor(Theme.key_dialogTextGray3))
        })

        AlertDialog.Builder(ctx, resourceProvider)
            .setTitle("Автоответы 24/7")
            .setView(container)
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
            .presentDialog() ?: return

        lateinit var reload: () -> Unit
        reload = reloadList@{
            if (isFinished || !container.isAttachedToWindow) return@reloadList
            Thread {
                val raw = cloud.listAutoRepliesJson()
                AndroidUtilities.runOnUIThread {
                    if (isFinished || !container.isAttachedToWindow) return@runOnUIThread
                    container.removeAllViews()
                    if (raw == null) {
                        container.addView(TextView(ctx).apply {
                            text = "Не удалось загрузить правила с сервера"
                            setTextColor(getThemedColor(Theme.key_text_RedRegular))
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
                                topRow.addView(TextView(ctx).apply {
                                    text = header
                                    textSize = 14f
                                    setTypeface(AndroidUtilities.bold())
                                    setTextColor(getThemedColor(Theme.key_dialogTextBlack))
                                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                                topRow.addView(TextView(ctx).apply {
                                    text = if (enabled) "ВКЛ" else "ВЫКЛ"
                                    contentDescription = if (enabled) "Выключить правило $header" else "Включить правило $header"
                                    gravity = android.view.Gravity.CENTER
                                    minWidth = AndroidUtilities.dp(48f)
                                    minHeight = AndroidUtilities.dp(48f)
                                    background = Theme.createRadSelectorDrawable(getThemedColor(Theme.key_listSelector), 12, 12)
                                    textSize = 14f
                                    setTypeface(AndroidUtilities.bold())
                                    setTextColor(if (enabled) getThemedColor(Theme.key_dialogButton) else getThemedColor(Theme.key_dialogTextGray3))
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
                                topRow.addView(TextView(ctx).apply {
                                    text = "✕"
                                    contentDescription = "Удалить правило $header"
                                    gravity = android.view.Gravity.CENTER
                                    minWidth = AndroidUtilities.dp(48f)
                                    minHeight = AndroidUtilities.dp(48f)
                                    background = Theme.createRadSelectorDrawable(getThemedColor(Theme.key_listSelector), 12, 12)
                                    textSize = 15f
                                    setTextColor(getThemedColor(Theme.key_text_RedRegular))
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
                                card.addView(TextView(ctx).apply {
                                    text = "→ " + r.optString("reply_text", "")
                                    textSize = 14f
                                    setTextColor(getThemedColor(Theme.key_dialogTextGray3))
                                })
                                container.addView(card)
                            }
                        } else {
                            container.addView(TextView(ctx).apply {
                                text = "Активных правил пока нет. Триггер для конкретного человека удобно ставить прямо в меню чата (⋮ → Автоответчик 24/7)."
                                textSize = 14f
                                setTextColor(getThemedColor(Theme.key_dialogTextGray3))
                            })
                        }
                    } catch (_: Throwable) {
                        container.addView(TextView(ctx).apply {
                            text = "Ошибка разбора ответа"
                            setTextColor(getThemedColor(Theme.key_text_RedRegular))
                        })
                    }
                }
            }.start()
        }
        container.post { reload() }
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

        val background = getThemedColor(Theme.key_dialogBackground)
        val ink = getThemedColor(Theme.key_dialogTextBlack)
        val muted = NexogramDesign.readable(getThemedColor(Theme.key_dialogTextGray3), background, 4.5)
        val accent = NexogramDesign.readable(getThemedColor(Theme.key_featuredStickers_addButton), background, 3.0)
        var speed = NexogramConfig.getDeleteAnimationSpeed()
        val motion = NexogramChoiceChip.motionEnabled()
        val deleteHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, AndroidUtilities.dp(10f))
        }
        val deleteBadge = NexogramExpressive.animatedBadge(
            ctx, NexogramConfig.getExpressiveShape(), 38,
            androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 34),
            R.raw.nexogram_me_delete, 22, accent
        )
        deleteHeader.addView(deleteBadge, LinearLayout.LayoutParams(AndroidUtilities.dp(38f), AndroidUtilities.dp(38f)).apply {
            marginEnd = AndroidUtilities.dp(10f)
        })
        val effectName = TextView(ctx).apply {
            textSize = 16f
            typeface = AndroidUtilities.bold()
            setTextColor(ink)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        deleteHeader.addView(effectName, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val time = TextView(ctx).apply {
            textSize = 14f
            setTextColor(muted)
        }
        deleteHeader.addView(time)
        root.addView(deleteHeader)

        val preview = NexogramDeletePreviewView(ctx, selected)
        preview.contentDescription = "Повторить анимацию удаления"
        root.addView(preview, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            AndroidUtilities.dp(100f)
        ))

        val descTv = TextView(ctx).apply {
            textSize = 14f
            minLines = 2
            setTextColor(muted)
            setPadding(0, AndroidUtilities.dp(8f), 0, AndroidUtilities.dp(6f))
        }
        root.addView(descTv)

        // Horizontal choices keep the preview in sight and avoid two vertical scroll views
        // competing for the same gesture in landscape and split-screen.
        fun strip(choices: LinearLayout) = HorizontalScrollView(ctx).apply {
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
        tempo.addView(TextView(ctx).apply {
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
        AlertDialog.Builder(ctx, resourceProvider)
            .setTitle("Анимация удаления сообщений")
            .setView(root)
            .setPositiveButton("Выбрать") { _, _ ->
                NexogramConfig.setDeleteAnimation(selected, speed)
                refreshSettings()
            }
            .setNegativeButton("Отмена", null)
            .presentDialog()
    }

    private fun showShatterCountDialog() {
        val ctx = context ?: return
        val pad = AndroidUtilities.dp(20f)
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, AndroidUtilities.dp(12f), pad, AndroidUtilities.dp(4f))
        }
        var current = NexogramConfig.getDeleteShatterCount()
        val valueTv = TextView(ctx).apply {
            text = "Осколков: $current"
            textSize = 15f
            setTextColor(getThemedColor(Theme.key_dialogTextBlack))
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

        val dlg = AlertDialog.Builder(ctx, resourceProvider)
            .setTitle("Количество осколков")
            .setView(container)
            .setPositiveButton("Сохранить") { _, _ ->
                NexogramConfig.setDeleteShatterCount(current)
                refreshSettings()
            }
            .setNegativeButton("Отмена", null)
            .create()
        showDialog(dlg)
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

        val infoTv = TextView(ctx).apply {
            text = "Сервер сам выйдет в сеть от вашего аккаунта в нужное время, даже если телефон выключен."
            textSize = 14f
            setTextColor(getThemedColor(Theme.key_dialogTextGray3))
            setPadding(0, 0, 0, AndroidUtilities.dp(10f))
        }
        root.addView(infoTv)

        var selectedDurationSec = 180
        val durRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val durations = listOf(30 to "30 сек", 180 to "3 мин", 300 to "5 мин", 900 to "15 мин")
        val durationChips = ArrayList<NexogramChoiceChip>()
        for ((sec, label) in durations) {
            val chip = NexogramChoiceChip(ctx, label, 0, false).apply {
                minHeight = AndroidUtilities.dp(48f)
                colors(
                    getThemedColor(Theme.key_dialogButton),
                    getThemedColor(Theme.key_dialogBackground),
                    getThemedColor(Theme.key_dialogTextBlack)
                )
                checked(sec == selectedDurationSec, false)
                setOnClickListener {
                    selectedDurationSec = sec
                    durationChips.forEach { it.checked(it === this, true) }
                }
            }
            durationChips.add(chip)
            durRow.addView(chip, LinearLayout.LayoutParams(-2, -2).apply {
                if (durRow.childCount > 0) marginStart = AndroidUtilities.dp(6f)
            })
        }
        root.addView(HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            addView(durRow)
        }, LinearLayout.LayoutParams(-1, -2))

        val tasksContainer = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        val statusTv = TextView(ctx).apply {
            text = "Загрузка расписания с сервера..."
            textSize = 14f
            setTextColor(getThemedColor(Theme.key_dialogTextGray3))
            setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(6f))
        }
        tasksContainer.addView(statusTv)
        lateinit var reloadTasks: () -> Unit
        reloadTasks = reloadList@{
            if (isFinished || !tasksContainer.isAttachedToWindow) return@reloadList
            Thread {
                val raw = client.listScheduledOnlineJson()
                AndroidUtilities.runOnUIThread {
                    if (isFinished || !tasksContainer.isAttachedToWindow) return@runOnUIThread
                    tasksContainer.removeAllViews()
                    if (raw == null) {
                        val errTv = TextView(ctx).apply {
                            text = "Не удалось загрузить расписание с сервера"
                            textSize = 14f
                            setTextColor(getThemedColor(Theme.key_text_RedRegular))
                        }
                        tasksContainer.addView(errTv)
                        return@runOnUIThread
                    }
                    try {
                        val arr = org.json.JSONObject(raw).optJSONArray("tasks")
                        if (arr == null || arr.length() == 0) {
                            val emptyTv = TextView(ctx).apply {
                                text = "Запланированных входов пока нет"
                                textSize = 14f
                                setTextColor(getThemedColor(Theme.key_dialogTextGray3))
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
                                    setColor(getThemedColor(Theme.key_windowBackgroundGray))
                                }
                            }
                            val textTv = TextView(ctx).apply {
                                text = NexogramScheduledOnlineLogic.formatTaskSummary(execAt, dur, st, lbl, tz)
                                textSize = 14f
                                setTextColor(getThemedColor(Theme.key_dialogTextBlack))
                            }
                            row.addView(textTv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0))
                            val delTv = TextView(ctx).apply {
                                text = "Удалить"
                                contentDescription = "Удалить задачу $lbl"
                                gravity = android.view.Gravity.CENTER
                                minWidth = AndroidUtilities.dp(48f)
                                minHeight = AndroidUtilities.dp(48f)
                                background = Theme.createRadSelectorDrawable(getThemedColor(Theme.key_listSelector), 12, 12)
                                textSize = 14f
                                typeface = AndroidUtilities.bold()
                                setTextColor(getThemedColor(Theme.key_text_RedRegular))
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
                            tasksContainer.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 6f))
                        }
                    } catch (e: Exception) {
                        val parseErr = TextView(ctx).apply {
                            text = "Ошибка разбора ответа сервера"
                            textSize = 14f
                            setTextColor(getThemedColor(Theme.key_text_RedRegular))
                        }
                        tasksContainer.addView(parseErr)
                    }
                }
            }.start()
        }

        val submitSchedule = { execUnixSec: Long, label: String ->
            val duration = selectedDurationSec
            val err = NexogramScheduledOnlineLogic.validate(
                execUnixSec, System.currentTimeMillis() / 1000L, duration
            )
            if (err != null) {
                Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
            } else {
                Thread {
                    val ok = client.createScheduledOnline(execUnixSec, duration, label)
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
        val btn4am = TextView(ctx).apply {
            text = "В 04:00"
            textSize = 14f
            typeface = AndroidUtilities.bold()
            gravity = android.view.Gravity.CENTER
            setTextColor(getThemedColor(Theme.key_featuredStickers_buttonText))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = AndroidUtilities.dp(12f).toFloat()
                setColor(getThemedColor(Theme.key_featuredStickers_addButton))
            }
            setOnClickListener {
                val atSec = NexogramScheduledOnlineLogic.computeNextOccurrenceSec(
                    4, 0, System.currentTimeMillis(), java.util.TimeZone.getDefault()
                )
                submitSchedule(atSec, "04:00")
            }
        }
        val btnPick = TextView(ctx).apply {
            text = "Выбрать время..."
            textSize = 14f
            typeface = AndroidUtilities.bold()
            gravity = android.view.Gravity.CENTER
            setTextColor(getThemedColor(Theme.key_dialogTextBlack))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = AndroidUtilities.dp(12f).toFloat()
                setColor(getThemedColor(Theme.key_windowBackgroundGray))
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
        presetsRow.addView(btn4am, LayoutHelper.createLinear(0, 48, 1f, 0, 0, 4, 0))
        presetsRow.addView(btnPick, LayoutHelper.createLinear(0, 48, 1.3f, 4, 0, 0, 0))
        root.addView(presetsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0f, 12f, 0f, 4f))
        root.addView(tasksContainer, LinearLayout.LayoutParams(-1, -2))

        AlertDialog.Builder(ctx, resourceProvider)
            .setTitle("Вход по расписанию (Cloud)")
            .setView(root)
            .setPositiveButton("Закрыть", null)
            .presentDialog() ?: return
        tasksContainer.post { reloadTasks() }
    }

    private class RoundPicker(
        val label: Utilities.Callback0Return<String>,
        val open: Utilities.Callback2<BaseFragment, Runnable>
    )

    companion object {
        @Volatile private var roundPicker: RoundPicker? = null

        /** Install once using static method references. No Activity or View is retained. */
        @JvmStatic
        fun installRoundVideoPicker(
            label: Utilities.Callback0Return<String>,
            open: Utilities.Callback2<BaseFragment, Runnable>
        ) {
            roundPicker = RoundPicker(label, open)
        }

        @JvmStatic
        fun openSection(name: String?): NexogramPreferencesActivity =
            NexogramPreferencesActivity(NexogramSection.named(name))
    }
}
