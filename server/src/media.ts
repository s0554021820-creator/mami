// ============================================================================
// יצירת תמונות וסרטונים דרך ספק מדיה חיצוני (פרוטוקול תואם OpenAI).
// המפתח רק כסוד שרת (MEDIA_API_KEY). שום דבר לא נשלח לספק לפני:
//   1. בדיקת הגדרה (media_key_missing / media_config_missing / media_video_unsupported)
//   2. שכבת ההגנה (guard.ts) - media_rejected / moderation_unavailable
//   3. שמירת מכסה אטומית ב-D1 (quota_exceeded / media_busy / db_not_connected)
// צריכה נרשמת רק אחרי הצלחה: עבודה שנכשלה מסומנת failed ולא נספרת.
// וידאו: הסוכן רק מכין (awaiting_approval). רק אחרי כרטיס אישור באפליקציה
// POST /media/video/start שולח לספק. ההתקדמות: GET /media/job.
// ============================================================================
import { Env } from "./env";
import { checkRequest, classify } from "./guard";
import { saveFile } from "./files";

const DAY = 86400_000;
const APPROVAL_TTL = 30 * 60_000;
const KV_MAX = 24 * 1024 * 1024;

export interface MediaConfig { image: boolean; video: boolean; code: string }

export function mediaConfig(env: Env): MediaConfig {
  if (!env.MEDIA_API_KEY) return { image: false, video: false, code: "media_key_missing" };
  if (!env.MEDIA_BASE_URL) return { image: false, video: false, code: "media_config_missing" };
  return { image: !!env.MEDIA_IMAGE_MODEL, video: !!env.MEDIA_VIDEO_MODEL, code: "ok" };
}

export const limits = (env: Env) => ({
  images: parseInt(env.MEDIA_MAX_DAILY_JOBS || "20", 10),
  videos: parseInt(env.MEDIA_MAX_DAILY_VIDEOS || "3", 10),
  concurrent: parseInt(env.MEDIA_MAX_CONCURRENT || "2", 10),
  globalImages: parseInt(env.MEDIA_GLOBAL_DAILY_IMAGES || "500", 10),
  globalVideos: parseInt(env.MEDIA_GLOBAL_DAILY_VIDEOS || "50", 10),
});

const dayStart = () => { const d = new Date(); d.setUTCHours(0, 0, 0, 0); return d.getTime(); };
const newId = () => crypto.randomUUID().replace(/-/g, "").slice(0, 20);
const base = (env: Env) => (env.MEDIA_BASE_URL || "").replace(/\/+$/, "");
const auth = (env: Env) => ({ Authorization: "Bearer " + (env.MEDIA_API_KEY || "").trim() });

export async function mediaUsage(env: Env, dev: string) {
  const cfg = mediaConfig(env);
  const L = limits(env);
  let images_left: number | null = null, videos_left: number | null = null;
  if (env.MAMI_DB) {
    try {
      const r = await env.MAMI_DB.prepare(
        "SELECT kind, COUNT(*) n FROM media_jobs WHERE device=? AND created_at>=? AND status IN ('running','done') GROUP BY kind"
      ).bind(dev, dayStart()).all<{ kind: string; n: number }>();
      const n = (k: string) => (r.results || []).find((x) => x.kind === k)?.n ?? 0;
      images_left = Math.max(0, L.images - n("image"));
      videos_left = Math.max(0, L.videos - n("video"));
    } catch {}
  }
  return { ...cfg, images_left, videos_left, quota: env.MAMI_DB ? "ok" : "db_not_connected" };
}

