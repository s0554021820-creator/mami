import { Env } from "../env";
import { json, cors } from "../http";
import { deviceId } from "../auth";
import {
  CallSession, CallStatus, loadCall, saveCall, setStatus, newId, statusText,
  TERMINAL, recordWait, getWait,
} from "./state";
import {
  twilioConfigured, createCall, updateCall, twimlOutbound, twimlUser, twimlHoldAgent,
  validateTwilioSignature,
} from "./twilio";
import { findCompany, dtmfForDepartment, listCompanies } from "./ivr";
import { newDetectState, frameEnergy, feedFrame } from "./humanDetect";

// עזר: גוף form של webhook מ-Twilio → אובייקט פשוט (לאימות חתימה ולשדות).
async function formParams(req: Request): Promise<Record<string, string>> {
  const out: Record<string, string> = {};
  try {
    const f = await req.formData();
    for (const [k, v] of f.entries()) out[k] = typeof v === "string" ? v : "";
  } catch { /* ignore */ }
  return out;
}

function twimlResponse(env: Env, xml: string): Response {
  return new Response(xml, {
    status: 200,
    headers: { "Content-Type": "text/xml; charset=utf-8", ...cors(env) },
  });
}

// ========================================================================
// POST /call/start  (נקרא ממאמי, עם app-token)
// body: { company?, phone?, department?, goal?, userPhone, bridgeEarly?, record? }
// ========================================================================
export async function startCall(req: Request, env: Env, origin: string): Promise<Response> {
  const body = await req.json().catch(() => null) as any;
  if (!body) return json(env, { ok: false, error: "bad json" }, 400);

  const userPhone = String(body.userPhone || "").trim();
  if (!userPhone) return json(env, { ok: false, error: "need_user_phone", message: "צריך את מספר הטלפון שלך לחיוג חוזר." }, 400);

  // זיהוי היעד: חברה מהמאגר, או מספר גולמי שהוזן.
  let companyId: string | undefined;
  let companyName: string | undefined;
  let targetPhone = String(body.phone || "").trim();
  let dtmfPlan = "";
  const company = findCompany(String(body.company || ""));
  if (company) {
    companyId = company.id;
    companyName = company.name;
    if (!targetPhone) targetPhone = company.phone;
    dtmfPlan = dtmfForDepartment(company, String(body.department || ""));
  }
  if (!targetPhone) {
    return json(env, { ok: false, error: "need_target", message: "לא זיהיתי לאיזו חברה/מספר להתקשר." }, 400);
  }

  const s: CallSession = {
    id: newId(),
    device: deviceId(req),
    status: "queued",
    companyId, companyName,
    targetPhone,
    userPhone,
    goal: String(body.goal || ""),
    dtmfPlan,
    conferenceName: "mami_" + newId(),
    bridgeEarly: body.bridgeEarly !== false,   // ברירת מחדל: true (MVP)
    record: body.record === true,
    createdAt: Date.now(),
    updatedAt: Date.now(),
    events: [{ t: Date.now(), status: "queued" }],
  };
  await saveCall(env, s);

  if (!twilioConfigured(env)) {
    await setStatus(env, s.id, "failed", "twilio_not_configured");
    return json(env, {
      ok: false, error: "twilio_not_configured", id: s.id,
      message: "השרת עוד לא מחובר ל-Twilio (צריך להוסיף TWILIO_ACCOUNT_SID / TWILIO_AUTH_TOKEN / TWILIO_NUMBER). ראו CALL_AGENT.md.",
    }, 503);
  }

  const sid = await createCall(env, {
    to: targetPhone,
    twimlUrl: `${origin}/call/twiml/outbound?id=${s.id}`,
    statusCallbackUrl: `${origin}/call/status-callback?id=${s.id}&leg=provider`,
    machineDetection: true,
    amdCallbackUrl: `${origin}/call/amd?id=${s.id}`,
    record: s.record,
  });
  if (!sid) {
    await setStatus(env, s.id, "failed", "twilio_create_failed");
    return json(env, { ok: false, error: "create_failed", id: s.id, message: "לא הצלחתי להוציא את השיחה דרך Twilio." }, 502);
  }
  s.providerCallSid = sid;
  await saveCall(env, s);
  await setStatus(env, s.id, "dialing");
  return json(env, { ok: true, id: s.id, status: "dialing" });
}

// ========================================================================
// GET /call/status?id=   (נקרא ממאמי ל-polling)
// ========================================================================
export async function callStatus(env: Env, id: string): Promise<Response> {
  const s = await loadCall(env, id);
  if (!s) return json(env, { ok: false, error: "not_found" }, 404);
  const waitAvg = s.companyId ? await getWait(env, s.companyId) : null;
  return json(env, {
    ok: true,
    id: s.id,
    status: s.status,
    statusText: statusText(s.status),
    done: TERMINAL.includes(s.status),
    events: s.events,
    company: s.companyName,
    summary: s.summary || null,
    recordingUrl: s.recordingUrl || null,
    avgWaitMs: waitAvg,
  });
}

