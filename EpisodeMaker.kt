package com.lontum.dramareels

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Locale

/** The full pipeline: AI script -> AI pictures -> voices -> music -> MP4. */
class EpisodeMaker(private val ctx: Context, private val series: Series, private val report: (String, Int) -> Unit) {

    private val prefs = Prefs(ctx)
    private val W = 720
    private val H = 1280
    private val FPS = 24

    suspend fun make(): Episode {
        val n = series.nextEpisodeNumber
        report("Writing the script for Episode $n...", 3)
        val json = withContext(Dispatchers.IO) {
            GeminiClient(prefs.apiKey, prefs.model).generateJson(Prompts.episode(series, n))
        }
        val scenes = parseScenes(json)
        if (scenes.isEmpty()) throw IOException("The AI script had no scenes. Please try again.")

        val epDir = File(Store.workDir(ctx, series), "ep$n").apply { deleteRecursively(); mkdirs() }
        File(epDir, "script.json").writeText(json.toString(2))

        // 1. Pictures (the animated cartoon style draws its own scenes later, so it needs none)
        val cartoon = Options.isCartoon(series.style)
        val imageFiles = ArrayList<File>()
        if (cartoon) report("Setting up the cartoon scenes...", 12)
        else withContext(Dispatchers.IO) {
            for ((i, sc) in scenes.withIndex()) {
                ensureActive()
                report("Painting scene ${i + 1} of ${scenes.size}...", 10 + 35 * i / scenes.size)
                val f = File(epDir, "scene_$i.jpg")
                val ok = ImageFetcher.fetch(prefs.imageUrl, Prompts.imagePrompt(series, sc), series.seed + n * 100 + i, f)
                if (!ok) ImageFetcher.fallback(sc.visual, f, W, H)
                imageFiles.add(f)
                if (i < scenes.size - 1) delay(2500) // be gentle with the free server
            }
        }

        // 2. Voices
        report("Recording character voices...", 46)
        val voice = VoiceEngine(ctx)
        val locale = if (series.language.startsWith("French")) Locale.FRANCE else Locale.US
        val ttsOk = withContext(Dispatchers.Main) { voice.init(locale) }
        if (!ttsOk) throw IOException("Text-to-speech is not available. Install 'Speech Services by Google' from Play Store.")
        val cast = voice.buildCast(series.characters)
        val colorOf = series.characters.withIndex().associate { it.value.name.lowercase() to it.index }

        val rate = AudioUtil.RATE
        val pcm = PcmBuilder()
        val segments = ArrayList<Segment>()
        val spans = ArrayList<SceneSpan>()
        val gap = (0.28 * rate).toInt()
        pcm.silence((0.3 * rate).toInt())
        val totalLines = scenes.sumOf { it.lines.size }.coerceAtLeast(1)
        var done = 0
        try {
            withContext(Dispatchers.IO) {
                for ((si, sc) in scenes.withIndex()) {
                    val sceneStart = if (si == 0) 0L else pcm.size.toLong()
                    val sceneSegs = ArrayList<Segment>()
                    for (line in sc.lines) {
                        ensureActive()
                        report("Recording voices (${done + 1}/$totalLines)...", 46 + 14 * done / totalLines)
                        val name = matchSpeaker(line.speaker)
                        val spec = cast[name?.lowercase() ?: "narrator"] ?: cast.getValue("narrator")
                        val wav = File(epDir, "line_$done.wav")
                        var audio = if (voice.synth(line.text, spec, wav)) AudioUtil.trim(AudioUtil.readWav(wav)) else ShortArray(0)
                        if (audio.isEmpty()) audio = ShortArray((line.text.split(" ").size * 0.33 * rate).toInt())
                        wav.delete()
                        val start = pcm.size.toLong()
                        pcm.add(audio)
                        val end = pcm.size.toLong()
                        pcm.silence(gap)
                        sceneSegs.add(Segment(start, end, end + gap, name, name?.let { colorOf[it.lowercase()] } ?: 0, line.text,
                            ToonDirector.emotion(line.emotion), ToonDirector.action(line.action)))
                        done++
                    }
                    if (sc.lines.isEmpty()) pcm.silence(2 * rate)
                    // keep a caption on screen until the next line in the same scene starts
                    for (k in 0 until sceneSegs.size - 1) sceneSegs[k].holdEnd = sceneSegs[k + 1].start
                    segments.addAll(sceneSegs)
                    spans.add(SceneSpan(sceneStart, pcm.size.toLong()))
                }
            }
        } finally {
            withContext(Dispatchers.Main) { voice.shutdown() }
        }
        val endCardStart = pcm.size.toLong()
        pcm.silence((3.0 * rate).toInt())
        var audio = pcm.toArray()
        val voiceEnv = if (cartoon) ToonDirector.envelope(audio) else FloatArray(0) // for lip sync, before music
        if (prefs.music) {
            report("Adding background music...", 61)
            audio = withContext(Dispatchers.Default) { AudioUtil.mix(audio, AudioUtil.musicPad(audio.size, series.genre)) }
        }
        val tl = Timeline(segments, spans, endCardStart, audio.size.toLong())

        // 3. Video
        report("Building the video...", 63)
        val bitmaps = if (cartoon) emptyList() else imageFiles.map { loadBitmap(it) }
        val toon = if (cartoon) ToonDirector(
            W, H,
            series.characters.associate { it.name.lowercase() to ToonLook.from(it.name, it.gender, it.look, it.role) },
            scenes, tl, voiceEnv, series.seed + n
        ) else null
        val cliff = json.optString("cliffhanger", "What happens next?").ifBlank { "What happens next?" }
        val out = File(epDir, "${safe(series.title)}_Ep$n.mp4")
        withContext(Dispatchers.Default) {
            val renderer = FrameRenderer(W, H, tl, bitmaps, series.title, n, cliff, prefs.captionScale, prefs.aiLabel, toon)
            val frames = (audio.size.toLong() * FPS / rate).toInt() + 1
            try {
                VideoEncoder(W, H, FPS).encode(frames, audio, out, { i ->
                    renderer.draw(i.toLong() * rate / FPS)
                }) { p -> report((if (cartoon) "Animating the cartoon... " else "Building the video... ") + "${(p * 100).toInt()}%", 63 + (36 * p).toInt()) }
            } finally {
                toon?.release()
            }
        }
        bitmaps.forEach { it.recycle() }
        if (!out.exists() || out.length() < 10_000) throw IOException("Video export failed on this phone. Please try again.")

        val ep = Episode(
            number = n,
            title = json.optString("title", "Episode $n"),
            summary = json.optString("summary", ""),
            videoPath = out.absolutePath,
            caption = json.optString("caption", ""),
            hashtags = json.optString("hashtags", "#shortdrama #drama #AIgenerated"),
            created = System.currentTimeMillis()
        )
        series.episodes.removeAll { it.number == n }
        series.episodes.add(ep)
        Store.save(ctx, series)
        report("Episode $n is ready!", 100)
        return ep
    }

