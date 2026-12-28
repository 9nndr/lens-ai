package com.lensai.app

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lensai.app.ai.AiClient
import com.lensai.app.ai.AiResult
import com.lensai.app.settings.Prefs
import com.lensai.app.settings.Secrets
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AiClientTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun withoutAKeyTheAppSaysSo() = runBlocking {
        Secrets.clear(context, Secrets.OPENAI_KEY)
        Prefs.setAiMode(context, "direct")
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val result = AiClient(context).edit(bitmap, "test")
        assertTrue("expected NoKey, got $result", result is AiResult.NoKey)
    }

    @Test
    fun workerModeWithoutAUrlFails() = runBlocking {
        Prefs.setAiMode(context, "worker")
        Prefs.setWorkerUrl(context, "")
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val result = AiClient(context).edit(bitmap, "test")
        assertTrue("expected a failure, got $result", result is AiResult.Failed)
        Prefs.setAiMode(context, "direct")
    }
}
