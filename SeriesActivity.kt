package com.lontum.dramareels

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.ImageView
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class SeriesActivity : AppCompatActivity() {
    private lateinit var col: LinearLayout
    private var series: Series? = null
    private var statusText: TextView? = null
    private var progress: ProgressBar? = null
    private var lastShownFinish: Episode? = null
    private val listener: () -> Unit = { onJobChanged() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (root, c) = Ui.page(this)
        col = c
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        Jobs.listeners.add(listener)
        lastShownFinish = Jobs.finished
        build()
    }

    override fun onPause() {
        Jobs.listeners.remove(listener)
        super.onPause()
    }

    private fun build() {
        val s = Store.load(this, intent.getStringExtra("id") ?: "") ?: run { finish(); return }
        series = s
        supportActionBar?.title = s.title
        col.removeAllViews()
        col.addView(Ui.title(this, s.title))
        col.addView(Ui.text(this, s.logline))
        col.addView(Ui.text(this, "${s.genre}  •  ${s.style}  •  ${s.language}", 13f))
        col.addView(Ui.button(this, "Change picture style", outlined = true) { changeStyle(s) })

        col.addView(Ui.heading(this, if (Options.isCartoon(s.style)) "Characters (tap to see and edit their cartoon)" else "Characters (tap to edit their look)"))
        for (ch in s.characters) {
            col.addView(Ui.card(this, "${ch.name}  (${ch.gender}${if (ch.role.isNotBlank()) ", ${ch.role}" else ""})", ch.look, {
                editCharacter(s, ch)
            }))
        }

        val mine = Jobs.seriesId == s.id
        col.addView(Ui.heading(this, "Make an episode"))
        val busyHere = Jobs.running && mine
        val busyOther = Jobs.running && !mine
        val st = Ui.text(this, when {
            busyHere -> Jobs.status
            busyOther -> "Another series is making an episode. Please wait."
            mine && Jobs.error != null -> "Last try failed: ${Jobs.error}"
            Options.isCartoon(s.style) -> "Cartoon episodes take about 2–4 minutes. Keep the app open and the screen on."
            else -> "Takes about 3–6 minutes. Keep the app open and the screen on."
        })
        statusText = st
        col.addView(st)
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            this.progress = if (busyHere) Jobs.percent else 0
            visibility = if (busyHere) android.view.View.VISIBLE else android.view.View.GONE
        }
        progress = bar
        col.addView(bar)
        if (busyHere) {
            col.addView(Ui.button(this, "Stop", outlined = true) { Jobs.cancel() })
        } else if (!busyOther) {
            col.addView(Ui.button(this, "Make Episode ${s.nextEpisodeNumber}") {
                Jobs.start(this, s)
                build()
            })
        }
        if (busyHere) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        col.addView(Ui.heading(this, if (s.episodes.isEmpty()) "No episodes yet" else "Episodes (hold to delete)"))
        for (ep in s.episodes.sortedByDescending { it.number }) {
            val exists = File(ep.videoPath).exists()
            col.addView(Ui.card(this, "Ep ${ep.number}: ${ep.title}", if (exists) ep.summary else "Video file missing", {
                if (exists) openEpisode(s, ep)
            }, { deleteEpisode(s, ep) }))
        }

        col.addView(Ui.heading(this, "Series"))
        col.addView(Ui.button(this, "Delete this series", outlined = true) {
            AlertDialog.Builder(this).setTitle("Delete \"${s.title}\"?")
                .setMessage("All its episodes and videos will be removed.")
                .setPositiveButton("Delete") { _, _ -> Store.delete(this, s); finish() }
                .setNegativeButton("Cancel", null).show()
        })
    }

    private fun onJobChanged() {
        val s = series ?: return
        if (Jobs.seriesId != s.id) return
        if (Jobs.running) {
            statusText?.text = Jobs.status
            progress?.progress = Jobs.percent
            return
        }
        build()
        val f = Jobs.finished
        if (f != null && f !== lastShownFinish) {
            lastShownFinish = f
            val fresh = Store.load(this, s.id) ?: return
            fresh.episodes.firstOrNull { it.number == f.number }?.let { openEpisode(fresh, it) }
        } else if (Jobs.error != null) {
            AlertDialog.Builder(this).setTitle("Episode failed")
                .setMessage(Jobs.error + "\n\nCheck your internet and try again.")
                .setPositiveButton("OK", null).show()
        }
    }

    private fun openEpisode(s: Series, ep: Episode) {
        startActivity(Intent(this, EpisodeActivity::class.java).putExtra("id", s.id).putExtra("ep", ep.number))
    }

    private fun deleteEpisode(s: Series, ep: Episode) {
        AlertDialog.Builder(this).setTitle("Delete Episode ${ep.number}?")
            .setMessage("You can make it again afterwards (the story will be rewritten).")
            .setPositiveButton("Delete") { _, _ ->
                File(ep.videoPath).parentFile?.deleteRecursively()
                s.episodes.removeAll { it.number == ep.number }
                Store.save(this, s)
                build()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun editCharacter(s: Series, ch: DramaCharacter) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(this@SeriesActivity, 20)
            setPadding(p, p / 2, p, 0)
        }
        val name = Ui.input(this, "Name", ch.name)
        val look = Ui.input(this, "Look (age, skin, hair, outfit)", ch.look, multiLine = true)
        val group = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val male = RadioButton(this).apply { text = "Male"; id = 101 }
        val female = RadioButton(this).apply { text = "Female"; id = 102 }
        group.addView(male); group.addView(female)
        group.check(if (ch.isMale) 101 else 102)
        val preview = ImageView(this).apply {
            adjustViewBounds = true
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@SeriesActivity, 170), Ui.dp(this@SeriesActivity, 246)).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
            }
        }
        fun refresh() {
            val g = if (group.checkedRadioButtonId == 101) "male" else "female"
            preview.setImageBitmap(cartoonPortrait(name.text.toString(), g, look.text.toString(), ch.role))
        }
        refresh()
        look.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
            override fun afterTextChanged(e: Editable?) { refresh() }
        })
        group.setOnCheckedChangeListener { _, _ -> refresh() }
        box.addView(preview)
        box.addView(Ui.text(this, "The cartoon follows the look text: try words like afro, braids, headwrap, suit, kaba, glasses, beard, red, blue.", 12f))
        box.addView(name); box.addView(group); box.addView(look)
        AlertDialog.Builder(this).setTitle("Edit character").setView(box)
            .setPositiveButton("Save") { _, _ ->
                val newName = name.text.toString().trim()
                if (newName.isNotEmpty()) ch.name = newName
                ch.look = look.text.toString().trim()
                ch.gender = if (group.checkedRadioButtonId == 101) "male" else "female"
                Store.save(this, s)
                build()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun changeStyle(s: Series) {
        val items = Options.styles.toTypedArray()
        AlertDialog.Builder(this).setTitle("Picture style for new episodes")
            .setSingleChoiceItems(items, Options.styles.indexOf(s.style).coerceAtLeast(0)) { d, which ->
                s.style = items[which]
                Store.save(this, s)
                d.dismiss()
                build()
            }.setNegativeButton("Cancel", null).show()
    }

    /** A small picture of a character as a cartoon. */
    private fun cartoonPortrait(name: String, gender: String, look: String, role: String): Bitmap {
        val w = 340; val h = 492
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF3A2E4D.toInt(), 0xFF1B1526.toInt(), Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        val pose = ToonPose().apply { emotion = "happy"; action = "wave"; actionAmt = 1f; time = 0.4f }
        ToonCharacter(ToonLook.from(name.ifBlank { "x" }, gender, look, role)).draw(c, w * 0.42f, h * 0.95f, h * 0.68f / 600f, pose)
        return b
    }
}
