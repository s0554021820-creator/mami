package com.mami.app

import org.mozilla.javascript.Context as RhinoContext
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.Scriptable

// ============================================================
// כלי קוד - הרצת JavaScript אמיתית בתוך מאמי (כמו כלי האנליזה של קלוד).
// מאפשר חישובים מורכבים, עיבוד נתונים, טקסט, JSON, תאריכים וכו'. מריץ את
// הקוד במנוע Rhino בסביבה מבודדת (בלי גישה למחלקות Java / רשת / קבצים).
// optimizationLevel=-1 חובה באנדרואיד כי Rhino לא יכול לייצר bytecode על ART.
// עצירת ריצה ארוכה מדי נעשית דרך ContextFactory שסופר הוראות ובודק דד-ליין.
//
// הפלט: כל מה שהקוד הדפיס עם console.log, ואם הקוד מחזיר ערך (return) - גם הוא.
// ============================================================
object CodeRunner {

    private class TimedFactory(val deadline: Long) : ContextFactory() {
        override fun makeContext(): RhinoContext {
            val cx = super.makeContext()
            cx.optimizationLevel = -1
            cx.instructionObserverThreshold = 10000
            return cx
        }
        override fun observeInstructionCount(cx: RhinoContext?, instructionCount: Int) {
            if (System.currentTimeMillis() > deadline) throw RuntimeException("mami-code-timeout")
        }
    }

    fun run(code: String, timeoutMs: Long = 5000): String {
        if (code.isBlank()) return "לא קיבלתי קוד להרצה"
        val factory = TimedFactory(System.currentTimeMillis() + timeoutMs)
        val rhino = factory.enterContext()
        return try {
            rhino.languageVersion = RhinoContext.VERSION_ES6
            rhino.setClassShutter { _ -> false } // חוסם גישה למחלקות Java (אבטחה)
            val scope: Scriptable = rhino.initStandardObjects()

            // console.log שנאסף ל-__logs, ועטיפת הקוד בפונקציה כדי לאפשר return.
            val wrapped =
                "var __logs=[];" +
                "var console={log:function(){var a=[];for(var i=0;i<arguments.length;i++){var x=arguments[i];" +
                "a.push((typeof x==='object'&&x!==null)?JSON.stringify(x):String(x));}__logs.push(a.join(' '));}," +
                "error:function(){this.log.apply(this,arguments);},warn:function(){this.log.apply(this,arguments);}};" +
                "var __r=(function(){\n" + code + "\n})();" +
                "(__logs.join('\\n')+((__r!==undefined&&__r!==null)?((__logs.length?'\\n':'')+'= '+" +
                "((typeof __r==='object')?JSON.stringify(__r):String(__r))):''));"

            val result = rhino.evaluateString(scope, wrapped, "mami-code", 1, null)
            val out = RhinoContext.toString(result)
            if (out.isBlank()) "(הקוד רץ בהצלחה, בלי פלט. השתמשי ב-console.log כדי להציג תוצאות.)"
            else out.take(4000)
        } catch (e: Throwable) {
            val msg = e.message ?: e.toString()
            if (msg.contains("mami-code-timeout")) "הקוד רץ יותר מדי זמן ונעצר (אולי לולאה אינסופית)."
            else "שגיאה בהרצת הקוד: " + msg.take(300)
        } finally {
            try { RhinoContext.exit() } catch (e: Exception) {}
        }
    }
}
