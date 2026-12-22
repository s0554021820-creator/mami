import { Env } from "./env";
import { hasDb } from "./db";
import { notifyDevice } from "./telegram";
import { logAudit, RiskLevel } from "./audit";
import { fetchText, addWatch } from "./watch";
import { browserRead } from "./browser";

// ============================================================================
// TaskEngine + GoalsQueue (שכבה 1 ב-docs/ARCHITECTURE_MUSE.md).
// מנהל משימות רב-שלביות: מריץ צעד-אחר-צעד, עוצר ל-needs_approval לפני פעולה
// כספית/חיצונית, עושה retry עם cooldown, ומתעד הכל ב-AuditTrail. רץ מה-cron.
//
// מה המנוע מריץ בפועל כרגע (צד שרת, בלי תשתית חדשה): web.read, watch.register,
// notify. פעולות כתיבה חיצונית/כספיות נעצרות לאישור, ואחרי אישור מסומנות
// כ-handoff (הביצוע החיצוני עצמו יגיע עם RemoteBrowserWorker / באפליקציה).
// ============================================================================

export type GoalStatus =
  | "queued" | "running" | "needs_approval" | "waiting"
  | "completed" | "failed" | "cancelled"
  | "handoff"; // אושר, אבל את הפעולה עצמה המשתמש משלים בעצמו

export interface TaskStep {
  id: string;
  connector: "official_api" | "remote_browser" | "local_safe";
  op: string;
  args: Record<string, string>;
  risk: RiskLevel;
  status: GoalStatus;
  result: string;
  attempts: number;
  lastError: string;
  nextEarliestAt: number;
  approved?: boolean;
}

export interface Goal {
  id: string;
  device: string;
  title: string;
  source: string;
  status: GoalStatus;
  cursor: number;
  steps: TaskStep[];
  approval: string;
  maxAttempts: number;
  cooldownMs: number;
  createdAt: number;
  updatedAt: number;
}

const MAX_GOALS_PER_RUN = 10;
const MAX_STEPS_PER_TICK = 6;      // תקרת בטיחות למניעת לולאה אינסופית בטיק בודד
const DEFAULT_MAX_ATTEMPTS = 3;
const DEFAULT_COOLDOWN_MS = 5 * 60_000;

function rid(): string {
  return "g_" + Math.random().toString(36).slice(2, 10) + Date.now().toString(36).slice(-4);
}

// -------- PolicyGate (מראה צד-שרת של PolicyGate.kt) --------
type Decision = "allow" | "ask_user" | "deny";

function isForbidden(op: string): boolean {
  const o = op.toLowerCase();
  return (o.includes("ticket") && (o.includes("autobuy") || o.includes("bot"))) ||
    o.includes("captcha") || o.includes("credential") || o.includes("password.read") ||
    o.includes("accessibility");
}

function policyEvaluate(step: TaskStep): Decision {
  if (isForbidden(step.op)) return "deny";
  // כספי תמיד שואל, בכל צעד מחדש. אישור מפורש של הצעד הזה (approveGoal) הוא התשובה.
  if (step.risk === "financial") return step.approved ? "allow" : "ask_user";
  if (step.risk === "external_write") return step.approved ? "allow" : "ask_user";
  if (step.risk === "public_read") return "allow";
  if (step.risk === "local") return "allow";
  return "ask_user";
}

// -------- CRUD --------
function rowToGoal(r: any): Goal {
  return {
    id: r.id, device: r.device, title: r.title, source: r.source,
    status: r.status, cursor: r.cursor,
    steps: JSON.parse(r.steps_json || "[]"),
    approval: r.approval || "",
    maxAttempts: DEFAULT_MAX_ATTEMPTS, cooldownMs: DEFAULT_COOLDOWN_MS,
    createdAt: r.created_at, updatedAt: r.updated_at,
  };
}

export async function goalsForDevice(env: Env, device: string): Promise<Goal[]> {
  if (!hasDb(env)) return [];
  const r = await env.MAMI_DB!.prepare(
    "SELECT * FROM goals WHERE device=? ORDER BY created_at DESC LIMIT 50"
  ).bind(device).all();
  return ((r.results as any[]) || []).map(rowToGoal);
}

export async function getGoal(env: Env, device: string, id: string): Promise<Goal | null> {
  if (!hasDb(env)) return null;
  const r = await env.MAMI_DB!.prepare("SELECT * FROM goals WHERE id=? AND device=?").bind(id, device).first();
  return r ? rowToGoal(r) : null;
}

async function saveGoal(env: Env, g: Goal): Promise<void> {
  g.updatedAt = Date.now();
  await env.MAMI_DB!.prepare(
    "UPDATE goals SET title=?, source=?, status=?, cursor=?, steps_json=?, approval=?, updated_at=? WHERE id=? AND device=?"
  ).bind(g.title, g.source, g.status, g.cursor, JSON.stringify(g.steps), g.approval, g.updatedAt, g.id, g.device).run();
}

