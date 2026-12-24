package com.mami.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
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
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.Toast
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
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun MenuIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp).semantics { contentDescription = "תפריט" }) {
        val sw = 2.dp.toPx()
        for (i in 0..2) {
            val y = size.height * (0.28f + 0.22f * i)
            drawLine(
                color = color,
                start = Offset(size.width * 0.1f, y),
                end = Offset(size.width * 0.9f, y),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun PlusIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp).semantics { contentDescription = "הוספה" }) {
        val sw = 2.dp.toPx()
        drawLine(
            color = color,
            start = Offset(size.width * 0.5f, size.height * 0.15f),
            end = Offset(size.width * 0.5f, size.height * 0.85f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.15f, size.height * 0.5f),
            end = Offset(size.width * 0.85f, size.height * 0.5f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun MicIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val sw = 2.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.36f, h * 0.06f),
            size = Size(w * 0.28f, h * 0.52f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        drawArc(
            color = color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.22f, h * 0.28f),
            size = Size(w * 0.56f, h * 0.44f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.72f),
            end = Offset(w * 0.5f, h * 0.9f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.35f, h * 0.9f),
            end = Offset(w * 0.65f, h * 0.9f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun SendIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp).semantics { contentDescription = "שליחה" }) {
        val w = size.width
        val h = size.height
        val sw = 2.4.dp.toPx()
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.85f),
            end = Offset(w * 0.5f, h * 0.18f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.18f),
            end = Offset(w * 0.22f, h * 0.46f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.18f),
            end = Offset(w * 0.78f, h * 0.46f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

// אטב (attach) בקו אחד, באותו סגנון של שאר האייקונים: גלולה מוטה עם קו פנימי.
@Composable
fun AttachIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val sw = 2.dp.toPx()
        rotate(degrees = 40f, pivot = center) {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.40f, h * 0.12f),
                size = Size(w * 0.20f, h * 0.62f),
                cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                style = Stroke(width = sw)
            )
            drawLine(
                color = color,
                start = Offset(w * 0.50f, h * 0.26f),
                end = Offset(w * 0.50f, h * 0.60f),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        }
    }
}

// גלגל שיניים (settings) בקו אחד: עיגול עם שמונה שיניים קצרות סביבו.
@Composable
fun SettingsIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp).semantics { contentDescription = "הגדרות" }) {
        val c = center
        val sw = 2.dp.toPx()
        val r = size.minDimension * 0.24f
        drawCircle(color = color, radius = r, center = c, style = Stroke(width = sw))
        for (i in 0..7) {
            val a = Math.toRadians((i * 45).toDouble())
            val cosA = kotlin.math.cos(a).toFloat()
            val sinA = kotlin.math.sin(a).toFloat()
            drawLine(
                color = color,
                start = Offset(c.x + cosA * r * 1.2f, c.y + sinA * r * 1.2f),
                end = Offset(c.x + cosA * r * 1.55f, c.y + sinA * r * 1.55f),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        }
    }
}

// בועת שיחה (chat) בקו אחד: מלבן מעוגל עם זנב קטן.
@Composable
fun ChatIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val sw = 2.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.14f, h * 0.16f),
            size = Size(w * 0.72f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
            style = Stroke(width = sw)
        )
        drawLine(color, Offset(w * 0.32f, h * 0.64f), Offset(w * 0.28f, h * 0.82f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.28f, h * 0.82f), Offset(w * 0.46f, h * 0.64f), sw, cap = StrokeCap.Round)
    }
}

// טלפון בקו אחד.
@Composable
fun PhoneLineIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val sw = 2.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.30f, h * 0.12f),
            size = Size(w * 0.40f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = Stroke(width = sw)
        )
        drawLine(color, Offset(w * 0.43f, h * 0.78f), Offset(w * 0.57f, h * 0.78f), sw, cap = StrokeCap.Round)
    }
}

// מנעול בקו אחד.
@Composable
fun LockIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.then(Modifier.size(24.dp))) {
        val w = size.width
        val h = size.height
        val sw = 2.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.26f, h * 0.44f),
            size = Size(w * 0.48f, h * 0.42f),
            cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            style = Stroke(width = sw)
        )
        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.34f, h * 0.20f),
            size = Size(w * 0.32f, h * 0.36f),
            style = Stroke(width = sw)
        )
    }
}

// רמקול בקו אחד (עם גלי קול).
@Composable
fun SpeakerIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        val body = Path().apply {
            moveTo(w * 0.16f, h * 0.40f)
            lineTo(w * 0.30f, h * 0.40f)
            lineTo(w * 0.46f, h * 0.26f)
            lineTo(w * 0.46f, h * 0.74f)
            lineTo(w * 0.30f, h * 0.60f)
            lineTo(w * 0.16f, h * 0.60f)
            close()
        }
        drawPath(body, color = color, style = Stroke(width = sw, join = StrokeJoin.Round, cap = StrokeCap.Round))
        drawArc(color, -45f, 90f, false, Offset(w * 0.46f, h * 0.30f), Size(w * 0.24f, h * 0.40f), style = Stroke(width = sw, cap = StrokeCap.Round))
        drawArc(color, -45f, 90f, false, Offset(w * 0.52f, h * 0.20f), Size(w * 0.36f, h * 0.60f), style = Stroke(width = sw, cap = StrokeCap.Round))
    }
}

// רמקול מושתק בקו אחד (עם X).
@Composable
fun SpeakerOffIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        val body = Path().apply {
            moveTo(w * 0.12f, h * 0.40f)
            lineTo(w * 0.26f, h * 0.40f)
            lineTo(w * 0.42f, h * 0.26f)
            lineTo(w * 0.42f, h * 0.74f)
            lineTo(w * 0.26f, h * 0.60f)
            lineTo(w * 0.12f, h * 0.60f)
            close()
        }
        drawPath(body, color = color, style = Stroke(width = sw, join = StrokeJoin.Round, cap = StrokeCap.Round))
        drawLine(color, Offset(w * 0.58f, h * 0.38f), Offset(w * 0.86f, h * 0.62f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.86f, h * 0.38f), Offset(w * 0.58f, h * 0.62f), sw, cap = StrokeCap.Round)
    }
}

