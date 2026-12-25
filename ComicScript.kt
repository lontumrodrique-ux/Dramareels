package com.lontum.dramareels

/**
 * A single cartoon video written as a simple script, for example:
 *
 *   Title: How I went crazy 🤯
 *   @Doctor: old man, grey hair, round glasses, moustache, white lab coat
 *   @Patient: man, 35, messy spiky hair, blue shirt
 *   Place: office
 *   Doctor (sitting, writing): So... how did you end up going crazy? 🤔
 *   Patient (lying, dizzy): Doctor, I married a widow with a grown-up daughter. 💍
 *   Patient (jumps up, pointing): Then my father married that daughter! 😃
 *
 * Words in brackets are directions: how the character sits/stands, feels and moves.
 */
data class CastMember(var name: String, var gender: String, var look: String, var voice: String = "")

data class ComicLine(val speaker: String?, val text: String, val emotion: String, val action: String, val stance: String?)

data class ComicScene(val place: String, val night: Boolean, val lines: MutableList<ComicLine> = mutableListOf())

data class ComicScript(val title: String, val cast: List<CastMember>, val scenes: List<ComicScene>) {
    val lineCount: Int get() = scenes.sumOf { it.lines.size }
}

object ScriptParser {

    val example = """Title: How I went crazy 🤯
@Doctor: old man, grey hair, round glasses, moustache, white lab coat
@Patient: man, 35, messy spiky hair, blue shirt
Place: office
Doctor (sitting, writing): So... how did you end up going crazy? 🤔
Patient (lying, dizzy): Doctor, I married a widow with a grown-up daughter. 💍
Patient (jumps up, pointing): Then my father married that daughter! 😃
Patient (happy, talk): So my father became my son-in-law. 😄
Doctor (sitting, shocked): Wait... what? 😳
Patient (laughing): And my stepdaughter became my stepmother! 😅
Doctor (sitting, facepalm): Good lord! 😫
Patient (dizzy, shrug): Which makes me... my own grandpa! 🤯
Doctor (stands, angry, pointing): Get out, you rascal! You'll drive me crazy too! 😡"""

    private val femaleWords = listOf(
        "mama", "mami", "mother", "mum", "mom", "wife", "girl", "sister", "aunt", "madam", "mrs", "miss", "lady",
        "woman", "queen", "grandma", "granny", "bride", "daughter", "nurse", "female", "she ", "her ", "girlfriend", "maid", "princess"
    )

    fun isFemale(name: String, look: String): Boolean {
        val t = " " + (name + " " + look).lowercase() + " "
        if (Regex("\\b(man|boy|male|father|papa|husband|brother|uncle|grandpa|king|sir|mr|he|his|groom|son)\\b").containsMatchIn(look.lowercase())) return false
        return femaleWords.any { t.contains(it) }
    }

    /** A sensible cartoon look when the script does not describe a character. */
    fun defaultLook(name: String, female: Boolean): String {
        val n = name.lowercase()
        return when {
            n == "lontum" -> "man, 28, short black hair, orange t-shirt"
            n.contains("doctor") || n.contains("doc") || n.contains("professor") -> if (female) "woman, 45, bun, glasses, white lab coat" else "old man, 62, grey hair, round glasses, moustache, white lab coat"
            n.contains("nurse") -> "woman, 30, bun, white coat"
            n.contains("judge") || n.contains("magistrate") -> if (female) "woman, 55, glasses, red judge robe, court wig" else "old man, 65, glasses, red judge robe, court wig"
            n.contains("lawyer") || n.contains("barrister") || n.contains("attorney") -> if (female) "woman, 40, black court gown, court wig" else "man, 42, black court gown, court wig"
            n.contains("boss") || n.contains("ceo") || n.contains("manager") -> if (female) "woman, 40, bun, red suit" else "man, 45, bald, beard, navy suit, red tie, heavy"
            n.contains("pastor") || n.contains("priest") -> "man, 50, short hair, black suit, white shirt"
            n.contains("teacher") -> if (female) "woman, 35, braids, glasses, green dress" else "man, 38, short hair, glasses, white shirt, blue tie"
            n.contains("police") || n.contains("officer") -> "man, 40, short hair, navy uniform shirt"
            n.contains("mama") || n.contains("mother") || n.contains("mum") || n.contains("mami") -> "woman, 55, plump, kaba with yellow headwrap, green"
            n.contains("papa") || n.contains("father") || n.contains("dad") -> "old man, 60, grey hair, beard, brown traditional gown"
            n.contains("grand") -> if (female) "old woman, 70, grey hair, headwrap, purple kaba" else "old man, 75, grey hair, beard, white traditional gown"
            n.contains("boy") || n.contains("son") || n.contains("kid") || n.contains("junior") || n.contains("pupil") || n.contains("student") -> "boy, 10, short hair, school uniform"
            n.contains("girl") || n.contains("daughter") -> "girl, 10, afro, school uniform"
            n.contains("patient") || n.contains("crazy") -> "man, 35, messy spiky hair, blue shirt"
            female -> "woman, 28, braids, red dress"
            else -> "man, 30, short hair, blue shirt"
        }
    }

