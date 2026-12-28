package com.lensai.app.network

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** One shared HTTP client: long read timeout because an image edit is slow on purpose. */
object Http {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