// שמירת מקום במכסה, אטומית: השורה נכנסת רק אם יש יתרה (אישית + כללית + במקביל).
async function reserve(env: Env, dev: string, kind: "image" | "video", id: string, prompt: string, source: string, status: string): Promise<string | null> {
  if (!env.MAMI_DB) return "db_not_connected";
  const L = limits(env);
  const now = Date.now(), d0 = dayStart();
  const mine = kind === "image" ? L.images : L.videos;
  const all = kind === "image" ? L.globalImages : L.globalVideos;
  const r = await env.MAMI_DB.prepare(
    `INSERT INTO media_jobs (id, device, kind, status, prompt, source, created_at, updated_at)
     SELECT ?1, ?2, ?3, ?4, ?5, ?6, ?7, ?7
     WHERE (SELECT COUNT(*) FROM media_jobs WHERE device=?2 AND kind=?3 AND created_at>=?8 AND status IN ('running','done')) < ?9
       AND (SELECT COUNT(*) FROM media_jobs WHERE kind=?3 AND created_at>=?8 AND status IN ('running','done')) < ?10
       AND (SELECT COUNT(*) FROM media_jobs WHERE device=?2 AND status='running' AND created_at>=?11) < ?12`
  ).bind(id, dev, kind, status, prompt.slice(0, 2000), source, now, d0, mine, all, now - 2 * 3600_000, L.concurrent).run();
  if (r.meta.changes) return null;
  // למה נכשל: במקביל או יומי
  const busy = await env.MAMI_DB.prepare("SELECT COUNT(*) n FROM media_jobs WHERE device=? AND status='running' AND created_at>=?")
    .bind(dev, now - 2 * 3600_000).first<{ n: number }>();
  return (busy?.n ?? 0) >= L.concurrent ? "media_busy" : "quota_exceeded";
}

async function setJob(env: Env, id: string, f: Record<string, string | number | null>) {
  if (!env.MAMI_DB) return;
  const keys = Object.keys(f);
  await env.MAMI_DB.prepare(`UPDATE media_jobs SET ${keys.map((k) => k + "=?").join(", ")}, updated_at=? WHERE id=?`)
    .bind(...keys.map((k) => f[k]), Date.now(), id).run();
}

// קריאה לספק עם ניסיון חוזר אחד (Backoff) על 429/5xx/ניתוק.
async function call(url: string, init: RequestInit, timeoutMs: number): Promise<{ res?: Response; code?: string }> {
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      const res = await fetch(url, { ...init, signal: AbortSignal.timeout(timeoutMs) });
      if ((res.status === 429 || res.status >= 500) && attempt === 0) { await new Promise((r) => setTimeout(r, 1500)); continue; }
      return { res };
    } catch (e: any) {
      if (attempt === 0) { await new Promise((r) => setTimeout(r, 1500)); continue; }
      return { code: e?.name === "TimeoutError" ? "media_timeout" : "media_network_error" };
    }
  }
  return { code: "media_network_error" };
}

async function providerError(res: Response): Promise<{ code: string; detail: string }> {
  const t = (await res.text().catch(() => "")).replace(/\s+/g, " ").slice(0, 200);
  if (res.status === 401 || res.status === 403) return { code: "media_key_invalid", detail: t };
  if (res.status === 429) return { code: "media_rate_limited", detail: t };
  if (res.status === 400 && /safety|policy|moderat|content|reject|blocked|nsfw/i.test(t)) return { code: "media_rejected", detail: t };
  return { code: "media_provider_error", detail: `HTTP ${res.status} ${t}` };
}

function b64ToBytes(b64: string): Uint8Array {
  const bin = atob(b64); const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}
function bytesToB64(u: Uint8Array): string {
  let s = ""; for (let i = 0; i < u.length; i += 0x8000) s += String.fromCharCode(...u.subarray(i, i + 0x8000));
  return btoa(s);
}
function sniff(u: Uint8Array): { type: string; ext: string } {
  if (u[0] === 0x89 && u[1] === 0x50) return { type: "image/png", ext: "png" };
  if (u[0] === 0xff && u[1] === 0xd8) return { type: "image/jpeg", ext: "jpg" };
  if (u[8] === 0x57 && u[9] === 0x45 && u[10] === 0x42 && u[11] === 0x50) return { type: "image/webp", ext: "webp" };
  return { type: "application/octet-stream", ext: "bin" };
}

// קלט קודם: asset_id של תמונה שמאמי יצרה (מזהה הקובץ), או "attached" = התמונה שצורפה עכשיו.
export async function loadSource(env: Env, dev: string, source: string, attached?: { b64: string; type: string }):
  Promise<{ bytes: Uint8Array; type: string; id: string } | { error: string } | null> {
  if (!source) return null;
  if (source === "attached") {
    if (!attached) return { error: "no_attached_image" };
    return { bytes: b64ToBytes(attached.b64), type: attached.type, id: "attached" };
  }
  if (!env.MAMI_KV || !/^[a-z0-9]{20}$/.test(source)) return { error: "asset_not_found" };
  const r = await env.MAMI_KV.getWithMetadata<{ dev: string; type: string }>("file:" + source, "arrayBuffer");
  if (!r.value || r.metadata?.dev !== dev || !String(r.metadata?.type).startsWith("image/")) return { error: "asset_not_found" };
  return { bytes: new Uint8Array(r.value as ArrayBuffer), type: r.metadata.type, id: source };
}

