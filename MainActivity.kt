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
        col.addView(Ui.title(this, "AI Short Drama Maker"))
        col.addView(Ui.text(this, "Create a drama series once, then make a new 1-minute episode with one tap. Choose \"Animated cartoon\" for talking cartoon characters made free on your phone. Post on TikTok, Facebook Reels and YouTube Shorts."))

        if (Prefs(this).apiKey.isBlank()) {
            col.addView(Ui.heading(this, "Step 1: add your free AI key"))
            col.addView(Ui.text(this, "The app uses Google Gemini (free) to write your stories. Get a key in 1 minute, then paste it in Settings."))
            col.addView(Ui.button(this, "Open Settings") { startActivity(Intent(this, SettingsActivity::class.java)) })
        }

        col.addView(Ui.button(this, "+  New drama series") {
            startActivity(Intent(this, NewSeriesActivity::class.java))
        })
        col.addView(Ui.button(this, "🎬  Turn a video into a cartoon") {
            startActivity(Intent(this, CartoonVideoActivity::class.java))
        })
        col.addView(Ui.button(this, "Settings", outlined = true) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })

        val all = Store.all(this)
        col.addView(Ui.heading(this, if (all.isEmpty()) "No series yet" else "My series"))
        for (s in all) {
            val eps = s.episodes.size
            val busy = if (Jobs.running && Jobs.seriesId == s.id) "  •  making an episode..." else ""
            col.addView(Ui.card(this, s.title, "${s.genre}  •  $eps episode${if (eps == 1) "" else "s"}$busy", {
                startActivity(Intent(this, SeriesActivity::class.java).putExtra("id", s.id))
            }))
        }
    }
}
