/**
 * VladAI secure API gateway for Cloudflare Workers.
 *
 * Configure secrets with:
 *   npx wrangler secret put VLADAI_APP_TOKEN
 *   npx wrangler secret put OPENAI_API_KEY
 *   npx wrangler secret put DEEPSEEK_API_KEY
 *   npx wrangler secret put GROQ_API_KEY
 *   npx wrangler secret put XAI_API_KEY
 *   npx wrangler secret put GEMINI_API_KEY
 *   npx wrangler secret put ANTHROPIC_API_KEY
 *
 * Never commit real keys to this repository.
 */
const PROVIDERS = {
  deepseek: { url: "https://api.deepseek.com/chat/completions", key: "DEEPSEEK_API_KEY", model: "deepseek-chat" },
  groq: { url: "https://api.groq.com/openai/v1/chat/completions", key: "GROQ_API_KEY", model: "openai/gpt-oss-20b" },
  openai: { url: "https://api.openai.com/v1/chat/completions", key: "OPENAI_API_KEY", model: "gpt-4o-mini" },
  xai: { url: "https://api.x.ai/v1/chat/completions", key: "XAI_API_KEY", model: "grok-3-mini" },
  gemini: { url: "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions", key: "GEMINI_API_KEY", model: "gemini-2.5-flash" },
  anthropic: { url: "https://api.anthropic.com/v1/messages", key: "ANTHROPIC_API_KEY", model: "claude-3-5-haiku-latest" }
};
const ORDER = ["deepseek", "groq", "openai", "gemini", "xai", "anthropic"];

function json(data, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: {
    "content-type": "application/json; charset=utf-8",
    "cache-control": "no-store",
    "access-control-allow-origin": "*",
    "access-control-allow-methods": "POST, OPTIONS",
    "access-control-allow-headers": "authorization, content-type"
  }});
}
function error(message, status = 400) {
  return json({ error: { message, type: "vladai_gateway_error" } }, status);
}
async function callProvider(name, env, body) {
  const p = PROVIDERS[name], key = env[p.key];
  if (!key) throw new Error(name + ": API key is not configured on server");
  const model = typeof body.model === "string" && body.model.trim() ? body.model : p.model;
  const messages = Array.isArray(body.messages) ? body.messages : [];
  if (!messages.length) throw new Error("messages is required");
  let url = p.url, payload, headers = { "content-type": "application/json" };
  if (name === "anthropic") {
    headers["x-api-key"] = key;
    headers["anthropic-version"] = "2023-06-01";
    const system = messages.filter(m => m.role === "system").map(m => String(m.content || "")).join("\n");
    payload = { model, max_tokens: Math.min(Number(body.max_tokens) || 2048, 4096),
      messages: messages.filter(m => m.role !== "system").map(m => ({ role: m.role === "assistant" ? "assistant" : "user", content: String(m.content || "") })) };
    if (system) payload.system = system;
  } else {
    headers.authorization = "Bearer " + key;
    payload = { model, messages, max_tokens: Math.min(Number(body.max_tokens) || 2048, 4096) };
  }
  const response = await fetch(url, { method: "POST", headers, body: JSON.stringify(payload) });
  const raw = await response.text();
  if (!response.ok) throw new Error(name + " HTTP " + response.status + ": " + raw.slice(0, 500));
  const data = JSON.parse(raw);
  if (name === "anthropic") {
    const content = (data.content || []).filter(x => x.type === "text").map(x => x.text).join("");
    return { id: data.id || "vladai", object: "chat.completion", choices: [{ index: 0, message: { role: "assistant", content }, finish_reason: data.stop_reason || "stop" }], provider: name };
  }
  const result = { ...data, provider: name };
  return result;
}
export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: {
      "access-control-allow-origin": "*", "access-control-allow-methods": "POST, OPTIONS",
      "access-control-allow-headers": "authorization, content-type"
    }});
    const url = new URL(request.url);
    if (url.pathname === "/health") return json({ status: "online", service: "VladAI Gateway" });
    if (url.pathname !== "/v1/chat/completions") return error("Not found", 404);
    if (request.method !== "POST") return error("Method not allowed", 405);
    const supplied = (request.headers.get("authorization") || "").replace(/^Bearer\s+/i, "");
    if (!env.VLADAI_APP_TOKEN || supplied !== env.VLADAI_APP_TOKEN) return error("Unauthorized app token", 401);
    let body;
    try { body = await request.json(); } catch { return error("Invalid JSON"); }
    const requested = typeof body.provider === "string" ? body.provider.toLowerCase() : "auto";
    const candidates = requested === "auto" ? ORDER : [requested];
    const failures = [];
    for (const name of candidates) {
      if (!PROVIDERS[name]) return error("Unknown provider: " + name);
      if (!env[PROVIDERS[name].key]) { failures.push(name + ": key not configured"); continue; }
      try { return json(await callProvider(name, env, body)); }
      catch (e) { failures.push(String(e.message || e)); }
    }
    return error("All providers failed: " + failures.join(" | "), 502);
  }
};
