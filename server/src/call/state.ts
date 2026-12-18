import { Env } from "../env";

// מצב שיחת-סוכן, נשמר ב-KV. כל שיחה היא רשומה אחת עם ציר זמן של אירועים,
// כך שאפליקציית מאמי יכולה למשוך סטטוס חי (polling) ולהציג התקדמות.

export type CallStatus =
  | "queued"
  | "dialing"
  | "navigating"
  | "waiting_queue"
  | "human_detected"
  | "bridging"
  | "connected"
  | "completed"
  | "failed"
  | "no_answer"
  | "canceled";

// סטטוסים סופיים - שיחה הסתיימה.
export const TERMINAL: CallStatus[] = ["completed", "failed", "no_answer", "canceled"];

export interface CallEvent {
  t: number;
  status: CallStatus;
  note?: string;
}

export interface CallSession {
  id: string;
  device: string;
  status: CallStatus;
  companyId?: string;
  companyName?: string;
  targetPhone: string;
  userPhone: string;
  goal: string;
  dtmfPlan: string;
  conferenceName: string;
  providerCallSid?: string;
  userCallSid?: string;
  bridgeEarly: boolean;
  record: boolean;
  createdAt: number;
  updatedAt: number;
  events: CallEvent[];
  summary?: string;
  recordingUrl?: string;
  queueWaitMs?: number;
}

function key(id: string): string {
  return `call:${id}`;
}

// שיחות חיות נשמרות גם באינדקס קצר כדי לנקות/להציג (אופציונלי).
export async function saveCall(env: Env, s: CallSession): Promise<void> {
  if (!env.MAMI_KV) return;
  s.updatedAt = Date.now();
  // שומר ליום (ttl) כדי לא לצבור לנצח; שיחה פעילה מתעדכנת וה-ttl מתחדש.
  await env.MAMI_KV.put(key(s.id), JSON.stringify(s), { expirationTtl: 60 * 60 * 24 });
}

export async function loadCall(env: Env, id: string): Promise<CallSession | null> {
  if (!env.MAMI_KV) return null;
  const raw = await env.MAMI_KV.get(key(id));
  if (!raw) return null;
  try {
    return JSON.parse(raw) as CallSession;
  } catch {
    return null;
  }
}

// עדכון סטטוס + רישום אירוע בציר הזמן. מחזיר את הרשומה המעודכנת (או null).
export async function setStatus(
  env: Env,
  id: string,
  status: CallStatus,
  note?: string
): Promise<CallSession | null> {
  const s = await loadCall(env, id);
  if (!s) return null;
  // לא חוזרים אחורה מסטטוס סופי.
  if (TERMINAL.includes(s.status)) return s;
  s.status = status;
  s.events.push({ t: Date.now(), status, note });
  if (s.events.length > 40) s.events = s.events.slice(-40);
  await saveCall(env, s);
  return s;
}

export function newId(): string {
  return "c_" + Math.random().toString(36).slice(2, 10) + Date.now().toString(36).slice(-4);
}

// תיאור ידידותי בעברית לסטטוס (להצגה במאמי).
export function statusText(status: CallStatus): string {
  switch (status) {
    case "queued": return "מתארגנת…";
    case "dialing": return "מחייגת למוקד…";
    case "navigating": return "מנווטת בתפריט הקולי…";
    case "waiting_queue": return "ממתינה בתור לנציג…";
    case "human_detected": return "נציג ענה!";
    case "bridging": return "מחברת אותך לנציג…";
    case "connected": return "מחוברים — דברו 🙂";
    case "completed": return "השיחה הסתיימה";
    case "failed": return "השיחה נכשלה";
    case "no_answer": return "אין מענה במוקד";
    case "canceled": return "השיחה בוטלה";
  }
}

// --- סטטיסטיקת זמני המתנה (חוכמת ההמונים) ---
export async function recordWait(env: Env, companyId: string, ms: number): Promise<void> {
  if (!env.MAMI_KV || !companyId || ms <= 0) return;
  const k = `waitstats:${companyId}`;
  const raw = await env.MAMI_KV.get(k);
  let avg = ms, n = 1;
  if (raw) {
    try {
      const o = JSON.parse(raw) as { avg: number; n: number };
      n = o.n + 1;
      avg = Math.round(o.avg + (ms - o.avg) / n); // ממוצע נע
    } catch { /* keep defaults */ }
  }
  await env.MAMI_KV.put(k, JSON.stringify({ avg, n }));
}

export async function getWait(env: Env, companyId: string): Promise<number | null> {
  if (!env.MAMI_KV || !companyId) return null;
  const raw = await env.MAMI_KV.get(`waitstats:${companyId}`);
  if (!raw) return null;
  try { return (JSON.parse(raw) as { avg: number }).avg; } catch { return null; }
}
