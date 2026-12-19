package com.mami.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager

// ============================================================
// שכבת ציור מעל כל המסך - כדי ש-Lion תוכל "להראות" למשתמש איפה ללחוץ:
// לצייר עיגול סביב כפתור, או חץ שמצביע עליו. משתמשת בהרשאת "הצגה מעל
// אפליקציות אחרות" (SYSTEM_ALERT_WINDOW) שכבר קיימת ב-Lion.
//
// השכבה היא NOT_TOUCHABLE - כלומר היא רק מציירת, ולא חוסמת את המגע של
// המשתמש במסך שמתחתיה. הציור נעלם לבד אחרי כמה שניות.
// ============================================================
object ScreenOverlay {

    private val handler = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var view: OverlayView? = null
    private val clearRunnable = Runnable { clear() }

    data class Shape(
        val kind: String,            // "circle" | "arrow" | "label"
        val cx: Float = 0f, val cy: Float = 0f, val r: Float = 0f,
        val fromX: Float = 0f, val fromY: Float = 0f, val toX: Float = 0f, val toY: Float = 0f,
        val text: String = ""
    )

    fun circleAround(context: Context, rect: Rect, label: String = "", durationMs: Long = 2800L) {
        val cx = rect.exactCenterX()
        val cy = rect.exactCenterY()
        val r = (maxOf(rect.width(), rect.height()) / 2f) + 28f
        val shapes = mutableListOf(Shape("circle", cx = cx, cy = cy, r = r))
        // חץ שמצביע על היעד מלמעלה, כדי שיהיה ברור
        shapes.add(Shape("arrow", fromX = cx, fromY = cy - r - 150f, toX = cx, toY = cy - r - 8f))
        if (label.isNotBlank()) shapes.add(Shape("label", cx = cx, cy = cy - r - 170f, text = label))
        show(context, shapes, durationMs)
    }

    fun pointAt(context: Context, x: Float, y: Float, label: String = "", durationMs: Long = 2800L) {
        val shapes = mutableListOf(
            Shape("circle", cx = x, cy = y, r = 70f),
            Shape("arrow", fromX = x, fromY = y - 200f, toX = x, toY = y - 12f)
        )
        if (label.isNotBlank()) shapes.add(Shape("label", cx = x, cy = y - 220f, text = label))
        show(context, shapes, durationMs)
    }

    fun show(context: Context, shapes: List<Shape>, durationMs: Long) {
        handler.post {
            try {
                ensureView(context)
                view?.setShapes(shapes)
                handler.removeCallbacks(clearRunnable)
                handler.postDelayed(clearRunnable, durationMs)
            } catch (e: Exception) {
            }
        }
    }

    fun clear() {
        handler.post {
            try {
                val v = view
                if (v != null) wm?.removeView(v)
            } catch (e: Exception) {
            }
            view = null
        }
    }

    private fun ensureView(context: Context) {
        if (view != null) return
        val appCtx = context.applicationContext
        wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val type = if (Build.VERSION.SDK_INT >= 26)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        val v = OverlayView(appCtx)
        wm?.addView(v, params)
        view = v
    }

    private class OverlayView(context: Context) : View(context) {
        private var shapes: List<Shape> = emptyList()
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 10f
            color = Color.parseColor("#FF5B6680")
        }
        private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 22f
            color = Color.parseColor("#555B6680")
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#FF5B6680")
        }
        private val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#E6202020")
        }
        private val labelText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 42f
            textAlign = Paint.Align.CENTER
        }

        fun setShapes(s: List<Shape>) {
            shapes = s
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            for (s in shapes) {
                when (s.kind) {
                    "circle" -> {
                        canvas.drawCircle(s.cx, s.cy, s.r + 6f, glow)
                        canvas.drawCircle(s.cx, s.cy, s.r, stroke)
                    }
                    "arrow" -> {
                        canvas.drawLine(s.fromX, s.fromY, s.toX, s.toY, stroke)
                        // ראש חץ
                        val ang = Math.atan2((s.toY - s.fromY).toDouble(), (s.toX - s.fromX).toDouble())
                        val len = 34f
                        for (d in listOf(-0.5, 0.5)) {
                            val a = ang + Math.PI + d
                            canvas.drawLine(
                                s.toX, s.toY,
                                s.toX + (len * Math.cos(a)).toFloat(),
                                s.toY + (len * Math.sin(a)).toFloat(),
                                stroke
                            )
                        }
                    }
                    "label" -> {
                        val tw = labelText.measureText(s.text)
                        val pad = 24f
                        canvas.drawRoundRect(
                            s.cx - tw / 2 - pad, s.cy - 34f, s.cx + tw / 2 + pad, s.cy + 22f,
                            16f, 16f, labelBg
                        )
                        canvas.drawText(s.text, s.cx, s.cy + 8f, labelText)
                    }
                }
            }
        }
    }
}
