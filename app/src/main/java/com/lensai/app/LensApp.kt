package com.lensai.app

import android.app.Application
import com.lensai.app.database.AppDatabase
import com.lensai.app.imageprocessing.OpenCv

class LensApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.build(this) }

    override fun onCreate() {
        super.onCreate()
        OpenCv.init()
    }
}
