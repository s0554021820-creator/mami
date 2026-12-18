import { Env } from "./env";
import { json, text, cors, readJson } from "./http";
import { checkAppToken, deviceId } from "./auth";
import { chat, selfTest, ChatRequest } from "./ai";
import { saveBlob, loadBlob, listScheduled, putScheduled } from "./store";
import { handleTelegramWebhook, setTelegramWebhook } from "./telegram";
import { weather, news } from "./tools";
import {
  startCall, callStatus, cancelCall, companies,
  twimlOutboundHandler, twimlUserHandler, twimlHoldHandler, amdHandler,
  statusCallbackHandler, confHandler, mediaStreamHandler,
} from "./call/handlers";

// ========================================================================
// ה-Worker הראשי של מאמי. נקודות קצה:
//   GET  /health            - בדיקת חיות
//   POST /ai/chat           - פרוקסי AI (מפתחות מוסתרים בשרת)
//   POST /sync/save         - שמירת גיבוי/זיכרון בענן (לפי מכשיר)
//   GET  /sync/load?name=.. - טעינת גיבוי/זיכרון
// נקודות קצה נוספות (טלגרם webhook, push) ייווספו בשלבים הבאים.
// scheduled(): רץ לפי cron ("מאמי יוזמת" - בוקר טוב/תזכורות).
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
      const qToken = url.searchParams.get("token") || "";
      const okToken = checkAppToken(req, env) || (!!env.APP_TOKEN && qToken === env.APP_TOKEN);
      if (!okToken) return json(env, { ok: false, error: "unauthorized" }, 401);
      return json(env, await selfTest(env));
    }

    // --- Webhooks של סוכן השיחות (Twilio) - אימות בחתימת Twilio, לא ב-app-token ---
    if (path === "/call/stream") {
      return mediaStreamHandler(req, env, url, url.origin);
    }
    if (path === "/call/twiml/outbound" && req.method === "POST") {
      return await twimlOutboundHandler(req, env, url, url.origin);
    }
    if (path === "/call/twiml/user" && req.method === "POST") {
      return await twimlUserHandler(req, env, url, url.origin);
    }
    if (path === "/call/twiml/hold" && req.method === "POST") {
      return await twimlHoldHandler(req, env, url, url.origin);
    }
    if (path === "/call/amd" && req.method === "POST") {
      return await amdHandler(req, env, url, url.origin);
    }
    if (path === "/call/status-callback" && req.method === "POST") {
      return await statusCallbackHandler(req, env, url, url.origin);
    }
    if (path === "/call/conf" && req.method === "POST") {
      return await confHandler(req, env, url, url.origin);
    }

    // כל השאר דורש מפתח אפליקציה (אם הוגדר)
    if (!checkAppToken(req, env)) {
      return json(env, { ok: false, error: "unauthorized" }, 401);
    }

    // --- סוכן השיחות: בקרה ממאמי (דורש app-token) ---
    if (path === "/call/start" && req.method === "POST") {
      return await startCall(req, env, url.origin);
    }
    if (path === "/call/status" && req.method === "GET") {
      const id = url.searchParams.get("id") || "";
      if (!id) return json(env, { ok: false, error: "need id" }, 400);
      return await callStatus(env, id);
    }
    if (path === "/call/cancel" && req.method === "POST") {
      return await cancelCall(req, env);
    }
    if (path === "/call/companies" && req.method === "GET") {
      return await companies(env, url.searchParams.get("category") || "");
    }

    // --- פרוקסי AI ---
    if (path === "/ai/chat" && req.method === "POST") {
      const body = await readJson<ChatRequest>(req);
      if (!body) return json(env, { ok: false, error: "bad json" }, 400);
      const res = await chat(env, body);
      return json(env, res, res.ok ? 200 : 502);
    }

    // --- סנכרון/גיבוי בענן ---
    if (path === "/sync/save" && req.method === "POST") {
      const body = await readJson<{ name?: string; value?: string }>(req);
      if (!body || !body.name || typeof body.value !== "string") {
        return json(env, { ok: false, error: "need name + value" }, 400);
      }
      await saveBlob(env, deviceId(req), body.name, body.value);
      return json(env, { ok: true });
    }
    if (path === "/sync/load" && req.method === "GET") {
      const name = url.searchParams.get("name") || "";
      if (!name) return json(env, { ok: false, error: "need name" }, 400);
      const value = await loadBlob(env, deviceId(req), name);
      return json(env, { ok: true, value });
    }

    // --- כלים מובנים (בלי מפתח מהמשתמש) ---
    if (path === "/tools/weather" && req.method === "GET") {
      return json(env, { ok: true, text: await weather(url.searchParams.get("city") || "") });
    }
    if (path === "/tools/news" && req.method === "GET") {
      return json(env, { ok: true, text: await news(url.searchParams.get("topic") || "") });
    }

    // --- רישום ה-webhook של טלגרם (קוראים פעם אחת אחרי הפריסה) ---
    if (path === "/telegram/setup" && req.method === "GET") {
      return await setTelegramWebhook(env, url.origin);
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
