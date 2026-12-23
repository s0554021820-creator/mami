// ============================================================================
// דפים וקבצים שמאמי יוצרת (משחקון, דף נחיתה, STL). נשמרים ב-KV ל-30 יום ונגישים
// בקישור עם מזהה אקראי. הדפים רצים בארגז חול (CSP sandbox) בלי גישה לשרת עצמו.
// ============================================================================
import { Env } from "./env";

const TTL = 30 * 24 * 3600;
const newId = () => crypto.randomUUID().replace(/-/g, "").slice(0, 20);

export function pageProblems(html: string): string | null {
  if (html.length > 1_500_000) return "הדף גדול מדי (מעל 1.5MB)";
  if (/type\s*=\s*["']?password/i.test(html)) return "דפים עם שדה סיסמה אסורים (מניעת התחזות)";
  return null;
}

export async function savePage(env: Env, origin: string, dev: string, title: string, html: string, leads: boolean) {
  if (!env.MAMI_KV) return { ok: false as const, error: "storage_unavailable" };
  const bad = pageProblems(html);
  if (bad) return { ok: false as const, error: bad };
  const id = newId();
  const leadUrl = `${origin}/p/${id}/lead`;
  const body = html.replace(/\{\{LEAD_URL\}\}/g, leadUrl);
  await env.MAMI_KV.put("page:" + id, body, { expirationTtl: TTL, metadata: { dev, title: title.slice(0, 120), leads } });
  return { ok: true as const, id, url: `${origin}/p/${id}`, leadUrl: leads ? leadUrl : undefined };
}

export async function saveFile(env: Env, origin: string, dev: string, name: string, type: string, data: Uint8Array) {
  if (!env.MAMI_KV) return { ok: false as const, error: "storage_unavailable" };
  const id = newId();
  const safe = (name.replace(/[^\p{L}\p{N}._-]+/gu, "_").slice(0, 60) || "file").replace(/^_+/, "");
  await env.MAMI_KV.put("file:" + id, data, { expirationTtl: TTL, metadata: { dev, name: safe, type } });
  return { ok: true as const, id, url: `${origin}/f/${id}/${encodeURIComponent(safe)}` };
}

export async function listLeads(env: Env, dev: string, pageId: string): Promise<any> {
  if (!env.MAMI_KV) return { ok: false, error: "storage_unavailable" };
  const meta = await env.MAMI_KV.getWithMetadata<{ dev: string }>("page:" + pageId);
  if (!meta.value || meta.metadata?.dev !== dev) return { ok: false, error: "page_not_found" };
  const raw = await env.MAMI_KV.get("leads:" + pageId);
  return { ok: true, leads: raw ? JSON.parse(raw) : [] };
}

const PAGE_CSP = "sandbox allow-scripts allow-forms allow-popups allow-modals; default-src 'none'; " +
  "script-src 'unsafe-inline' https://cdn.jsdelivr.net https://cdnjs.cloudflare.com; style-src 'unsafe-inline' https://fonts.googleapis.com; " +
  "font-src https://fonts.gstatic.com data:; img-src data: blob: https:; media-src data: blob: https:; connect-src 'none'; form-action 'self'";

// בקשות ציבוריות (בלי טוקן): הצגת דף, הורדת קובץ, קבלת ליד מטופס בדף.
export async function servePublic(env: Env, req: Request, path: string, ip: string): Promise<Response | null> {
  const page = path.match(/^\/p\/([a-z0-9]{20})$/);
  const lead = path.match(/^\/p\/([a-z0-9]{20})\/lead$/);
  const file = path.match(/^\/f\/([a-z0-9]{20})(?:\/[^/]*)?$/);
  if (!page && !lead && !file) return null;
  if (!env.MAMI_KV) return new Response("storage unavailable", { status: 503 });
  const base = { "X-Content-Type-Options": "nosniff", "Referrer-Policy": "no-referrer", "Cache-Control": "private, max-age=300" };
  if (page && req.method === "GET") {
    const html = await env.MAMI_KV.get("page:" + page[1]);
    if (html === null) return new Response("הדף לא נמצא או שפג תוקפו", { status: 404, headers: { ...base, "Content-Type": "text/plain; charset=utf-8" } });
    return new Response(html, { headers: { ...base, "Content-Type": "text/html; charset=utf-8", "Content-Security-Policy": PAGE_CSP } });
  }
  if (lead && req.method === "POST") {
    const meta = await env.MAMI_KV.getWithMetadata<{ leads?: boolean }>("page:" + lead[1]);
    if (!meta.value || !meta.metadata?.leads) return new Response("not found", { status: 404 });
    const rk = `leadrl:${lead[1]}:${ip}`;
    const n = parseInt((await env.MAMI_KV.get(rk)) || "0", 10);
    if (n >= 20) return new Response("too many", { status: 429 });
    await env.MAMI_KV.put(rk, String(n + 1), { expirationTtl: 86400 });
    let fields: Record<string, string> = {};
    try {
      const f = await req.formData();
      for (const [k, v] of f.entries()) {
        if (Object.keys(fields).length >= 20) break;
        if (typeof v === "string") fields[k.slice(0, 40)] = v.slice(0, 500);
      }
    } catch { return new Response("bad form", { status: 400 }); }
    const key = "leads:" + lead[1];
    const list = JSON.parse((await env.MAMI_KV.get(key)) || "[]");
    if (list.length < 500) list.push({ at: Date.now(), ...fields });
    await env.MAMI_KV.put(key, JSON.stringify(list), { expirationTtl: TTL });
    return new Response('<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width"><body style="font-family:sans-serif;text-align:center;padding:40px" dir="rtl"><h2>תודה! הפרטים התקבלו.</h2>',
      { headers: { ...base, "Content-Type": "text/html; charset=utf-8" } });
  }
  if (file && req.method === "GET") {
    const r = await env.MAMI_KV.getWithMetadata<{ name: string; type: string }>("file:" + file[1], "arrayBuffer");
    if (!r.value) return new Response("הקובץ לא נמצא או שפג תוקפו", { status: 404, headers: { ...base, "Content-Type": "text/plain; charset=utf-8" } });
    const name = r.metadata?.name || "file";
    return new Response(r.value, { headers: { ...base, "Content-Type": r.metadata?.type || "application/octet-stream",
      "Content-Disposition": `${/^(image|video)\//.test(r.metadata?.type || "") ? "inline" : "attachment"}; filename*=UTF-8''${encodeURIComponent(name)}` } });
  }
  return new Response("method not allowed", { status: 405 });
}
