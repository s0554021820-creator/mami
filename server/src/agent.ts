// ============================================================================
// הסוכן: Claude עם כלים אמיתיים (Tool Use) שרצים בשרת. האפליקציה שולחת את ההנחיה
// הקיימת שלה (כולל קטלוג הפעולות על המכשיר) ואת השיחה; הסוכן יכול לחפש ולקרוא
// ברשת, לבנות דפים ומשחקונים, לייצר STL ולבדוק מכסה, ובסוף מחזיר את אותו פורמט
// JSON שהאפליקציה כבר יודעת לבצע ({say, remember, actions}). כל פעולה שמשנה משהו
// בחוץ עוברת דרך האישורים של האפליקציה. אין גיבוי שקט: כשל מוחזר עם קוד.
// ============================================================================
import { Env } from "./env";
import { generateImage, prepareVideo } from "./media";
import { buildStl, ShapeNode } from "./model3d";
import { savePage, saveFile, listLeads } from "./files";
import { usageFor } from "./store";

export interface AgentRequest {
  system?: string;
  messages?: { role: string; content: string }[];
  image?: string;
  imageType?: string;
  max_tokens?: number;
}

export interface Card { kind: "page" | "file" | "image" | "video_job"; title: string; url: string; detail?: string }

export interface AgentResult {
  ok: boolean;
  text?: string;
  cards?: Card[];
  tools?: string[];      // אילו כלים רצו (לשקיפות)
  notices?: string[];    // סטטוס אמיתי וקצר, למשל "חיפוש ברשת לא זמין (web_search_disabled)"
  diag?: string[];       // פירוט טכני של כשלי כלים (ללוגים ולבדיקה החיה; לא מוצג במסך)
  code?: string;         // קוד שגיאה גלוי כשנכשל
  error?: string;
}

const RULES = `
---
כלים בצד השרת (מעבר לפעולות על המכשיר שמתוארות למעלה):
- web_search / web_fetch: לכל דבר שתלוי במצב הנוכחי בעולם: מחירי חבילות סלולר, דירות להשכרה/מכירה, מסעדות ושעות פתיחה, אטרקציות, מעקב משלוחים ומדיניות החזרים. חפשי לפני שעונים, השווי כמה מקורות, וציינו מקורות בקצרה בתוך say.
- make_page: משחקון או דף נחיתה אינטראקטיבי. מסמך HTML אחד שלם (CSS ו-JS בתוכו), מותאם לנייד, RTL בעברית. לאיסוף לידים: טופס עם method="post" ו-action="{{LEAD_URL}}" ו-collect_leads=true. אסור: שדות סיסמה, חיקוי של מותג או אתר אמיתי, איסוף פרטי תשלום.
- list_leads: מי השאיר פרטים בדף שיצרת.
- make_3d_model: חפץ להדפסה בתלת־ממד. מתארים עץ צורות במילימטרים; השרת בונה STL ומחזיר מידות ומספר משולשים. בדקי שהמידות הגיוניות.
- generate_image: כל בקשה ליצור/לצייר/לעצב תמונה. הפרומפט לכלי באנגלית ומפורט. לגרסה 2 / "תשני רק את הרקע" / עריכה של תמונה קודמת: source_asset_id של התוצר הקודם (המזהה מופיע בשיחה אחרי "מזהה") ו-seed אם היה. תמונה שהמשתמש צירף עכשיו: source_asset_id="attached".
- generate_video: סרטון ("תעשי סרטון", "תהפכי את התמונה לווידאו"). הכלי רק מכין: אחרי ok החזירי ב-actions בדיוק את הפעולה שהכלי מבקש, וב-say משפט קצר שהסרטון יתחיל אחרי אישור. סרטון אחד בכל פעם; לבקשה לכמה סרטונים - הכיני אחד ואמרי שיש מכסה יומית.
- כשכלי מדיה מחזיר ok=false: שורה אחת עם הקוד בסוגריים, בלי התנצלויות ובלי הטפה, ומיד חלופה אמיתית: media_key_missing/media_config_missing/media_video_unsupported/quota_exceeded/db_not_connected - תמונה סטטית (אם זמינה), תסריט, סטוריבורד, או אנימציה כדף HTML (make_page). media_rejected - סירוב קצר ומכבד, בלי לנסות לנסח מחדש כדי לעקוף. media_rate_limited/media_timeout/media_network_error - "אפשר לכתוב 'נסי שוב'" (הבקשה שמורה בשיחה). media_busy - יש כבר עבודות בתהליך, לחכות שיסתיימו. אל תשתמשי בפעולות תמונה של המכשיר במקום, ואל תעמידי פנים שנוצר משהו.
- check_usage: כמה בקשות נשארו היום.
אחרי שכלי יצר דף או קובץ, הקישור מצורף לתשובה אוטומטית: אל תכתבי אותו ב-say, רק משפט קצר מה נוצר.
כללי אישור: כל פעולה שמשנה משהו מחוץ לשיחה (שליחת מייל/הודעה, טופס החזר, הזמנה, רכישה, שליחת חשבונית, שליטה במסך) - רק כפעולה ב-actions, כדי שהמשתמש יאשר לפני הביצוע. אין "בוצע" על משהו שלא בוצע: הזמנת שולחן, החזר כספי ומעקב הזמנה ללא API - הכיני את כל הפרטים ואת הטקסט, והציגי מה נשאר למשתמש לעשות.
ייעוץ מקצועי: בשאלות משפט, מס, השקעות ובריאות - תני מידע כללי ומקורות, וציינו במשפט אחד שזה לא ייעוץ מקצועי מחייב ושכדאי לבדוק עם בעל מקצוע.
התשובה הסופית: אותו JSON בדיוק כמו שמוגדר למעלה, בלי טקסט לפניו או אחריו.`;

