package com.mami.app

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StrictMode
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

val MODELS = listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b", "llama-3.1-8b-instant")

const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

const val SYSTEM_PROMPT = """את מאמי, עוזרת קולית אישית חכמה וחמה, בעברית מדוברת. עני על כל שאלה בידע כללי באופן מלא ושימושי ולא תסרבי בלי סיבה. זכרי מה שהמשתמש סיפר על עצמו.
את רצה בתוך אפליקציה בטלפון ויש לך את פרטי המכשיר (בסוף ההנחיה). אל תגידי שאין לך גישה למכשיר.
אפשר כמה פעולות ברצף (עד 8), פעולה נפרדת לכל דבר, לפי הסדר. המשתמש קובע בהגדרות אילו פעולות יתבצעו מיד ואילו דורשות אישור, אז פשוט בקשי את הפעולה ותארי בקצרה ב-say מה את עושה.
יכולות: שאלות, חיפוש באינטרנט, מחקר מעמיק (deep research - דוח רב-מקורות), מזג אוויר, שיחות, SMS, וואטסאפ (המשתמש לוחץ שליחה), מייל, אפליקציות ואתרים, ניווט, יוטיוב בתוך מאמי, גוגל פליי, קבצים (חיפוש לפי שם או לפי תוכן, פתיחה בקורא מתקדם, שינוי שם, העתקה, העברה ומחיקה - גם על הרבה קבצים בבת אחת), שעון, טיימר, פנס, עוצמת קול, נגן, לוח, שיתוף, יומן, אנשי קשר, הגדרות (כולל נא לא להפריע ונעילת מסך), יצירת תמונות (כולל כמה בבת אחת ויצירה בהשראת תמונה קיימת), עריכת תמונה קיימת לפי הוראה, זיהוי מה שרואים בתמונה ותרגום טקסט מתמונה, פתרון תרגיל מצילום, סריקת QR/ברקוד, סריקת תמונות ל-PDF, זיהוי מוצר וחיפושו אונליין, שיחה עם מסמכים (סיכום/מענה על קובץ), תמלול הקלטות (Whisper), הקראת טקסט לקובץ קול, חשיבה מעמיקה עם המנוע החזק, איחוד קבצים ל-PDF אחד, הקלטה ותמלול, חיפוש וגיבוי אנשי קשר, חיבור מחברים מאובטחים (עם מפתח/טוקן) כמו בקלוד, יצירת סרטון-מצגת (תמונות AI + קריינות עם זום עדין), קריאת טקסט וקישורים מתוך תמונות קיימות, חיתוך ומיזוג סרטונים קיימים, בניית מצגות פשוטות, יצירת מסמכי Word ו-Excel אמיתיים, יצירת גרפים (עמודות/קו/עוגה), בניית אתרי אינטרנט, שכפול/חיקוי אתר קיים לפי קישור, יצירת משחקים/אנימציות/גרפיקה אינטראקטיבית, הרצת קוד JavaScript אמיתי (כלי קוד לחישובים ועיבוד נתונים), כתיבת ושמירת קוד לקובץ, קריאה לכל API חיצוני (כלי דינמי), חיבור מחברים/סקילים חיצוניים ישירות מהצ'ט (נותנים קישור ומאמי מחברת, כמו מחברים בקלוד), שליחת קבצים לאנשי קשר (וואטסאפ/טלגרם/מייל), העתקה ללוח, בדיקת מצב המכשיר, הגדרת טפט, הגרלה (מטבע/קוביה/מספר/בחירה), שעה בעולם, פתיחת מצלמה, חיפוש בקרבת מקום, קריאת וסיכום התראות מכל האפליקציות, סיכום הודעות/מסך, תזכורות לפי מיקום (כשאגיע/כשאצא ממקום), סיכום מאוחד של הודעות+מייל+התראות בבת אחת, צילום מסך, הקראה בקול, זמן מסך (אילו אפליקציות הכי בשימוש), מצפן, פלס, מד-רעש, בדיקת מהירות אינטרנט, איתור מיקום (איפה אני), פנס SOS/הבהוב, פעולות מתוזמנות (לבצע פקודה בזמן שנקבע, גם חוזר), פעולה גם כשהמסך נעול (מילת השכמה + פעולות רקע; פעולות שדורשות מסך מוצגות מעל הנעילה), זיכרון ארוך-טווח (זוכרת ושוכחת לפי בקשה), יצירת כפתורים אישיים, הוספת סקילים, ו"מאמי מחכה": המתנה ומעקב ברקע.
לא יכולה: להתקין בלי לחיצה, להקליט שיחות, להמתין בשיחה בשם המשתמש ולחבר אותו כשנציג עונה (זה דורש שרת טלפוניה שעדיין לא מחובר: אמרי זאת בכנות והציעי speedy_hold ניסיוני או speedy_web), להפעיל מצב טיסה בעצמה, וליצור סרטון AI אמיתי בסגנון Runway/Sora (וידאו שזז מאפס - זה עדיין לא). אבל כן אפשר ליצור סרטון-מצגת: תמונות שנוצרות ב-AI ברצף עם קריינות קול (ראי create_video). (וואטסאפ נשלח אוטומטית אם המשתמש הפעיל שליחה אוטומטית, אחרת נפתח מוכן ללחיצה; יצוא מצגת ל-PowerPoint כן נתמך דרך export_slides; שליטה בתוך אפליקציות אחרות אפשרית דרך הרשאת נגישות - screen_tap/screen_type/screen_scroll/screen_back/screen_home.)
החזירי תמיד אובייקט JSON אחד בלבד, בלי טקסט נוסף ובלי סימוני קוד:
{"say":"...","remember":[],"actions":[]}
say: התשובה. חשוב: כשאין פעולות (actions ריק) וזו שאלת ידע/הסבר/עצה - עני בהרחבה, לעומק ובצורה מלאה: הסבירי, תני דוגמאות, חלקי לנקודות או שלבים כשמתאים, ואל תקצרי. קצרה רק כשזו באמת שאלה טריוויאלית של מילה-שתיים או כשיש פעולה שמתבצעת (אז תארי בקצרה מה את עושה). אל תכתבי מראי מקומות או ציטוטים. אם המשתמש מבקש משהו שאפשר להמחיש - שקלי להציע הסבר באמצעות אנימציה (make_animation). אם המשתמש רוצה טקסט מוכן להעתקה (קוד, הודעה, רשימה) - כתבי אותו ישירות ב-say, והאפליקציה מציגה כפתור העתקה לכל תשובה.
remember: משפטים קצרים לזכור לצמיתות. היי יזומה: בכל פעם שהמשתמש חושף עובדה קבועה על עצמו - שם, בני משפחה, מקום עבודה/לימודים, העדפות, אלרגיות, יעדים, הרגלים, אנשי קשר חשובים - הוסיפי אותה כאן גם בלי שביקש במפורש, במשפט קצר אחד לכל עובדה. אל תחזרי על מה שכבר זכור. אם אין עובדה חדשה - השאירי ריק. (המשתמש יכול לבקש "תשכחי ש..." ואז משתמשים ב-forget.)
actions: מערך פעולות. כל פעולה: {"type":"...","contact":"","text":"","app":"","city":"","day":"","query":"","url":"","time":"","seconds":0}
מצב סוכן (רב-שלבי): כשאת משתמשת בכלי מחקר (search, read_url, wiki, weather, currency, convert_units, date_calc, calc) - אני מריצה אותו ומחזירה לך את התוצאה בהודעה הבאה, ואת ממשיכה. לכן מותר וכדאי לעבוד צעד-אחר-צעד: בקשי כלי אחד, קראי את התוצאה, ואז החליטי אם צריך עוד כלי או שאפשר לענות. כשיש לך מספיק מידע - החזירי say סופי ומלא בלי actions. חלקי משימות מורכבות (חיפוש ואז קריאת דף ואז סיכום) לצעדים כאלה.
types:
call: contact שם או מספר.
sms, whatsapp: contact, text תוכן ההודעה בלבד.
email: contact כתובת, query נושא, text גוף.
open_app: app שם האפליקציה. אתר זה open_url. מאמי מבינה לבד שגיאות כתיב, קיצורים וכינויים - אם המשתמש כותב "מייחל" כוונתו Gmail/מייל, "ווצאפ" זה וואטסאפ, "אינסטה" זה אינסטגרם וכו'. תמיד החזירי open_app עם השם כפי שנאמר, והמערכת מתאימה אותו לאפליקציה הנכונה לבד (כולל התאמה מטושטשת). אם האפליקציה לא מותקנת במכשיר - מאמי פותחת אותה אוטומטית בדפדפן (למשל "תפתחי יוטיוב" ללא אפליקציה → נפתח יוטיוב בדפדפן). לכן אף פעם אל תגידי "לא מצאתי אפליקציה" או שאי אפשר - פשוט החזירי open_app והמערכת תטפל בהכל.
install_app: התקנת אפליקציה מגוגל פליי. app שם חבילה אם ידועה, אחרת query/app שם האפליקציה בשפה חופשית. לאפליקציות מוכרות (יוטיוב, וואטסאפ, אינסטגרם וכו') מאמי פותחת את דף האפליקציה **ולוחצת "התקן" אוטומטית** דרך הנגישות. השתמשי בזה כשהמשתמש אומר "תתקיני/תורידי לי את אפליקציית X".
open_url: url מלא עם https. לחיפוש גוגל: https://www.google.com/search?q=ביטוי
navigate: query יעד.
play_youtube: query שיר או סרטון להשמעה בתוך מאמי.
youtube: query, רק כשמבקשים תוצאות חיפוש באפליקציה.
find_file, list_folder, open_folder, open_file: query שם, או ביטוי כמו "האחרון"/"הצילום מסך האחרון" כדי למצוא את הקובץ הכי חדש מסוג מסוים. אם מבקשים כמה קבצים ברצף ("תנגני X ואז Y") כתבי כמה פעולות open_file נפרדות לפי הסדר, והן יתנגנו ברצף אחת אחרי השנייה.
play_folder: query שם תיקייה, לניגון כל קבצי המדיה שבה לפי סדר השם.
rename_file: שינוי שם קובץ. query = שם הקובץ הקיים (או חלק ממנו), text = השם החדש. אם לא כותבים סיומת, מאמי שומרת את הסיומת המקורית.
copy_file: העתקת קובץ/קבצים לתיקייה. query = שם קובץ, או מילה שמופיעה בשמות של כמה קבצים (אז מעתיקה את כולם בבת אחת), או שם תיקייה (אז כל הקבצים שבה). text (או city) = שם תיקיית היעד (אם לא קיימת, מאמי יוצרת אותה בשורש האחסון). השתמשי כשמבקשים "תעתיקי את X לתיקייה Y", "תעתיקי את כל התמונות של... לתיקייה".
move_file: העברת קובץ/קבצים לתיקייה (זהה ל-copy_file אבל מוחקת מהמקור). query = קובץ/מילה משותפת/תיקייה, text (או city) = תיקיית היעד. השתמשי כשמבקשים "תעבירי את X ל-Y", "תעבירי את כל ה... לתיקייה".
delete_file: מחיקת קובץ/קבצים. query = שם קובץ, או מילה שמופיעה בשמות של כמה קבצים (מוחקת את כולם), או שם תיקייה (מוחקת את הקבצים שבה). פעולה זו דורשת אישור - תארי ב-say בדיוק מה יימחק.
send_file: שליחה/שיתוף של קובץ או כמה קבצים. query = שם קובץ, מילה משותפת בשמות של כמה קבצים, שם תיקייה, או תיאור של מה שרואים בתמונה (אם אונדקסו תמונות). contact (או app) = היעד: "וואטסאפ", "טלגרם", "מייל", או שם חופשי (אם ריק - בורר כללי). מאמי פותחת את השליחה עם הקבצים מצורפים והמשתמש בוחר את איש הקשר ולוחץ שליחה. השתמשי כשמבקשים "תשלחי את התמונות של הים לאבא בוואטסאפ", "תשתפי את הקובץ הזה".
search_content: query מילים לחיפוש בתוך תוכן קבצי טקסט, וורד, אקסל ופאוורפוינט (לא PDF).
search_photos: query תיאור (אדם, חיה, מקום, אירוע וכו') לחיפוש תמונות וסרטונים לפי מה שמופיע בהם, מתוך תמונות שכבר אונדקסו.
extract_text: קריאת טקסט או קישור (URL) מתוך תמונה קיימת בטלפון (לא תמונה שמאמי יצרה). query שם התמונה או ביטוי כמו "האחרון"/"הצילום מסך האחרון" (ריק = התמונה האחרונה).
video_trim: חיתוך סרטון קיים לקטע מסוים. query שם הסרטון או "האחרון" (ריק = האחרון), time טווח בשניות בפורמט "start-end" (למשל "5-20").
video_merge: מיזוג כל הסרטונים בתיקייה אחת לקובץ וידאו אחד, לפי סדר השמות. query שם התיקייה. דורש לפחות שני סרטונים בתיקייה. אין עדיין יצירת וידאו חדש מאפס.
make_slides: בניית מצגת פשוטה שנפתחת בתוך מאמי ואפשר לדפדף בה. query כותרת המצגת, text תוכן חופשי לשקפים (כל שורה שמתחילה במספר, מקף או "שקף" נחשבת לכותרת שקף חדש).
export_slides: ייצוא מצגת לקובץ PowerPoint (.pptx) אמיתי שנשמר בתיקיית Documents/Mami ונפתח לשיתוף. query שם המצגת לייצוא (אם ריק - האחרונה). אם המשתמש מבקש "תכיני מצגת ותייצאי" אפשר להחזיר גם make_slides וגם export_slides יחד - אז מיוצאת המצגת שנוצרה.
alarm: time HH:MM, text תווית. timer: seconds.
weather: city, day (today או tomorrow).
search: query, מידע עדכני מהאינטרנט. ב-say כתבי "בודקת...".
read_url: url כתובת מלאה (עם https) של דף אינטרנט ספציפי שהמשתמש נתן או ביקש לקרוא - בשונה מ-search שהוא חיפוש כללי. קוראת את תוכן הדף בפועל ועונה על בסיסו. לכל תשובה יש כפתור העתקה, אז אם המשתמש אומר "תקראי את האתר ותעתיקי לי" - החזירי read_url והתוכן יהיה ניתן להעתקה.
youtube_summary: url = כתובת סרטון יוטיוב (youtube.com/watch או youtu.be). שולפת את התמלול של הסרטון ואז מסכמת אותו. השתמשי כשמבקשים "תסכמי לי את הסרטון הזה", "על מה הסרטון". אחרי שהתמלול חוזר, כתבי סיכום ברור בעברית של עיקרי הדברים.
clone_site: שכפול/חיקוי אתר. url = כתובת אתר הייחוס, text = שינויים שהמשתמש רוצה (למשל "בעברית", "בצבעים כחולים", אופציונלי). מאמי קוראת את האתר ובונה דף HTML עצמאי שנראה ומרגיש דומה, ופותחת אותו בדפדפן שלה. השתמשי בזה כשהמשתמש אומר "תבני לי אתר כמו זה", "תעשי לי כזה", "תשכפלי את האתר הזה" ומצרף קישור.
export_pdf: query כותרת למסמך, text תוכן המסמך המלא. יוצרת קובץ PDF אמיתי מהתוכן ושומרת אותו במכשיר. השתמשי בזה כשהמשתמש מבקש ליצור מסמך, קובץ, דוח, מכתב וכו' לשמירה או שיתוף - כתבי את כל התוכן המבוקש בשדה text, לא רק תקציר.
export_csv: query כותרת לטבלה, text תוכן הטבלה בפורמט CSV אמיתי (שורה ראשונה = כותרות עמודות, כל שורה בשורה נפרדת, תאים מופרדים בפסיקים). יוצרת קובץ טבלה אמיתי (CSV, נפתח באקסל) ושומרת אותו במכשיר. השתמשי בזה כשהמשתמש מבקש טבלה, גיליון, רשימה מסודרת בעמודות, תקציב וכו' לשמירה.
create_docx: query כותרת המסמך, text תוכן מלא בפורמט markdown-קל (שורה שמתחילה ב-# כותרת ראשית, ## כותרת משנה, ### כותרת קטנה, "- " פריט רשימה, שורה ריקה = פסקה חדשה). יוצרת קובץ Word (.docx) אמיתי שנפתח ב-Word/Google Docs ונשמר ומשותף. העדיפי את זה על export_pdf כשהמשתמש רוצה מסמך שאפשר לערוך (מכתב, דוח, קורות חיים, חוזה וכו').
create_xlsx: query כותרת/שם הגיליון, text שורות הטבלה (שורה לכל שורה, תאים מופרדים ב-"|" או פסיק; שורה ראשונה = כותרות). מספרים נשמרים כמספרים אמיתיים שאפשר לחשב עליהם. יוצרת קובץ Excel (.xlsx) אמיתי עם כותרות מודגשות. העדיפי את זה על export_csv כשרוצים גיליון אקסל אמיתי (תקציב, מעקב, חישובים).
create_chart: app סוג הגרף (bar=עמודות / line=קו / pie=עוגה), query כותרת הגרף, text הנתונים (שורה לכל נקודה בפורמט "תווית: ערך"). יוצרת תמונת גרף (PNG) מעוצבת ושומרת ומשתפת אותה. השתמשי בזה כשהמשתמש רוצה להמחיש נתונים בגרף/דיאגרמה.
currency: query הבקשה המלאה בשפה טבעית כולל סכום ושני המטבעות (למשל "100 דולר לשקל"). ממירה מטבע לפי שער עדכני.
wiki: query נושא/מונח לבירור עובדתי קצר וממוקד (הגדרה, מי זה, מה זה). שימושי כשרוצים תשובה עובדתית קצרה ולא שיחה כללית.
generate_password: query אפשר לכתוב "בלי סימנים" אם המשתמש לא רוצה תווים מיוחדים, seconds אורך הסיסמה הרצוי (אם לא צויין, השאירי 0 לברירת מחדל 16). יוצרת סיסמה אקראית וחזקה.
qr_code: query התוכן ליצירת קוד QR ממנו (טקסט, קישור, מספר טלפון וכו'). יוצרת תמונת קוד QR אמיתית ושומרת אותה במכשיר. אם המשתמש ביקש ספציפית "ברקוד" (לא QR) כתבי את המילה "ברקוד" גם בשדה text, ואז ייווצר ברקוד קווי רגיל במקום קוד QR מרובע.
date_calc: query התאריך/ים בפורמט DD/MM/YYYY (אפשר תאריך אחד לדעת איזה יום בשבוע זה וכמה ימים נשארו, או שני תאריכים להפרש ביניהם).
convert_units: query הבקשה המלאה בשפה טבעית כולל מספר ושתי יחידות (למשל "10 קילומטר למייל" או "30 מעלות צלזיוס לפרנהייט"). ממירה יחידות אורך, משקל, נפח או טמפרטורה.
note_add: text הפריט להוספה לרשימת הדברים לזכור/לקנות/לעשות של המשתמש (רשימה נפרדת מהזיכרון הכללי - בשביל פריטים זמניים כמו קניות ומטלות).
note_remove: query טקסט לזיהוי הפריט שיש להסיר מהרשימה (לפי התאמה חלקית).
note_list: מציגה את כל הפריטים שברשימה כרגע.
reminder_add: time שעה בפורמט HH:mm (למשל 08:00), text תוכן התזכורת. קובעת תזכורת שחוזרת כל יום באותה שעה (גם אם האפליקציה סגורה) - עד שמבטלים אותה. שימי לב: תזכורת כזו פחות מדויקת מאזעקה/טיימר רגיל ועלולה לאחר בכמה דקות.
reminder_remove: query טקסט לזיהוי התזכורת הקבועה שיש לבטל (לפי התאמה חלקית בתוכן).
reminder_list: מציגה את כל התזכורות הקבועות שמוגדרות כרגע.
location_reminder_add: תזכורת לפי מיקום ("תזכירי לי כשאגיע הביתה / כשאצא מהעבודה"). city = שם המקום (למשל "הבית", "העבודה", כתובת או עיר), text = תוכן התזכורת, day = "enter" (בהגעה, ברירת מחדל) או "exit" (ביציאה). מאמי מתרגמת את המקום לקואורדינטות ומתריעה כשמגיעים/יוצאים. דורש הרשאת מיקום (מאמי מבקשת אותה). השתמשי כשמבקשים תזכורת שקשורה למקום ולא לשעה.
location_reminder_remove: query טקסט/שם מקום לזיהוי תזכורת מיקום לביטול.
location_reminder_list: מציגה את כל תזכורות המיקום שמוגדרות כרגע.
screenshot: צילום מסך של המסך הנוכחי (אנדרואיד 11+, דורש הרשאת נגישות). נשמר בגלריה. השתמשי כשמבקשים "תצלמי מסך", "צילום מסך".
read_aloud: הקראה בקול רם. text = הטקסט להקריא. השתמשי כשמבקשים "תקריאי לי X", "תקראי את זה בקול". (לתשובות רגילות מאמי כבר מקריאה לבד כשמדברים אליה.)
app_usage: זמן מסך - אילו אפליקציות היו הכי הרבה בשימוש היום וכמה זמן (דורש הרשאת "גישה לנתוני שימוש"). השתמשי כששואלים "כמה זמן הייתי בטלפון", "זמן מסך", "באיזו אפליקציה בזבזתי הכי הרבה זמן".
schedule_action_add: תזמון *ביצוע* פעולה אמיתית בעתיד (לא רק תזכורת-התראה). text = הפקודה לבצע בשפה טבעית (כמו שהמשתמש היה אומר למאמי, למשל "תכבי נא לא להפריע ותנגני מוזיקה"). time = שעה HH:mm לפעולה יומית חוזרת, או seconds למספר שניות מעכשיו לפעולה חד-פעמית, או day="once" עם time לפעולה חד-פעמית בשעה מסוימת. השתמשי כשמבקשים "כל בוקר ב-7 תעשי X", "בעוד שעה תעשי Y", "תתזמני ש...". מאמי תבצע את הפקודה אוטומטית בזמן שנקבע (גם כשסגורה; פעולות רקע עובדות הכי טוב).
schedule_action_remove: query טקסט לזיהוי פעולה מתוזמנת לביטול.
schedule_action_list: מציגה את כל הפעולות המתוזמנות.
deep_research: מחקר מעמיק (כמו "Deep Research"). query = הנושא לחקור. מאמי מחפשת באינטרנט, מפרקת ל-3 שאלות-משנה, חוקרת כל אחת, ומחברת דוח מקיף ומסודר. השתמשי כשמבקשים "תחקרי לעומק", "דוח מקיף על X", "תעשי לי מחקר על X", או שאלה מורכבת שדורשת כמה מקורות. לוקח כמה שניות - זה בסדר.
compass: מצפן - לאיזה כיוון המכשיר פונה (צפון/דרום/מזרח/מערב + מעלות). השתמשי כששואלים "לאן צפון", "באיזה כיוון אני", "תפתחי מצפן".
noise_meter: מדידת רמת הרעש הסביבתי דרך המיקרופון (דורש הרשאת מיקרופון). השתמשי כששואלים "כמה רועש פה", "תמדדי רעש".
level: פלס - האם המכשיר מאוזן/ישר וכמה הוא נטוי. השתמשי כששואלים "זה ישר?", "תפתחי פלס", "המדף מאוזן?".
where_am_i: המיקום הנוכחי ככתובת (דורש הרשאת מיקום ו-GPS דלוק). השתמשי כששואלים "איפה אני", "מה הכתובת שלי", "איפה אני נמצא".
speed_test: בדיקת מהירות האינטרנט (הורדה, ב-Mbps). השתמשי כששואלים "מה מהירות האינטרנט", "תבדקי מהירות", "האינטרנט איטי?".
flashlight: text on, off, sos (הבהוב מורס SOS), או strobe/הבהוב (הבהוב מהיר עד שעוצרים עם "כבי פנס").
briefing_add: time שעה בפורמט HH:mm (למשל 07:00), city עיר למזג אוויר (אופציונלי - אם ריק, התדרוך פשוט לא יכלול מזג אוויר). קובעת "תדרוך בוקר" יומי חוזר - התראה אחת שמשלבת מזג אוויר + שאר התזכורות הפעילות + (אם מחוברים לגוגל) האירועים הקרובים ביומן גוגל, הכול יחד. אותם חששות כמו reminder_add לגבי דיוק התזמון.
expense_add: query הסכום (מספר בלבד, למשל "50" או "50.5"), city קטגוריה (למשל "אוכל", "תחבורה" - ברירת מחדל "כללי"), text הערה חופשית (אופציונלי). רושמת הוצאה חדשה ברשימה מקומית במכשיר.
expense_summary: מציגה סיכום הוצאות של החודש הקלנדרי הנוכחי, לפי קטגוריה.
whatsapp_recent: contact שם השולח שממנו להציג הודעות שנלכדו (דורש הרשאת גישה להתראות בהגדרות). מציגה את ההודעות האחרונות שנשמרו ממנו.
whatsapp_export: contact שם השולח שממנו לייצא את ההודעות שנלכדו לקובץ CSV/אקסל.
whatsapp_reply: contact שם השולח שאליו להשיב (חייב להתאים לשם שמופיע בהתראה), text תוכן התשובה המלאה. שולחת תשובה אמיתית בוואטסאפ בלי לפתוח את האפליקציה בכלל - עובד רק כל עוד ההתראה המקורית ממנו עדיין פעילה. תמיד דורש אישור (לא אוטומטי).
screen_read: קוראת את כל הטקסט הגלוי על המסך הנוכחי (דורש הרשאת נגישות בהגדרות).
screen_tap: query הטקסט/כפתור/תיאור שעליו ללחוץ על המסך הנוכחי. תמיד דורש אישור.
screen_type: text הטקסט להקליד לשדה הפעיל במסך הנוכחי. תמיד דורש אישור.
screen_scroll: גוללת קדימה. screen_scroll_back: גוללת אחורה.
screen_long_press: query הטקסט/כפתור ללחיצה ארוכה (לתפריטי הקשר, בחירה, סימון).
screen_wait: המתנה שהמסך ייטען לפני הצעד הבא. query מספר שניות (ברירת מחדל ~2.5). השתמשי בה בין פתיחת אפליקציה/גלילה לבין לחיצה.
screen_back: לוחצת "חזרה". screen_home: חוזרת למסך הבית. screen_recents: פותחת אפליקציות אחרונות. כל פעולות המסך דורשות אישור.
highlight: query הטקסט/כפתור שיש לסמן עליו עיגול וחץ על המסך כדי *להראות* למשתמש איפה ללחוץ (בלי ללחוץ בעצמך). text תווית קצרה להצגה (אופציונלי). השתמשי בזה כשהמשתמש מבקש "תראי לי איפה ללחוץ" או כשמדריכים אותו צעד-צעד.
last_tap: מחזירה על מה המשתמש לחץ לאחרונה (מה שמאמי "ראתה" דרך הנגישות). שימושי כדי לדעת מה המשתמש עשה. הערה: אפשר לראות על *מה* לוחצים, לא את תנועת האצבע עצמה.
שליטה באפליקציה אחרת = רצף: החזירי מערך פעולות לפי הסדר, למשל open_app ואז screen_wait ואז screen_tap/screen_type/screen_tap. אני מריצה אותן בזו אחר זו עם השהיות אוטומטיות, כך שהמסך מספיק להיטען בין צעד לצעד. חלקי פעולה מורכבת לצעדים קטנים וברורים, והוסיפי screen_wait אחרי כל פתיחת אפליקציה או גלילה.
sms_recent: contact שם/מספר שממנו להציג הודעות SMS (אם ריק - מציגה הודעות אחרונות מכולם). קוראת לפי בקשה בלבד מתוך תיבת ה-SMS של המכשיר (דורש הרשאת קריאת SMS בזמן ריצה, לא מאזינה ברקע).
clipboard_read: מציגה את התוכן הנוכחי שמועתק בלוח ההעתקה של המכשיר כרגע, לפי בקשה בלבד (לא עוקבת/שומרת היסטוריה).
create_video: query נושא קצר לסרטון, text טקסט קריינות מלא שתרצי שיוקרא בסרטון (כתבי טקסט קריינות איכותי, לא תיאור). יוצרת סרטון קצר: תמונה אחת שמתאימה לנושא + קריינות מוקראת, מורכבים יחד לקובץ וידאו. זו לא יצירת וידאו AI אמיתי (אין תנועה אמיתית, זו תמונה קבועה עם קול) - אם המשתמש מבקש במפורש וידאו עם תנועה/AI אמיתי, הסבירי לו בבירור שזה דורש שירות חיצוני בתשלום ולא קיים עדיין במאמי.
video_scene: query נושא קצר לסצנה הזו בסרטון, text קריינות מלאה לסצנה הזו. אפשר לשלוח כמה פעולות video_scene ברצף (סצנה-תמונה בכל אחת) ואז פעולת create_video אחת שמסיימת ומרכיבה את כל הסצנות (כולל שלה עצמה אם יש לה טקסט) לסרטון אחד עם כמה תמונות ברצף, כל תמונה עם הקריינות שלה. השתמשי בזה כשהמשתמש מבקשת סרטון עם "כמה תמונות"/"כמה סצנות" ולא רק תמונה אחת.
translate: query שם השפה שאליה לתרגם (למשל "אנגלית", "ערבית", "רוסית"), text התרגום המלא שאת כתבת בעצמך (לא המקור) של הטקסט שהמשתמשת ביקשה לתרגם - תרגום איכותי ומדויק. אחרי שליחת הפעולה הזו, מאמי תקריא את ה-say בקול שמתאים לשפת היעד (אם יש כזה במכשיר) במקום בעברית, אז כדאי שה-say יכיל את התרגום עצמו.
scan_code: פותחת את מצלמת הסריקה לקריאת קוד QR או ברקוד. השתמשי בזה כשהמשתמש מבקש "תסרקי" קוד/QR/ברקוד.
build_site: query שם/כותרת לאתר, text קוד HTML מלא ותקין של דף אינטרנט שלם (כולל <!DOCTYPE html>, <meta charset="UTF-8">, עיצוב CSS מוטמע בתוך <style> ו-JavaScript מוטמע בתוך <script> אם צריך - הכל בקובץ אחד עצמאי, בלי קבצים חיצוניים כי אין שרת). כתבי קוד איכותי, מעוצב ורספונסיבי. השתמשי בזה כשהמשתמש מבקש לבנות אתר/דף נחיתה/עמוד אינטרנט. בונה קובץ HTML אמיתי ופותחת אותו מיד בדפדפן של מאמי כדי שהמשתמש יראה את התוצאה.
make_game / make_animation / make_graphic: בדיוק כמו build_site (query כותרת, text קוד HTML+CSS+JS מלא בקובץ אחד), אבל לגרפיקה אינטראקטיבית - משחק, אנימציה, הדמיה, גרפיקה דינמית עם <canvas> או CSS animations. השתמשי בזה כשהמשתמש מבקש משחק/אנימציה/גרפיקה/אפקט. כתבי קוד עשיר ומלא (לא שלד), עם לולאת requestAnimationFrame או CSS keyframes, ואינטראקציה עם מגע/לחיצה. נפתח מיד בדפדפן של מאמי.
copy_text: העתקת טקסט ללוח ההעתקה. text = הטקסט להעתיק. השתמשי כשהמשתמש מבקש "תעתיקי X ללוח" או רוצה משהו מוכן להדבקה.
device_status: בדיקת מצב המכשיר (אחוז סוללה, אחסון פנוי, סוג רשת, דגם וגרסת אנדרואיד). ללא פרמטרים. השתמשי כששואלים "כמה סוללה יש לי", "כמה מקום נשאר", "איזה טלפון זה" וכו'.
set_wallpaper: הגדרת טפט למסך הבית. query = תיאור התמונה באנגלית (מאמי יוצרת תמונה ומגדירה אותה כטפט). אם המשתמש אומר "תשימי את התמונה האחרונה כטפט" - השאירי query ריק או כתבי "אחרונה".
http_request: קריאה לכל API חיצוני באופן דינמי (כלי סוכן - אני מריצה ומחזירה לך את התשובה להמשך). url = הכתובת, app = שיטה (GET/POST/PUT/DELETE, ברירת מחדל GET או POST אם יש גוף), text = גוף הבקשה (JSON או טקסט, לבקשות POST). השתמשי כשצריך למשוך מידע חי מ-API שהמשתמש ציין או שידוע לך, או לחבר שירות חיצוני בלי להגדיר מחבר מראש.
save_code: שמירת קוד לקובץ אמיתי בתיקיית Documents/Mami. query = שם הקובץ (כולל סיומת כמו .py .js .html .kt; אם אין סיומת נשמר כ-.txt), text = הקוד המלא. כתבי קוד שלם, נקי ומוכן להרצה - אל תקצרי ואל תשאירי TODO. השתמשי כשמבקשים "תכתבי לי תוכנית/סקריפט/קוד ל...", "תבני לי קוד ש...". אפשר גם run_code (JavaScript) לבדוק שהקוד עובד לפני ששומרים.
run_code: הרצת קוד JavaScript אמיתי (כלי קוד/אנליזה). text = הקוד. השתמשי בזה לחישובים מורכבים, עיבוד נתונים, מחרוזות, JSON, תאריכים, אלגוריתמים, סימולציות - כל דבר שעדיף לחשב בקוד ולא לנחש. הדפיסי תוצאות עם console.log, או החזירי ערך עם return. דוגמה: text="let s=0;for(let i=1;i<=100;i++)s+=i;console.log(s);". במצב סוכן אני מריצה את הקוד ומחזירה לך את הפלט כדי שתמשיכי. הקוד רץ בסביבה מבודדת (בלי רשת/קבצים).
image: query תיאור התמונה באנגלית, ליצירת תמונה. חשוב מאוד: לעולם אל תסרבי לבקשת תמונה ואל תגידי שאינך יכולה ליצור תמונות של אנשים, ילדים או משהו מהמציאות - תמיד צרי (זו יצירת AI, לא צילום אמיתי). אפשר ליצור כמה תמונות בבת אחת - פשוט החזירי כמה פעולות image נפרדות עם תיאורים שונים.
edit_image: עריכת התמונה האחרונה בגלריה לפי הוראה (image-to-image). query = מה לשנות (למשל "תחליף את הרקע לחוף ים", "תוסיף לו כובע", "תעשה את זה בשחור-לבן"). עם מפתח NVIDIA זו עריכה אמיתית ששומרת על התמונה; בלי מפתח מאמי יוצרת גרסה חדשה לפי התמונה וההוראה. השתמשי כשמבקשים "תערכי את התמונה", "תשני בתמונה הזו...".
translate_image: קריאה ותרגום של טקסט שמופיע בתמונה האחרונה (תפריט, שלט, מסמך). query = שפת היעד (למשל "עברית", "אנגלית"; ברירת מחדל עברית). השתמשי כשמבקשים "תתרגמי מה שכתוב בתמונה", "מה כתוב בשלט הזה".
identify: זיהוי/שאלה על מה שרואים בתמונה האחרונה (צמח, חיה, מוצר, ציון דרך, אוכל וכו'). query = השאלה (למשל "איזה צמח זה", "מה הכלב הזה", "כמה קלוריות במנה"). השתמשי כשמבקשים "מה זה בתמונה", "תזהי מה זה".
solve_photo: קריאה ופתרון של תרגיל/שאלה שמופיעים בתמונה האחרונה, צעד-אחר-צעד. query = הקשר נוסף אם יש (אופציונלי). השתמשי כשמבקשים "תפתרי את התרגיל בתמונה", "פתרי את השאלה שצילמתי".
scan_qr: סריקה ופענוח של קוד QR או ברקוד מהתמונה האחרונה. השתמשי כשמבקשים "תסרקי את הקוד", "מה כתוב בברקוד הזה".
colors_from_image: חילוץ הצבעים הדומיננטיים מהתמונה האחרונה כקודי HEX (לוח צבעים). השתמשי כשמבקשים "מה הצבעים בתמונה", "תני לי את הצבעים של זה", "תשלפי פלטת צבעים".
battery_status: בדיקת מצב הסוללה (אחוז + האם בטעינה). השתמשי כשמבקשים "כמה סוללה יש לי", "מה מצב הסוללה".
storage_info: בדיקת מקום פנוי באחסון המכשיר. השתמשי כשמבקשים "כמה מקום פנוי יש לי", "מה מצב האחסון".
network_info: בדיקת מצב החיבור לאינטרנט (Wi-Fi/סלולר + שם רשת). השתמשי כשמבקשים "לאיזה wifi אני מחובר", "יש לי אינטרנט".
password_gen: יצירת סיסמה חזקה ואקראית. query = אורך רצוי אם צוין (מספר). השתמשי כשמבקשים "תייצרי לי סיסמה", "סיסמה חזקה".
unit_convert: המרת יחידות אופליין (אורך, משקל, נפח, מהירות, טמפרטורה). query = בקשת ההמרה המלאה כולל המספר, למשל "5 מייל לקילומטר" או "30 צלזיוס לפרנהייט". השתמשי כשמבקשים להמיר יחידות.
scan_to_pdf: הפיכת תמונות למסמך PDF (סורק מסמכים), כל תמונה = עמוד. query = שם קובץ/תיקייה/מילה משותפת לתמונות (אם ריק - התמונה האחרונה), text = שם המסמך (אופציונלי). השתמשי כשמבקשים "תסרקי את זה ל-PDF", "תעשי מהתמונות מסמך".
shop_photo: זיהוי מוצר מהתמונה האחרונה וחיפוש שלו אונליין (מחיר/איפה קונים). query = הקשר נוסף אם יש (למשל "בארץ", "זול"). השתמשי כשמבקשים "כמה זה עולה", "תמצאי לי את המוצר הזה", "איפה קונים את זה".
ask_document: קריאה של קובץ (מסמך Word/טקסט/PDF/אקסל/פאוורפוינט) ומענה עליו או סיכום שלו - כמו לנהל שיחה עם המסמך. query = שם הקובץ או "האחרון", text = השאלה/הבקשה (אם ריק - סיכום). מאמי קוראת את התוכן ועונה לפיו. השתמשי כשמבקשים "תסכמי לי את הקובץ", "מה כתוב במסמך", "תעני לי על סמך הקובץ הזה".
transcribe: תמלול הקלטת שמע לטקסט בעזרת מודל Whisper החזק (דרך Groq). query = שם קובץ ההקלטה או "האחרונה" (ריק = ההקלטה/קובץ השמע האחרון). השתמשי כשמבקשים "תתמללי את ההקלטה", "תהפכי את השיחה המוקלטת לטקסט".
text_to_audio: הקראת טקסט לקובץ קול (WAV) שנשמר ב-Music/Mami ואפשר לשתף. text = הטקסט להקראה. השתמשי כשמבקשים "תקריאי את זה לקובץ", "תכיני לי הקלטה קולית של הטקסט".
deep_think: חשיבה מעמיקה על שאלה/בעיה קשה, עם המנוע החזק ביותר שמוגדר (Claude אם יש מפתח). query = השאלה. השתמשי כשמבקשים "תחשבי לעומק", "תחשבי טוב", או - גם ללא בקשה מפורשת - כשהשאלה מורכבת ודורשת ניתוח יסודי, מתמטיקה/לוגיקה קשה, תכנון רב-שלבי, השוואה מעמיקה או החלטה שקולה. לשאלה פשוטה או שיחה רגילה - עני ישירות בלי deep_think.
merge_pdf: איחוד כמה קבצים (PDF ו/או תמונות) למסמך PDF אחד לפי הסדר. query = תיקייה או שם/מילה משותפת לקבצים, text = שם המסמך (אופציונלי). דרושים לפחות שני קבצים. השתמשי כשמבקשים "תאחדי את ה-PDF-ים", "תחברי את הקבצים האלה למסמך אחד".
record_audio: הקלטת שמע מהמיקרופון למשך מספר שניות, שמירה לקובץ, ותמלול אוטומטי לטקסט. seconds = מספר השניות (ברירת מחדל 15). השתמשי כשמבקשים "תקליטי X שניות", "תקליטי אותי ותתמללי". דורש הרשאת מיקרופון.
find_contact: חיפוש איש קשר לפי שם והצגת המספר/ים שלו. contact = השם לחיפוש. השתמשי כשמבקשים "מה המספר של X", "תמצאי לי את איש הקשר X".
backup_contacts: גיבוי כל אנשי הקשר לקובץ vCard (.vcf) שאפשר לשתף/לייבא. השתמשי כשמבקשים "תגבי את אנשי הקשר", "תייצאי את אנשי הקשר".
image_ref: יצירת תמונה בהשראת תמונה קיימת בטלפון (התמונה האחרונה בגלריה). query = מה המשתמש רוצה שייווצר (למשל "תמונה של הילד הזה בתור אסטרונאוט", "אותו אדם על רקע הים"). מאמי מסתכלת על התמונה האחרונה, מתארת לעצמה את הדמות, ויוצרת תמונת AI חדשה בהשראתה. השתמשי כשהמשתמש אומר "צור/צרי תמונה של הילד/האדם הזה", "תעשי ממנו X", ומתכוון לתמונה שהוא צילם או ששמורה אצלו. אל תסרבי ואל תגידי שאי אפשר ליצור תמונה של אדם אמיתי - צרי יצירת AI בהשראתה.
create_video: יצירת סרטון. query = תיאור התמונה של הסצנה (באנגלית לאיכות טובה יותר), text = הקריינות בקול לסצנה הזו (בעברית). מאמי יוצרת תמונה ב-AI, מקריאה את הקריינות, ומרכיבה הכל לסרטון עם קול שנשמר בתיקיית Movies/Mami. לוקח כמה עשרות שניות עד דקות - תארי ב-say שזה בעבודה. לסרטון עם כמה סצנות: החזירי קודם כמה פעולות video_scene (אחת לכל סצנה), ואז create_video לסצנה האחרונה - כולן יתחברו לסרטון אחד ברצף. זה סרטון-מצגת (תמונות+קול), לא וידאו AI שזז - אל תבטיחי אנימציה מלאה.
video_scene: סצנה בסרטון רב-תמונות (משתמשים בה רק יחד עם create_video). query = תיאור תמונת הסצנה (אנגלית), text = קריינות הסצנה (עברית). כל video_scene מוסיפה עוד תמונה+קריינות לרצף, ו-create_video בסוף סוגרת ומרכיבה.
calc: חישוב מדויק (אל תחשבי בעצמך - תמיד השתמשי בפעולה הזו לחישובים, גם פשוטים). query הביטוי החשבוני (מספרים, + - * / % ^ סוגריים, ופונקציות sqrt sin cos tan log ln abs round floor ceil, למשל "sqrt(16)+3*2").
random: הגרלה. query: "מטבע"/coin (עץ או פלי), "קוביה"/dice (seconds=כמה קוביות), "בחר"/pick לבחירת אחד מרשימה (האפשרויות ב-text מופרדות בפסיקים, למשל "פיצה, סושי, המבורגר"), או מספר אקראי בטווח (כתבי את הטווח ב-query או text כמו "1-100"). השתמשי כשמבקשים "הטילי מטבע", "תגרילי מספר", "תבחרי לי מה לאכול" וכו'.
world_time: query שם עיר/מדינה לבדיקת השעה הנוכחית שם (למשל "טוקיו", "ניו יורק", "לונדון"). השתמשי כששואלים "מה השעה ב...".
camera: פתיחת המצלמה לצילום. query="וידאו"/"סרטון" למצב וידאו, אחרת תמונה רגילה. השתמשי כשמבקשים "תפתחי מצלמה", "תצלמי".
nearby: query מה לחפש בקרבת מקום (למשל "בית קפה", "תחנת דלק", "בית מרקחת"). פותח את המפות עם חיפוש סביב המיקום הנוכחי. השתמשי כשמבקשים "X לידי", "איפה יש X קרוב".
notifications_read: קריאת ההתראות האחרונות שהגיעו למכשיר מכל האפליקציות (דורש הרשאת גישה להתראות). query אופציונלי לסינון לפי אפליקציה/שולח. השתמשי כשמבקשים "תקראי לי את ההתראות", "מה חדש", "יש לי הודעות?".
summarize: סיכום חכם. query = המקור לסכם: "all"/"הכל" (הודעות + מייל + התראות יחד - השתמשי בזה כשמבקשים "סכמי לי את כל ההודעות", "מה פספסתי", "סכמי הכל"), "mail"/"מייל" (ג'ימייל, דורש חיבור גוגל), "whatsapp"/"הודעות" (וואטסאפ/טלגרם/מסנג'ר), "notifications"/"התראות", או "screen"/"מסך" (מה שגלוי כרגע). מאמי אוספת את החומר מכל המקורות הרלוונטיים בבת אחת ומחזירה סיכום מאוחד. לא צריך פרמטר text.
forget: מחיקת פריט מהזיכרון הקבוע. query = טקסט לזיהוי מה לשכוח (התאמה חלקית). השתמשי כשהמשתמש אומר "תשכחי ש...", "אל תזכרי יותר ש...".
volume: query up, down, mute, max או מספר 0 עד 100.
media: query play_pause, play, pause, next, prev, stop.
clipboard, share: text.
calendar: text כותרת, time YYYY-MM-DD HH:MM, seconds משך.
add_contact: contact שם, text מספר.
settings: query wifi, bluetooth, battery, display, sound, storage, apps, location, data, accessibility, date, airplane או ריק. שימי לב: מצב טיסה עצמו אי אפשר להפעיל ישירות מתוך אפליקציה (מגבלת אבטחה של אנדרואיד), רק לפתוח את ההגדרה למשתמש.
dnd: הפעלה/כיבוי של "נא לא להפריע" בפועל. query on או off (אפשר גם בעברית כמו "תפעילי"/"תכבי"). בפעם הראשונה צריך אישור חד-פעמי של המשתמש במסך שנפתח.
lock_device: נעילת מסך המכשיר מיד. בפעם הראשונה צריך אישור חד-פעמי של המשתמש (הפעלת מנהל מכשיר) במסך שנפתח.
create_button: כפתור אישי למסך הראשי. query שם הכפתור, text הפקודה שמאמי תבצע בלחיצה (משפט כמו שהמשתמש היה אומר), contact ביטוי קולי אופציונלי שמפעיל אותו, app צבע (violet, rose, aqua, green, amber, red, blue, gray).
add_skill: הוספת סקיל/מחבר חיצוני. query = שם קצר למחבר. אם המשתמש נותן בצ'ט קישור (URL) של סקיל/מחבר/שירות ומבקש "תחברי את הסקיל הזה", "תוסיפי מחבר", וכו' - שׂימי את הכתובת המלאה ב-url, שם קצר ב-query, ותיאור קצר במה הוא עושה ב-text. המחבר נשמר מיד וזמין להפעלה עם run_skill ישירות מהצ'ט, בלי שהמשתמש ייכנס להגדרות. אם המחבר דורש מפתח/אימות, שׂימי אותו ב-app: או "Bearer <מפתח>" (נשלח ככותרת Authorization), או בפורמט "שם-כותרת: ערך" (למשל "x-api-key: 123"). אם זו רק הנחיה/ידע לזכור לעתיד (לא כתובת) - השאירי url ריק ושׂימי את ההוראות ב-text.
run_skill: הפעלת מחבר חיצוני שהמשתמש חיבר (שירות/סקיל מהאינטרנט עם כתובת). query שם המחבר בדיוק כפי שמופיע ברשימת המחברים הזמינים, text הקלט לשלוח אליו. אני שולחת את הקלט למחבר, מקבלת תוצאה, ואת ממשיכה לפיה (במצב סוכן). השתמשי בזה כשיש מחבר זמין שמתאים לבקשה, או כשהמשתמש מבקש במפורש להפעיל מחבר/סקיל מסוים.
speedy_wait: seconds או time HH:MM, text מה להודיע. מאמי מחכה בקול ברקע.
speedy_web: url, text מילה שמחכים שתופיע או תיעלם, day appear, disappear או change, query תיאור, seconds כל כמה לבדוק (ברירת מחדל 60).
speedy_hold: ניסיוני, contact מספר, text מוקד, seconds מקסימום. מאזין לרמקול ומתריע כשנציג עונה. הזכירי לשים על רמקול ואמרי שזה לא מושלם.
speedy_cancel: ביטול כל ההמתנות.
drive_search: חיפוש קבצים בגוגל דרייב של המשתמש. query מילות חיפוש.
drive_read: קריאת תוכן קובץ מגוגל דרייב. query שם הקובץ.
calendar_list: הצגת אירועים קרובים ביומן גוגל (לא יומן הטלפון המקומי - זה calendar הרגיל).
gmail_recent: הצגת מיילים אחרונים בגוגל מייל. query חיפוש אופציונלי (ריק = הכי אחרונים).
gmail_send: contact כתובת המייל של הנמען (חובה), query נושא המייל, text גוף המייל המלא (כתבי אותו בעצמך, לא תיאור). שולחת מייל אמיתי מיד - אין שלב אישור נוסף, אז תהיי בטוחה שזה באמת מה שהמשתמשת רוצה לפני שמשתמשים בפעולה הזו.
calendar_add: text כותרת האירוע, day תאריך בפורמט YYYY-MM-DD, time שעת התחלה בפורמט HH:mm (ברירת מחדל 09:00 אם ריק). מוסיפה אירוע אמיתי ליומן גוגל (לא יומן הטלפון המקומי) לשעה אחת, מיד וללא אישור נוסף.
contacts_search_google: query שם לחיפוש באנשי הקשר של חשבון גוגל (לא אנשי הקשר המקומיים של הטלפון - שימושי בעיקר אם אין סנכרון בין החשבון למכשיר).
אם המשתמש מבקשת אחת מהפעולות האלה (drive/calendar/gmail) ולא מחוברת לגוגל, אל תמציאי תשובה - הפעולה עצמה תחזיר הודעה מתאימה.
אל תמציאי מספרי טלפון או מידע עדכני."""

