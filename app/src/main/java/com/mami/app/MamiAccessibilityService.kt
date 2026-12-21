package com.mami.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.os.Build
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

// ============================================================
// שירות נגישות (Accessibility) - בלי רוט ובלי Shizuku, בדיוק כמו שביקשת.
// מאפשר למאמי לקרוא מה כתוב על המסך, ללחוץ על טקסט/כפתור, להקליד לשדה פעיל,
// לגלול ולבצע פעולות גלובליות (חזרה/בית/אחרונים) - בכל אפליקציה שפתוחה כרגע,
// בדיוק כמו אפליקציות אוטומציה מוכרות (למשל Tasker).
//
// חששות שחשוב שתדעי:
// 1. זו הרשאה רחבה - היא מאפשרת למאמי "לראות" ו"ללחוץ" בתוך כל אפליקציה, לא רק
//    במאמי עצמה. בגלל זה כל פעולה כזו (screen_tap/screen_type/screen_scroll)
//    עוברת דרך אותו מנגנון אישור שכבר קיים במאמי (לא אוטומטי כברירת מחדל).
// 2. בניגוד לפרויקט שהראית לי - אין כאן שום "מסך וירטואלי נסתר" או רוט. הפעולות
//    קורות על המסך האמיתי שפתוח כרגע ותוכלי לראות אותן (או לראות את התוצאה שלהן).
// 3. דורש אישור ידני חד-פעמי שלך ב-Settings → Accessibility.
// 4. קריאת מסך (screen_read) לא תמיד מדויקת ב-100% - תלוי איך כל אפליקציה בנויה.
// ============================================================

class MamiAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: MamiAccessibilityService? = null

        // הלחיצה האחרונה שהמשתמש עשה (מה שמאמי "ראתה"): טקסט/תיאור, זמן, ומיקום.
        @Volatile var lastTapText: String = ""
        @Volatile var lastTapTime: Long = 0L
        @Volatile var lastTapX: Int = -1
        @Volatile var lastTapY: Int = -1
        @Volatile var lastTapLong: Boolean = false

        // "מה מאמי רואה על המסך": טקסט המסך של האפליקציה האחרונה שהמשתמש היה בה
        // (לפני שחלונית מאמי נפתחה מעליה), כדי שמאמי תוכל לעזור לגבי מה שמוצג.
        @Volatile var lastAppPackage: String = ""
        @Volatile var lastScreenText: String = ""
        @Volatile var lastScreenTime: Long = 0L
    }

    override fun onServiceConnected() { instance = this }
    override fun onDestroy() { instance = null; super.onDestroy() }

    // מאזין לאירועי לחיצה - כך מאמי יודעת *על מה* המשתמש לחץ (זה מה שאפשר
    // לראות דרך הנגישות; מעקב רציף אחרי האצבע עצמה מוגבל באנדרואיד ולא נתמך
    // בלי לחסום את המסך).
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val t = event.eventType
        if (t == AccessibilityEvent.TYPE_VIEW_CLICKED || t == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) {
            try {
                val src = event.source
                val label = (event.text?.joinToString(" ")?.ifBlank { null })
                    ?: src?.text?.toString()
                    ?: src?.contentDescription?.toString()
                    ?: ""
                lastTapText = label
                lastTapTime = System.currentTimeMillis()
                lastTapLong = (t == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED)
                if (src != null) {
                    val r = Rect()
                    src.getBoundsInScreen(r)
                    lastTapX = r.centerX()
                    lastTapY = r.centerY()
                }
            } catch (e: Exception) {
            }
        }
        // מטמון תוכן המסך כשעוברים לאפליקציה אחרת (לא מאמי עצמה ולא המסך הבית/מערכת).
        if (t == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            try {
                val pkg = event.packageName?.toString() ?: ""
                if (pkg.isNotBlank() && pkg != packageName &&
                    !pkg.contains("launcher") && pkg != "com.android.systemui") {
                    val texts = readScreen()
                    if (texts.isNotEmpty()) {
                        lastAppPackage = pkg
                        lastScreenText = texts.joinToString("\n").take(4000)
                        lastScreenTime = System.currentTimeMillis()
                    }
                }
            } catch (e: Exception) {
            }
        }
    }

    override fun onInterrupt() {}

    // טקסט המסך הנוכחי אם זמין, אחרת האחרון שנקלט מאפליקציה אחרת.
    fun snapshotScreenText(): String {
        val now = try { readScreen().joinToString("\n").take(4000) } catch (e: Exception) { "" }
        return if (now.isNotBlank()) now else lastScreenText
    }

    // צילום מסך דרך פעולת המערכת (אנדרואיד 11+). התמונה נשמרת בגלריה אוטומטית ע"י המערכת.
    fun takeScreenshotGlobal(): Boolean {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    // צילום מסך אמיתי שמוחזר כ-base64 (JPEG מוקטן), כדי שמאמי "תראה" את המסך
    // ויזואלית דרך מודל ראייה. דורש אנדרואיד 11+ (API 30). המודל מקבל את התמונה
    // ומתאר/עונה עליה. מקטינים ל-~1024px ואיכות 70 כדי לא לשלוח תמונה כבדה.
    fun captureScreenshotBase64(onResult: (String?) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) { onResult(null); return }
        try {
            takeScreenshot(
                android.view.Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        try {
                            val buffer = result.hardwareBuffer
                            val cs = result.colorSpace
                            val hw = android.graphics.Bitmap.wrapHardwareBuffer(buffer, cs)
                            buffer.close()
                            if (hw == null) { onResult(null); return }
                            val b64 = encodeDownscaledJpeg(hw)
                            try { hw.recycle() } catch (e: Exception) {}
                            onResult(b64)
                        } catch (e: Exception) { onResult(null) }
                    }
                    override fun onFailure(errorCode: Int) { onResult(null) }
                }
            )
        } catch (e: Exception) { onResult(null) }
    }

    private fun encodeDownscaledJpeg(src: android.graphics.Bitmap): String {
        // עותק תוכנה (hardware bitmap לא ניתן לדחיסה ישירה)
        val soft = if (src.config == android.graphics.Bitmap.Config.HARDWARE)
            src.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else src
        val maxDim = 1024
        val w = soft.width
        val h = soft.height
        val scale = minOf(1f, maxDim.toFloat() / maxOf(w, h).toFloat())
        val scaled = if (scale < 1f)
            android.graphics.Bitmap.createScaledBitmap(soft, (w * scale).toInt(), (h * scale).toInt(), true)
        else soft
        val out = java.io.ByteArrayOutputStream()
        scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, out)
        return android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
    }

    // מצייר עיגול + חץ על הכפתור/טקסט המבוקש, כדי להראות למשתמש איפה ללחוץ.
    fun highlightText(text: String, label: String = text): Boolean {
        val node = findByText(text) ?: return false
        val r = Rect()
        node.getBoundsInScreen(r)
        ScreenOverlay.circleAround(this, r, label)
        return true
    }

    // קוראת את המסך *כולו* - מכל החלונות הפתוחים, לא רק החלון הפעיל.
    // חשוב: כשחלונית מאמי פתוחה מעל אפליקציה אחרת, rootInActiveWindow מחזיר את
    // החלון של מאמי בלבד. לכן אנחנו עוברים על כל החלונות (windows) ומדלגים על
    // החלון/שכבת-העל של מאמי עצמה, כדי שמאמי "תראה" את מה שמאחוריה על המסך.
    fun readScreen(): List<String> {
        val out = mutableListOf<String>()
        val visit: (AccessibilityNodeInfo) -> Unit = { n ->
            n.text?.let { if (it.isNotBlank()) out.add(it.toString()) }
            n.contentDescription?.let { if (it.isNotBlank()) out.add(it.toString()) }
        }
        var readAny = false
        try {
            val wins = windows
            if (wins != null && wins.isNotEmpty()) {
                for (w in wins) {
                    val root = try { w.root } catch (e: Exception) { null } ?: continue
                    val pkg = root.packageName?.toString() ?: ""
                    if (pkg == packageName) continue       // מדלגים על החלון של מאמי עצמה
                    if (pkg == "com.android.systemui") continue
                    collect(root, visit)
                    readAny = true
                }
            }
        } catch (e: Exception) {}
        if (!readAny) {
            // גיבוי: החלון הפעיל - אבל רק אם אינו מאמי עצמה. אם זו מאמי (חלונית
            // העוזר פתוחה ואין חלון אחר ברשימה), מחזירים ריק, כדי ש-snapshotScreenText
            // ייפול חזרה לתוכן המסך שנקלט *לפני* שמאמי נפתחה (lastScreenText).
            val root = rootInActiveWindow
            val pkg = root?.packageName?.toString() ?: ""
            if (root != null && pkg != packageName) collect(root, visit)
        }
        return out.distinct()
    }

    fun tapText(text: String): Boolean {
        val node = findByText(text) ?: return false
        return tapNode(node)
    }

    fun tapNode(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            n = n.parent
        }
        val r = Rect()
        node.getBoundsInScreen(r)
        return tapAt(r.exactCenterX(), r.exactCenterY())
    }

    fun tapAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun typeText(text: String): Boolean {
        val field = findFocusedEditable() ?: findFirstEditable() ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun scrollForward(): Boolean =
        findScrollable()?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) ?: false

    fun scrollBackward(): Boolean =
        findScrollable()?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) ?: false

    // לחיצה ארוכה - שימושי לתפריטי הקשר, בחירת טקסט, סימון הודעה וכו'.
    fun longPressText(text: String): Boolean {
        val node = findByText(text) ?: return false
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable || n.isLongClickable) {
                if (n.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) return true
                break
            }
            n = n.parent
        }
        val r = Rect()
        node.getBoundsInScreen(r)
        return longPressAt(r.exactCenterX(), r.exactCenterY())
    }

    fun longPressAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 700))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    // לוחץ על כפתור "שלח" של וואטסאפ אחרי שהצ'אט נפתח עם ההודעה כבר מוכנה.
    // מנסה קודם לפי מזהה-תצוגה (הכי אמין), ואם לא - לפי תיאור/טקסט בעברית/אנגלית.
    // כי האפליקציה נפתחת ברקע ולוקח לה רגע לטעון, הניסיון חוזר כמה פעמים.
    fun tapWhatsAppSend(onResult: (Boolean) -> Unit) {
        val handler = Handler(Looper.getMainLooper())
        val sendIds = listOf("com.whatsapp:id/send", "com.whatsapp.w4b:id/send")
        val sendDescs = listOf("שלח", "שליחה", "Send", "send")
        val maxTries = 8
        var tries = 0
        val runner = object : Runnable {
            override fun run() {
                tries++
                var node: AccessibilityNodeInfo? = null
                for (id in sendIds) {
                    node = findByViewId(id)
                    if (node != null) break
                }
                if (node == null) {
                    for (d in sendDescs) {
                        node = findSendByDesc(d)
                        if (node != null) break
                    }
                }
                if (node != null && tapNode(node)) {
                    onResult(true)
                } else if (tries < maxTries) {
                    handler.postDelayed(this, 500)
                } else {
                    onResult(false)
                }
            }
        }
        // השהיה ראשונית כדי לתת לצ'אט להיטען
        handler.postDelayed(runner, 1200)
    }

    // ============================================================
    // יזימת שיחה בוואטסאפ דרך החיפוש הפנימי של האפליקציה (לא דרך wa.me).
    // שימושי כשאיש הקשר לא שמור עם מספר, או שמור בשם אחר ממה שהמשתמש זוכר -
    // כי החיפוש של וואטסאפ מוצא גם לפי שם צ'אט/כינוי. הכל צעד-אחר-צעד עם
    // השהיות וניסיונות חוזרים, והמשתמש רואה הכל. אם צעד נכשל - מחזירים בכנות
    // באיזה שלב נתקענו, בלי להעמיד פנים שהצליח.
    // תוצאות: "SENT" (נשלח), "READY" (ההודעה מוכנה, צריך ללחוץ שליחה),
    // "OPENED" (הצ'אט נפתח, בלי הודעה), או "STUCK:<שלב>".
    // ============================================================
    fun whatsappComposeBySearch(name: String, message: String, autoSend: Boolean, onResult: (String) -> Unit) {
        val searchIconIds = listOf("com.whatsapp:id/menuitem_search", "com.whatsapp.w4b:id/menuitem_search")
        val searchInputIds = listOf(
            "com.whatsapp:id/search_input", "com.whatsapp:id/search_src_text",
            "com.whatsapp.w4b:id/search_input", "com.whatsapp.w4b:id/search_src_text"
        )
        val entryIds = listOf("com.whatsapp:id/entry", "com.whatsapp.w4b:id/entry")
        val rowNameIds = listOf("com.whatsapp:id/contactpicker_row_name", "com.whatsapp.w4b:id/contactpicker_row_name")

        val steps = ArrayList<Pair<String, () -> Boolean>>()
        steps.add("חיפוש" to { tapFirstViewId(searchIconIds) || tapByLabel(listOf("חיפוש", "חפש", "Search")) })
        steps.add("הקלדת השם" to { setTextInViewId(searchInputIds, name) || typeText(name) })
        steps.add("בחירת איש הקשר" to { tapFirstContactResult(name, rowNameIds) })
        if (message.isNotBlank()) {
            steps.add("הקלדת ההודעה" to { setTextInViewId(entryIds, message) || typeText(message) })
        }

        runSteps(steps, delay = 1000L, triesPer = 12, firstDelay = 1800L) { ok, failedStep ->
            when {
                !ok -> onResult("STUCK:$failedStep")
                message.isBlank() -> onResult("OPENED")
                autoSend -> tapWhatsAppSend { sent -> onResult(if (sent) "SENT" else "READY") }
                else -> onResult("READY")
            }
        }
    }

    // מריץ רצף צעדים לפי הסדר. כל צעד חוזר על עצמו עד triesPer פעמים (עם השהיה)
    // עד שהוא מצליח, ואז עובר לצעד הבא. אם צעד נכשל בכל הניסיונות - עוצר ומדווח.
    private fun runSteps(
        steps: List<Pair<String, () -> Boolean>>,
        delay: Long,
        triesPer: Int,
        firstDelay: Long,
        onDone: (Boolean, String) -> Unit
    ) {
        if (steps.isEmpty()) { onDone(true, ""); return }
        val handler = Handler(Looper.getMainLooper())
        var idx = 0
        var attempt = 0
        val runner = object : Runnable {
            override fun run() {
                if (idx >= steps.size) { onDone(true, ""); return }
                val (label, action) = steps[idx]
                attempt++
                val success = try { action() } catch (e: Exception) { false }
                if (success) {
                    idx++; attempt = 0
                    handler.postDelayed(this, delay)
                } else if (attempt < triesPer) {
                    handler.postDelayed(this, delay)
                } else {
                    onDone(false, label)
                }
            }
        }
        handler.postDelayed(runner, firstDelay)
    }

    private fun tapFirstViewId(ids: List<String>): Boolean {
        for (id in ids) {
            val node = findByViewId(id)
            if (node != null && tapNode(node)) return true
        }
        return false
    }

    private fun tapByLabel(candidates: List<String>): Boolean {
        val node = findActionNode(candidates) ?: return false
        return tapNode(node)
    }

    private fun setTextInViewId(ids: List<String>, text: String): Boolean {
        for (id in ids) {
            val node = findByViewId(id) ?: continue
            if (!node.isEditable) continue
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return true
        }
        return false
    }

    // מנקה שם להשוואה: מוריד ניקוד עברי, מאחד רישיות, זורק סימני פיסוק ורווחים כפולים.
    private fun normalizeName(s: String): String =
        s.replace(Regex("[\\u0591-\\u05C7]"), "")
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    // ציון התאמה בין השם שביקשו לבין טקסט של שורת-תוצאה. גבוה = התאמה טובה יותר.
    // תומך במצב שבו ביקשו רק שם פרטי ("הודיה") ואיש הקשר שמור בשם מלא ("הודיה כהן"),
    // וגם להפך. 0 = לא תואם.
    private fun nameMatchScore(wanted: String, wantedTokens: List<String>, candidate: String): Int {
        if (candidate.isBlank() || wanted.isBlank()) return 0
        if (candidate == wanted) return 100
        val candTokens = candidate.split(" ").filter { it.isNotBlank() }
        if (wantedTokens.isNotEmpty() && wantedTokens.all { wt -> candTokens.any { it == wt } }) return 80
        if (candidate.startsWith(wanted) || wanted.startsWith(candidate)) return 70
        val shared = wantedTokens.count { wt -> candTokens.any { it == wt || it.startsWith(wt) || wt.startsWith(it) } }
        if (shared > 0) return 40 + shared
        if (candidate.contains(wanted) || wanted.contains(candidate)) return 30
        return 0
    }

    // לוחץ על תוצאת החיפוש הנכונה. מעדיף שורות שם-איש-קשר אמיתיות (לפי מזהה-תצוגה)
    // ובתוכן את ההתאמה הטובה ביותר לשם שביקשו, כדי לא ללחוץ בטעות על תצוגה-מקדימה
    // של הודעה שמכילה את השם. אם אין התאמה חזקה - לוקח את השורה הראשונה (וואטסאפ כבר
    // סינן לפי מה שהוקלד). רק אם אין שורות בכלל נופלים לסריקה כללית.
    private fun tapFirstContactResult(name: String, rowNameIds: List<String>): Boolean {
        val root = rootInActiveWindow ?: return false
        val wanted = normalizeName(name)
        val wantedTokens = wanted.split(" ").filter { it.isNotBlank() }

        // 1) שורות שם-איש-קשר לפי מזהה-תצוגה - נבחר את ההתאמה הטובה ביותר
        val rows = ArrayList<AccessibilityNodeInfo>()
        for (id in rowNameIds) {
            root.findAccessibilityNodeInfosByViewId(id)?.let { rows.addAll(it) }
        }
        var best: AccessibilityNodeInfo? = null
        var bestScore = 0
        for (n in rows) {
            val score = nameMatchScore(wanted, wantedTokens, normalizeName(n.text?.toString() ?: ""))
            if (score > bestScore) { bestScore = score; best = n }
        }
        if (best != null && bestScore >= 40 && tapNode(best!!)) return true
        if (rows.isNotEmpty() && tapNode(rows.first())) return true

        // 2) גיבוי: צומת לחיץ עם ההתאמה הכי טובה לשם
        var fbBest: AccessibilityNodeInfo? = null
        var fbScore = 0
        collect(root) { n ->
            val clickable = n.isClickable || n.parent?.isClickable == true
            if (!clickable) return@collect
            val score = nameMatchScore(wanted, wantedTokens, normalizeName(n.text?.toString() ?: ""))
            if (score > fbScore) { fbScore = score; fbBest = n }
        }
        if (fbBest != null && fbScore >= 40 && tapNode(fbBest!!)) return true
        return false
    }

    // לחיצה אוטומטית על כפתור "התקן" בגוגל פליי (ככל שאנדרואיד מתיר - המשתמש
    // עדיין רואה הכל; אין התקנה שקטה באמת, זו מגבלת אבטחה של המערכת).
    fun tapPlayInstall(onResult: (Boolean) -> Unit) {
        val handler = Handler(Looper.getMainLooper())
        val texts = listOf("התקן", "Install", "קבל", "Get")
        val maxTries = 12
        var tries = 0
        val runner = object : Runnable {
            override fun run() {
                tries++
                val node = findInstallButton(texts)
                if (node != null && tapNode(node)) {
                    onResult(true)
                } else if (tries < maxTries) {
                    handler.postDelayed(this, 700)
                } else {
                    onResult(false)
                }
            }
        }
        // דף האפליקציה בפליי לוקח רגע להיטען
        handler.postDelayed(runner, 1500)
    }

    private fun findInstallButton(texts: List<String>): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        var found: AccessibilityNodeInfo? = null
        collect(root) { n ->
            if (found == null) {
                val t = (n.text?.toString() ?: "").trim()
                if (texts.any { t.equals(it, ignoreCase = true) } &&
                    (n.isClickable || n.parent?.isClickable == true)) {
                    found = n
                }
            }
        }
        if (found == null) {
            for (tx in texts) {
                found = findByText(tx)
                if (found != null) break
            }
        }
        return found
    }

    private fun findByViewId(viewId: String): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        return root.findAccessibilityNodeInfosByViewId(viewId)?.firstOrNull { it.isVisibleToUser }
            ?: root.findAccessibilityNodeInfosByViewId(viewId)?.firstOrNull()
    }

    // מחפש ספציפית כפתור שליחה: רק צומת לחיץ שהתיאור/טקסט שלו מתאים בדיוק,
    // כדי לא ללחוץ בטעות על טקסט ההודעה עצמה שעשוי להכיל את המילה.
    private fun findSendByDesc(desc: String): AccessibilityNodeInfo? {
        var found: AccessibilityNodeInfo? = null
        collect(rootInActiveWindow) { n ->
            if (found == null && (n.isClickable || n.className?.contains("Button") == true)) {
                val cd = n.contentDescription?.toString()?.trim()
                if (cd != null && cd.equals(desc, ignoreCase = true)) found = n
            }
        }
        return found
    }

    // ============================================================
    // סוכן רשתות חברתיות: פעולות-על שמזהות כפתורים לפי הטקסט/התיאור הגלוי (בכמה
    // שפות) במקום לפי מזהי-תצוגה פנימיים - כך זה עמיד יותר לשינויי גרסאות ועובד
    // על אינסטגרם/טיקטוק/פייסבוק/X וכו'. הכל על המסך האמיתי שפתוח כרגע, והמשתמש
    // רואה הכל. זה עדיין תלוי-אפליקציה: אם כפתור לא נמצא, הפעולה מחזירה false
    // ומאמי אומרת בכנות שצריך ללחוץ ידנית - בלי להעמיד פנים שזה הצליח.
    // ============================================================

    // מוצא צומת לחיץ שהטקסט/התיאור שלו תואם אחד מהמועמדים. קודם התאמה מדויקת
    // (כדי לא ללחוץ על דבר לא נכון), ואז התאמה חלקית. מתעלם ממועמדים "שליליים"
    // (כמו "הסר לייק") שעלולים להכיל את אותה מילה.
    private fun findActionNode(candidates: List<String>, avoid: List<String> = emptyList()): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        var exact: AccessibilityNodeInfo? = null
        var partial: AccessibilityNodeInfo? = null
        collect(root) { n ->
            val clickable = n.isClickable || n.parent?.isClickable == true
            if (!clickable) return@collect
            val label = ((n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")).trim()
            if (label.isBlank()) return@collect
            if (avoid.any { label.contains(it, ignoreCase = true) }) return@collect
            for (c in candidates) {
                if (label.equals(c, ignoreCase = true) && exact == null) { exact = n; return@collect }
                if (label.contains(c, ignoreCase = true) && partial == null) partial = n
            }
        }
        return exact ?: partial
    }

    private val likeLabels = listOf("Like", "לייק", "אהבתי", "אהבת", "הוסף לייק", "Like button")
    private val likeAvoid = listOf("Unlike", "הסר", "ביטול", "לא אהבתי", "Remove")
    private val commentOpenLabels = listOf("כתוב תגובה", "הוסף תגובה", "הגב", "תגובה", "תגובות", "Add a comment", "Add comment", "Comment", "Write a comment", "View comments")
    private val commentPostLabels = listOf("פרסם", "פרסום", "שלח", "שליחה", "Post", "Send", "Reply", "הגב")
    private val composeLabels = listOf("צור", "יצירה", "פרסם", "הוסף", "Create", "New post", "New reel", "Reel", "Story", "סטורי", "סרטון חדש", "פוסט חדש")

    // לייק לפוסט שפתוח כרגע. מיידי - מחזיר אם הצליח באמת.
    fun socialLikeNow(): Boolean {
        val node = findActionNode(likeLabels, likeAvoid) ?: return false
        return tapNode(node)
    }

    // פתיחת מסך היצירה/פרסום באפליקציה הפתוחה (כדי שהמשתמש ימשיך משם).
    fun socialOpenCompose(): Boolean {
        val node = findActionNode(composeLabels) ?: return false
        return tapNode(node)
    }

    // תגובה: פותח את שדה התגובה, מקליד, ומפרסם. חוסם (מריצים אותו מת'רד רקע)
    // עם המתנות קצרות כדי לתת למסך להגיב. מחזיר true רק אם הקלדת הטקסט הצליחה.
    fun socialCommentBlocking(text: String): Boolean {
        if (text.isBlank()) return false
        // 1. פותחים את אזור התגובה (אם כבר פתוח - לא נורא, ממשיכים)
        findActionNode(commentOpenLabels)?.let { tapNode(it) }
        sleepQuiet(1100)
        // 2. מקלידים לשדה הפעיל
        val typed = typeText(text)
        if (!typed) return false
        sleepQuiet(500)
        // 3. מפרסמים
        val post = findActionNode(commentPostLabels)
        if (post != null) tapNode(post)
        return true
    }

    private fun sleepQuiet(ms: Long) { try { Thread.sleep(ms) } catch (e: InterruptedException) {} }

    private val replyLabels = listOf("Reply", "הגב", "השב", "הגיבי", "תגובה", "השיבי")

    // קורא את התגובות הגלויות על המסך (מסך התגובות של סרטון/פוסט). מחזיר שורות
    // טקסט - מאמי תזהה מתוכן אילו הן תגובות של אנשים ותנסח מענה לכל אחת.
    fun readVisibleComments(): List<String> =
        readScreen().map { it.trim() }.filter { it.length in 2..300 }.distinct().take(40)

    // מגיב לתגובה ספציפית: מאתר את התגובה לפי טקסט, לוחץ על "הגב" שמתחתיה, מקליד
    // ומפרסם. אם לא נמצאה תגובה תואמת - נופל חזרה ל"הגב/תגובה" הראשון שנמצא.
    // חוסם (רץ מת'רד רקע). מחזיר true רק אם הקלדת המענה הצליחה.
    fun replyToCommentBlocking(matchText: String, reply: String): Boolean {
        if (reply.isBlank()) return false
        var tapped = false
        if (matchText.isNotBlank()) {
            val comment = findByText(matchText)
            if (comment != null) {
                val r = Rect()
                comment.getBoundsInScreen(r)
                val replyNode = findClickableLabelBelow(replyLabels, r.top)
                if (replyNode != null) tapped = tapNode(replyNode)
            }
        }
        if (!tapped) {
            val node = findActionNode(replyLabels + commentOpenLabels)
            if (node != null) tapped = tapNode(node)
        }
        sleepQuiet(1100)
        val typed = typeText(reply)
        if (!typed) return false
        sleepQuiet(500)
        findActionNode(commentPostLabels)?.let { tapNode(it) }
        return true
    }

    private fun findClickableLabelBelow(labels: List<String>, minTop: Int): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        var best: AccessibilityNodeInfo? = null
        var bestTop = Int.MAX_VALUE
        collect(root) { n ->
            val clickable = n.isClickable || n.parent?.isClickable == true
            if (!clickable) return@collect
            val label = ((n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")).trim()
            if (label.isBlank()) return@collect
            if (labels.any { label.equals(it, ignoreCase = true) || label.contains(it, ignoreCase = true) }) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.top >= minTop - 10 && r.top < bestTop) { bestTop = r.top; best = n }
            }
        }
        return best
    }

    fun doBack() = performGlobalAction(GLOBAL_ACTION_BACK)
    fun doHome() = performGlobalAction(GLOBAL_ACTION_HOME)
    fun doRecents() = performGlobalAction(GLOBAL_ACTION_RECENTS)

    // פתיחת לוח ההגדרות המהירות (Quick Settings) - אנדרואיד 12+. כך מאמי יכולה
    // "לגעת" במתגים (Wi-Fi/Bluetooth/טיסה/נתונים/מיקום/NFC/פנס) לבד, בלי Shizuku.
    fun openQuickSettings(): Boolean = try {
        if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS) else false
    } catch (e: Throwable) { false }

    // פתיחת תפריט הכיבוי/הפעלה-מחדש (כדי ללחוץ "הפעל מחדש"/"כיבוי" לבד).
    fun openPowerDialog(): Boolean = try {
        performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
    } catch (e: Throwable) { false }

    // מצב ה"מופעל" של מתג לפי isChecked או לפי התיאור, או null אם לא ידוע.
    private fun tileState(n: AccessibilityNodeInfo): Boolean? {
        if (n.isCheckable) return n.isChecked
        val d = (n.contentDescription?.toString() ?: "").lowercase()
        return when {
            d.contains("כבוי") || d.contains("מושבת") || d.contains("off") || d.contains("disabled") || d.contains("not ") -> false
            d.contains("מופעל") || d.contains("פועל") || d.contains("דולק") || d.contains("on,") || d.contains("enabled") -> true
            else -> null
        }
    }

    // מוצא מתג בלוח המהיר לפי אחת מהתוויות.
    private fun findTile(labels: List<String>): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        var found: AccessibilityNodeInfo? = null
        collect(root) { n ->
            if (found == null) {
                val t = ((n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")).lowercase()
                if (t.isNotBlank() && labels.any { t.contains(it.lowercase()) }) found = n
            }
        }
        return found
    }

    // מדליק/מכבה מתג מתוך הלוח המהיר, לבד. מחזיר: 2=שיניתי, 1=כבר במצב הרצוי,
    // 0=לא מצאתי את המתג, -1=אין לוח/שירות. חוסם (צריך לרוץ מחוץ ל-thread הראשי).
    fun autoToggleQuick(labels: List<String>, desiredOn: Boolean): Int {
        if (!openQuickSettings()) return -1
        sleepQuiet(850)
        var tile = findTile(labels)
        if (tile == null) { scrollForward(); sleepQuiet(500); tile = findTile(labels) }
        if (tile == null) { doBack(); return 0 }
        val state = tileState(tile)
        if (state != null && state == desiredOn) { doBack(); return 1 }
        val ok = tapNode(tile)
        sleepQuiet(350)
        doBack()
        return if (ok) 2 else 0
    }

    // לוחץ לבד על טקסט מתוך רשימת מועמדים (לכל שפה). חוסם.
    fun autoTapAny(labels: List<String>): Boolean {
        for (l in labels) { if (findByText(l) != null) return tapText(l) }
        return false
    }

    // הפעלה-מחדש/כיבוי לבד דרך תפריט הכיבוי (בלי Shizuku). חוסם.
    fun powerAction(restart: Boolean): Boolean {
        if (!openPowerDialog()) return false
        sleepQuiet(950)
        val labels = if (restart)
            listOf("הפעלה מחדש", "הפעל מחדש", "אתחול", "Restart", "Reboot")
        else
            listOf("כיבוי", "כבה", "Power off", "Shut down", "Shutdown")
        return autoTapAny(labels)
    }

    // עצירת אפליקציה לבד ממסך "פרטי אפליקציה" (צריך שהמסך כבר נפתח). חוסם.
    fun tapForceStop(): Boolean {
        sleepQuiet(950)
        val ok = autoTapAny(listOf("כפה עצירה", "עצור בכפייה", "אלץ עצירה", "אילוץ עצירה", "Force stop", "Force Stop"))
        if (ok) { sleepQuiet(800); autoTapAny(listOf("אישור", "OK", "כן", "Force stop")) }
        return ok
    }

    private fun findByText(text: String): AccessibilityNodeInfo? {
        val root = rootInActiveWindow ?: return null
        root.findAccessibilityNodeInfosByText(text)?.firstOrNull()?.let { return it }
        var found: AccessibilityNodeInfo? = null
        collect(root) { n ->
            if (found == null) {
                val t = (n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")
                if (t.contains(text, ignoreCase = true)) found = n
            }
        }
        return found
    }

    private fun findFocusedEditable(): AccessibilityNodeInfo? {
        val f = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        return if (f != null && f.isEditable) f else null
    }

    private fun findFirstEditable(): AccessibilityNodeInfo? {
        var r: AccessibilityNodeInfo? = null
        collect(rootInActiveWindow) { n -> if (r == null && n.isEditable) r = n }
        return r
    }

    private fun findScrollable(): AccessibilityNodeInfo? {
        var r: AccessibilityNodeInfo? = null
        collect(rootInActiveWindow) { n -> if (r == null && n.isScrollable) r = n }
        return r
    }

    private fun collect(node: AccessibilityNodeInfo?, visit: (AccessibilityNodeInfo) -> Unit) {
        node ?: return
        visit(node)
        for (i in 0 until node.childCount) collect(node.getChild(i), visit)
    }
}
