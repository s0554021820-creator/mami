import { mediaConfig, mediaUsage } from "./media";
import { Env } from "./env";

// אחסון בענן (KV) לסנכרון/גיבוי/זיכרון בין מכשירים, ולתזכורות מתוזמנות.
// המפתחות ב-KV בנויים לפי מזהה מכשיר כדי שכל משתמש יקבל את שלו בלבד.

function blobKey(device: string, name: string): string {
  return `blob:${device}:${name}`;
}

export async function saveBlob(env: Env, device: string, name: string, value: string): Promise<void> {
  if (!env.MAMI_KV) return;
  await env.MAMI_KV.put(blobKey(device, name), value);
}

export async function loadBlob(env: Env, device: string, name: string): Promise<string | null> {
  if (!env.MAMI_KV) return null;
  return await env.MAMI_KV.get(blobKey(device, name));
}

// --- הגבלת קצב (rate limit) להגנה על תקציב ה-AI ---
// סופר כמה בקשות הגיעו ממזהה נתון (מכשיר אם יש, אחרת IP) ביום הנוכחי. מחזיר true
// אם מותר להמשיך, false אם עברו את התקרה. בלי KV - תמיד מתירים (לא שוברים כלום).
export async function allowRate(
  env: Env,
  who: string,
  limitPerDay: number,
  ctx?: { waitUntil: (p: Promise<unknown>) => void }
): Promise<boolean> {
  if (!env.MAMI_KV) return true;
  const day = new Date().toISOString().slice(0, 10); // YYYY-MM-DD (UTC)
  const key = `rate:${day}:${who}`;
  const cur = parseInt((await env.MAMI_KV.get(key)) || "0", 10) || 0;
  if (cur >= limitPerDay) return false;
  // הכתיבה אינה על מסלול התגובה: fire-and-forget דרך waitUntil כדי לא להאט את
  // הבקשה (ולא להעמיס כתיבות KV על זמן התגובה). TTL ~48 שעות לניקוי עצמי.
  const write = env.MAMI_KV.put(key, String(cur + 1), { expirationTtl: 60 * 60 * 48 });
  if (ctx) ctx.waitUntil(write); else await write;
  return true;
}

// מגבלות יומיות אטומיות ב-D1: הגדלה ובדיקה בפקודה אחת, כך שגם 1,500 בקשות במקביל
// לא עוברות מכסה של 800 (ב-KV הקריאה והכתיבה נפרדות, ולכן כולן עברו). בלי D1 נופלים
// חזרה ל-KV. מחזיר: "ok" | "device" | "ip" | "total".
export async function checkQuotas(env: Env, dev: string, ip: string, ctx?: { waitUntil: (p: Promise<unknown>) => void }):
    Promise<"ok" | "device" | "ip" | "total"> {
  if (!env.MAMI_DB) {
    const [d, i] = await Promise.all([dev ? allowRate(env, "dev:" + dev, 800, ctx) : true, allowRate(env, "ip:" + ip, 3000, ctx)]);
    return !d ? "device" : !i ? "ip" : "ok";
  }
  const day = new Date().toISOString().slice(0, 10);
  const total = parseInt(env.AI_DAILY_LIMIT || "", 10) || 3000;
  const shard = Math.floor(Math.random() * 16);
  const up = "INSERT INTO usage_counter (k, n, day) VALUES (?, 1, ?) ON CONFLICT(k) DO UPDATE SET n=n+1 RETURNING n";
  try {
    const db = env.MAMI_DB;
    const res = await db.batch([
      db.prepare(up).bind(`dev:${day}:${dev || "none"}`, day),
      // IP משותף לאלפי לקוחות אצל ספקי סלולר (CGNAT), ולכן התקרה לפי IP גבוהה: היא רק בלם להחלפת מזהי מכשיר.
      db.prepare(up).bind(`ip:${day}:${ip}`, day),
      db.prepare(up).bind(`total:${day}:${shard}`, day),
      db.prepare("SELECT COALESCE(SUM(n),0) AS n FROM usage_counter WHERE k >= ? AND k < ?").bind(`total:${day}:`, `total:${day}:~`),
    ]);
    const n = (i: number) => Number((res[i].results?.[0] as { n?: number } | undefined)?.n ?? 0);
    if (dev && n(0) > 800) return "device";
    if (n(1) > 5000) return "ip";
    if (n(3) > total) return "total";
    return "ok";
  } catch {
    return "ok"; // תקלה במונה לא משביתה את מאמי
  }
}

