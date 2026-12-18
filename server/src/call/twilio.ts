import { Env } from "../env";

// עטיפה דקה ל-Twilio: הוצאת שיחה, עדכון/ניתוק שיחה, בוני TwiML, ואימות חתימת
// ה-webhooks. משתמש ב-Web Crypto (זמין ב-Workers) ל-HMAC-SHA1 של האימות.
// כל הסודות (SID/Token/Number) מגיעים מ-env ולא נכתבים בקוד.

export function twilioConfigured(env: Env): boolean {
  return !!(env.TWILIO_ACCOUNT_SID && env.TWILIO_AUTH_TOKEN && env.TWILIO_NUMBER);
}

function basicAuth(env: Env): string {
  return "Basic " + btoa(`${env.TWILIO_ACCOUNT_SID}:${env.TWILIO_AUTH_TOKEN}`);
}

function apiBase(env: Env): string {
  return `https://api.twilio.com/2010-04-01/Accounts/${env.TWILIO_ACCOUNT_SID}`;
}

export interface CreateCallOpts {
  to: string;
  twimlUrl: string;           // URL ש-Twilio יקרא לקבלת TwiML כשהשיחה נענית
  statusCallbackUrl?: string;
  machineDetection?: boolean; // זיהוי מענה אנושי/מכונה בתחילת השיחה (AMD)
  amdCallbackUrl?: string;
  record?: boolean;
}

// מוציא שיחה יוצאת. מחזיר את ה-CallSid של Twilio, או null בכישלון.
export async function createCall(env: Env, o: CreateCallOpts): Promise<string | null> {
  if (!twilioConfigured(env)) return null;
  const form = new URLSearchParams();
  form.set("To", o.to);
  form.set("From", env.TWILIO_NUMBER!);
  form.set("Url", o.twimlUrl);
  form.set("Method", "POST");
  if (o.statusCallbackUrl) {
    form.set("StatusCallback", o.statusCallbackUrl);
    form.set("StatusCallbackMethod", "POST");
    form.append("StatusCallbackEvent", "initiated");
    form.append("StatusCallbackEvent", "ringing");
    form.append("StatusCallbackEvent", "answered");
    form.append("StatusCallbackEvent", "completed");
  }
  if (o.machineDetection) {
    form.set("MachineDetection", "DetectMessageEnd");
    if (o.amdCallbackUrl) {
      form.set("AsyncAmd", "true");
      form.set("AsyncAmdStatusCallback", o.amdCallbackUrl);
      form.set("AsyncAmdStatusCallbackMethod", "POST");
    }
  }
  if (o.record) form.set("Record", "true");

  try {
    const res = await fetch(`${apiBase(env)}/Calls.json`, {
      method: "POST",
      headers: { Authorization: basicAuth(env), "Content-Type": "application/x-www-form-urlencoded" },
      body: form.toString(),
    });
    if (!res.ok) return null;
    const j = (await res.json()) as { sid?: string };
    return j.sid || null;
  } catch {
    return null;
  }
}

// מפנה שיחה קיימת ל-TwiML חדש (למשל: ברגע שזוהה נציג, מכניסים את רגל המוקד
// ל-conference). או מנתק (status=completed).
export async function updateCall(
  env: Env,
  callSid: string,
  change: { twimlUrl?: string; hangup?: boolean }
): Promise<boolean> {
  if (!twilioConfigured(env) || !callSid) return false;
  const form = new URLSearchParams();
  if (change.hangup) form.set("Status", "completed");
  else if (change.twimlUrl) { form.set("Url", change.twimlUrl); form.set("Method", "POST"); }
  else return false;
  try {
    const res = await fetch(`${apiBase(env)}/Calls/${callSid}.json`, {
      method: "POST",
      headers: { Authorization: basicAuth(env), "Content-Type": "application/x-www-form-urlencoded" },
      body: form.toString(),
    });
    return res.ok;
  } catch {
    return false;
  }
}

// ---------- בוני TwiML ----------
function xmlEscape(s: string): string {
  return s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
}

