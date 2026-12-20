import { Env } from "./env";

// ========================================================================
// שכבת מסד הנתונים (Cloudflare D1 / SQLite) של מאמי.
// הכול מסונן לפי device כדי שכל משתמש יראה רק את שלו.
// אם אין binding של MAMI_DB (לא הוגדר D1 עדיין) - כל פונקציה מחזירה ריק/לא עושה
// כלום, כך ששום דבר לא נשבר והאפליקציה ממשיכה לעבוד מול הזיכרון המקומי.
// ========================================================================

export function hasDb(env: Env): boolean {
  return !!env.MAMI_DB;
}

function uid(): string {
  // crypto.randomUUID זמין ב-Workers; fallback ליתר ביטחון.
  try {
    return crypto.randomUUID();
  } catch {
    return "id" + Date.now() + Math.floor(Math.random() * 1e9).toString(36);
  }
}

// ---------- זיכרון (memory) ----------
export interface MemoryRow { key: string; value: string; updated_at: number; }

export async function memoryList(env: Env, device: string): Promise<MemoryRow[]> {
  if (!env.MAMI_DB) return [];
  const r = await env.MAMI_DB.prepare(
    "SELECT key, value, updated_at FROM memory WHERE device=? ORDER BY updated_at DESC"
  ).bind(device).all<MemoryRow>();
  return r.results ?? [];
}

export async function memorySet(env: Env, device: string, key: string, value: string): Promise<void> {
  if (!env.MAMI_DB) return;
  await env.MAMI_DB.prepare(
    "INSERT INTO memory (device, key, value, updated_at) VALUES (?,?,?,strftime('%s','now')) " +
      "ON CONFLICT(device, key) DO UPDATE SET value=excluded.value, updated_at=excluded.updated_at"
  ).bind(device, key, value).run();
}

export async function memoryDelete(env: Env, device: string, key: string): Promise<void> {
  if (!env.MAMI_DB) return;
  await env.MAMI_DB.prepare("DELETE FROM memory WHERE device=? AND key=?").bind(device, key).run();
}

// ---------- רשימות + סעיפים ----------
export interface ListItem { id: string; text: string; done: number; position: number; }
export interface ListWithItems { id: string; title: string; created_at: number; items: ListItem[]; }

export async function listsAll(env: Env, device: string): Promise<ListWithItems[]> {
  if (!env.MAMI_DB) return [];
  const lists = await env.MAMI_DB.prepare(
    "SELECT id, title, created_at FROM lists WHERE device=? ORDER BY created_at DESC"
  ).bind(device).all<{ id: string; title: string; created_at: number }>();
  const out: ListWithItems[] = [];
  for (const l of lists.results ?? []) {
    const items = await env.MAMI_DB.prepare(
      "SELECT id, text, done, position FROM list_items WHERE list_id=? ORDER BY done ASC, position ASC, created_at ASC"
    ).bind(l.id).all<ListItem>();
    out.push({ ...l, items: items.results ?? [] });
  }
  return out;
}

export async function listCreate(env: Env, device: string, title: string): Promise<string | null> {
  if (!env.MAMI_DB) return null;
  const id = uid();
  await env.MAMI_DB.prepare("INSERT INTO lists (id, device, title) VALUES (?,?,?)")
    .bind(id, device, title.slice(0, 200)).run();
  return id;
}

export async function listRename(env: Env, device: string, id: string, title: string): Promise<void> {
  if (!env.MAMI_DB) return;
  await env.MAMI_DB.prepare("UPDATE lists SET title=? WHERE id=? AND device=?")
    .bind(title.slice(0, 200), id, device).run();
}

export async function listDelete(env: Env, device: string, id: string): Promise<void> {
  if (!env.MAMI_DB) return;
  // ודא שהרשימה שייכת למכשיר לפני מחיקת הסעיפים.
  const owner = await env.MAMI_DB.prepare("SELECT id FROM lists WHERE id=? AND device=?")
    .bind(id, device).first<{ id: string }>();
  if (!owner) return;
  await env.MAMI_DB.batch([
    env.MAMI_DB.prepare("DELETE FROM list_items WHERE list_id=?").bind(id),
    env.MAMI_DB.prepare("DELETE FROM lists WHERE id=? AND device=?").bind(id, device),
  ]);
}

