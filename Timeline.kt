package com.lontum.dramareels

/** One scene of an episode script returned by the AI. */
data class SceneScript(
    val visual: String,
    val characters: List<String>,
    val lines: List<Line>,
    val place: String = "",
    val night: Boolean = false
)

/** One spoken line. Emotion and action are used by the animated cartoon style. */
data class Line(val speaker: String, val text: String, val emotion: String = "neutral", val action: String = "talk")

class Segment(
    val start: Long, val end: Long, var holdEnd: Long, val speaker: String?, val colorIndex: Int, val text: String,
    val emotion: String = "neutral", val action: String = "talk", val stance: String? = null
)

class SceneSpan(val start: Long, var end: Long)

class Timeline(val segments: List<Segment>, val scenes: List<SceneSpan>, val endCardStart: Long, val total: Long) {
    fun sceneAt(s: Long): Int {
        for (i in scenes.indices.reversed()) if (s >= scenes[i].start) return i
        return 0
    }
}
