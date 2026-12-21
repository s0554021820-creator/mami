// ============================================================================
// חילוץ מחיר מדף מוצר. כלל הברזל: עדיף "לא מצאתי מחיר" ממחיר שגוי - מספר בלי סימן
// מטבע ("2 years", "55 inch") לעולם לא נחשב מחיר.
// סדר העדיפויות: 1) נתונים מובנים של החנות (JSON-LD / meta), 2) מחיר עם מטבע ליד
// מילת העוגן, 3) המחיר הראשון עם מטבע שאינו משלוח/תשלומים/הנחה.
// ============================================================================

const CUR = "₪|\\$|€|£|ILS|NIS|USD|EUR|ש[\"״”']?ח|שקלים|שקל";
const NUM = "\\d{1,3}(?:[,.\\u00A0]\\d{3})+(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?";

export function parseAmount(raw: string): number | null {
  let s = raw.replace(/[\s\u00A0]/g, "");
  if (/^\d{1,3}(\.\d{3})+(,\d{1,2})?$/.test(s)) s = s.replace(/\./g, "").replace(",", "."); // 1.299,00
  else if (/^\d+,\d{1,2}$/.test(s)) s = s.replace(",", ".");                                   // 99,90
  else s = s.replace(/,/g, "");                                                                  // 1,299.00
  const v = parseFloat(s);
  return isFinite(v) && v > 0 && v < 10_000_000 ? v : null;
}

function structuredPrice(html: string): number | null {
  const pats = [
    /<meta[^>]+(?:property|name|itemprop)=["'](?:product:price:amount|og:price:amount|price)["'][^>]*content=["']([\d.,]+)["']/i,
    /<meta[^>]+content=["']([\d.,]+)["'][^>]*(?:property|name|itemprop)=["'](?:product:price:amount|og:price:amount|price)["']/i,
    /itemprop=["']price["'][^>]*content=["']([\d.,]+)["']/i,
  ];
  for (const p of pats) {
    const m = html.match(p);
    if (m) { const v = parseAmount(m[1]); if (v !== null) return v; }
  }
  for (const m of html.matchAll(/<script[^>]*ld\+json[^>]*>([\s\S]*?)<\/script>/gi)) {
    const p = m[1].match(/"(?:price|lowPrice)"\s*:\s*"?([\d.,]*\d)/);
    if (p) { const v = parseAmount(p[1]); if (v !== null) return v; }
  }
  return null;
}

const NOT_PRODUCT = /(משלוח|תשלומים|לחודש|חיסכון|חסכת|חסכו|הנחה|מעל|shipping|delivery|per month|\/mo|save|off|installments|over)\s*[:\-]?\s*$/i;

export function currencyPrices(text: string): { v: number; at: number }[] {
  const re = new RegExp(
    `(?:(?:${CUR})\\s?(${NUM})|(?<![\\d.,])(${NUM})\\s?(?:${CUR}))(?!\\d)`, "gi");
  const out: { v: number; at: number }[] = [];
  for (const m of text.matchAll(re)) {
    const v = parseAmount(m[1] || m[2]);
    const at = m.index || 0;
    if (v === null) continue;
    if (NOT_PRODUCT.test(text.slice(Math.max(0, at - 25), at))) continue;
    out.push({ v, at });
    if (out.length > 500) break;
  }
  return out;
}

export function extractPrice(html: string, text: string, keyword: string): number | null {
  const prices = currencyPrices(text);
  const kw = keyword.trim().toLowerCase();
  if (kw) {
    const idx = text.toLowerCase().indexOf(kw);
    if (idx >= 0) {
      // המחיר מופיע בדרך כלל אחרי שם המוצר.
      const after = prices.find((p) => p.at >= idx && p.at - idx < 600);
      if (after) return after.v;
      const before = [...prices].reverse().find((p) => p.at < idx && idx - p.at < 200);
      if (before) return before.v;
    }
  }
  return structuredPrice(html) ?? (prices.length ? prices[0].v : null);
}

// דף חסימה/אימות במקום הדף האמיתי - אסור להסיק ממנו שום דבר על המלאי או המחיר.
export function isBlockedPage(text: string): boolean {
  const t = text.trim().toLowerCase();
  if (t.length < 20) return true;
  if (t.length > 3000) return false;
  return /checking your browser|just a moment|verify you are human|are you a robot|access denied|enable javascript and cookies|captcha|attention required|unusual traffic|אני לא רובוט|הגישה נחסמה/.test(t);
}
