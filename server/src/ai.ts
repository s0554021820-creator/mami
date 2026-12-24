import { Env } from "./env";

// ========================================================================
// פרוקסי AI: האפליקציה שולחת הודעות, השרת קורא למנוע עם *המפתחות שלו* (מוסתרים),
// עם fallback אוטומטי בין מנועים. כך אפשר לתת מחברים/AI מובנים בלי שהמשתמש
// יביא מפתח, והמפתחות אף פעם לא יושבים על המכשיר.
// ========================================================================

export interface ChatMsg {
  role: "system" | "user" | "assistant";
  content: string;
}

export interface ChatRequest {
  engine?: string; // auto | groq | gemini | claude | nvidia
  order?: string; // למשל "claude,groq,gemini"
  system?: string;
  messages?: ChatMsg[];
  max_tokens?: number;
  model?: string;
  // ראיית מסך: תמונה בקידוד base64 (בלי התחילית data:) שמצורפת להודעת המשתמש
  // האחרונה. כשקיימת, מנתבים למנוע שתומך בראייה (Claude/Gemini).
  image?: string;
  imageType?: string; // למשל "image/jpeg" (ברירת מחדל)
}

interface ImageInput {
  data: string;
  mediaType: string;
}

export interface ChatResult {
  ok: boolean;
  text?: string;
  engine?: string;
  error?: string;
  detail?: Record<string, string>; // סיבת הכישלון לכל מנוע (לאבחון)
}

const GROQ_MODEL = "openai/gpt-oss-120b";
const GEMINI_MODEL = "gemini-2.5-flash";
const CLAUDE_MODEL = "claude-haiku-5-5";
const NVIDIA_MODEL = "google/gemma-3-12b-it";

// --- Groq / NVIDIA (תואמי OpenAI) ---
async function openaiCompatible(
  endpoint: string,
  key: string,
  model: string,
  messages: ChatMsg[],
  maxTokens: number
): Promise<string | null> {
  const resp = await fetch(endpoint, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${key.trim()}` },
    body: JSON.stringify({ model, messages, max_tokens: maxTokens }),
  });
  if (!resp.ok) {
    const t = await resp.text().catch(() => "");
    throw new Error(`HTTP ${resp.status}: ${t.replace(/\s+/g, " ").slice(0, 200)}`);
  }
  const data: any = await resp.json();
  const txt = data?.choices?.[0]?.message?.content;
  if (typeof txt === "string" && txt.trim()) return txt.trim();
  throw new Error("empty response");
}

// --- Gemini ---
async function geminiChat(
  key: string,
  model: string,
  system: string,
  messages: ChatMsg[],
  maxTokens: number,
  image?: ImageInput
): Promise<string | null> {
  const contents = messages
    .filter((m) => m.role !== "system")
    .map((m) => ({
      role: m.role === "assistant" ? "model" : "user",
      parts: [{ text: m.content }] as any[],
    }));
  // מצרפים את התמונה להודעת המשתמש האחרונה כדי שהמודל "יראה" את המסך.
  if (image) {
    for (let i = contents.length - 1; i >= 0; i--) {
      if (contents[i].role === "user") {
        contents[i].parts.push({ inlineData: { mimeType: image.mediaType, data: image.data } });
        break;
      }
    }
  }
  const body: any = {
    contents,
    generationConfig: { maxOutputTokens: maxTokens },
  };
  const sysText = [system, ...messages.filter((m) => m.role === "system").map((m) => m.content)]
    .filter(Boolean)
    .join("\n");
  if (sysText) body.systemInstruction = { parts: [{ text: sysText }] };
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${key.trim()}`;
  const resp = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!resp.ok) {
    const t = await resp.text().catch(() => "");
    throw new Error(`HTTP ${resp.status}: ${t.replace(/\s+/g, " ").slice(0, 200)}`);
  }
  const data: any = await resp.json();
  const parts = data?.candidates?.[0]?.content?.parts;
  const txt = Array.isArray(parts) ? parts.map((p: any) => p?.text || "").join("") : "";
  if (txt.trim()) return txt.trim();
  throw new Error("empty response");
}

