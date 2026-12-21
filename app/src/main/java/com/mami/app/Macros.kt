@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.mami.app

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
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
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

data class MacroButton(
    val id: Long,
    val label: String,
    val command: String,
    val trigger: String,
    val color: Long
)

// סקיל = מיומנות. אם url ריק - זו מיומנות טקסטואלית (הוראות שמאמי קוראת).
// אם url מלא - זה "מחבר" חי מהאינטרנט: מאמי שולחת אליו את הקלט ב-POST ומקבלת
// תוצאה, בדיוק כמו מחבר/כלי בקלוד. ככה אפשר לחבר כל שירות/סקיל חיצוני למאמי.
data class Skill(val id: Long, val title: String, val text: String, val url: String = "", val auth: String = "")

// גוונים מעודנים ומאופקים (לא צבעי "סוכריות") לכפתורים האישיים.
val ButtonPalette = listOf<Long>(
    0xFF3F4A63, 0xFF6F675B, 0xFF4A5A4E, 0xFF5B6680,
    0xFF8C7250, 0xFF7D5A5A, 0xFF4E6273, 0xFF8A8F99
)

fun colorFromName(n: String): Long = when (n.trim().lowercase()) {
    "violet" -> ButtonPalette[0]
    "rose" -> ButtonPalette[1]
    "aqua" -> ButtonPalette[2]
    "green" -> ButtonPalette[3]
    "amber" -> ButtonPalette[4]
    "red" -> ButtonPalette[5]
    "blue" -> ButtonPalette[6]
    "gray" -> ButtonPalette[7]
    else -> ButtonPalette[0]
}

fun defaultButtons(): List<MacroButton> = listOf(
    MacroButton(1, "מזג אוויר", "מה מזג האוויר היום?", "", ButtonPalette[4]),
    MacroButton(2, "פנס", "תדליקי פנס", "", ButtonPalette[2]),
    MacroButton(3, "טיימר 10 דקות", "תגדירי טיימר ל-10 דקות", "", ButtonPalette[3]),
    MacroButton(4, "המכשיר שלי", "איזה מכשיר יש לי ומה מצב הסוללה?", "", ButtonPalette[6]),
    MacroButton(5, "הורדות", "מה יש בתיקיית ההורדות?", "", ButtonPalette[1]),
    MacroButton(6, "תדרוך בוקר", "תני לי תדרוך בוקר קצר: מה מזג האוויר, אילו תזכורות יש לי, ומה יש לי קרוב ביומן", "", ButtonPalette[0])
)

fun loadButtons(p: SharedPreferences): List<MacroButton> {
    if (!p.contains("buttons")) return defaultButtons()
    val arr = try {
        JSONArray(p.getString("buttons", "[]") ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }
    val out = ArrayList<MacroButton>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out.add(
            MacroButton(
                o.optLong("id"), o.optString("l"), o.optString("c"),
                o.optString("t"), o.optLong("k", ButtonPalette[0])
            )
        )
    }
    return out
}

fun saveButtons(p: SharedPreferences, list: List<MacroButton>) {
    val arr = JSONArray()
    for (b in list) {
        arr.put(
            JSONObject().put("id", b.id).put("l", b.label).put("c", b.command)
                .put("t", b.trigger).put("k", b.color)
        )
    }
    p.edit().putString("buttons", arr.toString()).apply()
}

fun loadSkills(p: SharedPreferences): List<Skill> {
    val arr = try {
        JSONArray(p.getString("skills", "[]") ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }
    val out = ArrayList<Skill>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        out.add(Skill(o.optLong("id"), o.optString("t"), o.optString("x"), o.optString("u"), o.optString("a")))
    }
    return out
}

fun saveSkills(p: SharedPreferences, list: List<Skill>) {
    val arr = JSONArray()
    for (s in list) {
        arr.put(JSONObject().put("id", s.id).put("t", s.title).put("x", s.text).put("u", s.url).put("a", s.auth))
    }
    p.edit().putString("skills", arr.toString()).apply()
}

fun skillsFor(skills: List<Skill>, question: String): String {
    val q = question.lowercase()
    val hits = skills.filter { s ->
        s.title.lowercase().split(" ", ",", "-").any { w -> w.length >= 3 && q.contains(w) }
    }.take(2)
    val sb = StringBuilder()
    for (s in hits) sb.append("מיומנות \"" + s.title + "\": " + s.text.take(1200) + "\n")
    // מחברים חיים: תמיד מציגים את כולם כדי שה-AI ידע שאפשר לקרוא להם ב-run_skill.
    val connectors = skills.filter { it.url.isNotBlank() }
    if (connectors.isNotEmpty()) {
        sb.append("מחברים חיצוניים זמינים (אפשר להפעיל עם run_skill, query=שם המחבר, text=הקלט לשליחה):\n")
        for (c in connectors) {
            val desc = if (c.text.isNotBlank()) " - " + c.text.take(200) else ""
            sb.append("• " + c.title + desc + "\n")
        }
    }
    return sb.toString().trim()
}

