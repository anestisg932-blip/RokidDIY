package com.rokiddiy.app

import android.app.Activity
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.text.InputType
import android.view.Display
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.TextureView
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var displayManager: DisplayManager
    private lateinit var statusText: TextView
    private lateinit var displayListText: TextView
    private lateinit var presentationText: TextView
    private lateinit var motionStatusText: TextView
    private lateinit var motionStageView: SpatialStageView
    private lateinit var motionButton: Button
    private lateinit var laserPointerButton: Button
    private lateinit var stereoPreviewButton: Button
    private lateinit var sportModeButton: Button
    private lateinit var ipdValueText: TextView
    private lateinit var ipdSeekBar: SeekBar
    private lateinit var brightnessValueText: TextView
    private lateinit var glassesModeButton: Button
    private lateinit var glassesModeStatusText: TextView
    private lateinit var mediaStatusText: TextView
    private lateinit var screenCaptureStatusText: TextView
    private lateinit var screenCaptureStartButton: Button
    private lateinit var screenCaptureStopButton: Button
    private lateinit var mediaPlaybackButton: Button
    private lateinit var mediaPreviewView: TextureView
    private lateinit var mediaSeekBar: SeekBar
    private lateinit var mediaTimeText: TextView
    private lateinit var mediaStereoModeButton: Button
    private lateinit var mediaStreamUrlInput: EditText
    private lateinit var webAddressInput: EditText
    private lateinit var webStatusText: TextView
    private lateinit var browserSnapshotButton: Button
    private lateinit var embeddedBrowserView: WebView
    private lateinit var browserViewport: FrameLayout
    private lateinit var appShelfStatusText: TextView
    private lateinit var appShelfContainer: GridLayout
    private lateinit var phonePoseTracker: PhonePoseTracker
    private lateinit var laserPointerTracker: PhonePoseTracker
    private lateinit var max2PoseTracker: Max2UsbPoseTracker

    private var activePresentation: RokidTestPresentation? = null
    private var activeDisplayId: Int = Display.INVALID_DISPLAY
    private var listenerRegistered = false
    private var motionEnabled = false
    private var stereoPreviewEnabled = false
    private var sportModeEnabled = false
    private val spatialPoseStabilizer = SpatialPoseStabilizer()
    private var ipdMillimeters = SpatialStageView.DEFAULT_IPD_MILLIMETERS
    private var displayBrightnessPercent = 100
    private val panelSizeIndices = intArrayOf(1, 1, 1)
    private val panelHorizontalOffsets = FloatArray(3)
    private val panelDepthOffsets = FloatArray(3)
    private val panelVerticalOffsets = FloatArray(3)
    private val panelScales = FloatArray(3) { 1f }
    private val panelVisible = BooleanArray(3) { true }
    private val panelSizeButtons = mutableListOf<List<Button>>()
    private val panelVisibilityButtons = mutableListOf<Button>()
    private val panelFullscreenButtons = mutableListOf<Button>()
    private var fullscreenPanelIndex = -1
    private var glassesSbsModeActive = false
    private var pendingGlassesSbsMode: Boolean? = null
    private var pendingGyroCalibration = false
    private var selectedVideoUri: Uri? = null
    private var activeMediaSourceLabel = "Video"
    private var pendingMediaUri: Uri? = null
    private var mediaPlayer: MediaPlayer? = null
    private var mediaSurface: Surface? = null
    private var mediaPrepared = false
    private var mediaSeekInProgress = false
    private var mediaStereoMode = MEDIA_STEREO_2D
    private val mediaBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var stereoPreviewBeforeMedia3d: Boolean? = null
    private var mediaCaptureBitmap: Bitmap? = null
    private var mediaPanelBitmap: Bitmap? = null
    private var mediaLeftEyeBitmap: Bitmap? = null
    private var mediaRightEyeBitmap: Bitmap? = null
    private var browserPanelBitmap: Bitmap? = null
    private var displayedScreenCaptureFrame: Bitmap? = null
    private val screenCaptureHandler = Handler(Looper.getMainLooper())
    private val screenCaptureRunnable = object : Runnable {
        override fun run() {
            if (!::screenCaptureStatusText.isInitialized) return
            screenCaptureStatusText.text = ScreenCaptureSession.status
            screenCaptureStartButton.isEnabled = !ScreenCaptureSession.isRunning
            screenCaptureStopButton.isEnabled = ScreenCaptureSession.isRunning
            val frame = ScreenCaptureSession.latestFrame.takeIf {
                ScreenCaptureSession.isRunning && ScreenCaptureSession.capturedContentVisible
            }
            if (frame !== displayedScreenCaptureFrame) {
                displayedScreenCaptureFrame = frame
                if (frame != null) activePresentation?.setPanelBitmap(DESKTOP_PANEL_INDEX, frame)
                else if (activePresentation != null) activePresentation?.resetPanel(DESKTOP_PANEL_INDEX)
            }
            screenCaptureHandler.postDelayed(this, SCREEN_CAPTURE_REFRESH_INTERVAL_MS)
        }
    }
    private var browserOpen = false
    private var browserSpatialPreviewEnabled = false
    private val browserSnapshotHandler = Handler(Looper.getMainLooper())
    private val browserSnapshotRunnable = object : Runnable {
        override fun run() {
            if (!browserOpen || !browserSpatialPreviewEnabled || !::embeddedBrowserView.isInitialized) return
            updateBrowserSpatialSnapshot()
            browserSnapshotHandler.postDelayed(this, BROWSER_REFRESH_INTERVAL_MS)
        }
    }
    private val mediaFrameHandler = Handler(Looper.getMainLooper())
    private val mediaFrameRunnable = object : Runnable {
        override fun run() {
            val player = mediaPlayer ?: return
            if (!mediaPrepared) return
            if (player.isPlaying) copyMediaFrameToSpatialPanel()
            if (!mediaSeekInProgress) updateMediaProgress(player)
            if (player.isPlaying) mediaFrameHandler.postDelayed(this, MEDIA_FRAME_INTERVAL_MS)
        }
    }
    private var activePoseSource: HeadPoseSource? = null
    private var motionSourceLabel = "Handy-Sensor"
    private var currentPose = HeadPose()
    private var startupFailed = false
    private var appShelfLoaded = false
    private var laserPointerEnabled = false
    private var laserPointerPose = HeadPose()
    private var navigationButtons: List<Button> = emptyList()
    private var pageSwitcher: ((Int) -> Unit)? = null

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshDisplays(openWhenFound = true)
        override fun onDisplayChanged(displayId: Int) = refreshDisplays(openWhenFound = true)
        override fun onDisplayRemoved(displayId: Int) = refreshDisplays(openWhenFound = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            loadSavedSettings()
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            phonePoseTracker = PhonePoseTracker(this)
            laserPointerTracker = PhonePoseTracker(this)
            max2PoseTracker = Max2UsbPoseTracker(this)
            setContentView(createScreen())
        } catch (error: Exception) {
            showStartupFailure("App-Aufbau", error)
        }
    }

    override fun onStart() {
        super.onStart()
        if (startupFailed) return
        try {
        if (!listenerRegistered) {
            displayManager.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
            listenerRegistered = true
        }
        if (motionEnabled && activePoseSource?.isRunning != true) startMotionTracking()
        if (laserPointerEnabled && !laserPointerTracker.isRunning) startLaserPointerTracking()
        if (browserOpen && ::embeddedBrowserView.isInitialized) {
            embeddedBrowserView.onResume()
            if (browserSpatialPreviewEnabled) startBrowserSpatialPreview()
        }
        refreshDisplays(openWhenFound = true)
        screenCaptureHandler.removeCallbacks(screenCaptureRunnable)
        screenCaptureHandler.post(screenCaptureRunnable)
        } catch (error: Exception) {
            showStartupFailure("App-Start", error)
        }
    }

    override fun onResume() {
        super.onResume()
        if (startupFailed) return
    }

    private fun loadSavedSettings() {
        val saved = getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        ipdMillimeters = saved.getInt("ipd_mm", SpatialStageView.DEFAULT_IPD_MILLIMETERS)
            .coerceIn(SpatialStageView.MIN_IPD_MILLIMETERS, SpatialStageView.MAX_IPD_MILLIMETERS)
        displayBrightnessPercent = saved.getInt("display_brightness", 100).coerceIn(15, 100)
        fullscreenPanelIndex = saved.getInt("fullscreen_panel", -1).coerceIn(-1, panelVisible.lastIndex)
        panelSizeIndices.indices.forEach { index ->
            panelSizeIndices[index] = saved.getInt("panel_${index}_size", 1).coerceIn(0, PANEL_SIZE_LABELS.lastIndex)
            panelHorizontalOffsets[index] = saved.getFloat("panel_${index}_x", 0f).coerceIn(-1f, 1f)
            panelDepthOffsets[index] = saved.getFloat("panel_${index}_z", 0f).coerceIn(-1f, 1f)
            panelVerticalOffsets[index] = saved.getFloat("panel_${index}_y", 0f).coerceIn(-1.5f, 1.5f)
            panelScales[index] = saved.getFloat("panel_${index}_scale", PANEL_SIZE_SCALES[panelSizeIndices[index]])
                .coerceIn(0.45f, 2f)
            panelVisible[index] = saved.getBoolean("panel_${index}_visible", true)
        }
    }

    private fun showStartupFailure(stage: String, error: Exception) {
        startupFailed = true
        Log.e("RokidDIY", "Startfehler bei $stage", error)
        val details = Log.getStackTraceString(error)
        runCatching {
            getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).edit()
                .putString("last_start_error", "$stage\n$details")
                .apply()
        }
        if (listenerRegistered && ::displayManager.isInitialized) {
            runCatching { displayManager.unregisterDisplayListener(displayListener) }
            listenerRegistered = false
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(28), dp(24), dp(28))
            setBackgroundColor(Color.rgb(7, 12, 19))
        }
        page.addView(text("ROKIDDIY · STARTFEHLER", 13f, MINT, bold = true), verticalParams(bottom = 12))
        page.addView(text("Die Station konnte nicht starten", 26f, WHITE, bold = true), verticalParams(bottom = 10))
        page.addView(text("Der Fehler wurde gespeichert. Diese Details helfen, genau den betroffenen Startschritt zu beheben.", 15f, MUTED), verticalParams(bottom = 16))
        page.addView(text("Schritt: $stage\n${error.javaClass.name}\n${error.message.orEmpty()}", 15f, WHITE, bold = true), verticalParams(bottom = 12))
        page.addView(ScrollView(this).apply {
            addView(TextView(this@MainActivity).apply {
                text = details
                textSize = 12f
                setTextColor(MUTED)
                setTextIsSelectable(true)
            })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(page)
    }

    override fun onStop() {
        if (listenerRegistered) {
            displayManager.unregisterDisplayListener(displayListener)
            listenerRegistered = false
        }
        if (!ScreenCaptureSession.isRunning) {
            if (::max2PoseTracker.isInitialized) max2PoseTracker.stop()
            if (::phonePoseTracker.isInitialized) phonePoseTracker.stop()
            if (::laserPointerTracker.isInitialized) laserPointerTracker.stop()
            clearGlassesModeState()
            activePoseSource = null
        }
        browserSnapshotHandler.removeCallbacks(browserSnapshotRunnable)
        if (::embeddedBrowserView.isInitialized) embeddedBrowserView.onPause()
        stopMediaPlayback()
        screenCaptureHandler.removeCallbacks(screenCaptureRunnable)
        if (!ScreenCaptureSession.isRunning) closePresentation()
        super.onStop()
    }

    private fun createScreen(): View {
        val scrollView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(11, 17, 24))
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        scrollView.addView(content, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))

        content.addView(text("ROKID DIY", 14f, MINT, bold = true), verticalParams(bottom = 10))
        content.addView(text("Spatial-Station", 34f, WHITE, bold = true), verticalParams(bottom = 8))
        content.addView(
            text("Drei Raumflächen · Apps · Medien · Einstellungen", 16f, MUTED),
            verticalParams(bottom = 26)
        )

        val statusCard = card()
        statusText = text("Suche nach Präsentationsdisplays …", 20f, WHITE, bold = true)
        displayListText = text("", 15f, MUTED)
        statusCard.addView(statusText, verticalParams(bottom = 12))
        statusCard.addView(displayListText, verticalParams())
        content.addView(statusCard, verticalParams(bottom = 18))

        val appCard = card()
        appCard.addView(text("APP-BIBLIOTHEK", 12f, MINT, bold = true), verticalParams(bottom = 8))
        appCard.addView(
            text("Installierte Android-Apps starten. Wenn Android App-Starts auf dem externen Display erlaubt, versucht RokidDIY diesen Weg; sonst öffnet sich die App normal auf dem Handy.", 14f, MUTED),
            verticalParams(bottom = 8)
        )
        appShelfStatusText = text("Suche nach installierten Apps …", 14f, WHITE)
        appCard.addView(appShelfStatusText, verticalParams(bottom = 8))
        appShelfContainer = GridLayout(this).apply { columnCount = 4; useDefaultMargins = false }
        appCard.addView(appShelfContainer, verticalParams())
        appCard.addView(button("Apps neu laden") { refreshAppShelf(); appShelfLoaded = true }, verticalParams(top = 8))
        content.addView(appCard, verticalParams(bottom = 18))

        val screenCaptureCard = card()
        screenCaptureCard.addView(text("BILDSCHIRM AUF DIE BRILLE", 12f, MINT, bold = true), verticalParams(bottom = 8))
        screenCaptureCard.addView(
            text("Teile eine Android-App als bewegte Desktop-Fläche. Android fragt vor jeder Übertragung nach deiner Freigabe. Wähle im Systemdialog möglichst eine einzelne App; die RokidDIY-Vorschau bleibt währenddessen auf dem Handy eingefroren, damit keine Bildschleife entsteht.", 14f, MUTED),
            verticalParams(bottom = 8)
        )
        screenCaptureStatusText = text(ScreenCaptureSession.status, 14f, WHITE)
        screenCaptureCard.addView(screenCaptureStatusText, verticalParams(bottom = 8))
        screenCaptureStartButton = button("Android-App auf Brille teilen") { requestScreenCapture() }
        screenCaptureCard.addView(screenCaptureStartButton, verticalParams())
        screenCaptureStopButton = button("Bildschirmübertragung beenden") { stopScreenCapture() }
        screenCaptureStopButton.isEnabled = ScreenCaptureSession.isRunning
        screenCaptureCard.addView(screenCaptureStopButton, verticalParams(top = 6))
        content.addView(screenCaptureCard, verticalParams(bottom = 18))

        val motionCard = card()
        motionCard.addView(text("BEWEGUNG · 3DoF-VORSCHAU", 12f, MINT, bold = true), verticalParams(bottom = 8))
        motionStatusText = text("Starte den Test. RokidDIY sucht zuerst die Max-2-IMU und nutzt sonst den Handy-Sensor.", 15f, WHITE)
        motionCard.addView(motionStatusText, verticalParams(bottom = 10))
        motionStageView = SpatialStageView(this)
        motionStageView.setIpdMillimeters(ipdMillimeters)
        panelSizeIndices.indices.forEach { index ->
            motionStageView.setPanelSize(index, panelSizeIndices[index])
            motionStageView.setPanelTransform(index, panelHorizontalOffsets[index], panelVerticalOffsets[index], panelDepthOffsets[index], panelScales[index])
            motionStageView.setPanelVisible(index, panelVisible[index])
        }
        motionStageView.setFullscreenPanel(fullscreenPanelIndex)
        motionStageView.onPanelTransformChanged = { index, x, y, z, scale ->
            panelHorizontalOffsets[index] = x
            panelVerticalOffsets[index] = y
            panelDepthOffsets[index] = z
            panelScales[index] = scale
            savePanelTransform(index)
            activePresentation?.setPanelTransform(index, x, y, z, scale)
        }
        motionCard.addView(motionStageView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(220)))
        motionCard.addView(
            text("Fläche direkt ziehen, um sie zu verschieben; mit zwei Fingern größer oder kleiner ziehen. Die Änderung erscheint auch auf dem externen Display.", 13f, MUTED),
            verticalParams(top = 6)
        )
        val motionActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        motionButton = button("Bewegung starten") { toggleMotionTracking() }
        motionActions.addView(
            motionButton,
            LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(7) }
        )
        motionActions.addView(
            button("Mitte setzen") { recenterMotion() },
            LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginStart = dp(7) }
        )
        motionCard.addView(motionActions, verticalParams(top = 12))
        stereoPreviewButton = button("SBS-Vorschau aktivieren") { toggleStereoPreview() }
        motionCard.addView(stereoPreviewButton, verticalParams(top = 10))
        laserPointerButton = button("Handy-Laserpointer: aus") { toggleLaserPointer() }
        motionCard.addView(laserPointerButton, verticalParams(top = 8))
        motionCard.addView(
            text("Zeigt getrennte Bilder für linkes und rechtes Auge. Die Vorschau schaltet die Brille nicht in den SBS-Modus.", 13f, MUTED),
            verticalParams(top = 4)
        )
        ipdValueText = text("Virtueller Augenabstand: ${ipdMillimeters} mm", 14f, WHITE)
        motionCard.addView(ipdValueText, verticalParams(top = 12))
        ipdSeekBar = SeekBar(this).apply {
            max = SpatialStageView.MAX_IPD_MILLIMETERS - SpatialStageView.MIN_IPD_MILLIMETERS
            progress = ipdMillimeters - SpatialStageView.MIN_IPD_MILLIMETERS
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    setIpdMillimeters(SpatialStageView.MIN_IPD_MILLIMETERS + progress)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        motionCard.addView(ipdSeekBar, verticalParams())
        motionCard.addView(
            text("IPD-Vorschau · 53–75 mm. Ändert die virtuelle Augenbasis für die SBS-Darstellung, nicht die optische Linsenposition.", 13f, MUTED),
            verticalParams(top = 2)
        )
        sportModeButton = button("Sport-/Wackelfilter: aus") { toggleSportMode() }
        motionCard.addView(sportModeButton, verticalParams(top = 12))
        motionCard.addView(
            text("Experimentelle adaptive Glättung gegen schnelle Bildunruhe. Sie ersetzt nicht Rokids Sportmodus und wurde nicht im Auto getestet.", 13f, MUTED),
            verticalParams(top = 4)
        )
        glassesModeButton = button("Brille auf SBS umschalten") { toggleGlassesSbsMode() }
        motionCard.addView(glassesModeButton, verticalParams(top = 12))
        glassesModeStatusText = text("Zum Umschalten muss die Max 2 verbunden sein.", 13f, MUTED)
        motionCard.addView(glassesModeStatusText, verticalParams(top = 4))
        motionCard.addView(
            button("Max 2 ruhig kalibrieren · 6 Sekunden") { beginMax2GyroCalibration() },
            verticalParams(top = 10)
        )
        motionCard.addView(
            text("Lege die Brille für die Kalibrierung ruhig auf eine feste Fläche. Ohne Max 2 bleibt die Handy-Sensor-Vorschau verfügbar.", 13f, MUTED),
            verticalParams(top = 4)
        )
        content.addView(motionCard, verticalParams(bottom = 18))

        val panelSizeCard = card()
        panelSizeCard.addView(text("RAUMFLÄCHEN · GRÖSSE", 12f, MINT, bold = true), verticalParams(bottom = 8))
        panelSizeCard.addView(
            text("Stelle Desktop, Browser und Medien unabhängig auf schmal, normal oder breit. Die Vorschau zeigt die relative Größe; reale Zollmaße sind noch nicht kalibriert.", 14f, MUTED),
            verticalParams(bottom = 8)
        )
        panelSizeCard.addView(panelSizeRow(0, "Desktop"), verticalParams(top = 4))
        panelSizeCard.addView(panelSizeRow(1, "Browser"), verticalParams(top = 4))
        panelSizeCard.addView(panelSizeRow(2, "Medien"), verticalParams(top = 4))
        content.addView(panelSizeCard, verticalParams(bottom = 18))

        val panelPositionCard = card()
        panelPositionCard.addView(text("RAUMFLÄCHEN · POSITION", 12f, MINT, bold = true), verticalParams(bottom = 8))
        panelPositionCard.addView(
            text("Verschiebe jede Fläche nach links oder rechts und stelle sie näher oder weiter weg. Die Werte bleiben auf diesem Handy gespeichert.", 14f, MUTED),
            verticalParams(bottom = 8)
        )
        panelPositionCard.addView(panelPositionRow(0, "Desktop"), verticalParams(top = 4))
        panelPositionCard.addView(panelPositionRow(1, "Browser"), verticalParams(top = 4))
        panelPositionCard.addView(panelPositionRow(2, "Medien"), verticalParams(top = 4))
        panelPositionCard.addView(text("FENSTER", 12f, MINT, bold = true), verticalParams(top = 12, bottom = 4))
        panelPositionCard.addView(panelWindowActionsRow(0, "Desktop"), verticalParams(top = 3))
        panelPositionCard.addView(panelWindowActionsRow(1, "Browser"), verticalParams(top = 3))
        panelPositionCard.addView(panelWindowActionsRow(2, "Medien"), verticalParams(top = 3))
        content.addView(panelPositionCard, verticalParams(bottom = 18))

        val brightnessCard = card()
        brightnessCard.addView(text("ANZEIGE · HELLIGKEIT", 12f, MINT, bold = true), verticalParams(bottom = 8))
        brightnessCard.addView(
            text("Software-Dimmung für die virtuelle Anzeige. Die physische Helligkeit der Brille hängt von ihrer eigenen Steuerung ab.", 14f, MUTED),
            verticalParams(bottom = 6)
        )
        brightnessValueText = text("Virtuelle Helligkeit: $displayBrightnessPercent %", 14f, WHITE)
        brightnessCard.addView(brightnessValueText, verticalParams())
        brightnessCard.addView(SeekBar(this).apply {
            max = 85
            progress = displayBrightnessPercent - 15
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { setDisplayBrightness(progress + 15) }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }, verticalParams())
        content.addView(brightnessCard, verticalParams(bottom = 18))

        val mediaCard = card()
        mediaCard.addView(text("MEDIEN · LOKAL & STREAM", 12f, MINT, bold = true), verticalParams(bottom = 8))
        mediaCard.addView(
            text("Lokale Videos und unterstützte HTTPS-/RTSP-Streams laufen als bewegte Karte in der 3DoF-Raumansicht. Für 3D brauchst du eine Half-SBS- oder Full-SBS-Datei; geschützte Streamingdienste sind nicht enthalten.", 14f, MUTED),
            verticalParams(bottom = 10)
        )
        mediaStatusText = text("Noch kein Video ausgewählt.", 14f, WHITE)
        mediaCard.addView(mediaStatusText, verticalParams(bottom = 8))
        mediaPreviewView = TextureView(this).apply {
            visibility = View.GONE
            setOpaque(false)
        }
        mediaPreviewView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                pendingMediaUri?.let { prepareSpatialVideo(it, surface) }
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                mediaFrameHandler.removeCallbacks(mediaFrameRunnable)
                releaseMediaPlayer(releaseSurface = true)
                return true
            }
        }
        mediaCard.addView(
            mediaPreviewView,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(220)).apply { bottomMargin = dp(8) }
        )
        mediaCard.addView(button("Video auswählen") { pickVideo() }, verticalParams())
        mediaStreamUrlInput = EditText(this).apply {
            isSingleLine = true
            hint = "HTTPS- oder RTSP-Streamadresse"
            setTextColor(WHITE)
            setHintTextColor(MUTED)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) { openMediaStream(); true } else false
            }
        }
        mediaCard.addView(mediaStreamUrlInput, verticalParams(top = 8))
        mediaCard.addView(button("Stream in Raumfläche öffnen") { openMediaStream() }, verticalParams(top = 4))
        val mediaActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        mediaPlaybackButton = button("Abspielen") { toggleVideoPlayback() }
        mediaActions.addView(mediaPlaybackButton, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(7) })
        mediaActions.addView(button("Wiedergabe stoppen") { stopMediaPlayback() }, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginStart = dp(7) })
        mediaCard.addView(mediaActions, verticalParams(top = 8))
        mediaStereoModeButton = button("Video: 2D") { cycleMediaStereoMode() }
        mediaCard.addView(mediaStereoModeButton, verticalParams(top = 6))
        mediaTimeText = text("00:00 / 00:00", 13f, MUTED)
        mediaCard.addView(mediaTimeText, verticalParams(top = 6))
        mediaSeekBar = SeekBar(this).apply {
            isEnabled = false
            max = 1
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val duration = mediaPlayer?.takeIf { mediaPrepared }?.duration ?: 0
                        mediaTimeText.text = "${formatMediaTime(progress)} / ${formatMediaTime(duration)}"
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    mediaSeekInProgress = true
                }

                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    val player = mediaPlayer
                    if (mediaPrepared && player != null) player.seekTo(seekBar?.progress ?: 0)
                    mediaSeekInProgress = false
                }
            })
        }
        mediaCard.addView(mediaSeekBar, verticalParams(top = 2))
        content.addView(mediaCard, verticalParams(bottom = 18))

        val browserCard = card()
        browserCard.addView(text("BROWSER", 12f, MINT, bold = true), verticalParams(bottom = 8))
        browserCard.addView(
            text("Öffnet HTTPS-Webseiten im Handy-Browser. Wenn die Raumvorschau an ist, wird der Seiteninhalt ungefähr zweimal pro Sekunde auf der 3DoF-Fläche aktualisiert. VR-WebXR und DRM-Streaming sind nicht enthalten.", 14f, MUTED),
            verticalParams(bottom = 8)
        )
        webAddressInput = EditText(this).apply {
            isSingleLine = true
            hint = "Adresse oder Suchbegriff"
            setTextColor(WHITE)
            setHintTextColor(MUTED)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) { openWebAddress(); true } else false
            }
        }
        browserCard.addView(webAddressInput, verticalParams())
        val browserOpenRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        browserOpenRow.addView(button("Webseite öffnen") { openWebAddress() }, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(7) })
        browserOpenRow.addView(button("Browser schließen") { stopBrowser() }, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginStart = dp(7) })
        browserCard.addView(browserOpenRow, verticalParams(top = 6))
        browserSnapshotButton = button("3DoF-Webseitenfläche starten") { toggleBrowserSpatialPreview() }
        browserCard.addView(browserSnapshotButton, verticalParams(top = 6))
        val browserNavRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        browserNavRow.addView(button("Zurück") { if (::embeddedBrowserView.isInitialized && embeddedBrowserView.canGoBack()) embeddedBrowserView.goBack() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(7) })
        browserNavRow.addView(button("Neu laden") { if (::embeddedBrowserView.isInitialized) embeddedBrowserView.reload() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(7) })
        browserCard.addView(browserNavRow, verticalParams(top = 4))
        webStatusText = text("Noch keine Webseite geöffnet.", 13f, MUTED)
        browserCard.addView(webStatusText, verticalParams(top = 5))
        browserViewport = FrameLayout(this).apply {
            visibility = View.GONE
            setBackgroundColor(Color.rgb(12, 21, 32))
        }
        browserCard.addView(browserViewport, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(320)).apply { topMargin = dp(8) })
        content.addView(browserCard, verticalParams(bottom = 18))

        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actionRow.addView(
            button("Erneut suchen") { refreshDisplays(openWhenFound = true) },
            LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(7) }
        )
        actionRow.addView(
            button("Test schließen") { closePresentation(); updatePresentationText() },
            LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginStart = dp(7) }
        )
        content.addView(actionRow, verticalParams(bottom = 18))

        val presentationCard = card()
        presentationCard.addView(text("TESTBILDSCHIRM", 12f, MINT, bold = true), verticalParams(bottom = 8))
        presentationText = text("Warte auf ein geeignetes externes Display.", 16f, WHITE)
        presentationCard.addView(presentationText, verticalParams())
        content.addView(presentationCard, verticalParams(bottom = 18))

        val noteCard = card()
        noteCard.addView(text("So testest du die Verbindung", 18f, WHITE, bold = true), verticalParams(bottom = 10))
        noteCard.addView(
            text("Mit angeschlossener Max 2 fragt Android nach USB-Zugriff und liest die IMU nur lesend aus. Der Brillenmodus ändert sich erst mit der separaten SBS-Taste. Ohne Brille läuft die Bewegungsvorschau mit dem Handy-Sensor.", 15f, MUTED),
            verticalParams()
        )
        content.addView(noteCard, verticalParams(bottom = 18))

        content.addView(
            text("Die Max-2-Vorschau fusioniert Gyro und Beschleunigung mit Quaternionen und korrigiert Bias bei erkannter Ruhe. Yaw kann weiterhin driften. Sensorachsen, Berichtstakt, SBS-Modus und Langzeitstabilität sind noch nicht an einer Max 2 geprüft.", 13f, MUTED),
            verticalParams(top = 2, bottom = 8)
        )

        val originalViews = (0 until content.childCount).map { content.getChildAt(it) }
        content.removeAllViews()
        val appsPage = createPageScroll()
        val appsContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        appsPage.addView(appsContent, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        val settingsPage = createPageScroll()
        val settingsContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        settingsPage.addView(settingsContent, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))

        val pageAssignments = listOf(
            0 to content, 1 to content, 2 to content, 3 to content, 6 to content, 12 to content, 13 to content,
            4 to appsContent, 5 to appsContent, 10 to appsContent, 11 to appsContent,
            7 to settingsContent, 8 to settingsContent, 9 to settingsContent, 14 to settingsContent, 15 to settingsContent
        )
        pageAssignments.forEach { (index, destination) ->
            originalViews.getOrNull(index)?.let { view ->
                (view.parent as? ViewGroup)?.removeView(view)
                destination.addView(view, verticalParams(bottom = 18))
            }
        }

        val pageHost = FrameLayout(this)
        val pages = listOf(scrollView, appsPage, settingsPage)
        pages.forEach { it.setPadding(dp(22), dp(12), dp(22), dp(16)) }
        pages.forEachIndexed { index, page ->
            page.visibility = if (index == 0) View.VISIBLE else View.GONE
            pageHost.addView(page, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(12), dp(22), dp(10))
            addView(text("ROKIDDIY  /  STATION", 13f, MINT, bold = true), verticalParams(bottom = 2))
            addView(text("Dein räumlicher Arbeitsbereich", 17f, WHITE, bold = true), verticalParams())
        }
        val navigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.rgb(14, 22, 31))
        }
        val tabButtons = listOf("⌂  Station", "▦  Apps", "⚙  Setup").mapIndexed { index, title ->
            button(title) { showStationPage(index, pages, navigationButtons) }.also {
                it.layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(4); marginEnd = dp(4) }
                styleNavigationButton(it, index == 0)
            }
        }
        navigationButtons = tabButtons
        pageSwitcher = { index -> showStationPage(index, pages, navigationButtons) }
        tabButtons.forEach(navigation::addView)

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(7, 12, 19))
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) insets.getInsets(WindowInsets.Type.systemBars()) else null
                if (bars != null) view.setPadding(0, bars.top, 0, bars.bottom) else {
                    @Suppress("DEPRECATION")
                    view.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
                }
                insets
            }
            addView(brand, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(pageHost, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(navigation, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun createPageScroll(): ScrollView = ScrollView(this).apply {
        isFillViewport = true
        setBackgroundColor(Color.rgb(7, 12, 19))
    }

    private fun showStationPage(index: Int, pages: List<ScrollView>, buttons: List<Button>) {
        pages.forEachIndexed { pageIndex, page -> page.visibility = if (pageIndex == index) View.VISIBLE else View.GONE }
        buttons.forEachIndexed { buttonIndex, tab -> styleNavigationButton(tab, buttonIndex == index) }
        if (index == 1 && !appShelfLoaded) {
            refreshAppShelf()
            appShelfLoaded = true
        }
    }

    private fun styleNavigationButton(tab: Button, selected: Boolean) {
        tab.setTextColor(if (selected) Color.rgb(5, 23, 23) else WHITE)
        tab.background = roundedBackground(if (selected) MINT else Color.rgb(29, 42, 55), dp(16))
        tab.stateListAnimator = null
    }

    private fun panelSizeRow(panelIndex: Int, label: String): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(label, 14f, WHITE, bold = true), verticalParams(bottom = 2))
        }
        val buttons = PANEL_SIZE_LABELS.mapIndexed { sizeIndex, choice ->
            button(choice) { setPanelSize(panelIndex, sizeIndex) }
        }
        panelSizeButtons.add(buttons)
        updatePanelSizeButtonLabels(panelIndex)

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.forEachIndexed { index, choiceButton ->
            controls.addView(
                choiceButton,
                LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                    if (index < buttons.lastIndex) marginEnd = dp(4)
                    if (index > 0) marginStart = dp(4)
                }
            )
        }
        row.addView(controls, verticalParams())
        return row
    }

    private fun panelPositionRow(panelIndex: Int, label: String): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        row.addView(text(label, 14f, WHITE, bold = true), verticalParams(bottom = 2))

        val horizontalLabel = text("Seitlich: ${formatOffset(panelHorizontalOffsets[panelIndex])}", 12f, MUTED)
        row.addView(horizontalLabel, verticalParams(top = 2))
        row.addView(SeekBar(this).apply {
            max = 200
            progress = (100 + panelHorizontalOffsets[panelIndex] * 100).toInt().coerceIn(0, 200)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val offset = (progress - 100) / 100f
                    panelHorizontalOffsets[panelIndex] = offset
                    horizontalLabel.text = "Seitlich: ${formatOffset(offset)}"
                    applyPanelOffset(panelIndex)
                    if (fromUser) savePanelOffset(panelIndex)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }, verticalParams())

        val depthLabel = text("Abstand: ${formatDistance(panelDepthOffsets[panelIndex])}", 12f, MUTED)
        row.addView(depthLabel, verticalParams(top = 2))
        row.addView(SeekBar(this).apply {
            max = 200
            progress = (100 + panelDepthOffsets[panelIndex] * 100).toInt().coerceIn(0, 200)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val offset = (progress - 100) / 100f
                    panelDepthOffsets[panelIndex] = offset
                    depthLabel.text = "Abstand: ${formatDistance(offset)}"
                    applyPanelOffset(panelIndex)
                    if (fromUser) savePanelOffset(panelIndex)
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }, verticalParams())
        return row
    }

    private fun panelWindowActionsRow(panelIndex: Int, label: String): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        row.addView(text(label, 13f, WHITE, bold = true), verticalParams(bottom = 2))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val startButton = button("Starten") { startPanel(panelIndex) }
        val visibilityButton = button(if (panelVisible[panelIndex]) "Schließen" else "Öffnen") {
            setPanelVisible(panelIndex, !panelVisible[panelIndex])
        }
        val fullscreenButton = button(if (fullscreenPanelIndex == panelIndex) "Fenster" else "Vollbild") {
            setFullscreenPanel(if (fullscreenPanelIndex == panelIndex) -1 else panelIndex)
        }
        panelVisibilityButtons.add(visibilityButton)
        panelFullscreenButtons.add(fullscreenButton)
        listOf(startButton, visibilityButton, fullscreenButton).forEachIndexed { index, button ->
            actions.addView(button, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                if (index > 0) marginStart = dp(4)
                if (index < 2) marginEnd = dp(4)
            })
        }
        row.addView(actions, verticalParams())
        return row
    }

    private fun startPanel(panelIndex: Int) {
        setPanelVisible(panelIndex, true)
        when (panelIndex) {
            DESKTOP_PANEL_INDEX -> requestScreenCapture()
            BROWSER_PANEL_INDEX -> {
                pageSwitcher?.invoke(1)
                webAddressInput.requestFocus()
            }
            MEDIA_PANEL_INDEX -> pickVideo()
        }
    }

    private fun setPanelVisible(panelIndex: Int, visible: Boolean) {
        if (panelIndex !in panelVisible.indices) return
        panelVisible[panelIndex] = visible
        if (!visible && fullscreenPanelIndex == panelIndex) setFullscreenPanel(-1)
        motionStageView.setPanelVisible(panelIndex, visible)
        activePresentation?.setPanelVisible(panelIndex, visible)
        getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("panel_${panelIndex}_visible", visible).apply()
        if (panelIndex in panelVisibilityButtons.indices) panelVisibilityButtons[panelIndex].text = if (visible) "Schließen" else "Öffnen"
    }

    private fun setFullscreenPanel(panelIndex: Int) {
        fullscreenPanelIndex = panelIndex.takeIf { it in panelVisible.indices && panelVisible[it] } ?: -1
        motionStageView.setFullscreenPanel(fullscreenPanelIndex)
        activePresentation?.setFullscreenPanel(fullscreenPanelIndex)
        getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).edit()
            .putInt("fullscreen_panel", fullscreenPanelIndex).apply()
        panelFullscreenButtons.forEachIndexed { index, button -> button.text = if (fullscreenPanelIndex == index) "Fenster" else "Vollbild" }
    }

    private fun applyPanelOffset(panelIndex: Int) {
        motionStageView.setPanelOffset(panelIndex, panelHorizontalOffsets[panelIndex], panelDepthOffsets[panelIndex])
        activePresentation?.setPanelOffset(panelIndex, panelHorizontalOffsets[panelIndex], panelDepthOffsets[panelIndex])
    }

    private fun savePanelOffset(panelIndex: Int) {
        getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).edit()
            .putFloat("panel_${panelIndex}_x", panelHorizontalOffsets[panelIndex])
            .putFloat("panel_${panelIndex}_z", panelDepthOffsets[panelIndex])
            .putFloat("panel_${panelIndex}_y", panelVerticalOffsets[panelIndex])
            .putFloat("panel_${panelIndex}_scale", panelScales[panelIndex])
            .apply()
    }

    private fun savePanelTransform(panelIndex: Int) = savePanelOffset(panelIndex)

    private fun formatOffset(value: Float): String = String.format(Locale.getDefault(), "%+.2f m", value)

    private fun formatDistance(offset: Float): String = String.format(Locale.getDefault(), "%.2f m", 3f - offset)

    private fun setPanelSize(panelIndex: Int, sizeIndex: Int) {
        if (panelIndex !in panelSizeIndices.indices) return
        panelSizeIndices[panelIndex] = sizeIndex.coerceIn(0, PANEL_SIZE_LABELS.lastIndex)
        panelScales[panelIndex] = PANEL_SIZE_SCALES[panelSizeIndices[panelIndex]]
        getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).edit()
            .putInt("panel_${panelIndex}_size", panelSizeIndices[panelIndex])
            .apply()
        motionStageView.setPanelSize(panelIndex, panelSizeIndices[panelIndex])
        activePresentation?.setPanelSize(panelIndex, panelSizeIndices[panelIndex])
        activePresentation?.setPanelScale(panelIndex, panelScales[panelIndex])
        updatePanelSizeButtonLabels(panelIndex)
    }

    private fun updatePanelSizeButtonLabels(panelIndex: Int) {
        if (panelIndex !in panelSizeButtons.indices || panelIndex !in panelSizeIndices.indices) return
        panelSizeButtons[panelIndex].forEachIndexed { index, sizeButton ->
            val selected = index == panelSizeIndices[panelIndex]
            sizeButton.text = PANEL_SIZE_LABELS[index] + if (selected) " ✓" else ""
            sizeButton.isSelected = selected
        }
    }

    private fun refreshAppShelf() {
        if (!::appShelfStatusText.isInitialized || !::appShelfContainer.isInitialized) return
        appShelfContainer.removeAllViews()

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installedApps = try {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(launcherIntent, 0)
                .asSequence()
                .mapNotNull { resolved ->
                    val activityInfo = resolved.activityInfo ?: return@mapNotNull null
                    if (activityInfo.packageName == packageName) null else resolved
                }
                .distinctBy { it.activityInfo.packageName }
                .sortedBy { it.loadLabel(packageManager).toString().lowercase(Locale.getDefault()) }
                .toList()
        } catch (error: Exception) {
            Log.e("RokidDIY", "App-Bibliothek konnte nicht gelesen werden", error)
            appShelfStatusText.text = "Android konnte die installierten Apps nicht auflisten."
            return
        }

        if (installedApps.isEmpty()) {
            appShelfStatusText.text = "Keine startbaren Apps gefunden."
            return
        }

        val supportsSecondaryActivities = packageManager.hasSystemFeature(
            PackageManager.FEATURE_ACTIVITIES_ON_SECONDARY_DISPLAYS
        )
        val displayTarget = activeDisplayId != Display.INVALID_DISPLAY && supportsSecondaryActivities
        appShelfStatusText.text = buildString {
            append("${installedApps.size} Apps gefunden.")
            append(
                if (displayTarget) {
                    " Starts auf dem externen Display werden angefragt."
                } else {
                    " Android startet sie auf dem normalen App-Bildschirm."
                }
            )
        }

        val columns = if (resources.configuration.screenWidthDp < 420) 3 else 4
        appShelfContainer.columnCount = columns
        installedApps.forEachIndexed { index, resolveInfo ->
            val label = resolveInfo.loadLabel(packageManager).toString()
            val appPackageName = resolveInfo.activityInfo.packageName
            val launchIntent = packageManager.getLaunchIntentForPackage(appPackageName)
                ?: Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(appPackageName, resolveInfo.activityInfo.name)
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(6), dp(8), dp(6), dp(8))
                background = roundedBackground(Color.rgb(29, 42, 55), dp(16))
                setOnClickListener { launchInstalledApp(launchIntent, label) }
                contentDescription = "$label öffnen"
                addView(ImageView(this@MainActivity).apply {
                    setImageDrawable(resolveInfo.loadIcon(packageManager))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }, LinearLayout.LayoutParams(dp(42), dp(42)))
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 11f
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    setTextColor(WHITE)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(34)).apply { topMargin = dp(4) })
            }
            val tileParams = GridLayout.LayoutParams(
                GridLayout.spec(index / columns),
                GridLayout.spec(index % columns, 1f)
            ).apply {
                width = 0
                height = dp(90)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            appShelfContainer.addView(tile, tileParams)
        }
    }

    private fun launchInstalledApp(intent: Intent, label: String) {
        val targetDisplayId = activeDisplayId
        val canRequestSecondaryDisplay = targetDisplayId != Display.INVALID_DISPLAY

        if (canRequestSecondaryDisplay) {
            try {
                val options = ActivityOptions.makeBasic().setLaunchDisplayId(targetDisplayId)
                startActivity(intent, options.toBundle())
                appShelfStatusText.text = "$label wird auf dem externen Display gestartet. Android kann Zielanzeige und Fenstergröße je nach App und Gerät ändern."
                return
            } catch (_: ActivityNotFoundException) {
                // Retry on the default display below.
            } catch (_: SecurityException) {
                // Retry on the default display below.
            } catch (_: IllegalArgumentException) {
                // Retry on the default display below.
            }
        }

        try {
            startActivity(intent)
            appShelfStatusText.text = "$label wird auf dem normalen App-Bildschirm geöffnet."
        } catch (_: ActivityNotFoundException) {
            appShelfStatusText.text = "$label konnte nicht gestartet werden."
        } catch (_: SecurityException) {
            appShelfStatusText.text = "Android hat den Start von $label blockiert."
        }
    }

    private fun refreshDisplays(openWhenFound: Boolean) {
        val displays = displayManager
            .getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .filter { it.displayId != Display.DEFAULT_DISPLAY && (it.flags and Display.FLAG_PRESENTATION) != 0 }
            .sortedBy { it.displayId }

        if (displays.isEmpty()) {
            statusText.text = "Kein Präsentationsdisplay erkannt"
            displayListText.text = "Verbinde die Brille per USB-C (DisplayPort) und tippe auf „Erneut suchen“."
            closePresentation()
            updatePresentationText()
            return
        }

        statusText.text = if (displays.size == 1) "Präsentationsdisplay erkannt" else "${displays.size} Displays erkannt"
        displayListText.text = displays.joinToString(separator = "\n") { display ->
            val mode = display.mode
            val name = display.name.takeIf { it.isNotBlank() } ?: "Display ${display.displayId}"
            "• $name — ${mode.physicalWidth} × ${mode.physicalHeight} px — ID ${display.displayId}"
        }

        val currentStillAvailable = displays.any { it.displayId == activeDisplayId }
        if (!currentStillAvailable) closePresentation()
        if (openWhenFound && (activePresentation == null || !activePresentation!!.isShowing)) {
            showPresentation(displays.first())
        }
        updatePresentationText()
    }

    private fun pickVideo() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_PICK_VIDEO)
    }

    private fun requestScreenCapture() {
        if (ScreenCaptureSession.isRunning) return
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val permissionIntent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForUserChoice())
        } else {
            manager.createScreenCaptureIntent()
        }
        startActivityForResult(permissionIntent, REQUEST_SCREEN_CAPTURE)
        ScreenCaptureSession.status = "Warte auf Android-Freigabe und App-Auswahl …"
        screenCaptureStatusText.text = ScreenCaptureSession.status
    }

    private fun stopScreenCapture() {
        val intent = Intent(this, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP)
        startService(intent)
    }

    @Deprecated("Use the document picker result API when AndroidX Activity is added")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_SCREEN_CAPTURE) {
            if (resultCode != RESULT_OK || data == null) {
                ScreenCaptureSession.status = "Bildschirmfreigabe abgebrochen."
                screenCaptureStatusText.text = ScreenCaptureSession.status
                return
            }
            val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                action = ScreenCaptureService.ACTION_START
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            ScreenCaptureSession.status = "Android richtet die Bildschirmübertragung ein …"
            screenCaptureStatusText.text = ScreenCaptureSession.status
            return
        }
        if (requestCode != REQUEST_PICK_VIDEO || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        selectedVideoUri = uri
        startMediaPlayback(uri, "Lokale Datei")
    }

    private fun openMediaStream() {
        val value = mediaStreamUrlInput.text.toString().trim()
        val uri = runCatching { Uri.parse(value) }.getOrNull()
        val scheme = uri?.scheme?.lowercase(Locale.ROOT)
        if (uri == null || scheme !in setOf("https", "rtsp") || uri.host.isNullOrBlank()) {
            mediaStatusText.text = "Bitte eine gültige HTTPS- oder RTSP-Adresse eingeben."
            return
        }
        startMediaPlayback(uri, "Netzwerkstream")
    }

    private fun startMediaPlayback(uri: Uri, sourceLabel: String = activeMediaSourceLabel) {
        stopMediaPlayback()
        stopBrowser()
        selectedVideoUri = uri
        activeMediaSourceLabel = sourceLabel
        pendingMediaUri = uri
        mediaPreviewView.visibility = View.VISIBLE
        mediaPlaybackButton.text = "Vorbereiten …"
        mediaStatusText.text = "$activeMediaSourceLabel wird für die 3DoF-Medienfläche vorbereitet …"
        if (mediaPreviewView.isAvailable) {
            mediaPreviewView.surfaceTexture?.let { prepareSpatialVideo(uri, it) }
        }
    }

    private fun prepareSpatialVideo(uri: Uri, surfaceTexture: SurfaceTexture) {
        releaseMediaPlayer()
        val surface = mediaSurface ?: Surface(surfaceTexture).also { mediaSurface = it }
        val player = MediaPlayer()
        mediaPlayer = player
        mediaPrepared = false
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
        )
        player.setOnPreparedListener { preparedPlayer ->
            if (mediaPlayer !== preparedPlayer) return@setOnPreparedListener
            pendingMediaUri = null
            mediaPrepared = true
            val duration = preparedPlayer.duration.coerceAtLeast(0)
            mediaSeekBar.max = duration.coerceAtLeast(1)
            mediaSeekBar.isEnabled = duration > 0
            updateMediaPreviewAspectRatio(preparedPlayer.videoWidth, preparedPlayer.videoHeight)
            preparedPlayer.start()
            mediaPlaybackButton.text = "Pause"
            mediaStatusText.text = "$activeMediaSourceLabel läuft als bewegte 3DoF-Medienfläche."
            copyMediaFrameToSpatialPanel()
            mediaFrameHandler.removeCallbacks(mediaFrameRunnable)
            mediaFrameHandler.postDelayed(mediaFrameRunnable, MEDIA_FRAME_INTERVAL_MS)
        }
        player.setOnVideoSizeChangedListener { changedPlayer, videoWidth, videoHeight ->
            if (mediaPlayer === changedPlayer) updateMediaPreviewAspectRatio(videoWidth, videoHeight)
        }
        player.setOnInfoListener { infoPlayer, what, _ ->
            if (mediaPlayer === infoPlayer) {
                when (what) {
                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> mediaStatusText.text = "$activeMediaSourceLabel puffert …"
                    MediaPlayer.MEDIA_INFO_BUFFERING_END -> if (infoPlayer.isPlaying) {
                        mediaStatusText.text = "$activeMediaSourceLabel läuft als bewegte 3DoF-Medienfläche."
                    }
                }
            }
            false
        }
        player.setOnCompletionListener { completedPlayer ->
            if (mediaPlayer !== completedPlayer) return@setOnCompletionListener
            mediaFrameHandler.removeCallbacks(mediaFrameRunnable)
            copyMediaFrameToSpatialPanel()
            updateMediaProgress(completedPlayer)
            mediaPlaybackButton.text = "Abspielen"
            mediaStatusText.text = "$activeMediaSourceLabel beendet; das letzte Bild bleibt in der Raumfläche stehen."
        }
        player.setOnErrorListener { failedPlayer, _, _ ->
            if (mediaPlayer === failedPlayer) {
                pendingMediaUri = null
                mediaPrepared = false
                mediaFrameHandler.removeCallbacks(mediaFrameRunnable)
                mediaSeekBar.isEnabled = false
                mediaPlaybackButton.text = "Abspielen"
                mediaStatusText.text = "Android kann dieses Videoformat nicht wiedergeben."
            }
            true
        }
        try {
            if (uri.scheme.equals("https", ignoreCase = true) || uri.scheme.equals("rtsp", ignoreCase = true)) {
                player.setDataSource(uri.toString())
            } else {
                player.setDataSource(this, uri)
            }
            player.setSurface(surface)
            player.prepareAsync()
        } catch (_: Exception) {
            pendingMediaUri = null
            releaseMediaPlayer()
            mediaPlaybackButton.text = "Abspielen"
            mediaStatusText.text = "Das Video konnte nicht geöffnet werden. Prüfe Dateizugriff und Format."
        }
    }

    private fun toggleVideoPlayback() {
        val player = mediaPlayer
        if (player == null || !mediaPrepared) {
            val uri = selectedVideoUri
            if (uri != null) startMediaPlayback(uri, activeMediaSourceLabel) else mediaStatusText.text = "Wähle zuerst ein Video aus."
            return
        }
        if (player.isPlaying) {
            player.pause()
            mediaFrameHandler.removeCallbacks(mediaFrameRunnable)
            mediaPlaybackButton.text = "Abspielen"
            mediaStatusText.text = "Video pausiert."
        } else {
            player.start()
            mediaPlaybackButton.text = "Pause"
            mediaStatusText.text = "$activeMediaSourceLabel läuft als bewegte 3DoF-Medienfläche."
            copyMediaFrameToSpatialPanel()
            mediaFrameHandler.removeCallbacks(mediaFrameRunnable)
            mediaFrameHandler.postDelayed(mediaFrameRunnable, MEDIA_FRAME_INTERVAL_MS)
        }
    }

    private fun stopMediaPlayback() {
        pendingMediaUri = null
        mediaFrameHandler.removeCallbacks(mediaFrameRunnable)
        releaseMediaPlayer()
        if (::mediaPlaybackButton.isInitialized) mediaPlaybackButton.text = "Abspielen"
        if (::mediaStatusText.isInitialized) mediaStatusText.text = "Wiedergabe gestoppt."
    }

    private fun releaseMediaPlayer(releaseSurface: Boolean = false) {
        mediaFrameHandler.removeCallbacks(mediaFrameRunnable)
        val player = mediaPlayer
        mediaPlayer = null
        mediaPrepared = false
        player?.apply {
            setOnPreparedListener(null)
            setOnVideoSizeChangedListener(null)
            setOnCompletionListener(null)
            setOnInfoListener(null)
            setOnErrorListener(null)
            runCatching { if (isPlaying) pause() }
            release()
        }
        if (releaseSurface) {
            mediaSurface?.release()
            mediaSurface = null
        }
        if (::mediaSeekBar.isInitialized) {
            mediaSeekBar.isEnabled = false
            mediaSeekBar.progress = 0
        }
        if (::mediaTimeText.isInitialized) mediaTimeText.text = "00:00 / 00:00"
    }

    private fun updateMediaPreviewAspectRatio(videoWidth: Int, videoHeight: Int) {
        if (videoWidth <= 0 || videoHeight <= 0 || !::mediaPreviewView.isInitialized) return
        mediaPreviewView.post {
            val viewWidth = mediaPreviewView.width
            if (viewWidth <= 0) return@post
            val params = mediaPreviewView.layoutParams ?: return@post
            val desiredHeight = (viewWidth.toFloat() * videoHeight / videoWidth).toInt().coerceAtLeast(dp(96))
            if (params.height != desiredHeight) {
                params.height = desiredHeight
                mediaPreviewView.layoutParams = params
            }
        }
    }

    private fun cycleMediaStereoMode() {
        val previousMode = mediaStereoMode
        mediaStereoMode = (mediaStereoMode + 1) % MEDIA_STEREO_MODE_COUNT
        if (previousMode == MEDIA_STEREO_2D && mediaStereoMode != MEDIA_STEREO_2D) {
            stereoPreviewBeforeMedia3d = stereoPreviewEnabled
            setStereoPreview(true)
        } else if (previousMode != MEDIA_STEREO_2D && mediaStereoMode == MEDIA_STEREO_2D) {
            setStereoPreview(stereoPreviewBeforeMedia3d ?: false)
            stereoPreviewBeforeMedia3d = null
        }
        mediaStereoModeButton.text = when (mediaStereoMode) {
            MEDIA_STEREO_HALF_SBS -> "Video: Half-SBS 3D"
            MEDIA_STEREO_FULL_SBS -> "Video: Full-SBS 3D"
            else -> "Video: 2D"
        }
        if (mediaStereoMode != MEDIA_STEREO_2D) {
            mediaStatusText.text = "SBS-Augenbilder getrennt; die Brille muss zusätzlich im SBS-Modus sein."
        } else if (mediaPlayer?.isPlaying == true) {
            mediaStatusText.text = "$activeMediaSourceLabel läuft als bewegte 3DoF-Medienfläche."
        }
        copyMediaFrameToSpatialPanel()
    }

    private fun copyMediaFrameToSpatialPanel() {
        if (!::mediaPreviewView.isInitialized || !mediaPreviewView.isAvailable) return
        val width = mediaPreviewView.width
        val height = mediaPreviewView.height
        if (width <= 0 || height <= 0) return
        val source = mediaCaptureBitmap?.takeIf { !it.isRecycled && it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { mediaCaptureBitmap = it }
        val frame = mediaPreviewView.getBitmap(source) ?: return
        val fullSource = Rect(0, 0, frame.width, frame.height)
        val panel = ensureMediaBitmap(mediaPanelBitmap).also { mediaPanelBitmap = it }
        drawMediaImage(frame, fullSource, panel, horizontalStretch = 1f)

        if (mediaStereoMode == MEDIA_STEREO_2D || frame.width < 2) {
            motionStageView.setPanelBitmap(MEDIA_PANEL_INDEX, panel)
            activePresentation?.setPanelBitmap(MEDIA_PANEL_INDEX, panel)
            return
        }

        val halfWidth = frame.width / 2
        val leftSource = Rect(0, 0, halfWidth, frame.height)
        val rightSource = Rect(frame.width - halfWidth, 0, frame.width, frame.height)
        val horizontalStretch = if (mediaStereoMode == MEDIA_STEREO_HALF_SBS) 2f else 1f
        val left = ensureMediaBitmap(mediaLeftEyeBitmap).also { mediaLeftEyeBitmap = it }
        val right = ensureMediaBitmap(mediaRightEyeBitmap).also { mediaRightEyeBitmap = it }
        drawMediaImage(frame, leftSource, left, horizontalStretch)
        drawMediaImage(frame, rightSource, right, horizontalStretch)
        motionStageView.setStereoPanelBitmaps(MEDIA_PANEL_INDEX, left, right)
        activePresentation?.setPanelStereoBitmaps(MEDIA_PANEL_INDEX, left, right)
    }

    private fun ensureMediaBitmap(current: Bitmap?): Bitmap =
        current?.takeIf { !it.isRecycled && it.width == MEDIA_PANEL_WIDTH && it.height == MEDIA_PANEL_HEIGHT }
            ?: Bitmap.createBitmap(MEDIA_PANEL_WIDTH, MEDIA_PANEL_HEIGHT, Bitmap.Config.ARGB_8888)

    private fun drawMediaImage(source: Bitmap, sourceRect: Rect, destination: Bitmap, horizontalStretch: Float) {
        val canvas = Canvas(destination)
        canvas.drawColor(Color.BLACK)
        val sourceAspect = sourceRect.width().toFloat() * horizontalStretch / sourceRect.height().coerceAtLeast(1)
        val panelAspect = MEDIA_PANEL_WIDTH.toFloat() / MEDIA_PANEL_HEIGHT
        val destinationWidth: Float
        val destinationHeight: Float
        if (sourceAspect >= panelAspect) {
            destinationWidth = MEDIA_PANEL_WIDTH.toFloat()
            destinationHeight = destinationWidth / sourceAspect
        } else {
            destinationHeight = MEDIA_PANEL_HEIGHT.toFloat()
            destinationWidth = destinationHeight * sourceAspect
        }
        val left = (MEDIA_PANEL_WIDTH - destinationWidth) / 2f
        val top = (MEDIA_PANEL_HEIGHT - destinationHeight) / 2f
        canvas.drawBitmap(source, sourceRect, RectF(left, top, left + destinationWidth, top + destinationHeight), mediaBitmapPaint)
    }

    private fun updateMediaProgress(player: MediaPlayer) {
        val duration = player.duration.coerceAtLeast(0)
        val position = player.currentPosition.coerceIn(0, duration.coerceAtLeast(0))
        if (!mediaSeekInProgress) mediaSeekBar.progress = position
        mediaTimeText.text = "${formatMediaTime(position)} / ${formatMediaTime(duration)}"
    }

    private fun formatMediaTime(milliseconds: Int): String {
        val totalSeconds = milliseconds.coerceAtLeast(0) / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        else String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }

    private fun openWebAddress(address: String = webAddressInput.text.toString()) {
        val url = normalizeWebAddress(address)
        if (url == null) {
            webStatusText.text = "Bitte eine HTTPS-Adresse oder einen Suchbegriff eingeben."
            return
        }
        val browser = ensureBrowserView() ?: return
        webAddressInput.setText(url)
        stopMediaPlayback()
        browserViewport.visibility = View.VISIBLE
        browser.visibility = View.VISIBLE
        browserOpen = true
        browser.onResume()
        browser.loadUrl(url)
        webStatusText.text = "Öffne Webseite …"
        if (browserSpatialPreviewEnabled) startBrowserSpatialPreview()
    }

    private fun ensureBrowserView(): WebView? {
        if (::embeddedBrowserView.isInitialized) return embeddedBrowserView
        return try {
            WebView(this).apply {
                visibility = View.GONE
                configureWebView(this) { address -> webAddressInput.setText(address) }
                embeddedBrowserView = this
                browserViewport.addView(
                    this,
                    FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
                )
            }
        } catch (error: Exception) {
            Log.e("RokidDIY", "WebView konnte nicht gestartet werden", error)
            webStatusText.text = "Android-WebView konnte nicht gestartet werden: ${error.message ?: error.javaClass.simpleName}"
            null
        }
    }

    private fun normalizeWebAddress(input: String): String? {
        val value = input.trim()
        if (value.isEmpty()) return null
        val lower = value.lowercase(Locale.ROOT)
        if (lower.startsWith("http://") || (lower.contains("://") && !lower.startsWith("https://"))) return null
        val url = when {
            lower.startsWith("https://") -> value
            value.any { it.isWhitespace() } || '.' !in value ->
                Uri.parse("https://duckduckgo.com/").buildUpon().appendQueryParameter("q", value).build().toString()
            else -> "https://$value"
        }
        val parsed = Uri.parse(url)
        return url.takeIf { parsed.scheme.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank() }
    }

    private fun configureWebView(webView: WebView, onAddressChanged: (String) -> Unit) {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
        }
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean =
                !request.url.scheme.equals("https", ignoreCase = true)

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                url?.let {
                    onAddressChanged(it)
                    webStatusText.text = "Lade Webseite …"
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                webStatusText.text = "Webseite geladen."
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: android.webkit.WebResourceError?
            ) {
                if (request?.isForMainFrame == true) webStatusText.text = "Webseite konnte nicht geladen werden."
            }
        }
    }

    private fun toggleBrowserSpatialPreview() {
        if (!browserOpen) {
            webStatusText.text = "Öffne zuerst eine Webseite."
            return
        }
        browserSpatialPreviewEnabled = !browserSpatialPreviewEnabled
        browserSnapshotButton.text = if (browserSpatialPreviewEnabled) {
            "3DoF-Webseitenfläche stoppen"
        } else {
            "3DoF-Webseitenfläche starten"
        }
        if (browserSpatialPreviewEnabled) {
            webStatusText.text = "3DoF-Webseitenfläche wird laufend aktualisiert."
            startBrowserSpatialPreview()
        } else {
            browserSnapshotHandler.removeCallbacks(browserSnapshotRunnable)
            webStatusText.text = "3DoF-Webseitenfläche pausiert; letztes Bild bleibt stehen."
        }
    }

    private fun startBrowserSpatialPreview() {
        browserSnapshotHandler.removeCallbacks(browserSnapshotRunnable)
        if (!browserOpen || !browserSpatialPreviewEnabled) return
        updateBrowserSpatialSnapshot()
        browserSnapshotHandler.postDelayed(browserSnapshotRunnable, BROWSER_REFRESH_INTERVAL_MS)
    }

    private fun updateBrowserSpatialSnapshot() {
        val source = embeddedBrowserView
        if (source.width <= 0 || source.height <= 0) {
            webStatusText.text = "Öffne zuerst eine Webseite, bevor du sie als Raumkarte übernimmst."
            return
        }

        val bitmap = browserPanelBitmap ?: Bitmap.createBitmap(
            BROWSER_PANEL_WIDTH,
            BROWSER_PANEL_HEIGHT,
            Bitmap.Config.ARGB_8888
        ).also { browserPanelBitmap = it }
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.rgb(12, 21, 32))
            val scale = minOf(
                BROWSER_PANEL_WIDTH.toFloat() / source.width,
                BROWSER_PANEL_HEIGHT.toFloat() / source.height
            )
            val left = (BROWSER_PANEL_WIDTH - source.width * scale) / 2f
            val top = (BROWSER_PANEL_HEIGHT - source.height * scale) / 2f
            canvas.translate(left, top)
            canvas.scale(scale, scale)
            source.draw(canvas)
        } catch (_: RuntimeException) {
            webStatusText.text = "Android konnte den Browserinhalt gerade nicht abbilden."
            return
        }

        motionStageView.setPanelBitmap(BROWSER_PANEL_INDEX, bitmap)
        activePresentation?.setPanelBitmap(BROWSER_PANEL_INDEX, bitmap)
    }

    private fun stopBrowser() {
        browserSnapshotHandler.removeCallbacks(browserSnapshotRunnable)
        browserSpatialPreviewEnabled = false
        browserOpen = false
        if (::embeddedBrowserView.isInitialized) {
            embeddedBrowserView.stopLoading()
            embeddedBrowserView.visibility = View.GONE
        }
        if (::browserViewport.isInitialized) browserViewport.visibility = View.GONE
        if (::browserSnapshotButton.isInitialized) browserSnapshotButton.text = "3DoF-Webseitenfläche starten"
        if (::webStatusText.isInitialized) webStatusText.text = "Browser geschlossen."
    }

    override fun onDestroy() {
        browserSnapshotHandler.removeCallbacksAndMessages(null)
        mediaFrameHandler.removeCallbacksAndMessages(null)
        screenCaptureHandler.removeCallbacksAndMessages(null)
        closePresentation()
        pendingMediaUri = null
        releaseMediaPlayer(releaseSurface = true)
        if (::embeddedBrowserView.isInitialized) {
            (embeddedBrowserView.parent as? ViewGroup)?.removeView(embeddedBrowserView)
            embeddedBrowserView.destroy()
        }
        listOfNotNull(mediaCaptureBitmap, mediaPanelBitmap, mediaLeftEyeBitmap, mediaRightEyeBitmap).forEach { bitmap ->
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        mediaCaptureBitmap = null
        mediaPanelBitmap = null
        mediaLeftEyeBitmap = null
        mediaRightEyeBitmap = null
        browserPanelBitmap?.recycle()
        browserPanelBitmap = null
        super.onDestroy()
    }

    private fun showPresentation(display: Display) {
        closePresentation()
        val presentation = RokidTestPresentation(this, display)
        try {
            presentation.show()
            presentation.setPose(currentPose)
            presentation.setLaserPointer(laserPointerEnabled, laserPointerPose)
            presentation.setBrightness(displayBrightnessPercent)
            presentation.setStereoPreview(stereoPreviewEnabled)
            presentation.setIpdMillimeters(ipdMillimeters)
            panelSizeIndices.forEachIndexed { index, sizeIndex -> presentation.setPanelSize(index, sizeIndex) }
            panelVisible.indices.forEach { presentation.setPanelVisible(it, panelVisible[it]) }
            presentation.setFullscreenPanel(fullscreenPanelIndex)
            panelHorizontalOffsets.indices.forEach { index ->
                presentation.setPanelTransform(index, panelHorizontalOffsets[index], panelVerticalOffsets[index], panelDepthOffsets[index], panelScales[index])
            }
            ScreenCaptureSession.latestFrame
                ?.takeIf { ScreenCaptureSession.isRunning && ScreenCaptureSession.capturedContentVisible }
                ?.let { presentation.setPanelBitmap(DESKTOP_PANEL_INDEX, it) }
            browserPanelBitmap?.let { presentation.setPanelBitmap(BROWSER_PANEL_INDEX, it) }
            mediaPanelBitmap?.let { presentation.setPanelBitmap(MEDIA_PANEL_INDEX, it) }
            if (mediaStereoMode != MEDIA_STEREO_2D) {
                val left = mediaLeftEyeBitmap
                val right = mediaRightEyeBitmap
                if (left != null && right != null) presentation.setPanelStereoBitmaps(MEDIA_PANEL_INDEX, left, right)
            }
            activePresentation = presentation
            activeDisplayId = display.displayId
            presentationText.text = "Testfläche läuft auf ${display.name.ifBlank { "Display ${display.displayId}" }}."
        } catch (_: WindowManager.InvalidDisplayException) {
            presentation.dismiss()
            presentationText.text = "Das Display wurde getrennt, bevor der Testbildschirm starten konnte."
        }
    }

    private fun closePresentation() {
        activePresentation?.let { presentation ->
            if (presentation.isShowing) presentation.dismiss()
        }
        activePresentation = null
        activeDisplayId = Display.INVALID_DISPLAY
    }

    private fun updatePresentationText() {
        if (activePresentation == null && ::presentationText.isInitialized) {
            presentationText.text = "Warte auf ein geeignetes externes Display."
        }
    }

    private fun toggleMotionTracking() {
        if (motionEnabled) {
            motionEnabled = false
            max2PoseTracker.stop()
            phonePoseTracker.stop()
            clearGlassesModeState()
            activePoseSource = null
            motionButton.text = "Bewegung starten"
            motionStatusText.text = "Bewegungstest pausiert. Die Flächen bleiben in der zuletzt gemessenen Lage."
            return
        }
        motionEnabled = true
        startMotionTracking()
    }

    private fun beginMax2GyroCalibration() {
        if (max2PoseTracker.isRunning) {
            max2PoseTracker.beginGyroCalibration()
            motionStatusText.text = "Lege die Max 2 ruhig ab. Die Kalibrierung zählt sechs Sekunden erkannte Ruhe."
            return
        }

        pendingGyroCalibration = true
        motionStatusText.text = "Suche die Max 2. Bestätige danach den USB-Zugriff und lege die Brille ruhig ab."
        startMotionTracking()
    }

    private fun startMotionTracking() {
        motionEnabled = true
        spatialPoseStabilizer.reset(HeadPose(), SystemClock.elapsedRealtimeNanos())
        phonePoseTracker.stop()
        activePoseSource = null
        val attempt = max2PoseTracker.startWithStatus(::onPoseChanged, ::onMax2StatusChanged)
        when (attempt) {
            Max2UsbPoseTracker.Attempt.STARTED -> onMax2StatusChanged(
                Max2UsbPoseTracker.Status("Max 2 erkannt · USB-IMU aktiv. Beschleunigung und Gyro werden fusioniert; Achsenprüfung offen.", running = true)
            )
            Max2UsbPoseTracker.Attempt.PERMISSION_PENDING -> {
                activePoseSource = null
                motionButton.text = "Bewegung stoppen"
                motionStatusText.text = "Max 2 gefunden · Bitte die USB-Freigabe auf dem Handy bestätigen."
            }
            Max2UsbPoseTracker.Attempt.DEVICE_NOT_FOUND -> {
                pendingGyroCalibration = false
                pendingGlassesSbsMode = null
                if (::glassesModeStatusText.isInitialized) glassesModeStatusText.text = "Keine Max 2 gefunden; der Brillenmodus wurde nicht geändert."
                startPhoneFallback("Keine Max 2 per USB gefunden · Handy-Sensor als Vorschau aktiv.")
            }
            Max2UsbPoseTracker.Attempt.FAILED -> {
                pendingGyroCalibration = false
                pendingGlassesSbsMode = null
                if (::glassesModeStatusText.isInitialized) glassesModeStatusText.text = "Max-2-USB-Zugriff fehlgeschlagen; der Brillenmodus wurde nicht geändert."
                startPhoneFallback("Max-2-USB-Zugriff fehlgeschlagen · Handy-Sensor als Vorschau aktiv.")
            }
        }
    }

    private fun onMax2StatusChanged(status: Max2UsbPoseTracker.Status) {
        if (!::motionStatusText.isInitialized || !motionEnabled) return
        when {
            status.running -> {
                activePoseSource = max2PoseTracker
                motionSourceLabel = "Max-2-IMU"
                motionButton.text = "Bewegung stoppen"
                motionStatusText.text = status.message
                if (pendingGyroCalibration) {
                    pendingGyroCalibration = false
                    max2PoseTracker.beginGyroCalibration()
                    motionStatusText.text = "Lege die Max 2 ruhig ab. Die Kalibrierung zählt sechs Sekunden erkannte Ruhe."
                }
                pendingGlassesSbsMode?.let { target ->
                    pendingGlassesSbsMode = null
                    requestGlassesSbsMode(target)
                }
            }
            status.pending -> {
                activePoseSource = null
                motionButton.text = "Bewegung stoppen"
                motionStatusText.text = status.message
            }
            status.permissionDenied || status.failed -> {
                pendingGyroCalibration = false
                pendingGlassesSbsMode = null
                if (glassesSbsModeActive) clearGlassesModeState()
                if (::glassesModeStatusText.isInitialized) glassesModeStatusText.text = status.message
                startPhoneFallback("${status.message}\nHandy-Sensor als Vorschau aktiv.")
            }
        }
    }

    private fun startPhoneFallback(reason: String) {
        if (activePoseSource === phonePoseTracker && phonePoseTracker.isRunning) {
            motionStatusText.text = "$reason\nNeige oder drehe das Handy."
            return
        }
        max2PoseTracker.stop()
        spatialPoseStabilizer.reset(HeadPose(), SystemClock.elapsedRealtimeNanos())
        if (glassesSbsModeActive) clearGlassesModeState()
        activePoseSource = phonePoseTracker
        motionSourceLabel = "Handy-Sensor"
        val started = phonePoseTracker.start(::onPoseChanged)
        if (!started) {
            motionEnabled = false
            activePoseSource = null
            motionButton.text = "Bewegung starten"
            motionStatusText.text = "$reason\nKein kompatibler Handy-Drehbewegungssensor gefunden."
            return
        }
        motionEnabled = true
        motionButton.text = "Bewegung stoppen"
        motionStatusText.text = "$reason\nNeige oder drehe das Handy."
    }

    private fun recenterMotion() {
        max2PoseTracker.recenter()
        phonePoseTracker.recenter()
        spatialPoseStabilizer.reset(HeadPose(), SystemClock.elapsedRealtimeNanos())
        motionStageView.setPose(HeadPose())
        activePresentation?.setPose(HeadPose())
        currentPose = HeadPose()
        if (motionEnabled) motionStatusText.text = "Mitte neu gesetzt · Dreh das Handy, um die Flächen zu bewegen."
    }

    private fun toggleStereoPreview() {
        setStereoPreview(!stereoPreviewEnabled)
    }

    private fun toggleLaserPointer() {
        if (laserPointerEnabled) {
            laserPointerEnabled = false
            laserPointerTracker.stop()
            motionStageView.setLaserPointer(false, laserPointerPose)
            activePresentation?.setLaserPointer(false, laserPointerPose)
            laserPointerButton.text = "Handy-Laserpointer: aus"
            return
        }
        if (!startLaserPointerTracking()) {
            motionStatusText.text = "Der Handy-Drehsensor ist für den Laserpointer nicht verfügbar."
            return
        }
        laserPointerEnabled = true
        motionStageView.setLaserPointer(true, laserPointerPose)
        activePresentation?.setLaserPointer(true, laserPointerPose)
        laserPointerButton.text = "Handy-Laserpointer: an"
        motionStatusText.text = "Bewege das Handy wie einen Zeiger. Ziehen oder Zwei-Finger-Zoom geht direkt auf der Vorschau."
    }

    private fun startLaserPointerTracking(): Boolean {
        val started = laserPointerTracker.start { pose ->
            laserPointerPose = pose
            if (::motionStageView.isInitialized) motionStageView.setLaserPointer(laserPointerEnabled, pose)
            activePresentation?.setLaserPointer(laserPointerEnabled, pose)
        }
        if (started && ::laserPointerButton.isInitialized && laserPointerEnabled) laserPointerButton.text = "Handy-Laserpointer: an"
        return started
    }

    private fun setStereoPreview(enabled: Boolean) {
        stereoPreviewEnabled = enabled
        motionStageView.setStereoPreview(enabled)
        activePresentation?.setStereoPreview(enabled)
        stereoPreviewButton.text = if (stereoPreviewEnabled) "SBS-Vorschau ausschalten" else "SBS-Vorschau aktivieren"
    }

    private fun toggleSportMode() {
        sportModeEnabled = !sportModeEnabled
        spatialPoseStabilizer.reset(currentPose, SystemClock.elapsedRealtimeNanos())
        sportModeButton.text = if (sportModeEnabled) {
            "Sport-/Wackelfilter: an"
        } else {
            "Sport-/Wackelfilter: aus"
        }
    }

    private fun setIpdMillimeters(value: Int) {
        ipdMillimeters = value.coerceIn(
            SpatialStageView.MIN_IPD_MILLIMETERS,
            SpatialStageView.MAX_IPD_MILLIMETERS
        )
        getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).edit().putInt("ipd_mm", ipdMillimeters).apply()
        ipdValueText.text = "Virtueller Augenabstand: $ipdMillimeters mm"
        motionStageView.setIpdMillimeters(ipdMillimeters)
        activePresentation?.setIpdMillimeters(ipdMillimeters)
    }

    private fun setDisplayBrightness(value: Int) {
        displayBrightnessPercent = value.coerceIn(15, 100)
        if (::brightnessValueText.isInitialized) brightnessValueText.text = "Virtuelle Helligkeit: $displayBrightnessPercent %"
        getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE).edit()
            .putInt("display_brightness", displayBrightnessPercent)
            .apply()
        activePresentation?.setBrightness(displayBrightnessPercent)
    }

    private fun toggleGlassesSbsMode() {
        if (pendingGlassesSbsMode != null) {
            glassesModeStatusText.text = "Warte auf die USB-Freigabe der Max 2."
            return
        }
        val target = !glassesSbsModeActive
        if (max2PoseTracker.isRunning) {
            requestGlassesSbsMode(target)
            return
        }
        pendingGlassesSbsMode = target
        glassesModeStatusText.text = "Suche die Max 2 und frage Android nach USB-Zugriff."
        if (!motionEnabled || activePoseSource !== max2PoseTracker) startMotionTracking()
    }

    private fun requestGlassesSbsMode(enabled: Boolean) {
        glassesModeStatusText.text = if (enabled) {
            "Fordere SBS 1200p/60 an und prüfe die Rückmeldung der Brille …"
        } else {
            "Stelle den vorherigen Brillenmodus wieder her …"
        }
        max2PoseTracker.setSbsMode(enabled) { result ->
            if (result.success) {
                glassesSbsModeActive = enabled
                glassesModeButton.text = if (enabled) "Vorherigen Modus wiederherstellen" else "Brille auf SBS umschalten"
                glassesModeStatusText.text = result.message
                setStereoPreview(enabled)
            } else {
                glassesModeStatusText.text = result.message
            }
        }
    }

    private fun clearGlassesModeState() {
        glassesSbsModeActive = false
        pendingGlassesSbsMode = null
        if (::glassesModeButton.isInitialized) glassesModeButton.text = "Brille auf SBS umschalten"
        if (::glassesModeStatusText.isInitialized) {
            glassesModeStatusText.text = "Brillenmodus wurde beendet; RokidDIY hat versucht, den vorherigen Modus wiederherzustellen."
        }
        if (stereoPreviewEnabled && ::stereoPreviewButton.isInitialized) setStereoPreview(false)
    }

    private fun onPoseChanged(rawPose: HeadPose) {
        val nowNs = SystemClock.elapsedRealtimeNanos()
        val pose = if (sportModeEnabled) {
            spatialPoseStabilizer.update(rawPose, nowNs)
        } else {
            spatialPoseStabilizer.reset(rawPose, nowNs)
            rawPose
        }
        currentPose = pose
        motionStageView.setPose(pose)
        activePresentation?.setPose(pose)
        val calibration = max2PoseTracker.calibrationStatus
        if (activePoseSource === max2PoseTracker && calibration.active) {
            motionStatusText.text = if (calibration.stationary) {
                "Gyro-Kalibrierung läuft · noch ${calibration.remainingSeconds}s ruhig halten."
            } else {
                "Kalibrierung wartet auf erkannte Ruhe · Brille ruhig ablegen (${calibration.remainingSeconds}s verbleibend)."
            }
            return
        }
        motionStatusText.text = String.format(
            Locale.getDefault(),
            "$motionSourceLabel aktiv\nYaw %+.1f°   Pitch %+.1f°   Roll %+.1f°",
            pose.yawDegrees,
            pose.pitchDegrees,
            pose.rollDegrees
        )
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedBackground(PANEL, dp(18))
        setPadding(dp(18), dp(18), dp(18), dp(18))
    }

    private fun text(value: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
        text = value
        textSize = sizeSp
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER_VERTICAL
        includeFontPadding = true
    }

    private fun button(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        setOnClickListener { action() }
    }

    private fun verticalParams(top: Int = 0, bottom: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            if (top != 0 || bottom != 0) setMargins(0, dp(top), 0, dp(bottom))
        }

    private fun roundedBackground(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val PREFERENCES_NAME = "rokid_station_settings"
        private const val REQUEST_PICK_VIDEO = 4205
        private const val REQUEST_SCREEN_CAPTURE = 4215
        private const val DESKTOP_PANEL_INDEX = 0
        private const val BROWSER_PANEL_INDEX = 1
        private const val MEDIA_PANEL_INDEX = 2
        private const val BROWSER_PANEL_WIDTH = 640
        private const val BROWSER_PANEL_HEIGHT = 420
        private const val MEDIA_PANEL_WIDTH = 640
        private const val MEDIA_PANEL_HEIGHT = 420
        private const val BROWSER_REFRESH_INTERVAL_MS = 500L
        private const val MEDIA_FRAME_INTERVAL_MS = 100L
        private const val SCREEN_CAPTURE_REFRESH_INTERVAL_MS = 160L
        private const val MEDIA_STEREO_2D = 0
        private const val MEDIA_STEREO_HALF_SBS = 1
        private const val MEDIA_STEREO_FULL_SBS = 2
        private const val MEDIA_STEREO_MODE_COUNT = 3
        private val PANEL_SIZE_LABELS = listOf("Schmal", "Normal", "Breit")
        private val PANEL_SIZE_SCALES = floatArrayOf(0.75f, 1f, 1.35f)
        private val WHITE = Color.rgb(240, 245, 249)
        private val MUTED = Color.rgb(166, 181, 193)
        private val MINT = Color.rgb(116, 224, 195)
        private val PANEL = Color.rgb(21, 31, 43)
    }
}