// מכסה ומצב חיבור אמיתיים, להצגה בהגדרות ולכלי check_usage.
export async function usageFor(env: Env, dev: string): Promise<Record<string, unknown>> {
  const day = new Date().toISOString().slice(0, 10);
  let used: number | null = null;
  let dbCode = "db_not_connected";
  if (env.MAMI_DB) {
    try {
      const r = await env.MAMI_DB.prepare("SELECT n FROM usage_counter WHERE k=?").bind(`dev:${day}:${dev}`).first<{ n: number }>();
      used = r?.n ?? 0;
      dbCode = "ok";
    } catch { used = null; dbCode = "db_error"; }
  }
  return {
    ok: true,
    ai_used_today: used,
    ai_daily_limit: 800,
    database: !!env.MAMI_DB,
    storage: !!env.MAMI_KV,
    claude: !!env.CLAUDE_API_KEY,
    video: mediaConfig(env).video,
    media: await mediaUsage(env, dev),
    // קודים קצרים ומפורשים לכל רכיב, כדי שהאפליקציה תציג סטטוס אמיתי ולא "לא נמדדת"
    codes: {
      database: dbCode,
      claude: env.CLAUDE_API_KEY ? "ok" : "claude_key_missing",
      video: mediaConfig(env).video ? "ok" : (mediaConfig(env).code === "ok" ? "media_video_unsupported" : mediaConfig(env).code),
      media: mediaConfig(env).code,
      storage: env.MAMI_KV ? "ok" : "storage_not_connected",
    },
  };
}

// ניקוי שגרתי: מונים של אתמול ולפני, יומן פעולות מעל 90 יום, משימות שהסתיימו מעל 30 יום.
export async function housekeeping(env: Env): Promise<void> {
  if (!env.MAMI_DB) return;
  const now = Date.now();
  const today = new Date(now).toISOString().slice(0, 10);
  try {
    await env.MAMI_DB.batch([
      env.MAMI_DB.prepare("DELETE FROM usage_counter WHERE day < ?").bind(today),
      env.MAMI_DB.prepare("DELETE FROM audit_log WHERE ts < ?").bind(now - 90 * 86400_000),
      env.MAMI_DB.prepare("DELETE FROM goals WHERE status IN ('completed','failed','cancelled') AND updated_at < ?").bind(now - 30 * 86400_000),
    ]);
  } catch {}
}

// תקרה יומית כוללת לכל המשתמשים יחד. הטוקן של האפליקציה נמצא ב-APK ציבורי, ולכן
// בלי תקרה כזו אפשר לשרוף את תקציב ה-AI ע"י החלפת מזהה מכשיר וכתובת IP.
export async function allowTotal(env: Env): Promise<boolean> {
  if (!env.MAMI_DB) return true;
  const limit = parseInt(env.AI_DAILY_LIMIT || "", 10) || 3000;
  try {
    const day = new Date().toISOString().slice(0, 10);
    const r = await env.MAMI_DB.prepare(
      "INSERT INTO usage_daily (day, n) VALUES (?, 1) ON CONFLICT(day) DO UPDATE SET n=n+1 RETURNING n"
    ).bind(day).first<{ n: number }>();
    return !r || r.n <= limit;
  } catch {
    return true; // תקלה במונה לא משביתה את מאמי
  }
}

// --- תזכורות/פעולות מתוזמנות שהשרת מריץ (גם כשהאפליקציה סגורה) ---
export interface ScheduledItem {
  id: string;
  device: string;
  dueAt: number; // זמן יוניקס במילישניות
  kind: string; // "push" | "briefing" | ...
  title?: string;
  body?: string;
  pushToken?: string; // טוקן FCM של המכשיר (לשלב ה-push)
  repeatDaily?: boolean;
}

const SCHED_KEY = "sched:all";

export async function listScheduled(env: Env): Promise<ScheduledItem[]> {
  if (!env.MAMI_KV) return [];
  const raw = await env.MAMI_KV.get(SCHED_KEY);
  if (!raw) return [];
  try {
    return JSON.parse(raw) as ScheduledItem[];
  } catch {
    return [];
  }
}

export async function putScheduled(env: Env, items: ScheduledItem[]): Promise<void> {
  if (!env.MAMI_KV) return;
  await env.MAMI_KV.put(SCHED_KEY, JSON.stringify(items));
}

export async function addScheduled(env: Env, item: ScheduledItem): Promise<void> {
  const all = await listScheduled(env);
  all.push(item);
  await putScheduled(env, all);
}

// ========================================================================
// "שרת חכם": קישור טלגרם לחשבון + זיכרון שיחה. הכל ב-KV; בלי KV הכל מתנהג
// כמו קודם (צ'אט בסיסי) ולא נשבר דבר.
// ========================================================================

