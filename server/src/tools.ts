// כלים מובנים בשרת שלא דורשים מפתח מהמשתמש: מזג אוויר (Open-Meteo) וחדשות
// (Google News RSS). כך מאמי נותנת ערך "מובנה" בלי שהמשתמש יביא מפתח.

// --- מזג אוויר (Open-Meteo, חינם, בלי מפתח) ---
export async function weather(city: string): Promise<string> {
  if (!city.trim()) return "צריך שם עיר.";
  try {
    const geoUrl =
      "https://geocoding-api.open-meteo.com/v1/search?count=1&language=iw&name=" +
      encodeURIComponent(city.trim());
    const g: any = await (await fetch(geoUrl)).json();
    const loc = g?.results?.[0];
    if (!loc) return `לא מצאתי את העיר "${city}".`;
    const wUrl =
      `https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}` +
      `&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m` +
      `&daily=temperature_2m_max,temperature_2m_min&timezone=auto`;
    const w: any = await (await fetch(wUrl)).json();
    const c = w?.current;
    if (!c) return "לא הצלחתי להביא מזג אוויר כרגע.";
    const name = loc.name + (loc.country ? ", " + loc.country : "");
    const hi = w?.daily?.temperature_2m_max?.[0];
    const lo = w?.daily?.temperature_2m_min?.[0];
    return (
      `מזג האוויר ב${name}: ${Math.round(c.temperature_2m)}°, לחות ${c.relative_humidity_2m}%, ` +
      `רוח ${Math.round(c.wind_speed_10m)} קמ"ש` +
      (hi != null && lo != null ? `. היום: ${Math.round(lo)}°–${Math.round(hi)}°` : "")
    );
  } catch {
    return "שגיאה בהבאת מזג אוויר.";
  }
}

// --- חדשות (Google News RSS, בלי מפתח) ---
export async function news(topic: string): Promise<string> {
  try {
    const base = "https://news.google.com/rss";
    const url = topic.trim()
      ? `${base}/search?q=${encodeURIComponent(topic.trim())}&hl=iw&gl=IL&ceid=IL:iw`
      : `${base}?hl=iw&gl=IL&ceid=IL:iw`;
    const xml = await (await fetch(url, { headers: { "User-Agent": "MamiServer" } })).text();
    const titles: string[] = [];
    const re = /<item>[\s\S]*?<title>([\s\S]*?)<\/title>/g;
    let m: RegExpExecArray | null;
    while ((m = re.exec(xml)) && titles.length < 10) {
      let t = m[1].replace(/<!\[CDATA\[|\]\]>/g, "").trim();
      if (t) titles.push(t);
    }
    if (titles.length === 0) return "לא מצאתי כותרות חדשות כרגע.";
    const head = topic.trim() ? `כותרות על "${topic.trim()}":` : "מבזק חדשות:";
    return head + "\n" + titles.map((t) => "• " + t).join("\n");
  } catch {
    return "שגיאה בהבאת חדשות.";
  }
}
