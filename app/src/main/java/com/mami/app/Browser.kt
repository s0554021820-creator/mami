package com.mami.app

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

// דפדפן פנימי בעיצוב אחיד עם שאר מאמי: סרגלי ה"כרום" (למעלה ולמטה) הם עכשיו
// שכבות "זכוכית" מרחפות מעל התוכן, באותה שפה עיצובית של שאר האפליקציה -
// במקום פסים לבנים שטוחים שלא השתנו כשעיצבנו את שאר המסכים.
private val ChromeBg = Color(0xFFF2F2F7)
private val ChromeOmnibox = Color(0xFFEDEEF2)
private val ChromeBlue = Color(0xFF1A73E8)
private val ChromeIcon = Color(0xFF6B6B70)
private val ChromeText = Color(0xFF1C1C1E)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MamiBrowser(startUrl: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var currentUrl by remember { mutableStateOf(startUrl) }
    var addressInput by remember { mutableStateOf(startUrl) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableStateOf(0f) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
    }

    Column(modifier = Modifier.fillMaxSize().background(ChromeBg)) {
        // סרגל כתובת עליון - שכבת זכוכית מרחפת, כמו הסרגל העליון במסך הראשי
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .glassSurface(Color.White, alpha = 0.82f, shape = RoundedCornerShape(26.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(ChromeOmnibox)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (currentUrl.startsWith("https://")) "🔒" else "ⓘ", fontSize = 13.sp, color = ChromeIcon)
                Box(Modifier.size(8.dp))
                BasicTextField(
                    value = addressInput,
                    onValueChange = { addressInput = it },
                    singleLine = true,
                    textStyle = MamiType.body.copy(fontSize = 14.sp, color = ChromeText),
                    modifier = Modifier.weight(1f),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Go
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = {
                        val u = fixUrl(addressInput) ?: ("https://www.google.com/search?q=" + Uri.encode(addressInput))
                        webViewRef?.loadUrl(u)
                    })
                )
                if (loading) {
                    Text("✕", fontSize = 13.sp, color = ChromeIcon, modifier = Modifier.clickable { webViewRef?.stopLoading() })
                }
            }
            Box(Modifier.size(8.dp))
            // כפתור "טאב" - מציג ריבוע עם המספר 1, כמו מחליף הטאבים של Chrome
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .springyTap { }
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("1", fontSize = 13.sp, color = ChromeIcon)
            }
            Box(Modifier.size(4.dp))
            Box {
                Text(
                    "⋮",
                    fontSize = 20.sp,
                    color = ChromeIcon,
                    modifier = Modifier.springyTap { menuOpen = true }.padding(6.dp)
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("רענן") }, onClick = {
                        menuOpen = false
                        webViewRef?.reload()
                    })
                    DropdownMenuItem(text = { Text("שיתוף") }, onClick = {
                        menuOpen = false
                        try {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, currentUrl)
                            }
                            context.startActivity(Intent.createChooser(send, null))
                        } catch (e: Exception) {
                        }
                    })
                    DropdownMenuItem(text = { Text("פתח באפליקציה חיצונית") }, onClick = {
                        menuOpen = false
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                        } catch (e: Exception) {
                        }
                    })
                    DropdownMenuItem(text = { Text("אודות מאמי") }, onClick = {
                        menuOpen = false
                        aboutOpen = true
                    })
                    DropdownMenuItem(text = { Text("סגור") }, onClick = {
                        menuOpen = false
                        onClose()
                    })
                }
            }
        }
        if (loading) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0.05f, 1f) },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = ChromeBlue,
                trackColor = ChromeBg
            )
        } else {
            Box(Modifier.fillMaxWidth().height(2.dp))
        }
        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress / 100f
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                loading = true
                                if (url != null) {
                                    currentUrl = url
                                    addressInput = url
                                }
                                canGoBack = view?.canGoBack() ?: false
                                canGoForward = view?.canGoForward() ?: false
                            }
                            override fun onPageFinished(view: WebView?, url: String?) {
                                loading = false
                                canGoBack = view?.canGoBack() ?: false
                                canGoForward = view?.canGoForward() ?: false
                            }
                        }
                        webViewRef = this
                        loadUrl(startUrl)
                    }
                }
            )
        }
        // סרגל תחתון: בית / חזרה / קדימה / טאב / תפריט - אותה שכבת זכוכית מרחפת
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .glassSurface(Color.White, alpha = 0.82f, shape = RoundedCornerShape(26.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "⌂",
                fontSize = 20.sp,
                color = ChromeIcon,
                modifier = Modifier.springyTap { webViewRef?.loadUrl("https://www.google.com") }
            )
            Text(
                "◀",
                fontSize = 18.sp,
                color = if (canGoBack) ChromeIcon else Color(0xFFBDC1C6),
                modifier = Modifier.clickable(enabled = canGoBack) { webViewRef?.goBack() }
            )
            Text(
                "▶",
                fontSize = 18.sp,
                color = if (canGoForward) ChromeIcon else Color(0xFFBDC1C6),
                modifier = Modifier.clickable(enabled = canGoForward) { webViewRef?.goForward() }
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                Text("1", fontSize = 13.sp, color = ChromeIcon)
            }
            Text(
                "✕",
                fontSize = 18.sp,
                color = ChromeIcon,
                modifier = Modifier.springyTap { onClose() }
            )
        }
    }

    if (aboutOpen) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0x99000000)).clickable { aboutOpen = false },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .glassSurface(Color.White, alpha = 0.95f, shape = RoundedCornerShape(20.dp))
                    .padding(24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(OrbViolet, OrbRose))),
                    contentAlignment = Alignment.Center
                ) {
                    Text("מ", fontSize = 22.sp, color = Color.White)
                }
                Box(Modifier.size(10.dp))
                Text("מאמי - דפדפן פנימי", style = MamiType.title.copy(fontSize = 15.sp), color = ChromeText)
                Text("מופעל בתוך אפליקציית מאמי", fontSize = 12.sp, color = ChromeIcon, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