    // ------------------------------------------------------------ direction words
    fun stanceOf(w: String): String? = when {
        Regex("\\b(sit|sits|sitting|seated|sat|on (a|the) chair)\\b").containsMatchIn(w) -> "sit"
        Regex("\\b(lie|lies|lying|laying|lying down|reclin\\w*|on (the|a) (couch|bed|sofa))\\b").containsMatchIn(w) -> "lie"
        Regex("\\b(stand|stands|standing|gets up|stands up|jumps up|rises|get up)\\b").containsMatchIn(w) -> "stand"
        else -> null
    }

    fun emotionOf(w: String): String? = when {
        Regex("\\b(dies|dead|dying breath|died|passes away|stops breathing|unconscious)\\b").containsMatchIn(w) -> "dead"
        Regex("asleep|sleep(s|ing)\\b|snor|dozes|dozing").containsMatchIn(w) -> "asleep"
        Regex("dizz|crazy|confus|mad eyes|spiral|madness").containsMatchIn(w) -> "dizzy"
        Regex("laugh|giggl|lol|haha").containsMatchIn(w) -> "laugh"
        Regex("angr|furious|rage|mad\\b|annoyed|shout|yell|fum").containsMatchIn(w) -> "angry"
        Regex("shock|surpris|stunn|gasp|amaz").containsMatchIn(w) -> "shocked"
        Regex("scar|afraid|fear|nervous|worri|panic|terrif").containsMatchIn(w) -> "scared"
        Regex("sad|cry|crying|tear|upset|sorry|heartbroken|weep").containsMatchIn(w) -> "sad"
        Regex("love|blush|romantic|shy|in love|dreamy").containsMatchIn(w) -> "love"
        Regex("smug|proud|sly|cunning|evil|smirk|arrogant").containsMatchIn(w) -> "smug"
        Regex("happ|smil|excit|joy|cheer|glad|grin").containsMatchIn(w) -> "happy"
        Regex("calm|neutral|serious|normal").containsMatchIn(w) -> "neutral"
        else -> null
    }

    /** What the character does. Moving and a pose can go together: "jump+point", "walk_in+wave". */
    fun actionOf(w: String): String? {
        val move = when {
            Regex("enter|walks? in|comes? in|arriv|runs? in").containsMatchIn(w) -> "walk_in"
            Regex("leav|exit|walks? out|goes out|walks? away|storms? out|runs? (out|away)").containsMatchIn(w) -> "walk_out"
            Regex("\\bjump").containsMatchIn(w) -> "jump"
            else -> null
        }
        val pose = poseOf(w)
        val eyes = when {
            Regex("(eyes? (closed|shut)|(closes?|closing|shuts?) (his|her|their)? ?eyes)").containsMatchIn(w) -> "eyes_closed"
            Regex("\\bwink").containsMatchIn(w) -> "wink"
            Regex("roll(s|ing)? (his |her |their )?eyes|eye roll").containsMatchIn(w) -> "roll_eyes"
            else -> null
        }
        if (eyes != null) return listOfNotNull(move, pose, eyes).joinToString("+")
        return if (move != null && pose != null && pose != "talk") "$move+$pose" else move ?: pose
    }

    private fun poseOf(w: String): String? = when {
        Regex("gavel|hammer").containsMatchIn(w) -> "gavel"
        Regex("wav|greet").containsMatchIn(w) -> "wave"
        Regex("point|accus").containsMatchIn(w) -> "point"
        Regex("cross|fold").containsMatchIn(w) -> "cross_arms"
        Regex("hip").containsMatchIn(w) -> "hands_on_hips"
        Regex("shrug").containsMatchIn(w) -> "shrug"
        Regex("facepalm|face palm|head in hand").containsMatchIn(w) -> "facepalm"
        Regex("phone|call").containsMatchIn(w) -> "phone_call"
        Regex("\\bcr(y|ies|ying)|weep|sob").containsMatchIn(w) -> "cry"
        Regex("laugh").containsMatchIn(w) -> "laugh"
        Regex("scratch").containsMatchIn(w) -> "scratch_head"
        Regex("think|wonder|\\bchin\\b|ponder").containsMatchIn(w) -> "think"
        Regex("pray|beg|plead").containsMatchIn(w) -> "pray"
        Regex("danc|celebrat").containsMatchIn(w) -> "dance"
        Regex("writ|note|draw").containsMatchIn(w) -> "write"
        Regex("clap").containsMatchIn(w) -> "clap"
        Regex("shock|gasp").containsMatchIn(w) -> "shocked"
        Regex("talk|speak|say").containsMatchIn(w) -> "talk"
        else -> null
    }

