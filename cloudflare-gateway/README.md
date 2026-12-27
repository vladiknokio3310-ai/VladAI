# VladAI Cloudflare Gateway

This Worker keeps provider API keys on the server instead of inside the APK. The Android app must send requests to this gateway with a separate app token. Provider keys are configured as Cloudflare Worker secrets and must never be committed to Git.

## Deploy once

1. Create a free Cloudflare account and open Workers & Pages.
2. Install Node.js on a computer, then run:
   `npm install -g wrangler`
3. In this folder run:
   `npx wrangler login`
   `npx wrangler deploy`
4. Create a long random app token and save it as a Worker secret:
   `npx wrangler secret put VLADAI_APP_TOKEN`
5. Add whichever provider keys you own. Each command prompts for the value:
   - `npx wrangler secret put DEEPSEEK_API_KEY`
   - `npx wrangler secret put GROQ_API_KEY`
   - `npx wrangler secret put OPENAI_API_KEY`
   - `npx wrangler secret put GEMINI_API_KEY`
   - `npx wrangler secret put XAI_API_KEY`
   - `npx wrangler secret put ANTHROPIC_API_KEY`

The deployed endpoint is `https://<worker-name>.<account-subdomain>.workers.dev/v1/chat/completions`.
Health check: `https://<worker-name>.<account-subdomain>.workers.dev/health`.

## Request

Send a POST with `Authorization: Bearer <VLADAI_APP_TOKEN>` and JSON:
```json
{
  "provider": "auto",
  "model": "deepseek-chat",
  "messages": [{"role":"user","content":"Привет"}],
  "max_tokens": 2048
}
```

For `provider: "auto"`, the gateway tries configured providers in this order: DeepSeek, Groq, OpenAI, Gemini, xAI, Anthropic. A specific provider name can be used instead. The gateway normalizes Anthropic's response into the OpenAI chat-completions shape.

## Important

- Cloudflare deployment and API billing are separate. A free Worker does not make model API usage free.
- You must supply your own provider API keys. This repository contains no real keys.
- Set a strong private app token; anyone who obtains it can use your gateway and may cause API charges. Rotate it if exposed.
- Add rate limiting / Cloudflare Turnstile or per-user authentication before sharing the app publicly. CORS is not authentication.
- Never paste API keys into GitHub source files or the APK.