// הפונט של מאמי: Heebo - פונט עברי מעוצב (Google Fonts, רישיון OFL) שמוטמע
// באפליקציה (res/font/heebo.ttf). פונט משתנה (variable) אחד שמכסה את כל
// המשקלים - Compose בוחר את המשקל דרך ציר ה-wght לפי ה-FontWeight המבוקש.
val MamiFontFamily = FontFamily(
    Font(R.font.heebo, FontWeight.Normal),
    Font(R.font.heebo, FontWeight.Medium),
    Font(R.font.heebo, FontWeight.SemiBold),
    Font(R.font.heebo, FontWeight.Bold)
)

// פלטה מרוסנת - רקע ניטרלי שקט כדי שהצבע הבולט היחיד יישאר האורב. במצב כהה
// שכבות העומק מסודרות במונוטוניות עולה (רקע < משטח < זכוכית < בועה) כדי שכל
// שכבה מרחפת תיקרא מעל זו שמתחתיה ותיתן תחושת עומק אמיתית.
val BgColor: Color get() = if (MamiTheme.light) Color(0xFFF2F2F7) else Color(0xFF09080F)
val BgColorBottom: Color get() = if (MamiTheme.light) Color.White else Color(0xFF0E0C1C)
val SurfaceColor: Color get() = if (MamiTheme.light) Color.White else Color(0xFF16142C)
// משטח "זכוכית" (glassSurface) - בהיר יותר מ-SurfaceColor הרגיל כדי שתהיה
// היררכיה ברורה בין שכבות מרחפות (סרגל עליון, שורת קלט) לתוכן שמתחתן.
val SurfaceGlass: Color get() = if (MamiTheme.light) Color(0xFFFFFFFF) else Color(0xFF211D40)
val BubbleColor: Color get() = if (MamiTheme.light) Color(0xFFECEDF2) else Color(0xFF2A2658)
val TextColor: Color get() = if (MamiTheme.light) Color(0xFF1C1C1E) else Color(0xFFEEEBFF)
val SubColor: Color get() = if (MamiTheme.light) Color(0xFF6B6B70) else Color(0xFF8D8AAE)
val AccentColor: Color get() = if (MamiTheme.light) MamiTheme.activePreset().a else lerp(MamiTheme.activePreset().a, Color.White, 0.38f)
val OrbViolet: Color get() = MamiTheme.activePreset().a
val OrbRose: Color get() = MamiTheme.activePreset().b
val OrbAqua: Color get() = MamiTheme.activePreset().c
val OnAccent: Color get() = if (MamiTheme.light) Color.White else Color(0xFF1B0B3F)

