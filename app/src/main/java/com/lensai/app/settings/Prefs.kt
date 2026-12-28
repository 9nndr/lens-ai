package com.lensai.app.settings

import android.content.Context
import android.content.SharedPreferences
import com.lensai.app.presets.Params
import com.lensai.app.presets.ParamsCodec
import org.json.JSONArray
import org.json.JSONObject

object Prefs {

    private const val FILE = "lensai_prefs"

    fun raw(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun languageTag(context: Context): String? = when (raw(context).getString("language", "system")) {
        "ar" -> "ar"
        "en" -> "en"
        else -> null
    }

    fun language(context: Context): String = raw(context).getString("language", "system") ?: "system"
    fun setLanguage(context: Context, value: String) = raw(context).edit().putString("language", value).apply()

    fun themeMode(context: Context): String = raw(context).getString("theme", "dark") ?: "dark"
    fun setThemeMode(context: Context, value: String) = raw(context).edit().putString("theme", value).apply()

    fun exportQuality(context: Context): Int = raw(context).getInt("quality", 95).coerceIn(50, 100)
    fun setExportQuality(context: Context, value: Int) = raw(context).edit().putInt("quality", value).apply()

    fun compress(context: Context): Boolean = raw(context).getBoolean("compress", false)
    fun setCompress(context: Context, value: Boolean) = raw(context).edit().putBoolean("compress", value).apply()

    fun aiMode(context: Context): String = raw(context).getString("ai_mode", "direct") ?: "direct"
    fun setAiMode(context: Context, value: String) = raw(context).edit().putString("ai_mode", value).apply()

    fun workerUrl(context: Context): String = raw(context).getString("worker_url", "") ?: ""
    fun setWorkerUrl(context: Context, value: String) = raw(context).edit().putString("worker_url", value.trim()).apply()

    fun workerToken(context: Context): String = raw(context).getString("worker_token", "") ?: ""
    fun setWorkerToken(context: Context, value: String) = raw(context).edit().putString("worker_token", value.trim()).apply()

    fun saveFolder(context: Context): String = raw(context).getString("save_folder", "") ?: ""
    fun setSaveFolder(context: Context, value: String) = raw(context).edit().putString("save_folder", value).apply()

    fun customPresets(context: Context): List<Pair<String, Params>> {
        val rawJson = raw(context).getString("custom_presets", "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(rawJson)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name")
                val params = ParamsCodec.decode(obj.optString("params")) ?: return@mapNotNull null
                if (name.isBlank()) null else name to params
            }
        }.getOrDefault(emptyList())
    }

    fun addCustomPreset(context: Context, name: String, params: Params) {
        val existing = customPresets(context).filterNot { it.first == name }
        val array = JSONArray()
        existing.forEach { (n, p) ->
            array.put(JSONObject().put("name", n).put("params", ParamsCodec.encode(p)))
        }
        array.put(JSONObject().put("name", name).put("params", ParamsCodec.encode(params)))
        raw(context).edit().putString("custom_presets", array.toString()).apply()
    }

    fun removeCustomPreset(context: Context, name: String) {
        val array = JSONArray()
        customPresets(context).filterNot { it.first == name }.forEach { (n, p) ->
            array.put(JSONObject().put("name", n).put("params", ParamsCodec.encode(p)))
        }
        raw(context).edit().putString("custom_presets", array.toString()).apply()
    }
}