// ודא בעלות על רשימה (מונע עריכת רשימה של מכשיר אחר).
async function ownsList(env: Env, device: string, listId: string): Promise<boolean> {
  if (!env.MAMI_DB) return false;
  const r = await env.MAMI_DB.prepare("SELECT id FROM lists WHERE id=? AND device=?")
    .bind(listId, device).first<{ id: string }>();
  return !!r;
}

export async function itemAdd(env: Env, device: string, listId: string, text: string): Promise<string | null> {
  if (!env.MAMI_DB) return null;
  if (!(await ownsList(env, device, listId))) return null;
  const id = uid();
  const pos = Date.now();
  await env.MAMI_DB.prepare("INSERT INTO list_items (id, list_id, text, position) VALUES (?,?,?,?)")
    .bind(id, listId, text.slice(0, 500), pos).run();
  return id;
}

export async function itemToggle(env: Env, device: string, listId: string, itemId: string, done: boolean): Promise<void> {
  if (!env.MAMI_DB) return;
  if (!(await ownsList(env, device, listId))) return;
  await env.MAMI_DB.prepare("UPDATE list_items SET done=? WHERE id=? AND list_id=?")
    .bind(done ? 1 : 0, itemId, listId).run();
}

export async function itemDelete(env: Env, device: string, listId: string, itemId: string): Promise<void> {
  if (!env.MAMI_DB) return;
  if (!(await ownsList(env, device, listId))) return;
  await env.MAMI_DB.prepare("DELETE FROM list_items WHERE id=? AND list_id=?").bind(itemId, listId).run();
}

export async function itemsClearDone(env: Env, device: string, listId: string): Promise<void> {
  if (!env.MAMI_DB) return;
  if (!(await ownsList(env, device, listId))) return;
  await env.MAMI_DB.prepare("DELETE FROM list_items WHERE list_id=? AND done=1").bind(listId).run();
}

// ---------- תזכורות ----------
export interface Reminder {
  id: string; text: string; due_at: number; repeat_daily: number; done: number;
}

export async function remindersAll(env: Env, device: string): Promise<Reminder[]> {
  if (!env.MAMI_DB) return [];
  const r = await env.MAMI_DB.prepare(
    "SELECT id, text, due_at, repeat_daily, done FROM reminders WHERE device=? ORDER BY due_at ASC"
  ).bind(device).all<Reminder>();
  return r.results ?? [];
}

export async function reminderAdd(
  env: Env, device: string, text: string, dueAt: number, repeatDaily: boolean
): Promise<string | null> {
  if (!env.MAMI_DB) return null;
  const id = uid();
  await env.MAMI_DB.prepare(
    "INSERT INTO reminders (id, device, text, due_at, repeat_daily) VALUES (?,?,?,?,?)"
  ).bind(id, device, text.slice(0, 500), dueAt, repeatDaily ? 1 : 0).run();
  return id;
}

export async function reminderDone(env: Env, device: string, id: string): Promise<void> {
  if (!env.MAMI_DB) return;
  await env.MAMI_DB.prepare("UPDATE reminders SET done=1 WHERE id=? AND device=?").bind(id, device).run();
}

export async function reminderDelete(env: Env, device: string, id: string): Promise<void> {
  if (!env.MAMI_DB) return;
  await env.MAMI_DB.prepare("DELETE FROM reminders WHERE id=? AND device=?").bind(id, device).run();
}

// תזכורות שהגיע זמנן (לשלב ה-push שרץ ב-scheduled). חוצה-מכשירים כי זה פנימי לשרת.
export async function remindersDue(env: Env, now: number): Promise<(Reminder & { device: string })[]> {
  if (!env.MAMI_DB) return [];
  const r = await env.MAMI_DB.prepare(
    "SELECT id, device, text, due_at, repeat_daily, done FROM reminders WHERE done=0 AND due_at<=? ORDER BY due_at ASC LIMIT 100"
  ).bind(now).all<Reminder & { device: string }>();
  return r.results ?? [];
}
