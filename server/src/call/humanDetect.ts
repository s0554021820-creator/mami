// זיהוי נציג אנושי בזמן אמת (שלב מתקדם, דרך Twilio Media Streams).
//
// שני מצבים:
//  1) MVP: לא משתמשים בזה כלל. מסתמכים על Twilio AMD (זיהוי בתחילת השיחה) +
//     חיבור מוקדם ל-conference, כך שהמשתמש שומע את התור בעצמו ועונה לנציג.
//  2) מתקדם: מאזינים לזרם האודיו מהמוקד ומבדילים בין מוזיקת המתנה/הקלטה לבין
//     דיבור חי של נציג ("שלום, מדבר...") - ואז מחברים את המשתמש.
//
// כאן יש היוריסטיקה קלה (אנרגיה/שונות) כנקודת פתיחה. שדרוג: תמלול זורם
// (Deepgram/Whisper) + LLM קטן שמחליט "זה נציג חי?" לפי התוכן.

export interface DetectState {
  frames: number;
  speechFrames: number;
  lastEnergies: number[];
}

export function newDetectState(): DetectState {
  return { frames: 0, speechFrames: 0, lastEnergies: [] };
}

// Twilio Media Streams שולח אודיו mu-law (PCMU) base64, 8kHz. מפענחים ל-PCM
// ומודדים אנרגיה. מוזיקה/טון המתנה נוטים לאנרגיה יציבה ומחזורית; דיבור חי -
// לסירוגין (פסקאות שקט בין מילים) ולשונות גבוהה יותר.
const MULAW_BIAS = 0x84;
function mulawToLinear(u: number): number {
  u = ~u & 0xff;
  const sign = u & 0x80;
  const exp = (u >> 4) & 0x07;
  const mant = u & 0x0f;
  let sample = ((mant << 3) + MULAW_BIAS) << exp;
  sample -= MULAW_BIAS;
  return sign ? -sample : sample;
}

export function frameEnergy(payloadB64: string): number {
  try {
    const bin = atob(payloadB64);
    let sum = 0;
    for (let i = 0; i < bin.length; i++) {
      const s = mulawToLinear(bin.charCodeAt(i)) / 32768;
      sum += s * s;
    }
    return bin.length ? Math.sqrt(sum / bin.length) : 0;
  } catch {
    return 0;
  }
}

// מחזיר true כשנראה שנציג אנושי מדבר: רצף של מסגרות עם אנרגיה מתחלפת (דיבור),
// להבדיל מאנרגיה יציבה (מוזיקה/טון) או שקט. היוריסטיקה שמרנית - לצמצם התרעות שווא.
export function feedFrame(st: DetectState, energy: number): boolean {
  st.frames++;
  st.lastEnergies.push(energy);
  if (st.lastEnergies.length > 50) st.lastEnergies.shift();
  const SPEECH_MIN = 0.02;
  if (energy > SPEECH_MIN) st.speechFrames++;
  if (st.lastEnergies.length < 40) return false;
  // שונות גבוהה + נוכחות דיבור משמעותית => סביר שזה דיבור חי.
  const mean = st.lastEnergies.reduce((a, b) => a + b, 0) / st.lastEnergies.length;
  const variance =
    st.lastEnergies.reduce((a, b) => a + (b - mean) * (b - mean), 0) / st.lastEnergies.length;
  const activeRatio = st.speechFrames / st.frames;
  return variance > 0.0008 && activeRatio > 0.25 && mean > SPEECH_MIN;
}
