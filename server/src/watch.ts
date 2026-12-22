import { Env } from "./env";
import { hasDb } from "./db";
import { notifyDevice } from "./telegram";
import { extractPrice, isBlockedPage } from "./price";
import { logAudit } from "./audit";

// ============================================================================
// מעקבים בענן: "המחשב של מאמי שעובד בלעדיך". השרת בודק כתובות אתרים לפי ה-cron
// (כל 15 דק'), גם כשהטלפון כבוי, ומודיע בטלגרם כשתנאי מתקיים:
//   price - המחיר ירד/עלה לסף שהגדרת
//   text  - טקסט מסוים הופיע בעמוד (למשל "המכירה פתוחה", "כרטיסים זמינים")
//   gone  - טקסט מסוים נעלם מהעמוד (למשל "אזל המלאי" → המוצר חזר)
// חשוב: מאמי תופסת את הרגע ומכינה - הקנייה/הפעולה עצמה נשארת באישור המשתמש.
// ============================================================================

export interface Watch {
  id: string;
  device: string;
  kind: string;      // price | text | gone
  url: string;
  keyword: string;
  op: string;        // lte | gte
  threshold: number;
  note: string;
  status: string;    // active | hit | error
  last_value: string;
  checks: number;
  checked_at: number;
  hit_at: number;
  created_at: number;
  notified: number;  // 0 = הופעל אבל ההודעה עוד לא נמסרה
}

const MAX_PER_DEVICE = 20;        // תקרה לכל משתמש
const MAX_FETCH_BYTES = 800_000;  // 800KB לכל עמוד
const FETCH_TIMEOUT_MS = 12_000;
const MAX_WATCHES_PER_RUN = 25;   // תקרת בטיחות לכל ריצת cron (מתחלפים לפי checked_at)
const BATCH = 5;                  // כמה עמודים לבדוק במקביל

function rid(): string {
  return "w_" + Math.random().toString(36).slice(2, 10) + Date.now().toString(36).slice(-4);
}

export async function watchesForDevice(env: Env, device: string): Promise<Watch[]> {
  if (!hasDb(env)) return [];
  const r = await env.MAMI_DB!.prepare(
    "SELECT * FROM watches WHERE device=? ORDER BY created_at DESC"
  ).bind(device).all();
  return (r.results as unknown as Watch[]) || [];
}

