package com.lontum.dramareels

import org.json.JSONArray
import org.json.JSONObject

data class DramaCharacter(var name: String, var gender: String, var role: String, var look: String) {
    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("gender", gender).put("role", role).put("look", look)

    val isMale: Boolean get() = gender.trim().lowercase().startsWith("m")

    companion object {
        fun fromJson(o: JSONObject) = DramaCharacter(
            o.optString("name", "Unknown"),
            o.optString("gender", "female"),
            o.optString("role", ""),
            o.optString("look", "")
        )
    }
}

data class Episode(
    val number: Int,
    val title: String,
    val summary: String,
    val videoPath: String,
    val caption: String,
    val hashtags: String,
    val created: Long
) {
    fun toJson(): JSONObject = JSONObject()
        .put("number", number).put("title", title).put("summary", summary)
        .put("videoPath", videoPath).put("caption", caption).put("hashtags", hashtags)
        .put("created", created)

    companion object {
        fun fromJson(o: JSONObject) = Episode(
            o.optInt("number", 1), o.optString("title", ""), o.optString("summary", ""),
            o.optString("videoPath", ""), o.optString("caption", ""), o.optString("hashtags", ""),
            o.optLong("created", 0L)
        )
    }
}

class Series(
    val id: String,
    var title: String,
    var logline: String,
    var genre: String,
    var premise: String,
    var setting: String,
    var language: String,
    var style: String,
    var seed: Int,
    val characters: MutableList<DramaCharacter>,
    val episodes: MutableList<Episode>,
    var updated: Long
) {
    val nextEpisodeNumber: Int get() = (episodes.maxOfOrNull { it.number } ?: 0) + 1

    fun toJson(): JSONObject {
        val chars = JSONArray().also { a -> characters.forEach { a.put(it.toJson()) } }
        val eps = JSONArray().also { a -> episodes.forEach { a.put(it.toJson()) } }
        return JSONObject()
            .put("id", id).put("title", title).put("logline", logline).put("genre", genre)
            .put("premise", premise).put("setting", setting).put("language", language)
            .put("style", style).put("seed", seed).put("updated", updated)
            .put("characters", chars).put("episodes", eps)
    }

    companion object {
        fun fromJson(o: JSONObject): Series {
            val chars = mutableListOf<DramaCharacter>()
            o.optJSONArray("characters")?.let { a ->
                for (i in 0 until a.length()) chars.add(DramaCharacter.fromJson(a.getJSONObject(i)))
            }
            val eps = mutableListOf<Episode>()
            o.optJSONArray("episodes")?.let { a ->
                for (i in 0 until a.length()) eps.add(Episode.fromJson(a.getJSONObject(i)))
            }
            return Series(
                o.getString("id"), o.optString("title", "Untitled"), o.optString("logline", ""),
                o.optString("genre", ""), o.optString("premise", ""), o.optString("setting", ""),
                o.optString("language", "English"), o.optString("style", Options.styles[0]),
                o.optInt("seed", 1234), chars, eps, o.optLong("updated", 0L)
            )
        }
    }
}

object Options {
    val genres = listOf(
        "African family drama", "Billionaire romance", "Revenge drama", "Village romance",
        "Betrayal & secrets", "Mystery thriller", "Ghost / supernatural", "Comedy drama",
        "School / campus drama", "Rags to riches"
    )
    val languages = listOf("English", "Cameroon Pidgin (read by English voice)", "French")
    const val CARTOON = "Animated cartoon (free, made on your phone)"
    val styles = listOf(CARTOON, "Realistic cinematic photo", "Anime", "3D animated cartoon", "Comic book")

    /** Animated cartoon episodes are drawn on the phone: no picture server needed. */
    fun isCartoon(style: String) = style.startsWith("Animated cartoon")
    val captionSizes = listOf("Small", "Medium", "Large")

    val randomIdeas = listOf(
        "A poor market girl in Bamenda returns a lost bag full of money, not knowing it belongs to the billionaire who will change her life.",
        "On her wedding day, a bride discovers the groom's mother is the woman who abandoned her as a baby.",
        "A humble phone repairer finds a secret video on a customer's phone that could bring down a powerful politician.",
        "Twin sisters separated at birth meet as rivals for the same job at a Douala oil company.",
        "A village chief's son pretends to be poor to find a wife who loves him for himself.",
        "A maid is accused of stealing her rich employer's necklace, but the real thief is inside the family.",
        "A young teacher posted to a remote village school uncovers why every teacher before her ran away.",
        "A struggling taxi driver picks up a mysterious woman every night at exactly 2 a.m."
    )
}
