package com.mami.app

import android.content.SharedPreferences
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

data class SlideItem(val title: String, val body: String)
data class Presentation(val id: Long, val title: String, val slides: List<SlideItem>)

// מחלקת טקסט חופשי שהמשתמש הכתיב בקול לשקפים: כל שורה שמתחילה במספר, מקף
// או "שקף" נחשבת לכותרת שקף חדש, והשאר הוא תוכן השקף.
fun parseSlidesText(title: String, raw: String): Presentation {
    val lines = raw.split("\n").map { it.trim() }.filter { it.isNotBlank() }
    val slides = ArrayList<SlideItem>()
    var curTitle = ""
    var curBody = StringBuilder()
    val marker = Regex("^(\\d+[.)]|שקף\\s*\\d*[:.]?|[-•])\\s*(.*)$")
    fun flush() {
        if (curTitle.isNotBlank() || curBody.isNotEmpty()) {
            slides.add(SlideItem(curTitle.ifBlank { "שקף ${slides.size + 1}" }, curBody.toString().trim()))
        }
    }
    for (line in lines) {
        val m = marker.find(line)
        if (m != null && m.groupValues[2].isNotBlank() && m.groupValues[2].length < 70) {
            flush()
            curTitle = m.groupValues[2].trim()
            curBody = StringBuilder()
        } else {
            if (curBody.isNotEmpty()) curBody.append("\n")
            curBody.append(line)
        }
    }
    flush()
    if (slides.isEmpty()) slides.add(SlideItem(title, raw.trim()))
    return Presentation(System.nanoTime(), title, slides)
}

fun loadPresentations(p: SharedPreferences): List<Presentation> {
    val out = ArrayList<Presentation>()
    return try {
        val arr = JSONArray(p.getString("slides", "[]") ?: "[]")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val sArr = o.getJSONArray("s")
            val slides = ArrayList<SlideItem>()
            for (j in 0 until sArr.length()) {
                val so = sArr.getJSONObject(j)
                slides.add(SlideItem(so.optString("t", ""), so.optString("b", "")))
            }
            out.add(Presentation(o.optLong("id"), o.optString("title", ""), slides))
        }
        out
    } catch (e: Exception) {
        out
    }
}

fun savePresentations(p: SharedPreferences, list: List<Presentation>) {
    val arr = JSONArray()
    for (pres in list.takeLast(15)) {
        val sArr = JSONArray()
        for (s in pres.slides) {
            sArr.put(JSONObject().put("t", s.title).put("b", s.body))
        }
        arr.put(JSONObject().put("id", pres.id).put("title", pres.title).put("s", sArr))
    }
    p.edit().putString("slides", arr.toString()).apply()
}

@Composable
fun SlideViewer(pres: Presentation, onClose: () -> Unit) {
    var idx by remember { mutableStateOf(0) }
    val slide = pres.slides[idx.coerceIn(0, pres.slides.size - 1)]
    BackHandler { onClose() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgColor)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            val context = LocalContext.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(pres.title, color = SubColor, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        val f = exportPresentationToPptx(context, pres)
                        if (f != null) {
                            Toast.makeText(context, "נשמר: " + f.name, Toast.LENGTH_LONG).show()
                            shareFile(context, f)
                        } else {
                            Toast.makeText(context, "לא הצלחתי לייצא את הקובץ", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("ייצוא PowerPoint", color = AccentColor, fontSize = 13.sp) }
                    IconButton(onClick = onClose) {
                        Text("✕", color = TextColor, fontSize = 18.sp)
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    slide.title,
                    style = TextStyle(
                        color = TextColor,
                        fontSize = 28.sp,
                        lineHeight = 34.sp,
                        letterSpacing = (-0.4).sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Spacer(Modifier.height(16.dp))
                if (slide.body.isNotBlank()) {
                    Text(slide.body, color = TextColor, fontSize = 18.sp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (idx > 0) idx-- }) {
                    Text("‹ הקודם", color = TextColor, fontSize = 15.sp)
                }
                Text((idx + 1).toString() + " / " + pres.slides.size, color = SubColor, fontSize = 13.sp)
                IconButton(onClick = { if (idx < pres.slides.size - 1) idx++ }) {
                    Text("הבא ›", color = TextColor, fontSize = 15.sp)
                }
            }
        }
    }
}
