package com.lontum.dramareels

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sqrt

/** The natural voices Google offers, and which one fits which cartoon person. */
object VoiceCast {
    data class V(val name: String, val male: Boolean, val about: String)

    val all = listOf(
        V("Puck", true, "lively and funny"), V("Fenrir", true, "excitable"), V("Achird", true, "friendly"),
        V("Zubenelgenubi", true, "casual"), V("Sadachbia", true, "energetic"), V("Umbriel", true, "easy-going"),
        V("Orus", true, "firm"), V("Alnilam", true, "strong"), V("Iapetus", true, "clear"), V("Algieba", true, "smooth"),
        V("Algenib", true, "deep and rough"), V("Charon", true, "deep and serious"), V("Sadaltager", true, "wise"),
        V("Rasalgethi", true, "well-spoken"), V("Schedar", true, "even"), V("Enceladus", true, "breathy"),
        V("Kore", false, "firm"), V("Laomedeia", false, "upbeat"), V("Aoede", false, "breezy"), V("Leda", false, "youthful"),
        V("Zephyr", false, "bright"), V("Pulcherrima", false, "bold"), V("Autonoe", false, "bright and clear"),
        V("Callirrhoe", false, "easy-going"), V("Despina", false, "smooth"), V("Erinome", false, "clear"),
        V("Sulafat", false, "warm"), V("Vindemiatrix", false, "gentle"), V("Achernar", false, "soft"), V("Gacrux", false, "mature")
    )

    private val tag = Regex(",?\\s*\\bvoice\\s*[:=]?\\s*(" + all.joinToString("|") { it.name } + ")\\b", RegexOption.IGNORE_CASE)

    /** "man, blue shirt, voice Puck" -> ("man, blue shirt", "Puck") */
    fun split(look: String): Pair<String, String> {
        val m = tag.find(look) ?: return look to ""
        return look.replace(tag, "").trim(' ', ',') to all.first { it.name.equals(m.groupValues[1], true) }.name
    }

    /** Puts the chosen voice on the character's @ line (adding the line if there is none). */
    fun choose(script: String, member: CastMember, voice: String): String {
        val lines = script.lines().toMutableList()
        val at = lines.indexOfFirst { l ->
            val t = l.trim()
            t.startsWith("@") && t.contains(Regex("[:=]")) && t.substring(1).split(Regex("[:=]"), 2)[0].trim().equals(member.name, true)
        }
        if (at >= 0) lines[at] = lines[at].replace(tag, "").trimEnd(' ', ',') + ", voice $voice"
        else {
            val t = lines.indexOfFirst { it.trim().lowercase().startsWith("title:") }
            lines.add(t + 1, "@${member.name}: ${member.look}, voice $voice")
        }
        return lines.joinToString("\n")
    }

    fun pick(cast: List<CastMember>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val used = cast.mapNotNull { it.voice.ifEmpty { null } }.toMutableSet()
        for (c in cast) {
            if (c.voice.isNotEmpty()) { out[c.name.lowercase()] = c.voice; continue }
            val t = (c.name + " " + c.look).lowercase()
            fun has(r: String) = Regex("\\b($r)").containsMatchIn(t)
            val age = Regex("\\b(\\d{2})\\b").find(t)?.groupValues?.get(1)?.toInt() ?: 0
            val old = has("old|elder|grand|grey hair|gray hair") || age >= 55
            val child = has("boy\\b|girl\\b|child|kid\\b|pupil|baby\\b") || age in 1..14 || Regex("\\b[4-9]\\b").containsMatchIn(t)
            val wants = if (c.gender.lowercase().startsWith("m")) when {
                child -> listOf("Puck", "Zubenelgenubi", "Achird")
                old && has("doctor|professor|teacher|judge|lawyer") -> listOf("Sadaltager", "Charon", "Algenib")
                old -> listOf("Algenib", "Charon", "Sadaltager")
                has("boss|police|officer|soldier|judge|pastor|landlord") -> listOf("Alnilam", "Orus", "Charon")
                has("doctor|teacher|professor") -> listOf("Rasalgethi", "Iapetus", "Sadaltager")
                has("crazy|mad\\b|patient|messy|thief|drunk") -> listOf("Fenrir", "Puck", "Sadachbia")
                else -> listOf("Puck", "Achird", "Fenrir", "Umbriel", "Sadachbia")
            } else when {
                child -> listOf("Leda", "Zephyr", "Autonoe")
                old || has("mama|mother|mami") -> listOf("Gacrux", "Sulafat", "Vindemiatrix")
                has("boss|teacher|police|nurse|doctor|landlady|judge") -> listOf("Kore", "Pulcherrima", "Erinome")
                else -> listOf("Laomedeia", "Kore", "Aoede", "Zephyr", "Pulcherrima")
            }
            val male = c.gender.lowercase().startsWith("m")
            val v = wants.firstOrNull { it !in used } ?: all.first { it.male == male && it.name !in used || it.name == wants[0] }.name
            used.add(v)
            out[c.name.lowercase()] = v
        }
        out["narrator"] = listOf("Charon", "Iapetus", "Schedar", "Rasalgethi").first { it !in used }
        return out
    }

