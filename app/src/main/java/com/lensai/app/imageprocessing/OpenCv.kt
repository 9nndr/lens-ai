package com.lensai.app.imageprocessing

import org.opencv.android.OpenCVLoader

object OpenCv {
    @Volatile
    private var ready = false

    fun init(): Boolean {
        if (!ready) ready = OpenCVLoader.initLocal()
        return ready
    }

    fun isReady(): Boolean = ready
}
