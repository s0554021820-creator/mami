package com.mami.app

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

// ============================================================
// שירות זיהוי דיבור מינימלי - נדרש *טכנית* כדי ש-Lion בכלל תופיע ברשימת
// "עוזר דיגיטלי כברירת מחדל" של אנדרואיד.
//
// אנדרואיד מחייב שכל VoiceInteractionService (העוזר) יצביע על RecognitionService
// תקין *באותה אפליקציה*. בלי זה המערכת פשוט מתעלמת מהעוזר - והאפליקציה לא
// מופיעה כלל ברשימה (בדיוק מה שקרה: Lion לא הופיעה לבחירה).
//
// Lion משתמשת במנגנון ההאזנה שלה עצמה, אז כאן אין צורך בזיהוי אמיתי - מספיק
// מימוש בטוח שלא תוקע כלום. אם מישהו יבחר דווקא ב-Lion כמנוע הכתבה, היא פשוט
// תדווח שגיאה מסודרת במקום להיתקע.
// ============================================================
class MamiRecognitionService : RecognitionService() {

    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        try {
            listener?.error(SpeechRecognizer.ERROR_CLIENT)
        } catch (e: Exception) {
        }
    }

    override fun onStopListening(listener: Callback?) {}

    override fun onCancel(listener: Callback?) {}
}
