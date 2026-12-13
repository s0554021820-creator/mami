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
