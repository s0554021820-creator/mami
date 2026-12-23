// בדיקות שרת מלאות מול מסד SQLite בזיכרון (אותן מיגרציות כמו בייצור), בלי רשת.
import test from "node:test";
import assert from "node:assert/strict";
import { DatabaseSync } from "node:sqlite";
import { readFileSync, readdirSync } from "node:fs";
import worker from "../src/index";
import { extractPrice } from "../src/price";

const dev = "11111111-2222-3333-4444-555555555555";
let claudeCalls: any[] = [];
let claudeReply: (b: any, h: any) => Response = () => new Response("{}");
let page = "", code = 200, tg: string[] = [], tgOk = true, aiCalls = 0;
(globalThis as any).fetch = async (u: any, init: any) => {
  const s = String(u);
  if (s.includes("api.telegram.org")) { tg.push(JSON.parse(init.body).text); return new Response("{}", { status: tgOk ? 200 : 403 }); }
  if (s.includes("api.anthropic.com")) { claudeCalls.push(JSON.parse(init.body)); return claudeReply(JSON.parse(init.body), init.headers); }
  if (s.includes("groq")) { aiCalls++; return new Response(JSON.stringify({ choices: [{ message: { content: "hi" } }] })); }
  return new Response(page, { status: code });
};

function setup(linked = true, extra: any = {}) {
  const db = new DatabaseSync(":memory:");
  for (const f of readdirSync("migrations").sort()) db.exec(readFileSync("migrations/" + f, "utf8"));
  const D1 = { prepare(q: string) { let a: any[] = []; const o: any = {
    bind(...x: any[]) { a = x; return o; }, async all() { return { results: db.prepare(q).all(...a) }; },
    async first() { return db.prepare(q).get(...a) ?? null; },
    async run() { return { meta: { changes: Number(db.prepare(q).run(...a).changes) } }; } }; return o; },
    async batch(st: any[]) { return Promise.all(st.map((x) => x.all())); } };
  const kv = new Map<string, any>(linked ? [["tgdev:" + dev, "9"]] : []);
  const kvMeta = new Map<string, any>();
  const env: any = { MAMI_DB: D1, APP_TOKEN: "t", ALLOW_ORIGIN: "*", TELEGRAM_BOT_TOKEN: "x", GROQ_API_KEY: "g", ...extra,
    MAMI_KV: {
      async get(k: string, t?: string) { const v = kv.get(k); return v === undefined ? null : (t === "arrayBuffer" ? (v as any).buffer ?? v : v); },
      async getWithMetadata(k: string, t?: string) { const v = kv.get(k); return { value: v === undefined ? null : (t === "arrayBuffer" ? (v as any) : v), metadata: kvMeta.get(k) ?? null }; },
      async put(k: string, v: any, o?: any) { kv.set(k, v); if (o?.metadata) kvMeta.set(k, o.metadata); },
      async delete(k: string) { kv.delete(k); },
      async list(o: any) { return { keys: [...kv.keys()].filter((k) => k.startsWith(o?.prefix || "")).map((name) => ({ name })) }; } } };
  tg = []; tgOk = true; code = 200; aiCalls = 0;
  const raw = (p: string, init?: RequestInit) => worker.fetch(new Request("https://s" + p, init), env, { waitUntil() {} } as any);
  const call = async (p: string, body?: any, token = "t") => {
    const r = await worker.fetch(new Request("https://s" + p, { method: body ? "POST" : "GET",
      headers: { "X-App-Token": token, "X-Device-Id": dev, "Content-Type": "application/json" }, body: body && JSON.stringify(body) }),
      env, { waitUntil() {} } as any);
    return { status: r.status, ...(await r.json() as any) };
  };
  const cron = () => worker.scheduled({} as any, env, {} as any);
  const watch = async () => (await call("/watch/list")).watches[0];
  return { env, call, cron, watch, kv, raw };
}

for (const risk of ["financial", "external_write"]) {
  test(`${risk}: approval asks once, then waits for the user to finish`, async () => {
    const s = setup();
    const { goal } = await s.call("/goal/add", { title: "x", steps: [{ op: "order.place", risk, args: { text: "y" } }, { op: "notify", risk: "local", args: { text: "done" } }] });
    assert.equal(goal.status, "needs_approval");
    const a = await s.call("/goal/approve", { id: goal.id });
    assert.equal(a.goal.status, "handoff");
    await s.cron(); await s.cron();
    assert.equal(tg.length, 1, "one approval message only");
    const log = (await s.call("/audit/list")).entries.filter((e: any) => e.op === "order.place");
    assert.ok(!log.some((e: any) => e.status === "success"), "not logged as done");
    assert.equal((await s.call("/goal/done", { id: goal.id })).ok, true);
    assert.equal((await s.call("/goal/list")).goals[0].status, "completed");
  });
}