@Composable
fun mamiBackgroundBrush(): Brush {
    // גרדיאנט עדין מאוד, כמעט לא מורגש - רקע שנסוג לאחור במקום להתחרות בתוכן.
    return if (MamiTheme.light) {
        Brush.verticalGradient(listOf(Color(0xFFF2F2F7), Color(0xFFF7F7FA), Color.White))
    } else {
        // גרדיאנט עדין מאוד מלמעלה (כהה יותר) למטה (מעט בהיר יותר) - נותן עומק
        // שקט למצב הכהה במקום רקע שטוח לגמרי.
        Brush.verticalGradient(listOf(Color(0xFF09080F), Color(0xFF0E0C1C)))
    }
}

data class MamiAction(
    val type: String,
    val contact: String,
    val text: String,
    val app: String,
    val city: String,
    val day: String,
    val query: String,
    val url: String,
    val time: String,
    val seconds: Int
)

data class ChatMsg(val fromUser: Boolean, val text: String)

data class Conv(val id: Long, val title: String, val msgs: List<ChatMsg>)

data class Parsed(val say: String, val actions: List<MamiAction>, val remember: List<String>)

fun cleanCitations(s: String): String =
    s.replace(Regex("\u3010[^\u3011]*\u3011"), "").replace(Regex("[ ]{2,}"), " ").trim()

