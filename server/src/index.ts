import { Env } from "./env";
import { json, text, cors, readJson } from "./http";
import { checkAppToken, checkQueryToken, deviceId } from "./auth";
import { chat, selfTest, ChatRequest } from "./ai";
import { saveBlob, loadBlob, listScheduled, putScheduled, makeLinkCode, checkQuotas, housekeeping, chatForDevice, usageFor, allowRate } from "./store";
import { agentChat, AgentRequest } from "./agent";
import { servePublic } from "./files";
import { deleteDeviceData } from "./store";
import { startVideo, jobStatus } from "./media";
import {
  hasDb, memoryList, memorySet, memoryDelete,
  listsAll, listCreate, listRename, listDelete,
  itemAdd, itemToggle, itemDelete, itemsClearDone,
  remindersAll, reminderAdd, reminderDone, reminderDelete, remindersDue,
} from "./db";
import { handleTelegramWebhook, setTelegramWebhook, notifyDevice } from "./telegram";
import { weather, news } from "./tools";
import { watchesForDevice, addWatch, removeWatch, ackWatch, runWatches, Watch } from "./watch";
import { auditList, auditClear } from "./audit";
import { goalsForDevice, addGoal, approveGoal, cancelGoal, finishHandoff, tickGoal, getGoal, runGoals } from "./goals";
import { sendFeedback, FeedbackInput } from "./feedback";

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

    // מדיניות פרטיות ותנאי שימוש: ציבורי, מקור אחד (המסמך במאגר), כדי שהשרת והאפליקציה יפנו לאותו טקסט.
    if ((path === "/privacy" || path === "/terms") && req.method === "GET") {
      const doc = path === "/privacy" ? "PRIVACY_POLICY.md" : "TERMS_OF_USE.md";
      return Response.redirect("https://github.com/s0554021820-creator/mami/blob/main/docs/legal/" + doc, 302);
    }

    // דפים וקבצים שמאמי יצרה: ציבוריים לפי קישור, בלי טוקן.
    {
      const pub = await servePublic(env, req, path, req.headers.get("CF-Connecting-IP") || "0");
      if (pub) return pub;
    }

    // כל השאר דורש מפתח אפליקציה (אם הוגדר)
    if (!checkAppToken(req, env)) {
      return json(env, { ok: false, error: "unauthorized" }, 401);
    }

    // --- פרוקסי AI ---
    if (path === "/agent/chat" && req.method === "POST") {
      const dev = deviceId(req);
      const ip = req.headers.get("CF-Connecting-IP") || "0";
      const q = await checkQuotas(env, dev || "", ip, ctx);
      if (q !== "ok") return json(env, { ok: false, code: q === "total" ? "daily_budget" : "rate_limited",
        error: q === "total" ? "המכסה היומית של השירות נגמרה" : "המכסה היומית שלך נגמרה" }, 429);
      const body = await readJson<AgentRequest>(req);
      if (!body) return json(env, { ok: false, code: "bad_json", error: "גוף הבקשה אינו JSON" }, 400);
      const r = await agentChat(env, body, dev || "anon", new URL(req.url).origin);
      return json(env, r, r.ok ? 200 : 502);
    }

    // --- מדיה: וידאו מתחיל רק אחרי כרטיס אישור באפליקציה; התקדמות לפי job ---
    if (path === "/media/video/start" && req.method === "POST") {
      const dev = deviceId(req);
      if (!dev) return json(env, { ok: false, error: "bad device id" }, 400);
      const b = await readJson<{ id?: string }>(req);
      const r = await startVideo(env, url.origin, dev, String(b?.id || ""));
      return json(env, r, r.ok ? 200 : (r.code === "quota_exceeded" || r.code === "media_busy" ? 429 : r.code === "job_not_found" ? 404 : 502));
    }
    if (path === "/media/job" && req.method === "GET") {
      const dev = deviceId(req);
      if (!dev) return json(env, { ok: false, error: "bad device id" }, 400);
      return json(env, await jobStatus(env, url.origin, dev, url.searchParams.get("id") || ""));
    }
    if (path === "/data/delete" && req.method === "POST") {
      const dev = deviceId(req);
      if (!dev) return json(env, { ok: false, error: "bad device id" }, 400);
      const r = await deleteDeviceData(env, dev);
      const ok = r.db !== "db_error" && r.storage !== "storage_error";
      return json(env, { ok, codes: r }, ok ? 200 : 502);
    }
    if (path === "/usage" && req.method === "GET") {
      return json(env, await usageFor(env, deviceId(req) || "anon"));
    }

    if (path === "/ai/chat" && req.method === "POST") {
      const body = await readJson<ChatRequest>(req);
      if (!body) return json(env, { ok: false, error: "bad json" }, 400);
      // הגבלת קצב להגנה על תקציב ה-AI: תקרה נדיבה ליום לכל מזהה (מכשיר אם נשלח,
      // אחרת כתובת ה-IP). לא חוסם שימוש רגיל, רק מבול חריג.
      // בנוסף לתקרה לפי מכשיר יש תקרה לפי IP, כי את מזהה המכשיר אפשר להחליף בכל בקשה.
      const ip = req.headers.get("CF-Connecting-IP") || "noip";
      const dev = deviceId(req);
      // שתי הבדיקות במקביל, והכתיבה שלהן מחוץ למסלול התגובה (ctx.waitUntil),
      // כדי לא להוסיף זמן המתנה לכל בקשת צ'אט.
      const q = await checkQuotas(env, dev || "", ip, ctx);
      if (q === "device" || q === "ip") {
        return json(env, { ok: false, error: "rate_limited", say: "הגעת למכסת הבקשות להיום. אפשר לנסות שוב מחר." }, 429);
      }
      if (q === "total") {
        return json(env, { ok: false, error: "daily_budget", say: "הגענו למכסה היומית של השירות. אפשר לנסות שוב מחר." }, 429);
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

    // ================= מעקבים בענן ("המחשב של מאמי") =================
    if (path.startsWith("/watch/")) {
      const dev = deviceId(req);
      if (!dev) return json(env, { ok: false, error: "bad device id" }, 400);
      if (!hasDb(env)) return json(env, { ok: false, error: "db_unavailable", say: "מסד הנתונים עדיין לא מחובר בשרת." }, 503);

      if (path === "/watch/list" && req.method === "GET") {
        return json(env, { ok: true, watches: await watchesForDevice(env, dev) });
      }
      if (path === "/watch/add" && req.method === "POST") {
        const b = await readJson<Partial<Watch>>(req);
        if (!b || !b.url) return json(env, { ok: false, error: "need url" }, 400);
        const w = await addWatch(env, dev, b);
        if (!w) return json(env, { ok: false, error: "rejected", say: "לא הצלחתי להוסיף את המעקב (כתובת לא תקינה או שהגעת למקסימום מעקבים)." }, 400);
        return json(env, { ok: true, watch: w, linked: !!(await chatForDevice(env, dev)) });
      }
      if (path === "/watch/ack" && req.method === "POST") {
        const b = await readJson<{ id?: string }>(req);
        if (!b || !b.id) return json(env, { ok: false, error: "need id" }, 400);
        return json(env, { ok: await ackWatch(env, dev, b.id) });
      }
      if (path === "/watch/remove" && req.method === "POST") {
        const b = await readJson<{ id?: string }>(req);
        if (!b || !b.id) return json(env, { ok: false, error: "need id" }, 400);
        const ok = await removeWatch(env, dev, b.id);
        return json(env, { ok });
      }
      return json(env, { ok: false, error: "not found" }, 404);
    }

    // ================= משימות (TaskEngine + GoalsQueue) =================
    if (path.startsWith("/goal/")) {
      const dev = deviceId(req);
      if (!dev) return json(env, { ok: false, error: "bad device id" }, 400);
      if (!hasDb(env)) return json(env, { ok: false, error: "db_unavailable" }, 503);

      if (path === "/goal/list" && req.method === "GET") {
        return json(env, { ok: true, goals: await goalsForDevice(env, dev) });
      }
      if (path === "/goal/add" && req.method === "POST") {
        const b = await readJson<{ title?: string; source?: string; steps?: any[] }>(req);
        if (!b || !b.title || !Array.isArray(b.steps)) return json(env, { ok: false, error: "need title + steps" }, 400);
        const g = await addGoal(env, dev, b.title, b.source || "chat", b.steps);
        if (!g) return json(env, { ok: false, error: "rejected", say: "לא הצלחתי ליצור את המשימה (כותרת/צעדים לא תקינים)." }, 400);
        await tickGoal(env, g);                 // מריץ מיד עד ALLOW/ASK_USER
        const fresh = await getGoal(env, dev, g.id);
        return json(env, { ok: true, goal: fresh || g });
      }
      if (path === "/goal/approve" && req.method === "POST") {
        const b = await readJson<{ id?: string }>(req);
        if (!b || !b.id) return json(env, { ok: false, error: "need id" }, 400);
        const ok = await approveGoal(env, dev, b.id);
        return json(env, { ok, goal: ok ? await getGoal(env, dev, b.id) : null });
      }
      if (path === "/goal/done" && req.method === "POST") {
        const b = await readJson<{ id?: string }>(req);
        if (!b || !b.id) return json(env, { ok: false, error: "need id" }, 400);
        return json(env, { ok: await finishHandoff(env, dev, b.id) });
      }
      if (path === "/goal/cancel" && req.method === "POST") {
        const b = await readJson<{ id?: string }>(req);
        if (!b || !b.id) return json(env, { ok: false, error: "need id" }, 400);
        return json(env, { ok: await cancelGoal(env, dev, b.id) });
      }
      return json(env, { ok: false, error: "not found" }, 404);
    }

    // ================= שובל ביקורת (AuditTrail): "מה מאמי עשתה בשבילי" =================
    if (path.startsWith("/audit/")) {
      const dev = deviceId(req);
      if (!dev) return json(env, { ok: false, error: "bad device id" }, 400);
      if (!hasDb(env)) return json(env, { ok: false, error: "db_unavailable" }, 503);
      if (path === "/audit/list" && req.method === "GET") {
        const limit = parseInt(url.searchParams.get("limit") || "50", 10);
        return json(env, { ok: true, entries: await auditList(env, dev, limit) });
      }
      if (path === "/audit/clear" && req.method === "POST") {
        const n = await auditClear(env, dev);
        return json(env, { ok: true, removed: n });
      }
      return json(env, { ok: false, error: "not found" }, 404);
    }

    // ================= מסד נתונים (D1): זיכרון, רשימות, תזכורות =================
    if (path.startsWith("/db/")) {
      const dev = deviceId(req);
      if (!dev) return json(env, { ok: false, error: "bad device id" }, 400);
      if (!hasDb(env)) {
        return json(env, { ok: false, error: "db_unavailable", say: "מסד הנתונים עדיין לא מחובר בשרת." }, 503);
      }

      // --- זיכרון ---
      if (path === "/db/memory" && req.method === "GET") {
        return json(env, { ok: true, items: await memoryList(env, dev) });
      }
      if (path === "/db/memory" && req.method === "POST") {
        const b = await readJson<{ action?: string; key?: string; value?: string }>(req);
        if (!b || !b.key) return json(env, { ok: false, error: "need key" }, 400);
        if (b.action === "delete") { await memoryDelete(env, dev, b.key); return json(env, { ok: true }); }
        await memorySet(env, dev, b.key, b.value ?? "");
        return json(env, { ok: true });
      }

      // --- רשימות + סעיפים ---
      if (path === "/db/lists" && req.method === "GET") {
        return json(env, { ok: true, lists: await listsAll(env, dev) });
      }
      if (path === "/db/lists" && req.method === "POST") {
        const b = await readJson<{
          action?: string; id?: string; listId?: string; itemId?: string;
          title?: string; text?: string; done?: boolean;
        }>(req);
        if (!b || !b.action) return json(env, { ok: false, error: "need action" }, 400);
        switch (b.action) {
          case "create": {
            const id = await listCreate(env, dev, (b.title || "רשימה").trim());
            return json(env, { ok: !!id, id });
          }
          case "rename": {
            if (!b.id) return json(env, { ok: false, error: "need id" }, 400);
            await listRename(env, dev, b.id, (b.title || "").trim());
            return json(env, { ok: true });
          }
          case "delete": {
            if (!b.id) return json(env, { ok: false, error: "need id" }, 400);
            await listDelete(env, dev, b.id);
            return json(env, { ok: true });
          }
          case "add_item": {
            if (!b.listId || !b.text) return json(env, { ok: false, error: "need listId+text" }, 400);
            const id = await itemAdd(env, dev, b.listId, b.text.trim());
            return json(env, { ok: !!id, id });
          }
          case "toggle_item": {
            if (!b.listId || !b.itemId) return json(env, { ok: false, error: "need ids" }, 400);
            await itemToggle(env, dev, b.listId, b.itemId, !!b.done);
            return json(env, { ok: true });
          }
          case "delete_item": {
            if (!b.listId || !b.itemId) return json(env, { ok: false, error: "need ids" }, 400);
            await itemDelete(env, dev, b.listId, b.itemId);
            return json(env, { ok: true });
          }
          case "clear_done": {
            if (!b.listId) return json(env, { ok: false, error: "need listId" }, 400);
            await itemsClearDone(env, dev, b.listId);
            return json(env, { ok: true });
          }
          default: return json(env, { ok: false, error: "unknown action" }, 400);
        }
      }

      // --- תזכורות ---
      if (path === "/db/reminders" && req.method === "GET") {
        return json(env, { ok: true, reminders: await remindersAll(env, dev) });
      }
      if (path === "/db/reminders" && req.method === "POST") {
        const b = await readJson<{ action?: string; id?: string; text?: string; dueAt?: number; repeatDaily?: boolean }>(req);
        if (!b || !b.action) return json(env, { ok: false, error: "need action" }, 400);
        switch (b.action) {
          case "add": {
            if (!b.text || !b.dueAt) return json(env, { ok: false, error: "need text+dueAt" }, 400);
            const id = await reminderAdd(env, dev, b.text.trim(), b.dueAt, !!b.repeatDaily);
            return json(env, { ok: !!id, id });
          }
          case "done": {
            if (!b.id) return json(env, { ok: false, error: "need id" }, 400);
            await reminderDone(env, dev, b.id);
            return json(env, { ok: true });
          }
          case "delete": {
            if (!b.id) return json(env, { ok: false, error: "need id" }, 400);
            await reminderDelete(env, dev, b.id);
            return json(env, { ok: true });
          }
          default: return json(env, { ok: false, error: "unknown action" }, 400);
        }
      }

      return json(env, { ok: false, error: "not found" }, 404);
    }

    // ================= דיווחים ומשוב → לבעלים בלבד =================
    // המשתמש שולח באג/הצעה/תגובה (+תמונות/סרטונים). השרת שולח לבעלים במייל
    // (כתובת = סוד שרת). רייט-לימיט למניעת ספאם. אף פרט על הבעלים לא חוזר ללקוח.
    if (path === "/feedback" && req.method === "POST") {
      const dev = deviceId(req) || "anon";
      const okRate = await allowRate(env, "fb:" + dev, 30, ctx);
      if (!okRate) return json(env, { ok: false, error: "rate_limited", say: "שלחת הרבה דיווחים היום, נסה שוב מחר 🙏" }, 429);
      const b = await readJson<FeedbackInput>(req);
      if (!b || (!(b.text || "").trim() && !(b.attachments && b.attachments.length))) {
        return json(env, { ok: false, error: "empty", say: "אין מה לשלוח - כתוב משהו או צרף קובץ." }, 400);
      }
      const res = await sendFeedback(env, dev, b);
      if (res.ok) return json(env, { ok: true, say: "הדיווח נשלח, תודה! 🙏" });
      return json(env, { ok: false, error: res.error || "failed", say: "הדיווח לא נשלח כרגע. נסה שוב מאוחר יותר." }, 502);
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

    // תזכורות מתוך מסד הנתונים (D1) שהגיע זמנן - נשלחות בטלגרם, ונסגרות רק אחרי מסירה.
    if (hasDb(env)) {
      try {
        const due = await remindersDue(env, now);
        for (const r of due) {
          const sent = await notifyDevice(env, r.device, "תזכורת: " + r.text);
          // לא נמסר (אין טלגרם מחובר)? משאירים פתוח ומנסים שוב, עד יממה.
          if (!sent && now - r.due_at < 24 * 60 * 60 * 1000) continue;
          if (r.repeat_daily) {
            // תזכורת יומית - נדחף ליום הבא במקום להיסגר.
            await env.MAMI_DB!.prepare("UPDATE reminders SET due_at=? WHERE id=?")
              .bind(r.due_at + 24 * 60 * 60 * 1000, r.id).run();
          } else {
            await reminderDone(env, r.device, r.id);
          }
        }
      } catch {
        // אם ה-DB לא זמין/שגיאה - לא שוברים את שאר ה-cron.
      }
    }

    // מעקבים בענן: בודקים אתרים שהמשתמש ביקש לעקוב אחריהם, ומודיעים בטלגרם על הפעלה.
    try {
      await runWatches(env);
    } catch {
      // כשל במעקבים לא שובר את שאר ה-cron.
    }

    await housekeeping(env);

    // מנוע המשימות: מקדם משימות רב-שלביות פעילות (עוצר ל-needs_approval כשצריך).
    try {
      await runGoals(env);
    } catch {
      // כשל במנוע המשימות לא שובר את שאר ה-cron.
    }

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
