package com.exteragram.messenger.preferences

import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import com.radolyn.ayugram.nexogram.NexogramArchiveDb
import com.radolyn.ayugram.nexogram.NexogramCloudClient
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

class NexogramPreferencesActivity : BasePreferencesActivity() {

    private enum class ItemId {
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
        ELAPSED_TIME;

        val id: Int = ordinal + 100
    }

    override fun getTitle(): String = "Nexogram & AyuGram"

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader("Режим призрака (Ghost Mode)"))
        items.add(UItem.asCheck(ItemId.GHOST_MASTER.id, "Включить режим призрака").setChecked(NexogramConfig.isGhostModeEnabled()))
        items.add(UItem.asCheck(ItemId.SEND_READ.id, "Отправлять статус прочтения").setChecked(NexogramConfig.isSendReadPackets()))
        items.add(UItem.asCheck(ItemId.SEND_TYPING.id, "Показывать статус набора / записи").setChecked(NexogramConfig.isSendUploadProgress()))
        items.add(UItem.asCheck(ItemId.SEND_ONLINE.id, "Отправлять статус «В сети»").setChecked(NexogramConfig.isSendOnlinePackets()))
        items.add(UItem.asCheck(ItemId.STORY_GHOST.id, "Режим призрака для историй").setChecked(NexogramConfig.isStoryGhostMode()))
        items.add(UItem.asCheck(ItemId.MARK_READ_AFTER_SEND.id, "Читать чат после отправки сообщения").setChecked(NexogramConfig.isMarkReadAfterSend()))
        items.add(UItem.asCheck(ItemId.SCHEDULED_SEND.id, "Отложенная отправка (~10 сек)").setChecked(NexogramConfig.isUseScheduledMessages()))
        items.add(UItem.asShadow("В режиме призрака вы не читаете сообщения, не показываете набор текста и остаётесь офлайн."))

        items.add(UItem.asHeader("Шпион и пересылка"))
        items.add(UItem.asCheck(ItemId.SAVE_DELETED.id, "Сохранять удалённые сообщения").setChecked(NexogramConfig.isSaveDeletedMessages()))
        items.add(UItem.asCheck(ItemId.SAVE_EDITED.id, "Сохранять историю правок").setChecked(NexogramConfig.isSaveEditedMessages()))
        items.add(UItem.asCheck(ItemId.HIDE_FORWARD_AUTHOR.id, "Пересылать без автора по умолчанию").setChecked(NexogramConfig.isHideAuthorOnForward()))
        items.add(UItem.asCheck(ItemId.DISABLE_ADS.id, "Отключить рекламу в каналах").setChecked(NexogramConfig.isDisableAds()))
        val archiveCount = NexogramArchiveDb.getInstance().getTotalCount()
        items.add(UItem.asButton(ItemId.VIEW_ARCHIVE.id, "Архив удалённых и правок", "Записей: $archiveCount"))
        items.add(UItem.asButton(ItemId.CLEAR_ARCHIVE.id, "Очистить локальный архив удалёнок"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader("Nexogram Cloud 24/7"))
        val cloudUrl = NexogramConfig.getCloudUrl()
        items.add(UItem.asButton(ItemId.CLOUD_URL.id, "URL облачного сервера", cloudUrl))
        val hasToken = NexogramConfig.getCloudToken().isNotEmpty()
        items.add(UItem.asButton(ItemId.CLOUD_TOKEN.id, "Токен облака (SYNC_AUTH_TOKEN)", if (hasToken) "Настроен" else "Не задан"))
        items.add(UItem.asCheck(ItemId.ALWAYS_ONLINE.id, "Всегда онлайн (пока не выключу)").setChecked(NexogramConfig.isAlwaysOnlineActiveNow()))
        items.add(UItem.asButton(ItemId.TIMED_ONLINE.id, "Быть в сети по таймеру", NexogramConfig.getAlwaysOnlineStatusSummary()))
        items.add(UItem.asButton(ItemId.SCHEDULED_ONLINE_CLOUD.id, "Вход по расписанию (24/7 Cloud)", "Выход в сеть в заданное время через сервер"))
        items.add(UItem.asButton(ItemId.ONLINE_TRACKER.id, "Трекер онлайна (24/7 Cloud)", "Отслеживать вход контактов"))
        items.add(UItem.asButton(ItemId.AUTO_REPLIES.id, "Автоответы и триггеры (24/7)", "Одноразовые / Новые чаты"))
        items.add(UItem.asButton(ItemId.VAULT_PIN.id, "Секретный Сейф (ПИН-код)", if (NexogramConfig.hasVaultPin()) "Настроен" else "Не задан"))
        items.add(UItem.asButton(ItemId.FAKE_NOTIFY.id, "Искусственное уведомление", "Запланировать"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader("ИИ-анализ чата и расшифровка ГС"))
        items.add(UItem.asButton(ItemId.AI_PROVIDER.id, "Провайдер ИИ", NexogramConfig.getAiProvider()))
        val hasKey = NexogramConfig.getAiApiKey().isNotEmpty()
        items.add(UItem.asButton(ItemId.AI_KEY.id, "API-ключ ИИ", if (hasKey) "Настроен" else "Не задан"))
        items.add(UItem.asCheck(ItemId.AUTO_TRANSCRIBE.id, "Авторасшифровка ГС через ИИ").setChecked(NexogramConfig.isAutoTranscribeVoice()))
        items.add(UItem.asShadow("При заданном API-ключе входящие голосовые сообщения и кружки расшифровываются без Telegram Premium, а лайв-диктовка при записи работает нативно через встроенный движок Telegram."))

        items.add(UItem.asHeader("Интерфейс и эффекты"))
        items.add(UItem.asCheck(ItemId.ELAPSED_TIME.id, getString(R.string.NexogramElapsedTime),
            getString(R.string.NexogramElapsedTimeHint), true).setChecked(NexogramConfig.isElapsedTimeEnabled()))
        items.add(UItem.asCheck(ItemId.SHOW_GIFT_CAPTIONS.id, "Подписи под подарками").setChecked(NexogramConfig.isShowGiftCaptions()))
        items.add(UItem.asButton(ItemId.VOICE_RECORD_COLOR.id, "Цвет записи голосовых и диктовки", com.radolyn.ayugram.nexogram.NexogramVoiceColorLogic.formatVoiceColorLabel(NexogramConfig.getVoiceRecordColor())))
        items.add(UItem.asButton(ItemId.BLACK_HOLE_DELETE.id, "Анимация удаления сообщений", getDeleteAnimationLabel(NexogramConfig.getDeleteAnimationStyle())))
        if (NexogramConfig.getDeleteAnimationStyle() == NexogramConfig.DELETE_ANIM_SHATTER) {
            items.add(UItem.asButton(ItemId.DELETE_SHATTER_COUNT.id, "Количество осколков", "${NexogramConfig.getDeleteShatterCount()} шт."))
        }
        items.add(UItem.asCheck(ItemId.BUBBLE_INPUT.id, "Поле ввода пузырём").setChecked(NexogramConfig.isBubbleInputEnabled()))
        items.add(UItem.asCheck(ItemId.SQUIRCLE_BUBBLES.id, "Squircle-пузыри сообщений").setChecked(NexogramConfig.isSquircleBubblesEnabled()))
        items.add(UItem.asCheck(ItemId.MUSIC_ISLAND.id, "Музыкальный островок сверху").setChecked(NexogramConfig.isMusicIslandEnabled()))
        items.add(UItem.asCheck(ItemId.LOCAL_PREMIUM.id, "Локальный Telegram Premium (staticGram)").setChecked(NexogramConfig.isLocalPremiumEnabled()))
        val hasYmToken = NexogramConfig.getYandexMusicToken().isNotEmpty()
        items.add(UItem.asButton(ItemId.YANDEX_MUSIC_TOKEN.id, "Яндекс Музыка (OAuth-токен)", if (hasYmToken) "Подключено" else "Не задан"))
        items.add(UItem.asCheck(ItemId.ANTI_TTL.id, "Анти-TTL (сохранять секретные медиа)").setChecked(NexogramConfig.isAntiTtlEnabled()))
        val ttlCount = com.radolyn.ayugram.nexogram.NexogramAntiTtlHelper.getSavedCount()
        items.add(UItem.asButton(ItemId.ANTI_TTL_ARCHIVE.id, "Анти-TTL архив", "Файлов: $ttlCount"))
        items.add(UItem.asShadow("Подписи отображают текст подарка мелким шрифтом. Локальный Premium разблокирует клиентские иконки, темы и отключает рекламу без подписки."))

        items.add(UItem.asHeader("Обновления"))
        items.add(UItem.asButton(ItemId.CHECK_UPDATES.id, "Проверить обновления Nexogram", "Скачать и установить APK"))
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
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
                listView.adapter?.update(true)
            }
            ItemId.SAVE_EDITED -> {
                NexogramConfig.setSaveEditedMessages(!NexogramConfig.isSaveEditedMessages())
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
            ItemId.VIEW_ARCHIVE -> showArchiveDialog()
            ItemId.CLEAR_ARCHIVE -> {
                NexogramArchiveDb.getInstance().clearAll()
                Toast.makeText(parentActivity, "Локальный архив очищен", Toast.LENGTH_SHORT).show()
                listView.adapter?.update(true)
            }
            ItemId.CLOUD_URL -> showInputDialog("URL облачного сервера", NexogramConfig.getCloudUrl(), false) { v ->
                NexogramConfig.setCloudUrl(v)
                NexogramCloudClient.getInstance(parentActivity).setServerUrl(v)
                listView.adapter?.update(true)
            }
            ItemId.CLOUD_TOKEN -> showInputDialog("Токен сервера (SYNC_AUTH_TOKEN)", NexogramConfig.getCloudToken(), true) { v ->
                NexogramConfig.setCloudToken(v)
                NexogramCloudClient.getInstance(parentActivity).setAuthToken(v)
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
                com.radolyn.ayugram.nexogram.NexogramAntiTtlHelper.showSavedTtlDialog(parentActivity)
            }
            ItemId.VOICE_RECORD_COLOR -> {
                showVoiceRecordColorDialog()
            }
            ItemId.CHECK_UPDATES -> {
                val act = parentActivity
                if (act != null) {
                    NexogramUpdater.checkForUpdates(act, false)
                }
            }
        }
        listView.adapter?.update(true)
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
                val sec = delayInput.text.toString().trim().toLongOrNull() ?: 10L
                val triggerSec = (System.currentTimeMillis() / 1000L) + sec
                NexogramFakeNotifyHelper.scheduleLocalNotification(ctx, triggerSec, sender, msg, "", triggerSec)
                Thread {
                    NexogramCloudClient.getInstance(ctx).createFakeNotification(sender, msg, "", triggerSec)
                }.start()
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

    private fun showArchiveDialog() {
        val ctx = parentActivity ?: return
        val entries = NexogramArchiveDb.getInstance().getRecentAllEntries(60)
        if (entries.isEmpty()) {
            AlertDialog.Builder(ctx)
                .setTitle("Архив удалённых и правок")
                .setMessage("Пока нет сохранённых удалённых или изменённых сообщений.")
                .setPositiveButton("Закрыть", null)
                .show()
            return
        }
        val scroll = android.widget.ScrollView(ctx)
        val container = LinearLayout(ctx)
        container.orientation = LinearLayout.VERTICAL
        val pad = AndroidUtilities.dp(14f)
        container.setPadding(pad, AndroidUtilities.dp(6f), pad, AndroidUtilities.dp(6f))

        val cardBg = Theme.getColor(Theme.key_windowBackgroundGray)
        val textCol = Theme.getColor(Theme.key_dialogTextBlack)
        val subCol = Theme.getColor(Theme.key_dialogTextGray3)
        val accentCol = Theme.getColor(Theme.key_dialogTextBlue2)
        val mc = org.telegram.messenger.MessagesController.getInstance(currentAccount)

        for (entry in entries) {
            val card = LinearLayout(ctx)
            card.orientation = LinearLayout.VERTICAL
            val bg = android.graphics.drawable.GradientDrawable()
            bg.setColor(cardBg)
            bg.cornerRadius = AndroidUtilities.dp(16f).toFloat()
            card.background = bg
            card.setPadding(AndroidUtilities.dp(12f), AndroidUtilities.dp(10f), AndroidUtilities.dp(12f), AndroidUtilities.dp(10f))

            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = AndroidUtilities.dp(8f)

            val headerRow = LinearLayout(ctx)
            headerRow.orientation = LinearLayout.HORIZONTAL
            headerRow.gravity = android.view.Gravity.CENTER_VERTICAL

            val avatarView = org.telegram.ui.Components.BackupImageView(ctx)
            avatarView.setRoundRadius(AndroidUtilities.dp(18f))
            val avatarDrawable = org.telegram.ui.Components.AvatarDrawable()
            var chatTitle = "Чат ${entry.dialogId}"
            if (entry.dialogId > 0) {
                val user = mc.getUser(entry.dialogId)
                if (user != null) {
                    chatTitle = org.telegram.messenger.UserObject.getUserName(user)
                    avatarDrawable.setInfo(currentAccount, user)
                    avatarView.setForUserOrChat(user, avatarDrawable)
                } else {
                    avatarDrawable.setInfo(entry.dialogId, "?", "")
                    avatarView.setImageDrawable(avatarDrawable)
                }
            } else {
                val chat = mc.getChat(-entry.dialogId)
                if (chat != null) {
                    chatTitle = chat.title ?: chatTitle
                    avatarDrawable.setInfo(currentAccount, chat)
                    avatarView.setForUserOrChat(chat, avatarDrawable)
                } else {
                    avatarDrawable.setInfo(-entry.dialogId, "#", "")
                    avatarView.setImageDrawable(avatarDrawable)
                }
            }
            val avLp = LinearLayout.LayoutParams(AndroidUtilities.dp(34f), AndroidUtilities.dp(34f))
            avLp.rightMargin = AndroidUtilities.dp(10f)
            headerRow.addView(avatarView, avLp)

            val metaCol = LinearLayout(ctx)
            metaCol.orientation = LinearLayout.VERTICAL
            metaCol.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

            val titleTv = android.widget.TextView(ctx)
            titleTv.text = chatTitle
            titleTv.textSize = 13.5f
            titleTv.setTextColor(textCol)
            titleTv.typeface = AndroidUtilities.bold()
            titleTv.setSingleLine()
            titleTv.ellipsize = android.text.TextUtils.TruncateAt.END
            metaCol.addView(titleTv)

            val subTv = android.widget.TextView(ctx)
            val kindLabel = if (entry.kind == "deleted") "УДАЛЕНО" else "ИЗМЕНЕНО"
            subTv.text = "$kindLabel · ${entry.timeStr}"
            subTv.textSize = 11.5f
            subTv.setTextColor(if (entry.kind == "deleted") 0xFFEF4444.toInt() else accentCol)
            subTv.typeface = AndroidUtilities.bold()
            metaCol.addView(subTv)

            headerRow.addView(metaCol)
            card.addView(headerRow)

            val bodyTv = android.widget.TextView(ctx)
            bodyTv.text = if (entry.kind == "deleted") {
                if (entry.text.isEmpty()) "[Медиафайл]" else entry.text
            } else {
                "Было: ${entry.text}\nСтало: ${entry.newText}"
            }
            bodyTv.textSize = 13.5f
            bodyTv.setTextColor(textCol)
            bodyTv.setPadding(0, AndroidUtilities.dp(6f), 0, 0)
            card.addView(bodyTv)

            container.addView(card, lp)
        }
        scroll.addView(container)

        AlertDialog.Builder(ctx)
            .setTitle("Архив удалёнок (${entries.size})")
            .setView(scroll)
            .setPositiveButton("Закрыть", null)
            .setNegativeButton("Очистить") { _, _ ->
                NexogramArchiveDb.getInstance().clearAll()
                Toast.makeText(ctx, "Локальный архив очищен", Toast.LENGTH_SHORT).show()
                listView.adapter?.update(true)
            }
            .show()
    }

    private fun showOnlineTrackerDialog() {
        val ctx = parentActivity ?: return
        if (!NexogramCloudClient.getInstance(ctx).isConfigured) {
            Toast.makeText(ctx, "Сначала настройте URL и токен облака", Toast.LENGTH_SHORT).show()
            return
        }
        val dlg = AlertDialog.Builder(ctx)
            .setTitle("Трекер онлайна (24/7)")
            .setMessage("Загрузка списка с сервера...")
            .setPositiveButton("Добавить ID") { _, _ -> showAddTrackedUserDialog() }
            .setNegativeButton("Закрыть", null)
            .show()

        Thread {
            val raw = NexogramCloudClient.getInstance(ctx).onlineTrackerJson
            val sb = StringBuilder()
            if (raw != null) {
                try {
                    val obj = org.json.JSONObject(raw)
                    val tracked = obj.optJSONArray("tracked")
                    val events = obj.optJSONArray("events")
                    if (tracked != null && tracked.length() > 0) {
                        sb.append("Отслеживаются:\n")
                        for (i in 0 until tracked.length()) {
                            val u = tracked.getJSONObject(i)
                            val lbl = u.optString("label", "User").ifEmpty { "User" }
                            sb.append("• ").append(lbl).append(" (ID ").append(u.optLong("user_id")).append(")\n")
                        }
                    } else {
                        sb.append("Пока нет отслеживаемых пользователей.\n")
                    }
                    if (events != null && events.length() > 0) {
                        sb.append("\nПоследние события:\n")
                        val lim = Math.min(12, events.length())
                        val fmt = java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault())
                        for (i in 0 until lim) {
                            val e = events.getJSONObject(i)
                            val ts = e.optLong("observed_at_unix", 0L) * 1000L
                            sb.append("• ID ").append(e.optLong("user_id"))
                                .append(" → ").append(e.optString("status", ""))
                                .append(" (").append(fmt.format(java.util.Date(ts))).append(")\n")
                        }
                    }
                } catch (_: Throwable) {
                    sb.append("Ошибка разбора ответа сервера")
                }
            } else {
                sb.append("Не удалось загрузить данные с сервера")
            }
            AndroidUtilities.runOnUIThread {
                try {
                    dlg.setMessage(sb.toString().trim())
                } catch (_: Throwable) {
                }
            }
        }.start()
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
        if (!NexogramCloudClient.getInstance(ctx).isConfigured) {
            Toast.makeText(ctx, "Сначала настройте URL и токен облака", Toast.LENGTH_SHORT).show()
            return
        }
        val dlg = AlertDialog.Builder(ctx)
            .setTitle("Автоответы 24/7")
            .setMessage("Загрузка правил с сервера...")
            .setPositiveButton("Только новые чаты") { _, _ ->
                showInputDialog("Автоответ новым чатам (24ч)", "Сейчас занят, отвечу позже", false) { txt ->
                    if (txt.isEmpty()) return@showInputDialog
                    Thread {
                        val ok = NexogramCloudClient.getInstance(ctx).createAutoReply(0L, "Новые чаты", "", txt, false, true, 24)
                        AndroidUtilities.runOnUIThread {
                            Toast.makeText(ctx, if (ok) "Правило для новых чатов создано!" else "Ошибка", Toast.LENGTH_SHORT).show()
                        }
                    }.start()
                }
            }
            .setNegativeButton("Закрыть", null)
            .show()

        Thread {
            val raw = NexogramCloudClient.getInstance(ctx).listAutoRepliesJson()
            val sb = StringBuilder()
            if (raw != null) {
                try {
                    val arr = org.json.JSONObject(raw).optJSONArray("rules")
                    if (arr != null && arr.length() > 0) {
                        for (i in 0 until arr.length()) {
                            val r = arr.getJSONObject(i)
                            val st = if (r.optBoolean("enabled")) "ВКЛ" else "ВЫКЛ"
                            val tgt = if (r.optBoolean("only_new_chats")) "Новые чаты" else r.optString("target_label", "Чат").ifEmpty { "Чат" }
                            sb.append("• [").append(st).append("] ").append(tgt)
                            val kw = r.optString("keywords", "")
                            if (kw.isNotEmpty()) sb.append(" (").append(kw).append(")")
                            sb.append("\n   → ").append(r.optString("reply_text", "")).append("\n\n")
                        }
                    } else {
                        sb.append("Активных правил пока нет. Триггер для конкретного человека удобно ставить прямо в меню чата (⋮ → Автоответчик 24/7).")
                    }
                } catch (_: Throwable) {
                    sb.append("Ошибка разбора ответа")
                }
            } else {
                sb.append("Не удалось загрузить правила с сервера")
            }
            AndroidUtilities.runOnUIThread {
                try {
                    dlg.setMessage(sb.toString().trim())
                } catch (_: Throwable) {
                }
            }
        }.start()
    }

    private fun getDeleteAnimationLabel(style: Int): String = when (style) {
        NexogramConfig.DELETE_ANIM_OFF -> "Отключено"
        NexogramConfig.DELETE_ANIM_THANOS -> "1. Распад в пыль (Thanos)"
        NexogramConfig.DELETE_ANIM_SHATTER -> "2. Кристальные осколки"
        NexogramConfig.DELETE_ANIM_PEEL -> "3. Отклеивание стикера"
        NexogramConfig.DELETE_ANIM_BLOCKS -> "4. Пиксельные блоки"
        NexogramConfig.DELETE_ANIM_SAND -> "5. Гравитационный песок"
        else -> "2. Кристальные осколки"
    }

    private fun showDeleteAnimationPicker() {
        val ctx = context ?: return
        val options = arrayOf(
            "Отключено",
            "1. Распад в пыль (Thanos)",
            "2. Кристальные осколки (Shatter)",
            "3. Отклеивание стикера (Sticker Peel)",
            "4. Пиксельные блоки (Pixel Blocks)",
            "5. Гравитационный песок (Gravity Sand)"
        )
        val dlg = AlertDialog.Builder(ctx)
            .setTitle("Анимация удаления сообщений")
            .setItems(options) { _, which ->
                NexogramConfig.setDeleteAnimationStyle(which)
                listView.adapter?.update(true)
            }
            .setNegativeButton("Закрыть", null)
            .create()
        dlg.show()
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

    private fun showVoiceRecordColorDialog() {
        val ctx = parentActivity ?: return
        var selectedColor = NexogramConfig.getVoiceRecordColor()
        val wheelHsv = floatArrayOf(270f, 0.72f, 0.96f)
        if (selectedColor != 0) {
            android.graphics.Color.colorToHSV(selectedColor or -0x1000000, wheelHsv)
        }

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            setPadding(AndroidUtilities.dp(20f), AndroidUtilities.dp(14f), AndroidUtilities.dp(20f), AndroidUtilities.dp(8f))
        }

        // Live preview bar mimicking "Голосовой ввод..." glow pill
        val previewTv = android.widget.TextView(ctx).apply {
            text = "Голосовой ввод..."
            textSize = 14f
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(11f), AndroidUtilities.dp(16f), AndroidUtilities.dp(11f))
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack))
        }
        val previewBg = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = AndroidUtilities.dp(22f).toFloat()
        }
        previewTv.background = previewBg
        root.addView(previewTv, org.telegram.ui.Components.LayoutHelper.createLinear(org.telegram.ui.Components.LayoutHelper.MATCH_PARENT, org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 12f))

        val statusTv = android.widget.TextView(ctx).apply {
            textSize = 13f
            setTextColor(Theme.getColor(Theme.key_dialogTextGray3))
            gravity = android.view.Gravity.CENTER
        }
        root.addView(statusTv, org.telegram.ui.Components.LayoutHelper.createLinear(org.telegram.ui.Components.LayoutHelper.MATCH_PARENT, org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT, 0f, 0f, 0f, 10f))

        val updatePreview = {
            val active = if (selectedColor == 0) Theme.getColor(Theme.key_featuredStickers_addButton) else (selectedColor or -0x1000000)
            previewBg.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(active, 38))
            previewBg.setStroke(AndroidUtilities.dp(1.8f), active)
            statusTv.text = com.radolyn.ayugram.nexogram.NexogramVoiceColorLogic.formatVoiceColorLabel(selectedColor)
        }

        // Preset color swatches
        val presets = intArrayOf(
            0,
            com.radolyn.ayugram.nexogram.NexogramVoiceColorLogic.COLOR_VIOLET,
            com.radolyn.ayugram.nexogram.NexogramVoiceColorLogic.COLOR_PINK,
            com.radolyn.ayugram.nexogram.NexogramVoiceColorLogic.COLOR_EMERALD,
            com.radolyn.ayugram.nexogram.NexogramVoiceColorLogic.COLOR_GOLD,
            com.radolyn.ayugram.nexogram.NexogramVoiceColorLogic.COLOR_CRIMSON,
            com.radolyn.ayugram.nexogram.NexogramVoiceColorLogic.COLOR_SKY
        )
        val swatchRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
        }
        for (c in presets) {
            val dot = View(ctx)
            val bg = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                val fill = if (c == 0) Theme.getColor(Theme.key_featuredStickers_addButton) else c
                setColor(fill)
                setStroke(AndroidUtilities.dp(2f), if (c == 0) 0x80FFFFFF.toInt() else 0x40FFFFFF)
            }
            dot.background = bg
            dot.setOnClickListener {
                selectedColor = c
                if (c != 0) {
                    android.graphics.Color.colorToHSV(c, wheelHsv)
                }
                updatePreview()
            }
            swatchRow.addView(dot, org.telegram.ui.Components.LayoutHelper.createLinear(32, 32, 4f, 0f, 4f, 0f))
        }
        root.addView(swatchRow, org.telegram.ui.Components.LayoutHelper.createLinear(org.telegram.ui.Components.LayoutHelper.MATCH_PARENT, 36, 0f, 0f, 0f, 12f))

        // Interactive Color Wheel
        val wheelView = object : View(ctx) {
            private val wPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private val sPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private val kPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private val kStroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = AndroidUtilities.dpf2(2.2f)
                color = -0x1
            }
            private var lastSz = -1

            override fun onDraw(canvas: android.graphics.Canvas) {
                val sz = Math.min(width, height)
                if (sz <= 0) return
                val cx = width / 2f
                val cy = height / 2f
                val r = sz / 2f - AndroidUtilities.dp(8f)
                if (lastSz != sz) {
                    lastSz = sz
                    val cols = intArrayOf(-0x10000, -0x100, -0xff0100, -0xff0001, -0xffff01, -0xff01, -0x10000)
                    wPaint.shader = android.graphics.SweepGradient(cx, cy, cols, null)
                    sPaint.shader = android.graphics.RadialGradient(cx, cy, r, -0x1, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP)
                }
                canvas.drawCircle(cx, cy, r, wPaint)
                canvas.drawCircle(cx, cy, r, sPaint)

                val rad = Math.toRadians(wheelHsv[0].toDouble())
                val kx = cx + (Math.cos(rad) * wheelHsv[1] * r).toFloat()
                val ky = cy + (Math.sin(rad) * wheelHsv[1] * r).toFloat()
                kPaint.color = android.graphics.Color.HSVToColor(wheelHsv)
                canvas.drawCircle(kx, ky, AndroidUtilities.dp(10f).toFloat(), kPaint)
                canvas.drawCircle(kx, ky, AndroidUtilities.dp(10f).toFloat(), kStroke)
            }

            override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
                val act = event.actionMasked
                if (act == android.view.MotionEvent.ACTION_DOWN || act == android.view.MotionEvent.ACTION_MOVE || act == android.view.MotionEvent.ACTION_UP) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    val cx = width / 2f
                    val cy = height / 2f
                    val r = Math.min(width, height) / 2f - AndroidUtilities.dp(8f)
                    val dx = event.x - cx
                    val dy = event.y - cy
                    val dist = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    var ang = Math.toDegrees(Math.atan2(dy.toDouble(), dx.toDouble()))
                    if (ang < 0) ang += 360.0
                    wheelHsv[0] = ang.toFloat()
                    wheelHsv[1] = Math.min(1f, dist / Math.max(1f, r))
                    selectedColor = android.graphics.Color.HSVToColor(wheelHsv)
                    invalidate()
                    updatePreview()
                    return true
                }
                return super.onTouchEvent(event)
            }
        }
        root.addView(wheelView, org.telegram.ui.Components.LayoutHelper.createLinear(200, 200, android.view.Gravity.CENTER_HORIZONTAL, 0, 0, 0, 8))
        updatePreview()

        AlertDialog.Builder(ctx)
            .setTitle("Цвет записи голосовых")
            .setView(root)
            .setPositiveButton("Сохранить") { _, _ ->
                NexogramConfig.setVoiceRecordColor(selectedColor)
                listView.adapter?.update(true)
            }
            .setNeutralButton("По теме") { _, _ ->
                NexogramConfig.setVoiceRecordColor(0)
                listView.adapter?.update(true)
            }
            .setNegativeButton("Отмена", null)
            .show()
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
        root.addView(tasksContainer)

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
}
