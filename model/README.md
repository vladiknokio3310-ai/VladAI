# VladLM — собственная экспериментальная языковая модель

VladLM — decoder-only Transformer, обучаемый с нуля на PyTorch. Нет скачанных весов сторонних моделей и нет вызовов внешнего ИИ API. Это исследовательский прототип, не сопоставимый по возможностям с большими коммерческими языковыми моделями.

## Что входит

- `train.py`: обучение, отложенная проверка, метрики train/validation/perplexity в `metrics.jsonl`, сохранение последнего и лучшего checkpoint (`checkpoint.pt.best.pt`), продолжение обучения (`--resume`), генерация с top-k.
- `foundation_ru.txt`: небольшой проверенный вручную учебный корпус на русском языке.
- `autolearn.py`: тематический сбор статей русской Википедии по темам программирования, математики и компьютерных наук; сохраняет список источников.
- `export.py`: перенос весов в бинарный формат VLM1 для Android.
- `verify_export.py`: проверяет словарь, конфигурацию, имена, размеры и целостность всех тензоров.
- `VladLM.java`: CPU-инференс на Android для экспортированной модели.

Сбор текста не является обучением. Параметры модели меняются только во время запуска train.py.

## Обучение локально

```bash
python -m pip install torch numpy
python model/autolearn.py --batches 20 --collect-only
cat model/foundation_ru.txt model/corpus.txt > model/training_corpus.txt
python model/train.py --text model/training_corpus.txt --out model/checkpoint.pt --steps 3000 --width 128 --heads 4 --layers 4 --length 128 --batch 16
python model/train.py --sample model/checkpoint.pt --prompt "Вопрос: Что такое алгоритм? Ответ:" --count 100
python model/export.py model/checkpoint.pt model/vladlm.bin
python model/verify_export.py model/checkpoint.pt model/vladlm.bin
```

Для продолжения того же запуска с тем же корпусом и конфигурацией добавьте `--resume`. Не используйте другой корпус при возобновлении: словарь должен совпадать.

## Android и GitHub Actions

Workflow `.github/workflows/train-model.yml` собирает тематический корпус, обучает модель, сохраняет лучший checkpoint по validation loss, экспортирует именно его, добавляет `vladlm.bin` в assets и собирает debug APK. Отдельный workflow проверяет генерацию из лучшего checkpoint, целостность всех тензоров и совпадение модели внутри APK. Артефакты доступны в Actions в течение 14 дней после успешного запуска.

В текущем приложении экспериментальная модель доступна отдельно через пункт меню «Локальная нейросеть». Она не заменяет весь диалоговый движок автоматически. Для реального диалога ещё нужна безопасная асинхронная интеграция, оценка скорости и памяти на телефоне.

## Ограничения

Текущий символьный токенизатор и небольшая модель — лишь базовый прототип. Несколько тысяч шагов на ограниченном корпусе не создают знания уровня ChatGPT. Нужны гораздо более крупные лицензированные датасеты диалогов, программирования и рассуждений, надёжная токенизация, длительное обучение на ускорителях и систематические тесты качества. Ответы модели могут быть неверными; проверяйте важные сведения по источникам.


## Chat routing and safety

- Ordinary greetings and social messages are handled before the experimental character-level model.
- The raw model is available only through `/модель <prompt>` while its quality is being evaluated. It is not presented as a reliable conversational assistant yet.
- Automatic research collection is opt-in and disabled on first launch. Collected papers are reference material; collecting them does not update neural-network weights.
