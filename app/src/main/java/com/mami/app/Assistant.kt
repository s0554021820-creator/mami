package com.mami.app

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

class MamiInteractionService : VoiceInteractionService()

class MamiSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = MamiSession(this)
}

class MamiSession(private val ctx: android.content.Context) : VoiceInteractionSession(ctx) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        // פותחים את חלונית העוזר הקטנה (כמו Gemini Live) מעל האפליקציה הנוכחית,
        // במקום לפתוח את כל מסך מאמי.
        val i = Intent(ctx, AssistActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        try {
            startAssistantActivity(i)
        } catch (e: Exception) {
            try {
                ctx.startActivity(i)
            } catch (e2: Exception) {
            }
        }
        hide()
    }
}