// POST /call/cancel  { id }
export async function cancelCall(req: Request, env: Env): Promise<Response> {
  const body = await req.json().catch(() => null) as any;
  const id = String(body?.id || "").trim();
  const s = id ? await loadCall(env, id) : null;
  if (!s) return json(env, { ok: false, error: "not_found" }, 404);
  if (s.providerCallSid) await updateCall(env, s.providerCallSid, { hangup: true });
  if (s.userCallSid) await updateCall(env, s.userCallSid, { hangup: true });
  await setStatus(env, s.id, "canceled");
  return json(env, { ok: true, id: s.id, status: "canceled" });
}

// GET /call/companies?category=
export async function companies(env: Env, category: string): Promise<Response> {
  return json(env, {
    ok: true,
    companies: listCompanies(category).map((c) => ({
      id: c.id, name: c.name, category: c.category, hours: c.hours || null,
      departments: c.departments.map((d) => ({ key: d.key, name: d.name })),
    })),
  });
}

// ========================================================================
// Webhooks של Twilio (מאומתים בחתימה)
// ========================================================================
async function verified(env: Env, req: Request, fullUrl: string, params: Record<string, string>): Promise<boolean> {
  // אם אין TWILIO_AUTH_TOKEN - לא ניתן לאמת (וגם אין Twilio), דוחים.
  return await validateTwilioSignature(env, req, fullUrl, params);
}

// POST /call/twiml/outbound?id=  → ה-TwiML לרגל המוקד כשנענתה.
export async function twimlOutboundHandler(req: Request, env: Env, url: URL, origin: string): Promise<Response> {
  const id = url.searchParams.get("id") || "";
  const params = await formParams(req);
  if (!(await verified(env, req, origin + url.pathname + url.search, params))) {
    return new Response("forbidden", { status: 403 });
  }
  const s = await loadCall(env, id);
  if (!s) return twimlResponse(env, `<?xml version="1.0" encoding="UTF-8"?><Response><Hangup/></Response>`);

  await setStatus(env, id, "navigating", "menu navigation");

  // חיבור מוקדם (MVP): מחייגים אליך עכשיו כדי שתצטרף ל-conference ותמתין בתור.
  if (s.bridgeEarly && !s.userCallSid) {
    const uSid = await createCall(env, {
      to: s.userPhone,
      twimlUrl: `${origin}/call/twiml/user?id=${s.id}`,
      statusCallbackUrl: `${origin}/call/status-callback?id=${s.id}&leg=user`,
    });
    if (uSid) {
      s.userCallSid = uSid;
      await saveCall(env, s);
      await setStatus(env, id, "bridging", "dialing you");
    }
  }
  return twimlResponse(env, twimlOutbound({
    dtmf: s.dtmfPlan,
    conferenceName: s.conferenceName,
    statusCallbackUrl: `${origin}/call/conf?id=${s.id}`,
    record: s.record,
  }));
}

// POST /call/twiml/user?id=  → ה-TwiML לרגל שלך (הצטרפות ל-conference).
export async function twimlUserHandler(req: Request, env: Env, url: URL, origin: string): Promise<Response> {
  const id = url.searchParams.get("id") || "";
  const params = await formParams(req);
  if (!(await verified(env, req, origin + url.pathname + url.search, params))) {
    return new Response("forbidden", { status: 403 });
  }
  const s = await loadCall(env, id);
  if (!s) return twimlResponse(env, `<?xml version="1.0" encoding="UTF-8"?><Response><Hangup/></Response>`);
  return twimlResponse(env, twimlUser({ conferenceName: s.conferenceName }));
}

// POST /call/amd?id=  → תוצאת זיהוי מענה (AnsweredBy: human / machine_* / unknown).
export async function amdHandler(req: Request, env: Env, url: URL, origin: string): Promise<Response> {
  const id = url.searchParams.get("id") || "";
  const params = await formParams(req);
  if (!(await verified(env, req, origin + url.pathname + url.search, params))) {
    return new Response("forbidden", { status: 403 });
  }
  const answeredBy = params["AnsweredBy"] || "unknown";
  const s = await loadCall(env, id);
  if (s) {
    await setStatus(env, id, s.status, "amd: " + answeredBy);
    // תא קולי/מכונה → מנתקים ומסמנים אין-מענה (לא מבזבזים דקות).
    if (answeredBy.startsWith("machine") || answeredBy === "fax") {
      if (s.providerCallSid) await updateCall(env, s.providerCallSid, { hangup: true });
      await setStatus(env, id, "no_answer", "machine/voicemail");
    }
  }
  return json(env, { ok: true });
}