// העתקה בקו אחד: שני מלבנים מעוגלים חופפים.
@Composable
fun CopyIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawRoundRect(color, Offset(w * 0.34f, h * 0.14f), Size(w * 0.48f, h * 0.48f), CornerRadius(w * 0.08f, w * 0.08f), style = Stroke(width = sw))
        drawRoundRect(color, Offset(w * 0.16f, h * 0.36f), Size(w * 0.48f, h * 0.48f), CornerRadius(w * 0.08f, w * 0.08f), style = Stroke(width = sw))
    }
}

// אגודל למעלה (לייק) בקו אחד.
@Composable
fun ThumbUpIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        // שרוול קטן בצד
        drawRoundRect(color, Offset(w * 0.12f, h * 0.46f), Size(w * 0.20f, h * 0.40f), CornerRadius(w * 0.05f, w * 0.05f), style = Stroke(width = sw))
        val hand = Path().apply {
            moveTo(w * 0.38f, h * 0.46f)
            lineTo(w * 0.52f, h * 0.20f)
            cubicTo(w * 0.56f, h * 0.12f, w * 0.68f, h * 0.14f, w * 0.66f, h * 0.26f)
            lineTo(w * 0.62f, h * 0.42f)
            lineTo(w * 0.82f, h * 0.42f)
            cubicTo(w * 0.90f, h * 0.42f, w * 0.90f, h * 0.52f, w * 0.86f, h * 0.56f)
            lineTo(w * 0.78f, h * 0.80f)
            cubicTo(w * 0.75f, h * 0.86f, w * 0.70f, h * 0.86f, w * 0.64f, h * 0.86f)
            lineTo(w * 0.38f, h * 0.86f)
            close()
        }
        drawPath(hand, color = color, style = Stroke(width = sw, join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
}

// אגודל למטה (דיסלייק) בקו אחד.
@Composable
fun ThumbDownIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        rotate(degrees = 180f, pivot = center) {
            drawRoundRect(color, Offset(w * 0.12f, h * 0.46f), Size(w * 0.20f, h * 0.40f), CornerRadius(w * 0.05f, w * 0.05f), style = Stroke(width = sw))
            val hand = Path().apply {
                moveTo(w * 0.38f, h * 0.46f)
                lineTo(w * 0.52f, h * 0.20f)
                cubicTo(w * 0.56f, h * 0.12f, w * 0.68f, h * 0.14f, w * 0.66f, h * 0.26f)
                lineTo(w * 0.62f, h * 0.42f)
                lineTo(w * 0.82f, h * 0.42f)
                cubicTo(w * 0.90f, h * 0.42f, w * 0.90f, h * 0.52f, w * 0.86f, h * 0.56f)
                lineTo(w * 0.78f, h * 0.80f)
                cubicTo(w * 0.75f, h * 0.86f, w * 0.70f, h * 0.86f, w * 0.64f, h * 0.86f)
                lineTo(w * 0.38f, h * 0.86f)
                close()
            }
            drawPath(hand, color = color, style = Stroke(width = sw, join = StrokeJoin.Round, cap = StrokeCap.Round))
        }
    }
}

// שלוש נקודות אנכיות (תפריט).
@Composable
fun DotsIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val r = 1.7.dp.toPx()
        drawCircle(color, r, Offset(w * 0.5f, h * 0.28f))
        drawCircle(color, r, Offset(w * 0.5f, h * 0.5f))
        drawCircle(color, r, Offset(w * 0.5f, h * 0.72f))
    }
}

// שיתוף בקו אחד: שלוש נקודות מחוברות בקווים.
@Composable
fun ShareIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx(); val r = 2.6.dp.toPx()
        val a = Offset(w * 0.72f, h * 0.22f)
        val b = Offset(w * 0.28f, h * 0.5f)
        val c = Offset(w * 0.72f, h * 0.78f)
        drawLine(color, b, a, sw, cap = StrokeCap.Round)
        drawLine(color, b, c, sw, cap = StrokeCap.Round)
        drawCircle(color, r, a, style = Stroke(width = sw))
        drawCircle(color, r, b, style = Stroke(width = sw))
        drawCircle(color, r, c, style = Stroke(width = sw))
    }
}

// רענון בקו אחד: חץ מעגלי.
@Composable
fun RefreshIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawArc(color, -60f, 300f, false, Offset(w * 0.22f, h * 0.22f), Size(w * 0.56f, h * 0.56f), style = Stroke(width = sw, cap = StrokeCap.Round))
        // ראש חץ בקצה העליון-ימני
        drawLine(color, Offset(w * 0.74f, h * 0.18f), Offset(w * 0.78f, h * 0.36f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.78f, h * 0.36f), Offset(w * 0.60f, h * 0.34f), sw, cap = StrokeCap.Round)
    }
}

// מסמך בקו אחד: דף עם פינה מקופלת ושתי שורות.
@Composable
fun DocIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        val page = Path().apply {
            moveTo(w * 0.26f, h * 0.12f)
            lineTo(w * 0.60f, h * 0.12f)
            lineTo(w * 0.74f, h * 0.26f)
            lineTo(w * 0.74f, h * 0.88f)
            lineTo(w * 0.26f, h * 0.88f)
            close()
        }
        drawPath(page, color = color, style = Stroke(width = sw, join = StrokeJoin.Round))
        drawLine(color, Offset(w * 0.60f, h * 0.12f), Offset(w * 0.60f, h * 0.26f), sw)
        drawLine(color, Offset(w * 0.60f, h * 0.26f), Offset(w * 0.74f, h * 0.26f), sw)
        drawLine(color, Offset(w * 0.36f, h * 0.52f), Offset(w * 0.64f, h * 0.52f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.36f, h * 0.66f), Offset(w * 0.64f, h * 0.66f), sw, cap = StrokeCap.Round)
    }
}