    private fun emotionFromEmoji(t: String): String? = when {
        Regex("[😂🤣😆😹]").containsMatchIn(t) -> "laugh"
        Regex("[😡😠🤬👿💢]").containsMatchIn(t) -> "angry"
        Regex("[🤯😵🌀]").containsMatchIn(t) -> "dizzy"
        Regex("[😱😨😰😧]").containsMatchIn(t) -> "scared"
        Regex("[😳😮😲😯⁉❗]").containsMatchIn(t) -> "shocked"
        Regex("[😢😭😞😔💔😫😩]").containsMatchIn(t) -> "sad"
        Regex("[😍🥰😘❤💕]").containsMatchIn(t) -> "love"
        Regex("[😏😎]").containsMatchIn(t) -> "smug"
        Regex("[😀😃😄😁😊🙂😅]").containsMatchIn(t) -> "happy"
        else -> null
    }

    /** Text the voice should read: no emoji or stage directions. */
    fun spoken(text: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val skip = cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2190..0x21FF || cp in 0x2B00..0x2BFF ||
                cp == 0xFE0F || cp == 0x200D || cp in 0x1F1E6..0x1F1FF || cp == 0x2049 || cp == 0x203C || cp in 0xE0020..0xE007F
            if (!skip) sb.appendCodePoint(cp)
            i += Character.charCount(cp)
        }
        return sb.toString().replace(Regex("\\*[^*]*\\*"), " ").replace(Regex("\\s+"), " ").trim()
    }

    private val speakerLine = Regex("^([^:()\\[\\]]{1,32}?)\\s*(?:\\(([^)]*)\\))?\\s*[:：]\\s*(.+)$")

    fun parse(text: String): ComicScript {
        var title = ""
        val cast = LinkedHashMap<String, CastMember>()
        val scenes = ArrayList<ComicScene>()
        fun current(): ComicScene {
            if (scenes.isEmpty()) scenes.add(ComicScene("living_room", false))
            return scenes.last()
        }
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue
            val low = line.lowercase()
            when {
                low.startsWith("title:") -> { title = line.substringAfter(":").trim(); continue }
                line.startsWith("@") && line.contains(Regex("[:=]")) -> {
                    val name = line.substring(1).split(Regex("[:=]"), 2)[0].trim()
                    val (look, voice) = VoiceCast.split(line.split(Regex("[:=]"), 2).getOrElse(1) { "" }.trim())
                    if (name.isNotEmpty()) cast[name.lowercase()] = CastMember(name, if (isFemale(name, look)) "female" else "male", look, voice)
                    continue
                }
                Regex("^(place|scene|location|setting)\\s*[:\\-]").containsMatchIn(low) || (line.startsWith("[") && line.endsWith("]")) -> {
                    val v = line.substringAfter(":", line).trim('[', ']', ' ', '-')
                    scenes.add(ComicScene(ToonSets.normalise(v.substringBefore(",").trim(), v), Regex("night|evening|dark").containsMatchIn(v.lowercase())))
                    continue
                }
            }
            val m = speakerLine.find(line)
            val nameRaw = m?.groupValues?.get(1)?.trim()
            if (m != null && nameRaw != null && nameRaw.split(" ").size <= 4 && !nameRaw.contains(Regex("[.!?,]"))) {
                val isNarr = nameRaw.lowercase() in listOf("narrator", "narration", "voice", "caption")
                val hints = m.groupValues[2].lowercase()
                val words = m.groupValues[3].trim()
                val stance = stanceOf(hints)
                var emotion = emotionOf(hints) ?: emotionFromEmoji(words) ?: "neutral"
                var action = actionOf(hints) ?: if (emotion == "laugh") "laugh" else "talk"
                if (action == "talk" && hints.contains("shock")) action = "shocked"
                if (emotion == "neutral" && "cry" in action) emotion = "sad"
                val finalStance = stance ?: if (listOf("jump", "walk_in", "walk_out", "dance").any { it in action }) "stand" else null
                if (!isNarr && !cast.containsKey(nameRaw.lowercase())) {
                    cast[nameRaw.lowercase()] = CastMember(nameRaw, if (isFemale(nameRaw, "")) "female" else "male", "")
                }
                current().lines.add(ComicLine(if (isNarr) null else nameRaw, words, emotion, action, finalStance))
            } else {
                current().lines.add(ComicLine(null, line, emotionFromEmoji(line) ?: "neutral", "talk", null))
            }
        }
        for (c in cast.values) if (c.look.isBlank()) c.look = defaultLook(c.name, c.gender == "female")
        val used = scenes.filter { it.lines.isNotEmpty() }
        return ComicScript(title.ifBlank { "Funny moment 😂" }, cast.values.toList(), used)
    }
}
