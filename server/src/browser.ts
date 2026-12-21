import { Env } from "./env";

// ============================================================================
// RemoteBrowserWorker (שכבה 4 ב-docs/ARCHITECTURE_MUSE.md): דפדפן headless שרץ
// בשרת דרך Cloudflare Browser Rendering (@cloudflare/puppeteer). משמש לקריאת
// דפים דינמיים (JS) שבהם fetch פשוט לא מספיק - מעקב/השוואת מחירים/קריאת זמינות.
//
// כללי ברזל: לא מזין סיסמאות, לא פותר CAPTCHA, לא לוחץ "שלם". כשמגיעים לשלב
// שדורש אדם (התחברות/CAPTCHA/תשלום) - מחזיר handoff, והמשתמש מסיים בעצמו בדפדפן
// שלו. אין העברת סשן מחובר מהשרת למשתמש. פעולות כאלה ממילא נעצרות ב-PolicyGate.
//
// אם Browser Rendering לא מופעל בחשבון (אין env.BROWSER) - מחזיר handoff בחן,
// וכל שאר המנוע ממשיך לעבוד.
// ============================================================================

export interface BrowserResult {
  ok: boolean;
  output: string;
  handoff?: string;        // כתובת שבה המשתמש ממשיך בעצמו
  handoffReason?: "login" | "captcha" | "payment" | "unavailable";
}

const NAV_TIMEOUT_MS = 20_000;

async function withBrowser<T>(env: Env, fn: (page: any) => Promise<T>): Promise<T | null> {
  if (!env.BROWSER) return null;
  let browser: any = null;
  try {
    // import דינמי כדי שהמודול ייטען רק כשבאמת צריך דפדפן.
    const puppeteer = (await import("@cloudflare/puppeteer")).default as any;
    browser = await puppeteer.launch(env.BROWSER);
    const page = await browser.newPage();
    page.setDefaultNavigationTimeout(NAV_TIMEOUT_MS);
    return await fn(page);
  } catch {
    return null;
  } finally {
    try { if (browser) await browser.close(); } catch {}
  }
}

// זיהוי דפים שדורשים אדם (התחברות/CAPTCHA/תשלום) - אז עוצרים ומחזירים handoff.
function detectHandoff(url: string, text: string): BrowserResult["handoffReason"] | null {
  const u = url.toLowerCase();
  const t = text.toLowerCase();
  // כמעט בכל אתר יש קישור "התחברות" בכותרת - זה לא אומר שהדף חסום. רק דף קצר שכולו
  // טופס כניסה (או כתובת כניסה) נחשב כדורש התחברות.
  if (/\/(login|signin|sign-in)\b/.test(u) || (t.length < 1200 && (t.includes("sign in") || t.includes("התחבר")) && (t.includes("password") || t.includes("סיסמ")))) return "login";
  if (t.includes("captcha") || t.includes("אני לא רובוט") || t.includes("i'm not a robot")) return "captcha";
  if (u.includes("checkout") || u.includes("payment") || t.includes("פרטי אשראי") || t.includes("card number")) return "payment";
  return null;
}

// קורא דף דינמי ומחזיר תמצית טקסט (סביב keyword אם ניתן).
export async function browserRead(env: Env, url: string, keyword = ""): Promise<BrowserResult> {
  if (!/^https?:\/\//i.test(url)) return { ok: false, output: "כתובת לא תקינה" };
  if (!env.BROWSER) {
    return { ok: false, output: "דפדפן מרוחק לא מופעל בחשבון", handoff: url, handoffReason: "unavailable" };
  }
  const res = await withBrowser(env, async (page) => {
    await page.goto(url, { waitUntil: "networkidle0" });
    // מחרוזת (לא פונקציה) כדי שתרוץ בהקשר הדפדפן בלי התייחסות ל-document בקוד ה-TS.
    const text: string = await page.evaluate(
      "document && document.body ? document.body.innerText.slice(0, 8000) : ''"
    );
    return text;
  });
  if (res === null) return { ok: false, output: "הדפדפן המרוחק לא הצליח לטעון את הדף", handoff: url, handoffReason: "unavailable" };
  const reason = detectHandoff(url, res);
  if (reason) {
    return { ok: false, output: "הדף דורש פעולה שלך (" + reason + ")", handoff: url, handoffReason: reason };
  }
  const kw = keyword.trim().toLowerCase();
  let excerpt = res.slice(0, 600);
  if (kw) { const i = res.toLowerCase().indexOf(kw); if (i >= 0) excerpt = res.slice(Math.max(0, i - 150), i + 250); }
  return { ok: true, output: excerpt.replace(/\s+/g, " ").trim() };
}