// מעטפה בקו אחד.
@Composable
fun MailIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawRoundRect(color, Offset(w * 0.14f, h * 0.26f), Size(w * 0.72f, h * 0.48f), CornerRadius(w * 0.06f, w * 0.06f), style = Stroke(width = sw))
        drawLine(color, Offset(w * 0.16f, h * 0.30f), Offset(w * 0.5f, h * 0.54f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.84f, h * 0.30f), Offset(w * 0.5f, h * 0.54f), sw, cap = StrokeCap.Round)
    }
}

// X לסגירה בקו אחד.
@Composable
fun CloseIcon(color: Color, modifier: Modifier = Modifier, label: String = "סגירה") {
    Canvas(modifier = modifier.then(Modifier.size(24.dp)).semantics { contentDescription = label }) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawLine(color, Offset(w * 0.28f, h * 0.28f), Offset(w * 0.72f, h * 0.72f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.72f, h * 0.28f), Offset(w * 0.28f, h * 0.72f), sw, cap = StrokeCap.Round)
    }
}

// עיפרון (עריכה) בקו אחד.
@Composable
fun EditIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.then(Modifier.size(24.dp)).semantics { contentDescription = "עריכה" }) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawLine(color, Offset(w * 0.68f, h * 0.18f), Offset(w * 0.82f, h * 0.32f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.18f), Offset(w * 0.26f, h * 0.60f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.82f, h * 0.32f), Offset(w * 0.40f, h * 0.74f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.26f, h * 0.60f), Offset(w * 0.22f, h * 0.78f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.22f, h * 0.78f), Offset(w * 0.40f, h * 0.74f), sw, cap = StrokeCap.Round)
    }
}

// בית בקו אחד.
@Composable
fun HomeIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.then(Modifier.size(24.dp))) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        val roof = Path().apply {
            moveTo(w * 0.16f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.84f, h * 0.50f)
        }
        drawPath(roof, color = color, style = Stroke(width = sw, join = StrokeJoin.Round, cap = StrokeCap.Round))
        drawLine(color, Offset(w * 0.26f, h * 0.46f), Offset(w * 0.26f, h * 0.82f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.74f, h * 0.46f), Offset(w * 0.74f, h * 0.82f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.26f, h * 0.82f), Offset(w * 0.74f, h * 0.82f), sw, cap = StrokeCap.Round)
    }
}

// חץ סיבוב שמאלה בקו אחד.
@Composable
fun RotateLeftIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.then(Modifier.size(24.dp))) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawArc(color, 120f, 300f, false, Offset(w * 0.22f, h * 0.22f), Size(w * 0.56f, h * 0.56f), style = Stroke(width = sw, cap = StrokeCap.Round))
        drawLine(color, Offset(w * 0.22f, h * 0.30f), Offset(w * 0.22f, h * 0.50f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.22f, h * 0.30f), Offset(w * 0.40f, h * 0.34f), sw, cap = StrokeCap.Round)
    }
}

// חץ סיבוב ימינה בקו אחד.
@Composable
fun RotateRightIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.then(Modifier.size(24.dp))) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawArc(color, -60f, 300f, false, Offset(w * 0.22f, h * 0.22f), Size(w * 0.56f, h * 0.56f), style = Stroke(width = sw, cap = StrokeCap.Round))
        drawLine(color, Offset(w * 0.78f, h * 0.30f), Offset(w * 0.78f, h * 0.50f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.78f, h * 0.30f), Offset(w * 0.60f, h * 0.34f), sw, cap = StrokeCap.Round)
    }
}

// חץ אלכסוני (שימוש בהצעה) בקו אחד.
@Composable
fun ArrowUpRightIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.then(Modifier.size(24.dp))) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawLine(color, Offset(w * 0.32f, h * 0.68f), Offset(w * 0.68f, h * 0.32f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.40f, h * 0.32f), Offset(w * 0.68f, h * 0.32f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.32f), Offset(w * 0.68f, h * 0.60f), sw, cap = StrokeCap.Round)
    }
}

// שברון שמאלה בקו אחד.
@Composable
fun ChevronLeftIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.then(Modifier.size(24.dp))) {
        val w = size.width; val h = size.height; val sw = 2.2.dp.toPx()
        drawLine(color, Offset(w * 0.60f, h * 0.24f), Offset(w * 0.36f, h * 0.50f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.36f, h * 0.50f), Offset(w * 0.60f, h * 0.76f), sw, cap = StrokeCap.Round)
    }
}

// שברון ימינה בקו אחד.
@Composable
fun ChevronRightIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.then(Modifier.size(24.dp))) {
        val w = size.width; val h = size.height; val sw = 2.2.dp.toPx()
        drawLine(color, Offset(w * 0.40f, h * 0.24f), Offset(w * 0.64f, h * 0.50f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.64f, h * 0.50f), Offset(w * 0.40f, h * 0.76f), sw, cap = StrokeCap.Round)
    }
}

// מידע (i בתוך עיגול) בקו אחד.
@Composable
fun InfoIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.then(Modifier.size(24.dp))) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawCircle(color, size.minDimension * 0.34f, center, style = Stroke(width = sw))
        drawLine(color, Offset(w * 0.5f, h * 0.44f), Offset(w * 0.5f, h * 0.68f), sw, cap = StrokeCap.Round)
        drawCircle(color, 1.1.dp.toPx(), Offset(w * 0.5f, h * 0.33f))
    }
}