// --- Claude ---
async function claudeChat(
  key: string,
  model: string,
  system: string,
  messages: ChatMsg[],
  maxTokens: number,
  image?: ImageInput
): Promise<string | null> {
  const sysText = [system, ...messages.filter((m) => m.role === "system").map((m) => m.content)]
    .filter(Boolean)
    .join("\n");
  const msgs = messages
    .filter((m) => m.role !== "system")
    .map((m) => ({ role: m.role, content: m.content }));
  // Claude דורש שההודעה הראשונה תהיה של המשתמש ושהתפקידים יתחלפו. האפליקציה שולחת
  // היסטוריה שמתחילה לרוב ב-assistant (מאמי פותחת בברכה) - מה שגורם ל-Claude ל-400
  // וכך מבטל את מנגנון הגיבוי. מנקים: מסירים assistant פותחים, וממזגים רצפים מאותו תפקיד.
  let clean = msgs;
  while (clean.length && clean[0].role !== "user") clean = clean.slice(1);
  const merged: { role: string; content: string }[] = [];
  for (const m of clean) {
    const last = merged[merged.length - 1];
    if (last && last.role === m.role) last.content += "\n" + m.content;
    else merged.push({ role: m.role, content: m.content });
  }
  if (merged.length === 0) merged.push({ role: "user", content: " " });
  // מצרפים את התמונה (אם יש) להודעת המשתמש האחרונה כבלוק image, כדי שהמודל יראה את המסך.
  let finalMessages: any[] = merged;
  if (image) {
    finalMessages = merged.map((m) => ({ role: m.role, content: m.content as any }));
    for (let i = finalMessages.length - 1; i >= 0; i--) {
      if (finalMessages[i].role === "user") {
        finalMessages[i] = {
          role: "user",
          content: [
            { type: "image", source: { type: "base64", media_type: image.mediaType, data: image.data } },
            { type: "text", text: finalMessages[i].content },
          ],
        };
        break;
      }
    }
  }
  const resp = await fetch("https://api.anthropic.com/v1/messages", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "x-api-key": key.trim(),
      "anthropic-version": "2023-06-01",
    },
    body: JSON.stringify({ model, max_tokens: maxTokens, system: sysText || undefined, messages: finalMessages }),
  });
  if (!resp.ok) {
    const t = await resp.text().catch(() => "");
    throw new Error(`HTTP ${resp.status}: ${t.replace(/\s+/g, " ").slice(0, 200)}`);
  }
  const data: any = await resp.json();
  // קוראים את כל בלוקי הטקסט (לא רק הראשון) - מודלים יכולים להחזיר כמה בלוקים,
  // או בלוק "thinking" לפני הטקסט.
  const blocks = Array.isArray(data?.content) ? data.content : [];
  const txt = blocks
    .filter((b: any) => typeof b?.text === "string")
    .map((b: any) => b.text)
    .join("")
    .trim();
  if (txt) return txt;
  const types = blocks.map((b: any) => b?.type).join(",");
  throw new Error(`empty response (stop=${data?.stop_reason}, blocks=[${types}])`);
}

