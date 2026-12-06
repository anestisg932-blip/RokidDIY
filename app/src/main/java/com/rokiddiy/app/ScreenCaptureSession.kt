package com.rokiddiy.app

import android.graphics.Bitmap

/** Frames and status shared by the foreground capture service and the activity. */
object ScreenCaptureSession {
    @Volatile
    var isRunning: Boolean = false
        internal set

    @Volatile
    var capturedContentVisible: Boolean = false
        internal set

    @Volatile
    var latestFrame: Bitmap? = null
        internal set

    @Volatile
    var status: String = "Keine Bildschirmübertragung aktiv."
        internal set
}