fun logAction(p: SharedPreferences, text: String) {
    val arr = try {
        JSONArray(p.getString("alog", "[]") ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }
    val t = java.text.SimpleDateFormat("dd/MM HH:mm", Locale.US).format(java.util.Date())
    val out = JSONArray()
    out.put(t + "  " + text.take(120))
    for (i in 0 until minOf(arr.length(), 39)) {
        out.put(arr.optString(i))
    }
    p.edit().putString("alog", out.toString()).apply()
}

fun loadLog(p: SharedPreferences): List<String> {
    val arr = try {
        JSONArray(p.getString("alog", "[]") ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }
    val out = ArrayList<String>()
    for (i in 0 until arr.length()) out.add(arr.optString(i))
    return out
}

fun actionToJson(a: MamiAction): JSONObject = JSONObject()
    .put("type", a.type).put("contact", a.contact).put("text", a.text).put("app", a.app)
    .put("city", a.city).put("day", a.day).put("query", a.query).put("url", a.url)
    .put("time", a.time).put("seconds", a.seconds)

fun queueActions(p: SharedPreferences, list: List<MamiAction>) {
    val arr = JSONArray()
    for (a in list) arr.put(actionToJson(a))
    p.edit().putString("queued", arr.toString()).apply()
}

fun hasQueued(p: SharedPreferences): Boolean {
    val s = p.getString("queued", "[]") ?: "[]"
    return s.length > 2
}

fun takeQueued(p: SharedPreferences): List<MamiAction> {
    val arr = try {
        JSONArray(p.getString("queued", "[]") ?: "[]")
    } catch (e: Exception) {
        JSONArray()
    }
    p.edit().putString("queued", "[]").apply()
    val out = ArrayList<MamiAction>()
    for (i in 0 until arr.length()) {
        val a = toAction(arr.optJSONObject(i))
        if (a != null) out.add(a)
    }
    return out
}

class ThemePreset(val name: String, val a: Color, val b: Color, val c: Color)

object MamiTheme {
    // פלטה מונוכרומטית ומעודנת (פרמיום): שלושת הגוונים בכל ערכה הם אותו גוון
    // בשלוש מדרגות בהירות - כך ה"סימן" של מאמי נראה כמו חומר יוקרתי שקט, ולא
    // כמו גרדיאנט רב-צבעוני שמזוהה מיד עם אפליקציות AI. ברירת המחדל: דיו (סלייט).
    val presets = listOf(
        // "ירוק" - ירוק NVIDIA חד על רקע אובסידיאן. ברירת המחדל.
        ThemePreset("ירוק", Color(0xFF76B900), Color(0xFF84CC16), Color(0xFF9DD04D)),
        // "דיו" - סלייט כהה ומאופק. רשמי, נקי, חסר-גיל.
        ThemePreset("דיו", Color(0xFF3F4A63), Color(0xFF5B6680), Color(0xFF8893A8)),
        // "ברונזה" - מתכתי חם ויוקרתי.
        ThemePreset("ברונזה", Color(0xFF8C7250), Color(0xFFA98E66), Color(0xFFCBB68E)),
        // "אבן" - ניטרלי חם (טאופ), רגוע ובוגר.
        ThemePreset("אבן", Color(0xFF6F675B), Color(0xFF8C8477), Color(0xFFB2A998)),
        // "אזוב" - ירוק-מרווה עמום, טבעי ושקט.
        ThemePreset("אזוב", Color(0xFF4A5A4E), Color(0xFF66786A), Color(0xFF93A48F))
    )
    // טוען את המראה השמור. משותף למסך הראשי ולחלונית העוזרת, כדי ששניהם ייראו אותו דבר.
    fun load(prefs: SharedPreferences) {
        preset = prefs.getInt("theme", 0).coerceIn(0, presets.size)
        compact = prefs.getBoolean("compact", false)
        light = prefs.getBoolean("theme_light", false)
        customHue = prefs.getFloat("theme_hue", 260f)
        customSat = prefs.getFloat("theme_sat", 0.75f)
        customLight = prefs.getFloat("theme_clight", 0.6f)
        // עקיפות צבע בשליטת צ'אט (אם המשתמש שינה מראה דרך השיחה)
        accentOverride = if (prefs.contains("ov_accent")) Color(prefs.getInt("ov_accent", 0)) else null
        bgOverride = if (prefs.contains("ov_bg")) Color(prefs.getInt("ov_bg", 0)) else null
        bubbleOverride = if (prefs.contains("ov_bubble")) Color(prefs.getInt("ov_bubble", 0)) else null
        textOverride = if (prefs.contains("ov_text")) Color(prefs.getInt("ov_text", 0)) else null
    }

    var preset by mutableStateOf(0)
    var compact by mutableStateOf(false)
    var light by mutableStateOf(false)

    // עקיפות צבע בשליטת צ'אט (null = ברירת מחדל). מאפשרות למשתמש לשנות כל צבע
    // מרכזי במראה פשוט על ידי אמירה בצ'אט, והשינוי חי ונשמר.
    var accentOverride by mutableStateOf<Color?>(null)
    var bgOverride by mutableStateOf<Color?>(null)
    var bubbleOverride by mutableStateOf<Color?>(null)
    var textOverride by mutableStateOf<Color?>(null)

    // צבע מותאם אישית - מעבר לארבע ערכות הקבועות, אפשר לבחור כל צבע
    var customHue by mutableStateOf(260f)
    var customSat by mutableStateOf(0.75f)
    var customLight by mutableStateOf(0.6f)

    private fun hslColor(hueShift: Float): Color {
        val h = ((customHue + hueShift) % 360f + 360f) % 360f
        val argb = android.graphics.Color.HSVToColor(floatArrayOf(h, customSat, customLight))
        return Color(argb)
    }

    fun customPreset(): ThemePreset = ThemePreset("מותאם אישית", hslColor(0f), hslColor(130f), hslColor(250f))

    fun activePreset(): ThemePreset =
        if (preset >= presets.size) customPreset() else presets[preset.coerceIn(0, presets.size - 1)]
}

object Direct {
    var call = false
    var sms = false
    var whatsapp = false
}

// ===== שפת עיצוב בהשראת אפל: חומר (material), טיפוגרפיה מדויקת, תנועה טבעית =====

// משטח "חומר": שכבה שקופה-למחצה עם קו אור עליון וצל עדין, שנותנת לכל שכבה
// (סרגל עליון, שורת קלט, גיליונות) היררכיה ומשקל - בלי להישען על ספריית טשטוש
// חיצונית שלא ניתן לבדוק חזותית כאן.
fun Modifier.glassSurface(
    color: Color,
    alpha: Float = 0.82f,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(0.dp),
    elevated: Boolean = true
): Modifier {
    var m: Modifier = this
    if (elevated) {
        m = m.shadow(
            elevation = 10.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.18f),
            spotColor = Color.Black.copy(alpha = 0.18f)
        )
    }
    return m
        .clip(shape)
        .background(color.copy(alpha = alpha), shape)
        .border(
            width = 0.6.dp,
            brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent)),
            shape = shape
        )
}

