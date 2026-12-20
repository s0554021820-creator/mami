package com.mami.app

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

// =====================================================================
// שפת העיצוב של מאמי
//
// מוצר:   עוזרת קולית בעברית שעושה דברים בטלפון בשבילך, כשמדברים אליה.
// אופי:   חמה, קשובה, זריזה.
// עולם:   קול בתוך הבית - שולחן מטבח בערב, אור מנורה חם, מישהי שמקשיבה.
// רגעים:  סימן הקול של מאמי (גלי קול) כשהיא מקשיבה/מדברת, והכרטיסים העשירים
//         שבתוך השיחה (מפה, תמונה, מזג אוויר) - שם נמצא הצבע.
// חתימה:  גל הקול - חמישה פסים שזזים רק כשמאמי באמת מקשיבה או מדברת.
//
// השלד (רקע, משטחים, גבולות, טקסט) נשאר ניטרלי לגמרי (גרפיט), וצבע ההדגשה
// אחד, חם (גחלת), ומופיע רק בפעולה הראשית, בבחירה ובסימן הקול.
// =====================================================================

// ---------- פונט ----------
// Rubik: משפחה עברית-לטינית חמה וידידותית (Google Fonts, רישיון OFL), פונט משתנה
// אחד שמכסה את כל המשקלים. ה-wght נקבע במפורש לכל משקל, אחרת אנדרואיד מציג
// את כל המשקלים באותו עובי.
@OptIn(ExperimentalTextApi::class)
val MamiFontFamily = FontFamily(
    Font(R.font.rubik, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.rubik, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.rubik, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600)))
)

// ---------- רמפה ניטרלית (גרפיט) ----------
private val L_BG = Color(0xFFFAFAFA)
private val L_SURFACE = Color(0xFFFFFFFF)
private val L_RAISED = Color(0xFFF4F4F5)
private val L_TEXT = Color(0xFF171717)
private val L_SUB = Color(0xFF525252)
private val L_MUTED = Color(0xFF737373)

private val D_DEEP = Color(0xFF0F0F10)
private val D_BG = Color(0xFF141415)
private val D_SURFACE = Color(0xFF19191B)
private val D_RAISED = Color(0xFF232325)
private val D_TEXT = Color(0xFFEDEDED)
private val D_SUB = Color(0xFFA1A1A6)
private val D_MUTED = Color(0xFF85858B)

/** רקע הדף. */
val BgColor: Color get() = MamiTheme.bgOverride ?: (if (MamiTheme.light) L_BG else D_BG)
val BgColorBottom: Color get() = BgColor
/** משטח עמוק יותר (מגירה, חלונית צד). */
val DeepColor: Color get() = if (MamiTheme.light) L_RAISED else D_DEEP
/** כרטיס / משטח מורם. */
val SurfaceColor: Color get() = if (MamiTheme.light) L_SURFACE else D_SURFACE
/** נשאר לתאימות - אותו משטח כמו כרטיס (בלי שקיפות "זכוכית"). */
val SurfaceGlass: Color get() = SurfaceColor
/** משטח מורם צעד אחד: שורה פעילה, שדה קלט, בועת משתמש. */
val RaisedColor: Color get() = if (MamiTheme.light) L_RAISED else D_RAISED
val BubbleColor: Color get() = MamiTheme.bubbleOverride ?: RaisedColor

// שלושה תפקידי טקסט בלבד: ראשי, משני, מושתק.
val TextColor: Color get() = MamiTheme.textOverride ?: (if (MamiTheme.light) L_TEXT else D_TEXT)
val SubColor: Color get() = if (MamiTheme.light) L_SUB else D_SUB
val MutedColor: Color get() = if (MamiTheme.light) L_MUTED else D_MUTED

/** קו שיער: צבע הטקסט הראשי ב-8%. */
val Hairline: Color get() = TextColor.copy(alpha = 0.08f)

