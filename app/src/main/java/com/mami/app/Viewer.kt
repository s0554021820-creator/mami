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
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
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
import androidx.compose.foundation.lazy.itemsIndexed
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

import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.io.FileOutputStream

val TEXT_EXT = setOf(
    "txt", "md", "json", "xml", "html", "htm", "css", "js", "kt", "java", "py", "log", "csv", "tsv",
    "ini", "yml", "yaml", "sql", "sh", "srt", "properties", "gradle", "kts", "conf", "cfg", "toml", "vcf"
)
val IMG_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
val OFFICE_EXT = setOf("docx", "xlsx", "pptx")

fun mimeOf(f: File): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"

fun openWith(context: Context, f: File) {
    val uri = uriForFile(context, f) ?: Uri.fromFile(f)
    val i = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mimeOf(f))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(i)
    } catch (e: Exception) {
    }
}

fun shareFile(context: Context, f: File) {
    val uri = uriForFile(context, f) ?: return
    val i = Intent(Intent.ACTION_SEND)
        .setType(mimeOf(f))
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(i, "שיתוף").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
    }
}

// שיתוף קובץ אחד או כמה קבצים בבת אחת, עם אפשרות לכוון ליעד מסוים (וואטסאפ/מייל).
// מחזיר הודעה בעברית לתצוגה. ה-target הוא טקסט חופשי (שם איש קשר/אפליקציה).
fun shareFilesTo(context: Context, files: List<File>, target: String): String {
    if (files.isEmpty()) return "לא מצאתי קבצים לשליחה"
    val uris = ArrayList<android.net.Uri>()
    for (f in files.take(30)) uriForFile(context, f)?.let { uris.add(it) }
    if (uris.isEmpty()) return "לא הצלחתי להכין את הקבצים לשליחה (אולי הם לא בגלריה)"
    val t = target.lowercase()
    val pkg = when {
        listOf("וואטסאפ", "ווצאפ", "whatsapp", "וואצאפ").any { t.contains(it) } -> "com.whatsapp"
        listOf("טלגרם", "telegram").any { t.contains(it) } -> "org.telegram.messenger"
        listOf("מייל", "אימייל", "gmail", "email", "ג'ימייל", "גימייל").any { t.contains(it) } -> "com.google.android.gm"
        else -> null
    }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]).setType(mimeOf(files[0]))
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE)
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            .setType("*/*")
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        if (pkg != null) {
            intent.setPackage(pkg)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            context.startActivity(Intent.createChooser(intent, "שליחה").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        val names = files.take(30).joinToString(", ") { it.name }
        return "פתחתי שליחה של " + uris.size + " קבצים" + (if (pkg != null) " ל" + target else "") + " — בחר את איש הקשר ולחץ שליחה. (" + names + ")"
    } catch (e: Exception) {
        // אם האפליקציה המבוקשת לא מותקנת - ננסה בורר כללי
        return try {
            intent.setPackage(null)
            context.startActivity(Intent.createChooser(intent, "שליחה").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "פתחתי שליחה של " + uris.size + " קבצים — בחר לאן לשלוח."
        } catch (e2: Exception) {
            "לא הצלחתי לפתוח שליחה"
        }
    }
}

fun readTextSafe(f: File, maxBytes: Int = 600000): String {
    return try {
        val bytes = f.readBytes()
        val cut = if (bytes.size > maxBytes) bytes.copyOf(maxBytes) else bytes
        String(cut, Charsets.UTF_8)
    } catch (e: Exception) {
        ""
    }
}

fun xmlDecode(s: String): String = s.replace("&lt;", "<").replace("&gt;", ">")
    .replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

fun xmlEncode(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

fun zipText(zf: ZipFile, name: String): String? {
    val e = zf.getEntry(name) ?: return null
    return zf.getInputStream(e).bufferedReader(Charsets.UTF_8).use { it.readText() }
}

fun docxParagraphs(file: File): List<String> {
    val out = ArrayList<String>()
    try {
        ZipFile(file).use { zf ->
            val xml = zipText(zf, "word/document.xml") ?: return emptyList()
            val pr = Regex("(?s)<w:p[ >].*?</w:p>")
            val tr = Regex("(?s)<w:t(?: [^>]*)?>(.*?)</w:t>|(<w:tab/>)")
            for (p in pr.findAll(xml)) {
                val sb = StringBuilder()
                for (m in tr.findAll(p.value)) {
                    if (m.groupValues[2].isNotEmpty()) sb.append("\t") else sb.append(xmlDecode(m.groupValues[1]))
                }
                out.add(sb.toString())
            }
        }
    } catch (e: Exception) {
    }
    return out
}

fun colIndex(ref: String): Int {
    var n = 0
    for (ch in ref) {
        if (ch.isLetter()) n = n * 26 + (ch.uppercaseChar() - 'A' + 1) else break
    }
    return n - 1
}

fun xlsxSheets(file: File): List<Pair<String, List<List<String>>>> {
    val result = ArrayList<Pair<String, List<List<String>>>>()
    try {
        ZipFile(file).use { zf ->
            val shared = ArrayList<String>()
            val ss = zipText(zf, "xl/sharedStrings.xml")
            if (ss != null) {
                val tr = Regex("(?s)<t(?: [^>]*)?>(.*?)</t>")
                for (si in Regex("(?s)<si>(.*?)</si>").findAll(ss)) {
                    shared.add(tr.findAll(si.groupValues[1]).joinToString("") { xmlDecode(it.groupValues[1]) })
                }
            }
            val names = ArrayList<String>()
            val wb = zipText(zf, "xl/workbook.xml")
            if (wb != null) {
                for (m in Regex("<sheet [^>]*?name=\"([^\"]*)\"").findAll(wb)) names.add(xmlDecode(m.groupValues[1]))
            }
            val entries = zf.entries().toList()
                .filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
                .sortedBy { it.name.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
            var idx = 0
            for (en in entries) {
                val xml = zf.getInputStream(en).bufferedReader(Charsets.UTF_8).use { it.readText() }
                val rows = ArrayList<List<String>>()
                for (rm in Regex("(?s)<row[^>]*>(.*?)</row>").findAll(xml)) {
                    if (rows.size >= 500) break
                    val cells = ArrayList<String>()
                    for (cm in Regex("(?s)<c ([^>]*?)(?:/>|>(.*?)</c>)").findAll(rm.groupValues[1])) {
                        val attrs = cm.groupValues[1]
                        val body = cm.groupValues[2]
                        val ref = Regex("r=\"([A-Z]+)[0-9]+\"").find(attrs)?.groupValues?.get(1) ?: ""
                        val isShared = attrs.contains("t=\"s\"")
                        val v = Regex("(?s)<v>(.*?)</v>").find(body)?.groupValues?.get(1)
                        var text = ""
                        if (v != null) {
                            text = if (isShared) shared.getOrElse(v.toIntOrNull() ?: -1) { "" } else xmlDecode(v)
                        } else {
                            val t = Regex("(?s)<t(?: [^>]*)?>(.*?)</t>").find(body)?.groupValues?.get(1)
                            if (t != null) text = xmlDecode(t)
                        }
                        val ci = colIndex(ref)
                        if (ci in 0..40) {
                            while (cells.size < ci) cells.add("")
                            if (cells.size == ci) cells.add(text) else cells[ci] = text
                        } else {
                            cells.add(text)
                        }
                    }
                    rows.add(cells)
                }
                result.add(Pair(names.getOrElse(idx) { "גיליון " + (idx + 1) }, rows))
                idx++
            }
        }
    } catch (e: Exception) {
    }
    return result
}

fun pptxSlides(file: File): List<String> {
    val out = ArrayList<String>()
    try {
        ZipFile(file).use { zf ->
            val entries = zf.entries().toList()
                .filter { it.name.startsWith("ppt/slides/slide") && it.name.endsWith(".xml") }
                .sortedBy { it.name.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
            val tr = Regex("(?s)<a:t>(.*?)</a:t>")
            for (en in entries) {
                val xml = zf.getInputStream(en).bufferedReader(Charsets.UTF_8).use { it.readText() }
                val paras = xml.split("</a:p>").map { p ->
                    tr.findAll(p).joinToString("") { xmlDecode(it.groupValues[1]) }
                }.filter { it.isNotBlank() }
                out.add(paras.joinToString("\n"))
            }
        }
    } catch (e: Exception) {
    }
    return out
}

fun officeText(file: File): String {
    return when (file.extension.lowercase()) {
        "docx" -> docxParagraphs(file).joinToString("\n")
        "pptx" -> pptxSlides(file).joinToString("\n")
        "xlsx" -> xlsxSheets(file).joinToString("\n") { sh ->
            sh.second.joinToString("\n") { r -> r.joinToString(" ") }
        }
        else -> ""
    }
}

fun writeDocx(target: File, paragraphs: List<String>) {
    val ct = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>"""
    val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>"""
    val body = StringBuilder()
    for (p in paragraphs) {
        val heb = p.any { it in '֐'..'׿' }
        body.append("<w:p>")
        if (heb) body.append("<w:pPr><w:bidi/></w:pPr>")
        body.append("<w:r><w:t xml:space=\"preserve\">").append(xmlEncode(p)).append("</w:t></w:r></w:p>")
    }
    val doc = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>" +
        body.toString() + "</w:body></w:document>"
    ZipOutputStream(FileOutputStream(target)).use { z ->
        z.putNextEntry(ZipEntry("[Content_Types].xml"))
        z.write(ct.toByteArray(Charsets.UTF_8))
        z.closeEntry()
        z.putNextEntry(ZipEntry("_rels/.rels"))
        z.write(rels.toByteArray(Charsets.UTF_8))
        z.closeEntry()
        z.putNextEntry(ZipEntry("word/document.xml"))
        z.write(doc.toByteArray(Charsets.UTF_8))
        z.closeEntry()
    }
}

fun csvOf(rows: List<List<String>>): String = rows.joinToString("\n") { r ->
    r.joinToString(",") { c -> "\"" + c.replace("\"", "\"\"") + "\"" }
}

fun loadBitmap(f: File, maxSide: Int): Bitmap? {
    return try {
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        BitmapFactory.decodeFile(f.absolutePath, o)
        var sample = 1
        while (o.outWidth / sample > maxSide || o.outHeight / sample > maxSide) sample *= 2
        val o2 = BitmapFactory.Options()
        o2.inSampleSize = sample
        val b = BitmapFactory.decodeFile(f.absolutePath, o2) ?: return null
        b.copy(Bitmap.Config.ARGB_8888, true)
    } catch (e: Exception) {
        null
    }
}

fun ensureMutable(b: Bitmap): Bitmap = if (b.isMutable) b else b.copy(Bitmap.Config.ARGB_8888, true)

fun saveBitmapTo(file: File, bmp: Bitmap): Boolean {
    return try {
        val png = file.extension.lowercase() == "png"
        FileOutputStream(file).use { out ->
            bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, out)
        }
        true
    } catch (e: Exception) {
        false
    }
}

fun brightnessMatrix(b: Float): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f, b,
    0f, 1f, 0f, 0f, b,
    0f, 0f, 1f, 0f, b,
    0f, 0f, 0f, 1f, 0f
)

@Composable
fun ToolButton(label: String, active: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, color = if (active) AccentColor else TextColor, style = MamiType.small)
    }
}

