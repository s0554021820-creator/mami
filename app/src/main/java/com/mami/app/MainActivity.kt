package com.mami.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

const val MODEL = "openai/gpt-oss-120b"

const val SYSTEM_PROMPT = """את מאמי, עוזרת קולית אישית בעברית. החזירי תמיד אובייקט JSON אחד בלבד, בלי טקסט נוסף ובלי סימוני קוד, במבנה הזה:
{"say":"...","action":{"type":"none","contact":"","text":"","app":""}}
say: תשובה קצרה בעברית מדוברת, משפט או שניים. אם יש פעולה, תארי בקצרה מה את עומדת לעשות.
type יכול להיות אחד מאלה: none (רק שיחה או שאלה), call (התקשרות, למלא contact), sms (הודעת SMS, למלא contact ו-text), whatsapp (הודעת וואטסאפ, למלא contact ו-text), open_app (פתיחת אפליקציה, למלא app).
contact: השם כפי שנאמר, למשל אמא. text: תוכן ההודעה בלבד. app: שם האפליקציה כפי שמופיע בטלפון, באנגלית אם זה שם באנגלית (WhatsApp, Waze, YouTube, Chrome).
אל תמציאי מספרי טלפון. אם הבקשה אינה אחת מהפעולות האלה, השתמשי ב-none והסבירי."""

data class MamiAction(val type: String, val contact: String, val text: String, val app: String)

data class ChatMsg(val fromUser: Boolean, val text: String)

fun askAI(question: String, savedKey: String): String {
    val key = savedKey.ifBlank { BuildConfig.GROQ_API_KEY }
    if (key.isBlank()) return "חסר מפתח. לחץ על ⚙ והדבק אותו שם"
    val conn = URL("https://api.groq.com/openai/v1/chat/completions")
        .openConnection() as HttpURLConnection
    try {
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 40000
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("Authorization", "Bearer $key")
        conn.setRequestProperty("User-Agent", "MamiApp/0.1")
        conn.doOutput = true

        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            .put(JSONObject().put("role", "user").put("content", question))
        val body = JSONObject().put("model", MODEL).put("messages", messages)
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
            return "שגיאה $code: ${msg.take(120)}"
        }
        val content = JSONObject(text)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").optString("content", "")
        return content.trim().ifEmpty { "לא קיבלתי תשובה" }
    } catch (e: Exception) {
        return "שגיאת רשת: ${e.javaClass.simpleName}"
    } finally {
        conn.disconnect()
    }
}

fun parseReply(raw: String): Pair<String, MamiAction?> {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return Pair<String, MamiAction?>(raw, null)
    return try {
        val obj = JSONObject(raw.substring(start, end + 1))
        val say = obj.optString("say", "").ifBlank { raw }
        val a = obj.optJSONObject("action")
        val type = a?.optString("type", "none") ?: "none"
        if (a == null || type.isBlank() || type == "none") {
            Pair<String, MamiAction?>(say, null)
        } else {
            Pair<String, MamiAction?>(
                say,
                MamiAction(
                    type,
                    a.optString("contact", ""),
                    a.optString("text", ""),
                    a.optString("app", "")
                )
            )
        }
    } catch (e: Exception) {
        Pair<String, MamiAction?>(raw, null)
    }
}

fun describe(a: MamiAction): String = when (a.type) {
    "call" -> "להתקשר ל${a.contact}?"
    "sms" -> "לשלוח SMS ל${a.contact}: \"${a.text}\"?"
    "whatsapp" -> "לשלוח בוואטסאפ ל${a.contact}: \"${a.text}\"?"
    "open_app" -> "לפתוח את ${a.app}?"
    else -> "לבצע את הפעולה?"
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

fun waNumber(number: String): String {
    val digits = number.filter { it.isDigit() }
    return if (digits.startsWith("0")) "972" + digits.drop(1) else digits
}

fun launchIntent(context: Context, intent: Intent) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

fun openApp(context: Context, name: String): Boolean {
    val pm = context.packageManager
    val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val apps = pm.queryIntentActivities(main, 0)
    val target = apps.firstOrNull {
        it.loadLabel(pm).toString().contains(name, ignoreCase = true)
    } ?: return false
    val launch = pm.getLaunchIntentForPackage(target.activityInfo.packageName) ?: return false
    launchIntent(context, launch)
    return true
}

fun runAction(context: Context, a: MamiAction): String {
    return try {
        when (a.type) {
            "call" -> {
                val phone = findPhone(context, a.contact)
                    ?: return "לא מצאתי את ${a.contact} באנשי הקשר"
                launchIntent(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))))
                "פתחתי חיוג ל${a.contact}"
            }
            "sms" -> {
                val phone = findPhone(context, a.contact)
                    ?: return "לא מצאתי את ${a.contact} באנשי הקשר"
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone)))
                i.putExtra("sms_body", a.text)
                launchIntent(context, i)
                "פתחתי הודעה ל${a.contact}. לחץ על שליחה"
            }
            "whatsapp" -> {
                val phone = findPhone(context, a.contact)
                    ?: return "לא מצאתי את ${a.contact} באנשי הקשר"
                val url = "https://wa.me/" + waNumber(phone) + "?text=" + Uri.encode(a.text)
                launchIntent(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                "פתחתי וואטסאפ עם ההודעה ל${a.contact}. לחץ על שליחה"
            }
            "open_app" -> {
                if (openApp(context, a.app)) "פתחתי את ${a.app}" else "לא מצאתי אפליקציה בשם ${a.app}"
            }
            else -> "אין לי פעולה כזו עדיין"
        }
    } catch (e: Exception) {
        "לא הצלחתי לבצע: ${e.javaClass.simpleName}"
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MamiScreen()
                }
            }
        }
    }
}