// ---------- הדגשה ----------
// בבהיר - הגוון המלא (ניגודיות 4.5:1 מול טקסט לבן). בכהה - מובהר, וטקסט כהה עליו.
val AccentColor: Color
    get() = MamiTheme.accentOverride
        ?: (if (MamiTheme.light) MamiTheme.activePreset().a else lerp(MamiTheme.activePreset().a, Color.White, 0.38f))
val OnAccent: Color get() = if (MamiTheme.light) Color.White else D_BG

// צבעים סמנטיים, מעומעמים כך שישבו בתוך הפלטה.
// בבהיר ירוק כהה יותר (#15803D) כדי שטקסט קטן יעמוד ב-4.5:1 מול לבן.
val PositiveColor: Color get() = if (MamiTheme.light) Color(0xFF15803D) else Color(0xFF4CC38A)
val NegativeColor: Color get() = if (MamiTheme.light) Color(0xFFDC2626) else Color(0xFFE5484D)

// שמות ישנים מתקופת ה"אורב" - נשארים רק כדי שקוד ישן ימשיך להתקמפל. כולם צבע ההדגשה.
val OrbViolet: Color get() = AccentColor
val OrbRose: Color get() = AccentColor
val OrbAqua: Color get() = AccentColor

/** רקע המסך: צבע אחיד (בלי גרדיאנט). */
fun mamiBackgroundBrush(): Brush = SolidColor(BgColor)

// ---------- תנועה ----------
/** עקומת התנועה היחידה באפליקציה. */
val MamiEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
const val DUR_FEEDBACK = 150
const val DUR_MENU = 200
const val DUR_ENTER = 360

// ---------- צורות ----------
val ControlShape = RoundedCornerShape(10.dp)
val CardShape = RoundedCornerShape(16.dp)
val PanelShape = RoundedCornerShape(20.dp)

// ---------- Material: סכימה מלאה, כדי שאף רכיב לא ייפול לסגול ברירת המחדל ----------
fun mamiColorScheme(): ColorScheme {
    val accent = AccentColor
    return if (MamiTheme.light) {
        lightColorScheme(
            primary = accent, onPrimary = OnAccent,
            primaryContainer = lerp(accent, L_SURFACE, 0.88f), onPrimaryContainer = L_TEXT,
            secondary = L_SUB, onSecondary = L_SURFACE,
            secondaryContainer = L_RAISED, onSecondaryContainer = L_TEXT,
            tertiary = L_SUB, onTertiary = L_SURFACE,
            tertiaryContainer = L_RAISED, onTertiaryContainer = L_TEXT,
            background = BgColor, onBackground = TextColor,
            surface = SurfaceColor, onSurface = TextColor,
            surfaceVariant = L_RAISED, onSurfaceVariant = L_SUB,
            surfaceTint = Color.Transparent,
            inverseSurface = L_TEXT, inverseOnSurface = L_SURFACE, inversePrimary = lerp(accent, Color.White, 0.38f),
            error = NegativeColor, onError = Color.White,
            errorContainer = lerp(NegativeColor, L_SURFACE, 0.88f), onErrorContainer = L_TEXT,
            outline = L_MUTED, outlineVariant = L_TEXT.copy(alpha = 0.08f),
            scrim = Color.Black,
            surfaceBright = L_SURFACE, surfaceDim = L_RAISED,
            surfaceContainerLowest = L_SURFACE, surfaceContainerLow = L_SURFACE,
            surfaceContainer = L_SURFACE, surfaceContainerHigh = L_SURFACE,
            surfaceContainerHighest = L_RAISED
        )
    } else {
        darkColorScheme(
            primary = accent, onPrimary = OnAccent,
            primaryContainer = lerp(accent, D_SURFACE, 0.8f), onPrimaryContainer = D_TEXT,
            secondary = D_SUB, onSecondary = D_BG,
            secondaryContainer = D_RAISED, onSecondaryContainer = D_TEXT,
            tertiary = D_SUB, onTertiary = D_BG,
            tertiaryContainer = D_RAISED, onTertiaryContainer = D_TEXT,
            background = BgColor, onBackground = TextColor,
            surface = SurfaceColor, onSurface = TextColor,
            surfaceVariant = D_RAISED, onSurfaceVariant = D_SUB,
            surfaceTint = Color.Transparent,
            inverseSurface = D_TEXT, inverseOnSurface = D_BG, inversePrimary = MamiTheme.activePreset().a,
            error = NegativeColor, onError = D_BG,
            errorContainer = lerp(NegativeColor, D_SURFACE, 0.8f), onErrorContainer = D_TEXT,
            outline = D_MUTED, outlineVariant = D_TEXT.copy(alpha = 0.08f),
            scrim = Color.Black,
            surfaceBright = D_RAISED, surfaceDim = D_BG,
            surfaceContainerLowest = D_DEEP, surfaceContainerLow = D_SURFACE,
            surfaceContainer = D_SURFACE, surfaceContainerHigh = D_RAISED,
            surfaceContainerHighest = D_RAISED
        )
    }
}