test("cancelled task cannot be approved or finished", async () => {
  const s = setup();
  const { goal } = await s.call("/goal/add", { title: "x", steps: [{ op: "email", risk: "external_write" }] });
  await s.call("/goal/cancel", { id: goal.id });
  assert.equal((await s.call("/goal/approve", { id: goal.id })).ok, false);
  assert.equal((await s.call("/goal/done", { id: goal.id })).ok, false);
});

test("each financial step needs its own approval", async () => {
  const s = setup();
  const st = { op: "pay", risk: "financial", args: {} };
  const { goal } = await s.call("/goal/add", { title: "x", steps: [st, st] });
  await s.call("/goal/approve", { id: goal.id });
  await s.call("/goal/done", { id: goal.id });
  assert.equal((await s.call("/goal/list")).goals[0].status, "needs_approval");
});

const P = (html: string, kw = "") => extractPrice(html, html.replace(/<[^>]+>/g, " ").replace(/\s+/g, " "), kw);
test("price extraction", () => {
  assert.equal(P("<p>4 colors, 2 years warranty</p><b>3,499 ₪</b>"), 3499);
  assert.equal(P("<h1>TV 55 inch</h1><b>3,499 ש\"ח</b>", "TV"), 3499);
  assert.equal(P("<b>12500 ₪</b>"), 12500);
  assert.equal(P("<b>₪12,500.90</b>"), 12500.9);
  assert.equal(P("<b>€1.299,00</b>"), 1299);
  assert.equal(P("<p>משלוח: ₪29</p><b>₪499</b>"), 499);
  assert.equal(P("<p>12 תשלומים 100 ימים 55 inch</p>"), null);
  assert.equal(P('<script type="application/ld+json">{"offers":{"price":"899.00"}}</script><b>₪1</b>'), 899);
});

test("price watch fires only at the target", async () => {
  const s = setup(); page = "<h1>טלוויזיה 55 אינץ'</h1><p>2 שנות אחריות מלאה</p><del>3,999 ₪</del><b>3,499 ₪</b>";
  await s.call("/watch/add", { url: "https://a.b/c", kind: "price", threshold: 3000 });
  await s.cron(); assert.equal((await s.watch()).status, "active"); assert.equal((await s.watch()).last_value, "3499");
  page = page.replace("3,499", "2,890"); await s.cron();
  assert.equal((await s.watch()).status, "hit"); assert.equal(tg.length, 1);
});

test("back in stock needs the text to have been there, and ignores block pages", async () => {
  const s = setup();
  await s.call("/watch/add", { url: "https://a.b/c", kind: "gone", keyword: "אזל המלאי" });
  page = "<p>Checking your browser before accessing the site</p>"; await s.cron(); assert.equal((await s.watch()).status, "active");
  page = "<p>דף מוצר רגיל לגמרי בלי שום הודעה מיוחדת</p>"; await s.cron(); assert.equal((await s.watch()).last_value, "never_seen");
  page = "<p>המוצר הזה: אזל המלאי כרגע, נסו שוב</p>"; await s.cron(); assert.equal((await s.watch()).last_value, "present");
  page = "<p>Checking your browser before accessing the site</p>"; await s.cron(); assert.equal((await s.watch()).status, "active");
  page = "<p>דף מוצר רגיל לגמרי, אפשר להוסיף לסל עכשיו</p>"; await s.cron(); assert.equal((await s.watch()).status, "hit");
});

test("empty keyword or target is rejected", async () => {
  const s = setup();
  assert.equal((await s.call("/watch/add", { url: "https://a.b", kind: "gone", keyword: " " })).status, 400);
  assert.equal((await s.call("/watch/add", { url: "https://a.b", kind: "price" })).status, 400);
});

