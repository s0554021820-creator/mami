package com.mami.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

// ============================================================
// שירות נגישות (Accessibility) - בלי רוט ובלי Shizuku, בדיוק כמו שביקשת.
// מאפשר ל-Lion לקרוא מה כתוב על המסך, ללחוץ על טקסט/כפתור, להקליד לשדה פעיל,
// לגלול ולבצע פעולות גלובליות (חזרה/בית/אחרונים) - בכל אפליקציה שפתוחה כרגע,
// בדיוק כמו אפליקציות אוטומציה מוכרות (למשל Tasker).
//
// חששות שחשוב שתדעי:
// 1. זו הרשאה רחבה - היא מאפשרת ל-Lion "לראות" ו"ללחוץ" בתוך כל אפליקציה, לא רק
//    ב-Lion עצמה. בגלל זה כל פעולה כזו (screen_tap/screen_type/screen_scroll)
//    עוברת דרך אותו מנגנון אישור שכבר קיים ב-Lion (לא אוטומטי כברירת מחדל).
// 2. בניגוד לפרויקט שהראית לי - אין כאן שום "מסך וירטואלי נסתר" או רוט. הפעולות
//    קורות על המסך האמיתי שפתוח כרגע ותוכלי לראות אותן (או לראות את התוצאה שלהן).
// 3. דורש אישור ידני חד-פעמי שלך ב-Settings → Accessibility.
// 4. קריאת מסך (screen_read) לא תמיד מדויקת ב-100% - תלוי איך כל אפליקציה בנויה.
// ============================================================

class MamiAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: MamiAccessibilityService? = null

        // הלחיצה האחרונה שהמשתמש עשה (מה ש-Lion "ראתה"): טקסט/תיאור, זמן, ומיקום.
        @Volatile var lastTapText: String = ""
        @Volatile var lastTapTime: Long = 0L
        @Volatile var lastTapX: Int = -1
        @Volatile var lastTapY: Int = -1
        @Volatile var lastTapLong: Boolean = false

        // "מה Lion רואה על המסך": טקסט המסך של האפליקציה האחרונה שהמשתמש היה בה
        // (לפני שחלונית Lion נפתחה מעליה), כדי ש-Lion תוכל לעזור לגבי מה שמוצג.
        @Volatile var lastAppPackage: String = ""
        @Volatile var lastScreenText: String = ""
        @Volatile var lastScreenTime: Long = 0L
    }

    override fun onServiceConnected() { instance = this }
    override fun onDestroy() { instance = null; super.onDestroy() }

    // מאזין לאירועי לחיצה - כך Lion יודעת *על מה* המשתמש לחץ (זה מה שאפשר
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
        // מטמון תוכן המסך כשעוברים לאפליקציה אחרת (לא Lion עצמה ולא המסך הבית/מערכת).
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

    // מצייר עיגול + חץ על הכפתור/טקסט המבוקש, כדי להראות למשתמש איפה ללחוץ.
    fun highlightText(text: String, label: String = text): Boolean {
        val node = findByText(text) ?: return false
        val r = Rect()
        node.getBoundsInScreen(r)
        ScreenOverlay.circleAround(this, r, label)
        return true
    }

    // קוראת את המסך *כולו* - מכל החלונות הפתוחים, לא רק החלון הפעיל.
    // חשוב: כשחלונית Lion פתוחה מעל אפליקציה אחרת, rootInActiveWindow מחזיר את
    // החלון של Lion בלבד. לכן אנחנו עוברים על כל החלונות (windows) ומדלגים על
    // החלון/שכבת-העל של Lion עצמה, כדי ש-Lion "תראה" את מה שמאחוריה על המסך.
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
                    if (pkg == packageName) continue       // מדלגים על החלון של Lion עצמה
                    if (pkg == "com.android.systemui") continue
                    collect(root, visit)
                    readAny = true
                }
            }
        } catch (e: Exception) {}
        if (!readAny) {
            // גיבוי: החלון הפעיל - אבל רק אם אינו Lion עצמה. אם זו Lion (חלונית
            // העוזר פתוחה ואין חלון אחר ברשימה), מחזירים ריק, כדי ש-snapshotScreenText
            // ייפול חזרה לתוכן המסך שנקלט *לפני* ש-Lion נפתחה (lastScreenText).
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
    // ו-Lion אומרת בכנות שצריך ללחוץ ידנית - בלי להעמיד פנים שזה הצליח.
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
    // טקסט - Lion תזהה מתוכן אילו הן תגובות של אנשים ותנסח מענה לכל אחת.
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
