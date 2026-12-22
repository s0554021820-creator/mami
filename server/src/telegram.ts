import { Env } from "./env";
import { chat } from "./ai";
import {
  consumeLinkCode, linkChat, deviceForChat, chatForDevice, factsForDevice, getHistory, pushHistory,
} from "./store";

// Webhook של טלגרם: כשמישהו כותב לבוט, טלגרם שולח עדכון לכאן, מאמי מייצרת תשובה
// עם ה-AI של השרת, ומשיבה בטלגרם - הכל בשרת, בלי שהאפליקציה תהיה פתוחה.
// עם KV: זיכרון שיחה אמיתי + "מאמי מכירה אותך" (הזיכרון מהאפליקציה) אחרי קישור.

const TG_SYSTEM_BASE =
  "את מאמי, עוזרת אישית חכמה, חמה ואישית שעונה בטלגרם בעברית. עני בבהירות, בחום ובידידותיות. " +
  "את זוכרת את השיחה ומתייחסת להקשר. אם שואלים שאלת ידע - עני לגופה. אל תמציאי מידע שאינך בטוחה בו. " +
  "שימי לב: בטלגרם את יכולה לשוחח, לייעץ ולהסביר, אבל לא לשלוט בטלפון של המשתמש (זה רק באפליקציה).";

async function tgSend(env: Env, chatId: number | string, text: string): Promise<boolean> {
  const token = env.TELEGRAM_BOT_TOKEN;
  if (!token) return false;
  const url = `https://api.telegram.org/bot${token}/sendMessage`;
  const r = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ chat_id: chatId, text }),
  });
  return r.ok;
}

// שליחת התראה יזומה למכשיר דרך טלגרם (אם המשתמש קישר את חשבונו). זה ערוץ ה-push
// שעובד גם כשהאפליקציה סגורה - בלי FCM. מחזיר true אם נשלח.
export async function notifyDevice(env: Env, device: string, msg: string): Promise<boolean> {
  try {
    const chatId = await chatForDevice(env, device);
    if (!chatId) return false;
    return await tgSend(env, chatId, msg);
  } catch {
    return false;
  }
}

// שליחת הודעה לבעלים של האפליקציה (לא למשתמש) - לגיבוי דיווחים. ה-chat נשמר
// כסוד שרת (TELEGRAM_OWNER_CHAT), לא נחשף ללקוח. מחזיר true אם נשלח.
export async function notifyOwner(env: Env, msg: string): Promise<boolean> {
  try {
    const chat = (env.TELEGRAM_OWNER_CHAT || "").trim();
    if (!chat) return false;
    return await tgSend(env, chat, msg);
  } catch {
    return false;
  }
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

  const chatKey = String(chatId);

  // פקודת /start
  if (textIn === "/start") {
    await tgSend(env, chatId,
      "היי! אני מאמי 🤖 אפשר לשאול אותי כל דבר כאן בטלגרם.\n\n" +
      "כדי שאכיר אותך ואזכור את מה שחשוב לך - קשר/י את החשבון: באפליקציה אמור/אמרי \"תחברי את הטלגרם\", קבל/י קוד, ושלח/י לי אותו כאן בתור: /link הקוד");
    return new Response("ok", { status: 200 });
  }

  // קישור חשבון: /link 123456
  if (textIn.startsWith("/link")) {
    const code = textIn.replace("/link", "").trim();
    if (!code) {
      await tgSend(env, chatId, "שלח/י: /link ואחריו הקוד מהאפליקציה (8 ספרות).");
      return new Response("ok", { status: 200 });
    }
    const device = await consumeLinkCode(env, code);
    if (!device) {
      await tgSend(env, chatId, "הקוד לא תקין או פג תוקף. צור/צרי קוד חדש באפליקציה (\"תחברי את הטלגרם\") ונסה/י שוב.");
      return new Response("ok", { status: 200 });
    }
    await linkChat(env, chatKey, device);
    await tgSend(env, chatId, "מצוין! חיברתי את הטלגרם לחשבון שלך ✅ עכשיו אני אכיר אותך ואזכור את מה שחשוב לך גם כאן.");
    return new Response("ok", { status: 200 });
  }

  // בונים פרומפט אישי: אם הצ'אט מקושר - מוסיפים את הזיכרון שהמשתמש גיבה לענן.
  let system = TG_SYSTEM_BASE;
  const device = await deviceForChat(env, chatKey);
  if (device) {
    const facts = await factsForDevice(env, device);
    if (facts.length > 0) {
      system += "\n\nמה שאת יודעת על המשתמש (מהזיכרון שלו):\n- " + facts.slice(-40).join("\n- ");
    }
  }

  // זיכרון שיחה: טוענים היסטוריה, מוסיפים את ההודעה החדשה.
  const history = await getHistory(env, chatKey);
  const messages = [
    ...history.map((m) => ({ role: m.role, content: m.content })),
    { role: "user" as const, content: textIn },
  ];

  const res = await chat(env, {
    engine: "auto",
    system,
    messages,
    max_tokens: 1024,
  });
  const reply = res.ok && res.text ? res.text : "סליחה, לא הצלחתי לענות כרגע.";
  await tgSend(env, chatId, reply);
  if (res.ok && res.text) await pushHistory(env, chatKey, textIn, reply);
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