private fun mamiTypography(): Typography {
    val base = Typography()
    fun TextStyle.m() = copy(fontFamily = MamiFontFamily, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified)
    return Typography(
        displayLarge = base.displayLarge.m(), displayMedium = base.displayMedium.m(), displaySmall = base.displaySmall.m(),
        headlineLarge = base.headlineLarge.m(), headlineMedium = base.headlineMedium.m(), headlineSmall = base.headlineSmall.m(),
        titleLarge = base.titleLarge.m(), titleMedium = base.titleMedium.m(), titleSmall = base.titleSmall.m(),
        bodyLarge = base.bodyLarge.m(), bodyMedium = base.bodyMedium.m(), bodySmall = base.bodySmall.m(),
        labelLarge = base.labelLarge.m(), labelMedium = base.labelMedium.m(), labelSmall = base.labelSmall.m()
    )
}

private val MamiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

/** עוטף את כל מסכי מאמי: צבעים, פונט וצורות אחידים לכל רכיבי Material. */
@Composable
fun MamiMaterialTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = mamiColorScheme(), typography = mamiTypography(), shapes = MamiShapes) {
        CompositionLocalProvider(
            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = MamiFontFamily),
            content = content
        )
    }
}

// ---------- אייקונים ----------
private fun buildIcon(icon: MamiIcon, size: Dp, strokeDp: Float): ImageVector {
    // הקו נשאר 1.5dp בכל גודל תצוגה: יחידות ה-viewport הן 24, אז ממירים.
    val stroke = strokeDp * 24f / size.value
    val b = ImageVector.Builder(
        name = icon.name,
        defaultWidth = size,
        defaultHeight = size,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = icon.autoMirror
    )
    for (p in icon.paths) {
        b.addPath(
            pathData = addPathNodes(p),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = stroke,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
    return b.build()
}

/** אייקון קו אחד, בצבע של תפקיד הטקסט. ברירת מחדל 20dp עם קו של 1.5dp. */
@Composable
fun LineIcon(icon: MamiIcon, tint: Color = SubColor, size: Dp = 20.dp, contentDescription: String? = null, modifier: Modifier = Modifier) {
    val vector = remember(icon, size) { buildIcon(icon, size, 1.5f) }
    Icon(imageVector = vector, contentDescription = contentDescription, tint = tint, modifier = modifier.size(size))
}

/** כפתור אייקון: אזור נגיעה של 48dp (המינימום של אנדרואיד), אייקון 20dp, ותיאור קולי לקורא מסך. */
@Composable
fun IconTap(
    icon: MamiIcon,
    label: String,
    tint: Color = SubColor,
    modifier: Modifier = Modifier,
    background: Color = Color.Transparent,
    touch: Dp = 48.dp,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .size(touch)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled) { onClick() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        LineIcon(icon, tint = if (enabled) tint else tint.copy(alpha = 0.38f), size = iconSize)
    }
}

// ---------- כפתורים ----------
/** כפתור משני: משטח שקט עם קו שיער, באותו רדיוס של כל הפקדים. */
@Composable
fun MamiOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    content: @Composable RowScope.() -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = ControlShape,
        border = BorderStroke(1.dp, TextColor.copy(alpha = 0.14f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextColor, containerColor = Color.Transparent),
        contentPadding = contentPadding,
        content = content
    )
}