function tools(webFetch: boolean, webSearch: boolean): any[] {
  const t: any[] = [];
  if (webSearch) t.push({ type: "web_search_20250305", name: "web_search", max_uses: 6,
    // בלי country: ה-API דוחה את IL ("Country code IL is not supported") ומפיל את כל הכלי. אזור זמן בלבד.
    user_location: { type: "approximate", timezone: "Asia/Jerusalem" } });
  if (webFetch) t.push({ type: "web_fetch_20250910", name: "web_fetch", max_uses: 6, max_content_tokens: 30000 });
  t.push(
    { name: "make_page", description: "יוצר דף HTML אינטראקטיבי (משחקון/דף נחיתה) ומחזיר קישור.",
      input_schema: { type: "object", properties: {
        title: { type: "string" }, html: { type: "string", description: "מסמך HTML מלא" },
        collect_leads: { type: "boolean", description: "האם יש בדף טופס לידים ל-{{LEAD_URL}}" } }, required: ["title", "html"] } },
    { name: "list_leads", description: "מחזיר את הלידים שנאספו בדף שנוצר קודם.",
      input_schema: { type: "object", properties: { page_id: { type: "string" } }, required: ["page_id"] } },
    { name: "make_3d_model", description:
      "בונה מודל מוצק ומחזיר קישור ל-STL. shape הוא עץ: type אחד מ-cube(size[x,y,z]), rounded_box(size, radius), cylinder(radius, height, radius_top אופציונלי לחרוט), sphere(radius), torus(inner_radius, outer_radius), union/difference/intersection(children[]). לכל צומת אפשר translate[x,y,z], rotate[deg x,y,z], scale[x,y,z], segments(8-128). הצורות ממורכזות בראשית. מילימטרים.",
      input_schema: { type: "object", properties: { name: { type: "string" }, shape: { type: "object" } }, required: ["name", "shape"] } },
    { name: "generate_image", description: "יוצר תמונה מפרומפט (או עורך תמונה קודמת) ושומר אותה. מחזיר asset_id וקישור. לגרסה 2 / שינוי רקע / עריכה: העבירי source_asset_id של התמונה הקודמת (או \"attached\" לתמונה שהמשתמש צירף עכשיו) ו-seed אם היה.",
      input_schema: { type: "object", properties: { prompt: { type: "string", description: "תיאור מפורט באנגלית" },
        source_asset_id: { type: "string" }, seed: { type: "string" } }, required: ["prompt"] } },
    { name: "generate_video", description: "מכין סרטון קצר (מפרומפט, או מתמונה עם source_asset_id / \"attached\"). לא מתחיל מיד: מחזיר job_id שממתין לאישור המשתמש בכרטיס.",
      input_schema: { type: "object", properties: { prompt: { type: "string", description: "תיאור מפורט באנגלית" },
        source_asset_id: { type: "string" } }, required: ["prompt"] } },
    { name: "check_usage", description: "מכסת השימוש היומית ומצב החיבורים.", input_schema: { type: "object", properties: {} } },
  );
  return t;
}