// בדיקה עצמית: מדווח אילו מפתחות קיימים, ומנסה קריאה קטנה לכל מנוע.
// מחזיר רק סטטוס (ללא ערכי מפתחות). לשימוש אבחון מהדפדפן.
export async function selfTest(env: Env): Promise<any> {
  const present = {
    groq: !!env.GROQ_API_KEY,
    nvidia: !!env.NVIDIA_API_KEY,
    gemini: !!env.GEMINI_API_KEY,
    claude: !!env.CLAUDE_API_KEY,
  };
  const tests: Record<string, string> = {};
  const trim = (s: string) => s.replace(/\s+/g, " ").slice(0, 300);

  // בודק גם אם במפתח יש רווח/שורה נוספת (סיבה נפוצה לכישלון כל המפתחות).
  const keyInfo: Record<string, string> = {};
  for (const [n, k] of [
    ["groq", env.GROQ_API_KEY],
    ["nvidia", env.NVIDIA_API_KEY],
    ["claude", env.CLAUDE_API_KEY],
  ] as const) {
    if (k) keyInfo[n] = `len=${k.length}, trimmed_len=${k.trim().length}, starts=${k.slice(0, 3)}`;
  }

  async function rawTest(name: string, ep: string, headers: any, body: any): Promise<string> {
    try {
      const r = await fetch(ep, { method: "POST", headers, body: JSON.stringify(body) });
      const txt = await r.text();
      return r.ok ? "ok (" + r.status + ")" : "HTTP " + r.status + ": " + trim(txt);
    } catch (e: any) {
      return "fetch error: " + (e?.message || String(e));
    }
  }

  if (env.GROQ_API_KEY) {
    tests.groq = await rawTest(
      "groq",
      "https://api.groq.com/openai/v1/chat/completions",
      { "Content-Type": "application/json", Authorization: `Bearer ${env.GROQ_API_KEY.trim()}` },
      { model: GROQ_MODEL, max_tokens: 16, messages: [{ role: "user", content: "hi" }] }
    );
  } else tests.groq = "no key";

  if (env.NVIDIA_API_KEY) {
    tests.nvidia = await rawTest(
      "nvidia",
      "https://integrate.api.nvidia.com/v1/chat/completions",
      { "Content-Type": "application/json", Authorization: `Bearer ${env.NVIDIA_API_KEY.trim()}` },
      { model: NVIDIA_MODEL, max_tokens: 16, messages: [{ role: "user", content: "hi" }] }
    );
  } else tests.nvidia = "no key";

  if (env.CLAUDE_API_KEY) {
    tests.claude = await rawTest(
      "claude",
      "https://api.anthropic.com/v1/messages",
      { "Content-Type": "application/json", "x-api-key": env.CLAUDE_API_KEY.trim(), "anthropic-version": "2023-06-01" },
      { model: CLAUDE_MODEL, max_tokens: 16, messages: [{ role: "user", content: "hi" }] }
    );
  } else tests.claude = "no key";

  tests.gemini = env.GEMINI_API_KEY ? "has key" : "no key";

  // רשימת המודלים הזמינים אצל כל ספק (כדי לבחור שם מודל עדכני).
  const models: Record<string, any> = {};
  async function listModels(name: string, ep: string, headers: any, pick: (d: any) => string[]) {
    try {
      const r = await fetch(ep, { headers });
      if (!r.ok) {
        models[name] = "HTTP " + r.status;
        return;
      }
      const d: any = await r.json();
      models[name] = pick(d).slice(0, 40);
    } catch (e: any) {
      models[name] = "err: " + (e?.message || String(e));
    }
  }
  if (env.GROQ_API_KEY) {
    await listModels(
      "groq",
      "https://api.groq.com/openai/v1/models",
      { Authorization: `Bearer ${env.GROQ_API_KEY.trim()}` },
      (d) => (d?.data || []).map((m: any) => m.id)
    );
  }
  if (env.NVIDIA_API_KEY) {
    await listModels(
      "nvidia",
      "https://integrate.api.nvidia.com/v1/models",
      { Authorization: `Bearer ${env.NVIDIA_API_KEY.trim()}` },
      (d) => (d?.data || []).map((m: any) => m.id)
    );
  }
  if (env.CLAUDE_API_KEY) {
    await listModels(
      "claude",
      "https://api.anthropic.com/v1/models",
      { "x-api-key": env.CLAUDE_API_KEY.trim(), "anthropic-version": "2023-06-01" },
      (d) => (d?.data || []).map((m: any) => m.id)
    );
  }

  return { ok: true, keys: present, keyInfo, tests, models };
}

