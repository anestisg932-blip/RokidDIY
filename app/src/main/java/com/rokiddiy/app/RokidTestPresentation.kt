package com.rokiddiy.app

import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class RokidTestPresentation(context: Context, display: Display) :
    Presentation(context, display, R.style.PresentationTheme) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.apply {
            addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setBackgroundDrawable(ColorDrawable(Color.rgb(4, 7, 11)))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                decorView.windowInsetsController?.apply {
                    hide(WindowInsets.Type.systemBars())
                    systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
            } else {
                @Suppress("DEPRECATION")
                decorView.systemUiVisibility =
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            }
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(36), dp(28), dp(36), dp(28))
            setBackgroundColor(Color.rgb(4, 7, 11))
        }
        root.addView(label("ROKID DIY · v0.1", 16f, Color.rgb(116, 224, 195), bold = true), params(bottom = 14))
        root.addView(label("Display-Verbindung aktiv", 32f, Color.WHITE, bold = true), params(bottom = 10))
        root.addView(
            label("Wenn du diesen Bildschirm in der Brille siehst, funktioniert die Android-Präsentationsausgabe.", 18f, Color.rgb(198, 208, 218)),
            params(bottom = 26)
        )

        val colorBars = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            Color.rgb(239, 68, 68),
            Color.rgb(250, 204, 21),
            Color.rgb(74, 222, 128),
            Color.rgb(56, 189, 248),
            Color.rgb(167, 139, 250)
        ).forEachIndexed { index, color ->
            val bar = View(context).apply { setBackgroundColor(color) }
            colorBars.addView(bar, LinearLayout.LayoutParams(0, dp(22), 1f).apply {
                if (index > 0) marginStart = dp(5)
            })
        }
        root.addView(colorBars, params(bottom = 25))

        val displayName = display.name.takeIf { it.isNotBlank() } ?: "Externes Display"
        root.addView(label("$displayName · ${display.mode.physicalWidth} × ${display.mode.physicalHeight}", 15f, Color.rgb(146, 161, 174)))
        setContentView(root, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT))
    }

    private fun label(value: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView = TextView(context).apply {
        text = value
        textSize = sizeSp
        setTextColor(color)
        gravity = Gravity.CENTER
        includeFontPadding = true
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun params(bottom: Int = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            if (bottom != 0) bottomMargin = dp(bottom)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