test("undelivered hit is kept and resent after linking; app can acknowledge", async () => {
  const s = setup(false); page = "<p>המכירה פתוחה עכשיו לכולם באתר</p>";
  assert.equal((await s.call("/watch/add", { url: "https://a.b", kind: "text", keyword: "המכירה פתוחה" })).linked, false);
  await s.cron(); let w = await s.watch(); assert.equal(w.status, "hit"); assert.equal(w.notified, 0); assert.equal(tg.length, 0);
  s.kv.set("tgdev:" + dev, "9"); tgOk = false; await s.cron(); assert.equal((await s.watch()).notified, 0, "telegram refused");
  tgOk = true; await s.cron(); assert.equal((await s.watch()).notified, 1);
  tg = []; await s.cron(); assert.equal(tg.length, 0, "no repeats");
  assert.equal((await s.call("/watch/ack", { id: w.id })).ok, true);
});

test("reminder is closed only after delivery", async () => {
  const s = setup(false);
  await s.call("/db/reminders", { action: "add", text: "מפתחות", dueAt: Date.now() - 1000 });
  await s.cron(); assert.equal((await s.call("/db/reminders")).reminders[0].done, 0);
  s.kv.set("tgdev:" + dev, "9"); await s.cron(); assert.equal(tg.length, 1);
  assert.equal((await s.call("/db/reminders")).reminders.find((r: any) => !r.done), undefined);
});

test("total daily AI budget, token check", async () => {
  const s = setup(true, { AI_DAILY_LIMIT: "2" }); const b = { messages: [{ role: "user", content: "hi" }] };
  assert.equal((await s.call("/ai/chat", b)).ok, true); assert.equal((await s.call("/ai/chat", b)).ok, true);
  assert.equal((await s.call("/ai/chat", b)).status, 429); assert.equal(aiCalls, 2);
  assert.equal((await s.call("/goal/list", undefined, "bad")).status, 401);
});

test("load: 300 parallel requests and a busy cron stay consistent", async () => {
  const s = setup();
  page = "<p>המכירה פתוחה עכשיו לכולם באתר</p>";
  const jobs: Promise<any>[] = [];
  for (let i = 0; i < 100; i++) {
    jobs.push(s.call("/goal/add", { title: "g" + i, steps: [{ op: "notify", risk: "local", args: { text: "x" } }] }));
    jobs.push(s.call("/ai/chat", { messages: [{ role: "user", content: "hi" + i }] }));
    jobs.push(i < 20 ? s.call("/watch/add", { url: "https://a.b/" + i, kind: "text", keyword: "המכירה פתוחה" }) : s.call("/watch/list"));
  }
  const res = await Promise.all(jobs);
  assert.ok(res.every((r) => r.status < 500), "no server errors");
  assert.equal(res.filter((r) => r.status === 400).length, 0);
  await Promise.all([s.cron(), s.cron(), s.cron()]);
  const goals = (await s.call("/goal/list")).goals;
  assert.equal(goals.length, 50, "list is capped at 50");
  assert.ok(goals.every((g: any) => g.status === "completed"));
  const w = (await s.call("/watch/list")).watches;
  assert.equal(w.length, 20); assert.ok(w.every((x: any) => x.status === "hit"));
  assert.equal(new Set(tg).size >= 1, true);
  // מתקפת קלט: גופים חריגים לא מפילים את השרת
  for (const b of [null, [], "x", { title: "t", steps: "no" }, { title: "t".repeat(9999), steps: Array(50).fill({}) }, { url: "javascript:alert(1)", kind: "text", keyword: "a" }])
    for (const p of ["/goal/add", "/watch/add", "/db/lists", "/db/reminders", "/sync/save"])
      assert.ok((await s.call(p, b)).status < 500, p + " " + JSON.stringify(b).slice(0, 30));
});

test("quota is atomic under a burst from one device", async () => {
  const s = setup();
  const b = { messages: [{ role: "user", content: "hi" }] };
  const r = await Promise.all(Array.from({ length: 900 }, () => s.call("/ai/chat", b)));
  assert.equal(r.filter((x) => x.status === 429).length, 100);
  assert.equal(aiCalls, 800);
});


// ---------------- הסוכן ----------------
const msg = (content: any[], stop = "end_turn") => new Response(JSON.stringify({ content, stop_reason: stop }));
const final = (say: string) => msg([{ type: "text", text: JSON.stringify({ say, remember: [], actions: [] }) }]);
const agentBody = (q: string) => ({ system: "SYS", messages: [{ role: "assistant", content: "שלום" }, { role: "user", content: q }] });

