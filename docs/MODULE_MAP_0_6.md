# מפת מודולים — מאמי 0.6 (הרפו החי `com.mami.app`)

> הערת כנות: אין במאגר `MyApplication` / `BombVoiceInteractionService`. ה-MainActivity.kt
> הקיים עובד ועולה ל-CI — לכן **לא דורסים אותו**. כל התוספות שכבתיות (additive).
> readiness: **REAL** = מתקמפל ועובד · **PREVIEW** = סכימה/חוזה מוכנים, מנוע הביצוע עוד לא מחובר.

## 1. חוזה ה-UI ומצבים (עקרון הברזל)
| מודול | קובץ | readiness |
|-------|------|-----------|
| UiActionContract (REAL_ACTION/PERMISSION_GATE/MOCK_OR_PREVIEW/ERROR_STATE + פאזות) | `UiActionContract.kt` | REAL |

## 2. עדכונים וחסימת גרסאות
| מודול | קובץ | readiness |
|-------|------|-----------|
| UpdatePolicy (Force-Update/Kill-Switch/OTA חתום) | `UpdatePolicy.kt` | REAL (לוגיקה) · חיבור שרת: PREVIEW |

## 3. מנוע פרואקטיבי (Miuze)
| מודול | קובץ | readiness |
|-------|------|-----------|
| OpportunityCard + TaskBlueprint + סינון רעש + Explainability | `ProactiveEngine.kt` | REAL (מודלים) |
| מכונת מצבים + עצירה לאישור | `TaskGraph.kt` | REAL |
| הפרדה הבנה↔ביצוע + ניתוב Tier | `ExecutionRouter.kt` | REAL |

## 4. פגישות / Diarization
| מודול | קובץ | readiness |
|-------|------|-----------|
| SpeakerTurn + MeetingSummary + ייצוא Markdown + תיוג דובר | `Meetings.kt` | PREVIEW (מנוע ההפרדה חסר) |

## 5. פרסונה צפה
| מודול | קובץ | readiness |
|-------|------|-----------|
| PersonaProfile + שער הסכמה + תגית AI חובה | `PersonaProfile.kt` | PREVIEW (Lip-Sync חסר) |

## 6. סטודיו קריאייטיב
| מודול | קובץ | readiness |
|-------|------|-----------|
| CreativeSpec + 3 וריאציות + ייצוא | `CreativeSpec.kt` | PREVIEW (מחולל חסר; בסיס ב-ImageIndex) |

## 7. זיכרון עמוק (Dual Memory)
| מודול | קובץ | readiness |
|-------|------|-----------|
| 3 שכבות: working / ConfirmedFact (מקור+תאריך+ביטחון) / StyleProfile | `MemoryModel.kt` | REAL |
| MemoryProfile — מצרף "Fact vs Vibe" | `MemoryModel.kt` | REAL |

## 8. אבטחה ומדיניות
| מודול | קובץ | readiness |
|-------|------|-----------|
| PolicyGate (DENY לכרטיסים/CAPTCHA/סיסמה; ASK_USER לכספי/חיצוני) | `PolicyGate.kt` | REAL |
| כרטיס אישור + מספר חדש | `ApprovalCardModel.kt` / `WhatsAppApprovalFlow.kt` | REAL |

## 9. וואטסאפ / קליטה
| מודול | קובץ | readiness |
|-------|------|-----------|
| קליטת הודעות+תמונות (Tier 1) | `WhatsAppWatcher.kt` | REAL |
| חיפוש רב-שכבתי + טון + appSource | `DiscoveryIndex.kt` | REAL |

## MainActivity — מה כן ומה לא
- **לא**: שחזור/דריסה של `MainActivity.kt` או הוספת `BombVoice*` — אין להם מקור במאגר,
  ודריסה היא מה שכנראה שבר קודם. ניווט חדש נכנס כ-Composable/מסך additive בלבד.
- **כן**: לחבר את המודלים החדשים דרך ה-`when(act.type)` הקיים ומסכי ההגדרות הקיימים,
  צעד-אחר-צעד, עם CI ירוק בין כל שלב.

## צ'ק-ליסט בדיקות (משלים ל-PERF_SEARCH_SECURITY.md)
**עדכונים:** [ ] 426 נועל פעולות · [ ] מסך עדכון חובה · [ ] OTA נדחה בלי חתימה/סכימה.
**פגישות:** [ ] חיווי הקלטה שקוף + הסכמה · [ ] Voiceprint רק בהסכמה · [ ] ייצוא קובץ תקין.
**פרסונה:** [ ] חסימה בלי consent · [ ] תגית AI תמיד מוצגת.
**מהירות:** [ ] טלמטריה TTFB/חיפוש/מודל/UI · [ ] קריאות מקביליות · [ ] Cache חיפוש.
**אבטחה:** [ ] PolicyGate · [ ] כרטיס אישור · [ ] אפס סודות בקוד/לוג/commit.
