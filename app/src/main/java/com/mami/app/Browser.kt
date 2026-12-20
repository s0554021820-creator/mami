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

// דפדפן פנימי בעיצוב אחיד עם שאר מאמי: אותה רמפה ניטרלית (כולל מצב כהה),
// סרגלים שקטים עם קו שיער, ואייקוני קו מהסט של מאמי.
private val ChromeBg: Color get() = BgColor
private val ChromeOmnibox: Color get() = RaisedColor
private val ChromeIcon: Color get() = SubColor
private val ChromeText: Color get() = TextColor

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
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTap(MamiIcons.Close, "סגירת הדפדפן", tint = ChromeText) { onClose() }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(ControlShape)
                    .background(ChromeOmnibox)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LineIcon(
                    if (currentUrl.startsWith("https://")) MamiIcons.Lock else MamiIcons.Info,
                    tint = ChromeIcon, size = 16.dp,
                    contentDescription = if (currentUrl.startsWith("https://")) "חיבור מאובטח" else "חיבור לא מאובטח"
                )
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
                    IconTap(MamiIcons.Close, "עצירת הטעינה", tint = ChromeIcon, touch = 32.dp, iconSize = 16.dp) { webViewRef?.stopLoading() }
                }
            }
            Box {
                IconTap(MamiIcons.More, "תפריט", tint = ChromeText) { menuOpen = true }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("רענון") }, onClick = {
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
                    DropdownMenuItem(text = { Text("פתיחה באפליקציה חיצונית") }, onClick = {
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
                    DropdownMenuItem(text = { Text("סגירה") }, onClick = {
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
                color = AccentColor,
                trackColor = Hairline
            )
        } else {
            Box(Modifier.fillMaxWidth().height(2.dp).background(Hairline))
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
        // סרגל תחתון: אחורה / בית / קדימה. כיוון החצים מתהפך לבד בעברית.
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hairline))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(ChromeBg)
                .padding(horizontal = 24.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconTap(MamiIcons.Back, "אחורה", tint = ChromeText, enabled = canGoBack) { webViewRef?.goBack() }
            IconTap(MamiIcons.Home, "דף הבית", tint = ChromeText) { webViewRef?.loadUrl("https://www.google.com") }
            IconTap(MamiIcons.Forward, "קדימה", tint = ChromeText, enabled = canGoForward) { webViewRef?.goForward() }
        }
    }

    if (aboutOpen) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0x99000000)).clickable { aboutOpen = false },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .quietSurface(SurfaceColor, PanelShape)
                    .padding(24.dp)
            ) {
                VoiceMark(32.dp)
                Box(Modifier.size(16.dp))
                Text("הדפדפן של מאמי", style = MamiType.title, color = ChromeText)
                Text("קישורים שמאמי פותחת נשארים כאן, בתוך האפליקציה", style = MamiType.small, color = ChromeIcon, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