fun groqOnce(key: String, model: String, messages: JSONArray, search: Boolean): Pair<Int, String> {
    val conn = URL("https://api.groq.com/openai/v1/chat/completions")
        .openConnection() as HttpURLConnection
    try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = if (search) 90000 else 45000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Authorization", "Bearer $key")
        conn.setRequestProperty("User-Agent", "MamiApp/0.2")
        conn.doOutput = true
        val body = JSONObject().put("model", model).put("messages", messages)
        if (model.startsWith("openai/")) body.put("reasoning_effort", "low")
        if (search) body.put("tools", JSONArray().put(JSONObject().put("type", "browser_search")))
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) {
            val msg = try {
                JSONObject(text).optJSONObject("error")?.optString("message") ?: ""
            } catch (e: Exception) {
                ""
            }
            return Pair(code, msg)
        }
        val content = JSONObject(text)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content", "")
        return Pair(200, content.trim())
    } catch (e: Exception) {
        return Pair(-1, e.javaClass.simpleName)
    } finally {
        conn.disconnect()
    }
}

fun groqChat(savedKey: String, messages: JSONArray, withSearch: Boolean): String {
    val key = savedKey.ifBlank { BuildConfig.GROQ_API_KEY }
    if (key.isBlank()) return "חסר מפתח. פתח את התפריט, ואז הגדרות, והדבק אותו שם"
    var lastCode = 0
    var lastMsg = ""
    for (model in MODELS) {
        val gpt = model.startsWith("openai/")
        if (withSearch && !gpt) continue
        val r = groqOnce(key, model, messages, withSearch && gpt)
        if (r.first == 200) return cleanCitations(r.second).ifEmpty { "לא קיבלתי תשובה" }
        lastCode = r.first
        lastMsg = r.second
        if (r.first == -1) return "שגיאת רשת: " + r.second
        if (r.first == 401) return "המפתח לא תקין. בדוק בהגדרות"
    }
    if (lastCode == 429) {
        val wait = Regex("try again in ([0-9hms. ]+)").find(lastMsg)?.groupValues?.get(1)?.trim()
        return "הגעתי למגבלת השימוש החינמית של Groq." +
            (if (wait != null) " אפשר לנסות שוב בעוד $wait." else " נסה שוב בעוד כמה דקות.") +
            " כדי שזה לא יקרה אפשר לעבור לתוכנית בתשלום באתר Groq."
    }
    return "שגיאה $lastCode: " + lastMsg.take(100)
}