    private fun matchSpeaker(raw: String): String? {
        val s = raw.trim()
        if (s.isEmpty() || s.equals("narrator", true)) return null
        series.characters.firstOrNull { it.name.equals(s, true) }?.let { return it.name }
        series.characters.firstOrNull { s.contains(it.name, true) || it.name.contains(s, true) }?.let { return it.name }
        return null
    }

    private fun parseScenes(json: JSONObject): List<SceneScript> {
        val arr = json.optJSONArray("scenes") ?: return emptyList()
        val list = ArrayList<SceneScript>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val chars = ArrayList<String>()
            o.optJSONArray("characters")?.let { a -> for (k in 0 until a.length()) chars.add(a.optString(k)) }
            val lines = ArrayList<Line>()
            o.optJSONArray("lines")?.let { a ->
                for (k in 0 until a.length()) {
                    val l = a.optJSONObject(k) ?: continue
                    val t = l.optString("text").trim()
                    if (t.isNotEmpty()) lines.add(Line(l.optString("speaker", "Narrator"), t, l.optString("emotion", "neutral"), l.optString("action", "talk")))
                }
            }
            val visual = o.optString("visual", o.optString("setting", ""))
            list.add(SceneScript(visual, chars, lines, o.optString("place", ""), o.optString("time", "day").lowercase().let { it.contains("night") || it.contains("evening") }))
        }
        return list
    }

    private fun loadBitmap(f: File): Bitmap {
        val b = BitmapFactory.decodeFile(f.absolutePath)
            ?: run { ImageFetcher.fallback("", f, W, H); BitmapFactory.decodeFile(f.absolutePath) }
            ?: Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val scale = maxOf(W.toFloat() / b.width, H.toFloat() / b.height) * 1.15f
        if (scale < 1f) {
            val s = Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true)
            if (s != b) b.recycle()
            return s
        }
        return b
    }

    private fun safe(t: String) = t.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().replace(" ", "_").ifBlank { "Drama" }.take(40)
}

/** Keeps the episode job alive while you move between screens. */
object Jobs {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val main = Handler(Looper.getMainLooper())
    private var job: Job? = null

    var seriesId: String? = null; private set
    var status: String = ""; private set
    var percent: Int = 0; private set
    var error: String? = null; private set
    var finished: Episode? = null; private set
    val listeners = mutableSetOf<() -> Unit>()

    val running: Boolean get() = job?.isActive == true

    private fun notifyAll2() = main.post { listeners.toList().forEach { it() } }

    fun start(ctx: Context, series: Series) {
        if (running) return
        seriesId = series.id
        error = null
        finished = null
        status = "Starting..."
        percent = 0
        val app = ctx.applicationContext
        job = scope.launch {
            try {
                val ep = EpisodeMaker(app, series) { s, p ->
                    status = s; percent = p; notifyAll2()
                }.make()
                finished = ep
            } catch (e: CancellationException) {
                status = "Stopped"
                throw e
            } catch (e: Throwable) {
                error = e.message ?: e.javaClass.simpleName
                status = "Failed"
            } finally {
                notifyAll2()
            }
        }
        notifyAll2()
    }

    fun cancel() {
        job?.cancel()
    }
}