// מיקרופון מושתק בקו אחד (מיקרופון עם קו חוצה).
@Composable
fun MicOffIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawRoundRect(color, Offset(w * 0.36f, h * 0.06f), Size(w * 0.28f, h * 0.52f), CornerRadius(w * 0.14f, w * 0.14f), style = Stroke(width = sw))
        drawArc(color, 0f, 180f, false, Offset(w * 0.22f, h * 0.28f), Size(w * 0.56f, h * 0.44f), style = Stroke(width = sw, cap = StrokeCap.Round))
        drawLine(color, Offset(w * 0.5f, h * 0.72f), Offset(w * 0.5f, h * 0.9f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.35f, h * 0.9f), Offset(w * 0.65f, h * 0.9f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.16f, h * 0.12f), Offset(w * 0.84f, h * 0.84f), sw, cap = StrokeCap.Round)
    }
}

// תמונה בקו אחד: מסגרת עם שמש והר.
@Composable
fun ImageIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawRoundRect(color, Offset(w * 0.14f, h * 0.2f), Size(w * 0.72f, h * 0.6f), CornerRadius(w * 0.08f, w * 0.08f), style = Stroke(width = sw))
        drawCircle(color, w * 0.06f, Offset(w * 0.34f, h * 0.38f), style = Stroke(width = sw))
        val mountain = Path().apply {
            moveTo(w * 0.18f, h * 0.74f)
            lineTo(w * 0.40f, h * 0.52f)
            lineTo(w * 0.56f, h * 0.66f)
            lineTo(w * 0.68f, h * 0.54f)
            lineTo(w * 0.82f, h * 0.70f)
        }
        drawPath(mountain, color = color, style = Stroke(width = sw, join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
}

// מצלמה בקו אחד.
@Composable
fun CameraIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawRoundRect(color, Offset(w * 0.12f, h * 0.3f), Size(w * 0.76f, h * 0.5f), CornerRadius(w * 0.1f, w * 0.1f), style = Stroke(width = sw))
        drawLine(color, Offset(w * 0.36f, h * 0.3f), Offset(w * 0.44f, h * 0.2f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.44f, h * 0.2f), Offset(w * 0.56f, h * 0.2f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.56f, h * 0.2f), Offset(w * 0.64f, h * 0.3f), sw, cap = StrokeCap.Round)
        drawCircle(color, w * 0.13f, Offset(w * 0.5f, h * 0.56f), style = Stroke(width = sw))
    }
}

// מקלדת בקו אחד.
@Composable
fun KeyboardIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width; val h = size.height; val sw = 2.dp.toPx()
        drawRoundRect(color, Offset(w * 0.1f, h * 0.28f), Size(w * 0.8f, h * 0.44f), CornerRadius(w * 0.08f, w * 0.08f), style = Stroke(width = sw))
        val y1 = h * 0.42f; val y2 = h * 0.58f
        for (x in listOf(0.24f, 0.4f, 0.56f, 0.72f)) drawCircle(color, 0.9.dp.toPx(), Offset(w * x, y1))
        drawLine(color, Offset(w * 0.32f, y2), Offset(w * 0.68f, y2), sw, cap = StrokeCap.Round)
    }
}

@Composable
fun UserBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(22.dp, 22.dp, 22.dp, 6.dp))
                .background(BubbleColor)
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Text(text, color = TextColor, fontSize = 17.sp)
        }
    }
}

// ממיר Markdown פשוט לטקסט מעוצב: **מודגש**, *נטוי*, כותרות (#), ותבליטים (-, *).
// כך שמאמי יכולה לכתוב עם הדגשות ואמוג'ים והמשתמש יראה עיצוב אמיתי, לא כוכביות.
fun mamiMarkdown(raw: String): AnnotatedString {
    // רשת ביטחון אחרונה: אם נשארו רצפי בריחה כטקסט, ממירים לשורות אמיתיות
    val text = raw.replace("\\n", "\n").replace("\\t", " ").replace("\\r", "")
    return buildAnnotatedString {
        val lines = text.split("\n")
        for ((idx, lineRaw) in lines.withIndex()) {
            var line = lineRaw
            var headerBold = false
            // כותרות ## / # -> שורה מודגשת (בלי הסימן)
            val hdr = Regex("^\\s{0,3}#{1,6}\\s+").find(line)
            if (hdr != null) { line = line.substring(hdr.range.last + 1); headerBold = true }
            // תבליטים בתחילת שורה: -, *, • -> •
            val bullet = Regex("^(\\s*)[-*•]\\s+").find(line)
            if (bullet != null) {
                append(bullet.groupValues[1])
                append("• ")
                line = line.substring(bullet.range.last + 1)
            }
            if (headerBold) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendInline(line) }
            } else {
                appendInline(line)
            }
            if (idx != lines.lastIndex) append("\n")
        }
    }
}

// מעבד הדגשות בתוך שורה: **מודגש** / __מודגש__ ו-*נטוי* / _נטוי_.
private fun androidx.compose.ui.text.AnnotatedString.Builder.appendInline(line: String) {
    var i = 0
    val n = line.length
    while (i < n) {
        // קישור: http(s)://... -> לחיץ (באותו גוון accent, עם קו תחתון)
        if (line.startsWith("http://", i) || line.startsWith("https://", i)) {
            var j = i
            while (j < n && !line[j].isWhitespace()) j++
            var endUrl = j
            while (endUrl > i && line[endUrl - 1] in ".,;:!?)]־") endUrl--
            val url = line.substring(i, endUrl)
            withLink(
                LinkAnnotation.Url(
                    url,
                    TextLinkStyles(SpanStyle(color = AccentColor, textDecoration = TextDecoration.Underline))
                )
            ) { append(url) }
            i = endUrl
            continue
        }
        // מודגש: ** או __
        if (i + 1 < n && ((line[i] == '*' && line[i + 1] == '*') || (line[i] == '_' && line[i + 1] == '_'))) {
            val marker = line.substring(i, i + 2)
            val end = line.indexOf(marker, i + 2)
            if (end > i + 1) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(line.substring(i + 2, end)) }
                i = end + 2
                continue
            }
        }
        // נטוי: *בודד* בלבד (לא _ כדי לא לשבור snake_case/קבצים/כתובות)
        if (line[i] == '*') {
            val end = line.indexOf('*', i + 1)
            if (end > i && end - i > 1) {
                val inner = line.substring(i + 1, end)
                if (inner.isNotBlank() && (!inner.contains(' ') || inner.length < 40)) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(inner) }
                    i = end + 1
                    continue
                }
            }
        }
        append(line[i])
        i++
    }
}