async function runTool(env: Env, name: string, input: any, ctx: { dev: string; origin: string; cards: Card[]; attached?: { b64: string; type: string } }): Promise<{ text: string; error?: boolean }> {
  switch (name) {
    case "make_page": {
      const r = await savePage(env, ctx.origin, ctx.dev, String(input.title || "דף"), String(input.html || ""), !!input.collect_leads);
      if (!r.ok) return { text: "שגיאה: " + r.error, error: true };
      ctx.cards.push({ kind: "page", title: String(input.title || "דף"), url: r.url });
      return { text: JSON.stringify({ ok: true, page_id: r.id, url: r.url, collects_leads: !!r.leadUrl }) };
    }
    case "list_leads": return { text: JSON.stringify(await listLeads(env, ctx.dev, String(input.page_id || ""))) };
    case "make_3d_model": {
      const b = buildStl(input.shape as ShapeNode);
      if (!b.ok) return { text: "שגיאה במודל: " + b.error, error: true };
      const name = String(input.name || "model").slice(0, 50) + ".stl";
      const f = await saveFile(env, ctx.origin, ctx.dev, name, "model/stl", b.stl);
      if (!f.ok) return { text: "שגיאה: " + f.error, error: true };
      const detail = `${b.size.join("×")} מ"מ, ${b.triangles.toLocaleString("en")} משולשים`;
      ctx.cards.push({ kind: "file", title: name, url: f.url, detail });
      return { text: JSON.stringify({ ok: true, size_mm: b.size, triangles: b.triangles, url: f.url }) };
    }
    case "generate_image": {
      const r = await generateImage(env, ctx.origin, ctx.dev, String(input.prompt || ""), String(input.source_asset_id || ""), String(input.seed || ""), ctx.attached);
      if (!r.ok) return { text: JSON.stringify({ ok: false, code: r.code, category: r.category, prompt: input.prompt }), error: true };
      ctx.cards.push({ kind: "image", title: "תמונה", url: r.url, detail: "מזהה " + r.asset_id + (r.seed ? " · seed " + r.seed : "") });
      return { text: JSON.stringify({ ok: true, asset_id: r.asset_id, seed: r.seed || null }) };
    }
    case "generate_video": {
      const r = await prepareVideo(env, ctx.origin, ctx.dev, String(input.prompt || ""), String(input.source_asset_id || ""), ctx.attached);
      if (!r.ok) return { text: JSON.stringify({ ok: false, code: r.code, category: (r as any).category, prompt: input.prompt }), error: true };
      return { text: JSON.stringify({ ok: true, job_id: r.job_id, status: "awaiting_approval",
        next: "החזירי ב-actions פעולה אחת: {\"type\":\"generate_video\",\"query\":\"" + r.job_id + "\",\"text\":\"<תיאור קצר בעברית>\"}" }) };
    }
    case "check_usage": return { text: JSON.stringify(await usageFor(env, ctx.dev)) };
    default: return { text: "כלי לא מוכר: " + name, error: true };
  }
}

function cleanMessages(msgs: { role: string; content: string }[], image?: string, imageType?: string): any[] {
  let m = msgs.filter((x) => x.role === "user" || x.role === "assistant").map((x) => ({ role: x.role, content: String(x.content ?? "") }));
  while (m.length && m[0].role !== "user") m = m.slice(1);
  const out: any[] = [];
  for (const x of m) {
    const last = out[out.length - 1];
    if (last && last.role === x.role) last.content += "\n" + x.content; else out.push({ ...x });
  }
  if (!out.length) out.push({ role: "user", content: " " });
  if (image) {
    const i = out.map((x) => x.role).lastIndexOf("user");
    out[i] = { role: "user", content: [{ type: "image", source: { type: "base64", media_type: imageType || "image/jpeg", data: image } }, { type: "text", text: out[i].content }] };
  }
  return out;
}