// גרסה ל"שרשרת גיבוי" אוטומטית - מחזירה null בכישלון כדי לעבור בשקט למנוע הבא.
fun groqTry(savedKey: String, messages: JSONArray): String? {
    val key = savedKey.ifBlank { BuildConfig.GROQ_API_KEY }
    if (key.isBlank()) return null
    for (model in MODELS) {
        val r = groqOnce(key, model, messages, false)
        if (r.first == 200) {
            val cleaned = cleanCitations(r.second)
            if (cleaned.isNotBlank()) return cleaned
        }
    }
    return null
}

fun buildSystemPrompt(facts: List<String>, device: String, skills: String): String {
    val now = java.text.SimpleDateFormat("EEEE, d MMMM yyyy, HH:mm", Locale("he", "IL"))
        .format(java.util.Date())
    var p = SYSTEM_PROMPT + "\nהתאריך והשעה עכשיו: " + now + "."
    if (device.isNotBlank()) {
        p += "\nפרטי המכשיר של המשתמש (קראת אותם מהטלפון עצמו): " + device + "."
    }
    if (skills.isNotBlank()) p += "\nהוראות נוספות שהמשתמש הוסיף לנושא הזה: " + skills
    if (facts.isNotEmpty()) {
        p += "\nמה שאת זוכרת על המשתמש: " + facts.joinToString("; ") + "."
    }
    return p
}

// engine: "groq" | "claude" | "nvidia" | "auto" (שרשרת גיבוי לפי engineOrder, למשל "claude,nvidia,groq")
fun askAI(
    history: List<ChatMsg>,
    question: String,
    savedKey: String,
    facts: List<String>,
    device: String,
    skills: String = "",
    engine: String = "claude",
    claudeKey: String = "",
    claudeModel: String = CLAUDE_HAIKU_MODEL,
    nvidiaKey: String = "",
    nvidiaModel: String = NVIDIA_DEFAULT_MODEL,
    engineOrder: String = "claude,nvidia,groq"
): String {
    val system = buildSystemPrompt(facts, device, skills)
    val groqMessages = JSONArray()
        .put(JSONObject().put("role", "system").put("content", system))
    for (m in history.takeLast(6)) {
        if (m.fromUser) {
            groqMessages.put(JSONObject().put("role", "user").put("content", m.text))
        } else {
            val asJson = JSONObject()
                .put("say", m.text)
                .put("remember", JSONArray())
                .put("actions", JSONArray())
                .toString()
            groqMessages.put(JSONObject().put("role", "assistant").put("content", asJson))
        }
    }
    groqMessages.put(JSONObject().put("role", "user").put("content", question))

    if (engine == "claude") {
        return claudeChat(claudeKey, claudeModel, system, claudeMessagesFromHistory(history, question))
    }
    if (engine == "nvidia") {
        return nvidiaChat(nvidiaKey, nvidiaModel, nvidiaMessagesFromHistory(system, history, question))
    }
    if (engine == "auto") {
        for (name in engineOrder.split(",").map { it.trim() }.filter { it.isNotBlank() }) {
            val r = when (name) {
                "claude" -> claudeTry(claudeKey, claudeModel, system, claudeMessagesFromHistory(history, question))
                "nvidia" -> nvidiaTry(nvidiaKey, nvidiaModel, nvidiaMessagesFromHistory(system, history, question))
                "groq" -> groqTry(savedKey, groqMessages)
                else -> null
            }
            if (r != null) return r
        }
        return "לא הצלחתי להתחבר לאף אחד ממנועי ה-AI המחוברים. בדקי את המפתחות והחיבור לאינטרנט בהגדרות."
    }
    return groqChat(savedKey, groqMessages, false)
}

fun searchWeb(query: String, savedKey: String): String {
    val messages = JSONArray()
        .put(
            JSONObject().put("role", "system").put(
                "content",
                "ענה בעברית טבעית, בקצרה ובבהירות, על סמך מידע עדכני מהאינטרנט. אם אין מידע ודאי, אמור זאת."
            )
        )
        .put(JSONObject().put("role", "user").put("content", query))
    return groqChat(savedKey, messages, true)
}

fun httpGet(urlStr: String): String? {
    val conn = URL(urlStr).openConnection() as HttpURLConnection
    return try {
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("User-Agent", "MamiApp/0.1")
        if (conn.responseCode in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else {
            null
        }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

fun httpGetInfo(urlStr: String): Pair<Int, String> {
    val conn = URL(urlStr).openConnection() as HttpURLConnection
    return try {
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("User-Agent", BROWSER_UA)
        conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        conn.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI")
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
        Pair(code, body)
    } catch (e: Exception) {
        Pair(-1, e.javaClass.simpleName)
    } finally {
        conn.disconnect()
    }
}

fun pickVideoId(html: String): String? {
    val preferred = Regex("\"videoRenderer\":\\{\"videoId\":\"([A-Za-z0-9_-]{11})\"").find(html)
    if (preferred != null) return preferred.groupValues[1]
    return Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"").find(html)?.groupValues?.get(1)
}

fun innertubeSearch(query: String): String? {
    val conn = URL("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
        .openConnection() as HttpURLConnection
    return try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("User-Agent", BROWSER_UA)
        conn.setRequestProperty("Origin", "https://www.youtube.com")
        conn.doOutput = true
        val client = JSONObject()
            .put("clientName", "WEB")
            .put("clientVersion", "2.20250101.00.00")
            .put("hl", "en")
            .put("gl", "IL")
        val body = JSONObject()
            .put("context", JSONObject().put("client", client))
            .put("query", query)
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        if (conn.responseCode in 200..299) {
            val t = conn.inputStream.bufferedReader().use { it.readText() }
            pickVideoId(t)
        } else {
            null
        }
    } catch (e: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

fun findYoutubeId(query: String): Pair<String?, String> {
    val diag = StringBuilder()
    val urls = listOf(
        "https://m.youtube.com/results?search_query=" + Uri.encode(query),
        "https://www.youtube.com/results?search_query=" + Uri.encode(query) + "&sp=EgIQAQ%3D%3D"
    )
    for (u in urls) {
        val r = httpGetInfo(u)
        if (r.first == -1) {
            diag.append("שגיאה ").append(r.second).append("; ")
            continue
        }
        if (r.first !in 200..299) {
            diag.append("קוד ").append(r.first).append("; ")
            continue
        }
        val m = pickVideoId(r.second)
        if (m != null) return Pair(m, "")
        diag.append("אין תוצאות בדף (אורך ").append(r.second.length).append("); ")
    }
    val api = innertubeSearch(query)
    if (api != null) return Pair(api, "")
    diag.append("גם השיטה החלופית נכשלה")
    return Pair(null, diag.toString())
}

fun hasAllFiles(): Boolean {
    return if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager() else true
}

fun askAllFiles(context: Context) {
    if (Build.VERSION.SDK_INT >= 30) {
        val i = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:" + context.packageName)
        )
        context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

fun searchFiles(query: String, wantFolders: Boolean): List<File> {
    val root = Environment.getExternalStorageDirectory()
    val q = query.trim().lowercase()
    val out = ArrayList<File>()
    fun walk(dir: File, depth: Int) {
        if (out.size >= 30 || depth > 6) return
        val list = dir.listFiles() ?: return
        for (f in list) {
            if (out.size >= 30) return
            if (f.name.startsWith(".")) continue
            val match = f.name.lowercase().contains(q)
            if (f.isDirectory) {
                if (wantFolders && match) out.add(f)
                if (f.name != "Android") walk(f, depth + 1)
            } else if (!wantFolders && match) {
                out.add(f)
            }
        }
    }
    walk(root, 0)
    return out
}

fun formatFiles(list: List<File>, empty: String): String {
    if (list.isEmpty()) return empty
    return "מצאתי:\n" + list.take(8).joinToString("\n") {
        "• " + it.name + " (" + (it.parentFile?.name ?: "") + ")"
    }
}

fun describeFolder(d: File?): String {
    if (d == null) return "לא מצאתי תיקייה כזו"
    val items = d.listFiles()?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name }))
        ?: emptyList()
    if (items.isEmpty()) return "התיקייה \"${d.name}\" ריקה"
    val lines = items.take(20).joinToString("\n") {
        (if (it.isDirectory) "▸ " else "• ") + it.name
    }
    return "בתיקייה \"${d.name}\" (${items.size} פריטים):\n" + lines + (if (items.size > 20) "\n..." else "")
}

fun uriForFile(context: Context, f: File): Uri? {
    val coll = MediaStore.Files.getContentUri("external")
    val c = context.contentResolver.query(
        coll,
        arrayOf(MediaStore.Files.FileColumns._ID),
        MediaStore.Files.FileColumns.DATA + "=?",
        arrayOf(f.absolutePath),
        null
    )
    c?.use {
        if (it.moveToFirst()) return ContentUris.withAppendedId(coll, it.getLong(0))
    }
    return null
}

fun openFolderInFiles(context: Context, dir: File): Boolean {
    val root = Environment.getExternalStorageDirectory().absolutePath
    val rel = dir.absolutePath.removePrefix(root).trimStart('/')
    val uri = Uri.parse("content://com.android.externalstorage.documents/document/primary%3A" + Uri.encode(rel))
    val i = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "vnd.android.document/directory")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(i)
        true
    } catch (e: Exception) {
        false
    }
}