@Composable
fun Bubble(m: ChatMsg) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(if (m.fromUser) Color(0xFF7C4DFF) else Color(0xFF2A2640))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(m.text, color = Color.White, fontSize = 17.sp)
        }
    }
}

@Composable
fun ConfirmCard(text: String, onYes: () -> Unit, onNo: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF1E3A34))
            .padding(16.dp)
    ) {
        Text(text, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onYes) { Text("אישור") }
            OutlinedButton(onClick = onNo) { Text("ביטול") }
        }
    }
}

@Composable
fun MicButton(listening: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "scale"
    )
    val scaleValue = if (listening) pulse else 1f
    Box(
        modifier = Modifier
            .size(84.dp)
            .scale(scaleValue)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFF7C4DFF), Color(0xFFFF4081))))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(if (listening) "..." else "🎤", fontSize = 34.sp)
    }
}

@Composable
fun MamiScreen() {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val prefs = remember { context.getSharedPreferences("mami_prefs", Context.MODE_PRIVATE) }
    var savedKey by remember { mutableStateOf(prefs.getString("api_key", "") ?: "") }
    var keyInput by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var messages by remember {
        mutableStateOf(listOf(ChatMsg(false, "היי, אני מאמי. מה אפשר לעשות בשבילך?")))
    }
    var pending by remember { mutableStateOf<MamiAction?>(null) }
    var status by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }

    fun addMsg(fromUser: Boolean, text: String) {
        messages = messages + ChatMsg(fromUser, text)
    }

    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { initStatus ->
            if (initStatus == TextToSpeech.SUCCESS) {
                instance?.setLanguage(Locale("he", "IL"))
            }
        }
        instance
    }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            recognizer?.destroy()
            tts?.shutdown()
        }
    }

    fun startListening() {
        val r = recognizer
        if (r == null) {
            addMsg(false, "זיהוי קולי לא זמין בטלפון הזה")
            return
        }
        tts?.stop()
        heard = ""
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                status = "מקשיבה..."
                listening = true
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                status = "מעבדת..."
            }
            override fun onError(error: Int) {
                listening = false
                status = "לא הבנתי, נסה שוב (קוד $error)"
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = list?.firstOrNull() ?: ""
                heard = ""
                if (text.isBlank()) {
                    status = "לא שמעתי כלום, נסה שוב"
                    return
                }
                addMsg(true, text)
                pending = null
                status = "חושבת..."
                val keyNow = savedKey
                Thread {
                    val raw = askAI(text, keyNow)
                    val parsed = parseReply(raw)
                    mainHandler.post {
                        addMsg(false, parsed.first)
                        tts?.speak(parsed.first, TextToSpeech.QUEUE_FLUSH, null, "mami")
                        pending = parsed.second
                        status = ""
                    }
                }.start()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                heard = list?.firstOrNull() ?: heard
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "he-IL")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        r.startListening(intent)
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            addMsg(false, "בלי הרשאת מיקרופון אני לא יכולה לשמוע")
        }
    }

    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val a = pending
        if (granted && a != null) {
            addMsg(false, runAction(context, a))
        } else {
            addMsg(false, "בלי גישה לאנשי הקשר אני לא יכולה להתקשר או לשלוח הודעות")
        }
        pending = null
    }

    fun confirmPending() {
        val a = pending ?: return
        val needsContacts = a.type == "call" || a.type == "sms" || a.type == "whatsapp"
        if (needsContacts &&
            context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED
        ) {
            contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            return
        }
        addMsg(false, runAction(context, a))
        pending = null
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, pending) {
        val last = messages.size - 1 + (if (pending != null) 1 else 0)
        if (last >= 0) listState.animateScrollToItem(last)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1A1033), Color(0xFF0B0B14))))
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("מאמי", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (status.isBlank()) "העוזרת האישית שלך" else status,
                        color = Color(0xFFB8B0D8),
                        fontSize = 14.sp
                    )
                }
                Text(
                    "⚙",
                    fontSize = 28.sp,
                    color = Color.White,
                    modifier = Modifier.clickable { showSettings = !showSettings }.padding(8.dp)
                )
            }

            if (showSettings) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF241F3A))
                        .padding(12.dp)
                ) {
                    Text(
                        if (savedKey.isBlank()) "אין מפתח שמור" else "מפתח שמור: ${savedKey.take(4)}... (${savedKey.length} תווים)",
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("הדבק כאן מפתח") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        val cleaned = keyInput.filter { !it.isWhitespace() }
                        if (cleaned.isNotEmpty()) {
                            prefs.edit().putString("api_key", cleaned).apply()
                            savedKey = cleaned
                            keyInput = ""
                        }
                    }) {
                        Text("שמור מפתח")
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp)
            ) {
                items(messages) { m -> Bubble(m) }
                val p = pending
                if (p != null) {
                    item {
                        ConfirmCard(
                            text = describe(p),
                            onYes = { confirmPending() },
                            onNo = {
                                pending = null
                                addMsg(false, "בסדר, ביטלתי")
                            }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (listening && heard.isNotBlank()) {
                    Text(heard, color = Color(0xFFB8B0D8), fontSize = 16.sp)
                    Spacer(Modifier.height(8.dp))
                }
                MicButton(listening = listening) {
                    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        startListening()
                    } else {
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }
        }
    }
}
