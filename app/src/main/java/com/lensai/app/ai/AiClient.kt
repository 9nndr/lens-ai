package com.lensai.app.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.lensai.app.R
import com.lensai.app.imageprocessing.BitmapUtils
import com.lensai.app.network.Http
import com.lensai.app.settings.Prefs
import com.lensai.app.settings.Secrets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.io.ByteArrayOutputStream

sealed interface AiResult {
    data class Ok(val bitmap: Bitmap) : AiResult
    data object NoKey : AiResult
    data class Failed(val message: String, val retryable: Boolean) : AiResult
}

class AiClient(private val context: Context) {

    private val http: OkHttpClient = Http.client

    suspend fun edit(source: Bitmap, instruction: String): AiResult = withContext(Dispatchers.IO) {
        val mode = Prefs.aiMode(context)
        val url: String
        val auth: String?
        if (mode == "worker") {
            val base = Prefs.workerUrl(context).trimEnd('/')
            if (base.isBlank()) {
                return@withContext AiResult.Failed(context.getString(R.string.ai_error_no_worker_url), false)
            }
            url = "$base/v1/edit"
            auth = Prefs.workerToken(context).ifBlank { null }
        } else {
            val key = Secrets.read(context, Secrets.OPENAI_KEY)
            if (key.isNullOrBlank()) return@withContext AiResult.NoKey
            url = "https://api.openai.com/v1/images/edits"
            auth = key
        }

        val payload = BitmapUtils.scaleToMax(source, 1536)
        val bytes = ByteArrayOutputStream().use { out ->
            payload.compress(Bitmap.CompressFormat.JPEG, 92, out)
            out.toByteArray()
        }
        val prompt = Prompting.build(instruction)
        var lastError = context.getString(R.string.ai_error_unknown)
        var retryable = true
        repeat(3) { attempt ->
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("model", "gpt-image-1")
                .addFormDataPart("image", "photo.jpg", bytes.toRequestBody("image/jpeg".toMediaType()))
                .addFormDataPart("prompt", prompt)
                .addFormDataPart("n", "1")
                .addFormDataPart("size", "auto")
                .addFormDataPart("quality", "high")
                .addFormDataPart("input_fidelity", "high")
                .build()
            val builder = Request.Builder().url(url).post(body)
            if (auth != null) builder.header("Authorization", "Bearer $auth")
            val request = builder.build()
            try {
                http.newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val parsed = runCatching {
                            JSONObject(text).optJSONObject("error")?.optString("message")
                        }.getOrNull()
                        lastError = when (response.code) {
                            401 -> context.getString(R.string.ai_error_401)
                            403 -> context.getString(R.string.ai_error_403)
                            404 -> context.getString(R.string.ai_error_404)
                            429 -> context.getString(R.string.ai_error_429)
                            400 -> parsed ?: context.getString(R.string.ai_error_400)
                            else -> parsed ?: context.getString(R.string.ai_error_http, response.code)
                        }
                        retryable = response.code == 429 || response.code >= 500
                        if (retryable && attempt < 2) {
                            delay(1500L * (attempt + 1))
                        } else {
                            return@withContext AiResult.Failed(lastError, retryable)
                        }
                    } else {
                        val json = JSONObject(text)
                        val b64 = json.optJSONArray("data")?.optJSONObject(0)?.optString("b64_json").orEmpty()
                        if (b64.isBlank()) {
                            return@withContext AiResult.Failed(context.getString(R.string.ai_error_no_image), true)
                        }
                        val decoded = Base64.decode(b64, Base64.DEFAULT)
                        val bitmap = BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
                            ?: return@withContext AiResult.Failed(context.getString(R.string.ai_error_bad_image), false)
                        return@withContext AiResult.Ok(bitmap)
                    }
                }
            } catch (io: IOException) {
                lastError = context.getString(R.string.ai_error_network, io.message ?: "")
                retryable = true
                if (attempt < 2) delay(1500L * (attempt + 1))
            }
        }
        AiResult.Failed(lastError, retryable)
    }
}