// רגל המוקד: (אופציונלי) מנגן את רצף ה-DTMF לניווט בתפריט, ואז נכנס ל-conference
// וממתין שם. startConferenceOnEnter=false כדי שלא "יתחיל" לפני שאתה מצטרף.
export function twimlOutbound(opts: {
  dtmf: string;
  conferenceName: string;
  statusCallbackUrl?: string;
  record: boolean;
}): string {
  const parts: string[] = [`<?xml version="1.0" encoding="UTF-8"?>`, `<Response>`];
  if (opts.dtmf && opts.dtmf.trim()) {
    parts.push(`<Play digits="${xmlEscape(opts.dtmf.trim())}"/>`);
  }
  const confAttrs = [
    `startConferenceOnEnter="false"`,
    `endConferenceOnExit="false"`,
    `beep="false"`,
    opts.record ? `record="record-from-start"` : ``,
    opts.statusCallbackUrl ? `statusCallback="${xmlEscape(opts.statusCallbackUrl)}" statusCallbackEvent="join leave"` : ``,
  ].filter(Boolean).join(" ");
  parts.push(`<Dial><Conference ${confAttrs}>${xmlEscape(opts.conferenceName)}</Conference></Dial>`);
  parts.push(`</Response>`);
  return parts.join("");
}

// הרגל שלך: הודעה קצרה ואז הצטרפות ל-conference (startConferenceOnEnter=true →
// הצטרפותך "מתחילה" את הוועידה ומחברת בינך לבין המוקד).
export function twimlUser(opts: { conferenceName: string; greeting?: string }): string {
  const g = opts.greeting || "מאמי כאן, מחברת אותך לנציג.";
  return [
    `<?xml version="1.0" encoding="UTF-8"?>`,
    `<Response>`,
    `<Say language="he-IL">${xmlEscape(g)}</Say>`,
    `<Dial><Conference startConferenceOnEnter="true" endConferenceOnExit="true" beep="false">${xmlEscape(opts.conferenceName)}</Conference></Dial>`,
    `</Response>`,
  ].join("");
}

// הודעת השהיה מנומסת לנציג בזמן שאתה עולה על הקו (מושמעת לרגל המוקד).
export function twimlHoldAgent(opts: { conferenceName: string; message?: string }): string {
  const m = opts.message || "שלום, רגע אחד בבקשה, הלקוח עולה על הקו מיד. תודה על הסבלנות.";
  return [
    `<?xml version="1.0" encoding="UTF-8"?>`,
    `<Response>`,
    `<Say language="he-IL">${xmlEscape(m)}</Say>`,
    `<Dial><Conference startConferenceOnEnter="false" endConferenceOnExit="false" beep="false">${xmlEscape(opts.conferenceName)}</Conference></Dial>`,
    `</Response>`,
  ].join("");
}

// ---------- אימות חתימת Twilio ----------
// X-Twilio-Signature = base64( HMAC-SHA1( authToken, fullUrl + sortedParamKeyValues ) )
export async function validateTwilioSignature(
  env: Env,
  req: Request,
  fullUrl: string,
  params: Record<string, string>
): Promise<boolean> {
  const sig = req.headers.get("X-Twilio-Signature") || "";
  if (!sig || !env.TWILIO_AUTH_TOKEN) return false;
  let data = fullUrl;
  for (const k of Object.keys(params).sort()) data += k + params[k];
  const keyData = new TextEncoder().encode(env.TWILIO_AUTH_TOKEN);
  const cryptoKey = await crypto.subtle.importKey(
    "raw", keyData, { name: "HMAC", hash: "SHA-1" }, false, ["sign"]
  );
  const mac = await crypto.subtle.sign("HMAC", cryptoKey, new TextEncoder().encode(data));
  const expected = btoa(String.fromCharCode(...new Uint8Array(mac)));
  // השוואה בזמן קבוע
  if (expected.length !== sig.length) return false;
  let diff = 0;
  for (let i = 0; i < expected.length; i++) diff |= expected.charCodeAt(i) ^ sig.charCodeAt(i);
  return diff === 0;
}
