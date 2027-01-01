package com.mami.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// ============================================================
// מסך הבית של מאמי בסגנון עוזר קולי: כדור חלקיקים/גלי-קול זוהר,
// רקע כהה עם גריד, כותרת, סטטוס, צ'יפים וגל קולי תחתון.
// קובץ נפרד ברמה העליונה (לא inline בתוך MamiScreen) כדי לא
// לחרוג ממגבלת מאמת הבייטקוד של ART.
// ============================================================

private val OrbTeal = Color(0xFF2EE6D6)
private val OrbBlue = Color(0xFF5A82F6)
private val OrbViol = Color(0xFF8B5CF6)
private val OrbPink = Color(0xFFEC4899)

// מיקום צבע לאורך הסקאלה טורקיז -> כחול -> סגול -> ורוד
private fun orbColor(t: Float): Color {
    val u = t.coerceIn(0f, 1f) * 3f
    return when {
        u < 1f -> lerp(OrbTeal, OrbBlue, u)
        u < 2f -> lerp(OrbBlue, OrbViol, u - 1f)
        else -> lerp(OrbViol, OrbPink, u - 2f)
    }
}

// סיבוב נקודה תלת-ממדית סביב ציר Y ואז X
private fun rotate(p: DoubleArray, ax: Double, ay: Double): DoubleArray {
    var (a, b, c) = Triple(p[0], p[1], p[2])
    val c2 = cos(ay); val s2 = sin(ay)
    val na = a * c2 + c * s2
    val nc = -a * s2 + c * c2
    a = na; c = nc
    val c1 = cos(ax); val s1 = sin(ax)
    val nb = b * c1 - c * s1
    val nc2 = b * s1 + c * c1
    b = nb; c = nc2
    return doubleArrayOf(a, b, c)
}

@Composable
fun ParticleOrb(dp: Dp) {
    val t = rememberInfiniteTransition(label = "orb")
    val spin by t.animateFloat(
        0f, (2 * PI).toFloat(),
        infiniteRepeatable(tween(42000, easing = LinearEasing)),
        label = "spin"
    )
    val breathe by t.animateFloat(
        0.97f, 1.03f,
        infiniteRepeatable(tween(3200), RepeatMode.Reverse),
        label = "breathe"
    )
    Canvas(modifier = Modifier.size(dp)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val R = (size.minDimension / 2f) * 0.82f * breathe
        val ax = -0.38
        val ay = 0.55 + spin

        // זוהר מאחור
        drawCircle(
            brush = Brush.radialGradient(
                listOf(OrbTeal.copy(alpha = 0.22f), OrbViol.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(cx, cy),
                radius = R * 1.7f
            ),
            radius = R * 1.7f,
            center = Offset(cx, cy)
        )

        // רצועות קו לאורך קווי רוחב (מראה של גלי-קול ארוגים)
        var lat = -78.0
        while (lat <= 78.0) {
            val la = lat * PI / 180.0
            var lon = 0.0
            while (lon < 360.0) {
                val lo = lon * PI / 180.0
                val rr = 1.0 + 0.055 * sin(lon * 0.12 + lat * 0.12) + 0.04 * sin(lat * 0.5)
                val p0 = doubleArrayOf(
                    rr * cos(la) * cos(lo),
                    rr * sin(la),
                    rr * cos(la) * sin(lo)
                )
                val p = rotate(p0, ax, ay)
                val depth = ((p[2] + 1.3) / 2.6).toFloat().coerceIn(0f, 1f)
                val px = cx + (p[0] * R).toFloat()
                val py = cy + (p[1] * R).toFloat()
                val ct = ((p[1] + 1.0) / 2.0 * 0.6 + (p[0] + 1.0) / 2.0 * 0.4).toFloat()
                drawCircle(
                    color = orbColor(1f - ct).copy(alpha = 0.10f + depth * 0.5f),
                    radius = 0.5f + depth * 1.7f,
                    center = Offset(px, py)
                )
                lon += 6.0
            }
            lat += 7.0
        }

        // ניצוצות חיצוניים
        var seed = 12345L
        fun rnd(): Double { seed = (seed * 1103515245L + 12345L) and 0x7fffffffL; return seed.toDouble() / 0x7fffffffL.toDouble() }
        for (i in 0 until 150) {
            val u = rnd() * 2 - 1
            val th = rnd() * 2 * PI
            val rad = 1.16 + rnd() * 0.2
            val s = sqrt(1 - u * u)
            val p0 = doubleArrayOf(rad * s * cos(th), rad * u, rad * s * sin(th))
            val p = rotate(p0, ax, ay)
            val depth = ((p[2] + 1.3) / 2.6).toFloat().coerceIn(0f, 1f)
            drawCircle(
                color = orbColor(rnd().toFloat()).copy(alpha = 0.15f + depth * 0.5f),
                radius = (rnd() * 1.3 + 0.3).toFloat(),
                center = Offset(cx + (p[0] * R).toFloat(), cy + (p[1] * R).toFloat())
            )
        }
    }
}

// גל קולי צבעוני דק
@Composable
fun VoiceWave(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxWidth().height(20.dp)) {
        val w = size.width; val h = size.height; val mid = h / 2f
        val path = androidx.compose.ui.graphics.Path()
        val steps = 48
        path.moveTo(0f, mid)
        for (i in 0..steps) {
            val x = w * i / steps
            val y = mid + (sin(i * 0.9) * (h * 0.32)).toFloat() * (0.5f + 0.5f * sin(i * 0.3).toFloat())
            path.lineTo(x, y)
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(listOf(OrbTeal, OrbViol, OrbPink)),
            style = Stroke(width = 2.2f, cap = StrokeCap.Round)
        )
    }
}

