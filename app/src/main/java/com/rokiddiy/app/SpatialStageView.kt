package com.rokiddiy.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Projects three app panels into a 3DoF view; SBS preview draws a separate image for each eye. */
class SpatialStageView(context: Context) : View(context) {
    private var pose = HeadPose()
    private var stereoPreview = false
    private var laserPointerEnabled = false
    private var laserPointerPose = HeadPose()
    private var ipdMillimeters = DEFAULT_IPD_MILLIMETERS
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val hudPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(167, 193, 208)
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(24, 39, 52)
        strokeWidth = resources.displayMetrics.density * 0.7f
    }
    private val projectionMatrix = Matrix()
    private val panelSourcePoints = floatArrayOf(
        0f, 0f,
        TEXTURE_WIDTH.toFloat(), 0f,
        TEXTURE_WIDTH.toFloat(), TEXTURE_HEIGHT.toFloat(),
        0f, TEXTURE_HEIGHT.toFloat()
    )
    private val panelSurfaces = listOf(
        makePanel("DESKTOP", "RokidDIY · Arbeitsbereich", "Schreibtisch", "Fenster und Schnellzugriff", "Eigene Apps kommen schrittweise dazu.", Color.rgb(63, 180, 157), -0.90f, -3.05f, 10f, 0.80f, 0.52f),
        makePanel("BROWSER", "Web · Startseite", "Suchen oder Adresse eingeben", "Nachrichten   Arbeit   Videos", "Der Browser-Bereich ist noch eine Vorschau.", Color.rgb(76, 144, 230), 0f, -3.0f, 0f, 1.0f, 0.65f),
        makePanel("MEDIEN", "Mediathek · Vorschau", "Lokale Dateien", "Filme   Bilder   3D-SBS", "Der Medienplayer folgt als nächste Ausbaustufe.", Color.rgb(161, 119, 226), 0.90f, -3.05f, -10f, 0.80f, 0.52f)
    )
    private val placeholderPanelBitmaps = panelSurfaces.map { it.bitmap }
    private val basePanelSizes = panelSurfaces.map { it.widthMeters to it.heightMeters }
    private val basePanelPositions = panelSurfaces.map { it.centerX to it.centerZ }
    private val panelScales = FloatArray(panelSurfaces.size) { 1f }
    private val panelVisible = BooleanArray(panelSurfaces.size) { true }
    private var fullscreenPanelIndex = -1
    private var selectedPanel = -1
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    var onPanelTransformChanged: ((Int, Float, Float, Float, Float) -> Unit)? = null
    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            if (selectedPanel !in panelSurfaces.indices) return false
            setPanelScale(selectedPanel, panelScales[selectedPanel] * detector.scaleFactor)
            notifyPanelTransform(selectedPanel)
            return true
        }
    })

    fun setPose(value: HeadPose) {
        pose = value
        postInvalidateOnAnimation()
    }

    fun setLaserPointer(enabled: Boolean, pointerPose: HeadPose = laserPointerPose) {
        laserPointerEnabled = enabled
        laserPointerPose = pointerPose
        postInvalidateOnAnimation()
    }

    fun setStereoPreview(enabled: Boolean) {
        if (stereoPreview == enabled) return
        stereoPreview = enabled
        postInvalidateOnAnimation()
    }

    /** Adjusts the virtual stereo camera separation; optical calibration still requires the glasses. */
    fun setIpdMillimeters(value: Int) {
        val adjusted = value.coerceIn(MIN_IPD_MILLIMETERS, MAX_IPD_MILLIMETERS)
        if (ipdMillimeters == adjusted) return
        ipdMillimeters = adjusted
        postInvalidateOnAnimation()
    }

    fun setPanelSize(panelIndex: Int, sizeIndex: Int) {
        if (panelIndex !in panelSurfaces.indices) return
        val (baseWidth, baseHeight) = basePanelSizes[panelIndex]
        val scale = PANEL_SIZE_SCALES[sizeIndex.coerceIn(PANEL_SIZE_SCALES.indices)]
        panelScales[panelIndex] = scale
        panelSurfaces[panelIndex].apply {
            widthMeters = baseWidth * scale
            heightMeters = baseHeight * scale
        }
        postInvalidateOnAnimation()
    }

    fun setPanelScale(panelIndex: Int, value: Float) {
        if (panelIndex !in panelSurfaces.indices) return
        val scale = value.coerceIn(0.45f, 2.0f)
        panelScales[panelIndex] = scale
        val (baseWidth, baseHeight) = basePanelSizes[panelIndex]
        panelSurfaces[panelIndex].apply {
            widthMeters = baseWidth * scale
            heightMeters = baseHeight * scale
        }
        postInvalidateOnAnimation()
    }

    fun setPanelTransform(panelIndex: Int, horizontalMeters: Float, verticalMeters: Float, depthMeters: Float, scale: Float) {
        if (panelIndex !in panelSurfaces.indices) return
        setPanelOffset(panelIndex, horizontalMeters, depthMeters)
        panelSurfaces[panelIndex].centerY = verticalMeters.coerceIn(-1.5f, 1.5f)
        setPanelScale(panelIndex, scale)
    }

    fun setPanelVisible(panelIndex: Int, visible: Boolean) {
        if (panelIndex !in panelSurfaces.indices) return
        panelVisible[panelIndex] = visible
        if (!visible && fullscreenPanelIndex == panelIndex) fullscreenPanelIndex = -1
        postInvalidateOnAnimation()
    }

    fun setFullscreenPanel(panelIndex: Int) {
        fullscreenPanelIndex = panelIndex.takeIf { it in panelSurfaces.indices && panelVisible[it] } ?: -1
        postInvalidateOnAnimation()
    }

    /** Moves an individual virtual window while preserving its factory layout. */
    fun setPanelOffset(panelIndex: Int, horizontalMeters: Float, depthMeters: Float) {
        if (panelIndex !in panelSurfaces.indices) return
        val (baseX, baseZ) = basePanelPositions[panelIndex]
        panelSurfaces[panelIndex].apply {
            centerX = baseX + horizontalMeters.coerceIn(-1f, 1f)
            centerZ = baseZ + depthMeters.coerceIn(-1f, 1f)
        }
        postInvalidateOnAnimation()
    }

    fun setPanelBitmap(panelIndex: Int, bitmap: Bitmap) {
        if (panelIndex !in panelSurfaces.indices) return
        panelSurfaces[panelIndex].apply {
            this.bitmap = bitmap
            leftEyeBitmap = null
            rightEyeBitmap = null
        }
        postInvalidateOnAnimation()
    }

    fun resetPanel(panelIndex: Int) {
        if (panelIndex !in panelSurfaces.indices) return
        panelSurfaces[panelIndex].apply {
            bitmap = placeholderPanelBitmaps[panelIndex]
            leftEyeBitmap = null
            rightEyeBitmap = null
        }
        postInvalidateOnAnimation()
    }

    fun setStereoPanelBitmaps(panelIndex: Int, leftEye: Bitmap, rightEye: Bitmap) {
        if (panelIndex !in panelSurfaces.indices) return
        panelSurfaces[panelIndex].apply {
            leftEyeBitmap = leftEye
            rightEyeBitmap = rightEye
        }
        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        canvas.drawColor(Color.rgb(4, 9, 15))

        if (stereoPreview && width >= 2) {
            val leftWidth = width / 2f
            val eyeSeparationMeters = ipdMillimeters / 1000f
            drawEye(canvas, 0f, 0f, leftWidth, height.toFloat(), -eyeSeparationMeters / 2f, "LINKS")
            drawEye(canvas, leftWidth, 0f, width - leftWidth, height.toFloat(), eyeSeparationMeters / 2f, "RECHTS")
        } else {
            drawEye(canvas, 0f, 0f, width.toFloat(), height.toFloat(), 0f, "MONO")
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                selectedPanel = hitTestPanel(event.x, event.y)
                lastTouchX = event.x
                lastTouchY = event.y
            if (selectedPanel >= 0) parent?.requestDisallowInterceptTouchEvent(true)
                return selectedPanel >= 0
            }
            MotionEvent.ACTION_MOVE -> {
                if (selectedPanel !in panelSurfaces.indices) return false
                if (!scaleDetector.isInProgress) {
                    val panel = panelSurfaces[selectedPanel]
                    val depth = (-worldToCamera(panel.centerX.toDouble(), panel.centerY.toDouble(), panel.centerZ.toDouble())[2]).toFloat()
                    if (depth > NEAR_CLIP_METERS) {
                        val focalX = width / (2f * tan(Math.toRadians(HORIZONTAL_FOV_DEGREES / 2.0).toFloat()))
                        val dx = event.x - lastTouchX
                        val dy = event.y - lastTouchY
                        panel.centerX = (panel.centerX + dx * depth / focalX).coerceIn(-3f, 3f)
                        panel.centerY = (panel.centerY - dy * depth / focalY()).coerceIn(-1.5f, 1.5f)
                        postInvalidateOnAnimation()
                        notifyPanelTransform(selectedPanel)
                    }
                }
                lastTouchX = event.x
                lastTouchY = event.y
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                selectedPanel = -1
                parent?.requestDisallowInterceptTouchEvent(false)
                performClick()
                return true
            }
        }
        return selectedPanel >= 0
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun hitTestPanel(x: Float, y: Float): Int {
        if (width <= 0 || height <= 0) return -1
        val focalX = width / (2f * tan(Math.toRadians(HORIZONTAL_FOV_DEGREES / 2.0).toFloat()))
        val focalY = focalY()
        return panelSurfaces.indices
            .mapNotNull { index ->
                val panel = panelSurfaces[index]
                val camera = worldToCamera(panel.centerX.toDouble(), panel.centerY.toDouble(), panel.centerZ.toDouble())
                val depth = -camera[2]
                if (depth <= NEAR_CLIP_METERS) return@mapNotNull null
                val centerX = width / 2f + camera[0].toFloat() / depth.toFloat() * focalX
                val centerY = height / 2f - camera[1].toFloat() / depth.toFloat() * focalY
                val panelWidth = panel.widthMeters / depth.toFloat() * focalX
                val panelHeight = panel.heightMeters / depth.toFloat() * focalY
                if (x in (centerX - panelWidth / 2)..(centerX + panelWidth / 2) &&
                    y in (centerY - panelHeight / 2)..(centerY + panelHeight / 2)
                ) index to depth else null
            }
            .minByOrNull { it.second }
            ?.first ?: -1
    }

    private fun focalY(): Float {
        val aspect = height.toFloat() / width.coerceAtLeast(1)
        val verticalFov = 2f * atan(tan(Math.toRadians(HORIZONTAL_FOV_DEGREES / 2.0).toFloat()) * aspect)
        return height / (2f * tan(verticalFov / 2f))
    }

    private fun notifyPanelTransform(index: Int) {
        val (baseX, baseZ) = basePanelPositions[index]
        val panel = panelSurfaces[index]
        onPanelTransformChanged?.invoke(index, panel.centerX - baseX, panel.centerY, panel.centerZ - baseZ, panelScales[index])
    }

    private fun drawEye(
        canvas: Canvas,
        left: Float,
        top: Float,
        viewWidth: Float,
        viewHeight: Float,
        eyeOffsetMeters: Float,
        eyeLabel: String
    ) {
        if (viewWidth <= 0f || viewHeight <= 0f) return
        val save = canvas.save()
        canvas.clipRect(left, top, left + viewWidth, top + viewHeight)
        canvas.drawColor(Color.rgb(4, 9, 15))
        drawBackdrop(canvas, left, top, viewWidth, viewHeight)

        val focalX = viewWidth / (2f * tan(Math.toRadians(HORIZONTAL_FOV_DEGREES / 2.0).toFloat()))
        val verticalFov = 2f * atan(tan(Math.toRadians(HORIZONTAL_FOV_DEGREES / 2.0).toFloat()) * viewHeight / viewWidth)
        val focalY = viewHeight / (2f * tan(verticalFov / 2f))
        if (fullscreenPanelIndex in panelSurfaces.indices) {
            val index = fullscreenPanelIndex
            val panel = panelSurfaces[index]
            val (baseWidth, baseHeight) = basePanelSizes[index]
            drawPanel(canvas, panel.copy(centerX = 0f, centerY = 0f, centerZ = -2.2f, yawDegrees = 0f,
                widthMeters = baseWidth * 1.9f, heightMeters = baseHeight * 1.9f),
                left, top, viewWidth, viewHeight, focalX, focalY, eyeOffsetMeters, eyeLabel)
        } else {
            panelSurfaces.forEachIndexed { index, panel ->
                if (panelVisible[index]) drawPanel(canvas, panel, left, top, viewWidth, viewHeight, focalX, focalY, eyeOffsetMeters, eyeLabel)
            }
        }
        if (laserPointerEnabled) drawLaserPointer(canvas, left, top, viewWidth, viewHeight, focalX, focalY)

        hudPaint.textSize = (viewWidth / if (stereoPreview) 46f else 34f).coerceIn(7f, 13f)
        val hud = "$eyeLabel · Y ${signed(pose.yawDegrees)}°  P ${signed(pose.pitchDegrees)}°  R ${signed(pose.rollDegrees)}°"
        canvas.drawText(hud, left + viewWidth / 2f, top + viewHeight - hudPaint.textSize * 0.75f, hudPaint)
        canvas.restoreToCount(save)
    }

    private fun drawLaserPointer(canvas: Canvas, left: Float, top: Float, viewWidth: Float, viewHeight: Float, focalX: Float, focalY: Float) {
        val targetX = (left + viewWidth / 2f + tan(Math.toRadians(laserPointerPose.yawDegrees.toDouble())).toFloat() * focalX)
            .coerceIn(left + 8f, left + viewWidth - 8f)
        val targetY = (top + viewHeight / 2f - tan(Math.toRadians(laserPointerPose.pitchDegrees.toDouble())).toFloat() * focalY)
            .coerceIn(top + 8f, top + viewHeight - 8f)
        val beam = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 82, 82); strokeWidth = resources.displayMetrics.density * 1.5f }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 82, 82); style = Paint.Style.STROKE; strokeWidth = resources.displayMetrics.density * 2f }
        canvas.drawLine(left + viewWidth / 2f, top + viewHeight * 0.82f, targetX, targetY, beam)
        canvas.drawCircle(targetX, targetY, resources.displayMetrics.density * 8f, ring)
        canvas.drawCircle(targetX, targetY, resources.displayMetrics.density * 2f, beam)
    }

    private fun drawPanel(
        canvas: Canvas,
        panel: PanelSurface,
        viewportLeft: Float,
        viewportTop: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        focalX: Float,
        focalY: Float,
        eyeOffsetMeters: Float,
        eyeLabel: String
    ) {
        val yaw = Math.toRadians(panel.yawDegrees.toDouble())
        val halfWidth = panel.widthMeters / 2.0
        val halfHeight = panel.heightMeters / 2.0
        val localCorners = arrayOf(
            doubleArrayOf(-halfWidth, halfHeight),
            doubleArrayOf(halfWidth, halfHeight),
            doubleArrayOf(halfWidth, -halfHeight),
            doubleArrayOf(-halfWidth, -halfHeight)
        )
        val screenPoints = FloatArray(8)

        localCorners.forEachIndexed { index, corner ->
            val localX = corner[0]
            val worldX = panel.centerX + cos(yaw) * localX
            val worldY = panel.centerY + corner[1]
            val worldZ = panel.centerZ - sin(yaw) * localX
            val camera = worldToCamera(worldX, worldY, worldZ)
            val depth = -camera[2]
            if (depth <= NEAR_CLIP_METERS) return
            val cameraX = camera[0] - eyeOffsetMeters
            val pointX = viewportLeft + viewportWidth / 2f + cameraX / depth * focalX
            val pointY = viewportTop + viewportHeight / 2f - camera[1] / depth * focalY
            if (!pointX.isFinite() || !pointY.isFinite() || kotlin.math.abs(pointX) > MAX_PROJECTED_COORDINATE || kotlin.math.abs(pointY) > MAX_PROJECTED_COORDINATE) return
            screenPoints[index * 2] = pointX.toFloat()
            screenPoints[index * 2 + 1] = pointY.toFloat()
        }

        projectionMatrix.reset()
        if (projectionMatrix.setPolyToPoly(panelSourcePoints, 0, screenPoints, 0, 4)) {
            val bitmap = when (eyeLabel) {
                "LINKS" -> panel.leftEyeBitmap ?: panel.bitmap
                "RECHTS" -> panel.rightEyeBitmap ?: panel.bitmap
                else -> panel.bitmap
            }
            canvas.drawBitmap(bitmap, projectionMatrix, bitmapPaint)
        }
    }

    /** Applies the inverse head rotation, keeping the panels fixed to their initial world directions. */
    private fun worldToCamera(x: Double, y: Double, z: Double): DoubleArray {
        val yaw = Math.toRadians(pose.yawDegrees.toDouble())
        val pitch = Math.toRadians(pose.pitchDegrees.toDouble())
        val roll = Math.toRadians(pose.rollDegrees.toDouble())

        val yawX = cos(yaw) * x + sin(yaw) * z
        val yawZ = -sin(yaw) * x + cos(yaw) * z
        val pitchY = cos(pitch) * y + sin(pitch) * yawZ
        val pitchZ = -sin(pitch) * y + cos(pitch) * yawZ
        val rollX = cos(roll) * yawX + sin(roll) * pitchY
        val rollY = -sin(roll) * yawX + cos(roll) * pitchY
        return doubleArrayOf(rollX, rollY, pitchZ)
    }

    private fun drawBackdrop(canvas: Canvas, left: Float, top: Float, viewWidth: Float, viewHeight: Float) {
        val horizon = top + viewHeight * 0.54f
        canvas.drawLine(left, horizon, left + viewWidth, horizon, backdropPaint)
        for (index in 1..4) {
            val y = horizon + (top + viewHeight - horizon) * index / 5f
            canvas.drawLine(left, y, left + viewWidth, y, backdropPaint)
        }
        for (index in -3..3) {
            val x = left + viewWidth / 2f + viewWidth * index / 7f
            canvas.drawLine(left + viewWidth / 2f, horizon, x, top + viewHeight, backdropPaint)
        }
    }

    private fun makePanel(
        title: String,
        subtitle: String,
        rowOne: String,
        rowTwo: String,
        rowThree: String,
        accent: Int,
        centerX: Float,
        centerZ: Float,
        yawDegrees: Float,
        widthMeters: Float,
        heightMeters: Float
    ): PanelSurface {
        val bitmap = Bitmap.createBitmap(TEXTURE_WIDTH, TEXTURE_HEIGHT, Bitmap.Config.ARGB_8888)
        val panelCanvas = Canvas(bitmap)
        val scale = TEXTURE_WIDTH / 640f
        val inset = 10f * scale
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(12, 21, 32) }
        val header = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(23, 36, 50) }
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(239, 246, 250); typeface = android.graphics.Typeface.create("sans-serif-medium", 0) }
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(162, 181, 194); typeface = android.graphics.Typeface.create("sans-serif", 0) }
        val accentText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; typeface = android.graphics.Typeface.create("sans-serif-medium", 0) }

        panelCanvas.drawColor(Color.TRANSPARENT)
        panelCanvas.drawRoundRect(RectF(inset, inset, TEXTURE_WIDTH - inset, TEXTURE_HEIGHT - inset), 24f * scale, 24f * scale, body)
        panelCanvas.drawRoundRect(RectF(inset, inset, TEXTURE_WIDTH - inset, 104f * scale), 24f * scale, 24f * scale, header)
        panelCanvas.drawRect(inset, 76f * scale, TEXTURE_WIDTH - inset, 104f * scale, header)

        white.textSize = 31f * scale
        panelCanvas.drawText(title, 34f * scale, 54f * scale, white)
        muted.textSize = 18f * scale
        panelCanvas.drawText(subtitle, 34f * scale, 138f * scale, muted)

        val rows = listOf(rowOne, rowTwo, rowThree)
        rows.forEachIndexed { index, line ->
            val rowTop = (174 + index * 64).toFloat() * scale
            panelCanvas.drawRoundRect(RectF(28f * scale, rowTop, 612f * scale, rowTop + 50f * scale), 12f * scale, 12f * scale, card)
            accentText.textSize = 17f * scale
            panelCanvas.drawText("0${index + 1}", 53f * scale, rowTop + 31f * scale, accentText)
            muted.textSize = 17f * scale
            panelCanvas.drawText(line, 82f * scale, rowTop + 31f * scale, muted)
        }
        val footer = "ROKID DIY   ·   3DoF-SPATIAL-ANSICHT"
        muted.textSize = 13f * scale
        panelCanvas.drawText(footer, 34f * scale, 394f * scale, muted)
        return PanelSurface(bitmap, centerX, centerZ, yawDegrees, widthMeters, heightMeters)
    }

    private fun signed(value: Float): String = String.format(java.util.Locale.US, "%+.0f", value)

    private data class PanelSurface(
        var bitmap: Bitmap,
        var centerX: Float,
        var centerZ: Float,
        val yawDegrees: Float,
        var widthMeters: Float,
        var heightMeters: Float,
        var centerY: Float = 0f,
        var leftEyeBitmap: Bitmap? = null,
        var rightEyeBitmap: Bitmap? = null
    )

    companion object {
        private const val TEXTURE_WIDTH = 640
        private const val TEXTURE_HEIGHT = 420
        private const val HORIZONTAL_FOV_DEGREES = 50.0
        const val MIN_IPD_MILLIMETERS = 53
        const val MAX_IPD_MILLIMETERS = 75
        const val DEFAULT_IPD_MILLIMETERS = 64
        private const val NEAR_CLIP_METERS = 0.12
        private const val MAX_PROJECTED_COORDINATE = 100_000f
        private val PANEL_SIZE_SCALES = floatArrayOf(0.75f, 1f, 1.35f)
    }
}