    /** How the line should be acted. */
    fun style(emotion: String, action: String, stance: String?): String {
        val a = action
        val feel = when {
            "cry" in a -> "sobbing dramatically, voice breaking"
            emotion == "dead" -> "very weak, struggling to speak, last breath, trailing off"
            emotion == "asleep" -> "half asleep, slow sleepy mumbling"
            "laugh" in a || emotion == "laugh" -> "laughing while speaking, very amused"
            emotion == "angry" -> "furious, loud and shouting, fast"
            emotion == "shocked" -> "shocked, high-pitched disbelief"
            emotion == "scared" -> "nervous and panicking, quick and shaky"
            emotion == "sad" -> "sad and whining, dramatic"
            emotion == "dizzy" -> "dazed and confused, wobbly"
            emotion == "love" -> "sweet and flirty"
            emotion == "smug" -> "sly, teasing and self-satisfied"
            emotion == "happy" -> "cheerful and excited"
            else -> "natural and conversational"
        }
        val more = when {
            "jump" in a -> ", bursting with excitement"
            "facepalm" in a -> ", exasperated"
            "pray" in a -> ", begging"
            "think" in a || "scratch" in a -> ", puzzled"
            "shrug" in a -> ", careless"
            stance == "lie" -> ", reclining"
            else -> ""
        }
        return "$feel$more, brisk comedy skit timing, no long pauses"
    }
}

/** One thing to say, and how to say it. */
data class Say(val text: String, val style: String, val sound: String = "")

class QuotaException(msg: String) : IOException(msg)

/**
 * Natural acted voices from Gemini (free key). The free plan allows only a few requests a day, so everything one
 * character says goes in a single request and [LineSplitter] cuts it into lines. Recordings are kept, so making
 * the same script again uses no requests.
 */