// POST /call/status-callback?id=&leg=  → אירועי מצב שיחה מ-Twilio.
export async function statusCallbackHandler(req: Request, env: Env, url: URL, origin: string): Promise<Response> {
  const id = url.searchParams.get("id") || "";
  const leg = url.searchParams.get("leg") || "provider";
  const params = await formParams(req);
  if (!(await verified(env, req, origin + url.pathname + url.search, params))) {
    return new Response("forbidden", { status: 403 });
  }
  const st = (params["CallStatus"] || "").toLowerCase();
  const s = await loadCall(env, id);
  if (!s) return json(env, { ok: true });

  if (leg === "user" && (st === "in-progress" || st === "answered")) {
    await setStatus(env, id, "connected", "you joined");
  } else if (leg === "provider") {
    if (st === "no-answer" || st === "busy") await setStatus(env, id, "no_answer", st);
    else if (st === "failed" || st === "canceled") await setStatus(env, id, "failed", st);
    else if (st === "completed") {
      const cur = await loadCall(env, id);
      if (cur && !TERMINAL.includes(cur.status)) await setStatus(env, id, "completed", "provider hung up");
      // תיעוד זמן המתנה משוער (חוכמת ההמונים): מרגע חיוג עד חיבור.
      if (cur?.companyId) {
        const connectedEv = cur.events.find((e) => e.status === "connected");
        const dialEv = cur.events.find((e) => e.status === "dialing");
        if (connectedEv && dialEv) await recordWait(env, cur.companyId, connectedEv.t - dialEv.t);
      }
    }
  }
  return json(env, { ok: true });
}

// POST /call/conf?id=  → אירועי conference (join/leave). כאן מזהים שהמשתמש חובר.
export async function confHandler(req: Request, env: Env, url: URL, origin: string): Promise<Response> {
  const id = url.searchParams.get("id") || "";
  const params = await formParams(req);
  if (!(await verified(env, req, origin + url.pathname + url.search, params))) {
    return new Response("forbidden", { status: 403 });
  }
  const ev = (params["StatusCallbackEvent"] || "").toLowerCase();
  if (ev === "participant-join") {
    const s = await loadCall(env, id);
    if (s && !TERMINAL.includes(s.status)) {
      // כשיש שני משתתפים בוועידה - מחוברים.
      await setStatus(env, id, s.status === "connected" ? "connected" : "waiting_queue", "conf join");
    }
  }
  return json(env, { ok: true });
}

// ========================================================================
// GET /call/stream  (WebSocket - Twilio Media Streams) - שלב מתקדם.
// זיהוי נציג אנושי בזמן אמת. כשמזוהה: מפנה את רגל המוקד ל-conference ומחייג
// למשתמש. MVP לא משתמש בזה (bridgeEarly). כאן שלד עובד לקבלת האודיו.
// ========================================================================
export function mediaStreamHandler(req: Request, env: Env, url: URL, origin: string): Response {
  if (req.headers.get("Upgrade") !== "websocket") {
    return new Response("expected websocket", { status: 426 });
  }
  const id = url.searchParams.get("id") || "";
  const pair = new WebSocketPair();
  const server = pair[1];
  server.accept();
  const det = newDetectState();
  let detected = false;

  server.addEventListener("message", async (evt: MessageEvent) => {
    try {
      const msg = JSON.parse(typeof evt.data === "string" ? evt.data : "");
      if (msg.event === "media" && msg.media?.payload) {
        const e = frameEnergy(msg.media.payload);
        if (!detected && feedFrame(det, e)) {
          detected = true;
          const s = await loadCall(env, id);
          if (s && !s.userCallSid) {
            await setStatus(env, id, "human_detected", "live agent detected");
            // מחייגים למשתמש ומחברים.
            const uSid = await createCall(env, {
              to: s.userPhone,
              twimlUrl: `${origin}/call/twiml/user?id=${s.id}`,
              statusCallbackUrl: `${origin}/call/status-callback?id=${s.id}&leg=user`,
            });
            if (uSid) {
              s.userCallSid = uSid;
              await saveCall(env, s);
              await setStatus(env, id, "bridging", "dialing you");
              // משמיעים לנציג הודעת השהיה מנומסת בזמן שאתה עולה על הקו.
              if (s.providerCallSid) {
                await updateCall(env, s.providerCallSid, { twimlUrl: `${origin}/call/twiml/hold?id=${s.id}` });
              }
            }
          }
        }
      }
    } catch { /* ignore frame */ }
  });
  server.addEventListener("close", () => { /* cleanup if needed */ });

  return new Response(null, { status: 101, webSocket: pair[0] });
}

// POST /call/twiml/hold?id=  → הודעת השהיה מנומסת לנציג ואז חזרה ל-conference.
export async function twimlHoldHandler(req: Request, env: Env, url: URL, origin: string): Promise<Response> {
  const id = url.searchParams.get("id") || "";
  const params = await formParams(req);
  if (!(await verified(env, req, origin + url.pathname + url.search, params))) {
    return new Response("forbidden", { status: 403 });
  }
  const s = await loadCall(env, id);
  if (!s) return twimlResponse(env, `<?xml version="1.0" encoding="UTF-8"?><Response><Hangup/></Response>`);
  return twimlResponse(env, twimlHoldAgent({ conferenceName: s.conferenceName }));
}