export type MediaResult =
  | { ok: true; asset_id: string; url: string; seed?: string; type: string }
  | { ok: false; code: string; detail?: string; category?: string };

export async function generateImage(env: Env, origin: string, dev: string, prompt: string, source = "", seed = "",
  attached?: { b64: string; type: string }): Promise<MediaResult> {
  const cfg = mediaConfig(env);
  if (cfg.code !== "ok") return { ok: false, code: cfg.code };
  if (!cfg.image) return { ok: false, code: "media_image_unsupported" };
  if (!env.MAMI_KV) return { ok: false, code: "storage_not_connected" };
  const src = await loadSource(env, dev, source, attached);
  if (src && "error" in src) return { ok: false, code: src.error };
  const v = await checkRequest(env, prompt, src ? { b64: bytesToB64(src.bytes), type: src.type } : undefined);
  if (!v.ok) return { ok: false, code: v.code, category: v.category };
  const id = newId();
  const q = await reserve(env, dev, "image", id, prompt, src?.id || "", "running");
  if (q) return { ok: false, code: q };

  let res: Response | undefined, code: string | undefined;
  if (src) {
    const fd = new FormData();
    fd.append("model", env.MEDIA_IMAGE_MODEL!);
    fd.append("prompt", prompt);
    fd.append("image", new Blob([src.bytes], { type: src.type }), "source." + sniff(src.bytes).ext);
    ({ res, code } = await call(base(env) + "/images/edits", { method: "POST", headers: auth(env), body: fd }, 120_000));
  } else {
    const body: any = { model: env.MEDIA_IMAGE_MODEL, prompt, n: 1 };
    if ((env.MEDIA_RESPONSE_FORMAT || "b64_json") !== "none") body.response_format = env.MEDIA_RESPONSE_FORMAT || "b64_json";
    if (seed) body.seed = /^\d+$/.test(seed) ? Number(seed) : seed;
    ({ res, code } = await call(base(env) + "/images/generations",
      { method: "POST", headers: { ...auth(env), "Content-Type": "application/json" }, body: JSON.stringify(body) }, 120_000));
  }
  const fail = async (c: string, detail?: string): Promise<MediaResult> => { await setJob(env, id, { status: "failed", error: c }); return { ok: false, code: c, detail }; };
  if (!res) return fail(code || "media_network_error");
  if (!res.ok) { const e = await providerError(res); return fail(e.code, e.detail); }
  const d: any = await res.json().catch(() => null);
  const item = d?.data?.[0];
  let bytes: Uint8Array | null = null;
  if (item?.b64_json) bytes = b64ToBytes(item.b64_json);
  else if (item?.url) {
    const g = await call(item.url, {}, 60_000);
    if (g.res?.ok) bytes = new Uint8Array(await g.res.arrayBuffer());
  }
  if (!bytes || bytes.length < 100) return fail("media_provider_error", "empty image");
  const t = sniff(bytes);
  // בדיקת התוצר עצמו לפני שמירה: הספק מסנן מעט, אז השרת בודק.
  const out = await classify(env, prompt, { b64: bytesToB64(bytes), type: t.type === "application/octet-stream" ? "image/png" : t.type });
  if (!out.ok) return fail(out.code, out.category);
  const f = await saveFile(env, origin, dev, `image.${t.ext === "bin" ? "png" : t.ext}`, t.type, bytes);
  if (!f.ok) return fail("storage_not_connected");
  const outSeed = item?.seed != null ? String(item.seed) : (seed || "");
  await setJob(env, id, { status: "done", file_id: f.id, url: f.url, seed: outSeed || null });
  return { ok: true, asset_id: f.id, url: f.url, seed: outSeed || undefined, type: t.type };
}