export async function agentChat(env: Env, req: AgentRequest, dev: string, origin: string): Promise<AgentResult> {
  if (!env.CLAUDE_API_KEY) return { ok: false, code: "claude_key_missing", error: "בשרת לא מוגדר מפתח Claude" };
  if (!req.messages?.length) return { ok: false, code: "no_messages", error: "אין הודעות" };
  const model = env.AGENT_MODEL || "claude-sonnet-5-6";
  const system = [
    { type: "text", text: (req.system || "").slice(0, 200_000), cache_control: { type: "ephemeral" } },
    { type: "text", text: RULES },
  ];
  const messages = cleanMessages(req.messages.slice(-24), req.image, req.imageType);
  const ctx = { dev, origin, cards: [] as Card[], attached: req.image ? { b64: req.image, type: req.imageType || "image/jpeg" } : undefined };
  const used: string[] = [];
  const notices: string[] = [];
  const diag: string[] = [];
  let webSearch = true, webFetch = true;

  for (let round = 0; round < 10; round++) {
    const resp = await fetch("https://api.anthropic.com/v1/messages", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-api-key": env.CLAUDE_API_KEY.trim(),
        "anthropic-version": "2023-06-01", ...(webFetch ? { "anthropic-beta": "web-fetch-2025-09-10" } : {}) },
      body: JSON.stringify({ model, max_tokens: Math.min(req.max_tokens || 8000, 16000), system, tools: tools(webFetch, webSearch), messages }),
    });
    if (!resp.ok) {
      const body = (await resp.text().catch(() => "")).replace(/\s+/g, " ").slice(0, 300);
      // כלי רשת שלא הופעלו בחשבון: ממשיכים בלעדיהם, ומדווחים על כך במפורש.
      if (resp.status === 400 && webFetch && /web_fetch|web-fetch/i.test(body)) { webFetch = false; notices.push("קריאת דפים מהרשת לא זמינה (web_fetch_disabled)"); diag.push("web_fetch: " + body); round--; continue; }
      if (resp.status === 400 && webSearch && /web_search|web search/i.test(body)) { webSearch = false; notices.push("חיפוש ברשת לא זמין (web_search_disabled)"); diag.push("web_search: " + body); round--; continue; }
      const code = resp.status === 401 ? "claude_key_invalid" : resp.status === 429 ? "claude_rate_limited"
        : resp.status === 529 || resp.status >= 500 ? "claude_unavailable" : "claude_error_" + resp.status;
      return { ok: false, code, error: `Claude HTTP ${resp.status}: ${body}`, tools: used, notices, diag };
    }
    const data: any = await resp.json();
    const content: any[] = data.content || [];
    for (const b of content) {
      if (b.type === "server_tool_use") used.push(b.name);
      if (/_tool_result$/.test(b.type) && b.content?.type?.endsWith("_error"))
        notices.push(`${b.type.replace("_tool_result", "")}: ${b.content.error_code}`);
    }
    messages.push({ role: "assistant", content });
    if (data.stop_reason === "pause_turn") continue;
    if (data.stop_reason === "tool_use") {
      const results: any[] = [];
      for (const b of content.filter((x) => x.type === "tool_use")) {
        used.push(b.name);
        const r = await runTool(env, b.name, b.input || {}, ctx);
        results.push({ type: "tool_result", tool_use_id: b.id, content: r.text, ...(r.error ? { is_error: true } : {}) });
      }
      messages.push({ role: "user", content: results });
      continue;
    }
    const textBlocks = content.filter((b) => b.type === "text");
    const text = textBlocks.map((b) => b.text).join("").trim();
    // מקורות מהחיפוש (ציטוטים שהמודל הצמיד לטקסט), עד 3, בלי כפילויות
    const sources: string[] = [];
    for (const b of textBlocks) for (const c of b.citations || []) {
      if (c.url && !sources.some((x) => x.endsWith(c.url)) && sources.length < 3) sources.push(`${(c.title || "").slice(0, 60)} ${c.url}`.trim());
    }
    if (!text) return { ok: false, code: "empty_reply", error: "Claude החזיר תשובה ריקה (" + data.stop_reason + ")", tools: used, notices, diag };
    // אם המודל בנה שוב (תיקן מידות), התשובה מתארת את הגרסה האחרונה: מציגים רק אותה מכל סוג.
    const shown = ctx.cards.filter((c, i) => c.kind === "image" || !ctx.cards.slice(i + 1).some((d) => d.kind === c.kind));
    return { ok: true, text: attachCards(text, shown, notices, sources), cards: shown, tools: used, notices, diag };
  }
  return { ok: false, code: "too_many_steps", error: "הסוכן עצר אחרי 10 סבבי כלים בלי תשובה", tools: used, notices, diag };
}

// התשובה תמיד חוזרת כ-JSON תקין {say, remember, actions}: אחרי חיפוש המודל עונה לפעמים בפרוזה.
// מצרף ל-say את המקורות, הקישורים לדפים/קבצים והסטטוסים, כדי שיופיעו בצ'אט כמו שהם.
export function attachCards(text: string, cards: Card[], notices: string[], sources: string[] = []): string {
  let o: any = null;
  const start = text.indexOf("{"), end = text.lastIndexOf("}");
  if (start >= 0 && end > start) {
    try { const p = JSON.parse(text.slice(start, end + 1)); if (p && typeof p === "object" && typeof p.say === "string") o = p; } catch {}
  }
  if (!o) o = { say: text, remember: [], actions: [] };
  const extra = [
    ...(sources.length ? ["מקורות:\n" + sources.join("\n")] : []),
    ...cards.map((c) => `${c.kind === "file" ? "קובץ" : c.kind === "image" ? "תמונה" : "דף"}: ${c.title}${c.detail ? " (" + c.detail + ")" : ""}\n${c.url}`),
    ...notices.map((n) => "סטטוס: " + n),
  ].join("\n\n");
  if (extra) o.say = ((o.say || "") + "\n\n" + extra).trim();
  return JSON.stringify(o);
}