export async function addGoal(
  env: Env, device: string, title: string, source: string, rawSteps: any[]
): Promise<Goal | null> {
  if (!hasDb(env)) return null;
  if (!title || !Array.isArray(rawSteps) || rawSteps.length === 0 || rawSteps.length > 20) return null;
  const now = Date.now();
  const steps: TaskStep[] = rawSteps.map((s, i) => ({
    id: "s" + i,
    connector: (s.connector === "official_api" || s.connector === "remote_browser") ? s.connector : "local_safe",
    op: String(s.op || "").slice(0, 60),
    args: (s.args && typeof s.args === "object") ? s.args : {},
    risk: (["local", "public_read", "external_write", "financial"].includes(s.risk) ? s.risk : "local") as RiskLevel,
    status: "queued",
    result: "", attempts: 0, lastError: "", nextEarliestAt: 0,
  }));
  const g: Goal = {
    id: rid(), device, title: title.slice(0, 160), source: source || "chat",
    status: "queued", cursor: 0, steps, approval: "",
    maxAttempts: DEFAULT_MAX_ATTEMPTS, cooldownMs: DEFAULT_COOLDOWN_MS,
    createdAt: now, updatedAt: now,
  };
  await env.MAMI_DB!.prepare(
    "INSERT INTO goals (id, device, title, source, status, cursor, steps_json, approval, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)"
  ).bind(g.id, g.device, g.title, g.source, g.status, g.cursor, JSON.stringify(g.steps), g.approval, g.createdAt, g.updatedAt).run();
  return g;
}

export async function cancelGoal(env: Env, device: string, id: string): Promise<boolean> {
  const g = await getGoal(env, device, id);
  if (!g) return false;
  g.status = "cancelled";
  await saveGoal(env, g);
  await logAudit(env, device, { goal_id: id, connector: "engine", op: "goal.cancel", risk: "local", status: "success", detail: g.title.slice(0, 80) });
  return true;
}

// המשתמש אישר: מסמנים את הצעד הנוכחי כמאושר ומחזירים את המשימה לריצה.
export async function approveGoal(env: Env, device: string, id: string): Promise<boolean> {
  const g = await getGoal(env, device, id);
  if (!g || g.status !== "needs_approval") return false;
  if (g.cursor < g.steps.length) g.steps[g.cursor].approved = true;
  g.status = "running";
  g.approval = "";
  await saveGoal(env, g);
  await tickGoal(env, g);
  return true;
}

// המשתמש השלים בעצמו את הפעולה החיצונית: סוגרים את הצעד וממשיכים לבאים אחריו.
export async function finishHandoff(env: Env, device: string, id: string): Promise<boolean> {
  const g = await getGoal(env, device, id);
  if (!g || g.status !== "handoff") return false;
  const step = g.steps[g.cursor];
  if (step) {
    step.status = "completed"; step.result = "הושלם על ידי המשתמש";
    await logAudit(env, device, { goal_id: id, connector: step.connector, op: step.op, risk: step.risk, decision: "allow", status: "success", detail: step.result });
  }
  g.cursor++;
  g.status = "running";
  g.approval = "";
  await tickGoal(env, g);
  return true;
}

