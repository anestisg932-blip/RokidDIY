package com.rokiddiy.app

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.VideoView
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
    private lateinit var stereoPreviewButton: Button
    private lateinit var glassesModeButton: Button
    private lateinit var glassesModeStatusText: TextView
    private lateinit var mediaStatusText: TextView
    private lateinit var mediaPlaybackButton: Button
    private lateinit var webAddressInput: EditText
    private lateinit var webStatusText: TextView
    private lateinit var phonePoseTracker: PhonePoseTracker
    private lateinit var max2PoseTracker: Max2UsbPoseTracker

    private var activePresentation: RokidTestPresentation? = null
    private var activeDisplayId: Int = Display.INVALID_DISPLAY
    private var listenerRegistered = false
    private var motionEnabled = false
    private var stereoPreviewEnabled = false
    private var glassesSbsModeActive = false
    private var pendingGlassesSbsMode: Boolean? = null
    private var selectedVideoUri: Uri? = null
    private var activeVideoView: VideoView? = null
    private var mediaDialog: Dialog? = null
    private var mediaPresentation: RokidVideoPresentation? = null
    private var activeWebView: WebView? = null
    private var browserDialog: Dialog? = null
    private var browserPresentation: RokidBrowserPresentation? = null
    private var phoneBrowserAddressInput: EditText? = null
    private var browserPanelBitmap: Bitmap? = null
    private var activePoseSource: HeadPoseSource? = null
    private var motionSourceLabel = "Handy-Sensor"
    private var currentPose = HeadPose()

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshDisplays(openWhenFound = true)
        override fun onDisplayChanged(displayId: Int) = refreshDisplays(openWhenFound = true)
        override fun onDisplayRemoved(displayId: Int) = refreshDisplays(openWhenFound = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        phonePoseTracker = PhonePoseTracker(this)
        max2PoseTracker = Max2UsbPoseTracker(this)
        setContentView(createScreen())
    }

    override fun onStart() {
        super.onStart()
        if (!listenerRegistered) {
            displayManager.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
            listenerRegistered = true
        }
        if (motionEnabled && activePoseSource?.isRunning != true) startMotionTracking()
        refreshDisplays(openWhenFound = true)
    }

    override fun onStop() {
        if (listenerRegistered) {
            displayManager.unregisterDisplayListener(displayListener)
            listenerRegistered = false
        }
        max2PoseTracker.stop()
        phonePoseTracker.stop()
        clearGlassesModeState()
        activePoseSource = null
        stopMediaPlayback(restoreSpatialPresentation = false)
        stopBrowser(restoreSpatialPresentation = false)
        closePresentation()
        super.onStop()
    }

    private fun createScreen(): View {
        val scrollView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(11, 17, 24))
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    insets.getInsets(WindowInsets.Type.systemBars())
                } else {
                    null
                }
                val horizontal = dp(22)
                val top = dp(28)
                val bottom = dp(28)
                if (bars != null) {
                    view.setPadding(horizontal + bars.left, top + bars.top, horizontal + bars.right, bottom + bars.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    view.setPadding(
                        horizontal + insets.systemWindowInsetLeft,
                        top + insets.systemWindowInsetTop,
                        horizontal + insets.systemWindowInsetRight,
                        bottom + insets.systemWindowInsetBottom
                    )
                }
                insets
            }
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        scrollView.addView(content, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))

        content.addView(text("ROKID DIY", 14f, MINT, bold = true), verticalParams(bottom = 10))
        content.addView(text("Spatial-Preview", 34f, WHITE, bold = true), verticalParams(bottom = 8))
        content.addView(
            text("v0.7 · 3DoF, SBS, Browser und Medien", 16f, MUTED),
            verticalParams(bottom = 26)
        )

        val statusCard = card()
        statusText = text("Suche nach Präsentationsdisplays …", 20f, WHITE, bold = true)
        displayListText = text("", 15f, MUTED)
        statusCard.addView(statusText, verticalParams(bottom = 12))
        statusCard.addView(displayListText, verticalParams())
        content.addView(statusCard, verticalParams(bottom = 18))

        val motionCard = card()
        motionCard.addView(text("BEWEGUNG · 3DoF-VORSCHAU", 12f, MINT, bold = true), verticalParams(bottom = 8))
        motionStatusText = text("Starte den Test. RokidDIY sucht zuerst die Max-2-IMU und nutzt sonst den Handy-Sensor.", 15f, WHITE)
        motionCard.addView(motionStatusText, verticalParams(bottom = 10))
        motionStageView = SpatialStageView(this)
        motionCard.addView(motionStageView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(220)))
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
        motionCard.addView(
            text("Zeigt getrennte Bilder für linkes und rechtes Auge. Die Vorschau schaltet die Brille nicht in den SBS-Modus.", 13f, MUTED),
            verticalParams(top = 4)
        )
        glassesModeButton = button("Brille auf SBS umschalten") { toggleGlassesSbsMode() }
        motionCard.addView(glassesModeButton, verticalParams(top = 12))
        glassesModeStatusText = text("Zum Umschalten muss die Max 2 verbunden sein.", 13f, MUTED)
        motionCard.addView(glassesModeStatusText, verticalParams(top = 4))
        content.addView(motionCard, verticalParams(bottom = 18))

        val mediaCard = card()
        mediaCard.addView(text("LOKALE MEDIEN", 12f, MINT, bold = true), verticalParams(bottom = 8))
        mediaCard.addView(
            text("Wähle ein Video vom Handy. Mit externer Anzeige läuft es dort; ohne Brille öffnet sich die Vorschau auf dem Handy. Das Video ist zunächst Vollbild ohne 3DoF-Verankerung. Für 3D muss die Datei bereits Half-SBS oder Full-SBS enthalten.", 14f, MUTED),
            verticalParams(bottom = 10)
        )
        mediaStatusText = text("Noch kein Video ausgewählt.", 14f, WHITE)
        mediaCard.addView(mediaStatusText, verticalParams(bottom = 8))
        mediaCard.addView(button("Video auswählen") { pickVideo() }, verticalParams())
        val mediaActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        mediaPlaybackButton = button("Abspielen") { toggleVideoPlayback() }
        mediaActions.addView(mediaPlaybackButton, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginEnd = dp(7) })
        mediaActions.addView(button("Wiedergabe stoppen") { stopMediaPlayback() }, LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginStart = dp(7) })
        mediaCard.addView(mediaActions, verticalParams(top = 8))
        content.addView(mediaCard, verticalParams(bottom = 18))

        val browserCard = card()
        browserCard.addView(text("BROWSER", 12f, MINT, bold = true), verticalParams(bottom = 8))
        browserCard.addView(
            text("Öffnet normale HTTPS-Webseiten im RokidDIY-Browser. VR-WebXR, DRM-Streaming und ein frei schwebendes 3DoF-Browserfenster sind noch nicht enthalten.", 14f, MUTED),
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
        browserCard.addView(
            button("Webseite als räumliche Momentaufnahme übernehmen") { captureWebPageAsSpatialCard() },
            verticalParams(top = 6)
        )
        val browserNavRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        browserNavRow.addView(button("Zurück") { activeWebView?.takeIf { it.canGoBack() }?.goBack() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(7) })
        browserNavRow.addView(button("Neu laden") { activeWebView?.reload() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(7) })
        browserCard.addView(browserNavRow, verticalParams(top = 4))
        webStatusText = text("Noch keine Webseite geöffnet.", 13f, MUTED)
        browserCard.addView(webStatusText, verticalParams(top = 5))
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
            text("Die Max-2-Auswertung integriert derzeit nur die Gyroskopwerte. Dadurch kann die Richtung mit der Zeit wegdriften; Achsen, Anzeigemodus und Kalibrierung müssen mit einer echten Brille geprüft werden. Die Vorschau ist noch kein vollständiger Station-2-Ersatz.", 13f, MUTED),
            verticalParams(top = 2, bottom = 8)
        )

        return scrollView
    }

    private fun refreshDisplays(openWhenFound: Boolean) {
        val displays = displayManager
            .getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .filter { it.displayId != Display.DEFAULT_DISPLAY && (it.flags and Display.FLAG_PRESENTATION) != 0 }
            .sortedBy { it.displayId }

        val mediaTargetId = mediaPresentation?.targetDisplayId
        if (mediaTargetId != null && displays.none { it.displayId == mediaTargetId }) {
            stopMediaPlayback(restoreSpatialPresentation = false)
        }
        val browserTargetId = browserPresentation?.targetDisplayId
        if (browserTargetId != null && displays.none { it.displayId == browserTargetId }) {
            stopBrowser(restoreSpatialPresentation = false)
        }

        if (displays.isEmpty()) {
            if (mediaPresentation != null) stopMediaPlayback(restoreSpatialPresentation = false)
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
        if (mediaPresentation != null) {
            statusText.text = "Video läuft auf der externen Anzeige"
            updatePresentationText()
            return
        }
        if (browserPresentation != null) {
            statusText.text = "Browser läuft auf der externen Anzeige"
            updatePresentationText()
            return
        }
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

    @Deprecated("Use the document picker result API when AndroidX Activity is added")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_PICK_VIDEO || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        selectedVideoUri = uri
        startMediaPlayback(uri)
    }

    private fun startMediaPlayback(uri: Uri) {
        stopMediaPlayback(restoreSpatialPresentation = false)
        stopBrowser(restoreSpatialPresentation = false)
        val display = displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.displayId != Display.DEFAULT_DISPLAY && (it.flags and Display.FLAG_PRESENTATION) != 0 }
        if (display != null) {
            closePresentation()
            val presentation = RokidVideoPresentation(
                this,
                display,
                uri,
                onPrepared = {
                    mediaStatusText.text = "Video läuft auf ${display.name.ifBlank { "der externen Anzeige" }}."
                    mediaPlaybackButton.text = "Pause"
                },
                onCompleted = { mediaStatusText.text = "Video beendet."; mediaPlaybackButton.text = "Abspielen" },
                onError = { message -> mediaStatusText.text = message; mediaPlaybackButton.text = "Abspielen" }
            )
            try {
                presentation.show()
                mediaPresentation = presentation
                activeVideoView = presentation.videoView
                mediaStatusText.text = "Öffne Video auf ${display.name.ifBlank { "der externen Anzeige" }} …"
            } catch (_: WindowManager.InvalidDisplayException) {
                presentation.dismiss()
                mediaStatusText.text = "Das externe Display wurde getrennt. Das Video öffnet sich auf dem Handy."
                showPhoneVideo(uri)
            }
            return
        }
        showPhoneVideo(uri)
    }

    private fun showPhoneVideo(uri: Uri) {
        val videoView = VideoView(this)
        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.setContentView(videoView)
        val controller = android.widget.MediaController(this)
        controller.setAnchorView(videoView)
        videoView.setMediaController(controller)
        videoView.setOnPreparedListener { player ->
            player.start()
            mediaStatusText.text = "Video läuft auf dem Handy."
            mediaPlaybackButton.text = "Pause"
        }
        videoView.setOnCompletionListener {
            mediaStatusText.text = "Video beendet."
            mediaPlaybackButton.text = "Abspielen"
        }
        videoView.setOnErrorListener { _, _, _ ->
            mediaStatusText.text = "Android kann dieses Videoformat nicht wiedergeben."
            mediaPlaybackButton.text = "Abspielen"
            true
        }
        videoView.setVideoURI(uri)
        dialog.setOnDismissListener {
            if (mediaDialog === dialog) {
                videoView.stopPlayback()
                mediaDialog = null
                activeVideoView = null
                mediaStatusText.text = "Videovorschau geschlossen."
                mediaPlaybackButton.text = "Abspielen"
            }
        }
        mediaDialog = dialog
        activeVideoView = videoView
        dialog.show()
        dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        mediaStatusText.text = "Öffne Video auf dem Handy …"
    }

    private fun toggleVideoPlayback() {
        val video = activeVideoView
        if (video == null) {
            val uri = selectedVideoUri
            if (uri != null) startMediaPlayback(uri) else mediaStatusText.text = "Wähle zuerst ein Video aus."
            return
        }
        if (video.isPlaying) {
            video.pause()
            mediaPlaybackButton.text = "Abspielen"
            mediaStatusText.text = "Video pausiert."
        } else {
            video.start()
            mediaPlaybackButton.text = "Pause"
            mediaStatusText.text = "Video läuft."
        }
    }

    private fun stopMediaPlayback(restoreSpatialPresentation: Boolean = true) {
        val hadExternalPresentation = mediaPresentation != null
        activeVideoView?.stopPlayback()
        mediaPresentation?.dismiss()
        mediaPresentation = null
        mediaDialog?.dismiss()
        mediaDialog = null
        activeVideoView = null
        if (::mediaPlaybackButton.isInitialized) mediaPlaybackButton.text = "Abspielen"
        if (::mediaStatusText.isInitialized) mediaStatusText.text = "Wiedergabe gestoppt."
        if (restoreSpatialPresentation && hadExternalPresentation && !isFinishing) {
            refreshDisplays(openWhenFound = true)
        }
    }

    private fun openWebAddress(address: String = webAddressInput.text.toString()) {
        val url = normalizeWebAddress(address)
        if (url == null) {
            webStatusText.text = "Bitte eine HTTPS-Adresse oder einen Suchbegriff eingeben."
            return
        }
        webAddressInput.setText(url)
        val current = activeWebView
        if (current != null) {
            current.loadUrl(url)
            return
        }
        startBrowser(url)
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

    private fun startBrowser(url: String) {
        stopMediaPlayback(restoreSpatialPresentation = false)
        stopBrowser(restoreSpatialPresentation = false)
        val display = displayManager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.displayId != Display.DEFAULT_DISPLAY && (it.flags and Display.FLAG_PRESENTATION) != 0 }
        if (display != null) {
            closePresentation()
            val presentation = RokidBrowserPresentation(
                this,
                display,
                url,
                onAddressChanged = { address -> webAddressInput.setText(address) },
                onStatusChanged = { status -> webStatusText.text = status }
            )
            try {
                presentation.show()
                browserPresentation = presentation
                activeWebView = presentation.webView
                webStatusText.text = "Öffne Webseite auf ${display.name.ifBlank { "der externen Anzeige" }} …"
            } catch (_: WindowManager.InvalidDisplayException) {
                presentation.releaseWebView()
                presentation.dismiss()
                showPhoneBrowser(url)
            }
            return
        }
        showPhoneBrowser(url)
    }

    private fun showPhoneBrowser(url: String) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 13, 19))
            setPadding(dp(10), dp(12), dp(10), dp(10))
        }
        val addressRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val address = EditText(this).apply {
            isSingleLine = true
            hint = "HTTPS-Adresse oder Suche"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setText(url)
            setOnEditorActionListener { view, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) { openWebAddress(view.text.toString()); true } else false
            }
        }
        phoneBrowserAddressInput = address
        addressRow.addView(address, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(6) })
        addressRow.addView(button("Öffnen") { openWebAddress(address.text.toString()) }, LinearLayout.LayoutParams(dp(92), dp(52)))
        root.addView(addressRow)

        val webView = WebView(this)
        configureWebView(webView) { changed ->
            address.setText(changed)
            webAddressInput.setText(changed)
        }
        val navigation = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        navigation.addView(button("Zurück") { if (webView.canGoBack()) webView.goBack() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(4) })
        navigation.addView(button("Neu laden") { webView.reload() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
        navigation.addView(button("Raumkarte") { captureWebPageAsSpatialCard() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
        navigation.addView(button("Schließen") { stopBrowser() }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(4) })
        root.addView(navigation)
        root.addView(webView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val dialog = Dialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen)
        dialog.setContentView(root)
        dialog.setOnDismissListener {
            if (browserDialog === dialog) {
                webView.stopLoading()
                webView.destroy()
                browserDialog = null
                phoneBrowserAddressInput = null
                activeWebView = null
                webStatusText.text = "Browser geschlossen."
            }
        }
        browserDialog = dialog
        activeWebView = webView
        dialog.show()
        dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        webView.loadUrl(url)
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

    private fun captureWebPageAsSpatialCard() {
        val source = activeWebView
        if (source == null || source.width <= 0 || source.height <= 0) {
            webStatusText.text = "Öffne zuerst eine Webseite, bevor du sie als Raumkarte übernimmst."
            return
        }

        val width = BROWSER_PANEL_WIDTH
        val height = BROWSER_PANEL_HEIGHT
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.rgb(12, 21, 32))
            val scale = minOf(width.toFloat() / source.width, height.toFloat() / source.height)
            val left = (width - source.width * scale) / 2f
            val top = (height - source.height * scale) / 2f
            canvas.translate(left, top)
            canvas.scale(scale, scale)
            source.draw(canvas)
        } catch (_: RuntimeException) {
            bitmap.recycle()
            webStatusText.text = "Die Webseite konnte nicht als Momentaufnahme gezeichnet werden."
            return
        }

        val previous = browserPanelBitmap
        browserPanelBitmap = bitmap
        motionStageView.setPanelBitmap(BROWSER_PANEL_INDEX, bitmap)
        activePresentation?.setPanelBitmap(BROWSER_PANEL_INDEX, bitmap)
        previous?.recycle()
        stopBrowser(restoreSpatialPresentation = true)
        webStatusText.text = "Webseite als räumliche Momentaufnahme übernommen."
    }

    private fun stopBrowser(restoreSpatialPresentation: Boolean = true) {
        val hadExternalPresentation = browserPresentation != null
        browserPresentation?.releaseWebView()
        browserPresentation?.dismiss()
        browserPresentation = null
        if (hadExternalPresentation) activeWebView = null
        browserDialog?.dismiss()
        browserDialog = null
        activeWebView?.stopLoading()
        activeWebView?.destroy()
        activeWebView = null
        phoneBrowserAddressInput = null
        if (::webStatusText.isInitialized) webStatusText.text = "Browser geschlossen."
        if (restoreSpatialPresentation && hadExternalPresentation && !isFinishing) {
            refreshDisplays(openWhenFound = true)
        }
    }

    private fun showPresentation(display: Display) {
        closePresentation()
        val presentation = RokidTestPresentation(this, display)
        try {
            presentation.show()
            presentation.setPose(currentPose)
            presentation.setStereoPreview(stereoPreviewEnabled)
        browserPanelBitmap?.let { presentation.setPanelBitmap(BROWSER_PANEL_INDEX, it) }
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

    private fun startMotionTracking() {
        motionEnabled = true
        phonePoseTracker.stop()
        activePoseSource = null
        val attempt = max2PoseTracker.startWithStatus(::onPoseChanged, ::onMax2StatusChanged)
        when (attempt) {
            Max2UsbPoseTracker.Attempt.STARTED -> onMax2StatusChanged(
                Max2UsbPoseTracker.Status("Max 2 erkannt · USB-IMU aktiv. Gyro-Vorschau, Hardware-Kalibrierung offen.", running = true)
            )
            Max2UsbPoseTracker.Attempt.PERMISSION_PENDING -> {
                activePoseSource = null
                motionButton.text = "Bewegung stoppen"
                motionStatusText.text = "Max 2 gefunden · Bitte die USB-Freigabe auf dem Handy bestätigen."
            }
            Max2UsbPoseTracker.Attempt.DEVICE_NOT_FOUND -> {
                pendingGlassesSbsMode = null
                if (::glassesModeStatusText.isInitialized) glassesModeStatusText.text = "Keine Max 2 gefunden; der Brillenmodus wurde nicht geändert."
                startPhoneFallback("Keine Max 2 per USB gefunden · Handy-Sensor als Vorschau aktiv.")
            }
            Max2UsbPoseTracker.Attempt.FAILED -> {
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
        motionStageView.setPose(HeadPose())
        activePresentation?.setPose(HeadPose())
        currentPose = HeadPose()
        if (motionEnabled) motionStatusText.text = "Mitte neu gesetzt · Dreh das Handy, um die Flächen zu bewegen."
    }

    private fun toggleStereoPreview() {
        setStereoPreview(!stereoPreviewEnabled)
    }

    private fun setStereoPreview(enabled: Boolean) {
        stereoPreviewEnabled = enabled
        motionStageView.setStereoPreview(enabled)
        activePresentation?.setStereoPreview(enabled)
        stereoPreviewButton.text = if (stereoPreviewEnabled) "SBS-Vorschau ausschalten" else "SBS-Vorschau aktivieren"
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

    private fun onPoseChanged(pose: HeadPose) {
        currentPose = pose
        motionStageView.setPose(pose)
        activePresentation?.setPose(pose)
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
        private const val REQUEST_PICK_VIDEO = 4205
        private const val BROWSER_PANEL_INDEX = 1
        private const val BROWSER_PANEL_WIDTH = 640
        private const val BROWSER_PANEL_HEIGHT = 420
        private val WHITE = Color.rgb(240, 245, 249)
        private val MUTED = Color.rgb(166, 181, 193)
        private val MINT = Color.rgb(116, 224, 195)
        private val PANEL = Color.rgb(21, 31, 43)
    }
}
