import { Env } from "./env";
import { json, text, cors, readJson } from "./http";
import { checkAppToken, checkQueryToken, deviceId } from "./auth";
import { chat, selfTest, ChatRequest } from "./ai";
import { saveBlob, loadBlob, listScheduled, putScheduled, makeLinkCode, allowRate } from "./store";
import { handleTelegramWebhook, setTelegramWebhook } from "./telegram";
import { weather, news } from "./tools";

// ========================================================================
// ה-Worker הראשי של Lion. נקודות קצה:
//   GET  /health            - בדיקת חיות
//   POST /ai/chat           - פרוקסי AI (מפתחות מוסתרים בשרת)
//   POST /sync/save         - שמירת גיבוי/זיכרון בענן (לפי מכשיר)
//   GET  /sync/load?name=.. - טעינת גיבוי/זיכרון
// נקודות קצה נוספות (טלגרם webhook, push) ייווספו בשלבים הבאים.
// scheduled(): רץ לפי cron ("Lion יוזמת" - בוקר טוב/תזכורות).
// ========================================================================

export default {
  async fetch(req: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    const url = new URL(req.url);
    const path = url.pathname.replace(/\/+$/, "") || "/";

    if (req.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: cors(env) });
    }

    if (path === "/" || path === "/health") {
      return json(env, { ok: true, service: "mami-server", time: Date.now() });
    }

    // Webhook של טלגרם - אימות עצמאי (secret token), לא דרך מפתח האפליקציה.
    if (path === "/telegram/webhook" && req.method === "POST") {
      return await handleTelegramWebhook(req, env);
    }

    // בדיקה עצמית לאבחון (איזה מנוע עובד). מאשרים טוקן בכותרת או ב-?token= (לנוחות דפדפן).
    if (path === "/ai/selftest" && req.method === "GET") {
      const okToken = checkAppToken(req, env) || checkQueryToken(url, env);
      if (!okToken) return json(env, { ok: false, error: "unauthorized" }, 401);
      return json(env, await selfTest(env));
    }

    // רישום ה-webhook של טלגרם - מתירים גם ?token= כדי שאפשר יהיה להפעיל בלחיצה מהדפדפן בטלפון.
    if (path === "/telegram/setup" && req.method === "GET") {
      const okToken = checkAppToken(req, env) || checkQueryToken(url, env);
      if (!okToken) return json(env, { ok: false, error: "unauthorized" }, 401);
      return await setTelegramWebhook(env, url.origin);
    }

    // כל השאר דורש מפתח אפליקציה (אם הוגדר)
    if (!checkAppToken(req, env)) {
      return json(env, { ok: false, error: "unauthorized" }, 401);
    }

    // --- פרוקסי AI ---
    if (path === "/ai/chat" && req.method === "POST") {
      const body = await readJson<ChatRequest>(req);
      if (!body) return json(env, { ok: false, error: "bad json" }, 400);
      // הגבלת קצב להגנה על תקציב ה-AI: תקרה נדיבה ליום לכל מזהה (מכשיר אם נשלח,
      // אחרת כתובת ה-IP). לא חוסם שימוש רגיל, רק מבול חריג.
      // בנוסף לתקרה לפי מכשיר יש תקרה לפי IP, כי את מזהה המכשיר אפשר להחליף בכל בקשה.
      const ip = req.headers.get("CF-Connecting-IP") || "noip";
      const dev = deviceId(req);
      const devOk = dev ? await allowRate(env, "dev:" + dev, 800) : true;
      const ipOk = await allowRate(env, "ip:" + ip, 2000);
      if (!devOk || !ipOk) {
        return json(env, { ok: false, error: "rate_limited", say: "הגעת למכסת הבקשות להיום. נסה שוב מחר 🙏" }, 429);
      }
      const res = await chat(env, body);
      return json(env, res, res.ok ? 200 : 502);
    }

    // --- סנכרון/גיבוי בענן ---
    if (path === "/sync/save" && req.method === "POST") {
      const body = await readJson<{ name?: string; value?: string }>(req);
      if (!body || !body.name || typeof body.value !== "string") {
        return json(env, { ok: false, error: "need name + value" }, 400);
      }
      const dev = deviceId(req);
      if (!dev) return json(env, { ok: false, error: "bad device id" }, 400);
      await saveBlob(env, dev, body.name, body.value);
      return json(env, { ok: true });
    }
    if (path === "/sync/load" && req.method === "GET") {
      const name = url.searchParams.get("name") || "";
      if (!name) return json(env, { ok: false, error: "need name" }, 400);
      const dev = deviceId(req);
      if (!dev) return json(env, { ok: false, error: "bad device id" }, 400);
      const value = await loadBlob(env, dev, name);
      return json(env, { ok: true, value });
    }

    // --- קישור חשבון טלגרם: מייצר קוד חד-פעמי למכשיר ---
    if (path === "/link/new" && req.method === "POST") {
      const dev = deviceId(req);
      if (!dev) return json(env, { ok: false, error: "bad device id" }, 400);
      const code = await makeLinkCode(env, dev);
      if (!code) return json(env, { ok: false, error: "kv_required" }, 503);
      return json(env, { ok: true, code });
    }

    // --- כלים מובנים (בלי מפתח מהמשתמש) ---
    if (path === "/tools/weather" && req.method === "GET") {
      return json(env, { ok: true, text: await weather(url.searchParams.get("city") || "") });
    }
    if (path === "/tools/news" && req.method === "GET") {
      return json(env, { ok: true, text: await news(url.searchParams.get("topic") || "") });
    }

    return json(env, { ok: false, error: "not found" }, 404);
  },

  // רץ אוטומטית לפי ה-cron ב-wrangler.toml. בודק תזכורות/פעולות שהגיע זמנן.
  async scheduled(_event: ScheduledController, env: Env, _ctx: ExecutionContext): Promise<void> {
    const now = Date.now();
    const all = await listScheduled(env);
    if (all.length === 0) return;
    const due = all.filter((i) => i.dueAt <= now);
    if (due.length === 0) return;
    // שלב push יטפל בשליחה בפועל. כרגע: מסמנים טיפול, ומסירים/מתזמנים מחדש.
    const keep = all.filter((i) => i.dueAt > now);
    for (const item of due) {
      // TODO (שלב push): לשלוח התראת FCM עם item.title/body ל-item.pushToken
      if (item.repeatDaily) {
        keep.push({ ...item, dueAt: item.dueAt + 24 * 60 * 60 * 1000 });
      }
    }
    await putScheduled(env, keep);
  },
};
