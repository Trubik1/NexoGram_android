# Nexogram Feature Modules

Пакет `com.radolyn.ayugram.nexogram` содержит модули кастомных функций клиента Nexogram:

- **Анализ чата и «Итоги» (Wrapped):**
  - `NexogramChatAiHelper` — локальный подсчёт статистики чата (до `200 000` сообщений, инкрементальное дообучение/обновление, время суток, инициатор диалога, монологи, вопросы/восклицания, топ фраз/слов/эмодзи).
  - `NexogramChatStatsMath` — чистая JVM-математика и русскоязычное форматирование процентов, дней недели, месяцев, времени суток, эмодзи, скорости ответа, ночной активности и индекса вовлечённости.
  - `NexogramWrappedSlideBuilder` — порядок и переходы слайдов историй («Итоги чата»), счётчик и прогресс слайдов.
  - `NexogramChatWrappedDialog` — полноэкранный просмотрщик «Итогов» с мини-карточками, интерактивными графиками и экспортом.
  - `NexogramChatShareCard` — генератор PNG-карточки (`1080x1350`) для отправки.
- **Коллекционные юзернеймы (Fragment):**
  - `NexogramCollectibleCardFormatter` — форматирование заголовка, дат, цены, владельца и цвета карточки по цвету профиля.
- **Live-диктовка (TG 13.3) и отложенные подарки:**
  - `NexogramDictationTextLogic`, `NexogramLocalVoiceModel`, `NexogramVoiceTranscriber`, `NexogramDictationSettingsSheet`.
  - `NexogramScheduledGiftLogic`, `NexogramScheduledGiftReceiver`.
- **Онлайн-политика и фоновые сервисы:**
  - `NexogramOnlineStatusPolicy`, `NexogramAlwaysOnlineManager`, `NexogramOnlineService`, `NexogramAnalysisService`.

## Pure-JVM тесты

Тесты без зависимости от Android SDK лежат в `TMessagesProj/src/test/java/com/radolyn/ayugram/nexogram/`:
- `NexogramOnlineAndStatsTest`
- `NexogramCollectibleCardTest`
- `NexogramWrappedSlidesTest`
- `NexogramVoiceAndGiftTest`
- `NexogramSuiteSmokeTest` — кросс-модульный smoke-тест всех pure-JVM хелперов.