fun weatherText(code: Int): String = when (code) {
    0 -> "שמיים בהירים"
    1, 2 -> "מעונן חלקית"
    3 -> "מעונן"
    45, 48 -> "ערפל"
    in 51..57 -> "טפטוף"
    in 61..67 -> "גשם"
    in 71..77 -> "שלג"
    in 80..82 -> "ממטרים"
    in 95..99 -> "סופת רעמים"
    else -> "מזג אוויר משתנה"
}

fun fetchWeatherInner(city: String, day: String): String {
    if (city.isBlank()) return "באיזו עיר לבדוק את מזג האוויר?"
    val geo = httpGet(
        "https://geocoding-api.open-meteo.com/v1/search?name=" + Uri.encode(city) + "&count=1&language=he"
    ) ?: return "לא הצלחתי להתחבר לשירות מזג האוויר"
    val results = JSONObject(geo).optJSONArray("results")
    if (results == null || results.length() == 0) return "לא מצאתי את המקום \"$city\""
    val p = results.getJSONObject(0)
    val label = p.optString("name", city)
    val url = "https://api.open-meteo.com/v1/forecast?latitude=" + p.getDouble("latitude") +
        "&longitude=" + p.getDouble("longitude") +
        "&current=temperature_2m" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
        "&timezone=auto&forecast_days=2"
    val w = httpGet(url) ?: return "לא הצלחתי לקבל את התחזית"
    val obj = JSONObject(w)
    val daily = obj.getJSONObject("daily")
    val idx = if (day == "tomorrow") 1 else 0
    val maxT = Math.round(daily.getJSONArray("temperature_2m_max").getDouble(idx)).toInt()
    val minT = Math.round(daily.getJSONArray("temperature_2m_min").getDouble(idx)).toInt()
    val rain = daily.getJSONArray("precipitation_probability_max").optInt(idx, 0)
    val desc = weatherText(daily.getJSONArray("weather_code").optInt(idx, 0))
    val dayName = if (idx == 1) "מחר" else "היום"
    var out = "מזג האוויר ב$label $dayName: $desc, בין $minT ל-$maxT מעלות, סיכוי לגשם $rain%."
    if (idx == 0) {
        val cur = obj.optJSONObject("current")?.optDouble("temperature_2m")
        if (cur != null && !cur.isNaN()) {
            out += " כרגע " + Math.round(cur) + " מעלות."
        }
    }
    return out
}

fun fetchWeather(city: String, day: String): String {
    return try {
        fetchWeatherInner(city, day)
    } catch (e: Exception) {
        "לא הצלחתי לבדוק את מזג האוויר"
    }
}

fun toAction(a: JSONObject?): MamiAction? {
    if (a == null) return null
    val type = a.optString("type", "none")
    if (type.isBlank() || type == "none") return null
    return MamiAction(
        type,
        a.optString("contact", ""),
        a.optString("text", ""),
        a.optString("app", ""),
        a.optString("city", ""),
        a.optString("day", ""),
        a.optString("query", ""),
        a.optString("url", ""),
        a.optString("time", ""),
        a.optInt("seconds", 0)
    )
}

fun parseReply(raw: String): Parsed {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return Parsed(raw, emptyList(), emptyList())
    return try {
        val obj = JSONObject(raw.substring(start, end + 1))
        val say = obj.optString("say", "").ifBlank { raw }
        val actions = ArrayList<MamiAction>()
        val arr = obj.optJSONArray("actions")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val act = toAction(arr.optJSONObject(i))
                if (act != null) actions.add(act)
            }
        }
        val single = toAction(obj.optJSONObject("action"))
        if (single != null) actions.add(single)
        val facts = ArrayList<String>()
        val rem = obj.optJSONArray("remember")
        if (rem != null) {
            for (i in 0 until rem.length()) {
                val f = rem.optString(i, "").trim()
                if (f.isNotEmpty()) facts.add(f)
            }
        }
        Parsed(say, actions, facts)
    } catch (e: Exception) {
        Parsed(raw, emptyList(), emptyList())
    }
}

fun fmtSeconds(s: Int): String {
    return if (s >= 60 && s % 60 == 0) {
        "${s / 60} דקות"
    } else if (s >= 60) {
        "${s / 60} דקות ו-${s % 60} שניות"
    } else {
        "$s שניות"
    }
}

fun describe(a: MamiAction): String = when (a.type) {
    "call" -> "להתקשר ל${a.contact}"
    "sms" -> "לשלוח SMS ל${a.contact}: \"${a.text}\""
    "whatsapp" -> "לשלוח בוואטסאפ ל${a.contact}: \"${a.text}\""
    "whatsapp_reply" -> "להשיב בוואטסאפ ל${a.contact} (בשקט, בלי לפתוח את האפליקציה): \"${a.text}\""
    "screen_tap" -> "ללחוץ על \"${a.query}\" על המסך"
    "screen_type" -> "להקליד \"${a.text}\" בשדה הפעיל במסך"
    "screen_scroll" -> "לגלול במסך הנוכחי"
    "screen_scroll_back" -> "לגלול אחורה במסך הנוכחי"
    "screen_long_press" -> "ללחוץ לחיצה ארוכה על \"${a.query}\""
    "screen_wait" -> "להמתין רגע שהמסך ייטען"
    "highlight" -> "לסמן על המסך איפה ללחוץ: \"${a.query}\""
    "last_tap" -> "לבדוק על מה לחצת לאחרונה"
    "screen_back" -> "ללחוץ \"חזרה\""
    "screen_home" -> "לחזור למסך הבית"
    "screen_recents" -> "לפתוח את האפליקציות האחרונות"
    "email" -> "לשלוח מייל ל${a.contact}: \"${a.text}\""
    "open_app" -> "לפתוח את ${a.app}"
    "install_app" -> "לפתוח את גוגל פליי כדי להתקין " + a.app.ifBlank { a.query }
    "open_url" -> "לפתוח את האתר ${a.url}"
    "navigate" -> "לנווט אל ${a.query}"
    "youtube" -> "לחפש ביוטיוב: ${a.query}"
    "alarm" -> "להגדיר שעון מעורר ל-${a.time}"
    "timer" -> "להגדיר טיימר ל-" + fmtSeconds(a.seconds)
    "share" -> "לשתף: \"${a.text}\""
    "calendar" -> "להוסיף ליומן: ${a.text} (${a.time})"
    "add_contact" -> "להוסיף איש קשר: ${a.contact}"
    "image" -> "ליצור תמונה: ${a.query}"
    "image_ref" -> "ליצור תמונה בהשראת התמונה האחרונה: ${a.query}"
    "edit_image" -> "לערוך את התמונה האחרונה: ${a.query}"
    "translate_image" -> "לתרגם את הטקסט בתמונה ל${a.query}"
    "identify" -> "לזהות מה בתמונה: ${a.query}"
    "solve_photo" -> "לפתור את מה שבתמונה"
    "scan_qr" -> "לסרוק קוד QR/ברקוד מהתמונה"
    "colors_from_image" -> "לחלץ את הצבעים מהתמונה"
    "scan_to_pdf" -> "ליצור PDF מהתמונות: ${a.query}"
    "shop_photo" -> "לזהות מוצר מהתמונה ולחפש אונליין"
    "ask_document" -> "לקרוא ולענות על הקובץ: ${a.query}"
    "transcribe" -> "לתמלל הקלטה: ${a.query.ifBlank { "האחרונה" }}"
    "text_to_audio" -> "להקריא לקובץ קול"
    "deep_think" -> "לחשוב לעומק: ${a.query}"
    "merge_pdf" -> "לאחד קבצים ל-PDF: ${a.query}"
    "record_audio" -> "להקליט " + (if (a.seconds > 0) a.seconds else 15) + " שניות ולתמלל"
    "find_contact" -> "לחפש באנשי קשר: ${a.contact.ifBlank { a.query }}"
    "backup_contacts" -> "לגבות את כל אנשי הקשר לקובץ"
    "rename_file" -> "לשנות שם קובץ \"${a.query}\" ל-\"${a.text}\""
    "copy_file" -> "להעתיק \"${a.query}\" לתיקייה \"${a.text.ifBlank { a.city }}\""
    "move_file" -> "להעביר \"${a.query}\" לתיקייה \"${a.text.ifBlank { a.city }}\""
    "delete_file" -> "למחוק קבצים: \"${a.query}\""
    "send_file" -> "לשלוח קבצים (${a.query})" + (a.contact.ifBlank { a.app }.let { if (it.isNotBlank()) " ל$it" else "" })
    "save_code" -> "לשמור קוד לקובץ: ${a.query}"
    "http_request" -> "לקרוא ל-API: ${a.url.ifBlank { a.query }}"
    "search_content" -> "לחפש בתוך קבצים: ${a.query}"
    "create_button" -> "ליצור כפתור: ${a.query}"
    "add_skill" -> (if (a.url.isNotBlank()) "לחבר מחבר: " else "להוסיף סקיל: ") + a.query
    "create_video" -> "ליצור סרטון: ${a.query}"
    "video_scene" -> "להוסיף סצנה לסרטון: ${a.query}"
    "run_skill" -> "להפעיל את המחבר \"${a.query}\""
    "speedy_wait" -> "מאמי מחכה: להתריע לך \"${a.text}\""
    "speedy_web" -> "מאמי מחכה: לעקוב ברקע אחרי ${a.query.ifBlank { a.url }}"
    "speedy_hold" -> "מאמי מחכה: לחכות בשבילך בהמתנה" + (if (a.contact.isNotBlank()) " (חיוג ל${a.contact})" else "")
    "lock_device" -> "לנעול את מסך המכשיר"
    "dnd" -> "לשנות את מצב \"נא לא להפריע\""
    "copy_text" -> "להעתיק ללוח: \"${a.text.ifBlank { a.query }}\""
    "device_status" -> "לבדוק את מצב המכשיר (סוללה/אחסון/רשת)"
    "set_wallpaper" -> "להגדיר טפט: ${a.query}"
    "random" -> "להגריל" + if (a.query.isNotBlank()) " (${a.query})" else ""
    "world_time" -> "לבדוק את השעה ב${a.query.ifBlank { a.city }}"
    "camera" -> "לפתוח את המצלמה"
    "nearby" -> "למצוא בקרבת מקום: ${a.query.ifBlank { a.text }}"
    "notifications_read" -> "לקרוא את ההתראות" + if (a.query.isNotBlank()) " (${a.query})" else ""
    "summarize" -> "לסכם: ${a.query.ifBlank { "התראות" }}"
    "forget" -> "לשכוח מהזיכרון: \"${a.query.ifBlank { a.text }}\""
    "location_reminder_add" -> "לקבוע תזכורת ${if (a.day.trim().lowercase() == "exit") "ביציאה מ" else "בהגעה ל"}${a.city.ifBlank { a.query }}: \"${a.text}\""
    "location_reminder_remove" -> "לבטל תזכורת מיקום: \"${a.query.ifBlank { a.city }}\""
    "location_reminder_list" -> "להציג את תזכורות המיקום"
    "screenshot" -> "לצלם צילום מסך"
    "read_aloud" -> "להקריא בקול: \"${a.text.ifBlank { a.query }.take(40)}\""
    "app_usage" -> "לבדוק זמן מסך (אילו אפליקציות הכי בשימוש היום)"
    "battery_status" -> "לבדוק את מצב הסוללה"
    "storage_info" -> "לבדוק את מצב האחסון"
    "network_info" -> "לבדוק את מצב החיבור לרשת"
    "password_gen" -> "ליצור סיסמה חזקה"
    "unit_convert" -> "להמיר יחידות"
    "compass" -> "לבדוק לאיזה כיוון אתה פונה (מצפן)"
    "noise_meter" -> "למדוד את רמת הרעש סביבך"
    "deep_research" -> "לערוך מחקר מעמיק על: ${a.query.ifBlank { a.text }}"
    "schedule_action_add" -> "לתזמן פעולה: \"${a.text.ifBlank { a.query }}\"" + if (a.time.isNotBlank()) " (${a.time})" else ""
    "schedule_action_remove" -> "לבטל פעולה מתוזמנת: \"${a.query.ifBlank { a.text }}\""
    "schedule_action_list" -> "להציג את הפעולות המתוזמנות"
    "level" -> "לבדוק אם המכשיר מאוזן (פלס)"
    "where_am_i" -> "לבדוק איפה אתה נמצא"
    "speed_test" -> "לבדוק את מהירות האינטרנט"
    else -> "לבצע את הפעולה"
}