// עוטף רצפי ספרות/שעות (כמו 9:39, 15%, 1.5) בסימני LRM כדי שבעברית הפיסוק
// (נקודה, נקודתיים, אחוז) יישאר צמוד למספר ולא "יקפוץ" לצד השני.
private fun lrmNumbers(s: String): String {
    if (s.contains("http")) return s // לא נוגעים בכתובות - מטופלות בנפרד כקישור
    return Regex("[0-9][0-9:.,/%\\-]*[0-9]|[0-9]+%?|[0-9]").replace(s) { "\u200E" + it.value + "\u200E" }
}

// בלוק קוד/טקסט מוקלד: גופן רוחב-קבוע על כרטיס פנימי, עם גלילה אופקית עדינה.
@Composable
fun CodeBlock(code: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BubbleColor)
            .padding(14.dp)
    ) {
        Text(
            code,
            color = TextColor,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
        )
    }
}

// מנוע רינדור אחיד לתשובות מאמי (בסגנון Gemini): מפרק את התשובה לבלוקים מסודרים
// - פסקאות, כותרות קצרות, רשימות בולטים/ממוספרות, קוד וציטוט - עם מרווחים קבועים
// (12dp בין פסקאות, 6dp בין שורות ברשימה), במקום בלוק טקסט אחד גולמי שמתעקם.
@Composable
fun MamiBlocks(text: String, color: Color = TextColor) {
    val raw = text.replace("\\n", "\n").replace("\\t", " ").replace("\\r", "")
    val lines = raw.split("\n")
    val hdr = Regex("^#{1,6}\\s+")
    val bul = Regex("^([-*•]|\\d+[.)])\\s+")
    Column(modifier = Modifier.fillMaxWidth()) {
        var i = 0
        var first = true
        while (i < lines.size) {
            val t = lines[i].trim()
            when {
                t.isEmpty() -> { i++ }
                t.startsWith("```") -> {
                    if (!first) Spacer(Modifier.height(12.dp)); first = false
                    val sb = StringBuilder()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) { if (sb.isNotEmpty()) sb.append("\n"); sb.append(lines[i]); i++ }
                    if (i < lines.size) i++
                    CodeBlock(sb.toString())
                }
                hdr.containsMatchIn(t) -> {
                    if (!first) Spacer(Modifier.height(12.dp)); first = false
                    Text(t.replace(hdr, ""), color = color, fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
                }
                t.startsWith(">") -> {
                    if (!first) Spacer(Modifier.height(12.dp)); first = false
                    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                        Box(modifier = Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(AccentColor))
                        Spacer(Modifier.width(10.dp))
                        Text(mamiMarkdown(lrmNumbers(t.removePrefix(">").trim())), color = SubColor, fontSize = 16.sp, lineHeight = 24.sp)
                    }
                    i++
                }
                bul.containsMatchIn(t) -> {
                    if (!first) Spacer(Modifier.height(12.dp)); first = false
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        while (i < lines.size) {
                            val lt = lines[i].trim()
                            val m = bul.find(lt) ?: break
                            val marker = if (lt.first().isDigit()) lt.substringBefore(' ') else "•"
                            val body = lt.substring(m.range.last + 1)
                            Row(verticalAlignment = Alignment.Top) {
                                Text("$marker ", color = color, fontSize = 17.sp, lineHeight = 25.sp)
                                Text(mamiMarkdown(lrmNumbers(body)), color = color, fontSize = 17.sp, lineHeight = 25.sp, modifier = Modifier.weight(1f))
                            }
                            i++
                        }
                    }
                }
                else -> {
                    val sb = StringBuilder()
                    while (i < lines.size) {
                        val lt = lines[i].trim()
                        if (lt.isEmpty() || lt.startsWith("```") || hdr.containsMatchIn(lt) || bul.containsMatchIn(lt) || lt.startsWith(">")) break
                        if (sb.isNotEmpty()) sb.append("\n")
                        sb.append(lines[i])
                        i++
                    }
                    if (!first) Spacer(Modifier.height(12.dp)); first = false
                    Text(mamiMarkdown(lrmNumbers(sb.toString())), color = color, fontSize = 17.sp, lineHeight = 25.sp)
                }
            }
        }
    }
}

// כפתור אייקון קטן בסוף הודעה - בדיוק בסגנון Gemini: אייקון בלבד (בלי טקסט),
// עגול, בגוון אחיד עדין, מתבהר כשהוא פעיל (למשל לייק שנבחר).
@Composable
private fun IconAction(glyph: String, active: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(glyph, fontSize = 16.sp, color = if (active) AccentColor else SubColor)
    }
}

@Composable
private fun IconAction(icon: @Composable (Color) -> Unit, active: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        icon(if (active) AccentColor else SubColor)
    }
}

// שורת פריט בתפריט עם אייקון קו מוביל + טקסט.
@Composable
fun MenuRow(icon: @Composable (Color) -> Unit, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        icon(SubColor)
        Spacer(Modifier.width(12.dp))
        Text(label, color = TextColor, fontSize = 14.sp)
    }
}