// סולם טיפוגרפיה עם מעקב (letter-spacing) ומרווח שורה (leading) ספציפיים לגודל:
// טקסט גדול נדחס קצת כדי לא "להתפרק", טקסט קטן מתרווח כדי להישאר קריא.
object MamiType {
    val display = TextStyle(fontFamily = MamiFontFamily, fontSize = 28.sp, lineHeight = 33.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.SemiBold)
    val title = TextStyle(fontFamily = MamiFontFamily, fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = (-0.2).sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontFamily = MamiFontFamily, fontSize = 16.5.sp, lineHeight = 23.sp, letterSpacing = 0.sp)
    val caption = TextStyle(fontFamily = MamiFontFamily, fontSize = 12.5.sp, lineHeight = 17.sp, letterSpacing = 0.1.sp)
}

// לחיצה "חיה": מגיבה מיד על נגיעה (לא מחכה לשחרור), עם קפיץ שקט (critically
// damped) שחוזר למקום - בלי קפיצה מלאכותית שלא נגרמה ממחווה אמיתית.
@Composable
fun Modifier.springyTap(label: String = "", onTap: () -> Unit): Modifier {
    // תמיד קוראים לפעולה העדכנית, ולא לזו שנשמרה בציור הראשון.
    val tap by rememberUpdatedState(onTap)
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    return this
        .semantics(mergeDescendants = true) {
            role = Role.Button
            if (label.isNotBlank()) contentDescription = label
            onClick { tap(); true }
        }
        .scale(scale.value)
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    scope.launch {
                        scale.animateTo(0.95f, animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh))
                    }
                    tryAwaitRelease()
                    scope.launch {
                        scale.animateTo(1f, animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium))
                    }
                },
                onTap = { tap() }
            )
        }
}

