import { Env } from "./env";
import { notifyOwner } from "./telegram";

// ============================================================================
// דיווחים ומשוב מהמשתמשים → מגיעים לבעל האפליקציה בלבד.
// עקרון סודיות: כתובת המייל של הבעלים נשמרת כ-SECRET בשרת (FEEDBACK_EMAIL),
// לעולם לא בקוד הלקוח ולא ב-APK. המשתמש לא רואה מייל, לא שם, ולא שזה בכלל מייל.
// שליחה דרך Resend (https://api.resend.com). אם לא מוגדר — נפילה לטלגרם של הבעלים,
// ואם גם זה לא — החזרת שגיאה ברורה (בלי לאבד בשקט).
// ============================================================================

export type FeedbackKind = "bug" | "idea" | "comment";

export interface FeedbackAttachment {
  name: string;
  mime: string;
  b64: string; // base64 ללא תחילית data:
}

export interface FeedbackInput {
  kind: FeedbackKind;
  text: string;
  attachments?: FeedbackAttachment[];
  appVersion?: string;
}

const KIND_HE: Record<FeedbackKind, string> = {
  bug: "באג",
  idea: "הצעה",
  comment: "תגובה",
};

function escapeHtml(s: string): string {
  return s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
}

// שולח את הדיווח לבעלים. מחזיר { ok, via } או { ok:false, error }.
export async function sendFeedback(
  env: Env,
  dev: string,
  input: FeedbackInput
): Promise<{ ok: boolean; via?: string; error?: string }> {
  const kind = (["bug", "idea", "comment"] as FeedbackKind[]).includes(input.kind) ? input.kind : "comment";
  const kindHe = KIND_HE[kind];
  const text = (input.text || "").slice(0, 8000);
  const atts = (input.attachments || []).slice(0, 8);
  const when = new Date().toISOString();
  const subject = `מאמי · ${kindHe}`;

  const email = (env.FEEDBACK_EMAIL || "").trim();
  const resendKey = (env.RESEND_API_KEY || "").trim();

  if (email && resendKey) {
    const html =
      `<div dir="rtl" style="font-family:sans-serif">` +
      `<h3>דיווח חדש במאמי — ${kindHe}</h3>` +
      `<p style="white-space:pre-wrap">${escapeHtml(text) || "(ללא טקסט)"}</p>` +
      `<hr><small>מכשיר: ${escapeHtml(dev)} · גרסה: ${escapeHtml(input.appVersion || "?")} · ${when}` +
      (atts.length ? ` · ${atts.length} קבצים מצורפים` : "") +
      `</small></div>`;
    const payload: any = {
      from: (env.FEEDBACK_FROM || "Mami <onboarding@resend.dev>").trim(),
      to: [email],
      subject,
      html,
    };
    if (atts.length) {
      payload.attachments = atts.map((a) => ({ filename: a.name || "attachment", content: a.b64 }));
    }
    try {
      const r = await fetch("https://api.resend.com/emails", {
        method: "POST",
        headers: { Authorization: `Bearer ${resendKey}`, "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      if (r.ok) return { ok: true, via: "email" };
      // המייל נכשל — ננסה טלגרם כגיבוי במקום לאבד את הדיווח.
    } catch {
      // ממשיכים לגיבוי.
    }
  }

  // גיבוי: טלגרם של הבעלים (אם הוגדר TELEGRAM_OWNER_CHAT).
  const tgText = `דיווח חדש במאמי — ${kindHe}\n\n${text || "(ללא טקסט)"}\n\nמכשיר: ${dev}` +
    (atts.length ? `\n(${atts.length} קבצים מצורפים — נשלחים רק במייל)` : "");
  const tgOk = await notifyOwner(env, tgText);
  if (tgOk) return { ok: true, via: "telegram" };

  return { ok: false, error: "not_configured" };
}
