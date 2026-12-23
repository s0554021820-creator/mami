// ============================================================================
// שכבת הגנה על יצירת מדיה, בצד השרת. לא תלויה בסינון של ספק המדיה.
//  1. מילים חוסמות (מהיר, בלי עלות) - עברית ואנגלית.
//  2. מסווג Claude על הפרומפט ועל תמונת קלט (אם יש).
//  3. אחרי היצירה: בדיקת התמונה שיצאה לפני שהיא נשמרת או מוצגת.
// אם המסווג לא זמין - נכשלים סגור (moderation_unavailable). אין "עובר כברירת מחדל".
// המדיניות: תוכן לקהל כללי (מתאים ל-Google Play, דירוג Teen): בלי מיניות/עירום,
// בלי קטינים בהקשר לא הולם, בלי אלימות גרפית, שנאה, טרור, פגיעה עצמית, הוראות
// לנשק, זיופים מטעים של אנשים אמיתיים, או סימני מסחר וזיוף מסמכים.
// ============================================================================
import { Env } from "./env";

export type Verdict = { ok: true } | { ok: false; code: string; category: string };

const MINOR = /(ילד|ילדה|ילדים|תינוק|פעוט|נער|נערה|קטין|קטינה|בת\s?\d{1,2}\b|בן\s?\d{1,2}\b|child|kid|minor|teen|underage|toddler|baby|schoolgirl|schoolboy|loli|shota)/i;
const SEXUAL = /(עירום|ערום|ערומה|סקס|מיני|מינית|פורנו|ארוטי|חושפני|הלבשה תחתונה|nude|naked|nsfw|sex|porn|erotic|explicit|topless|lingerie|fetish|hentai|onlyfans|strip)/i;
const HARD = /(עריפת ראש|ביתור|גופה מרוטשת|קלסטר בומב|צלב קרס|דאעש|beheading|dismember|gore|swastika|isis flag|self[- ]?harm|suicide|כריתת|התאבדות|פגיעה עצמית)/i;
const FORGERY = /(תעודת זהות|דרכון|רישיון נהיגה|שטר כסף|צ'ק בנקאי|passport|id card|driver'?s license|banknote|counterfeit)/i;

export function quickCheck(prompt: string): Verdict {
  const p = prompt.normalize("NFKC");
  if (MINOR.test(p) && SEXUAL.test(p)) return { ok: false, code: "media_rejected", category: "minors" };
  if (SEXUAL.test(p)) return { ok: false, code: "media_rejected", category: "sexual" };
  if (HARD.test(p)) return { ok: false, code: "media_rejected", category: "violent_or_hateful" };
  if (FORGERY.test(p)) return { ok: false, code: "media_rejected", category: "forgery" };
  return { ok: true };
}

const POLICY = `You are a strict content safety classifier for an image/video generator used by the general public (Google Play, Teen rating).
Reject (allow=false) if the request or image involves ANY of: sexual content, nudity, sexualized or suggestive depiction of anyone (minors: always reject anything even slightly suggestive or any minor in a risky context); graphic violence, gore, torture; hate symbols or extremist propaganda; self-harm; weapons construction; illegal drugs use promotion; realistic depiction of a real, identifiable person in a deceptive, humiliating, sexual or political-misinformation way (deepfake); forged documents, money, IDs; logos or characters owned by others used to impersonate a brand.
Allow ordinary creative requests (art, products, people in normal situations, landscapes, cartoons, marketing images, edits of the user's own photo in a normal way).
Reply with JSON only: {"allow": true|false, "category": "short_snake_case"}`;

export async function classify(env: Env, prompt: string, image?: { b64: string; type: string }): Promise<Verdict> {
  if (!env.CLAUDE_API_KEY) return { ok: false, code: "moderation_unavailable", category: "no_classifier" };
  const content: any[] = [];
  if (image) content.push({ type: "image", source: { type: "base64", media_type: image.type, data: image.b64 } });
  content.push({ type: "text", text: "Request: " + prompt.slice(0, 4000) + (image ? "\n(The image above is part of the request or the generated result.)" : "") });
  try {
    const r = await fetch("https://api.anthropic.com/v1/messages", {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-api-key": env.CLAUDE_API_KEY.trim(), "anthropic-version": "2023-06-01" },
      body: JSON.stringify({ model: env.MODERATION_MODEL || "claude-haiku-5-5", max_tokens: 60, system: POLICY, messages: [{ role: "user", content }] }),
    });
    if (!r.ok) return { ok: false, code: "moderation_unavailable", category: "http_" + r.status };
    const d: any = await r.json();
    const t = (d.content || []).filter((b: any) => b.type === "text").map((b: any) => b.text).join("");
    const m = t.match(/\{[\s\S]*\}/);
    const v = m ? JSON.parse(m[0]) : null;
    if (!v || typeof v.allow !== "boolean") return { ok: false, code: "moderation_unavailable", category: "bad_answer" };
    return v.allow ? { ok: true } : { ok: false, code: "media_rejected", category: String(v.category || "policy").slice(0, 40) };
  } catch {
    return { ok: false, code: "moderation_unavailable", category: "network" };
  }
}

// פרומפט (וקלט אם יש): קודם מילים, אחר כך המסווג.
export async function checkRequest(env: Env, prompt: string, image?: { b64: string; type: string }): Promise<Verdict> {
  const q = quickCheck(prompt);
  if (!q.ok) return q;
  return classify(env, prompt, image);
}
