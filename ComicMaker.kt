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
    private val FPS = 24

    suspend fun make(): File {
        if (script.lineCount == 0) throw IOException("The script has no lines. Write lines like:  Doctor: Hello! 😃")
        val work = File(ctx.cacheDir, "comic").apply { deleteRecursively(); mkdirs() }

        report("Getting the voices ready...", 3)
        val voice = VoiceEngine(ctx)
        val french = Regex("\\b(je|tu|vous|est|les|des|une|pourquoi|bonjour|merci)\\b").findAll(script.scenes.joinToString(" ") { s -> s.lines.joinToString(" ") { it.text } }.lowercase()).count() > 4
        val ttsOk = withContext(Dispatchers.Main) { voice.init(if (french) Locale.FRANCE else Locale.US) }
        if (!ttsOk) throw IOException("Text-to-speech is not available. Install 'Speech Services by Google' from Play Store.")
        val cast = voice.buildCast(script.cast.map { DramaCharacter(it.name, it.gender, "", it.look) })

        val rate = AudioUtil.RATE
        val pcm = PcmBuilder()
        val segments = ArrayList<Segment>()
        val spans = ArrayList<SceneSpan>()
        val gap = (0.25 * rate).toInt()
        pcm.silence((0.35 * rate).toInt())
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
                        if (say.isNotEmpty()) {
                            val wav = File(work, "line_$done.wav")
                            if (voice.synth(say, spec, wav)) audio = AudioUtil.trim(AudioUtil.readWav(wav))
                            wav.delete()
                        }
                        if (audio.isEmpty()) audio = ShortArray((maxOf(3, say.split(" ").size) * 0.3 * rate).toInt())
                        val start = pcm.size.toLong()
                        pcm.add(audio)
                        val end = pcm.size.toLong()
                        // a beat after big reactions, so the joke lands
                        val pause = if (line.emotion in listOf("shocked", "angry", "dizzy") || line.action == "jump") gap * 2 else gap
                        pcm.silence(pause)
                        segs.add(Segment(start, end, end + pause, name, 0, line.text, line.emotion, line.action, line.stance))
                        done++
                    }
                    for (k in 0 until segs.size - 1) segs[k].holdEnd = segs[k + 1].start
                    segments.addAll(segs)
                    spans.add(SceneSpan(sceneStart, pcm.size.toLong()))
                }
                if (laughEnding) {
                    laughStart = pcm.size.toLong()
                    val first = script.cast.firstOrNull()?.name?.lowercase()
                    val spec = cast[first ?: "narrator"] ?: cast.getValue("narrator")
                    val wav = File(work, "laugh.wav")
                    var audio = if (voice.synth("Ha ha ha ha ha ha!", spec.copy(pitch = spec.pitch * 1.1f, rate = 1.25f), wav)) AudioUtil.trim(AudioUtil.readWav(wav)) else ShortArray(0)
                    wav.delete()
                    val minLen = (2.2 * rate).toInt()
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
            audio = withContext(Dispatchers.Default) { AudioUtil.mix(audio, AudioUtil.musicPad(audio.size, "Comedy")) }
        }
        // the laugh is part of the voice track, so it also moves the mouths
        val tl = Timeline(segments, spans, audio.size.toLong(), audio.size.toLong())

        val looks = script.cast.associate { it.name.lowercase() to ToonLook.from(it.name, it.gender, it.look) }
        val dir = videosDir(ctx)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val out = File(dir, "${safe(ScriptParser.spoken(script.title)).ifBlank { "Cartoon" }}_$stamp.mp4")
        withContext(Dispatchers.Default) {
            val director = StickDirector(W, H, looks, script.scenes.map { it.place to it.night }, tl, env,
                (script.title.hashCode() and 0x7fff), script.title, laughStart)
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
    var listener: (() -> Unit)? = null
    val running: Boolean get() = job?.isActive == true

    fun start(ctx: Context, script: ComicScript, laugh: Boolean) {
        if (running) return
        result = null; error = null; status = "Starting..."; percent = 0
        val app = ctx.applicationContext
        job = scope.launch {
            try {
                result = ComicMaker(app, script, laugh) { s, p ->
                    scope.launch { status = s; percent = p; listener?.invoke() }
                }.make()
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
