package com.lontum.dramareels

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Script -> character voices -> animated cartoon -> MP4. Everything happens on the phone. */
class ComicMaker(
    private val ctx: Context,
    private val script: ComicScript,
    private val laughEnding: Boolean,
    private val report: (String, Int) -> Unit
) {
    private val prefs = Prefs(ctx)
    private val W = 720
    private val H = 1280
    private val FPS = 30

    suspend fun make(): File {
        if (script.lineCount == 0) throw IOException("The script has no lines. Write lines like:  Doctor: Hello! 😃")
        val work = File(ctx.cacheDir, "comic").apply { deleteRecursively(); mkdirs() }

        report("Getting the voices ready...", 3)
        val voice = VoiceEngine(ctx)
        val french = Regex("\\b(je|tu|vous|est|les|des|une|pourquoi|bonjour|merci)\\b").findAll(script.scenes.joinToString(" ") { s -> s.lines.joinToString(" ") { it.text } }.lowercase()).count() > 4
        val natural = if (prefs.naturalVoices) recordNatural() else emptyMap()
        val laughs = natural[-1] ?: emptyList()
        val needPhone = natural.size - (if (laughs.isEmpty()) 0 else 1) < script.lineCount || (laughEnding && laughs.isEmpty())
        val ttsOk = needPhone && withContext(Dispatchers.Main) { voice.init(if (french) Locale.FRANCE else Locale.US) }
        if (needPhone && !ttsOk && natural.isEmpty()) throw IOException("Text-to-speech is not available. Install 'Speech Services by Google' from Play Store.")
        val cast = voice.buildCast(script.cast.map { DramaCharacter(it.name, it.gender, "", it.look) })

        val rate = AudioUtil.RATE
        val pcm = PcmBuilder()
        val segments = ArrayList<Segment>()
        val spans = ArrayList<SceneSpan>()
        val gap = (0.15 * rate).toInt()
        pcm.silence((0.12 * rate).toInt())          // the first words come almost at once
        val total = script.lineCount
        var done = 0
        var laughStart = -1L
        try {
            withContext(Dispatchers.IO) {
                for ((si, sc) in script.scenes.withIndex()) {
                    val sceneStart = if (si == 0) 0L else pcm.size.toLong()
                    val segs = ArrayList<Segment>()
                    for (line in sc.lines) {
                        ensureActive()
                        report("Recording voices (${done + 1}/$total)...", 3 + 30 * done / total)
                        val name = line.speaker
                        val spec = cast[name?.lowercase() ?: "narrator"] ?: cast.getValue("narrator")
                        val say = ScriptParser.spoken(line.text)
                        var audio = ShortArray(0)
                        natural[done]?.firstOrNull()?.let { audio = AudioUtil.level(AudioUtil.trim(it)) }
                        if (audio.isEmpty() && say.isNotEmpty() && ttsOk) {
                            val wav = File(work, "line_$done.wav")
                            if (voice.synth(say, spec, wav)) audio = AudioUtil.level(AudioUtil.trim(AudioUtil.readWav(wav)))
                            wav.delete()
                        }
                        audio = AudioUtil.tighten(audio, if (line.text.contains("...") || line.text.contains("…")) 0.45f else 0.2f)
                        if (audio.isEmpty()) audio = ShortArray((maxOf(3, say.split(" ").size) * 0.3 * rate).toInt())
                        val start = pcm.size.toLong()
                        pcm.add(audio)
                        val end = pcm.size.toLong()
                        // a beat after big reactions, so the joke lands
                        val pause = if (line.emotion in listOf("shocked", "angry", "dizzy") || "jump" in line.action) gap * 2 else gap
                        pcm.silence(pause)
                        segs.add(Segment(start, end, end + pause, name, 0, line.text, line.emotion, line.action, line.stance))
                        done++
                    }
                    for (k in 0 until segs.size - 1) segs[k].holdEnd = segs[k + 1].start
                    segments.addAll(segs)
                    spans.add(SceneSpan(sceneStart, pcm.size.toLong()))
                }
                if (laughEnding) {
                    pcm.silence((0.45 * rate).toInt())        // hold the last face for a moment
                    laughStart = pcm.size.toLong()
                    val first = script.cast.firstOrNull()?.name?.lowercase()
                    val spec = cast[first ?: "narrator"] ?: cast.getValue("narrator")
                    val wav = File(work, "laugh.wav")
                    var audio = if (laughs.isNotEmpty()) together(laughs) else if (ttsOk && voice.synth("Ha ha ha ha ha ha!", spec.copy(pitch = spec.pitch * 1.1f, rate = 1.25f), wav)) AudioUtil.level(AudioUtil.trim(AudioUtil.readWav(wav))) else ShortArray(0)
                    wav.delete()
                    val minLen = (2.4 * rate).toInt()
                    if (audio.size < minLen) audio = audio + ShortArray(minLen - audio.size)
                    pcm.add(audio)
                    spans.last().end = pcm.size.toLong()
                } else {
                    pcm.silence((0.8 * rate).toInt())
                    spans.last().end = pcm.size.toLong()
                }
            }
        } finally {
            withContext(Dispatchers.Main) { voice.shutdown() }
        }
        var audio = pcm.toArray()
        val env = ToonDirector.envelope(audio)
        if (prefs.music) {
            report("Adding background music...", 35)
            audio = withContext(Dispatchers.Default) { AudioUtil.mixUnder(audio, AudioUtil.musicPad(audio.size, "Comedy")) }
        }
        for (s in segments) if ("gavel" in s.action)
            for (k in 0..2) AudioUtil.knock(audio, (s.start + (k + 0.62f) * StickRig.GAVEL * rate).toInt())
        AudioUtil.master(audio)
        // the laugh is part of the voice track, so it also moves the mouths
        val tl = Timeline(segments, spans, audio.size.toLong(), audio.size.toLong())

        val brand = Brand(prefs.shirtName.trim(), prefs.channel.trim(), prefs.brandCard)
        val looks = brand.dress(script.cast.associate { it.name.lowercase() to ToonLook.from(it.name, it.gender, it.look) })
        val dir = videosDir(ctx)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val out = File(dir, "${safe(ScriptParser.spoken(script.title)).ifBlank { "Cartoon" }}_$stamp.mp4")
        withContext(Dispatchers.Default) {
            val director = StickDirector(W, H, looks, script.scenes.map { it.place to it.night }, tl, env,
                (script.title.hashCode() and 0x7fff), script.title, laughStart, brand, prefs.titleMode, prefs.captions)
            try {
                val frames = (audio.size.toLong() * FPS / rate).toInt() + 1
                VideoEncoder(W, H, FPS).encode(frames, audio, out, { i -> director.draw(i.toLong() * rate / FPS) }) { p ->
                    report("Animating the cartoon... ${(p * 100).toInt()}%", 36 + (63 * p).toInt())
                }
            } finally {
                director.release()
            }
        }
        if (!out.exists() || out.length() < 10_000) throw IOException("Video export failed on this phone. Please try again.")
        // remember the script and title next to the video
        File(out.path.removeSuffix(".mp4") + ".json").writeText(JSONObject().put("title", script.title).toString())
        work.deleteRecursively()
        report("Done!", 100)
        return out
    }

    /**
     * Records the acted voices, one request per character. Key = line number; -1 = everybody's final laugh.
     * Lines that are missing from the result are read by the phone's own voice.
     */
    private suspend fun recordNatural(): Map<Int, List<ShortArray>> = withContext(Dispatchers.IO) {
        val out = HashMap<Int, List<ShortArray>>()
        if (prefs.apiKey.isBlank()) {
            warning = "Add your free Gemini key in Settings to get the natural voices. This video uses the phone's voices."
            return@withContext out
        }
        val service = NaturalVoice.of(ctx, prefs.apiKey)
        val voices = VoiceCast.pick(script.cast)
        val lines = script.scenes.flatMap { it.lines }
        val people = lines.indices.filter { ScriptParser.spoken(lines[it].text).isNotEmpty() }
            .groupBy { lines[it].speaker?.lowercase() ?: "narrator" }
        val laughs = ArrayList<ShortArray>()
        var n = 0
        for ((who, idx) in people) {
            ensureActive()
            report("Recording natural voices: ${lines[idx[0]].speaker ?: "Narrator"} (${n + 1}/${people.size})...", 4 + 24 * n / people.size)
            n++
            val says = idx.map { i ->
                val l = lines[i]
                Say(ScriptParser.spoken(l.text), VoiceCast.style(l.emotion, l.action, l.stance),
                    if ("laugh" in l.action) "laugh" else if ("shocked" in l.action) "gasp" else "")
            }
            val gone = lines.last { (it.speaker?.lowercase() ?: "narrator") == who }.emotion in listOf("dead", "asleep")
            val laugh = laughEnding && who != "narrator" && !gone
            try {
                val rec = service.speak(voices[who] ?: voices.getValue("narrator"),
                    if (laugh) says + Say("Ha ha ha ha ha!", "laughing out loud, uncontrollable belly laugh", "laugh") else says) { report(it, 5) }
                idx.forEachIndexed { k, i -> out[i] = listOf(rec[k]) }
                if (laugh) laughs.add(rec.last())
            } catch (e: IOException) {
                val names = people.keys.drop(n - 1).size
                warning = "Natural voices: ${e.message}. " + (if (names == people.size) "This video uses" else "Some characters use") + " the phone's voices."
                if (e is QuotaException || people.size == 1) break
            }
        }
        if (laughs.isNotEmpty()) out[-1] = laughs
        out
    }

    var warning = ""
        private set

    /** Everybody laughs at the same time, each starting a moment after the other. */
    private fun together(all: List<ShortArray>): ShortArray {
        val parts = all.map { AudioUtil.level(AudioUtil.trim(it), if (all.size > 1) 3600f else 4600f) }
        val step = AudioUtil.RATE / 5
        val sum = IntArray(minOf(parts.withIndex().maxOf { (i, p) -> i * step + p.size }, AudioUtil.RATE * 5))
        for ((i, p) in parts.withIndex()) for (j in p.indices) if (i * step + j < sum.size) sum[i * step + j] += p[j].toInt()
        val fade = AudioUtil.RATE / 3
        return ShortArray(sum.size) { i -> (sum[i] * minOf(1f, (sum.size - i) / fade.toFloat())).toInt().coerceIn(-31000, 31000).toShort() }
    }

    companion object {
        fun videosDir(ctx: Context) = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "videos").apply { mkdirs() }
        fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().replace(Regex("\\s+"), "_").take(40)
        fun titleOf(f: File): String = try {
            JSONObject(File(f.path.removeSuffix(".mp4") + ".json").readText()).optString("title", f.nameWithoutExtension)
        } catch (e: Exception) { f.nameWithoutExtension.substringBeforeLast('_').replace('_', ' ') }
    }
}

/** Keeps a video being made even if you leave the screen. */
object ComicJob {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    var job: Job? = null
    var status = ""
    var percent = 0
    var result: File? = null
    var error: String? = null
    var warning = ""
    var listener: (() -> Unit)? = null
    val running: Boolean get() = job?.isActive == true

    fun start(ctx: Context, script: ComicScript, laugh: Boolean) {
        if (running) return
        result = null; error = null; warning = ""; status = "Starting..."; percent = 0
        val app = ctx.applicationContext
        job = scope.launch {
            try {
                val maker = ComicMaker(app, script, laugh) { s, p ->
                    scope.launch { status = s; percent = p; listener?.invoke() }
                }
                result = maker.make()
                warning = maker.warning
            } catch (e: kotlinx.coroutines.CancellationException) {
                error = "Stopped."
            } catch (e: Throwable) {
                error = e.message ?: e.javaClass.simpleName
            }
            listener?.invoke()
        }
    }

    fun cancel() { job?.cancel() }
}