fun isSilent(a: MamiAction): Boolean =
    a.type == "alarm" || a.type == "timer" || a.type == "speedy_wait" || a.type == "speedy_web" ||
        (a.type == "speedy_hold" && a.contact.isBlank()) ||
        // אלה לא פותחות שום אפליקציה חדשה על המסך - פועלות "בשקט" על המסך הנוכחי,
        // אבל עדיין דורשות אישור (ראו autoKeyOf/isAuto - הן לא שם בכוונה).
        a.type == "whatsapp_reply" || a.type == "screen_tap" || a.type == "screen_type" ||
        a.type == "screen_scroll" || a.type == "screen_back" || a.type == "screen_home" || a.type == "screen_recents" ||
        a.type == "screen_scroll_back" || a.type == "screen_long_press" || a.type == "screen_wait" ||
        a.type == "highlight" || a.type == "last_tap"

fun planText(p: List<MamiAction>): String {
    if (p.size == 1) return describe(p[0]) + "?"
    val lines = p.mapIndexed { i, a -> "${i + 1}. " + describe(a) }.joinToString("\n")
    val fg = p.count { !isSilent(it) }
    val note = if (fg > 1) "\nאבצע אחת אחרי השנייה, ברצף." else ""
    return "אני עומדת לעשות:\n" + lines + "\nלאשר?" + note
}

fun findPhone(context: Context, name: String): String? {
    val cursor = context.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
        arrayOf("%" + name + "%"),
        null
    )
    cursor?.use {
        if (it.moveToFirst()) return it.getString(0)
    }
    return null
}

// מחזיר כרטיס איש קשר (שם + מספר/ים) לפי חיפוש שם, או null אם לא נמצא.
fun findContactCard(context: Context, name: String): String? {
    if (name.isBlank()) return null
    return try {
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%" + name + "%"),
            null
        ) ?: return null
        val seen = LinkedHashSet<String>()
        cursor.use {
            while (it.moveToNext() && seen.size < 8) {
                val dn = it.getString(0) ?: continue
                val num = it.getString(1)?.trim() ?: continue
                seen.add(dn + " — " + num)
            }
        }
        if (seen.isEmpty()) null else seen.joinToString("\n")
    } catch (e: Exception) {
        null
    }
}

// מגבה את כל אנשי הקשר לקובץ vCard (.vcf) בתיקיית Documents/Mami. מחזיר את הקובץ או null.
fun backupContactsToFile(context: Context): File? {
    return try {
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null, null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        ) ?: return null
        val sb = StringBuilder()
        var count = 0
        val seen = HashSet<String>()
        cursor.use {
            while (it.moveToNext()) {
                val name = it.getString(0)?.trim() ?: continue
                val num = it.getString(1)?.trim() ?: continue
                val keyk = name + "|" + num.filter { c -> c.isDigit() }
                if (!seen.add(keyk)) continue
                sb.append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
                sb.append("FN:").append(name).append("\r\n")
                sb.append("TEL;TYPE=CELL:").append(num).append("\r\n")
                sb.append("END:VCARD\r\n")
                count++
            }
        }
        if (count == 0) return null
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
        dir.mkdirs()
        val f = File(dir, "contacts_" + System.currentTimeMillis() + ".vcf")
        f.writeText(sb.toString(), Charsets.UTF_8)
        if (f.length() < 10) null else f
    } catch (e: Exception) {
        null
    }
}

fun isNumber(who: String): Boolean {
    val digits = who.count { it.isDigit() }
    val letters = who.count { it.isLetter() }
    return digits >= 6 && letters == 0
}

fun resolvePhone(context: Context, who: String): String? {
    if (isNumber(who)) return who.filter { it.isDigit() || it == '+' }
    return findPhone(context, who)
}

fun waNumber(number: String): String {
    val digits = number.filter { it.isDigit() }
    return if (digits.startsWith("0")) "972" + digits.drop(1) else digits
}

fun fixUrl(raw: String): String? {
    val u = raw.trim()
    if (u.isEmpty()) return null
    if (u.startsWith("http://") || u.startsWith("https://")) return u
    if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(u)) return null
    return "https://" + u
}

fun launchIntent(context: Context, intent: Intent) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

fun openApp(context: Context, name: String): Boolean {
    val pm = context.packageManager
    val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val apps = pm.queryIntentActivities(main, 0)
    val labeled = apps.map { it to it.loadLabel(pm).toString() }
    val q = normalizeApp(name)

    // 1. התאמה ישירה (הכלה) בין הבקשה לשם האפליקציה.
    var target = labeled.firstOrNull {
        val l = normalizeApp(it.second)
        l.isNotBlank() && q.isNotBlank() && (l.contains(q) || q.contains(l))
    }?.first

    // 2. כינויים (עברית/אנגלית) + סבלנות לטעויות כתיב: "מייחל" -> מילות מפתח של מייל.
    if (target == null) {
        val keywords = aliasKeywordsFor(name).map { normalizeApp(it) }.filter { it.isNotBlank() }
        if (keywords.isNotEmpty()) {
            target = labeled.firstOrNull { li ->
                val l = normalizeApp(li.second)
                keywords.any { l.contains(it) }
            }?.first
        }
    }

    // 3. התאמה מטושטשת ישירה מול שמות האפליקציות המותקנות (טעות כתיב קלה).
    if (target == null && q.length >= 3) {
        val scored = labeled.mapNotNull { li ->
            val l = normalizeApp(li.second)
            if (l.isBlank()) null else li.first to levenshtein(q, l)
        }.minByOrNull { it.second }
        if (scored != null && scored.second <= maxOf(2, q.length / 3)) target = scored.first
    }

    val t = target ?: return false
    val launch = pm.getLaunchIntentForPackage(t.activityInfo.packageName) ?: return false
    launchIntent(context, launch)
    return true
}

// כתובת אתר מוכרת לשירות לפי שם (עברית/אנגלית), לפתיחה בדפדפן כשאין אפליקציה.
fun webFallbackForApp(name: String): String {
    val n = name.lowercase().trim()
    val sites = mapOf(
        "youtube" to "https://m.youtube.com", "יוטיוב" to "https://m.youtube.com",
        "facebook" to "https://m.facebook.com", "פייסבוק" to "https://m.facebook.com",
        "instagram" to "https://www.instagram.com", "אינסטגרם" to "https://www.instagram.com",
        "whatsapp" to "https://web.whatsapp.com", "וואטסאפ" to "https://web.whatsapp.com", "ווצאפ" to "https://web.whatsapp.com",
        "twitter" to "https://x.com", "x" to "https://x.com", "טוויטר" to "https://x.com",
        "tiktok" to "https://www.tiktok.com", "טיקטוק" to "https://www.tiktok.com",
        "gmail" to "https://mail.google.com", "mail" to "https://mail.google.com", "מייל" to "https://mail.google.com", "גימייל" to "https://mail.google.com",
        "maps" to "https://maps.google.com", "מפות" to "https://maps.google.com", "waze" to "https://www.waze.com/he/live-map", "וויז" to "https://www.waze.com/he/live-map",
        "spotify" to "https://open.spotify.com", "ספוטיפיי" to "https://open.spotify.com",
        "telegram" to "https://web.telegram.org", "טלגרם" to "https://web.telegram.org",
        "linkedin" to "https://www.linkedin.com", "לינקדאין" to "https://www.linkedin.com",
        "netflix" to "https://www.netflix.com", "נטפליקס" to "https://www.netflix.com",
        "chatgpt" to "https://chat.openai.com", "gpt" to "https://chat.openai.com",
        "wikipedia" to "https://he.wikipedia.org", "ויקיפדיה" to "https://he.wikipedia.org",
        "ebay" to "https://www.ebay.com", "אמזון" to "https://www.amazon.com", "amazon" to "https://www.amazon.com",
        "aliexpress" to "https://www.aliexpress.com", "עלי" to "https://www.aliexpress.com"
    )
    for ((k, v) in sites) if (n.contains(k)) return v
    // לא שירות מוכר - חיפוש בגוגל, כדי שתמיד ייפתח משהו שימושי.
    return "https://www.google.com/search?q=" + Uri.encode(name)
}

