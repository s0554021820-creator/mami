// מאגר הנתבים (IVR): לכל חברה/מוקד - הטלפון, המחלקות, ורצף ההקשות להגעה אליהן.
// רצף ה-DTMF בתחביר של Twilio <Play digits>:  ספרה=הקשה, w=המתנה חצי שנייה,
// #/* כרגיל. למשל "wwww1www3" = חכה ~2ש', הקש 1, חכה ~1.5ש', הקש 3.
//
// זו נקודת פתיחה קטנה ומכוונת לדוגמה. בפועל ממלאים ומתחזקים את המאגר לפי
// הקלטות/ניסיון אמיתי, או נותנים ל-LLM לנווט לבד (ראו CALL_AGENT.md שיפור #2).

export interface IvrDepartment {
  key: string;   // "support" | "sales" | "billing" | "cancel" ...
  name: string;  // תצוגה בעברית
  dtmf: string;  // רצף ההקשות להגעה למחלקה
}

export interface IvrCompany {
  id: string;
  name: string;
  category: string;
  phone: string;        // E.164, למשל +97237654321
  hours?: string;
  departments: IvrDepartment[];
  dtmf?: string;        // ברירת מחדל לשירות לקוחות אם לא נבחרה מחלקה
  notes?: string;
}

// דוגמאות (מספרים הם מצייני-מקום להדגמה - יש לאמת/לעדכן מספרים אמיתיים).
export const IVR_DB: IvrCompany[] = [
  {
    id: "bezeq",
    name: "בזק",
    category: "תקשורת",
    phone: "+972501000000",
    hours: "א'-ה' 08:00-20:00",
    departments: [
      { key: "support", name: "תמיכה טכנית", dtmf: "wwww1www2" },
      { key: "billing", name: "חשבונות / גבייה", dtmf: "wwww1www3" },
      { key: "cancel", name: "ביטולים / נטישה", dtmf: "wwww1www4" },
    ],
    dtmf: "wwww1www1",
    notes: "מבקש לעיתים מספר טלפון של הקו ואז #",
  },
  {
    id: "hot",
    name: "HOT",
    category: "תקשורת",
    phone: "+972502000000",
    departments: [
      { key: "support", name: "תמיכה", dtmf: "wwww2www1" },
      { key: "billing", name: "גבייה", dtmf: "wwww2www2" },
    ],
    dtmf: "wwww2",
  },
  {
    id: "clalit",
    name: "כללית",
    category: "קופות חולים",
    phone: "+972503000000",
    departments: [
      { key: "appointments", name: "זימון תורים", dtmf: "wwww1" },
      { key: "pharmacy", name: "בית מרקחת", dtmf: "wwww3" },
    ],
    dtmf: "wwww1",
    notes: "מבקש ת\"ז ואז #",
  },
];

export function findCompany(q: string): IvrCompany | null {
  const s = (q || "").trim().toLowerCase();
  if (!s) return null;
  return (
    IVR_DB.find((c) => c.id.toLowerCase() === s) ||
    IVR_DB.find((c) => c.name.toLowerCase() === s) ||
    IVR_DB.find((c) => c.name.toLowerCase().includes(s) || s.includes(c.name.toLowerCase())) ||
    null
  );
}

// בוחר את רצף ההקשות לפי מחלקה מבוקשת (לפי key או התאמת שם חלקית), אחרת
// ברירת המחדל של החברה, אחרת רצף ריק (בלי ניווט).
export function dtmfForDepartment(company: IvrCompany, dept: string): string {
  const d = (dept || "").trim().toLowerCase();
  if (d) {
    const byKey = company.departments.find((x) => x.key.toLowerCase() === d);
    if (byKey) return byKey.dtmf;
    const byName = company.departments.find(
      (x) => x.name.toLowerCase().includes(d) || d.includes(x.name.toLowerCase())
    );
    if (byName) return byName.dtmf;
  }
  return company.dtmf || "";
}

export function listCompanies(category?: string): IvrCompany[] {
  const c = (category || "").trim().toLowerCase();
  if (!c) return IVR_DB;
  return IVR_DB.filter((x) => x.category.toLowerCase().includes(c));
}