@Composable
fun FileViewer(file: File, onClose: () -> Unit) {
    val context = LocalContext.current
    var current by remember(file) { mutableStateOf(file) }
    val ext = current.extension.lowercase()
    BackHandler {
        if (current != file) current = file else onClose()
    }
    Column(modifier = Modifier.fillMaxSize().background(BgColor)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTap(
                if (current != file) MamiIcons.Back else MamiIcons.Close,
                if (current != file) "חזרה" else "סגירה",
                tint = TextColor
            ) { if (current != file) current = file else onClose() }
            Text(
                current.name,
                color = TextColor,
                style = MamiType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            IconTap(MamiIcons.Share, "שיתוף", tint = TextColor) { shareFile(context, current) }
            IconTap(MamiIcons.OpenExternal, "פתיחה באפליקציה אחרת", tint = TextColor) { openWith(context, current) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (ext in TEXT_EXT) {
                TextEditor(current)
            } else if (ext in IMG_EXT) {
                ImageEditor(current)
            } else if (ext == "pdf") {
                PdfViewer(current)
            } else if (ext in OFFICE_EXT) {
                OfficeViewer(current)
            } else if (ext == "zip") {
                ZipViewer(current) { current = it }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("אין תצוגה פנימית לסוג הקובץ הזה", color = TextColor, style = MamiType.body)
                    Spacer(Modifier.height(16.dp))
                    MamiPrimaryButton(onClick = { openWith(context, current) }) { Text("פתיחה באפליקציה אחרת") }
                }
            }
        }
    }
}

