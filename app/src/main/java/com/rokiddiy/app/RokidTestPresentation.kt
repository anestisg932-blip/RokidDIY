package com.rokiddiy.app

import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout

class RokidTestPresentation(context: Context, display: Display) :
    Presentation(context, display, R.style.PresentationTheme) {

    private lateinit var stageView: SpatialStageView
    private lateinit var brightnessOverlay: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.apply {
            addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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

        stageView = SpatialStageView(getContext())
        brightnessOverlay = View(getContext()).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            isClickable = false
            alpha = 0f
        }
        setContentView(
            FrameLayout(getContext()).apply {
                addView(stageView, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
                addView(brightnessOverlay, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            },
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
    }

    fun setPose(pose: HeadPose) {
        if (::stageView.isInitialized) stageView.setPose(pose)
    }

    fun setLaserPointer(enabled: Boolean, pose: HeadPose) {
        if (::stageView.isInitialized) stageView.setLaserPointer(enabled, pose)
    }

    /** Software dimming overlay; this cannot set the glasses' physical panel brightness. */
    fun setBrightness(percent: Int) {
        if (::brightnessOverlay.isInitialized) brightnessOverlay.alpha = 1f - percent.coerceIn(15, 100) / 100f
    }

    fun setStereoPreview(enabled: Boolean) {
        if (::stageView.isInitialized) stageView.setStereoPreview(enabled)
    }

    fun setIpdMillimeters(value: Int) {
        if (::stageView.isInitialized) stageView.setIpdMillimeters(value)
    }

    fun setPanelSize(panelIndex: Int, sizeIndex: Int) {
        if (::stageView.isInitialized) stageView.setPanelSize(panelIndex, sizeIndex)
    }

    fun setPanelOffset(panelIndex: Int, horizontalMeters: Float, depthMeters: Float) {
        if (::stageView.isInitialized) stageView.setPanelOffset(panelIndex, horizontalMeters, depthMeters)
    }

    fun setPanelScale(panelIndex: Int, scale: Float) {
        if (::stageView.isInitialized) stageView.setPanelScale(panelIndex, scale)
    }

    fun setPanelTransform(panelIndex: Int, horizontalMeters: Float, verticalMeters: Float, depthMeters: Float, scale: Float) {
        if (::stageView.isInitialized) stageView.setPanelTransform(panelIndex, horizontalMeters, verticalMeters, depthMeters, scale)
    }

    fun setPanelVisible(panelIndex: Int, visible: Boolean) {
        if (::stageView.isInitialized) stageView.setPanelVisible(panelIndex, visible)
    }

    fun setFullscreenPanel(panelIndex: Int) {
        if (::stageView.isInitialized) stageView.setFullscreenPanel(panelIndex)
    }

    fun setPanelBitmap(panelIndex: Int, bitmap: Bitmap) {
        if (::stageView.isInitialized) stageView.setPanelBitmap(panelIndex, bitmap)
    }

    fun resetPanel(panelIndex: Int) {
        if (::stageView.isInitialized) stageView.resetPanel(panelIndex)
    }

    fun setPanelStereoBitmaps(panelIndex: Int, leftEye: Bitmap, rightEye: Bitmap) {
        if (::stageView.isInitialized) stageView.setStereoPanelBitmaps(panelIndex, leftEye, rightEye)
    }
}