@Composable
fun AssistantText(
    text: String,
    onSpeak: ((String) -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null,
    onExportDocs: ((String) -> Unit)? = null,
    onGmailDraft: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(modifier = Modifier.padding(top = 4.dp, end = 12.dp)) { OrbDot(22.dp) }
        Column(modifier = Modifier.weight(1f)) {
            Text(mamiMarkdown(text), color = TextColor, fontSize = 17.sp, lineHeight = 26.sp)
            if (text.trim().length > 1) {
                Spacer(Modifier.height(4.dp))
                // משוב: 0 = ללא, 1 = לייק, -1 = דיסלייק (בדיוק כמו 👍👎 של Gemini)
                var vote by remember(text) { mutableStateOf(0) }
                fun copyText() {
                    try {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("מאמי", text))
                        Toast.makeText(context, "הועתק", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                    }
                }
                fun shareText() {
                    try {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(send, "שיתוף").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (e: Exception) {
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (onSpeak != null) {
                        IconAction({ SpeakerIcon(it) }) { onSpeak(text) }
                    }
                    IconAction({ CopyIcon(it) }) { copyText() }
                    IconAction({ ThumbUpIcon(it) }, active = vote == 1) {
                        vote = if (vote == 1) 0 else 1
                        if (vote == 1) Toast.makeText(context, "תודה על המשוב", Toast.LENGTH_SHORT).show()
                    }
                    IconAction({ ThumbDownIcon(it) }, active = vote == -1) {
                        vote = if (vote == -1) 0 else -1
                        if (vote == -1) Toast.makeText(context, "תודה, אשתדל להשתפר", Toast.LENGTH_SHORT).show()
                    }
                    // תפריט שלוש־הנקודות - נפתח כלפי מעלה, בדיוק כמו ב-Gemini
                    Box {
                        IconAction({ DotsIcon(it) }) { menuOpen = true }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            offset = DpOffset(0.dp, (-200).dp)
                        ) {
                            if (onRegenerate != null) {
                                DropdownMenuItem(
                                    text = { MenuRow({ RefreshIcon(it) }, "צרי תשובה מחדש") },
                                    onClick = { menuOpen = false; onRegenerate() }
                                )
                            }
                            DropdownMenuItem(
                                text = { MenuRow({ ShareIcon(it) }, "שיתוף") },
                                onClick = { menuOpen = false; shareText() }
                            )
                            if (onExportDocs != null) {
                                DropdownMenuItem(
                                    text = { MenuRow({ DocIcon(it) }, "ייצוא אל Docs") },
                                    onClick = { menuOpen = false; onExportDocs(text) }
                                )
                            }
                            if (onGmailDraft != null) {
                                DropdownMenuItem(
                                    text = { MenuRow({ MailIcon(it) }, "יצירת טיוטה ב-Gmail") },
                                    onClick = { menuOpen = false; onGmailDraft(text) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmCard(text: String, onYes: () -> Unit, onNo: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceColor)
            .border(
                1.dp,
                AccentColor.copy(alpha = 0.5f),
                RoundedCornerShape(16.dp)
            )
            .padding(18.dp)
    ) {
        Text(text, color = TextColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onYes,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentColor,
                    contentColor = OnAccent
                )
            ) { Text("אישור") }
            TextButton(onClick = onNo) { Text("ביטול", color = AccentColor) }
        }
    }
}

@Composable
fun YouTubePlayer(videoId: String, onClose: () -> Unit, onOpenApp: () -> Unit) {
    // נגן אמיתי דרך ה-IFrame API של יוטיוב (לא iframe "עיוור") כדי שנוכל לתפוס
    // שגיאות הטמעה (וידאו שבעליו חסם הטמעה, תוכן מוגבל גיל וכו') ולהציג הודעה
    // ברורה במקום מסך שחור סתום, במקום להישאר תקועים בלי שום הסבר.
    var playerError by remember(videoId) { mutableStateOf(false) }
    var playerStarted by remember(videoId) { mutableStateOf(false) }
    val uiHandler = remember { Handler(Looper.getMainLooper()) }
    // חלק מהכשלים (למשל חסימת עוגיות צד-שלישי שהודאטה של יוטיוב צריכה) לא מגיעים
    // כ"onError" מה-API בכלל - הנגן פשוט נשאר שחור בלי שום אירוע. לכן יש גם בדיקת
    // טיימאאוט: אם תוך כמה שניות הנגן לא דיווח שהוא באמת מתחיל לנגן, מציגים את
    // אותה הודעת שגיאה כדי שלא יישאר מסך שחור סתום בלי שום הסבר.
    LaunchedEffect(videoId) {
        delay(7000)
        if (!playerStarted && !playerError) playerError = true
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceColor)
    ) {
        if (playerError) {
            Box(
                modifier = Modifier.fillMaxWidth().height(210.dp).background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "הסרטון הזה לא ניתן לצפייה בתוך מאמי (חסום להטמעה). אפשר לפתוח אותו ביוטיוב.",
                    color = Color.White,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(210.dp),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        // טעינה ישירה של נגן ההטמעה הרשמי של יוטיוב דרך youtube.com (https
                        // בלבד) - אמין יותר מ-IFrame API עם origin מזויף, וגם בלי גשר JS
                        // ובלי mixed-content, כך שאין משטח-תקיפה מיותר בתוך הנגן.
                        webChromeClient = WebChromeClient()
                        setBackgroundColor(android.graphics.Color.BLACK)
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                playerStarted = true
                            }
                            @Deprecated("נתמך לגרסאות ישנות")
                            override fun onReceivedError(
                                view: WebView?, errorCode: Int, description: String?, failingUrl: String?
                            ) {
                                // רק כשל של עמוד הנגן עצמו (לא משאב משני) מציג הודעת נפילה.
                                if (failingUrl != null && failingUrl.contains("/embed/")) {
                                    uiHandler.post { playerError = true }
                                }
                            }
                        }
                    }
                },
                update = { wv ->
                    if (wv.tag != videoId) {
                        wv.tag = videoId
                        // מנקים את מזהה הסרטון לתווים חוקיים בלבד (אותיות/ספרות/_/-), כדי
                        // שטקסט מה-AI/חיפוש לא יוכל "להזריק" משהו לכתובת.
                        val safeId = videoId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(16)
                        wv.loadUrl("https://www.youtube.com/embed/$safeId?autoplay=1&playsinline=1&rel=0&modestbranding=1")
                    }
                },
                onRelease = { wv -> wv.destroy() }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onOpenApp) { Text("פתח ביוטיוב", color = AccentColor) }
            TextButton(onClick = onClose) { Text("סגור נגן", color = AccentColor) }
        }
    }
}

@Composable
fun LocalPlayer(uri: Uri, title: String, onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceColor)
    ) {
        Text(
            title,
            color = TextColor,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(220.dp),
            factory = { ctx ->
                VideoView(ctx).apply {
                    val mc = MediaController(ctx)
                    mc.setAnchorView(this)
                    setMediaController(mc)
                    setVideoURI(uri)
                    setOnPreparedListener { mp -> mp.start() }
                }
            },
            onRelease = { v -> v.stopPlayback() }
        )
        TextButton(onClick = onClose) { Text("סגור נגן", color = AccentColor) }
    }
}

