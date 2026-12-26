# VladAI 1.0

Experimental Android assistant. All training and storage are local; no external model or paid API.

## Scientific research
Enter a topic and press "Научный поиск". The app queries OpenAlex, Europe PMC and Crossref over HTTPS on a background thread, deduplicates titles, ranks by word overlap and displays source links, available abstracts and an extractive selection of excerpts. Internet is required; query text is sent to these services. English queries generally work better. Results may include preprints and are not independently verified. This is not a full-text analysis or invention engine; it does not establish novelty or scientific validity. APIs may rate-limit or be unavailable.

## Commands
- `/учить текст` — train character and word transitions.
- `/запомни вопрос => ответ` — store an answer.
- `/забудь вопрос` — delete a stored answer.
- `/факт ключ => значение` — store a named fact.
- `/дайфакт ключ`, `/факты`, `/удалифакт ключ` — manage facts.
- `/статус` — show training and memory counts.
- `/очистить` — clear chat history without deleting training.
- `/помощь` — list commands.

Answer lookup supports exact and conservative word-overlap matching. Text generation is a simple statistical model, not a large language model. Image/video generation and app control are not implemented.

Build with Android SDK 35, JDK 17 and Gradle 8.9, or use GitHub Actions.


## Совместная работа ИИ (1.1)
Введи задачу, нажми «Совместная работа». В настройках участников укажи API-ключ, URL и ID модели минимум для двух сервисов. Поддержаны OpenAI, Claude (Anthropic), DeepSeek, Grok, Gemini и произвольный OpenAI-совместимый API. «Астра» требует адреса и модели совместимого сервиса; это не автоматическое подключение к приложению Astra. Доступность моделей зависит от провайдера.

Задача отправляется выбранным настроенным сервисам, затем ответы передаются первому ответившему сервису для общего итога. При ошибках показывается статус. Запросы могут быть платными. Подписка на чат не заменяет API-ключ. Ключи хранятся в приватных данных приложения без дополнительного шифрования; не используй ключи на чужом устройстве. Не отправляй конфиденциальные данные.