// מריץ מנוע יחיד. מחזיר טקסט או null (אז ננסה את הבא בתור).
async function runEngine(
  name: string,
  env: Env,
  req: ChatRequest
): Promise<string | null> {
  const messages = req.messages || [];
  const system = req.system || "";
  const maxTokens = req.max_tokens && req.max_tokens > 0 ? Math.min(req.max_tokens, 4096) : 2048;
  const image: ImageInput | undefined = req.image
    ? { data: req.image, mediaType: req.imageType || "image/jpeg" }
    : undefined;
  // שגיאות אמת (HTTP/רשת) נזרקות כלפי מעלה כדי ש-chat() יתעד את הסיבה לכל מנוע.
  switch (name) {
    case "groq":
      if (!env.GROQ_API_KEY) return null;
      return await openaiCompatible(
        "https://api.groq.com/openai/v1/chat/completions",
        env.GROQ_API_KEY,
        req.model || GROQ_MODEL,
        system ? [{ role: "system", content: system }, ...messages] : messages,
        maxTokens
      );
    case "nvidia":
      if (!env.NVIDIA_API_KEY) return null;
      return await openaiCompatible(
        "https://integrate.api.nvidia.com/v1/chat/completions",
        env.NVIDIA_API_KEY,
        req.model || NVIDIA_MODEL,
        system ? [{ role: "system", content: system }, ...messages] : messages,
        maxTokens
      );
    case "gemini":
      if (!env.GEMINI_API_KEY) return null;
      return await geminiChat(env.GEMINI_API_KEY, req.model || GEMINI_MODEL, system, messages, maxTokens, image);
    case "claude":
      if (!env.CLAUDE_API_KEY) return null;
      return await claudeChat(env.CLAUDE_API_KEY, req.model || CLAUDE_MODEL, system, messages, maxTokens, image);
    default:
      return null;
  }
}

// הסרת עטיפת code-fence (```json ... ```) שחלק מהמודלים מוסיפים סביב ה-JSON,
// כדי שהאפליקציה תקבל תמיד JSON נקי לפענוח, לא משנה איזה מנוע ענה.
function stripFences(s: string): string {
  let t = s.trim();
  const m = t.match(/^```[a-zA-Z]*\s*\n?([\s\S]*?)\n?```$/);
  if (m) t = m[1].trim();
  return t;
}

// זיהוי בקשת תכנות/בניית אתרים (היוריסטיקה — לא מושלמת). רק משמות המשתמש האחרונות
// והמערכת. אם מזוהה, מנתבים ל-Claude שחזק בקוד; אחרת Gemini (המנוע הראשי) מוביל.
const CODING_HINTS = [
  // עברית
  "קוד", "תכנות", "לתכנת", "תתכנת", "בנה אתר", "בניית אתר", "פונקציה", "באג",
  "תקן את הקוד", "רכיב", "קומפוננטה", "סקריפט", "אלגוריתם",
  // אנגלית / שפות/כלים
  "code", "coding", "program ", "function", "debug", "bug", "website", "web app",
  "html", "css", "javascript", "typescript", "python", "kotlin", "java ", "react",
  "api", "regex", "sql", "compile", "git ", "npm", "gradle",
];
function looksLikeCoding(req: ChatRequest): boolean {
  const lastUser = [...(req.messages || [])].reverse().find((m) => m.role === "user");
  const hay = ((lastUser?.content || "") + " " + (req.system || "")).toLowerCase();
  return CODING_HINTS.some((h) => hay.includes(h));
}

// נקודת הכניסה: בוחר מנוע לפי engine/order, עם fallback אוטומטי.
export async function chat(env: Env, req: ChatRequest): Promise<ChatResult> {
  if (!req.messages || req.messages.length === 0) {
    return { ok: false, error: "no messages" };
  }
  let order: string[];
  if (req.image) {
    // ראיית מסך: רק מנועים שתומכים בתמונות. Gemini ראשי, Claude גיבוי.
    order = req.engine && req.engine !== "auto" ? [req.engine] : ["gemini", "claude"];
  } else if (req.engine && req.engine !== "auto") {
    order = [req.engine];
  } else if (req.order) {
    order = req.order.split(",").map((s) => s.trim()).filter(Boolean);
  } else if (looksLikeCoding(req)) {
    // תכנות ובניית אתרים: Claude מוביל (חזק בקוד), ואז Gemini/Groq כגיבוי.
    order = ["claude", "gemini", "groq", "nvidia"];
  } else {
    // ברירת מחדל (צ'אט): Gemini ראשי, Groq גיבוי בעומס/תקלה, ואז Claude ו-nvidia.
    order = ["gemini", "groq", "claude", "nvidia"];
  }
  const detail: Record<string, string> = {};
  for (const name of order) {
    try {
      const text = await runEngine(name, env, req);
      if (text) return { ok: true, text: stripFences(text), engine: name };
      detail[name] = "no key";
    } catch (e: any) {
      detail[name] = (e?.message || String(e)).slice(0, 220);
    }
  }
  return { ok: false, error: "no engine available (check server keys / API errors)", detail };
}
