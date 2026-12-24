package com.lontum.dramareels

import android.content.Context
import org.json.JSONObject
import java.io.File

object Store {
    private fun dir(ctx: Context) = File(ctx.filesDir, "series").apply { mkdirs() }

    fun all(ctx: Context): List<Series> =
        (dir(ctx).listFiles { f -> f.extension == "json" } ?: emptyArray())
            .mapNotNull { runCatching { Series.fromJson(JSONObject(it.readText())) }.getOrNull() }
            .sortedByDescending { it.updated }

    fun load(ctx: Context, id: String): Series? {
        val f = File(dir(ctx), "$id.json")
        if (!f.exists()) return null
        return runCatching { Series.fromJson(JSONObject(f.readText())) }.getOrNull()
    }

    @Synchronized
    fun save(ctx: Context, s: Series) {
        s.updated = System.currentTimeMillis()
        val f = File(dir(ctx), "${s.id}.json")
        val tmp = File(dir(ctx), "${s.id}.tmp")
        tmp.writeText(s.toJson().toString(2))
        tmp.renameTo(f)
    }

    fun delete(ctx: Context, s: Series) {
        File(dir(ctx), "${s.id}.json").delete()
        workDir(ctx, s).deleteRecursively()
    }

    fun workDir(ctx: Context, s: Series): File =
        File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "series/${s.id}").apply { mkdirs() }
}

class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var apiKey: String
        get() = p.getString("apiKey", "") ?: ""
        set(v) = p.edit().putString("apiKey", v.trim()).apply()
    var model: String
        get() = (p.getString("model", DEFAULT_MODEL)?.ifBlank { DEFAULT_MODEL } ?: DEFAULT_MODEL)
            .let { if (it == "gemini-2.5-flash") DEFAULT_MODEL else it } // that model was shut down
        set(v) = p.edit().putString("model", v.trim()).apply()
    var imageUrl: String
        get() = p.getString("imageUrl", DEFAULT_IMAGE_URL)?.ifBlank { DEFAULT_IMAGE_URL } ?: DEFAULT_IMAGE_URL
        set(v) = p.edit().putString("imageUrl", v.trim()).apply()
    var music: Boolean
        get() = p.getBoolean("music", true)
        set(v) = p.edit().putBoolean("music", v).apply()
    var naturalVoices: Boolean
        get() = p.getBoolean("naturalVoices", true)
        set(v) = p.edit().putBoolean("naturalVoices", v).apply()
    var aiLabel: Boolean
        get() = p.getBoolean("aiLabel", true)
        set(v) = p.edit().putBoolean("aiLabel", v).apply()
    var captionSize: Int
        get() = p.getInt("captionSize", 1)
        set(v) = p.edit().putInt("captionSize", v).apply()

    val captionScale: Float get() = when (captionSize) { 0 -> 0.85f; 2 -> 1.2f; else -> 1.0f }

    companion object {
        const val DEFAULT_MODEL = "gemini-flash-latest"
        const val DEFAULT_IMAGE_URL =
            "https://image.pollinations.ai/prompt/{prompt}?width=720&height=1280&seed={seed}&nologo=true&model=flux"
    }
}
