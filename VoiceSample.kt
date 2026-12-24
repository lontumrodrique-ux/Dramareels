package com.lontum.dramareels

import android.app.Activity
import android.media.MediaPlayer
import java.io.File

/** Plays a short example of a natural voice. Each voice is downloaded once and then kept. */
object VoiceSample {
    private var player: MediaPlayer? = null

    fun play(a: Activity, key: String, voice: String, say: (String) -> Unit) {
        say("Loading the voice...")
        Thread {
            val res = runCatching {
                val pcm = NaturalVoice.of(a, key).speak(voice, listOf(Say("Wait, what? You married your own grandmother? Please, tell me you are joking!", "shocked and amused, comedy skit timing")))[0]
                File(a.cacheDir, "sample.wav").apply { writeBytes(AudioUtil.toWav(AudioUtil.level(AudioUtil.trim(pcm)))) }
            }
            a.runOnUiThread {
                if (a.isDestroyed) return@runOnUiThread
                res.onSuccess { f ->
                    runCatching {
                        player?.release()
                        player = MediaPlayer().apply { setDataSource(f.absolutePath); prepare(); start() }
                    }.onSuccess { say("Playing $voice. The natural voices are working.") }.onFailure { say("Sorry: the sound could not be played.") }
                }.onFailure { say("Sorry: ${it.message}") }
            }
        }.start()
    }
}
