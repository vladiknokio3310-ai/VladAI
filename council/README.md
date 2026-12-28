# VladAI Council

Local web interface for a GPT / DeepSeek discussion about VladAI. It does not train the model, access GitHub, or edit code automatically. The ChatGPT conversation and its memory are not shared with API models. Review proposals before applying them.

## Run on your computer

Requires Python 3. No extra Python packages are needed.

In PowerShell, from the repository root:

```powershell
$env:OPENAI_API_KEY = "your OpenAI API key"
$env:DEEPSEEK_API_KEY = "your DeepSeek API key"
python council/server.py
```

Open http://127.0.0.1:8765 in your browser. The keys are read from the process environment; do not commit them or paste them into chat. API calls may incur charges. Start with one round (two calls). Optional environment variables OPENAI_MODEL and DEEPSEEK_MODEL override the default model names gpt-4o and deepseek-chat. Use models available to your accounts.

The page accepts a task and 1–3 rounds. Completed discussions are appended to council-log.jsonl in the working directory. The source checkbox sends selected local files from the repository to both API providers (up to 48,000 characters total). Review the SOURCE_FILES allowlist in server.py before sending. Missing or oversized files are skipped. Uncheck it to send only the task and discussion. Source code is sent to external services; do not include secrets in these files. The service listens only on localhost. Stop it with Ctrl+C.

This is a local prototype, not a hosted website or Android APK. It needs internet access to both API providers and valid API keys. Review the discussion and share the useful proposal with the developer to implement changes in the repository. No API key is needed to read the code.
