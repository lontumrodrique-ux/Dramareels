package com.lontum.dramareels

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Calls Google's Gemini API (free key from aistudio.google.com) and returns the JSON it writes. */
class GeminiClient(private val key: String, private val model: String) {

    fun generateJson(prompt: String): JSONObject {
        if (key.isBlank()) throw IOException("Add your free Gemini API key in Settings first.")
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject()
                .put("responseMimeType", "application/json")
                .put("temperature", 1.0))
            .toString()

        var lastError = "Unknown error"
        for (attempt in 1..3) {
            val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 30_000
                conn.readTimeout = 180_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setRequestProperty("x-goog-api-key", key)
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                if (code in 200..299) {
                    return parse(text)
                }
                lastError = "Gemini error $code: " + (runCatching {
                    JSONObject(text).getJSONObject("error").getString("message")
                }.getOrNull() ?: text.take(200))
                if (code == 429 || code >= 500) {
                    Thread.sleep(attempt * 8_000L)
                    continue
                }
                throw IOException(lastError)
            } catch (e: IOException) {
                lastError = e.message ?: "Network error"
                if (lastError.startsWith("Gemini error 4") && !lastError.startsWith("Gemini error 429")) throw e
                Thread.sleep(attempt * 4_000L)
            } finally {
                conn.disconnect()
            }
        }
        throw IOException(lastError)
    }

    private fun parse(response: String): JSONObject {
        val root = JSONObject(response)
        val cands = root.optJSONArray("candidates")
        if (cands == null || cands.length() == 0) {
            throw IOException("The AI refused or returned nothing. Try changing the story idea.")
        }
        val parts = cands.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
            ?: throw IOException("The AI returned an empty answer. Please try again.")
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            if (!p.optBoolean("thought", false)) sb.append(p.optString("text", ""))
        }
        var t = sb.toString().trim()
        val a = t.indexOf('{')
        val b = t.lastIndexOf('}')
        if (a < 0 || b <= a) throw IOException("The AI answer was not readable. Please try again.")
        t = t.substring(a, b + 1)
        return JSONObject(t)
    }
}
