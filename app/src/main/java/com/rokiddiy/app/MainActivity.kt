package com.rokiddiy.app

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var displayManager: DisplayManager
    private lateinit var statusText: TextView
    private lateinit var displayListText: TextView
    private lateinit var presentationText: TextView

    private var activePresentation: RokidTestPresentation? = null
    private var activeDisplayId: Int = Display.INVALID_DISPLAY
    private var listenerRegistered = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = refreshDisplays(openWhenFound = true)
        override fun onDisplayChanged(displayId: Int) = refreshDisplays(openWhenFound = true)
        override fun onDisplayRemoved(displayId: Int) = refreshDisplays(openWhenFound = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        setContentView(createScreen())
    }

    override fun onStart() {
        super.onStart()
        if (!listenerRegistered) {
            displayManager.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
            listenerRegistered = true
        }
        refreshDisplays(openWhenFound = true)
    }

    override fun onStop() {
        if (listenerRegistered) {
            displayManager.unregisterDisplayListener(displayListener)
            listenerRegistered = false
        }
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
        content.addView(text("Display-Test", 34f, WHITE, bold = true), verticalParams(bottom = 8))
        content.addView(
            text("v0.1 · Externe Displays erkennen und einen eigenen Testbildschirm öffnen", 16f, MUTED),
            verticalParams(bottom = 26)
        )

        val statusCard = card()
        statusText = text("Suche nach Präsentationsdisplays …", 20f, WHITE, bold = true)
        displayListText = text("", 15f, MUTED)
        statusCard.addView(statusText, verticalParams(bottom = 12))
        statusCard.addView(displayListText, verticalParams())
        content.addView(statusCard, verticalParams(bottom = 18))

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
            text("Verbinde die Rokid-Brille per USB-C mit dem Smartphone. Sobald Android ein Präsentationsdisplay meldet, startet die Testfläche automatisch. Du kannst sie mit „Erneut suchen“ erneut öffnen.", 15f, MUTED),
            verticalParams()
        )
        content.addView(noteCard, verticalParams(bottom = 18))

        content.addView(
            text("Diese Version prüft die Android-Displayausgabe. Sie enthält noch kein IMU- oder 3DoF-Tracking.", 13f, MUTED),
            verticalParams(top = 2, bottom = 8)
        )

        return scrollView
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

    private fun showPresentation(display: Display) {
        closePresentation()
        val presentation = RokidTestPresentation(this, display)
        try {
            presentation.show()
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
        private val WHITE = Color.rgb(240, 245, 249)
        private val MUTED = Color.rgb(166, 181, 193)
        private val MINT = Color.rgb(116, 224, 195)
        private val PANEL = Color.rgb(21, 31, 43)
    }
}