export async function addWatch(env: Env, device: string, w: Partial<Watch>): Promise<Watch | null> {
  if (!hasDb(env)) return null;
  const count = await env.MAMI_DB!.prepare("SELECT COUNT(*) AS c FROM watches WHERE device=? AND status='active'")
    .bind(device).first<{ c: number }>();
  if (count && count.c >= MAX_PER_DEVICE) return null;
  const url = (w.url || "").trim();
  if (!/^https?:\/\//i.test(url)) return null;
  const kind = w.kind === "price" || w.kind === "text" || w.kind === "gone" ? w.kind : "text";
  const op = w.op === "gte" ? "gte" : "lte";
  if (kind !== "price" && !(w.keyword || "").trim()) return null;   // אין מה לחפש
  if (kind === "price" && !(Number(w.threshold) > 0)) return null;   // אין יעד
  const id = rid();
  await env.MAMI_DB!.prepare(
    "INSERT INTO watches (id, device, kind, url, keyword, op, threshold, note, status) VALUES (?,?,?,?,?,?,?,?, 'active')"
  ).bind(
    id, device, kind, url,
    (w.keyword || "").slice(0, 200), op, Number(w.threshold) || 0,
    (w.note || "").slice(0, 200)
  ).run();
  const row = await env.MAMI_DB!.prepare("SELECT * FROM watches WHERE id=?").bind(id).first<Watch>();
  await logAudit(env, device, {
    connector: "watch", op: "watch.register", risk: "public_read",
    decision: "allow", status: "success", ran_on: "cloud",
    detail: `${kind} · ${(w.note || url).slice(0, 80)}`,
  });
  return row || null;
}

export async function removeWatch(env: Env, device: string, id: string): Promise<boolean> {
  if (!hasDb(env)) return false;
  const r = await env.MAMI_DB!.prepare("DELETE FROM watches WHERE id=? AND device=?").bind(id, device).run();
  return (r.meta?.changes || 0) > 0;
}

// --- חילוץ והערכה ---

function stripHtml(html: string): string {
  return html
    .replace(/<(del|s|strike)\b[\s\S]*?<\/\1>/gi, " ")   // מחיר ישן מחוק
    .replace(/<script[\s\S]*?<\/script>/gi, " ")
    .replace(/<style[\s\S]*?<\/style>/gi, " ")
    .replace(/<[^>]+>/g, " ")
    .replace(/&nbsp;/g, " ")
    .replace(/&amp;/g, "&")
    .replace(/\s+/g, " ")
    .trim();
}

export async function fetchText(url: string): Promise<string | null> {
  const html = await fetchHtml(url);
  return html === null ? null : stripHtml(html);
}

async function fetchHtml(url: string): Promise<string | null> {
  const ctrl = new AbortController();
  const t = setTimeout(() => ctrl.abort(), FETCH_TIMEOUT_MS);
  try {
    const res = await fetch(url, {
      signal: ctrl.signal,
      headers: { "User-Agent": "Mozilla/5.0 (compatible; MamiWatch/1.0)", "Accept-Language": "he,en" },
      redirect: "follow",
    });
    if (!res.ok) return null;
    const reader = res.body?.getReader();
    if (!reader) return await res.text();
    const chunks: Uint8Array[] = [];
    let total = 0;
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value) { chunks.push(value); total += value.length; if (total > MAX_FETCH_BYTES) { try { await reader.cancel(); } catch {} break; } }
    }
    const buf = new Uint8Array(total);
    let off = 0;
    for (const c of chunks) { buf.set(c, off); off += c.length; }
    return new TextDecoder().decode(buf);
  } catch {
    return null;
  } finally {
    clearTimeout(t);
  }
}

// בודק מעקב בודד. מחזיר {hit, detail, value} או null בשגיאת-רשת (לא נחשב שינוי).
export function evaluate(w: Watch, html: string): { hit: boolean; detail: string; value: string } | null {
  const pageText = stripHtml(html);
  if (isBlockedPage(pageText)) return null;
  if (w.kind === "price") {
    const price = extractPrice(html, pageText, w.keyword);
    if (price === null) return { hit: false, detail: "", value: "no_price" };
    const hit = w.op === "gte" ? price >= w.threshold : price <= w.threshold;
    const sign = w.op === "gte" ? "≥" : "≤";
    return { hit, detail: `המחיר עכשיו ${price} (היעד ${sign} ${w.threshold})`, value: String(price) };
  }
  if (w.kind === "text") {
    const kw = w.keyword.trim().toLowerCase();
    const found = kw.length > 0 && pageText.toLowerCase().includes(kw);
    return { hit: found, detail: found ? `הופיע בעמוד: "${w.keyword}"` : "", value: found ? "found" : "absent" };
  }
  if (w.kind === "gone") {
    const kw = w.keyword.trim().toLowerCase();
    const present = kw.length > 0 && pageText.toLowerCase().includes(kw);
    if (present) return { hit: false, detail: "", value: "present" };
    // "נעלם" נחשב רק אם ראינו את הטקסט בעבר. אחרת ייתכן שהוא מעולם לא היה בדף.
    if (w.last_value !== "present") return { hit: false, detail: "", value: "never_seen" };
    return { hit: true, detail: `נעלם מהעמוד: "${w.keyword}"`, value: "gone" };
  }
  return { hit: false, detail: "", value: "" };
}