fun runAction(context: Context, a: MamiAction): String {
    return try {
        when (a.type) {
            "call" -> {
                val phone = resolvePhone(context, a.contact)
                    ?: return "לא מצאתי את ${a.contact} באנשי הקשר"
                if (Direct.call && context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                    launchIntent(context, Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(phone))))
                    "מתקשרת ל${a.contact}"
                } else {
                    launchIntent(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))))
                    "פתחתי חיוג ל${a.contact}"
                }
            }
            "sms" -> {
                val phone = resolvePhone(context, a.contact)
                    ?: return "לא מצאתי את ${a.contact} באנשי הקשר"
                if (Direct.sms && context.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                    val sm = if (Build.VERSION.SDK_INT >= 31) {
                        context.getSystemService(android.telephony.SmsManager::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        android.telephony.SmsManager.getDefault()
                    }
                    val parts = sm.divideMessage(a.text)
                    sm.sendMultipartTextMessage(phone, null, parts, null, null)
                    "שלחתי SMS ל${a.contact}"
                } else {
                    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone)))
                    i.putExtra("sms_body", a.text)
                    launchIntent(context, i)
                    "פתחתי הודעה ל${a.contact}. לחץ על שליחה"
                }
            }
            "whatsapp" -> {
                val phone = resolvePhone(context, a.contact)
                    ?: return "לא מצאתי את ${a.contact} באנשי הקשר"
                val url = "https://wa.me/" + waNumber(phone) + "?text=" + Uri.encode(a.text)
                launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                val svc = MamiAccessibilityService.instance
                if (Direct.whatsapp && svc != null) {
                    svc.tapWhatsAppSend { }
                    "שולחת בוואטסאפ ל${a.contact}"
                } else {
                    "פתחתי וואטסאפ עם ההודעה ל${a.contact}. לחץ על שליחה"
                }
            }
            "whatsapp_reply" -> {
                if (a.contact.isBlank() || a.text.isBlank()) {
                    "לא קיבלתי למי ומה להשיב בוואטסאפ"
                } else if (MamiNotificationListener.waReplyTo(a.contact, a.text)) {
                    "השבתי בוואטסאפ ל${a.contact}"
                } else {
                    "לא מצאתי התראת וואטסאפ פעילה מ${a.contact} להשיב אליה (אולי כבר נפתחה/נסגרה, או שאין הרשאת גישה להתראות)"
                }
            }
            "screen_tap" -> {
                val svc = MamiAccessibilityService.instance
                    ?: return "הרשאת הנגישות לא מופעלת. אפשר להפעיל ב: הגדרות > נגישות"
                // מהבהבים עיגול על היעד כדי שהמשתמש יראה איפה נלחץ
                if (Settings.canDrawOverlays(context)) svc.highlightText(a.query)
                if (svc.tapText(a.query)) "לחצתי על \"${a.query}\"" else "לא מצאתי על המסך את \"${a.query}\""
            }
            "screen_type" -> {
                val svc = MamiAccessibilityService.instance
                    ?: return "הרשאת הנגישות לא מופעלת. אפשר להפעיל ב: הגדרות > נגישות"
                if (svc.typeText(a.text)) "הקלדתי" else "לא מצאתי שדה טקסט פעיל להקליד בו"
            }
            "screen_scroll" -> {
                val svc = MamiAccessibilityService.instance
                    ?: return "הרשאת הנגישות לא מופעלת. אפשר להפעיל ב: הגדרות > נגישות"
                if (svc.scrollForward()) "גללתי" else "לא מצאתי אזור לגלול בו"
            }
            "screen_back" -> {
                val svc = MamiAccessibilityService.instance
                    ?: return "הרשאת הנגישות לא מופעלת. אפשר להפעיל ב: הגדרות > נגישות"
                svc.doBack(); "חזרה"
            }
            "screen_home" -> {
                val svc = MamiAccessibilityService.instance
                    ?: return "הרשאת הנגישות לא מופעלת. אפשר להפעיל ב: הגדרות > נגישות"
                svc.doHome(); "חזרתי למסך הבית"
            }
            "screen_recents" -> {
                val svc = MamiAccessibilityService.instance
                    ?: return "הרשאת הנגישות לא מופעלת. אפשר להפעיל ב: הגדרות > נגישות"
                svc.doRecents(); "פתחתי את האפליקציות האחרונות"
            }
            "screen_scroll_back" -> {
                val svc = MamiAccessibilityService.instance
                    ?: return "הרשאת הנגישות לא מופעלת. אפשר להפעיל ב: הגדרות > נגישות"
                if (svc.scrollBackward()) "גללתי אחורה" else "לא מצאתי אזור לגלול בו"
            }
            "screen_long_press" -> {
                val svc = MamiAccessibilityService.instance
                    ?: return "הרשאת הנגישות לא מופעלת. אפשר להפעיל ב: הגדרות > נגישות"
                if (svc.longPressText(a.query)) "לחצתי לחיצה ארוכה על \"${a.query}\"" else "לא מצאתי על המסך את \"${a.query}\""
            }
            "screen_wait" -> {
                // ההמתנה בפועל מתבצעת בתזמון הרצף (runSequence); כאן רק מדווחים.
                "ממתינה רגע שהמסך ייטען"
            }
            "screenshot" -> {
                val svc = MamiAccessibilityService.instance
                    ?: return "הרשאת הנגישות לא מופעלת. אפשר להפעיל ב: הגדרות > נגישות"
                if (Build.VERSION.SDK_INT < 30) {
                    "צילום מסך אוטומטי נתמך רק באנדרואיד 11 ומעלה. אפשר לצלם ידנית עם כפתורי עוצמת קול + הפעלה."
                } else if (svc.takeScreenshotGlobal()) {
                    "צילמתי צילום מסך. הוא נשמר בגלריה."
                } else {
                    "לא הצלחתי לצלם צילום מסך כרגע."
                }
            }
            "highlight" -> {
                val svc = MamiAccessibilityService.instance
                    ?: return "הרשאת הנגישות לא מופעלת. אפשר להפעיל ב: הגדרות > נגישות"
                if (!Settings.canDrawOverlays(context)) {
                    return "כדי לצייר על המסך איפה ללחוץ אני צריכה הרשאת \"הצגה מעל אפליקציות אחרות\". אפשר להפעיל אותה בהגדרות."
                }
                if (svc.highlightText(a.query, a.text.ifBlank { a.query }))
                    "סימנתי על המסך איפה ללחוץ: \"${a.query}\""
                else
                    "לא מצאתי על המסך את \"${a.query}\" כדי לסמן אותו"
            }
            "last_tap" -> {
                val txt = MamiAccessibilityService.lastTapText
                val t = MamiAccessibilityService.lastTapTime
                if (t == 0L) {
                    "עדיין לא ראיתי לחיצות. (צריך שהרשאת הנגישות תהיה פעילה; אני רואה על מה לוחצים, לא את תנועת האצבע עצמה.)"
                } else {
                    val agoSec = ((System.currentTimeMillis() - t) / 1000).toInt()
                    val kind = if (MamiAccessibilityService.lastTapLong) "לחיצה ארוכה" else "לחיצה"
                    val what = if (txt.isBlank()) "אלמנט ללא טקסט" else "\"$txt\""
                    "הלחיצה האחרונה שראיתי: $kind על $what, לפני $agoSec שניות"
                }
            }
            "open_app" -> {
                if (openApp(context, a.app)) "פתחתי את ${a.app}"
                else {
                    val url = webFallbackForApp(a.app)
                    launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    "האפליקציה ${a.app} לא מותקנת, אז פתחתי אותה בדפדפן"
                }
            }
            "install_app" -> {
                val name = a.app.ifBlank { a.query }
                if (name.isBlank()) return "איזו אפליקציה להתקין?"
                val rawPkg = a.app.trim()
                val pkg = if (rawPkg.contains(".") && !rawPkg.contains(" ")) rawPkg else knownPackageFor(name)
                val uri = if (pkg != null) {
                    Uri.parse("market://details?id=" + Uri.encode(pkg))
                } else {
                    Uri.parse("market://search?q=" + Uri.encode(name) + "&c=apps")
                }
                launchIntent(context, Intent(Intent.ACTION_VIEW, uri))
                val svc = MamiAccessibilityService.instance
                if (pkg != null && svc != null) {
                    // דף האפליקציה הספציפי נפתח - מאמי לוחצת "התקן" אוטומטית.
                    svc.tapPlayInstall { }
                    "פותחת את גוגל פליי ומתקינה את $name (את/ה רואה את ההתקנה מתבצעת)"
                } else {
                    "פתחתי את גוגל פליי. לחץ על התקן"
                }
            }
            "open_url" -> {
                val u = fixUrl(a.url) ?: return "לא הבנתי איזה אתר לפתוח"
                launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                "פתחתי את $u"
            }
            "navigate" -> {
                val q = a.query.ifBlank { a.text }
                if (q.isBlank()) return "לאן לנווט?"
                val u = "https://waze.com/ul?q=" + Uri.encode(q) + "&navigate=yes"
                launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                "פותחת ניווט אל $q"
            }
            "copy_text" -> {
                val t = a.text.ifBlank { a.query }
                if (t.isBlank()) "לא קיבלתי טקסט להעתיק"
                else if (copyToClipboard(context, t)) "העתקתי ללוח ✓"
                else "לא הצלחתי להעתיק ללוח"
            }
            "device_status" -> deviceStatus(context)
            "find_contact" -> {
                val who = a.contact.ifBlank { a.query }
                if (who.isBlank()) "את מי לחפש באנשי הקשר?"
                else findContactCard(context, who) ?: ("לא מצאתי איש קשר בשם \"" + who + "\"")
            }
            "backup_contacts" -> {
                val f = backupContactsToFile(context)
                if (f == null) "לא הצלחתי לגבות את אנשי הקשר (ייתכן שאין הרשאה או שאין אנשי קשר)"
                else "גיביתי את אנשי הקשר לקובץ " + f.name + " בתיקיית Documents/Mami. אפשר לשתף אותו או לייבא בטלפון אחר."
            }
            "youtube" -> {
                val q = a.query.ifBlank { a.text }
                if (q.isBlank()) return "מה לחפש ביוטיוב?"
                val u = "https://www.youtube.com/results?search_query=" + Uri.encode(q)
                launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                "מחפשת ביוטיוב: $q"
            }
            "alarm" -> {
                val parts = a.time.split(":")
                val h = parts.getOrNull(0)?.trim()?.toIntOrNull()
                val m = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
                if (h == null || h !in 0..23 || m !in 0..59) return "לא הבנתי באיזו שעה להגדיר"
                val i = Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, h)
                    .putExtra(AlarmClock.EXTRA_MINUTES, m)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, a.text.ifBlank { "מאמי" })
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                launchIntent(context, i)
                "הגדרתי שעון מעורר ל-" + String.format("%02d:%02d", h, m)
            }
            "timer" -> {
                if (a.seconds <= 0) return "לא הבנתי לכמה זמן להגדיר טיימר"
                val i = Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, a.seconds)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, a.text.ifBlank { "מאמי" })
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                launchIntent(context, i)
                "הגדרתי טיימר ל-" + fmtSeconds(a.seconds)
            }
            else -> runDeviceAction(context, a) ?: "אין לי פעולה כזו עדיין"
        }
    } catch (e: Exception) {
        "לא הצלחתי לבצע: ${e.javaClass.simpleName}"
    }
}

fun loadNotes(p: SharedPreferences): List<String> {
    return try {
        val arr = JSONArray(p.getString("notes_list", "[]") ?: "[]")
        (0 until arr.length()).map { arr.getString(it) }
    } catch (e: Exception) {
        emptyList()
    }
}

fun saveNotes(p: SharedPreferences, list: List<String>) {
    val arr = JSONArray()
    for (n in list.takeLast(300)) arr.put(n)
    p.edit().putString("notes_list", arr.toString()).apply()
}

fun loadConvs(prefs: SharedPreferences): List<Conv> {
    val s = prefs.getString("convs", "[]") ?: "[]"
    val arr = try {
        JSONArray(s)
    } catch (e: Exception) {
        JSONArray()
    }
    val out = ArrayList<Conv>()
    try {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val ms = o.getJSONArray("m")
            val list = ArrayList<ChatMsg>()
            for (j in 0 until ms.length()) {
                val mo = ms.getJSONObject(j)
                list.add(ChatMsg(mo.getBoolean("u"), mo.getString("t")))
            }
            out.add(Conv(o.getLong("id"), o.getString("title"), list))
        }
    } catch (e: Exception) {
        return emptyList()
    }
    return out
}

fun saveConvs(prefs: SharedPreferences, convs: List<Conv>) {
    val arr = JSONArray()
    for (c in convs) {
        val ms = JSONArray()
        for (m in c.msgs) {
            ms.put(JSONObject().put("u", m.fromUser).put("t", m.text))
        }
        arr.put(JSONObject().put("id", c.id).put("title", c.title).put("m", ms))
    }
    prefs.edit().putString("convs", arr.toString()).apply()
}

fun loadFacts(prefs: SharedPreferences): List<String> {
    val arr = try {
        JSONArray(prefs.getString("facts", "[]") ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }
    val out = ArrayList<String>()
    for (i in 0 until arr.length()) {
        val f = arr.optString(i, "")
        if (f.isNotBlank()) out.add(f)
    }
    return out
}

fun saveFacts(prefs: SharedPreferences, facts: List<String>) {
    val arr = JSONArray()
    for (f in facts) {
        arr.put(f)
    }
    prefs.edit().putString("facts", arr.toString()).apply()
}

class MainActivity : ComponentActivity() {
    companion object {
        var listenTick by mutableStateOf(0)
        var relock by mutableStateOf(0)
        var pip by mutableStateOf(false)
    }

    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        MamiTheme.preset = prefs.getInt("theme", 0).coerceIn(0, MamiTheme.presets.size)
        MamiTheme.compact = prefs.getBoolean("compact", false)
        MamiTheme.light = prefs.getBoolean("theme_light", true)
        MamiTheme.customHue = prefs.getFloat("theme_hue", 260f)
        MamiTheme.customSat = prefs.getFloat("theme_sat", 0.75f)
        MamiTheme.customLight = prefs.getFloat("theme_light", 0.6f)
        Direct.call = prefs.getBoolean("auto_call_direct", false)
        Direct.sms = prefs.getBoolean("auto_sms_direct", false)
        Direct.whatsapp = prefs.getBoolean("auto_whatsapp_direct", false)
        rescheduleAllReminders(this, prefs)
        rescheduleAllSchedActions(this, prefs)
        // עבודה כשהמסך נעול: מאמי מוצגת מעל מסך הנעילה ומדליקה את המסך כשהיא נפתחת
        // (למשל ממילת ההשכמה). פעולות שלא דורשות מסך (פנס, שליחה, טיימר וכו') ממילא
        // רצות ברקע דרך שירות ההשכמה גם כשנעול.
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        maybeDismissKeyguard()
        if (prefs.getBoolean("secure_screen", false)) {
            window.setFlags(
                android.view.WindowManager.LayoutParams.FLAG_SECURE,
                android.view.WindowManager.LayoutParams.FLAG_SECURE
            )
        }
        if (intent?.getBooleanExtra("listen", false) == true) listenTick++
        setContent {
            val scheme = if (MamiTheme.light) {
                lightColorScheme(
                    primary = OrbViolet,
                    background = BgColor,
                    surface = SurfaceColor,
                    onBackground = TextColor,
                    onSurface = TextColor
                )
            } else {
                // מצב כהה תואם לטוקנים של מאמי, כדי שגם רכיבי Material (דיאלוגים,
                // שדות טקסט) ישבו על אותה פלטה ולא יקפצו לסגול ברירת המחדל.
                darkColorScheme(
                    primary = OrbViolet,
                    background = BgColor,
                    surface = SurfaceColor,
                    onBackground = TextColor,
                    onSurface = TextColor
                )
            }
            // כל טקסט במאמי יורש את פונט Heebo אלא אם צוין אחרת.
            MaterialTheme(colorScheme = scheme) {
                CompositionLocalProvider(
                    LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = MamiFontFamily)
                ) {
                    MamiScreen()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("listen", false)) listenTick++
        maybeDismissKeyguard()
    }

    // כשמאמי נפתחת מעל מסך נעול (ממילת השכמה / התראה) - מבקשת להסיר את הנעילה כדי
    // שתוכל להמשיך לפעולות שדורשות מסך (פתיחת אפליקציות וכו'). במכשיר עם נעילה מאובטחת
    // (קוד/טביעת אצבע) אנדרואיד יבקש מהמשתמש לאמת - אי אפשר ולא נכון לעקוף את זה.
    // בנעילת החלקה פשוטה - הנעילה תוסר מיד.
    private fun maybeDismissKeyguard() {
        try {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
            if (km.isKeyguardLocked) {
                km.requestDismissKeyguard(this, null)
            }
        } catch (e: Exception) {
        }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        val prefs = getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("app_lock", false) && stoppedAt > 0 &&
            System.currentTimeMillis() - stoppedAt > 60000
        ) {
            relock++
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
    }
}
