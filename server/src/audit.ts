import { Env } from "./env";
import { hasDb } from "./db";

// ============================================================================
// AuditTrail: שובל ביקורת מלא של כל פעולה שמאמי ביצעה או ניסתה, לשקיפות ובקרה.
// המשתמש יכול לראות "מה עשית בשבילי?" ולמחוק. כלל ברזל: אף פעם לא לכתוב סודות
// (טוקנים/סיסמאות/מספרי כרטיס) בשדה detail - רק סוג הפעולה והתוצאה.
// ראו docs/ARCHITECTURE_MUSE.md (שכבה 2).
// ============================================================================

export type RiskLevel = "local" | "public_read" | "external_write" | "financial";

export interface AuditEntry {
  id: string;
  device: string;
  goal_id: string;
  ts: number;
  connector: string;
  op: string;
  risk: RiskLevel | string;
  decision: string;
  status: string;
  ran_on: string;
  detail: string;
}

function rid(): string {
  return "a_" + Math.random().toString(36).slice(2, 10) + Date.now().toString(36).slice(-4);
}

// מנקה מחרוזת מסודות שעלולים להשתרבב בטעות (טוקנים/מפתחות ארוכים). שומר קריאוּת.
function scrub(s: string): string {
  if (!s) return "";
  return s
    .replace(/\b[A-Za-z0-9_\-]{24,}\b/g, "[hidden]")          // מחרוזות ארוכות (טוקנים/מפתחות)
    .replace(/\b\d{12,19}\b/g, "[card]")                       // רצפי ספרות כמו כרטיס אשראי
    .slice(0, 300);
}

export async function logAudit(env: Env, device: string, e: Partial<AuditEntry>): Promise<void> {
  if (!hasDb(env) || !device) return;
  try {
    await env.MAMI_DB!.prepare(
      "INSERT INTO audit_log (id, device, goal_id, ts, connector, op, risk, decision, status, ran_on, detail) VALUES (?,?,?,?,?,?,?,?,?,?,?)"
    ).bind(
      rid(), device, e.goal_id || "", e.ts || Date.now(),
      e.connector || "", e.op || "", e.risk || "", e.decision || "",
      e.status || "", e.ran_on || "cloud", scrub(e.detail || "")
    ).run();
  } catch {
    // ביקורת לא שוברת את זרימת העבודה אם הכתיבה נכשלה.
  }
}

export async function auditList(env: Env, device: string, limit = 50): Promise<AuditEntry[]> {
  if (!hasDb(env)) return [];
  const n = Math.max(1, Math.min(200, limit));
  const r = await env.MAMI_DB!.prepare(
    "SELECT * FROM audit_log WHERE device=? ORDER BY ts DESC LIMIT ?"
  ).bind(device, n).all();
  return (r.results as unknown as AuditEntry[]) || [];
}

export async function auditClear(env: Env, device: string): Promise<number> {
  if (!hasDb(env)) return 0;
  const r = await env.MAMI_DB!.prepare("DELETE FROM audit_log WHERE device=?").bind(device).run();
  return r.meta?.changes || 0;
}
