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

// נרמול מספר ל-E.164 ללא +: 05X... → 9725X...
function waNumber(raw: string): string {
  const d = (raw || "").replace(/\D/g, "");
  return d.startsWith("0") ? "972" + d.slice(1) : d;
}

// שליחת טקסט ל-WhatsApp של הבעלים דרך WhatsApp Cloud API (Meta).
// גדור בסודות שרת. מגבלת אמת: מחוץ לחלון 24 שעות מאז שהבעלים כתב למספר העסקי,
// Meta מתירה רק הודעות-תבנית מאושרות, לא טקסט חופשי — אז ערוץ זה אמין בעיקר
// כשהבעלים כתב לאחרונה לבוט/למספר העסקי. טלגרם/מייל אמינים יותר.
async function sendWhatsApp(env: Env, text: string): Promise<boolean> {
  const token = (env.WHATSAPP_TOKEN || "").trim();
  const phoneId = (env.WHATSAPP_PHONE_ID || "").trim();
  const to = waNumber(env.FEEDBACK_WHATSAPP || "");
  if (!token || !phoneId || !to) return false;
  try {
    const r = await fetch(`https://graph.facebook.com/v20.0/${phoneId}/messages`, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ messaging_product: "whatsapp", to, type: "text", text: { body: text.slice(0, 4000) } }),
    });
    return r.ok;
  } catch {
    return false;
  }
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
  const delivered: string[] = [];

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
      if (r.ok) delivered.push("email");
    } catch {
      // ממשיכים לערוצים הנוספים.
    }
  }

  // טקסט קצר לערוצי הודעה (WhatsApp/טלגרם). קבצים נשלחים רק במייל.
  const msgText = `דיווח חדש במאמי — ${kindHe}\n\n${text || "(ללא טקסט)"}\n\nמכשיר: ${dev}` +
    (atts.length ? `\n(${atts.length} קבצים מצורפים — זמינים במייל)` : "");

  // WhatsApp של הבעלים (אם הוגדר).
  if (await sendWhatsApp(env, msgText)) delivered.push("whatsapp");

  // גיבוי: טלגרם של הבעלים — רק אם שום ערוץ אחר לא נמסר, כדי לא לאבד את הדיווח.
  if (delivered.length === 0 && (await notifyOwner(env, msgText))) delivered.push("telegram");

  return delivered.length ? { ok: true, via: delivered.join("+") } : { ok: false, error: "not_configured" };
}