// קוד קישור חד-פעמי (קצר תוקף) שהאפליקציה מייצרת, והמשתמש שולח לבוט כ-/link CODE.
export async function makeLinkCode(env: Env, device: string): Promise<string | null> {
  if (!env.MAMI_KV) return null;
  // קוד אקראי חזק (crypto, לא Math.random שניתן לניחוש) בן 8 ספרות - כדי שלא יהיה
  // אפשר לנחש/להריץ בכוח קוד תקֵף ולחטוף את הקישור של משתמש אחר.
  const buf = new Uint32Array(1);
  crypto.getRandomValues(buf);
  const code = (10000000 + (buf[0] % 90000000)).toString(); // 8 ספרות
  await env.MAMI_KV.put(`link:${code}`, device, { expirationTtl: 600 }); // 10 דק'
  return code;
}

export async function consumeLinkCode(env: Env, code: string): Promise<string | null> {
  if (!env.MAMI_KV) return null;
  const device = await env.MAMI_KV.get(`link:${code}`);
  if (!device) return null;
  await env.MAMI_KV.delete(`link:${code}`);
  return device;
}

// מיפוי צ'אט טלגרם -> מכשיר (אחרי קישור), ובכיוון ההפוך (לשליחה יזומה).
export async function linkChat(env: Env, chatId: string, device: string): Promise<void> {
  if (!env.MAMI_KV) return;
  await env.MAMI_KV.put(`tgchat:${chatId}`, device);
  await env.MAMI_KV.put(`tgdev:${device}`, chatId);
}

export async function deviceForChat(env: Env, chatId: string): Promise<string | null> {
  if (!env.MAMI_KV) return null;
  return await env.MAMI_KV.get(`tgchat:${chatId}`);
}

export async function chatForDevice(env: Env, device: string): Promise<string | null> {
  if (!env.MAMI_KV) return null;
  return await env.MAMI_KV.get(`tgdev:${device}`);
}

// עובדות (הזיכרון של מאמי) שהאפליקציה מגבה לענן תחת השם "facts" (מערך מחרוזות).
export async function factsForDevice(env: Env, device: string): Promise<string[]> {
  const raw = await loadBlob(env, device, "facts");
  if (!raw) return [];
  try {
    const arr = JSON.parse(raw);
    return Array.isArray(arr) ? arr.filter((x) => typeof x === "string") : [];
  } catch {
    return [];
  }
}

// זיכרון שיחה קצר לכל צ'אט טלגרם (להמשכיות אמיתית, לא "דג זהב").
export interface TgMsg { role: "user" | "assistant"; content: string; }

export async function getHistory(env: Env, chatId: string): Promise<TgMsg[]> {
  if (!env.MAMI_KV) return [];
  const raw = await env.MAMI_KV.get(`tghist:${chatId}`);
  if (!raw) return [];
  try { return JSON.parse(raw) as TgMsg[]; } catch { return []; }
}

export async function pushHistory(env: Env, chatId: string, user: string, assistant: string): Promise<void> {
  if (!env.MAMI_KV) return;
  const hist = await getHistory(env, chatId);
  hist.push({ role: "user", content: user }, { role: "assistant", content: assistant });
  const trimmed = hist.slice(-12); // 6 סבבים אחרונים
  await env.MAMI_KV.put(`tghist:${chatId}`, JSON.stringify(trimmed), { expirationTtl: 60 * 60 * 24 * 7 });
}

// מחיקה מלאה של כל מה שהשרת שומר על המכשיר הזה (זכות למחיקה, בלחיצה אחת מההגדרות).
// דפים וקבצים שנוצרו נמחקים לבד אחרי 30 יום; אין להם קשר למזהה המכשיר מעבר לקישור.
export async function deleteDeviceData(env: Env, dev: string): Promise<{ db: string; storage: string }> {
  let db = "db_not_connected", storage = "storage_not_connected";
  if (env.MAMI_DB) {
    try {
      const d = env.MAMI_DB;
      await d.batch([
        d.prepare("DELETE FROM list_items WHERE list_id IN (SELECT id FROM lists WHERE device=?)").bind(dev),
        ...["lists", "memory", "reminders", "watches", "goals", "audit_log", "media_jobs"].map((t) => d.prepare(`DELETE FROM ${t} WHERE device=?`).bind(dev)),
        d.prepare("DELETE FROM usage_counter WHERE k LIKE ?").bind(`dev:%:${dev}`),
      ]);
      db = "ok";
    } catch { db = "db_error"; }
  }
  if (env.MAMI_KV) {
    try {
      const kv = env.MAMI_KV;
      const keys = (await kv.list({ prefix: `blob:${dev}:` })).keys.map((k) => k.name);
      const chat = await kv.get(`tgdev:${dev}`);
      if (chat) keys.push(`tgchat:${chat}`, `tghist:${chat}`);
      keys.push(`tgdev:${dev}`);
      await Promise.all(keys.map((k) => kv.delete(k)));
      storage = "ok";
    } catch { storage = "storage_error"; }
  }
  return { db, storage };
}