class NaturalVoice(
    private val key: String,
    private val cache: File,
    private val blockedUntil: (String) -> Long,
    private val block: (String, Long) -> Unit,
    private val base: String = "https://generativelanguage.googleapis.com/v1beta",
    private val waitMs: Long = 21_000,
    private val timeoutMs: Int = 100_000
) {
    private val models = listOf("gemini-3.8-flash-tts", "gemini-3.8-flash-lite-tts", "gemini-3.1-flash-tts-preview")

    /** Returns one recording per line (44.1 kHz). Throws with a readable reason when it cannot. */
    fun speak(voice: String, lines: List<Say>, note: (String) -> Unit = {}): List<ShortArray> {
        val id = Integer.toHexString((voice + lines.joinToString("|") { it.text + "~" + it.style + "~" + it.sound }).hashCode()) +
            "_" + lines.sumOf { it.text.length } + "_" + voice
        val f = File(cache, "$id.wav")
        cached(f, lines)?.let { return it }
        if (key.isBlank()) throw IOException("add your free Gemini key in Settings")
        cache.mkdirs()

        var last: Exception = QuotaException("today's free natural voices are finished")
        for (model in models) {
            if (blockedUntil(model) > System.currentTimeMillis()) continue
            var joined = false
            var waited = false
            while (true) {
                try {
                    val wav = request(model, voice, lines, joined)
                    f.writeBytes(wav)
                    cached(f, lines)?.let { prune(); return it }
                    f.delete()
                    last = IOException("the recording could not be cut into lines")
                    break
                } catch (e: ApiError) {
                    last = IOException(e.message)
                    if (e.code == 400 && e.keyProblem || e.code == 401 || e.code == 403) throw IOException("Google did not accept the Gemini key: ${e.message}")
                    if (e.code == 400 && !joined && lines.size > 1) { joined = true; continue }
                    if (e.code == 429) {
                        if (!e.daily && !waited) { waited = true; note("Waiting for the free voice service..."); Thread.sleep(waitMs); continue }
                        block(model, if (e.daily) nextReset() else System.currentTimeMillis() + 10 * 60_000)
                        last = QuotaException("today's free natural voices are finished")
                    }
                    break
                } catch (e: SocketTimeoutException) {
                    // past the daily limit the service sometimes just hangs
                    block(model, System.currentTimeMillis() + 30 * 60_000)
                    last = IOException("the voice service did not answer")
                    break
                } catch (e: IOException) {
                    last = IOException("no connection to the voice service")
                    break
                }
            }
        }
        throw last
    }

    private fun cached(f: File, lines: List<Say>): List<ShortArray>? {
        if (!f.exists()) return null
        val pcm = AudioUtil.readWav(f)
        if (pcm.size < AudioUtil.RATE / 5) return null
        f.setLastModified(System.currentTimeMillis())
        return LineSplitter.split(pcm, lines.map { it.text })
    }

    private fun prune() {
        cache.listFiles()?.sortedByDescending { it.lastModified() }?.drop(60)?.forEach { it.delete() }
    }

    private class ApiError(val code: Int, msg: String, val daily: Boolean, val keyProblem: Boolean) : IOException(msg)

    private fun request(model: String, voice: String, lines: List<Say>, joined: Boolean): ByteArray {
        val old = model.startsWith("gemini-3.1")
        fun mark(s: String) = if (old) "[$s]" else "<$s>"
        fun words(i: Int): String {
            val l = lines[i]
            return (if (l.sound.isEmpty()) "" else mark(l.sound) + " ") + l.text + (if (i < lines.size - 1) " " + mark("long pause") else "")
        }
        val body: JSONObject
        val url: String
        if (old) {
            url = "$base/models/$model:generateContent"
            val text = lines.indices.joinToString("\n") { i -> "[" + lines[i].style.substringBefore(",") + "] " + words(i) }
            body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", text)))))
                .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO"))
                    .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
        } else {
            url = "$base/interactions"
            fun part(t: String, style: String) = JSONObject().put("type", "text").put("text", t)
                .put("annotations", JSONArray().put(JSONObject().put("type", "speech_metadata").put("style", style)))
            val content = JSONArray()
            if (joined) content.put(part(lines.indices.joinToString("\n") { words(it) }, "expressive, animated, comedy skit timing"))
            else for (i in lines.indices) content.put(part(words(i), lines[i].style))
            body = JSONObject().put("model", model).put("store", false)
                .put("input", JSONArray().put(JSONObject().put("type", "user_input").put("content", content)))
                .put("response_format", JSONObject().put("type", "audio"))
                .put("generation_config", JSONObject().put("speech_config", JSONArray().put(JSONObject().put("voice", voice))))
        }
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20_000
            conn.readTimeout = timeoutMs
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("x-goog-api-key", key)
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrNull() ?: "error $code"
                val low = text.lowercase()
                throw ApiError(code, msg.take(160), low.contains("perday") || low.contains("per day") || low.contains("daily"),
                    low.contains("api key") || low.contains("api_key"))
            }
            val root = runCatching { JSONObject(text) }.getOrNull() ?: throw IOException("unreadable answer")
            val a = findAudio(root) ?: throw ApiError(500, "the voice service sent no sound", false, false)
            val bytes = android.util.Base64.decode(a.first, android.util.Base64.DEFAULT)
            val riff = bytes.size > 12 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte()
            return if (riff) bytes else AudioUtil.wavBytes(bytes, a.second)
        } finally {
            conn.disconnect()
        }
    }

    /** Finds the last sound block anywhere in the answer (new and old Gemini formats). */
    private fun findAudio(o: Any?): Pair<String, Int>? {
        var found: Pair<String, Int>? = null
        when (o) {
            is JSONObject -> {
                val mime = o.optString("mime_type", o.optString("mimeType", ""))
                val data = o.optString("data", "")
                if (data.length > 100 && (mime.startsWith("audio") || o.optString("type", "") == "audio")) {
                    val r = Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toIntOrNull() ?: o.optInt("sample_rate", 24000)
                    return data to (if (r > 0) r else 24000)
                }
                for (k in o.keys()) findAudio(o.opt(k))?.let { found = it }
            }
            is JSONArray -> for (i in 0 until o.length()) findAudio(o.opt(i))?.let { found = it }
        }
        return found
    }

    companion object {
        /** Free limits start again at midnight Pacific time. */
        fun nextReset(): Long = Calendar.getInstance(TimeZone.getTimeZone("America/Los_Angeles")).apply {
            add(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 5)
        }.timeInMillis

        fun of(ctx: android.content.Context, key: String): NaturalVoice {
            val p = ctx.getSharedPreferences("voices", android.content.Context.MODE_PRIVATE)
            val who = Integer.toHexString(key.hashCode())
            return NaturalVoice(key, File(ctx.filesDir, "voices"), { p.getLong("$it$who", 0L) }, { m, t -> p.edit().putLong("$m$who", t).apply() })
        }
    }
}