test("agent: 3D model tool produces a real downloadable STL", async () => {
  const s = setup(true, { CLAUDE_API_KEY: "k" }); claudeCalls = [];
  claudeReply = (b) => b.messages.length === 1
    ? msg([{ type: "tool_use", id: "t1", name: "make_3d_model", input: { name: "מחזיק", shape: { type: "difference", children: [
        { type: "cube", size: [40, 20, 10] }, { type: "cylinder", radius: 4, height: 12, translate: [10, 0, 0] }] } } }], "tool_use")
    : final("יצרתי מחזיק");
  const r = await s.call("/agent/chat", agentBody("תעשי לי מחזיק להדפסה"));
  assert.equal(r.ok, true);
  assert.deepEqual(r.tools, ["make_3d_model"]);
  assert.equal(claudeCalls[0].system[0].cache_control.type, "ephemeral");
  assert.equal(claudeCalls[0].messages[0].role, "user", "history starts with user");
  const say = JSON.parse(r.text).say; assert.match(say, /40×20×10/); assert.match(say, /https:\/\/s\/f\//);
  const tr = claudeCalls[1].messages[2].content[0]; assert.equal(tr.type, "tool_result"); assert.ok(!tr.is_error);
  const url = r.cards[0].url.replace("https://s", "");
  const f = await s.raw(url); // ציבורי, בלי טוקן
  assert.equal(f.status, 200); assert.match(f.headers.get("Content-Disposition") || "", /attachment/);
  const buf = new Uint8Array(await f.arrayBuffer());
  const tri = new DataView(buf.buffer).getUint32(80, true);
  assert.ok(tri > 20); assert.equal(buf.byteLength, 84 + tri * 50);
});

test("agent: bad model is reported back to Claude as an error", async () => {
  const s = setup(true, { CLAUDE_API_KEY: "k" }); claudeCalls = [];
  claudeReply = (b) => b.messages.length === 1
    ? msg([{ type: "tool_use", id: "t1", name: "make_3d_model", input: { name: "x", shape: { type: "cube", size: [5000, 1, 1] } } }], "tool_use")
    : final("המידה גדולה מדי");
  const r = await s.call("/agent/chat", agentBody("קובייה של 5 מטר"));
  assert.equal(claudeCalls[1].messages[2].content[0].is_error, true);
  assert.equal(r.cards.length, 0);
});

test("agent: landing page with leads, sandboxed; password pages refused", async () => {
  const s = setup(true, { CLAUDE_API_KEY: "k" }); claudeCalls = [];
  const html = '<!doctype html><form method="post" action="{{LEAD_URL}}"><input name="phone"></form>';
  claudeReply = (b) => b.messages.length === 1
    ? msg([{ type: "tool_use", id: "a", name: "make_page", input: { title: "דף", html, collect_leads: true } },
           { type: "tool_use", id: "b", name: "make_page", input: { title: "התחברות", html: '<input type="password">' } }], "tool_use")
    : final("נוצר דף");
  const r = await s.call("/agent/chat", agentBody("דף נחיתה עם טופס"));
  const res = claudeCalls[1].messages[2].content;
  assert.ok(!res[0].is_error); assert.equal(res[1].is_error, true);
  const path = r.cards[0].url.replace("https://s", ""); const id = path.split("/")[2];
  const p = await s.raw(path);
  assert.match(p.headers.get("Content-Security-Policy") || "", /sandbox allow-scripts/);
  assert.ok((await p.text()).includes(`action="https://s${path}/lead"`));
  const fd = new FormData(); fd.set("phone", "050-0000000");
  assert.equal((await s.raw(path + "/lead", { method: "POST", body: fd })).status, 200);
  claudeCalls = [];
  claudeReply = (b) => b.messages.length === 1
    ? msg([{ type: "tool_use", id: "c", name: "list_leads", input: { page_id: id } }], "tool_use") : final("יש ליד אחד");
  await s.call("/agent/chat", agentBody("מי השאיר פרטים?"));
  assert.match(claudeCalls[1].messages[2].content[0].content, /050-0000000/);
});

test("agent: failures are visible, with a code and no silent fallback", async () => {
  const s = setup(true, { CLAUDE_API_KEY: "k" });
  claudeReply = () => new Response('{"error":{"type":"authentication_error"}}', { status: 401 });
  const r = await s.call("/agent/chat", agentBody("שלום"));
  assert.equal(r.status, 502); assert.equal(r.code, "claude_key_invalid"); assert.equal(aiCalls, 0, "groq not used");
  const n = setup(true, {}); assert.equal((await n.call("/agent/chat", agentBody("x"))).code, "claude_key_missing");
});

test("agent: web fetch not enabled -> continues without it and says so; video not connected", async () => {
  const s = setup(true, { CLAUDE_API_KEY: "k" }); claudeCalls = [];
  claudeReply = (b, h) => {
    if (h["anthropic-beta"]) return new Response('{"error":{"message":"web_fetch tool is not enabled"}}', { status: 400 });
    return b.messages.length === 1
      ? msg([{ type: "server_tool_use", id: "s1", name: "web_search", input: { query: "חבילות סלולר" } },
             { type: "web_search_tool_result", tool_use_id: "s1", content: [] },
             { type: "tool_use", id: "v", name: "make_video", input: { prompt: "פרסומת" } }], "tool_use")
      : final("השוואה מוכנה");
  };
  const r = await s.call("/agent/chat", agentBody("תשווי חבילות סלולר ותכיני סרטון"));
  assert.equal(r.ok, true);
  assert.ok(r.notices.some((x: string) => x.includes("web_fetch_disabled")));
  assert.ok(!claudeCalls.at(-1).tools.some((t: any) => t.name === "web_fetch"));
  const ws = claudeCalls[0].tools.find((t: any) => t.name === "web_search");
  assert.equal(ws.user_location.country, undefined, "IL is rejected by the API");
  assert.match(claudeCalls.at(-1).messages[2].content[0].content, /video_key_missing/);
  assert.match(JSON.parse(r.text).say, /סטטוס:/);
});

test("usage endpoint is real", async () => {
  const s = setup(true, { CLAUDE_API_KEY: "k" });
  claudeReply = () => final("hi");
  await s.call("/agent/chat", agentBody("hi"));
  const u = await s.call("/usage");
  assert.equal(u.ai_used_today, 1); assert.equal(u.database, true); assert.equal(u.video, false);
  assert.deepEqual(u.codes, { database: "ok", claude: "ok", video: "video_key_missing", storage: "ok" });
});

test("usage says db_not_connected when there is no database", async () => {
  const s = setup(true, { CLAUDE_API_KEY: "k", MAMI_DB: undefined });
  const u = await s.call("/usage");
  assert.equal(u.ai_used_today, null); assert.equal(u.codes.database, "db_not_connected");
});

test("feedback does not crash the server (no mail configured -> clear failure)", async () => {
  const s = setup(true);
  const r = await s.call("/feedback", { kind: "bug", text: "נפל לי" });
  assert.ok([200, 502].includes(r.status), "status " + r.status);
  assert.equal(typeof r.say, "string");
  const e = await s.call("/feedback", { kind: "bug", text: "" });
  assert.equal(e.status, 400);
});

test("privacy and terms are public links", async () => {
  const s = setup(true);
  const r = await s.raw("/privacy");
  assert.equal(r.status, 302); assert.match(r.headers.get("location") || "", /PRIVACY_POLICY\.md$/);
  assert.equal((await s.raw("/terms")).status, 302);
});

test("delete all my data on the server", async () => {
  const s = setup(true);
  await s.call("/sync/save", { name: "facts", value: "[\"x\"]" });
  await s.call("/watch/add", { kind: "price", url: "https://shop.test/a", target: 10 }).catch(() => {});
  const r = await s.call("/data/delete", {});
  assert.equal(r.ok, true); assert.deepEqual(r.codes, { db: "ok", storage: "ok" });
  assert.equal((await s.call("/sync/load?name=facts")).value, null);
  assert.equal(s.kv.has("tgdev:" + dev), false, "telegram link removed");
  assert.equal((await s.call("/watch/list")).watches.length, 0);
});

test("agent: prose after web search is returned as JSON, with sources", async () => {
  const s = setup(true, { CLAUDE_API_KEY: "k" });
  claudeReply = () => msg([{ type: "text", text: "גובה המגדל 330 מטר.", citations: [{ type: "web_search_result_location", url: "https://ex.test/a", title: "Ex" }] }], "end_turn");
  const r = await s.call("/agent/chat", agentBody("כמה גבוה?"));
  const o = JSON.parse(r.text);
  assert.match(o.say, /330/); assert.match(o.say, /מקורות:\nEx https:\/\/ex\.test\/a/); assert.deepEqual(o.actions, []);
});
