// בדיקה חיה מול Claude האמיתי (לא Mock): web_search, make_page, make_3d_model.
// רצה ב-CI עם הסוד CLAUDE_API_KEY ובמודל זול (LIVE_MODEL). לא פורסת שום דבר ולא נוגעת בשרת האמיתי:
// מריצה את לולאת הסוכן מקומית, עם אחסון בזיכרון, ומדפיסה שורת LIVE אחת לכל בדיקה.
import { agentChat } from "../src/agent";
import { servePublic } from "../src/files";

const key = (process.env.CLAUDE_API_KEY || "").trim();
if (!key) {
  console.log("LIVE SKIP code=claude_key_missing (אין סוד CLAUDE_API_KEY ב-GitHub)");
  process.exit(0);
}

const kv = new Map<string, any>();
const meta = new Map<string, any>();
const env: any = {
  CLAUDE_API_KEY: key,
  AGENT_MODEL: process.env.LIVE_MODEL || "claude-haiku-5-5",
  MAMI_KV: {
    async get(k: string) { return kv.has(k) ? kv.get(k) : null; },
    async getWithMetadata(k: string) { return { value: kv.has(k) ? kv.get(k) : null, metadata: meta.get(k) ?? null }; },
    async put(k: string, v: any, o?: any) { kv.set(k, v); if (o?.metadata) meta.set(k, o.metadata); },
    async delete(k: string) { kv.delete(k); },
  },
};

const SYSTEM = `את מאמי, עוזרת אישית בעברית. החזירי תמיד JSON אחד בלבד: {"say": "...", "remember": [], "actions": []}.
say = התשובה למשתמש, קצרה וברורה. actions = רשימה ריקה בבדיקה הזו.`;

const ORIGIN = "https://mami.test";
let failed = 0;

async function run(name: string, prompt: string, check: (r: any) => Promise<string | null>) {
  const t0 = Date.now();
  let r: any;
  try {
    r = await agentChat(env, { system: SYSTEM, messages: [{ role: "user", content: prompt }], max_tokens: 6000 }, "live-test", ORIGIN);
  } catch (e: any) {
    r = { ok: false, code: "exception", error: String(e?.message || e) };
  }
  const ms = Date.now() - t0;
  let problem = r.ok ? await check(r).catch((e) => "check_threw: " + e) : (r.code || "failed") + ": " + (r.error || "");
  let say = "";
  try { say = JSON.parse(r.text || "{}").say || ""; } catch { say = (r.text || "").slice(0, 200); problem = problem || "reply_not_json"; }
  if (problem) failed++;
  console.log(`LIVE ${problem ? "FAIL" : "PASS"} ${name} model=${env.AGENT_MODEL} ms=${ms} tools=${(r.tools || []).join(",") || "-"} ` +
    `notices=${(r.notices || []).join("|") || "-"}${problem ? " problem=" + problem.slice(0, 300) : ""}`);
  for (const d of r.diag || []) console.log(`LIVE DIAG ${name}: ${d}`);
  console.log(`LIVE SAY ${name}: ${say.replace(/\s+/g, " ").slice(0, 400)}`);
}

async function open(url: string, init?: RequestInit): Promise<Response> {
  const u = new URL(url);
  const res = await servePublic(env, new Request(url, init), u.pathname, "1.2.3.4");
  return res || new Response("no route", { status: 404 });
}

await run("web_search", "חפשי ברשת: מה גובה מגדל אייפל במטרים לפי מקור עדכני? תשובה במשפט אחד עם המקור.", async (r) => {
  if (!r.tools.includes("web_search")) return "web_search_not_used";
  return null;
});

await run("make_page", "תבני דף נחיתה קטן לפיצריה בשם 'פיצה טסט' עם טופס השארת פרטים (שם וטלפון).", async (r) => {
  const page = (r.cards || []).find((c: any) => c.kind === "page");
  if (!page) return "no_page_card";
  const html = await open(page.url);
  if (html.status !== 200) return "page_http_" + html.status;
  const body = await html.text();
  if (!/<form/i.test(body)) return "page_without_form";
  const csp = html.headers.get("content-security-policy") || "";
  if (!csp.includes("sandbox")) return "page_not_sandboxed";
  const lead = await open(page.url + "/lead", { method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded" }, body: "name=Test&phone=0500000000" });
  if (lead.status >= 400) return "lead_http_" + lead.status;
  return null;
});

await run("make_3d_model", "תכיני לי מעמד פשוט לטלפון להדפסה בתלת-ממד, בערך 80 על 70 על 60 מ\"מ.", async (r) => {
  const file = (r.cards || []).find((c: any) => c.kind === "file");
  if (!file) return "no_file_card";
  const stl = await open(file.url);
  if (stl.status !== 200) return "file_http_" + stl.status;
  const buf = new Uint8Array(await stl.arrayBuffer());
  const tris = new DataView(buf.buffer, buf.byteOffset).getUint32(80, true);
  if (buf.length !== 84 + tris * 50 || tris < 12) return `bad_stl bytes=${buf.length} tris=${tris}`;
  console.log(`LIVE STL ${file.detail || ""} bytes=${buf.length} triangles=${tris}`);
  return null;
});

// מדיה אמיתית (רק אם הוגדר הסוד MEDIA_API_KEY ב-GitHub): תמונה אחת, דרך שכבת ההגנה והמכסה.
if (process.env.MEDIA_API_KEY && process.env.MEDIA_BASE_URL && process.env.MEDIA_IMAGE_MODEL) {
  const { DatabaseSync } = await import("node:sqlite");
  const { readFileSync, readdirSync } = await import("node:fs");
  const db = new DatabaseSync(":memory:");
  for (const f of readdirSync("migrations").sort()) db.exec(readFileSync("migrations/" + f, "utf8"));
  env.MAMI_DB = { prepare(q: string) { let a: any[] = []; const o: any = { bind(...x: any[]) { a = x; return o; },
    async all() { return { results: db.prepare(q).all(...a) }; }, async first() { return db.prepare(q).get(...a) ?? null; },
    async run() { return { meta: { changes: Number(db.prepare(q).run(...a).changes) } }; } }; return o; } };
  for (const k of ["MEDIA_API_KEY", "MEDIA_BASE_URL", "MEDIA_IMAGE_MODEL", "MEDIA_RESPONSE_FORMAT"]) if (process.env[k]) env[k] = process.env[k];
  const { generateImage } = await import("../src/media");
  const t0 = Date.now();
  const r: any = await generateImage(env, ORIGIN, "live-test", "a watercolor painting of a lighthouse at sunrise");
  const problem = r.ok ? null : r.code + (r.detail ? " " + r.detail : "");
  if (problem) failed++;
  console.log(`LIVE ${problem ? "FAIL" : "PASS"} generate_image ms=${Date.now() - t0}${problem ? " problem=" + problem : " asset=" + r.asset_id + " type=" + r.type}`);
} else console.log("LIVE SKIP generate_image code=media_key_missing (אין MEDIA_API_KEY / MEDIA_BASE_URL / MEDIA_IMAGE_MODEL ב-GitHub)");

console.log(`LIVE SUMMARY failed=${failed}`);
process.exit(failed ? 1 : 0);