/** Cuts one long recording into its lines, using the silences between them and how long each line should take. */
object LineSplitter {
    private class Gap(val a: Int, val b: Int)

    fun split(pcm: ShortArray, texts: List<String>): List<ShortArray>? {
        if (texts.size == 1) return listOf(pcm)
        val win = AudioUtil.RATE / 100
        val n = pcm.size / win
        val env = FloatArray(n) { i ->
            var s = 0.0
            for (j in i * win until (i + 1) * win) { val v = pcm[j].toDouble(); s += v * v }
            sqrt(s / win).toFloat()
        }
        if (n < 10) return null
        val loud = env.sortedArray()[(n * 0.9f).toInt()]
        val quiet = maxOf(loud * 0.05f, 25f)
        val first = env.indexOfFirst { it > quiet }
        val last = env.indexOfLast { it > quiet }
        if (first < 0) return null
        val gaps = ArrayList<Gap>()
        var i = first
        while (i <= last) {
            if (env[i] <= quiet) {
                var j = i
                while (j <= last && env[j] <= quiet) j++
                if (j - i >= 8) gaps.add(Gap(i, j))
                i = j
            } else i++
        }
        val k = texts.size - 1
        if (gaps.size < k) return null
        val want = texts.map { t -> t.count { it.isLetterOrDigit() } + 5f + 4f * t.count { it in ",.!?;" } }
        // speaking time = everything except the longest k silences
        val rest = gaps.map { it.b - it.a }.sortedDescending().take(k).sum()
        val scale = (last - first - rest).coerceAtLeast(10) / want.sum()
        fun cost(len: Int, line: Int): Float {
            if (len < 12) return 1e6f
            val r = ln(len / (want[line] * scale))
            return min(r * r, 6f)
        }
        // best[g] = cheapest way to end line number "line" at silence g
        val from = Array(k) { IntArray(gaps.size) { -1 } }
        var best = FloatArray(gaps.size) { g -> cost(gaps[g].a - first, 0) - bonus(gaps[g]) }
        for (line in 1 until k) {
            val next = FloatArray(gaps.size) { 1e9f }
            for (g in line until gaps.size) for (p in line - 1 until g) {
                val c = best[p] + cost(gaps[g].a - gaps[p].b, line) - bonus(gaps[g])
                if (c < next[g]) { next[g] = c; from[line][g] = p }
            }
            best = next
        }
        var end = -1
        var low = 1e5f
        for (g in k - 1 until gaps.size) {
            val c = best[g] + cost(last + 1 - gaps[g].b, k)
            if (c < low) { low = c; end = g }
        }
        if (end < 0) return null
        val cuts = IntArray(k)
        for (line in k - 1 downTo 0) { cuts[line] = end; end = from[line][end] }
        return List(texts.size) { l ->
            val a = if (l == 0) 0 else (gaps[cuts[l - 1]].a + gaps[cuts[l - 1]].b) / 2 * win
            val b = if (l == k) pcm.size else (gaps[cuts[l]].a + gaps[cuts[l]].b) / 2 * win
            pcm.copyOfRange(a, b)
        }
    }

    private fun bonus(g: Gap) = 3f * min((g.b - g.a) / 100f, 1.2f)
}