@Composable
fun ButtonsRow(
    buttons: List<MacroButton>,
    onPress: (MacroButton) -> Unit,
    onEdit: (MacroButton) -> Unit,
    onAdd: () -> Unit,
    onReorder: (List<MacroButton>) -> Unit
) {
    // לחיצה קצרה מפעילה את הכפתור, לחיצה ארוכה פותחת עריכה,
    // וגרירה מהידית (⠿) מזיזה את הכפתור לכל מקום שרוצים ברשת.
    val padV = if (MamiTheme.compact) 6.dp else 10.dp
    val positions = remember { mutableStateMapOf<Long, Rect>() }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (b in buttons) {
            val isDragging = draggingId == b.id
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .onGloballyPositioned { c -> positions[b.id] = c.boundsInParent() }
                    .offset {
                        if (isDragging) IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt())
                        else IntOffset.Zero
                    }
                    .zIndex(if (isDragging) 1f else 0f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceColor)
                    .border(1.dp, SubColor.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                    .pointerInput(b.id) {
                        detectTapGestures(onTap = { onPress(b) }, onLongPress = { onEdit(b) })
                    }
                    .padding(start = 14.dp, top = padV, bottom = padV, end = 2.dp)
            ) {
                // נקודת צבע קטנה במקום כפתור צבעוני שלם - מראה נקי ובוגר (כמו רשימת
                // פעולות ב-Gemini) שעדיין שומר על סימון צבע אישי לכל כפתור.
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(b.color))
                )
                Spacer(Modifier.width(9.dp))
                Text(b.label, color = TextColor, fontSize = 14.sp)
                Text(
                    "  ⠿",
                    color = TextColor.copy(alpha = 0.5f),
                    fontSize = 15.sp,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .pointerInput(b.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { draggingId = b.id; dragOffset = Offset.Zero },
                                onDrag = { change, amount -> change.consume(); dragOffset += amount },
                                onDragEnd = {
                                    val id = draggingId
                                    val myRect = id?.let { positions[it] }
                                    if (id != null && myRect != null) {
                                        val center = Offset(
                                            myRect.left + dragOffset.x + myRect.width / 2f,
                                            myRect.top + dragOffset.y + myRect.height / 2f
                                        )
                                        val targetId = positions.entries
                                            .filter { it.key != id }
                                            .minByOrNull { e ->
                                                val r = e.value
                                                val cx = r.left + r.width / 2f
                                                val cy = r.top + r.height / 2f
                                                val dx = cx - center.x
                                                val dy = cy - center.y
                                                dx * dx + dy * dy
                                            }?.key
                                        if (targetId != null) {
                                            val list = buttons.toMutableList()
                                            val from = list.indexOfFirst { it.id == id }
                                            val to = list.indexOfFirst { it.id == targetId }
                                            if (from >= 0 && to >= 0 && from != to) {
                                                val item = list.removeAt(from)
                                                list.add(to, item)
                                                onReorder(list)
                                            }
                                        }
                                    }
                                    draggingId = null
                                    dragOffset = Offset.Zero
                                },
                                onDragCancel = { draggingId = null; dragOffset = Offset.Zero }
                            )
                        }
                )
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, SubColor.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                .clickable { onAdd() }
                .padding(horizontal = 18.dp, vertical = padV),
            contentAlignment = Alignment.Center
        ) {
            PlusIcon(AccentColor)
        }
    }
}

@Composable
fun ButtonEditor(
    initial: MacroButton?,
    onSave: (MacroButton) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var command by remember { mutableStateOf(initial?.command ?: "") }
    var trigger by remember { mutableStateOf(initial?.trigger ?: "") }
    var color by remember { mutableStateOf(initial?.color ?: ButtonPalette[0]) }
    AlertDialog(
        containerColor = SurfaceColor,
        titleContentColor = TextColor,
        textContentColor = TextColor,
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "כפתור חדש" else "עריכת כפתור") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("שם הכפתור") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    label = { Text("מה מאמי תעשה בלחיצה (כמו שהיית אומר לה)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = trigger,
                    onValueChange = { trigger = it },
                    label = { Text("ביטוי בקול שמפעיל את זה (לא חובה)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in ButtonPalette) {
                        Box(
                            modifier = Modifier
                                .size(if (c == color) 34.dp else 28.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .clickable { color = c }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (label.isNotBlank() && command.isNotBlank()) {
                    onSave(
                        MacroButton(
                            initial?.id ?: System.currentTimeMillis(),
                            label.trim(), command.trim(), trigger.trim(), color
                        )
                    )
                }
            }) { Text("שמור") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("מחק", color = Color(0xFFF87171)) }
                }
                TextButton(onClick = onDismiss) { Text("ביטול") }
            }
        }
    )
}
