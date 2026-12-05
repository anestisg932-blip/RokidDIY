package com.rokiddiy.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.cos
import kotlin.math.tan

/** A lightweight perspective preview for three world-anchored panels. */
class SpatialStageView(context: Context) : View(context) {
    private var pose = HeadPose()
    private val density = resources.displayMetrics.density
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(232, 241, 247)
        textAlign = Paint.Align.CENTER
        textSize = dp(11f)
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    private val mutedTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(145, 164, 179)
        textAlign = Paint.Align.CENTER
        textSize = dp(8f)
    }

    fun setPose(value: HeadPose) {
        pose = value
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f) return

        canvas.drawColor(Color.rgb(4, 9, 15))
        drawBackdrop(canvas, viewWidth, viewHeight)

        val horizontalFov = Math.toRadians(50.0).toFloat()
        val verticalFov = 2f * kotlin.math.atan(tan(horizontalFov / 2f) * viewHeight / viewWidth)
        val focalX = viewWidth / (2f * tan(horizontalFov / 2f))
        val focalY = viewHeight / (2f * tan(verticalFov / 2f))
        val centerX = viewWidth / 2f
        val centerY = viewHeight / 2f

        canvas.save()
        canvas.rotate(-pose.rollDegrees.coerceIn(-65f, 65f), centerX, centerY)
        listOf(
            Panel("DESKTOP", -16f, Color.rgb(76, 180, 160)),
            Panel("BROWSER", 0f, Color.rgb(90, 150, 236)),
            Panel("MEDIA", 16f, Color.rgb(172, 126, 238))
        ).forEach { panel ->
            val relativeYaw = Math.toRadians((panel.yawDegrees - pose.yawDegrees).coerceIn(-82f, 82f).toDouble()).toFloat()
            val relativePitch = Math.toRadians((-pose.pitchDegrees).coerceIn(-72f, 72f).toDouble()).toFloat()
            val panelX = centerX + tan(relativeYaw) * focalX
            val panelY = centerY - tan(relativePitch) * focalY
            val perspectiveScale = (cos(relativeYaw) * cos(relativePitch)).coerceIn(0.28f, 1f)
            drawPanel(canvas, panel, panelX, panelY, viewWidth * 0.265f * perspectiveScale, viewHeight * 0.57f * perspectiveScale)
        }
        canvas.restore()

        val hud = "YAW ${signed(pose.yawDegrees)}°   PITCH ${signed(pose.pitchDegrees)}°   ROLL ${signed(pose.rollDegrees)}°"
        mutedTextPaint.textSize = dp(8f).coerceAtMost(viewWidth / 34f)
        canvas.drawText(hud, centerX, viewHeight - dp(9f), mutedTextPaint)
    }

    private fun drawBackdrop(canvas: Canvas, viewWidth: Float, viewHeight: Float) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(27, 43, 58)
            strokeWidth = dp(0.7f)
        }
        val horizon = viewHeight * 0.52f
        canvas.drawLine(0f, horizon, viewWidth, horizon, linePaint)
        for (index in 1..4) {
            val y = horizon + (viewHeight - horizon) * index / 5f
            canvas.drawLine(0f, y, viewWidth, y, linePaint)
        }
        for (index in -3..3) {
            val x = viewWidth / 2f + viewWidth * index / 7f
            canvas.drawLine(viewWidth / 2f, horizon, x, viewHeight, linePaint)
        }
    }

    private fun drawPanel(canvas: Canvas, panel: Panel, centerX: Float, centerY: Float, panelWidth: Float, panelHeight: Float) {
        if (panelWidth < dp(24f) || panelHeight < dp(22f)) return
        val bounds = RectF(
            centerX - panelWidth / 2f,
            centerY - panelHeight / 2f,
            centerX + panelWidth / 2f,
            centerY + panelHeight / 2f
        )
        fillPaint.color = Color.rgb(13, 23, 34)
        canvas.drawRoundRect(bounds, dp(8f), dp(8f), fillPaint)
        borderPaint.color = panel.accent
        canvas.drawRoundRect(bounds, dp(8f), dp(8f), borderPaint)

        val headerHeight = panelHeight * 0.17f
        accentPaint.color = panel.accent
        canvas.drawRoundRect(
            RectF(bounds.left + dp(1f), bounds.top + dp(1f), bounds.right - dp(1f), bounds.top + headerHeight),
            dp(7f), dp(7f), accentPaint
        )
        textPaint.textSize = (panelWidth * 0.105f).coerceAtLeast(dp(7f))
        canvas.drawText(panel.title, centerX, bounds.top + headerHeight * 0.67f, textPaint)

        val innerLeft = bounds.left + panelWidth * 0.12f
        val innerRight = bounds.right - panelWidth * 0.12f
        val contentTop = bounds.top + headerHeight + panelHeight * 0.12f
        val rowHeight = panelHeight * 0.10f
        fillPaint.color = Color.rgb(35, 51, 67)
        for (row in 0..2) {
            val top = contentTop + row * rowHeight
            val right = if (row == 1) innerLeft + (innerRight - innerLeft) * 0.62f else innerRight
            canvas.drawRoundRect(RectF(innerLeft, top, right, top + dp(3f)), dp(2f), dp(2f), fillPaint)
        }
        accentPaint.color = Color.argb(110, Color.red(panel.accent), Color.green(panel.accent), Color.blue(panel.accent))
        canvas.drawRoundRect(
            RectF(innerLeft, bounds.bottom - panelHeight * 0.22f, innerRight, bounds.bottom - panelHeight * 0.12f),
            dp(3f), dp(3f), accentPaint
        )
    }

    private fun signed(value: Float): String = String.format(java.util.Locale.US, "%+.0f", value)

    private fun dp(value: Float): Float = value * density

    private data class Panel(val title: String, val yawDegrees: Float, val accent: Int)
}