// אייקון צ'יפ פשוט
@Composable
private fun ChipIcon(kind: String, color: Color) {
    Canvas(modifier = Modifier.size(15.dp)) {
        val s = size.minDimension
        val st = Stroke(width = s * 0.10f, cap = StrokeCap.Round)
        when (kind) {
            "phone" -> {
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.22f, s * 0.18f); lineTo(s * 0.40f, s * 0.18f); lineTo(s * 0.48f, s * 0.40f)
                    lineTo(s * 0.34f, s * 0.52f); quadraticBezierTo(s * 0.55f, s * 0.75f, s * 0.72f, s * 0.70f)
                    lineTo(s * 0.82f, s * 0.80f); lineTo(s * 0.82f, s * 0.90f)
                    quadraticBezierTo(s * 0.40f, s * 0.92f, s * 0.14f, s * 0.42f)
                    quadraticBezierTo(s * 0.12f, s * 0.22f, s * 0.22f, s * 0.18f)
                }, color = color, style = st)
            }
            "music" -> {
                drawLine(color, Offset(s * 0.38f, s * 0.75f), Offset(s * 0.38f, s * 0.22f), st.width, StrokeCap.Round)
                drawLine(color, Offset(s * 0.78f, s * 0.68f), Offset(s * 0.78f, s * 0.15f), st.width, StrokeCap.Round)
                drawLine(color, Offset(s * 0.38f, s * 0.22f), Offset(s * 0.78f, s * 0.15f), st.width, StrokeCap.Round)
                drawCircle(color, s * 0.12f, Offset(s * 0.26f, s * 0.75f))
                drawCircle(color, s * 0.12f, Offset(s * 0.66f, s * 0.68f))
            }
            "nav" -> {
                drawCircle(color, s * 0.40f, Offset(s / 2, s / 2), style = st)
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.64f, s * 0.36f); lineTo(s * 0.44f, s * 0.44f)
                    lineTo(s * 0.36f, s * 0.64f); lineTo(s * 0.56f, s * 0.56f); close()
                }, color = color, style = st)
            }
            "calendar" -> {
                drawRoundRect(color, Offset(s * 0.16f, s * 0.22f), Size(s * 0.68f, s * 0.62f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.08f), style = st)
                drawLine(color, Offset(s * 0.16f, s * 0.40f), Offset(s * 0.84f, s * 0.40f), st.width)
                drawLine(color, Offset(s * 0.34f, s * 0.14f), Offset(s * 0.34f, s * 0.28f), st.width, StrokeCap.Round)
                drawLine(color, Offset(s * 0.66f, s * 0.14f), Offset(s * 0.66f, s * 0.28f), st.width, StrokeCap.Round)
            }
            "home" -> {
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.18f, s * 0.48f); lineTo(s * 0.5f, s * 0.18f); lineTo(s * 0.82f, s * 0.48f)
                }, color = color, style = st)
                drawPath(androidx.compose.ui.graphics.Path().apply {
                    moveTo(s * 0.28f, s * 0.44f); lineTo(s * 0.28f, s * 0.82f); lineTo(s * 0.72f, s * 0.82f); lineTo(s * 0.72f, s * 0.44f)
                }, color = color, style = st)
            }
            "sun" -> {
                drawCircle(color, s * 0.20f, Offset(s / 2, s / 2), style = st)
                for (k in 0 until 8) {
                    val a = k * PI / 4
                    val x1 = s / 2 + (cos(a) * s * 0.32).toFloat(); val y1 = s / 2 + (sin(a) * s * 0.32).toFloat()
                    val x2 = s / 2 + (cos(a) * s * 0.44).toFloat(); val y2 = s / 2 + (sin(a) * s * 0.44).toFloat()
                    drawLine(color, Offset(x1, y1), Offset(x2, y2), st.width, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun QuickChip(label: String, icon: String, iconColor: Color, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF14222E).copy(alpha = 0.55f))
            .border(1.dp, Color(0xFF6EA0B4).copy(alpha = 0.22f), RoundedCornerShape(24.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        ChipIcon(icon, iconColor)
        Text(label, color = Color(0xFFDBE6EC), fontSize = 13.sp)
    }
}

@Composable
fun MamiHome(
    modifier: Modifier,
    greetingLine: String,
    bigTitle: String,
    compact: Boolean,
    onChip: (String) -> Unit
) {
    Box(
        modifier = modifier.drawBehind {
            // גריד עדין
            val step = 34.dp.toPx()
            val gc = OrbTeal.copy(alpha = 0.045f)
            var gx = 0f
            while (gx < size.width) { drawLine(gc, Offset(gx, 0f), Offset(gx, size.height), 1f); gx += step }
            var gy = 0f
            while (gy < size.height) { drawLine(gc, Offset(0f, gy), Offset(size.width, gy), 1f); gy += step }
            // זוהר טורקיז מרכזי
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(OrbTeal.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(size.width / 2f, size.height * 0.5f),
                    radius = size.width * 0.8f
                ),
                radius = size.width * 0.8f,
                center = Offset(size.width / 2f, size.height * 0.5f)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.height(8.dp))
            Text(greetingLine, color = Color(0xFF9FB0BC), fontSize = 16.sp)
            Text(
                bigTitle,
                color = Color(0xFFF3F7F9),
                style = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.5).sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(top = 2.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                Canvas(Modifier.size(7.dp)) { drawCircle(OrbTeal) }
                Text("מחוברת ומאובטחת · מוכנה לפקודה", color = Color(0xFF79CDD4), fontSize = 12.5.sp)
            }

            ParticleOrb(if (compact) 230.dp else 290.dp)

            Text("לחיצה או פקודה קולית: \"היי מאמי\"", color = Color(0xFF8A99A4), fontSize = 12.5.sp)
            Spacer(Modifier.height(16.dp))

            val chips = listOf(
                Triple("שיחה מהירה", "phone", Color(0xFF6EE7B7)),
                Triple("נגן מוזיקה", "music", Color(0xFFF0ABFC)),
                Triple("ניווט הביתה", "nav", Color(0xFF7DD3FC)),
                Triple("מה בלו״ז שלי?", "calendar", Color(0xFFC4B5FD)),
                Triple("בית חכם", "home", Color(0xFF5EEAD4)),
                Triple("מזג האוויר", "sun", Color(0xFFFCD34D))
            )
            val prompts = listOf("חייג לאיש קשר", "נגן מוזיקה", "נווט הביתה", "מה יש לי ביומן היום?", "פתח בית חכם", "מה מזג האוויר היום?")
            for (r in 0 until 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(bottom = 9.dp)) {
                    for (c in 0 until 2) {
                        val idx = r * 2 + c
                        val (lbl, ic, col) = chips[idx]
                        QuickChip(lbl, ic, col) { onChip(prompts[idx]) }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            VoiceWave(Modifier.padding(top = 4.dp))
        }
    }
}