// -------- מריץ צעד בודד (connector dispatch). מחזיר {ok, output}. --------
async function runStep(env: Env, g: Goal, step: TaskStep): Promise<{ ok: boolean; output: string; handoff?: boolean }> {
  switch (step.op) {
    case "web.read": {
      const url = step.args.url || "";
      if (!/^https?:\/\//i.test(url)) return { ok: false, output: "כתובת לא תקינה" };
      const txt = await fetchText(url);
      if (txt === null) return { ok: false, output: "לא הצלחתי לקרוא את הדף" };
      const kw = (step.args.keyword || "").toLowerCase();
      let excerpt = txt.slice(0, 500);
      if (kw) { const i = txt.toLowerCase().indexOf(kw); if (i >= 0) excerpt = txt.slice(Math.max(0, i - 120), i + 200); }
      return { ok: true, output: excerpt };
    }
    case "browser.read":
    case "browser.open": {
      // דף דינמי: קוראים דרך הדפדפן המרוחק. אם הדף דורש אדם (login/תשלום) או
      // שהדפדפן לא מופעל - מחזירים הודעת handoff ברורה (לא נכשל בשקט).
      const r = await browserRead(env, step.args.url || "", step.args.keyword || "");
      if (r.ok) return { ok: true, output: r.output };
      return { ok: false, output: r.output + (r.handoff ? " — המשך כאן בעצמך: " + r.handoff : "") };
    }
    case "watch.register": {
      const w = await addWatch(env, g.device, {
        url: step.args.url, kind: step.args.kind, keyword: step.args.keyword,
        op: step.args.op, threshold: Number(step.args.threshold) || 0, note: step.args.note || g.title,
      });
      return w ? { ok: true, output: "watch " + w.id } : { ok: false, output: "לא הצלחתי לפתוח מעקב" };
    }
    case "notify": {
      const msg = step.args.text || g.title;
      await notifyDevice(env, g.device, "מאמי: " + msg);
      return { ok: true, output: "נשלחה התראה" };
    }
    default:
      // פעולות כתיבה חיצונית/כספיות שאושרו: אין עדיין ביצוע חיצוני בשרת -
      // מסומנות כ-handoff (הביצוע עצמו באפליקציה/דפדפן מרוחק, בשלב הבא).
      if (step.risk === "external_write" || step.risk === "financial") {
        return { ok: true, handoff: true, output: "אושר. את הפעולה עצמה צריך להשלים ידנית" };
      }
      return { ok: false, output: "פעולה לא נתמכת בשרת: " + step.op };
  }
}

// -------- מכונת המצבים: מריץ את המשימה עד ALLOW→הצלחה / ASK_USER / שגיאה. --------
export async function tickGoal(env: Env, g: Goal): Promise<void> {
  if (["completed", "failed", "cancelled", "handoff"].includes(g.status)) return;
  const now = Date.now();
  let budget = MAX_STEPS_PER_TICK;

  while (g.cursor < g.steps.length && budget-- > 0) {
    const step = g.steps[g.cursor];
    const decision = policyEvaluate(step);

    if (decision === "deny") {
      step.status = "failed"; step.lastError = "policy: deny";
      g.status = "failed";
      await logAudit(env, g.device, { goal_id: g.id, connector: step.connector, op: step.op, risk: step.risk, decision: "deny", status: "denied", detail: g.title.slice(0, 80) });
      break;
    }
    if (decision === "ask_user") {
      step.status = "needs_approval";
      g.status = "needs_approval";
      g.approval = approvalPromptFor(g, step);
      await logAudit(env, g.device, { goal_id: g.id, connector: step.connector, op: step.op, risk: step.risk, decision: "ask_user", status: "awaiting_approval", detail: g.approval.slice(0, 120) });
      await notifyDevice(env, g.device, "מאמי: " + g.title + "\n" + g.approval + "\n\nפתחי את מאמי כדי לאשר.");
      break;
    }

    // decision === allow
    if (step.nextEarliestAt > now) { g.status = "waiting"; break; } // cooldown עדיין פעיל
    step.status = "running";
    const res = await runStep(env, g, step);
    if (res.handoff) {
      // לא מסמנים הצלחה על משהו שלא קרה: עוצרים עד שהמשתמש מאשר שהשלים.
      step.status = "handoff"; step.result = res.output;
      g.status = "handoff";
      g.approval = res.output + ": " + (step.args.text || step.args.url || step.op);
      await logAudit(env, g.device, { goal_id: g.id, connector: step.connector, op: step.op, risk: step.risk, decision: "allow", status: "handoff", detail: res.output });
      break;
    }
    if (res.ok) {
      step.status = "completed"; step.result = res.output;
      await logAudit(env, g.device, { goal_id: g.id, connector: step.connector, op: step.op, risk: step.risk, decision: "allow", status: "success", detail: res.output.slice(0, 120) });
      g.cursor++;
    } else {
      step.attempts++;
      step.lastError = res.output;
      if (step.attempts >= g.maxAttempts) {
        step.status = "failed"; g.status = "failed";
        await logAudit(env, g.device, { goal_id: g.id, connector: step.connector, op: step.op, risk: step.risk, decision: "allow", status: "failed", detail: res.output.slice(0, 120) });
        break;
      } else {
        step.status = "waiting"; step.nextEarliestAt = now + g.cooldownMs; g.status = "waiting";
        await logAudit(env, g.device, { goal_id: g.id, connector: step.connector, op: step.op, risk: step.risk, decision: "allow", status: "failed", detail: "retry " + step.attempts + ": " + res.output.slice(0, 80) });
        break;
      }
    }
  }

  if (g.cursor >= g.steps.length && !["failed", "cancelled", "needs_approval", "handoff"].includes(g.status)) {
    g.status = "completed";
    await logAudit(env, g.device, { goal_id: g.id, connector: "engine", op: "goal.complete", risk: "local", status: "success", detail: g.title.slice(0, 80) });
  }
  await saveGoal(env, g);
}

function approvalPromptFor(g: Goal, step: TaskStep): string {
  const what = step.args.text || step.args.url || step.op;
  return (step.risk === "financial")
    ? "פעולה כספית ממתינה לאישורך: " + what
    : "פעולה חיצונית ממתינה לאישורך: " + what;
}

// -------- רץ מה-cron: מעבד משימות פעילות שהגיע זמנן. --------
export async function runGoals(env: Env): Promise<void> {
  if (!hasDb(env)) return;
  const now = Date.now();
  const r = await env.MAMI_DB!.prepare(
    "SELECT * FROM goals WHERE status IN ('queued','running','waiting') ORDER BY updated_at ASC LIMIT ?"
  ).bind(MAX_GOALS_PER_RUN).all();
  const goals = ((r.results as any[]) || []).map(rowToGoal);
  for (const g of goals) {
    // משימה בהמתנת-cooldown: לדלג עד שעבר הזמן של הצעד הנוכחי.
    const cur = g.steps[g.cursor];
    if (g.status === "waiting" && cur && cur.nextEarliestAt > now) continue;
    if (g.status === "waiting") g.status = "running";
    await tickGoal(env, g);
  }
}
