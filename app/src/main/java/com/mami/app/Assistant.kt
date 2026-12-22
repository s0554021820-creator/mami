package com.mami.app

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

class MamiInteractionService : VoiceInteractionService()

class MamiSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = MamiSession(this)
}

// הסשן לא מציג חלון משלו: הוא קולט מהמערכת את תוכן המסך, ואז פותח את AssistActivity.
// חשוב: hide() מבטל את מסירת תוכן המסך, ולכן קוראים לו רק אחרי שהכול הגיע.
class MamiSession(private val ctx: android.content.Context) : VoiceInteractionSession(ctx) {
    private val main = Handler(Looper.getMainLooper())
    private var waitText = false
    private var waitImage = false
    private var launched = false
    private val launchRunnable = Runnable { launchSheet() }
    private val hideRunnable = Runnable { try { hide() } catch (e: Exception) {} }

    override fun onPrepareShow(args: Bundle?, showFlags: Int) {
        super.onPrepareShow(args, showFlags)
        setUiEnabled(false)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        main.removeCallbacks(launchRunnable)
        main.removeCallbacks(hideRunnable)
        launched = false
        if (AssistActivity.visible) {
            // החלונית כבר פתוחה: מה שעל המסך עכשיו זו מאמי עצמה. שומרים את מה שנקלט קודם.
            waitText = false; waitImage = false
        } else {
            ScreenGrab.clear()
            waitText = showFlags and SHOW_WITH_ASSIST != 0
            waitImage = showFlags and SHOW_WITH_SCREENSHOT != 0
        }
        // הצילום צריך להסתיים לפני שהחלונית מכסה את המסך, אבל לא מחכים יותר מרגע קצר.
        if (waitImage) main.postDelayed(launchRunnable, 450) else launchSheet()
        main.postDelayed(hideRunnable, 4000)
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onHandleAssist(data: Bundle?, structure: AssistStructure?, content: AssistContent?) {
        if (!waitText) return
        Thread {
            val t = try { if (structure != null) ScreenGrab.readStructure(structure) else "" } catch (e: Throwable) { "" }
            main.post { if (t.isNotBlank()) ScreenGrab.setText(t); waitText = false; finishIfReady() }
        }.start()
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        if (!waitImage) return
        main.removeCallbacks(launchRunnable)
        launchSheet()
        Thread {
            if (screenshot != null) ScreenGrab.setImage(screenshot)
            main.post { waitImage = false; finishIfReady() }
        }.start()
    }

    // "חזור" בזמן שחלון העוזרת של המערכת עדיין פתוח: סוגרים הכול.
    override fun onBackPressed() {
        try { hide() } catch (e: Exception) {}
        AssistActivity.closeRequested = true
    }

    private fun finishIfReady() {
        if (launched && !waitText && !waitImage) { main.removeCallbacks(hideRunnable); hideRunnable.run() }
    }

    private fun launchSheet() {
        if (launched) return
        launched = true
        val i = Intent(ctx, AssistActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        try {
            startAssistantActivity(i)
        } catch (e: Exception) {
            try { ctx.startActivity(i) } catch (e2: Exception) {}
        }
        main.post { finishIfReady() }
    }
}
