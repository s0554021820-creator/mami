import { Env } from "./env";
import { json, text, cors, readJson } from "./http";
import { checkAppToken, deviceId } from "./auth";
import { chat, ChatRequest } from "./ai";
import { saveBlob, loadBlob, listScheduled, putScheduled } from "./store";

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

    // כל השאר דורש מפתח אפליקציה (אם הוגדר)
    if (!checkAppToken(req, env)) {
      return json(env, { ok: false, error: "unauthorized" }, 401);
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