@Composable
fun TextEditor(file: File) {
    val scope = rememberCoroutineScope()
    val big = remember(file) { file.length() > 600000 }
    var saved by remember(file) { mutableStateOf(readTextSafe(file)) }
    var text by remember(file) { mutableStateOf(saved) }
    var find by remember { mutableStateOf("") }
    var repl by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var table by remember { mutableStateOf(false) }
    val isCsv = file.extension.lowercase() in setOf("csv", "tsv")
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            ToolButton("שמור") {
                if (big) {
                    msg = "הקובץ גדול מדי לעריכה"
                } else {
                    try {
                        file.copyTo(File(file.path + ".bak"), overwrite = true)
                        file.writeText(text)
                        saved = text
                        msg = "נשמר (נשמר גם גיבוי .bak)"
                    } catch (e: Exception) {
                        msg = "שמירה נכשלה"
                    }
                }
            }
            ToolButton("בטל שינויים") { text = saved }
            if (isCsv) ToolButton(if (table) "עריכה" else "טבלה", table) { table = !table }
            ToolButton("חפש") {
                val n = if (find.isBlank()) 0 else text.split(find, ignoreCase = true).size - 1
                msg = "נמצאו $n"
            }
            ToolButton("החלף הכול") {
                if (find.isNotBlank()) {
                    text = text.replace(find, repl, ignoreCase = true)
                    msg = "הוחלף"
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = find,
                onValueChange = { find = it },
                label = { Text("חיפוש") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = repl,
                onValueChange = { repl = it },
                label = { Text("החלפה ב") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        if (msg.isNotBlank()) Text(msg, color = SubColor, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
        if (big) Text("הקובץ גדול, מוצג רק חלק ממנו וללא עריכה", color = SubColor, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
        if (table) {
            CsvTable(text)
        } else {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                textStyle = TextStyle(color = TextColor, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                cursorBrush = SolidColor(AccentColor),
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    }
}

@Composable
fun CsvTable(text: String) {
    val lines = remember(text) { text.lines().filter { it.isNotBlank() }.take(1000) }
    val delim = remember(text) {
        val first = lines.firstOrNull() ?: ""
        if (first.count { it == '\t' } > first.count { it == ',' }) '\t'
        else if (first.count { it == ';' } > first.count { it == ',' }) ';'
        else ','
    }
    Box(modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
        LazyColumn(modifier = Modifier.fillMaxHeight()) {
            items(lines) { line ->
                Row {
                    for (c in line.split(delim)) {
                        Text(
                            c.trim('"'),
                            color = TextColor,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .width(130.dp)
                                .border(0.5.dp, SubColor.copy(alpha = 0.3f))
                                .padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ImageEditor(file: File) {
    val context = LocalContext.current
    var bmp by remember(file) { mutableStateOf(loadBitmap(file, 2400)) }
    var version by remember { mutableStateOf(0) }
    val undo = remember(file) { ArrayList<Bitmap>() }
    var mode by remember { mutableStateOf("view") }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var brightness by remember { mutableStateOf(0f) }
    var penColor by remember { mutableStateOf(ButtonPalette[5]) }
    var penWidth by remember { mutableStateOf(10f) }
    var cl by remember { mutableStateOf(0f) }
    var ct by remember { mutableStateOf(0f) }
    var cr by remember { mutableStateOf(0f) }
    var cb by remember { mutableStateOf(0f) }
    var msg by remember { mutableStateOf("") }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var stroke by remember { mutableStateOf(listOf<Offset>()) }

    val b0 = bmp
    if (b0 == null) {
        Text("לא ניתן לפתוח את התמונה", color = TextColor, modifier = Modifier.padding(16.dp))
        return
    }
    val fit = if (box.width > 0 && box.height > 0) {
        minOf(box.width.toFloat() / b0.width, box.height.toFloat() / b0.height)
    } else {
        1f
    }
    val ox = (box.width - b0.width * fit) / 2f
    val oy = (box.height - b0.height * fit) / 2f

    fun pushUndo() {
        val cur = bmp ?: return
        undo.add(cur.copy(Bitmap.Config.ARGB_8888, true))
        if (undo.size > 6) undo.removeAt(0)
    }

    fun apply(nb: Bitmap) {
        pushUndo()
        bmp = ensureMutable(nb)
        version++
    }

    fun commitStroke() {
        val cur = bmp ?: return
        if (stroke.size < 2) {
            stroke = emptyList()
            return
        }
        pushUndo()
        val c = android.graphics.Canvas(cur)
        val p = android.graphics.Paint()
        p.isAntiAlias = true
        p.style = android.graphics.Paint.Style.STROKE
        p.strokeCap = android.graphics.Paint.Cap.ROUND
        p.strokeJoin = android.graphics.Paint.Join.ROUND
        p.strokeWidth = penWidth / fit
        p.color = android.graphics.Color.argb(255, ((penColor shr 16) and 0xFF).toInt(), ((penColor shr 8) and 0xFF).toInt(), (penColor and 0xFF).toInt())
        val path = android.graphics.Path()
        stroke.forEachIndexed { i, pt ->
            val x = (pt.x - ox) / fit
            val y = (pt.y - oy) / fit
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        c.drawPath(path, p)
        stroke = emptyList()
        version++
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged { box = it }
                .pointerInput(mode) {
                    if (mode == "view") {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            offset = if (scale <= 1f) Offset.Zero else offset + pan
                        }
                    } else if (mode == "draw") {
                        detectDragGestures(
                            onDragStart = { stroke = listOf(it) },
                            onDrag = { change, _ -> stroke = stroke + change.position },
                            onDragEnd = { commitStroke() }
                        )
                    }
                }
        ) {
            val img = remember(version, bmp) { b0.asImageBitmap() }
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = if (brightness != 0f) {
                    ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(brightnessMatrix(brightness * 2.55f)))
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (stroke.size > 1) {
                    val path = Path()
                    stroke.forEachIndexed { i, pt ->
                        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                    }
                    drawPath(
                        path,
                        Color(penColor),
                        style = Stroke(width = penWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                if (mode == "crop") {
                    val w = b0.width * fit
                    val h = b0.height * fit
                    val l = ox + w * cl / 100f
                    val t = oy + h * ct / 100f
                    val r = ox + w * (1f - cr / 100f)
                    val bt = oy + h * (1f - cb / 100f)
                    drawRect(
                        Color.White,
                        topLeft = Offset(l, t),
                        size = Size(r - l, bt - t),
                        style = Stroke(width = 3f)
                    )
                }
            }
        }
        if (msg.isNotBlank()) Text(msg, color = SubColor, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
        if (mode == "crop") {
            Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                Text("חיתוך: שמאל / עליון / ימין / תחתון", color = SubColor, fontSize = 13.sp)
                Slider(value = cl, onValueChange = { cl = it }, valueRange = 0f..45f)
                Slider(value = ct, onValueChange = { ct = it }, valueRange = 0f..45f)
                Slider(value = cr, onValueChange = { cr = it }, valueRange = 0f..45f)
                Slider(value = cb, onValueChange = { cb = it }, valueRange = 0f..45f)
                MamiPrimaryButton(onClick = {
                    val cur = bmp
                    if (cur != null) {
                        val x = (cur.width * cl / 100f).toInt()
                        val y = (cur.height * ct / 100f).toInt()
                        val w = (cur.width * (1f - (cl + cr) / 100f)).toInt().coerceAtLeast(10)
                        val h = (cur.height * (1f - (ct + cb) / 100f)).toInt().coerceAtLeast(10)
                        apply(Bitmap.createBitmap(cur, x, y, w.coerceAtMost(cur.width - x), h.coerceAtMost(cur.height - y)))
                        cl = 0f; ct = 0f; cr = 0f; cb = 0f
                        mode = "view"
                    }
                }) { Text("החלת החיתוך") }
            }
        }
        if (mode == "tune") {
            Column(modifier = Modifier.padding(horizontal = 12.dp)) {
                Text("בהירות", color = SubColor, fontSize = 13.sp)
                Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -100f..100f)
                MamiPrimaryButton(onClick = {
                    val cur = bmp
                    if (cur != null && brightness != 0f) {
                        val out = Bitmap.createBitmap(cur.width, cur.height, Bitmap.Config.ARGB_8888)
                        val p = android.graphics.Paint()
                        p.colorFilter = android.graphics.ColorMatrixColorFilter(
                            android.graphics.ColorMatrix(brightnessMatrix(brightness * 2.55f))
                        )
                        android.graphics.Canvas(out).drawBitmap(cur, 0f, 0f, p)
                        apply(out)
                        brightness = 0f
                    }
                    mode = "view"
                }) { Text("החלה") }
            }
        }
        if (mode == "draw") {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (c in ButtonPalette) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .border(2.dp, if (c == penColor) TextColor else Color.Transparent, CircleShape)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(Color(c))
                            .clickable { penColor = c }
                    )
                }
                ToolButton("דק") { penWidth = 5f }
                ToolButton("בינוני") { penWidth = 10f }
                ToolButton("עבה") { penWidth = 22f }
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            IconTap(MamiIcons.RotateLeft, "סיבוב שמאלה", tint = TextColor) {
                val cur = bmp
                if (cur != null) apply(Bitmap.createBitmap(cur, 0, 0, cur.width, cur.height, android.graphics.Matrix().apply { postRotate(-90f) }, true))
            }
            IconTap(MamiIcons.RotateRight, "סיבוב ימינה", tint = TextColor) {
                val cur = bmp
                if (cur != null) apply(Bitmap.createBitmap(cur, 0, 0, cur.width, cur.height, android.graphics.Matrix().apply { postRotate(90f) }, true))
            }
            ToolButton("היפוך") {
                val cur = bmp
                if (cur != null) apply(Bitmap.createBitmap(cur, 0, 0, cur.width, cur.height, android.graphics.Matrix().apply { postScale(-1f, 1f) }, true))
            }
            ToolButton("חיתוך", mode == "crop") { mode = if (mode == "crop") "view" else "crop" }
            ToolButton("ציור", mode == "draw") { mode = if (mode == "draw") "view" else "draw" }
            ToolButton("בהירות", mode == "tune") { mode = if (mode == "tune") "view" else "tune" }
            ToolButton("בטל") {
                if (undo.isNotEmpty()) {
                    bmp = undo.removeAt(undo.size - 1)
                    version++
                }
            }
            ToolButton("שמור עותק") {
                val cur = bmp
                if (cur != null) {
                    val out = File(file.parentFile, file.nameWithoutExtension + "_edited." + file.extension.ifBlank { "jpg" })
                    msg = if (saveBitmapTo(out, cur)) "נשמר: " + out.name else "שמירה נכשלה"
                }
            }
            ToolButton("החלף מקור") {
                val cur = bmp
                if (cur != null) {
                    msg = if (saveBitmapTo(file, cur)) "המקור הוחלף" else "שמירה נכשלה"
                }
            }
        }
    }
}

// קוראת טקסט מתוך PDF על ידי הדפסת כל עמוד לתמונה והרצת זיהוי טקסט (OCR) עליה -
// עובד גם על PDF סרוק (תמונות בלבד) וגם על PDF עם טקסט רגיל, כי שניהם עוברים דרך תמונה.
fun pdfTextByOcr(file: File, key: String, maxPages: Int = 15): String {
    var renderer: PdfRenderer? = null
    return try {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        renderer = PdfRenderer(pfd)
        val total = renderer.pageCount
        val n = minOf(total, maxPages)
        val sb = StringBuilder()
        for (i in 0 until n) {
            val bmp = renderPdfPage(renderer, i, 1400)
            if (bmp != null) {
                val t = extractTextFromImage(key, bmp)
                if (!t.isNullOrBlank() && !t.contains("אין טקסט בתמונה")) {
                    sb.append("--- עמוד ").append(i + 1).append(" ---\n").append(t.trim()).append("\n\n")
                }
            }
        }
        if (total > maxPages) {
            sb.append("(הקובץ מכיל ").append(total).append(" עמודים, נקראו רק ה-").append(maxPages).append(" הראשונים)")
        }
        sb.toString().trim()
    } catch (e: Exception) {
        ""
    } finally {
        try { renderer?.close() } catch (e: Exception) {
        }
    }
}

fun createTextPdf(title: String, body: String): File? {
    return try {
        val pageW = 1240
        val pageH = 1754
        val margin = 90
        val contentW = pageW - margin * 2
        val titlePaint = TextPaint().apply {
            isAntiAlias = true
            color = android.graphics.Color.BLACK
            textSize = 42f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val bodyPaint = TextPaint().apply {
            isAntiAlias = true
            color = android.graphics.Color.DKGRAY
            textSize = 28f
        }
        fun layoutFor(text: String, paint: TextPaint): StaticLayout {
            val builder = StaticLayout.Builder.obtain(text, 0, text.length, paint, contentW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setLineSpacing(1.08f, 1.08f)
                .setIncludePad(false)
            return builder.build()
        }
        val titleLayout = if (title.isNotBlank()) layoutFor(title, titlePaint) else null
        val bodyLayout = layoutFor(body.ifBlank { " " }, bodyPaint)

        val doc = PdfDocument()
        var pageIndex = 0
        var cursorLine = 0
        var firstPage = true
        while (firstPage || cursorLine < bodyLayout.lineCount) {
            firstPage = false
            pageIndex++
            val info = PdfDocument.PageInfo.Builder(pageW, pageH, pageIndex).create()
            val page = doc.startPage(info)
            val canvas = page.canvas
            canvas.drawColor(android.graphics.Color.WHITE)
            var y = margin.toFloat()
            if (pageIndex == 1 && titleLayout != null) {
                canvas.save()
                canvas.translate(margin.toFloat(), y)
                titleLayout.draw(canvas)
                canvas.restore()
                y += titleLayout.height + 40
            }
            val maxY = pageH - margin
            var linesOnPage = 0
            var lineStartIdx = cursorLine
            while (cursorLine < bodyLayout.lineCount) {
                val lineBottom = bodyLayout.getLineBottom(cursorLine)
                val lineTop = if (lineStartIdx == cursorLine) bodyLayout.getLineTop(cursorLine) else bodyLayout.getLineTop(lineStartIdx)
                if (y + (lineBottom - lineTop) > maxY && linesOnPage > 0) break
                cursorLine++
                linesOnPage++
            }
            if (linesOnPage > 0) {
                val charStart = bodyLayout.getLineStart(lineStartIdx)
                val charEnd = bodyLayout.getLineEnd(cursorLine - 1)
                if (charEnd > charStart) {
                    val segment = body.ifBlank { " " }.substring(charStart, charEnd)
                    val segLayout = layoutFor(segment, bodyPaint)
                    canvas.save()
                    canvas.translate(margin.toFloat(), y)
                    segLayout.draw(canvas)
                    canvas.restore()
                }
            }
            doc.finishPage(page)
            if (pageIndex > 200) break
        }
        val safeTitle = title.ifBlank { "מסמך" }
            .filter { it.isLetterOrDigit() || it == ' ' || it == '-' }
            .trim()
            .take(40)
            .ifBlank { "מסמך" }
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mami")
        dir.mkdirs()
        val f = File(dir, safeTitle.replace(' ', '_') + "_" + System.currentTimeMillis() + ".pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        f
    } catch (e: Exception) {
        null
    }
}

fun renderPdfPage(renderer: PdfRenderer, index: Int, width: Int): Bitmap? {
    synchronized(renderer) {
        val page = try {
            renderer.openPage(index)
        } catch (e: Exception) {
            return null
        }
        try {
            val w = width.coerceIn(200, 3000)
            val h = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(50)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bmp
        } finally {
            page.close()
        }
    }
}

@Composable
fun PdfViewer(file: File) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val renderer = remember(file) {
        try {
            PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
        } catch (e: Exception) {
            null
        }
    }
    DisposableEffect(renderer) {
        onDispose {
            try {
                renderer?.close()
            } catch (e: Exception) {
            }
        }
    }
    if (renderer == null) {
        Text("לא ניתן לפתוח את ה-PDF", color = TextColor, modifier = Modifier.padding(16.dp))
        return
    }
    var zoom by remember { mutableStateOf(1f) }
    var pen by remember { mutableStateOf(false) }
    var hl by remember { mutableStateOf(false) }
    var color by remember { mutableStateOf(ButtonPalette[5]) }
    var msg by remember { mutableStateOf("") }
    val strokes = remember(file) { mutableStateMapOf<Int, List<List<Offset>>>() }
    val listState = rememberLazyListState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wPx = with(density) { maxWidth.toPx() }.toInt()
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                ToolButton("-") { zoom = (zoom - 0.5f).coerceAtLeast(1f) }
                Text("%.1fx".format(Locale.US, zoom), color = SubColor, fontSize = 13.sp)
                ToolButton("+") { zoom = (zoom + 0.5f).coerceAtMost(3f) }
                Text(
                    "עמוד " + (listState.firstVisibleItemIndex + 1) + "/" + renderer.pageCount,
                    color = SubColor,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                ToolButton("הקודם") {
                    scope.launch { listState.animateScrollToItem((listState.firstVisibleItemIndex - 1).coerceAtLeast(0)) }
                }
                ToolButton("הבא") {
                    scope.launch { listState.animateScrollToItem((listState.firstVisibleItemIndex + 1).coerceAtMost(renderer.pageCount - 1)) }
                }
                ToolButton("עט", pen && !hl) { pen = !(pen && !hl); hl = false }
                ToolButton("מרקר", pen && hl) { pen = !(pen && hl); hl = true }
                ToolButton("נקה") { strokes.clear() }
                ToolButton("שמור עותק עם סימונים") {
                    msg = "שומר..."
                    val snapshot = strokes.toMap()
                    scope.launch {
                        val out = File(file.parentFile, file.nameWithoutExtension + "_annotated.pdf")
                        val ok = withContext(Dispatchers.IO) {
                            try {
                                val doc = PdfDocument()
                                for (i in 0 until renderer.pageCount) {
                                    val b = renderPdfPage(renderer, i, 1200) ?: continue
                                    val c = android.graphics.Canvas(b)
                                    val p = android.graphics.Paint()
                                    p.isAntiAlias = true
                                    p.style = android.graphics.Paint.Style.STROKE
                                    p.strokeCap = android.graphics.Paint.Cap.ROUND
                                    p.strokeJoin = android.graphics.Paint.Join.ROUND
                                    for (s in snapshot[i] ?: emptyList()) {
                                        if (s.size < 2) continue
                                        val path = android.graphics.Path()
                                        s.forEachIndexed { k, pt ->
                                            if (k == 0) path.moveTo(pt.x * b.width, pt.y * b.height)
                                            else path.lineTo(pt.x * b.width, pt.y * b.height)
                                        }
                                        c.drawPath(path, p)
                                    }
                                    val info = PdfDocument.PageInfo.Builder(b.width, b.height, i + 1).create()
                                    val pg = doc.startPage(info)
                                    pg.canvas.drawBitmap(b, 0f, 0f, null)
                                    doc.finishPage(pg)
                                }
                                FileOutputStream(out).use { doc.writeTo(it) }
                                doc.close()
                                true
                            } catch (e: Exception) {
                                false
                            }
                        }
                        msg = if (ok) "נשמר: " + out.name else "שמירה נכשלה"
                    }
                }
            }
            if (pen) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (c in ButtonPalette) {
                        Box(
                            modifier = Modifier
                                .size(if (c == color) 32.dp else 24.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .clickable { color = c }
                        )
                    }
                }
            }
            if (msg.isNotBlank()) Text(msg, color = SubColor, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(renderer.pageCount) { i ->
                    val page by produceState<Bitmap?>(null, i, zoom, wPx) {
                        value = withContext(Dispatchers.IO) { renderPdfPage(renderer, i, (wPx * zoom).toInt()) }
                    }
                    val pb = page
                    Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
                        if (pb == null) {
                            Box(modifier = Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                                Text("טוען...", color = SubColor)
                            }
                        } else {
                            val wDp = with(density) { pb.width.toDp() }
                            val hDp = with(density) { pb.height.toDp() }
                            var live by remember(i) { mutableStateOf(listOf<Offset>()) }
                            Box(modifier = Modifier.width(wDp).height(hDp)) {
                                Image(
                                    bitmap = pb.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(pen, i, color, hl) {
                                            if (pen) {
                                                detectDragGestures(
                                                    onDragStart = { live = listOf(Offset(it.x / size.width, it.y / size.height)) },
                                                    onDrag = { change, _ ->
                                                        live = live + Offset(change.position.x / size.width, change.position.y / size.height)
                                                    },
                                                    onDragEnd = {
                                                        if (live.size > 1) {
                                                            strokes[i] = (strokes[i] ?: emptyList()) + listOf(live)
                                                        }
                                                        live = emptyList()
                                                    }
                                                )
                                            }
                                        }
                                ) {
                                    val sw = if (hl) 22f else 5f
                                    val col = Color(color).copy(alpha = if (hl) 0.35f else 1f)
                                    for (s in strokes[i] ?: emptyList()) {
                                        val path = Path()
                                        s.forEachIndexed { k, pt ->
                                            if (k == 0) path.moveTo(pt.x * size.width, pt.y * size.height)
                                            else path.lineTo(pt.x * size.width, pt.y * size.height)
                                        }
                                        drawPath(path, col, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                    if (live.size > 1) {
                                        val path = Path()
                                        live.forEachIndexed { k, pt ->
                                            if (k == 0) path.moveTo(pt.x * size.width, pt.y * size.height)
                                            else path.lineTo(pt.x * size.width, pt.y * size.height)
                                        }
                                        drawPath(path, col, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OfficeViewer(file: File) {
    val ext = file.extension.lowercase()
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }
    val loaded by produceState<Any?>(null, file) {
        value = withContext(Dispatchers.IO) {
            when (ext) {
                "docx" -> docxParagraphs(file)
                "xlsx" -> xlsxSheets(file)
                else -> pptxSlides(file)
            }
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            "תצוגת תוכן בלבד: העיצוב המקורי (גופנים, תמונות) לא מוצג",
            color = SubColor,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
        val data = loaded
        if (data == null) {
            Text("טוען...", color = TextColor, modifier = Modifier.padding(16.dp))
        } else if (ext == "docx") {
            @Suppress("UNCHECKED_CAST")
            val paras = data as List<String>
            var text by remember(file) { mutableStateOf(paras.joinToString("\n")) }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                ToolButton("שמור כ-DOCX חדש") {
                    val out = File(file.parentFile, file.nameWithoutExtension + "_edited.docx")
                    msg = try {
                        writeDocx(out, text.split("\n"))
                        "נשמר: " + out.name + " (פשוט, בלי עיצוב מקורי)"
                    } catch (e: Exception) {
                        "שמירה נכשלה"
                    }
                }
                ToolButton("ייצא כטקסט") {
                    val out = File(file.parentFile, file.nameWithoutExtension + ".txt")
                    msg = try {
                        out.writeText(text)
                        "נשמר: " + out.name
                    } catch (e: Exception) {
                        "שמירה נכשלה"
                    }
                }
            }
            if (msg.isNotBlank()) Text(msg, color = SubColor, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                textStyle = TextStyle(color = TextColor, fontSize = 15.sp, lineHeight = 22.sp),
                cursorBrush = SolidColor(AccentColor),
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)
            )
        } else if (ext == "xlsx") {
            @Suppress("UNCHECKED_CAST")
            val sheets = data as List<Pair<String, List<List<String>>>>
            var sel by remember(file) { mutableStateOf(0) }
            if (sheets.isEmpty()) {
                Text("לא נמצא תוכן", color = TextColor, modifier = Modifier.padding(16.dp))
            } else {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    sheets.forEachIndexed { i, s -> ToolButton(s.first, i == sel) { sel = i } }
                    ToolButton("ייצא CSV") {
                        val out = File(file.parentFile, file.nameWithoutExtension + "_" + sheets[sel].first + ".csv")
                        msg = try {
                            out.writeText(csvOf(sheets[sel].second))
                            "נשמר: " + out.name
                        } catch (e: Exception) {
                            "שמירה נכשלה"
                        }
                    }
                }
                if (msg.isNotBlank()) Text(msg, color = SubColor, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
                val rows = sheets[sel.coerceIn(0, sheets.size - 1)].second
                Box(modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                    LazyColumn(modifier = Modifier.fillMaxHeight()) {
                        items(rows) { r ->
                            Row {
                                for (c in r) {
                                    Text(
                                        c,
                                        color = TextColor,
                                        fontSize = 13.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .width(110.dp)
                                            .border(0.5.dp, SubColor.copy(alpha = 0.3f))
                                            .padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            @Suppress("UNCHECKED_CAST")
            val slides = data as List<String>
            LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                itemsIndexed(slides) { i, s ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(SurfaceColor)
                            .padding(16.dp)
                    ) {
                        Text("שקופית " + (i + 1), color = MutedColor, style = MamiType.caption)
                        Spacer(Modifier.height(8.dp))
                        Text(s.ifBlank { "(ללא טקסט)" }, color = TextColor, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ZipViewer(file: File, onOpen: (File) -> Unit) {
    val context = LocalContext.current
    var msg by remember { mutableStateOf("") }
    val entries = remember(file) {
        try {
            ZipFile(file).use { zf -> zf.entries().toList().map { Pair(it.name, it.size) } }
        } catch (e: Exception) {
            emptyList()
        }
    }
    fun extract(name: String, dir: File): File? {
        return try {
            ZipFile(file).use { zf ->
                val e = zf.getEntry(name) ?: return null
                val target = File(dir, name)
                if (!target.canonicalPath.startsWith(dir.canonicalPath)) return null
                if (e.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    zf.getInputStream(e).use { ins -> FileOutputStream(target).use { o -> ins.copyTo(o) } }
                }
                target
            }
        } catch (e: Exception) {
            null
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(entries.size.toString() + " פריטים", color = SubColor, modifier = Modifier.padding(12.dp))
            ToolButton("חלץ הכול") {
                val dir = File(file.parentFile, file.nameWithoutExtension)
                dir.mkdirs()
                var n = 0
                for (e in entries) if (extract(e.first, dir) != null) n++
                msg = "חולצו $n פריטים לתיקייה " + dir.name
            }
        }
        if (msg.isNotBlank()) Text(msg, color = SubColor, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(entries) { e ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!e.first.endsWith("/")) {
                                val dir = File(context.cacheDir, "zipview")
                                dir.mkdirs()
                                val f = extract(e.first, dir)
                                if (f != null) onOpen(f) else msg = "פתיחה נכשלה"
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(e.first, color = TextColor, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text((e.second / 1024).toString() + "KB", color = SubColor, fontSize = 13.sp)
                }
            }
        }
    }
}
