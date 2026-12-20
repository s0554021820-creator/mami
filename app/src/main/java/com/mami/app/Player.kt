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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

fun buildMediaItem(f: File): MediaItem {
    val b = MediaItem.Builder().setUri(Uri.fromFile(f))
    val srt = File(f.parentFile, f.nameWithoutExtension + ".srt")
    if (srt.exists()) {
        val sub = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(srt))
            .setMimeType(MimeTypes.APPLICATION_SUBRIP)
            .setLanguage("he")
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        b.setSubtitleConfigurations(listOf(sub))
    }
    return b.build()
}

class PlayerHolder(private val context: Context) {
    var player by mutableStateOf<ExoPlayer?>(null)
    var files by mutableStateOf<List<File>>(emptyList())
    var title by mutableStateOf("")
    private val prefs = context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE)

    fun play(list: List<File>, index: Int) {
        close()
        if (list.isEmpty()) return
        val idx = index.coerceIn(0, list.size - 1)
        val p = ExoPlayer.Builder(context).build()
        p.setMediaItems(list.map { buildMediaItem(it) }, idx, prefs.getLong("pos_" + list[idx].absolutePath, 0L))
        p.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val i = p.currentMediaItemIndex
                if (i in list.indices) title = list[i].name
            }
        })
        p.prepare()
        p.playWhenReady = true
        files = list
        title = list[idx].name
        player = p
    }

    fun savePosition() {
        val p = player ?: return
        val i = p.currentMediaItemIndex
        if (i !in files.indices) return
        val pos = p.currentPosition
        val dur = p.duration
        val key = "pos_" + files[i].absolutePath
        if (pos > 5000 && (dur <= 0 || pos < dur - 5000)) {
            prefs.edit().putLong(key, pos).apply()
        } else {
            prefs.edit().remove(key).apply()
        }
    }

    fun close() {
        savePosition()
        player?.release()
        player = null
        files = emptyList()
    }
}

fun enterPip(context: Context) {
    val act = context as? Activity ?: return
    try {
        act.enterPictureInPictureMode(
            android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(16, 9))
                .build()
        )
    } catch (e: Exception) {
    }
}

@Composable
fun PlayerSurface(exo: ExoPlayer, modifier: Modifier, onDoubleSeek: (Boolean) -> Unit) {
    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val view = try {
                    android.view.LayoutInflater.from(ctx).inflate(R.layout.view_player, null) as PlayerView
                } catch (e: Exception) {
                    PlayerView(ctx)
                }
                view.apply {
                    setPlayer(exo)
                    controllerShowTimeoutMs = 3000
                    setShowNextButton(true)
                    setShowPreviousButton(true)
                    setBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            update = { v -> v.setPlayer(exo) }
        )
        Row(modifier = Modifier.fillMaxSize().padding(bottom = 56.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { onDoubleSeek(false) })
                    }
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { onDoubleSeek(true) })
                    }
            )
        }
    }
}

@Composable
fun PlayerPanel(holder: PlayerHolder, pip: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val player = holder.player ?: return
    var full by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(1f) }

    LaunchedEffect(holder.player) {
        while (true) {
            delay(5000)
            holder.savePosition()
        }
    }
    LaunchedEffect(full) {
        val act = context as? Activity
        if (act != null) {
            act.requestedOrientation = if (full) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val act = context as? Activity
            act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val seek: (Boolean) -> Unit = { forward ->
        val target = player.currentPosition + (if (forward) 10000L else -10000L)
        player.seekTo(target.coerceAtLeast(0L))
    }

    if (pip) {
        PlayerSurface(player, Modifier.fillMaxSize(), seek)
        return
    }

    if (full) {
        Dialog(
            onDismissRequest = { full = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                PlayerSurface(player, Modifier.fillMaxSize(), seek)
                IconTap(
                    MamiIcons.Close, "יציאה ממסך מלא", tint = Color.White,
                    background = Color.Black.copy(alpha = 0.4f), touch = 44.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
                ) { full = false }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .quietSurface(SurfaceColor, CardShape)
    ) {
        Text(
            holder.title,
            color = TextColor,
            style = MamiType.small,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
        if (!full) {
            PlayerSurface(player, Modifier.fillMaxWidth().height(230.dp), seek)
        } else {
            Box(modifier = Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
                Text("מסך מלא פעיל", color = SubColor, style = MamiType.small)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // מהירות: הבחירה הנוכחית מסומנת במשטח מורם ובצבע ההדגשה (בחירה = הדגשה).
            for (s in listOf(0.5f, 1f, 1.25f, 1.5f, 2f)) {
                val on = speed == s
                TextButton(
                    onClick = {
                        speed = s
                        player.setPlaybackSpeed(s)
                    },
                    shape = ControlShape,
                    colors = ButtonDefaults.textButtonColors(containerColor = if (on) RaisedColor else Color.Transparent)
                ) {
                    Text(
                        (if (s == 1f) "1x" else s.toString() + "x"),
                        color = if (on) AccentColor else SubColor,
                        style = MamiType.small.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
            TextButton(onClick = { seek(false) }, shape = ControlShape) { Text("\u200F-10", color = TextColor, style = MamiType.small.copy(fontFeatureSettings = "tnum")) }
            TextButton(onClick = { seek(true) }, shape = ControlShape) { Text("+10", color = TextColor, style = MamiType.small.copy(fontFeatureSettings = "tnum")) }
            IconTap(MamiIcons.Maximize, "מסך מלא", tint = TextColor) { full = true }
            IconTap(MamiIcons.Pip, "חלון צף", tint = TextColor) { enterPip(context) }
            IconTap(MamiIcons.Close, "סגירת הנגן", tint = SubColor) { onClose() }
        }
    }
}