// שלב 1 של וידאו (מתוך הסוכן): בדיקות + שורה שממתינה לאישור. לא נשלח כלום לספק.
export async function prepareVideo(env: Env, origin: string, dev: string, prompt: string, source = "",
  attached?: { b64: string; type: string }): Promise<{ ok: true; job_id: string } | { ok: false; code: string; category?: string }> {
  const cfg = mediaConfig(env);
  if (cfg.code !== "ok") return { ok: false, code: cfg.code };
  if (!cfg.video) return { ok: false, code: "media_video_unsupported" };
  if (!env.MAMI_DB) return { ok: false, code: "db_not_connected" };
  const src = await loadSource(env, dev, source, attached);
  if (src && "error" in src) return { ok: false, code: src.error };
  const v = await checkRequest(env, prompt, src ? { b64: bytesToB64(src.bytes), type: src.type } : undefined);
  if (!v.ok) return { ok: false, code: v.code, category: v.category };
  let srcId = src?.id || "";
  if (src && src.id === "attached") {   // התמונה שצורפה נשמרת כדי שלספק תהיה כתובת ציבורית שלה
    const f = await saveFile(env, origin, dev, "source." + sniff(src.bytes).ext, src.type, src.bytes);
    if (!f.ok) return { ok: false, code: "storage_not_connected" };
    srcId = f.id;
  }
  // בדיקת יתרה מוקדמת (לא מחייבת): לא מציעים אישור אם כבר אין מכסה.
  const u = await mediaUsage(env, dev);
  if (u.videos_left === 0) return { ok: false, code: "quota_exceeded" };
  const id = newId();
  await env.MAMI_DB.prepare("INSERT INTO media_jobs (id, device, kind, status, prompt, source, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)")
    .bind(id, dev, "video", "awaiting_approval", prompt.slice(0, 2000), srcId, Date.now(), Date.now()).run();
  return { ok: true, job_id: id };
}

// שלב 2: אחרי "אישור" בכרטיס. שמירת מכסה אטומית, ואז שליחה לספק.
export async function startVideo(env: Env, origin: string, dev: string, id: string): Promise<{ ok: boolean; code?: string; detail?: string; status?: string }> {
  if (!env.MAMI_DB) return { ok: false, code: "db_not_connected" };
  const cfg = mediaConfig(env);
  if (cfg.code !== "ok") return { ok: false, code: cfg.code };
  if (!cfg.video) return { ok: false, code: "media_video_unsupported" };
  const job = await env.MAMI_DB.prepare("SELECT * FROM media_jobs WHERE id=? AND device=? AND kind='video'").bind(id, dev).first<any>();
  if (!job) return { ok: false, code: "job_not_found" };
  if (job.status !== "awaiting_approval") return { ok: false, code: "job_already_started", status: job.status };
  if (Date.now() - job.created_at > APPROVAL_TTL) { await setJob(env, id, { status: "expired" }); return { ok: false, code: "approval_expired" }; }
  // מעבר אטומי awaiting_approval -> running רק אם יש יתרה ואין יותר מדי במקביל
  const L = limits(env), d0 = dayStart(), now = Date.now();
  const r = await env.MAMI_DB.prepare(
    `UPDATE media_jobs SET status='running', created_at=?1, updated_at=?1 WHERE id=?2 AND status='awaiting_approval'
       AND (SELECT COUNT(*) FROM media_jobs WHERE device=?3 AND kind='video' AND created_at>=?4 AND status IN ('running','done')) < ?5
       AND (SELECT COUNT(*) FROM media_jobs WHERE kind='video' AND created_at>=?4 AND status IN ('running','done')) < ?6
       AND (SELECT COUNT(*) FROM media_jobs WHERE device=?3 AND status='running' AND created_at>=?7) < ?8`
  ).bind(now, id, dev, d0, L.videos, L.globalVideos, now - 2 * 3600_000, L.concurrent).run();
  if (!r.meta.changes) {
    const busy = await env.MAMI_DB.prepare("SELECT COUNT(*) n FROM media_jobs WHERE device=? AND status='running' AND created_at>=?")
      .bind(dev, now - 2 * 3600_000).first<{ n: number }>();
    return { ok: false, code: (busy?.n ?? 0) >= L.concurrent ? "media_busy" : "quota_exceeded" };
  }
  const body: any = { model: env.MEDIA_VIDEO_MODEL, prompt: job.prompt };
  if (job.source) body.image_url = `${origin}/f/${job.source}/source`;
  const { res, code } = await call(base(env) + (env.MEDIA_VIDEO_PATH || "/videos/generations"),
    { method: "POST", headers: { ...auth(env), "Content-Type": "application/json" }, body: JSON.stringify(body) }, 60_000);
  if (!res) { await setJob(env, id, { status: "failed", error: code! }); return { ok: false, code }; }
  if (!res.ok) { const e = await providerError(res); await setJob(env, id, { status: "failed", error: e.code }); return { ok: false, code: e.code, detail: e.detail }; }
  const d: any = await res.json().catch(() => ({}));
  const pid = String(d.request_id || d.id || d.job_id || d.data?.id || "");
  if (!pid) { await setJob(env, id, { status: "failed", error: "media_provider_error" }); return { ok: false, code: "media_provider_error", detail: "no job id" }; }
  await setJob(env, id, { provider_id: pid });
  return { ok: true, status: "running" };
}

