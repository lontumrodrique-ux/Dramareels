package com.lontum.dramareels

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var col: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "Drama Reels"
        val (root, c) = Ui.page(this)
        col = c
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun build() {
        col.removeAllViews()
        col.addView(Ui.title(this, "Funny Cartoon Video Maker"))
        col.addView(Ui.text(this, "Write a short funny script (or let the AI write it). The app draws talking cartoon characters that sit, jump, point and react, adds voices, a title banner and captions, and makes a video ready for TikTok, Facebook Reels and YouTube Shorts. Free, made on your phone."))

        col.addView(Ui.button(this, "✏️  Make a cartoon video from a script") {
            startActivity(Intent(this, ScriptActivity::class.java))
        })
        col.addView(Ui.button(this, "🎬  Turn a real video into a cartoon") {
            startActivity(Intent(this, CartoonVideoActivity::class.java))
        })
        col.addView(Ui.button(this, "Settings", outlined = true) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        if (ComicJob.running) col.addView(Ui.text(this, "⏳ ${ComicJob.status}", 14f))

        val files = (ComicMaker.videosDir(this).listFiles { f -> f.extension == "mp4" } ?: emptyArray()).sortedByDescending { it.lastModified() }
        col.addView(Ui.heading(this, if (files.isEmpty()) "No videos yet" else "My videos"))
        for (f in files) {
            col.addView(Ui.card(this, ComicMaker.titleOf(f), "%.1f MB".format(f.length() / 1048576.0), {
                startActivity(Intent(this, VideoActivity::class.java).putExtra("path", f.absolutePath))
            }))
        }
    }
}
