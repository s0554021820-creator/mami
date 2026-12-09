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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
 
@Composable
fun MenuIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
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
    Canvas(modifier = Modifier.size(24.dp)) {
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
    Canvas(modifier = Modifier.size(24.dp)) {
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
 
@Composable
fun AssistantText(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(modifier = Modifier.padding(top = 4.dp, end = 12.dp)) { OrbDot(22.dp) }
        Text(text, color = TextColor, fontSize = 17.sp, lineHeight = 26.sp, modifier = Modifier.weight(1f))
    }
}
 
@Composable
fun ConfirmCard(text: String, onYes: () -> Unit, onNo: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(SurfaceColor)
            .border(
                1.dp,
                Brush.linearGradient(listOf(OrbViolet, OrbRose)),
                RoundedCornerShape(24.dp)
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceColor)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(210.dp),
            factory = { ctx ->
          WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = {
Ui · KT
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
 
@Composable
fun MenuIcon(color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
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
    Canvas(modifier = Modifier.size(24.dp)) {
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
    Canvas(modifier = Modifier.size(24.dp)) {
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
 
@Composable
fun AssistantText(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(modifier = Modifier.padding(top = 4.dp, end = 12.dp)) { OrbDot(22.dp) }
        Text(text, color = TextColor, fontSize = 17.sp, lineHeight = 26.sp, modifier = Modifier.weight(1f))
    }
}
 
@Composable
fun ConfirmCard(text: String, onYes: () -> Unit, onNo: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(SurfaceColor)
            .border(
                1.dp,
                Brush.linearGradient(listOf(OrbViolet, OrbRose)),
                RoundedCornerShape(24.dp)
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(SurfaceColor)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(210.dp),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webViewClient = WebViewClient()
                    webChromeClient = WebChromeClient()
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { wv ->
                if (wv.tag != videoId) {
                    wv.tag = videoId
                    val html = "<html><body style='margin:0;background:#000'>" +
                        "<iframe width='100%' height='100%' " +
                        "src='https://www.youtube.com/embed/" + videoId +
                        "?autoplay=1&playsinline=1&rel=0' frameborder='0' " +
                        "allow='autoplay; encrypted-media' allowfullscreen></iframe></body></html>"
                    wv.loadDataWithBaseURL("https://www.mami-app.com", html, "text/html", "utf-8", null)
                }
            },
            onRelease = { wv -> wv.destroy() }
        )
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
            .background(Brush.linearGradient(listOf(OrbViolet, OrbRose)))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (listening) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(Color(0x66E8453C))
            )
        }
        MicIcon(Color.White)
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
        1 -> 2500
        2 -> 1800
        else -> 9000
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
                listOf(OrbViolet.copy(alpha = 0.40f), Color.Transparent),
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
            color = Color.White.copy(alpha = 0.85f),
            radius = r * 0.07f,
            center = Offset(c.x - r * 0.2f, c.y - r * 0.28f)
        )
    }
}
  wv ->
                if (wv.tag != videoId) {
                    wv.tag = videoId
                    val html = "<html><body style='margin:0;background:#000'>" +
                        "<iframe width='100%' height='100%' " +
                        "src='https://www.youtube.com/embed/" + videoId +
                        "?autoplay=1&playsinline=1&rel=0' frameborder='0' " +
                        "allow='autoplay; encrypted-media' allowfullscreen></iframe></body></html>"
                    wv.loadDataWithBaseURL("https://www.mami-app.com", html, "text/html", "utf-8", null)
                }
            },
            onRelease = { wv -> wv.destroy() }
        )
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
            .background(Brush.linearGradient(listOf(OrbViolet, OrbRose)))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (listening) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(Color(0x66E8453C))
            )
        }
        MicIcon(Color.White)
    }
}