/** הפעולה הראשית של מסך. בכהה - אוף-וייט עם טקסט כהה, בבהיר - צבע ההדגשה. */
@Composable
fun MamiPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val container = if (MamiTheme.light) AccentColor else D_TEXT
    val onContainer = if (MamiTheme.light) OnAccent else D_BG
    Button(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = ControlShape,
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = onContainer),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        content = content
    )
}

/** משטח שקט: צבע אחיד וקו שיער. */
fun Modifier.quietSurface(color: Color, shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.clip(shape).background(color, shape).border(1.dp, Hairline, shape)

// ---------- חתימה: גל הקול של מאמי ----------
// חמישה פסים מעוגלים בצבע ההדגשה. סטטי כשמאמי במנוחה; זז רק כשהיא באמת מקשיבה
// (active=1) או מדברת/חושבת (active=2) - תנועה שמסבירה מצב, לא קישוט.
private val WAVE_REST = floatArrayOf(0.34f, 0.62f, 1f, 0.7f, 0.42f)

@Composable
fun VoiceMark(size: Dp, mode: Int = 0, color: Color = AccentColor, modifier: Modifier = Modifier, label: String? = null) {
    val phase = if (mode != 0) {
        val t = rememberInfiniteTransition(label = "voice")
        val p by t.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(if (mode == 1) 900 else 1400, easing = LinearEasing)),
            label = "phase"
        )
        p
    } else 0f
    val m = if (label != null) modifier.semantics { contentDescription = label } else modifier
    Canvas(modifier = m.size(size)) {
        val n = WAVE_REST.size
        val gap = this.size.width * 0.08f
        val barW = (this.size.width - gap * (n - 1)) / n
        for (i in 0 until n) {
            val rest = WAVE_REST[i]
            val h = if (mode == 0) rest else {
                val s = sin(2 * PI * (phase + i * 0.17)).toFloat()
                (rest * (0.62f + 0.38f * s)).coerceIn(0.18f, 1f)
            }
            val barH = this.size.height * h
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barW + gap), (this.size.height - barH) / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

// טוען את בחירות המראה של המשתמש (ערכה, כהה/בהיר, עקיפות צבע) - משותף לכל המסכים.
fun loadThemePrefs(prefs: android.content.SharedPreferences) {
    MamiTheme.preset = prefs.getInt("theme", 0).coerceIn(0, MamiTheme.presets.size)
    MamiTheme.compact = prefs.getBoolean("compact", false)
    MamiTheme.light = prefs.getBoolean("theme_light", true)
    MamiTheme.customHue = prefs.getFloat("theme_hue", 18f)
    MamiTheme.customSat = prefs.getFloat("theme_sat", 0.8f)
    MamiTheme.customLight = prefs.getFloat("theme_clight", 0.62f)
    // עקיפות צבע בשליטת צ'אט (אם המשתמש שינה מראה דרך השיחה)
    MamiTheme.accentOverride = if (prefs.contains("ov_accent")) Color(prefs.getInt("ov_accent", 0)) else null
    MamiTheme.bgOverride = if (prefs.contains("ov_bg")) Color(prefs.getInt("ov_bg", 0)) else null
    MamiTheme.bubbleOverride = if (prefs.contains("ov_bubble")) Color(prefs.getInt("ov_bubble", 0)) else null
    MamiTheme.textOverride = if (prefs.contains("ov_text")) Color(prefs.getInt("ov_text", 0)) else null
}
