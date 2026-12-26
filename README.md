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
