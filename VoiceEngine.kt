package com.lontum.dramareels

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** Phone text-to-speech with a different voice (or pitch) for every character. Free and offline. */
class VoiceEngine(private val ctx: Context) {

    data class VoiceSpec(val voice: Voice?, val pitch: Float, val rate: Float)

    private var tts: TextToSpeech? = null
    private val pending = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private var locale: Locale = Locale.US

    /** Must be called on the main thread. */
    suspend fun init(loc: Locale): Boolean {
        locale = loc
        val ok = suspendCancellableCoroutine { cont ->
            tts = TextToSpeech(ctx.applicationContext) { status ->
                if (cont.isActive) cont.resume(status == TextToSpeech.SUCCESS)
            }
        }
        if (!ok) return false
        val t = tts ?: return false
        val r = t.setLanguage(loc)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            t.setLanguage(Locale.US)
            locale = Locale.US
        }
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { utteranceId?.let { pending.remove(it)?.complete(true) } }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { utteranceId?.let { pending.remove(it)?.complete(false) } }
            override fun onError(utteranceId: String?, errorCode: Int) { utteranceId?.let { pending.remove(it)?.complete(false) } }
        })
        return true
    }

    private val maleTags = listOf("male", "iol", "iom", "tpd", "gbb", "gbd", "rjs", "frb", "frd", "#male")
    private val femaleTags = listOf("female", "iob", "iog", "tpc", "tpf", "sfg", "gba", "gbc", "gbg", "fra", "frc", "vlf")

    private fun guessMale(v: Voice): Boolean? {
        val n = v.name.lowercase()
        if (n.contains("female")) return false
        if (maleTags.any { n.contains(it) }) return true
        if (femaleTags.any { n.contains(it) }) return false
        return null
    }

    /** Builds a voice for "Narrator" and for every character name. */
    fun buildCast(chars: List<DramaCharacter>): Map<String, VoiceSpec> {
        val t = tts
        val all = try {
            t?.voices?.filter {
                it.locale.language == locale.language &&
                    !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }?.sortedWith(compareBy({ it.isNetworkConnectionRequired }, { it.name })) ?: emptyList()
        } catch (ignored: Exception) { emptyList() }

        val males = all.filter { guessMale(it) == true }.toMutableList()
        val females = all.filter { guessMale(it) == false }.toMutableList()
        val unknown = all.filter { guessMale(it) == null }
        val default = t?.defaultVoice

        val cast = HashMap<String, VoiceSpec>()
        val narratorVoice = unknown.firstOrNull() ?: default
        cast["narrator"] = VoiceSpec(narratorVoice, 1.0f, 0.95f)

        var m = 0
        var f = 0
        for (c in chars) {
            val spec = if (c.isMale) {
                val v = if (males.isNotEmpty()) males[m % males.size] else default
                val pitch = if (males.isNotEmpty()) 0.95f - 0.06f * (m / maxOf(1, males.size)) else 0.78f + 0.08f * m
                m++
                VoiceSpec(v, pitch.coerceIn(0.6f, 1.2f), 1.0f)
            } else {
                val v = if (females.isNotEmpty()) females[f % females.size] else default
                val pitch = if (females.isNotEmpty()) 1.05f + 0.06f * (f / maxOf(1, females.size)) else 1.15f + 0.1f * f
                f++
                VoiceSpec(v, pitch.coerceIn(0.8f, 1.5f), 1.02f)
            }
            cast[c.name.lowercase()] = spec
        }
        return cast
    }

    suspend fun synth(text: String, spec: VoiceSpec, out: File): Boolean {
        val t = tts ?: return false
        try {
            if (spec.voice != null) t.setVoice(spec.voice)
            t.setPitch(spec.pitch)
            t.setSpeechRate(spec.rate)
        } catch (ignored: Exception) {}
        val id = UUID.randomUUID().toString()
        val done = CompletableDeferred<Boolean>()
        pending[id] = done
        if (out.exists()) out.delete()
        val r = t.synthesizeToFile(text, Bundle(), out, id)
        if (r != TextToSpeech.SUCCESS) {
            pending.remove(id)
            return false
        }
        return withTimeoutOrNull(60_000) { done.await() } ?: false
    }

    fun shutdown() {
        try { tts?.stop(); tts?.shutdown() } catch (ignored: Exception) {}
        tts = null
    }
}
