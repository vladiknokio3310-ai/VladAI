# VladAI 0.7

Experimental Android assistant. All training and storage are local; no external model or paid API.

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
