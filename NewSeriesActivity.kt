package com.lontum.dramareels

import android.app.ProgressDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.random.Random

class NewSeriesActivity : AppCompatActivity() {
    private val scope: CoroutineScope = MainScope()

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (root, col) = Ui.page(this)
        setContentView(root)

        col.addView(Ui.title(this, "New drama series"))
        col.addView(Ui.heading(this, "Story idea"))
        val idea = Ui.input(this, "e.g. A poor girl returns a lost bag of money to a billionaire...", multiLine = true)
        col.addView(idea)
        col.addView(Ui.button(this, "Give me a random idea", outlined = true) {
            idea.setText(Options.randomIdeas.random())
        })

        col.addView(Ui.heading(this, "Genre"))
        val genre = Ui.spinner(this, Options.genres)
        col.addView(genre)

        col.addView(Ui.heading(this, "Setting"))
        val setting = Ui.input(this, "Where it happens", "Modern-day Cameroon (Bamenda and Douala)")
        col.addView(setting)

        col.addView(Ui.heading(this, "Dialogue language"))
        val lang = Ui.spinner(this, Options.languages)
        col.addView(lang)

        col.addView(Ui.heading(this, "Picture style"))
        col.addView(Ui.text(this, "Animated cartoon: talking, moving characters made on your phone. Free, and no picture server needed.", 13f))
        val style = Ui.spinner(this, Options.styles)
        col.addView(style)

        col.addView(Ui.button(this, "Create series") {
            val premise = idea.text.toString().trim()
            if (premise.length < 10) {
                Toast.makeText(this, "Write a short story idea first (or tap random idea).", Toast.LENGTH_LONG).show()
                return@button
            }
            val prefs = Prefs(this)
            if (prefs.apiKey.isBlank()) {
                startActivity(Intent(this, SettingsActivity::class.java))
                Toast.makeText(this, "Add your free Gemini key first.", Toast.LENGTH_LONG).show()
                return@button
            }
            val g = genre.selectedItem.toString()
            val st = setting.text.toString().ifBlank { "Modern-day Africa" }
            val l = lang.selectedItem.toString()
            val sty = style.selectedItem.toString()
            val dlg = ProgressDialog(this).apply {
                setMessage("Creating your characters...")
                setCancelable(false)
                show()
            }
            scope.launch {
                try {
                    val j = withContext(Dispatchers.IO) {
                        GeminiClient(prefs.apiKey, prefs.model).generateJson(Prompts.bible(premise, g, st, l))
                    }
                    val chars = mutableListOf<DramaCharacter>()
                    j.optJSONArray("characters")?.let { a ->
                        for (i in 0 until a.length()) chars.add(DramaCharacter.fromJson(a.getJSONObject(i)))
                    }
                    if (chars.isEmpty()) throw IllegalStateException("The AI did not create characters. Try again.")
                    val s = Series(
                        id = UUID.randomUUID().toString().take(12),
                        title = j.optString("title", "My Drama"),
                        logline = j.optString("logline", premise),
                        genre = g, premise = premise, setting = st, language = l, style = sty,
                        seed = Random.nextInt(1000, 900000),
                        characters = chars, episodes = mutableListOf(), updated = System.currentTimeMillis()
                    )
                    Store.save(this@NewSeriesActivity, s)
                    dlg.dismiss()
                    startActivity(Intent(this@NewSeriesActivity, SeriesActivity::class.java).putExtra("id", s.id))
                    finish()
                } catch (e: Exception) {
                    dlg.dismiss()
                    AlertDialog.Builder(this@NewSeriesActivity)
                        .setTitle("Could not create series")
                        .setMessage(e.message ?: "Unknown error")
                        .setPositiveButton("OK", null).show()
                }
            }
        })
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