@Composable
fun MicBox(listening: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        1f,
        1.25f,
        infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "scale"
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(AccentColor)
            .clickable { onClick() }
            .semantics { contentDescription = "דיבור"; role = Role.Button },
        contentAlignment = Alignment.Center
    ) {
        if (listening) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(AccentColor.copy(alpha = 0.30f))
            )
        }
        MicIcon(OnAccent)
    }
}

fun greeting(): String {
    val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return when {
        h in 5..11 -> "בוקר טוב"
        h in 12..17 -> "צהריים טובים"
        h in 18..21 -> "ערב טוב"
        else -> "לילה טוב"
    }
}

@Composable
fun OrbDot(dp: Dp) {
    Canvas(modifier = Modifier.size(dp)) {
        val r = this.size.minDimension / 2
        val c = center
        drawCircle(
            brush = Brush.radialGradient(listOf(OrbViolet, Color.Transparent), center = Offset(c.x - r * 0.3f, c.y - r * 0.2f), radius = r * 1.1f),
            radius = r,
            center = c
        )
        drawCircle(
            brush = Brush.radialGradient(listOf(OrbRose, Color.Transparent), center = Offset(c.x + r * 0.4f, c.y + r * 0.3f), radius = r * 1.0f),
            radius = r,
            center = c
        )
    }
}

@Composable
fun MamiOrb(dp: Dp, mode: Int) {
    val t = rememberInfiniteTransition(label = "orb")
    val spin = when (mode) {
        1 -> 3600
        2 -> 2600
        else -> 16000
    }
    val rot by t.animateFloat(
        0f,
        360f,
        infiniteRepeatable(tween(spin, easing = LinearEasing)),
        label = "rot"
    )
    val breathe by t.animateFloat(
        0.93f,
        1.07f,
        infiniteRepeatable(tween(if (mode == 1) 550 else 2800), RepeatMode.Reverse),
        label = "breathe"
    )
    Canvas(modifier = Modifier.size(dp).scale(breathe)) {
        val r = this.size.minDimension / 2
        val c = center
        drawCircle(
            brush = Brush.radialGradient(
                listOf(OrbViolet.copy(alpha = 0.18f), Color.Transparent),
                center = c,
                radius = r
            ),
            radius = r,
            center = c
        )
        rotate(degrees = rot, pivot = c) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(OrbViolet, Color.Transparent),
                    center = Offset(c.x - r * 0.25f, c.y - r * 0.2f),
                    radius = r * 0.75f
                ),
                radius = r * 0.6f,
                center = c
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(OrbRose, Color.Transparent),
                    center = Offset(c.x + r * 0.3f, c.y + r * 0.05f),
                    radius = r * 0.7f
                ),
                radius = r * 0.6f,
                center = c
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(OrbAqua, Color.Transparent),
                    center = Offset(c.x - r * 0.05f, c.y + r * 0.35f),
                    radius = r * 0.6f
                ),
                radius = r * 0.6f,
                center = c
            )
        }
        drawCircle(
            color = Color.White.copy(alpha = 0.40f),
            radius = r * 0.05f,
            center = Offset(c.x - r * 0.2f, c.y - r * 0.28f)
        )
    }
}

// ============================================================
// כרטיס מפה בתוך הצ'אט: מפה מוטמעת (Google Maps embed) של מקום/חיפוש, בלי מפתח
// API. לחיצה על "פתח במפות" פותחת את אפליקציית המפות המלאה לניווט.
// ============================================================
@Composable
fun MapCard(query: String) {
    val ctx = LocalContext.current
    val q = query.trim()
    if (q.isBlank()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(BubbleColor)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(200.dp),
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    loadUrl("https://maps.google.com/maps?q=" + Uri.encode(q) + "&z=14&output=embed")
                }
            }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    try {
                        val gmm = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q)))
                            .setPackage("com.google.android.apps.maps")
                        ctx.startActivity(gmm)
                    } catch (e: Exception) {
                        try {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/maps?q=" + Uri.encode(q))))
                        } catch (e2: Exception) {
                        }
                    }
                }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(q, color = TextColor, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("פתח במפות ↗", color = AccentColor, fontSize = 13.sp)
        }
    }
}

// ============================================================
// כרטיס תמונה מהרשת בתוך הצ'אט: מוריד את התמונה בת'רד נפרד ומציג אותה. לחיצה
// פותחת את המקור בדפדפן. נכשל בשקט (לא מציג כלום) אם ההורדה נכשלה.
// ============================================================
@Composable
fun NetworkImageCard(url: String, onOpen: (String) -> Unit) {
    val u = url.trim()
    if (u.isBlank()) return
    var bmp by remember(u) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(u) { mutableStateOf(false) }
    val h = remember { Handler(Looper.getMainLooper()) }
    LaunchedEffect(u) {
        Thread {
            val img = try {
                val conn = java.net.URL(u).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 12000
                conn.readTimeout = 15000
                conn.setRequestProperty("User-Agent", "MamiApp/0.1")
                conn.instanceFollowRedirects = true
                if (conn.responseCode in 200..299) {
                    val b = conn.inputStream.use { android.graphics.BitmapFactory.decodeStream(it) }
                    b?.asImageBitmap()
                } else null
            } catch (e: Exception) { null }
            h.post { if (img != null) bmp = img else failed = true }
        }.start()
    }
    val b = bmp
    if (b != null) {
        Image(
            bitmap = b,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable { onOpen(u) }
        )
    } else if (!failed) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(BubbleColor),
            contentAlignment = Alignment.Center
        ) {
            Text("טוענת תמונה...", color = SubColor, fontSize = 12.sp)
        }
    }
}