const DONE = /^(done|completed|complete|succeeded|success|finished|ready)$/i;
const FAILED = /^(failed|error|expired|cancel(l)?ed|rejected|blocked)$/i;

// מצב עבודה. כשהספק סיים - מורידים את הסרטון לאחסון שלנו (עד 24MB) ומחזירים קישור.
export async function jobStatus(env: Env, origin: string, dev: string, id: string): Promise<any> {
  if (!env.MAMI_DB) return { ok: false, code: "db_not_connected" };
  const job = await env.MAMI_DB.prepare("SELECT * FROM media_jobs WHERE id=? AND device=?").bind(id, dev).first<any>();
  if (!job) return { ok: false, code: "job_not_found" };
  if (job.status === "done") return { ok: true, status: "done", url: job.url, asset_id: job.file_id || null };
  if (job.status !== "running") return { ok: true, status: job.status, code: job.error || null };
  if (!job.provider_id) return { ok: true, status: "running" };
  if (Date.now() - job.created_at > 2 * 3600_000) { await setJob(env, id, { status: "failed", error: "media_timeout" }); return { ok: true, status: "failed", code: "media_timeout" }; }
  const path = (env.MEDIA_VIDEO_POLL_PATH || "/videos/{id}").replace("{id}", encodeURIComponent(job.provider_id));
  const { res, code } = await call(base(env) + path, { headers: auth(env) }, 30_000);
  if (!res) return { ok: true, status: "running", code };            // ניתוק זמני: ממשיכים לחכות
  if (!res.ok) {
    const e = await providerError(res);
    if (e.code === "media_rate_limited" || res.status >= 500) return { ok: true, status: "running", code: e.code };
    await setJob(env, id, { status: "failed", error: e.code }); return { ok: true, status: "failed", code: e.code };
  }
  const d: any = await res.json().catch(() => ({}));
  const st = String(d.status || d.state || d.data?.status || "");
  const vurl = d.video?.url || d.url || d.output?.[0] || d.data?.url || d.data?.[0]?.url || d.result?.url || "";
  if (FAILED.test(st)) {
    const c = /reject|block|moderat|safety/i.test(JSON.stringify(d)) ? "media_rejected" : "media_provider_error";
    await setJob(env, id, { status: "failed", error: c }); return { ok: true, status: "failed", code: c };
  }
  if (!(DONE.test(st) || (!st && vurl)) || !vurl) return { ok: true, status: "running", progress: d.progress ?? null };
  // הורדה לאחסון שלנו, כדי שהקישור לא יפוג אצל הספק
  let url = vurl, asset: string | null = null;
  const g = await call(vurl, {}, 120_000);
  if (g.res?.ok) {
    const buf = new Uint8Array(await g.res.arrayBuffer());
    if (buf.length > 0 && buf.length <= KV_MAX) {
      const f = await saveFile(env, origin, dev, "video.mp4", "video/mp4", buf);
      if (f.ok) { url = f.url; asset = f.id; }
    }
  }
  await setJob(env, id, { status: "done", url, file_id: asset });
  return { ok: true, status: "done", url, asset_id: asset };
}
