package com.lontum.dramareels

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.switchmaterial.SwitchMaterial
import java.io.File

/** Write (or let the AI write) a funny script, then turn it into one cartoon video. */
class ScriptActivity : AppCompatActivity() {

    private lateinit var scriptBox: android.widget.EditText
    private lateinit var status: TextView
    private lateinit var bar: ProgressBar
    private lateinit var makeBtn: View
    private lateinit var stopBtn: View
    private lateinit var castRow: LinearLayout
    private lateinit var laugh: SwitchMaterial
    private val prefs by lazy { getSharedPreferences("script", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.title = "New cartoon video"
        val (root, col) = Ui.page(this)
        setContentView(root)

        col.addView(Ui.title(this, "Make a cartoon video"))
        col.addView(Ui.text(this, "Write your script below, one line per speech. Words in brackets tell the cartoon what to do: (sitting), (lying), (jumps), (angry), (dizzy), (pointing), (laughing), (sleeping), (dies), (eyes closed), (winks), (rolls eyes)... Lines starting with @ describe how a character looks.", 14f))

        val aiRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        aiRow.addView(Ui.button(this, "✨ Write one for me") { askIdea() }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(this@ScriptActivity, 6) })
        aiRow.addView(Ui.button(this, "🎭 Add actions", outlined = true) { direct() }, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(aiRow)

        scriptBox = Ui.input(this, "Title: ...\nDoctor (sitting): Hello! 😃", prefs.getString("draft", ScriptParser.example) ?: "", multiLine = true).apply {
            minLines = 14
            textSize = 15f
        }
        col.addView(scriptBox)
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(Ui.button(this, "👀 See characters", outlined = true) { showCast() }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = Ui.dp(this@ScriptActivity, 6) })
        row2.addView(Ui.button(this, "Example", outlined = true) {
            AlertDialog.Builder(this).setMessage("Replace your script with the example?")
                .setPositiveButton("Replace") { _, _ -> scriptBox.setText(ScriptParser.example) }.setNegativeButton("Cancel", null).show()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        col.addView(row2)
        castRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        col.addView(HorizontalScrollView(this).apply { addView(castRow) })

        laugh = SwitchMaterial(this).apply { text = "End with everyone laughing 😂"; isChecked = prefs.getBoolean("laugh", true) }
        col.addView(laugh)

        makeBtn = Ui.button(this, "▶  Make my cartoon video") { make() }
        col.addView(makeBtn)
        status = Ui.text(this, "", 14f)
        col.addView(status)
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; visibility = View.GONE }
        col.addView(bar)
        stopBtn = Ui.button(this, "Stop", outlined = true) { ComicJob.cancel() }.apply { visibility = View.GONE }
        col.addView(stopBtn)
    }

    override fun onResume() {
        super.onResume()
        ComicJob.listener = { runOnUiThread { refresh() } }
        refresh()
    }

    override fun onPause() {
        super.onPause()
        ComicJob.listener = null
        prefs.edit().putString("draft", scriptBox.text.toString()).putBoolean("laugh", laugh.isChecked).apply()
    }

    private fun refresh() {
        val running = ComicJob.running
        makeBtn.isEnabled = !running
        bar.visibility = if (running) View.VISIBLE else View.GONE
        stopBtn.visibility = if (running) View.VISIBLE else View.GONE
        if (running) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            status.text = ComicJob.status + "\nKeep the app open and the screen on."
            bar.progress = ComicJob.percent
            return
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ComicJob.error?.let { status.text = if (it == "Stopped.") it else "Sorry: $it"; ComicJob.error = null }
        ComicJob.result?.let { f ->
            ComicJob.result = null
            status.text = "Done! 🎉" + (if (ComicJob.warning.isEmpty()) "" else "\n" + ComicJob.warning)
            if (ComicJob.warning.isNotEmpty()) Toast.makeText(this, ComicJob.warning, Toast.LENGTH_LONG).show()
            startActivity(Intent(this, VideoActivity::class.java).putExtra("path", f.absolutePath))
        }
    }

    private fun make() {
        val script = ScriptParser.parse(scriptBox.text.toString())
        if (script.lineCount == 0) {
            Toast.makeText(this, "Write at least one line like:  Doctor: Hello! 😃", Toast.LENGTH_LONG).show(); return
        }
        prefs.edit().putString("draft", scriptBox.text.toString()).apply()
        ComicJob.start(this, script, laugh.isChecked)
        refresh()
    }

    private fun showCast() {
        val script = ScriptParser.parse(scriptBox.text.toString())
        castRow.removeAllViews()
        if (script.cast.isEmpty()) { Toast.makeText(this, "No characters found yet.", Toast.LENGTH_SHORT).show(); return }
        val voices = VoiceCast.pick(script.cast)
        status.text = "Tap a character to choose another voice."
        for (cm in script.cast) {
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, Ui.dp(this@ScriptActivity, 8), Ui.dp(this@ScriptActivity, 8), 0) }
            box.addView(ImageView(this).apply {
                setImageBitmap(portrait(cm))
                layoutParams = LinearLayout.LayoutParams(Ui.dp(this@ScriptActivity, 120), Ui.dp(this@ScriptActivity, 180))
            })
            box.addView(Ui.text(this, cm.name + "\n🎙 " + (voices[cm.name.lowercase()] ?: ""), 13f))
            box.setOnClickListener { chooseVoice(cm, voices[cm.name.lowercase()] ?: "") }
            castRow.addView(box)
        }
    }

    private fun chooseVoice(cm: CastMember, now: String) {
        val list = VoiceCast.all.filter { it.male == cm.gender.startsWith("m") }
        var at = list.indexOfFirst { it.name == now }.coerceAtLeast(0)
        val d = AlertDialog.Builder(this).setTitle("Voice for ${cm.name}")
            .setSingleChoiceItems(list.map { it.name + " – " + it.about }.toTypedArray(), at) { _, i -> at = i }
            .setPositiveButton("Use this voice") { _, _ ->
                scriptBox.setText(VoiceCast.choose(scriptBox.text.toString(), cm, list[at].name)); showCast()
            }
            .setNeutralButton("▶ Listen", null).setNegativeButton("Cancel", null).show()
        // listening must not close the list
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { b ->
            VoiceSample.play(this, Prefs(this).apiKey, list[at].name) { (b as TextView).text = if (it.startsWith("Loading")) "Loading..." else "▶ Listen"
                if (it.startsWith("Sorry")) Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
        }
    }

    private fun portrait(cm: CastMember): Bitmap {
        val w = 300; val h = 450
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFFF3E6CC.toInt(), 0xFFD9BE96.toInt(), Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        val ch = StickCharacter(ToonLook.from(cm.name, cm.gender, cm.look))
        val rig = ch.newRig()
        rig.update(StickGoal().apply { emotion = "happy"; action = "wave"; time = 0.4f; turn = 0.6f }, 0f)
        ch.draw(c, w * 0.45f, h * 0.95f, h * 0.70f / 535f, rig)
        return b
    }

    // ------------------------------------------------------------ AI helpers
    private fun askIdea() {
        val p = Prefs(this)
        if (p.apiKey.isBlank()) { needKey(); return }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; val d = Ui.dp(this@ScriptActivity, 16); setPadding(d, d, d, 0) }
        val idea = Ui.input(this, "e.g. a patient tells his doctor how his family tree made him crazy", prefs.getString("idea", "") ?: "", multiLine = true)
        val lang = Ui.spinner(this, listOf("English", "Pidgin English", "French", "English and Pidgin mix"), prefs.getInt("lang", 0))
        box.addView(Ui.text(this, "What is the funny story about?", 14f)); box.addView(idea)
        box.addView(Ui.text(this, "Language", 14f)); box.addView(lang)
        AlertDialog.Builder(this).setTitle("Write a script for me").setView(box)
            .setPositiveButton("Write it") { _, _ ->
                val i = idea.text.toString().trim().ifBlank { "a funny everyday misunderstanding" }
                prefs.edit().putString("idea", i).putInt("lang", lang.selectedItemPosition).apply()
                runAi("Writing a funny script...", ComicPrompts.write(i, lang.selectedItem.toString()))
            }.setNegativeButton("Cancel", null).show()
    }

    private fun direct() {
        if (Prefs(this).apiKey.isBlank()) { needKey(); return }
        val text = scriptBox.text.toString().trim()
        if (text.isEmpty()) { Toast.makeText(this, "Write or paste your script first.", Toast.LENGTH_LONG).show(); return }
        runAi("Adding actions and emotions...", ComicPrompts.direct(text))
    }

    private fun runAi(label: String, prompt: String) {
        status.text = label
        bar.visibility = View.VISIBLE; bar.isIndeterminate = true
        val p = Prefs(this)
        Thread {
            val res = try { Result.success(GeminiClient(p.apiKey, p.model).generateJson(prompt).optString("script")) } catch (e: Exception) { Result.failure(e) }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                bar.isIndeterminate = false; bar.visibility = View.GONE
                res.onSuccess {
                    if (it.isBlank()) status.text = "The AI gave an empty answer. Please try again."
                    else { scriptBox.setText(it.trim()); status.text = "Done. Read it, change anything you like, then make the video."; showCast() }
                }.onFailure { status.text = "AI error: ${it.message}" }
            }
        }.start()
    }

    private fun needKey() {
        AlertDialog.Builder(this).setMessage("The AI helpers need your free Gemini key (Settings). You can still make videos from your own script without it.")
            .setPositiveButton("Open Settings") { _, _ -> startActivity(Intent(this, SettingsActivity::class.java)) }
            .setNegativeButton("Later", null).show()
    }
}
