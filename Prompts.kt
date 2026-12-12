package com.lontum.dramareels

object Prompts {

    fun bible(premise: String, genre: String, setting: String, language: String): String = """
You are the head writer of a hit vertical short-drama studio (1-minute episodes for TikTok, Facebook Reels and YouTube Shorts).
Create a series bible for a NEW ORIGINAL series.

Story idea from the creator: $premise
Genre: $genre
Setting and culture: $setting
Dialogue language: $language

Rules: original characters only (no celebrities, no existing movies or shows). Keep it PG-13: no sex scenes, no graphic violence.
Give 3 or 4 main characters with strong contrasts (hero, love interest or ally, villain or rival).

Return JSON only, in exactly this shape:
{
  "title": "catchy series title, max 6 words",
  "logline": "one gripping sentence",
  "characters": [
    {"name": "first name", "gender": "male or female", "role": "e.g. heroine, villain",
     "look": "fixed visual description reused in every picture: age, skin tone, face, hair, build, signature outfit. Max 35 words."}
  ]
}
""".trimIndent()

    fun episode(s: Series, number: Int): String {
        val cast = s.characters.joinToString("\n") { "- ${it.name} (${it.gender}, ${it.role}): ${it.look}" }
        val previous = s.episodes.filter { it.number < number }.sortedBy { it.number }.takeLast(8)
            .joinToString("\n") { "Episode ${it.number} \"${it.title}\": ${it.summary}" }
            .ifBlank { "None. This is the first episode: hook the viewer and introduce the main conflict fast." }
        val lang = when {
            s.language.startsWith("French") -> "French"
            s.language.startsWith("Cameroon Pidgin") -> "Cameroon Pidgin English (keep it easy to read aloud)"
            else -> "simple, natural English"
        }
        return """
You write viral vertical short dramas. Write EPISODE $number of the series below.

SERIES: ${s.title}
LOGLINE: ${s.logline}
GENRE: ${s.genre}
SETTING: ${s.setting}
CHARACTERS (use these exact names):
$cast

STORY SO FAR:
$previous

RULES:
- Continue the story logically from the story so far. Keep characters consistent.
- The very first line must be a powerful hook that stops scrolling.
- 6 to 8 scenes. Each scene has 2 to 4 lines. Each line is max 18 words.
- Whole episode about 130 to 190 spoken words (about 70 seconds).
- "speaker" is either "Narrator" or one of the character names exactly.
- Mostly dialogue, with short narrator lines only where needed.
- End on a strong cliffhanger that makes viewers want the next part.
- Dialogue language: $lang.
- PG-13 only: no sex, no graphic violence, no hate.
- "visual" describes ONE cinematic camera shot for a still picture: place, time of day, lighting, camera angle, who is in frame, what they are doing, their facial expressions. No dialogue and no written text in it.

Return JSON only, in exactly this shape:
{
  "title": "episode title, max 6 words",
  "summary": "3 sentences of what happened, including the cliffhanger (used to continue the story later)",
  "scenes": [
    {"visual": "...", "characters": ["Name"], "lines": [{"speaker": "Narrator", "text": "..."}]}
  ],
  "cliffhanger": "short on-screen question or teaser for the end card, max 8 words",
  "caption": "social media caption with a hook, max 150 characters, ending with: Part ${number + 1} coming soon!",
  "hashtags": "10 hashtags in one line including #shortdrama #drama #AIgenerated"
}
""".trimIndent()
    }

    fun imagePrompt(s: Series, scene: SceneScript): String {
        val style = when (s.style) {
            "Anime" -> "anime style illustration, detailed, vibrant"
            "3D animated cartoon" -> "3D animated movie style render, expressive characters, soft lighting"
            "Comic book" -> "comic book art, bold ink lines, dramatic colors"
            else -> "photorealistic cinematic movie still, 35mm film, shallow depth of field"
        }
        val inScene = s.characters.filter { c ->
            scene.characters.any { it.trim().equals(c.name, ignoreCase = true) } ||
                scene.visual.contains(c.name, ignoreCase = true)
        }
        val people = inScene.joinToString(" ") { c ->
            val who = if (c.isMale) "a man" else "a woman"
            "${c.name} is $who: ${c.look}."
        }
        return "$style, vertical portrait composition. Setting: ${s.setting}. ${scene.visual} $people " +
            "Dramatic emotional lighting, sharp focus, high detail. No text, no letters, no watermark, no subtitles."
    }
}
