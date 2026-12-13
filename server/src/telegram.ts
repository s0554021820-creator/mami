import { Env } from "./env";
import { chat } from "./ai";

// Webhook של טלגרם: כשמישהו כותב לבוט, טלגרם שולח עדכון לכאן, מאמי מייצרת תשובה
// עם ה-AI של השרת, ומשיבה בטלגרם - הכל בשרת, בלי שהאפליקציה תהיה פתוחה.

const TG_SYSTEM =
  "את מאמי, עוזרת אישית חכמה וחמה שעונה בטלגרם בעברית. עני בקצרה, בבהירות ובידידותיות. " +
  "אם שואלים שאלת ידע - עני לגופה. אל תמציאי מידע שאינך בטוחה בו.";

async function tgSend(env: Env, chatId: number | string, text: string): Promise<void> {
  const token = env.TELEGRAM_BOT_TOKEN;
  if (!token) return;
  const url = `https://api.telegram.org/bot${token}/sendMessage`;
  await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ chat_id: chatId, text }),
  });
}

// מקבל עדכון של טלגרם ומטפל בהודעת טקסט. מחזיר true אם טופל.
export async function handleTelegramWebhook(req: Request, env: Env): Promise<Response> {
  // אימות: טלגרם שולח את הסוד שהגדרנו בכותרת. אם הגדרנו סוד - בודקים.
  if (env.TELEGRAM_WEBHOOK_SECRET) {
    const got = req.headers.get("X-Telegram-Bot-Api-Secret-Token") || "";
    if (got !== env.TELEGRAM_WEBHOOK_SECRET) {
      return new Response("forbidden", { status: 403 });
    }
  }
  let update: any = null;
  try {
    update = await req.json();
  } catch {
    return new Response("bad", { status: 200 }); // תמיד 200 לטלגרם כדי שלא ינסה שוב ושוב
  }
  const msg = update?.message || update?.edited_message;
  const chatId = msg?.chat?.id;
  const textIn = (msg?.text || "").trim();
  if (!chatId || !textIn) return new Response("ok", { status: 200 });

  // פקודת /start
  if (textIn === "/start") {
    await tgSend(env, chatId, "היי! אני מאמי 🤖 אפשר לשאול אותי כל דבר כאן בטלגרם.");
    return new Response("ok", { status: 200 });
  }

  const res = await chat(env, {
    engine: "auto",
    system: TG_SYSTEM,
    messages: [{ role: "user", content: textIn }],
    max_tokens: 1024,
  });
  await tgSend(env, chatId, res.ok && res.text ? res.text : "סליחה, לא הצלחתי לענות כרגע.");
  return new Response("ok", { status: 200 });
}

// רישום ה-webhook מול טלגרם (קוראים לזה פעם אחת אחרי הפריסה).
export async function setTelegramWebhook(env: Env, publicUrl: string): Promise<Response> {
  const token = env.TELEGRAM_BOT_TOKEN;
  if (!token) return new Response(JSON.stringify({ ok: false, error: "no TELEGRAM_BOT_TOKEN" }), { status: 400 });
  const hookUrl = `${publicUrl.replace(/\/+$/, "")}/telegram/webhook`;
  const body: any = { url: hookUrl };
  if (env.TELEGRAM_WEBHOOK_SECRET) body.secret_token = env.TELEGRAM_WEBHOOK_SECRET;
  const r = await fetch(`https://api.telegram.org/bot${token}/setWebhook`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  const txt = await r.text();
  return new Response(txt, { status: 200, headers: { "Content-Type": "application/json" } });
}