// שולח את ההודעה על מעקב שהופעל, ומסמן "נמסר" רק אם היא באמת נשלחה.
async function deliverHit(env: Env, w: Watch, detail: string): Promise<void> {
  const sent = await notifyDevice(env, w.device,
    "מעקב הופעל\n\n" + (w.note.trim() || w.url) + (detail ? "\n" + detail : "") + "\n\n" + w.url +
    "\n\nהקנייה או הפעולה עצמה נשארת בידיים שלך.");
  if (sent) await env.MAMI_DB!.prepare("UPDATE watches SET notified=1 WHERE id=?").bind(w.id).run();
}

// האפליקציה הציגה את ההתראה בעצמה (למי שלא חיבר טלגרם).
export async function ackWatch(env: Env, device: string, id: string): Promise<boolean> {
  const r = await env.MAMI_DB!.prepare("UPDATE watches SET notified=1 WHERE id=? AND device=?").bind(id, device).run();
  return (r.meta?.changes || 0) > 0;
}

// רץ מתוך ה-cron: עובר על המעקבים הפעילים, בודק, ומודיע בטלגרם על כל הפעלה.
export async function runWatches(env: Env): Promise<void> {
  if (!hasDb(env)) return;
  // הפעלות שההודעה עליהן לא נמסרה (למשל הטלגרם חובר רק אחר כך) - מנסים שוב, עד שבוע.
  const undelivered = await env.MAMI_DB!.prepare(
    "SELECT * FROM watches WHERE status='hit' AND notified=0 AND hit_at>? ORDER BY hit_at DESC LIMIT 20"
  ).bind(Date.now() - 7 * 24 * 3600_000).all();
  for (const w of (undelivered.results as unknown as Watch[]) || []) await deliverHit(env, w, "");
  const r = await env.MAMI_DB!.prepare(
    "SELECT * FROM watches WHERE status='active' ORDER BY checked_at ASC LIMIT ?"
  ).bind(MAX_WATCHES_PER_RUN).all();
  const list = (r.results as unknown as Watch[]) || [];
  // מעבדים במנות מקביליות כדי לא לחרוג מזמן ה-Worker.
  for (let i = 0; i < list.length; i += BATCH) {
    await Promise.all(list.slice(i, i + BATCH).map((w) => checkOne(env, w)));
  }
}

async function checkOne(env: Env, w: Watch): Promise<void> {
  const now = Date.now();
  try {
    const html = await fetchHtml(w.url);
    const ev = html === null ? null : evaluate(w, html);
    if (!ev) {
      // שגיאת רשת או דף חסימה - מעדכנים רק מונה/זמן, לא מסיקים כלום.
      await env.MAMI_DB!.prepare("UPDATE watches SET checks=checks+1, checked_at=? WHERE id=?")
        .bind(now, w.id).run();
      return;
    }
    if (ev.hit) {
      await env.MAMI_DB!.prepare("UPDATE watches SET status='hit', notified=0, last_value=?, checks=checks+1, checked_at=?, hit_at=? WHERE id=?")
        .bind(ev.value, now, now, w.id).run();
      const title = w.note.trim() || w.url;
      await deliverHit(env, w, ev.detail);
      await logAudit(env, w.device, {
        connector: "watch", op: "watch.hit", risk: "public_read",
        decision: "allow", status: "success", ran_on: "cloud",
        detail: `${(title).slice(0, 80)} — ${ev.detail}`,
      });
    } else {
      await env.MAMI_DB!.prepare("UPDATE watches SET last_value=?, checks=checks+1, checked_at=? WHERE id=?")
        .bind(ev.value, now, w.id).run();
    }
  } catch {
    // בדיקה בודדת שנכשלה לא שוברת את השאר.
    try {
      await env.MAMI_DB!.prepare("UPDATE watches SET checks=checks+1, checked_at=? WHERE id=?")
        .bind(now, w.id).run();
    } catch {}
  }
}
