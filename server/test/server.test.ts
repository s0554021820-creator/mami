// בדיקות שרת מלאות מול מסד SQLite בזיכרון (אותן מיגרציות כמו בייצור), בלי רשת.
import test from "node:test";
import assert from "node:assert/strict";
import { DatabaseSync } from "node:sqlite";
import { readFileSync, readdirSync } from "node:fs";
import worker from "../src/index";
import { extractPrice } from "../src/price";

const dev = "11111111-2222-3333-4444-555555555555";
let page = "", code = 200, tg: string[] = [], tgOk = true, aiCalls = 0;
(globalThis as any).fetch = async (u: any, init: any) => {
  const s = String(u);
  if (s.includes("api.telegram.org")) { tg.push(JSON.parse(init.body).text); return new Response("{}", { status: tgOk ? 200 : 403 }); }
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
  const kv = new Map<string, string>(linked ? [["tgdev:" + dev, "9"]] : []);
  const env: any = { MAMI_DB: D1, APP_TOKEN: "t", ALLOW_ORIGIN: "*", TELEGRAM_BOT_TOKEN: "x", GROQ_API_KEY: "g", ...extra,
    MAMI_KV: { async get(k: string) { return kv.get(k) ?? null; }, async put(k: string, v: string) { kv.set(k, v); }, async delete(k: string) { kv.delete(k); } } };
  tg = []; tgOk = true; code = 200; aiCalls = 0;
  const call = async (p: string, body?: any, token = "t") => {
    const r = await worker.fetch(new Request("https://s" + p, { method: body ? "POST" : "GET",
      headers: { "X-App-Token": token, "X-Device-Id": dev, "Content-Type": "application/json" }, body: body && JSON.stringify(body) }),
      env, { waitUntil() {} } as any);
    return { status: r.status, ...(await r.json() as any) };
  };
  const cron = () => worker.scheduled({} as any, env, {} as any);
  const watch = async () => (await call("/watch/list")).watches[0];
  return { env, call, cron, watch, kv };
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
