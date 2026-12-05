package com.rokiddiy.app

import android.app.Presentation
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.VideoView

/** Full-screen local video output for the connected glasses display. */
class RokidVideoPresentation(
    context: Context,
    display: Display,
    private val videoUri: Uri,
    private val onPrepared: () -> Unit,
    private val onCompleted: () -> Unit,
    private val onError: (String) -> Unit
) : Presentation(context, display, R.style.PresentationTheme) {

    lateinit var videoView: VideoView
        private set

    val targetDisplayId: Int = display.displayId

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

        videoView = VideoView(getContext())
        videoView.setOnPreparedListener { player ->
            player.start()
            onPrepared()
        }
        videoView.setOnCompletionListener { onCompleted() }
        videoView.setOnErrorListener { _, _, _ ->
            onError("Android kann dieses Videoformat nicht wiedergeben.")
            true
        }
        setContentView(
            videoView,
            FrameLayout.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        )
        videoView.setVideoURI(videoUri)
    }
}