// כרטיס תקלה ידידותי: מוצג רק כשיש תקלה/נפילת שרת, במקום הודעת שגיאה טכנית
// (שגם מסתירה פרטים פנימיים). התמונה היא נכס מקומי באפליקציה.
@Composable
fun ErrorRobotCard() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(R.drawable.error_robot),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(16.dp))
        )
        Spacer(Modifier.height(8.dp))
        Text("משהו השתבש בצד שלנו…", color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("אנחנו כבר עובדים על זה. כדאי לנסות שוב בעוד כמה דקות.", color = SubColor, fontSize = 13.sp)
    }
}

// מסך "תודה על המשוב" מלא-מסך שמוצג כמה שניות אחרי שליחת משוב מוצלחת.
@Composable
fun FeedbackThanksOverlay() {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(R.drawable.feedback_thanks),
            contentDescription = "תודה על המשוב",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

// ============================================================
// כרטיס מזג אוויר בתוך הצ'אט: מפרק את משפט התחזית שמאמי מייצרת ומציג אותו
// כרטיס נקי עם אמוג'י, טמפרטורה נוכחית, טווח יומי וסיכוי לגשם.
// ============================================================
private fun weatherEmoji(desc: String): String = when {
    desc.contains("סופת") || desc.contains("רעמים") -> "⛈️"
    desc.contains("שלג") -> "❄️"
    desc.contains("גשם") || desc.contains("ממטר") || desc.contains("טפטוף") -> "🌧️"
    desc.contains("ערפל") -> "🌫️"
    desc.contains("מעונן חלקית") || desc.contains("מעט עננים") -> "⛅"
    desc.contains("מעונן") || desc.contains("עננ") -> "☁️"
    desc.contains("בהיר") || desc.contains("שמש") || desc.contains("נקי") -> "☀️"
    else -> "🌡️"
}

@Composable
fun WeatherCard(raw: String) {
    val s = raw.trim()
    if (s.isBlank()) return
    val head = Regex("מזג האוויר ב(.+?):").find(s)?.groupValues?.getOrNull(1)?.trim() ?: ""
    val desc = Regex(":\\s*([^,]+),").find(s)?.groupValues?.getOrNull(1)?.trim() ?: ""
    val minT = Regex("בין\\s*(-?\\d+)").find(s)?.groupValues?.getOrNull(1)
    val maxT = Regex("ל-(-?\\d+)\\s*מעלות").find(s)?.groupValues?.getOrNull(1)
    val rain = Regex("לגשם\\s*(\\d+)%").find(s)?.groupValues?.getOrNull(1)
    val cur = Regex("כרגע\\s*(-?\\d+)").find(s)?.groupValues?.getOrNull(1)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(BubbleColor)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(weatherEmoji(desc), fontSize = 40.sp)
            Column(modifier = Modifier.padding(start = 14.dp).weight(1f)) {
                if (head.isNotBlank()) Text(head, color = TextColor, fontSize = 15.sp)
                if (desc.isNotBlank()) Text(desc, color = SubColor, fontSize = 13.sp)
            }
            if (cur != null) Text("$cur°", color = TextColor, fontSize = 34.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (maxT != null) Text("↑ $maxT°", color = TextColor, fontSize = 14.sp)
            if (minT != null) Text("↓ $minT°", color = SubColor, fontSize = 14.sp)
            if (rain != null) Text("💧 $rain%", color = AccentColor, fontSize = 14.sp)
        }
    }
}

// ============================================================
// שורת צ'יפים (הצעות המשך) מתחת לתשובה: לחיצה שולחת את הטקסט כהודעה חדשה.
// נגללת לצדדים אם יש כמה. מאמי מחליטה מתי להציע אותם.
// ============================================================
@Composable
fun ChipsRow(chips: List<String>, onTap: (String) -> Unit) {
    if (chips.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = 8.dp)
    ) {
        for (c in chips) {
            val label = c.trim()
            if (label.isBlank()) continue
            Box(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, AccentColor, RoundedCornerShape(20.dp))
                    .clickable { onTap(label) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(label, color = AccentColor, fontSize = 13.sp)
            }
        }
    }
}

// מסך התאוששות: מוצג אם מאמי קרסה בהפעלה הקודמת. מציג את סיבת הקריסה (מהיומן)
// כדי שאפשר יהיה לצלם ולשלוח, ומונע לולאת קריסות ("אפליקציה מתה"). פשוט ועמיד.
@Composable
fun RecoveryScreen(log: List<String>, onRetry: () -> Unit, onReset: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(BgColor)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Spacer(Modifier.height(48.dp))
        Text("מאמי נתקלה בתקלה בהפעלה", color = TextColor, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Text(
            "זהו מסך התאוששות. צלם/י את המסך הזה ושלח/י לי את הטקסט למטה - זו הסיבה המדויקת. אחר כך נסה/י שוב.",
            color = SubColor, fontSize = 13.sp
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onRetry) { Text("נסה/י שוב") }
            OutlinedButton(onClick = onReset) { Text("איפוס נתונים", color = SubColor) }
        }
        Spacer(Modifier.height(18.dp))
        val text = if (log.isEmpty()) "(אין יומן תקלות שמור)" else log.take(4).joinToString("\n\n")
        Text(text, color = TextColor, fontSize = 12.sp)
        Spacer(Modifier.height(40.dp))
    }
}
