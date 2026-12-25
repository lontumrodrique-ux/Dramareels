package com.lontum.dramareels

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Free, on-phone cartoon characters. Everything is drawn with vector shapes, so there is no
 * download and no paid API. A character's look comes from its written description
 * (skin, hair, outfit, colours, glasses, beard...), so the same person looks the same in every episode.
 */
enum class Hair { SHORT, CURLY, AFRO, BRAIDS, BUN, LONG, PONYTAIL, LOCS, BALD, WILD, SIDES }
enum class Outfit { SHIRT, TSHIRT, SUIT, DRESS, TRADITIONAL, UNIFORM }
enum class Age { CHILD, YOUNG, ADULT, OLD }
enum class Build { SLIM, AVERAGE, HEAVY }

data class ToonLook(
    val male: Boolean,
    val skin: Int,
    val hair: Hair,
    val hairColor: Int,
    val outfit: Outfit,
    val color1: Int,
    val color2: Int,
    val age: Age,
    val build: Build,
    val beard: Boolean,
    val glasses: Boolean,
    val earrings: Boolean,
    val headwrap: Boolean,
    val coat: Boolean = false,       // doctor's / scientist's white coat
    val mustache: Boolean = false,
    val skinGiven: Boolean = false,  // the description names a skin colour
    val hairGiven: Boolean = false,  // the description names a hairstyle
    val outfitGiven: Boolean = false,
    val shorts: Boolean = false,
    val bare: Boolean = false,       // shirtless
    val swimsuit: Boolean = false,
    val robe: Boolean = false,       // judge's or lawyer's gown with white bands
    val wig: Boolean = false,        // white court wig
    val judge: Boolean = false,
    val print: String = ""           // name written on the T-shirt
) {
    companion object {
        private val skins = intArrayOf(0xFF5A3420.toInt(), 0xFF6E4029.toInt(), 0xFF7F4B2F.toInt(), 0xFF8D5A38.toInt(), 0xFF9C6644.toInt())
        private val palette = intArrayOf(
            0xFFD7263D.toInt(), 0xFF1B4F9C.toInt(), 0xFF2E933C.toInt(), 0xFFF2A541.toInt(), 0xFF6A3FA0.toInt(),
            0xFF0E7C86.toInt(), 0xFFE36397.toInt(), 0xFF1F2A44.toInt(), 0xFFB5542B.toInt(), 0xFF8B1E3F.toInt()
        )
        private val colorWords = linkedMapOf(
            "maroon" to 0xFF7A1F2B.toInt(), "burgundy" to 0xFF7A1F2B.toInt(), "navy" to 0xFF1F2A55.toInt(),
            "teal" to 0xFF0E7C86.toInt(), "turquoise" to 0xFF1AA6A6.toInt(), "cream" to 0xFFEFE3C8.toInt(),
            "beige" to 0xFFD9C3A0.toInt(), "khaki" to 0xFFB8A473.toInt(), "gold" to 0xFFD4A22B.toInt(),
            "silver" to 0xFFB8BCC4.toInt(), "purple" to 0xFF6A3FA0.toInt(), "violet" to 0xFF7A4FC0.toInt(),
            "pink" to 0xFFE36397.toInt(), "orange" to 0xFFEE7B30.toInt(), "yellow" to 0xFFF2C230.toInt(),
            "green" to 0xFF2E933C.toInt(), "blue" to 0xFF2364B8.toInt(), "red" to 0xFFD7263D.toInt(),
            "brown" to 0xFF7B4A2A.toInt(), "grey" to 0xFF7D828C.toInt(), "gray" to 0xFF7D828C.toInt(),
            "white" to 0xFFF4F1EA.toInt(), "black" to 0xFF23232A.toInt()
        )

        private fun has(t: String, vararg w: String) = w.any { Regex("\\b$it").containsMatchIn(t) }

        /** Reads a character's written look and turns it into a cartoon design. */
        fun from(name: String, gender: String, look: String, role: String = ""): ToonLook {
            val raw = (look + " " + role).lowercase()
            val male = gender.trim().lowercase().startsWith("m")
            val h = abs((name.lowercase() + gender).hashCode())

            val ageNum = Regex("\\b(\\d{1,2})\\s*(?:-?\\s*years?|-?\\s*yr|s\\b|'s)").find(raw)?.groupValues?.get(1)?.toIntOrNull()
                ?: Regex("^\\s*(\\d{1,2})\\b").find(raw)?.groupValues?.get(1)?.toIntOrNull()
            // "24-year-old woman" must not read as "old woman"
            val t = raw.replace(Regex("\\d+\\s*-?\\s*years?\\s*-?\\s*old"), " ")
            val skin = when {
                has(t, "very dark", "deep", "ebony", "dark-skinned", "dark skin", "dark complexion") -> skins[0]
                has(t, "dark") -> skins[1]
                has(t, "light-skinned", "light skin", "fair", "pale", "white", "caucasian") -> 0xFFE8B48F.toInt()
                has(t, "light", "yellow skin", "olive") -> skins[4]
                has(t, "caramel", "brown", "medium", "tan", "chocolate") -> skins[2]
                else -> skins[h % skins.size]
            }
            val age = when {
                has(t, "child", "kid", "little girl", "little boy", "toddler") || (ageNum != null && ageNum < 13) -> Age.CHILD
                has(t, "elderly", "old man", "old woman", "grandmother", "grandfather", "grandma", "grandpa", "aged") || (ageNum != null && ageNum >= 58) -> Age.OLD
                has(t, "teen", "student", "young") || (ageNum != null && ageNum < 25) -> Age.YOUNG
                else -> Age.ADULT
            }
            val build = when {
                has(t, "heavy", "plump", "fat", "chubby", "stout", "big belly", "pot belly", "potbelly", "large", "curvy", "heavyset") -> Build.HEAVY
                has(t, "slim", "thin", "skinny", "slender", "petite", "lean") -> Build.SLIM
                else -> Build.AVERAGE
            }
            val headwrap = has(t, "headwrap", "head wrap", "headtie", "head tie", "head-tie", "duku", "gele", "turban", "headscarf", "head scarf")
            val hair = when {
                has(t, "bald", "shaved head", "shaven") -> Hair.BALD
                has(t, "spiky", "messy", "wild hair", "crazy hair", "scruffy", "unkempt", "spiked", "rough hair") -> Hair.WILD
                male && has(t, "balding", "receding", "einstein", "wild grey", "wild gray") -> Hair.SIDES
                has(t, "afro") -> Hair.AFRO
                has(t, "braid", "cornrow", "twist") -> Hair.BRAIDS
                has(t, "loc", "dread") -> Hair.LOCS
                has(t, "ponytail", "pony tail") -> Hair.PONYTAIL
                has(t, "bun", "updo") -> Hair.BUN
                has(t, "long hair", "long straight", "weave", "wig", "straight hair", "flowing", "long black hair", "long") && !male -> Hair.LONG
                has(t, "curly", "curls", "kinky") -> if (male) Hair.CURLY else Hair.AFRO
                has(t, "low cut", "low-cut", "fade", "buzz", "crew cut", "short hair", "short") -> if (male) Hair.SHORT else Hair.BUN
                male && age == Age.OLD -> Hair.SIDES
                male -> if (h % 3 == 0) Hair.CURLY else Hair.SHORT
                else -> listOf(Hair.LONG, Hair.LONG, Hair.PONYTAIL, Hair.BUN, Hair.BRAIDS)[h % 5]
            }
            val hairColor = when {
                has(t, "grey", "gray", "white hair", "silver hair", "salt") || age == Age.OLD -> 0xFFB9B6B0.toInt()
                has(t, "blonde", "blond") -> 0xFFE3B95F.toInt()
                has(t, "red hair", "ginger", "auburn") -> 0xFF9A3A1E.toInt()
                has(t, "brown hair") -> 0xFF4A2A18.toInt()
                else -> 0xFF1C1412.toInt()
            }
            val outfit = when {
                has(t, "suit", "blazer", "tuxedo", "jacket and tie", "three-piece") -> Outfit.SUIT
                has(t, "kaba", "agbada", "toghu", "traditional", "wrapper", "kente", "ankara", "boubou", "kaftan", "caftan", "dashiki", "print") -> Outfit.TRADITIONAL
                has(t, "uniform", "school") -> Outfit.UNIFORM
                has(t, "dress", "gown", "skirt") -> Outfit.DRESS
                has(t, "t-shirt", "tshirt", "tee", "hoodie", "jersey", "jeans", "sweater") -> Outfit.TSHIRT
                has(t, "shirt", "polo") -> Outfit.SHIRT
                has(t, "billionaire", "ceo", "boss", "lawyer", "businessman", "manager", "director", "rich") -> Outfit.SUIT
                age == Age.CHILD -> Outfit.UNIFORM
                !male -> Outfit.DRESS
                else -> Outfit.SHIRT
            }
            // colour words that describe skin, hair or eyes are not clothes
            val clothes = t.replace(Regex("\\b[\\w-]+\\s+(?:[\\w-]+\\s+)?(?:skin|skinned|complexion|hair|eyes|beard)\\b"), " ")
            val found = colorWords.entries.filter { Regex("\\b${it.key}\\b").containsMatchIn(clothes) }
                .sortedBy { clothes.indexOf(it.key) }
                // "yellow headwrap, red dress": the headwrap colour is the second colour, not the dress
                .let { l -> val hw = l.firstOrNull { Regex("\\b${it.key}\\s+(head ?wrap|head ?scarf|scarf|head ?tie|gele)").containsMatchIn(clothes) }
                    if (hw != null && l.size > 1) (l - hw).take(1) + hw else l }.map { it.value }
            val judge = has(name.lowercase(), "judge", "magistrate", "justice") || has(raw, "judge", "magistrate")
            val counsel = has(name.lowercase() + " " + raw, "barrister") || (has(name.lowercase(), "lawyer", "attorney", "prosecutor", "advocate") && !has(t, "suit", "shirt", "dress"))
            val robe = judge || counsel || has(t, "court gown", "court robe", "lawyer gown", "lawyer's gown", "legal gown", "robe")
            val wig = judge || counsel || has(t, "court wig", "white wig", "lawyer wig", "legal wig") || (robe && has(t, "wig"))
            val c1 = if (robe) (if (judge) 0xFFB3202E.toInt() else 0xFF26262E.toInt()) else found.getOrNull(0) ?: palette[h % palette.size]
            val c2 = found.getOrNull(1) ?: when (outfit) {
                Outfit.SUIT -> palette[(h / 7 + 3) % palette.size]
                Outfit.UNIFORM -> 0xFF1F4E9C.toInt()
                else -> palette[(h / 3 + 4) % palette.size]
            }
            return ToonLook(
                male, skin, hair, hairColor, if (robe) Outfit.SUIT else outfit, c1, c2, age, build,
                beard = male && has(t, "beard", "goatee", "stubble"),
                glasses = has(t, "glasses", "spectacles", "specs"),
                earrings = !male && !wig && (has(t, "earring", "hoops") || (h % 2 == 0 && age != Age.CHILD)),
                headwrap = headwrap && !wig,
                coat = !robe && has(t, "lab coat", "white coat", "doctor", "nurse", "scientist", "coat", "professor"),
                mustache = male && has(t, "moustache", "mustache"),
                skinGiven = has(t, "skin", "complexion", "dark", "black man", "black woman", "african", "fair", "pale", "caramel", "chocolate", "ebony"),
                hairGiven = has(t, "hair", "afro", "braid", "bun", "bald", "loc", "dread", "ponytail", "curl", "headwrap", "head wrap", "headtie", "spiky", "blonde", "blond", "fade", "low cut", "low-cut", "weave", "wig", "updo"),
                outfitGiven = has(t, "suit", "shirt", "dress", "gown", "kaba", "agbada", "uniform", "t-shirt", "tshirt", "jeans", "coat", "traditional", "wrapper", "shorts", "swim", "bikini", "skirt", "hoodie", "jersey", "polo", "blouse", "top", "trousers", "shirtless", "topless"),
                shorts = has(t, "shorts", "swim trunks", "trunks", "swimming trunks"),
                bare = male && has(t, "shirtless", "topless", "bare chest", "no shirt", "swim shorts", "swim trunks", "trunks"),
                swimsuit = !male && has(t, "swimsuit", "bikini", "swimwear", "bathing suit", "swimming costume"),
                robe = robe, wig = wig, judge = judge
            )
        }
    }
}

/** Everything that changes from frame to frame for one character. */
class ToonPose {
    var facing = 1f            // 1 = facing right, -1 = facing left
    var mouth = 0f             // 0 closed .. 1 wide open
    var mouthRound = 0f        // 0 wide .. 1 round "oo"
    var blink = 0f             // 0 open .. 1 closed
    var lookX = 0f
    var lookY = 0f
    var emotion = "neutral"
    var action = "idle"
    var actionAmt = 0f         // 0..1 how far into the action pose (eases in and out)
    var time = 0f              // seconds, for wiggles
    var talking = false
    var walkPhase = -1f        // >= 0 while walking
    var jump = 0f
}

class ToonCharacter(val look: ToonLook) {

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val r = RectF()

    private val ink = 0xFF261612.toInt()
    private val skin = look.skin
    private val skinDark = shade(look.skin, 0.78f)
    private val skinLight = shade(look.skin, 1.12f)

    // Body measurements (character units; an adult is about 600 tall)
    private val kid = look.age == Age.CHILD
    private val bodyScale = if (kid) 0.66f else if (look.age == Age.OLD) 0.97f else 1f
    private val headScale = if (kid) 1.22f else 1f
    private val wide = when (look.build) { Build.SLIM -> 0.88f; Build.HEAVY -> 1.28f; else -> 1f } * (if (look.male) 1.06f else 0.96f)
    private val hipY = -215f
    private val shY = -385f
    private val upper = 96f
    private val fore = 90f

    /** Height of the top of the head above the feet, for camera framing. */
    val headTop: Float get() = (shY - 20f - 175f * headScale / bodyScale) * bodyScale
    val headCenterY: Float get() = (shY - 20f - 95f * headScale / bodyScale) * bodyScale

    fun draw(c: Canvas, x: Float, y: Float, scale: Float, pose: ToonPose) {
        val t = pose.time
        val em = pose.emotion
        c.save()
        c.translate(x, y)
        // floor shadow
        p.shader = null
        p.color = Color.argb(70, 0, 0, 0)
        val sh = 1f - min(pose.jump, 1f) * 0.4f
        c.drawOval(-90f * scale * wide * sh, -14f * scale, 90f * scale * wide * sh, 14f * scale, p)
        c.scale(scale * bodyScale * pose.facing, scale * bodyScale)
        c.translate(0f, -pose.jump * 120f)

        val walking = pose.walkPhase >= 0f
        val wp = pose.walkPhase
        val breathe = sin(t * 2.1f) * 2.2f
        val laugh = if (em == "laugh" || pose.action == "laugh") sin(t * 26f) * 4f else 0f
        val shake = if (em == "angry" && pose.talking) sin(t * 31f) * 1.6f else 0f
        val bob = (if (walking) -abs(sin(wp * Math.PI.toFloat())) * 9f else 0f) + laugh + breathe * 0.4f
        var lean = when (em) { "sad" -> 3f; "angry" -> 4f; "shocked", "scared" -> -5f; else -> 0f } +
            (if (look.age == Age.OLD) 5f else 0f) + (if (pose.talking) sin(t * 2.7f) * 1.5f else 0f)
        if (pose.action == "dance") lean += sin(t * 6f) * 8f
        if (pose.action == "cry") lean += 6f

        // Legs (not leaning)
        drawLegs(c, walking, wp, pose)

        // Upper body leans around the hips
        c.save()
        c.translate(shake, bob)
        c.rotate(lean, 0f, hipY)

        val arms = armTargets(pose, walking, wp)
        val headX = 8f
        val headY = shY - 20f - 95f * headScale / bodyScale + breathe * 0.3f

        // back hair goes behind the body
        c.save()
        headTransform(c, headX, headY, pose)
        drawBackHair(c)
        c.restore()

        if (!arms.backInFront) drawArm(c, -40f * wide, shY + 6f, arms.bx, arms.by, arms.bElbow, back = true, pose = pose, phone = arms.phone)
        drawTorso(c, breathe, arms.shrug)
        if (arms.backInFront && !arms.backOverHead) drawArm(c, -40f * wide, shY + 6f, arms.bx, arms.by, arms.bElbow, back = true, pose = pose, phone = arms.phone)

        c.save()
        headTransform(c, headX, headY, pose)
        drawHead(c, pose)
        c.restore()

        if (arms.backOverHead) drawArm(c, -40f * wide, shY + 6f, arms.bx, arms.by, arms.bElbow, back = true, pose = pose, phone = arms.phone)
        drawArm(c, 34f * wide, shY + 4f - arms.shrug, arms.fx, arms.fy, arms.fElbow, back = false, pose = pose, phone = false)
        c.restore()
        c.restore()
    }

    private fun headTransform(c: Canvas, hx: Float, hy: Float, pose: ToonPose) {
        val t = pose.time
        var tilt = when (pose.emotion) { "sad" -> 7f; "shocked", "scared" -> -5f; "love" -> -6f; "smug" -> -4f; "angry" -> 4f; else -> 0f }
        if (pose.talking) tilt += sin(t * 3.3f) * 2.5f + pose.mouth * 3f
        if (pose.action == "think") tilt -= 6f
        if (pose.action == "dance") tilt += sin(t * 6f) * 6f
        val neckY = shY - 10f
        c.translate(0f, if (pose.talking) -pose.mouth * 3f else 0f)
        c.rotate(tilt, 4f, neckY)
        c.translate(hx, hy)
        c.scale(headScale / bodyScale, headScale / bodyScale)
    }

    // ------------------------------------------------------------------ arms
    private class Arms(
        val fx: Float, val fy: Float, val fElbow: Float,
        val bx: Float, val by: Float, val bElbow: Float,
        val backInFront: Boolean, val backOverHead: Boolean, val shrug: Float, val phone: Boolean
    )

    private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k

    private fun armTargets(pose: ToonPose, walking: Boolean, wp: Float): Arms {
        val t = pose.time
        val k = pose.actionAmt.coerceIn(0f, 1f)
        val headY = shY - 20f - 95f * headScale / bodyScale
        // resting
        var fx = 42f; var fy = -206f; var bx = -46f * wide; var by = -206f
        if (walking) {
            val s = sin(wp * Math.PI.toFloat() * 2f)
            fx = 40f + s * 55f; fy = -238f + abs(s) * 10f
            bx = -46f - s * 55f; by = -238f + abs(s) * 10f
        }
        if (pose.talking && pose.action in listOf("talk", "idle", "walk_in", "walk_out")) {
            val g = (0.5f + 0.5f * sin(t * 3.1f)) * (0.4f + pose.mouth * 0.9f)
            fx = 92f + 25f * g; fy = -295f - 40f * g
        }
        var tfx = fx; var tfy = fy; var tbx = bx; var tby = by
        var inFront = false; var overHead = false; var shrug = 0f; var phone = false
        var fEl = 1f; var bEl = -1f
        when (pose.action) {
            "wave" -> { tfx = 185f + sin(t * 11f) * 22f; tfy = shY - 150f; fEl = 1f }
            "point" -> { tfx = 220f; tfy = shY + 2f }
            "cross_arms" -> { tfx = -18f; tfy = -298f; tbx = 42f; tby = -304f; inFront = true; fEl = -1f; bEl = 1f }
            "hands_on_hips" -> { tfx = 52f * wide; tfy = -222f; tbx = -54f * wide; tby = -222f; fEl = -1f; bEl = 1f }
            "shrug" -> { tfx = 95f; tfy = -292f; tbx = -88f; tby = -292f; shrug = 12f * k }
            "facepalm" -> { tfx = 48f; tfy = headY + 10f; fEl = 1f }
            "phone_call" -> { tbx = -52f; tby = headY + 22f; inFront = true; overHead = true; phone = true; bEl = 1f }
            "cry" -> { tfx = 44f; tfy = headY + 8f; tbx = 4f; tby = headY + 10f; inFront = true; overHead = true; bEl = 1f }
            "laugh" -> { tfx = 36f; tfy = -270f; tbx = -6f; tby = -266f; inFront = true; bEl = 1f }
            "shocked", "scared" -> { tfx = 112f; tfy = headY + 92f; tbx = -78f; tby = headY + 96f; fEl = 1f; bEl = -1f }
            "think" -> { tfx = 50f; tfy = headY + 70f; fEl = 1f }
            "pray" -> { tfx = 44f; tfy = -352f; tbx = 38f; tby = -350f; inFront = true; bEl = 1f }
            "dance" -> { tfx = 110f; tfy = headY - 60f + sin(t * 6f) * 60f; tbx = -100f; tby = headY - 60f - sin(t * 6f) * 60f; fEl = -1f; bEl = 1f }
            "angry" -> { tfx = 58f; tfy = -248f + sin(t * 20f) * 4f; tbx = -60f; tby = -248f }
            "jump" -> { tfx = 100f; tfy = headY - 90f; tbx = -90f; tby = headY - 90f; fEl = -1f; bEl = 1f }
        }
        if (pose.emotion == "angry" && pose.action == "talk") { tfx = 205f; tfy = shY + 8f } // angry talk = pointing
        fx = lerp(fx, tfx, k); fy = lerp(fy, tfy, k); bx = lerp(bx, tbx, k); by = lerp(by, tby, k)
        return Arms(fx, fy, fEl, bx, by, bEl, inFront && k > 0.35f, overHead && k > 0.35f, shrug, phone && k > 0.5f)
    }

    private fun sleeveColor(): Int = when (look.outfit) {
        Outfit.SUIT -> look.color2.let { if (lum(look.color1) < 0.5f) look.color1 else look.color1 }
        Outfit.DRESS -> skin
        Outfit.UNIFORM -> 0xFFF4F4F0.toInt()
        else -> look.color1
    }

    private fun drawArm(c: Canvas, sx: Float, sy: Float, tx: Float, ty: Float, elbowSide: Float, back: Boolean, pose: ToonPose, phone: Boolean) {
        // 2-bone inverse kinematics: shoulder -> elbow -> hand
        var dx = tx - sx; var dy = ty - sy
        var d = sqrt(dx * dx + dy * dy)
        val maxD = upper + fore - 1f
        if (d > maxD) { dx *= maxD / d; dy *= maxD / d; d = maxD }
        if (d < 30f) d = 30f
        val a = atan2(dy, dx)
        val cosA = ((upper * upper + d * d - fore * fore) / (2f * upper * d)).coerceIn(-1f, 1f)
        val ang = a + elbowSide * acos(cosA)
        val ex = sx + cos(ang) * upper
        val ey = sy + sin(ang) * upper
        val hx = sx + dx
        val hy = sy + dy
        val sleeve = sleeveColor()
        val dim = if (back) 0.82f else 1f
        val armW = 34f * (if (look.build == Build.HEAVY) 1.2f else 1f)
        val sleeveLong = look.outfit == Outfit.SUIT || look.outfit == Outfit.TRADITIONAL
        // outline
        line.shader = null
        line.color = ink
        line.strokeWidth = armW + 8f
        c.drawLine(sx, sy, ex, ey, line)
        c.drawLine(ex, ey, hx, hy, line)
        // upper arm (sleeve), forearm (sleeve or skin)
        line.strokeWidth = armW
        line.color = shade(if (look.outfit == Outfit.DRESS || look.outfit == Outfit.TSHIRT && false) skin else sleeve, dim)
        c.drawLine(sx, sy, ex, ey, line)
        line.color = shade(if (sleeveLong) sleeve else skin, dim)
        line.strokeWidth = armW - (if (sleeveLong) 0f else 5f)
        c.drawLine(ex, ey, hx, hy, line)
        if (!sleeveLong && look.outfit != Outfit.DRESS) {
            // short sleeve edge
            p.shader = null; p.color = shade(sleeve, dim)
            c.drawCircle(ex, ey, armW / 2f, p)
        }
        if (look.outfit == Outfit.TRADITIONAL) {
            p.color = shade(sleeve, dim * 0.92f)
            c.drawCircle(hx - (hx - ex) * 0.18f, hy - (hy - ey) * 0.18f, armW * 0.72f, p)
        }
        // hand
        p.shader = null
        p.color = ink
        c.drawCircle(hx, hy, 19f, p)
        p.color = shade(skin, dim)
        c.drawCircle(hx, hy, 15f, p)
        if (phone) {
            p.color = ink
            c.drawRoundRect(hx - 8f, hy - 34f, hx + 12f, hy + 10f, 5f, 5f, p)
            p.color = 0xFF3A6EA5.toInt()
            c.drawRoundRect(hx - 5f, hy - 31f, hx + 9f, hy + 6f, 3f, 3f, p)
        }
    }

    // ------------------------------------------------------------------ legs
    private fun drawLegs(c: Canvas, walking: Boolean, wp: Float, pose: ToonPose) {
        val trousers = when (look.outfit) {
            Outfit.SUIT -> look.color1
            Outfit.UNIFORM -> if (look.male) look.color2 else skin
            Outfit.DRESS -> skin
            Outfit.TRADITIONAL -> if (look.male) look.color1 else skin
            Outfit.TSHIRT -> 0xFF2E4A78.toInt() // jeans
            Outfit.SHIRT -> if (look.male) shade(look.color2, 0.55f) else 0xFF2E4A78.toInt()
        }
        val legW = 40f * (if (look.build == Build.HEAVY) 1.25f else if (look.build == Build.SLIM) 0.88f else 1f) * (if (!look.male) 0.88f else 1f)
        for (i in 0..1) {
            val front = i == 1
            val side = if (front) 1f else -1f
            var swing = 0f
            if (walking) swing = sin(wp * Math.PI.toFloat() * 2f + (if (front) 0f else Math.PI.toFloat())) * 26f
            if (pose.action == "dance") swing = sin(pose.time * 6f + i * 3.1f) * 14f
            val hx = side * 20f * wide
            val rad = Math.toRadians(swing.toDouble()).toFloat()
            val kneeBend = if (walking) max(0f, -sin(wp * Math.PI.toFloat() * 2f + (if (front) 0f else Math.PI.toFloat()))) * 18f else 0f
            val kx = hx + sin(rad) * 105f
            val ky = hipY + cos(rad) * 105f
            val rad2 = Math.toRadians((swing - kneeBend).toDouble()).toFloat()
            val fx = kx + sin(rad2) * 108f
            val fy = min(0f, ky + cos(rad2) * 108f)
            val dim = if (front) 1f else 0.85f
            line.shader = null
            line.color = ink
            line.strokeWidth = legW + 8f
            c.drawLine(hx, hipY, kx, ky, line)
            c.drawLine(kx, ky, fx, fy - 6f, line)
            line.color = shade(trousers, dim)
            line.strokeWidth = legW
            c.drawLine(hx, hipY, kx, ky, line)
            line.strokeWidth = legW - 4f
            c.drawLine(kx, ky, fx, fy - 6f, line)
            // shoe
            val shoe = if (look.outfit == Outfit.DRESS && !look.male) shade(look.color1, 0.6f) else 0xFF2A1E1A.toInt()
            p.shader = null
            p.color = ink
            r.set(fx - 24f, fy - 24f, fx + 42f, fy + 4f)
            c.drawRoundRect(r, 14f, 14f, p)
            p.color = shade(shoe, dim)
            r.set(fx - 20f, fy - 20f, fx + 38f, fy)
            c.drawRoundRect(r, 11f, 11f, p)
            p.color = Color.argb(60, 255, 255, 255)
            c.drawOval(fx + 6f, fy - 18f, fx + 30f, fy - 12f, p)
        }
    }

    // ------------------------------------------------------------------ torso
    private fun drawTorso(c: Canvas, breathe: Float, shrug: Float) {
        val sw = 62f * wide
        val ww = (if (look.male) 50f else 40f) * wide
        val hw = (if (look.male) 52f else 56f) * wide
        val belly = if (look.build == Build.HEAVY) 22f else 0f
        val top = shY - 6f - shrug - breathe * 0.5f
        val c1 = look.color1
        // neck
        p.shader = null
        p.color = ink
        c.drawRoundRect(-17f, top - 50f, 25f, top + 20f, 12f, 12f, p)
        p.color = skinDark
        c.drawRoundRect(-13f, top - 50f, 21f, top + 20f, 10f, 10f, p)

        // body outline path
        path.reset()
        path.moveTo(-sw, top + 18f)
        path.quadTo(-sw, top - 2f, -sw + 24f, top - 4f)
        path.lineTo(sw - 24f, top - 4f)
        path.quadTo(sw, top - 2f, sw, top + 18f)
        path.cubicTo(sw + 2f, -320f, ww + belly + 6f, -290f, ww + belly, -265f)
        path.cubicTo(ww + belly - 2f, -245f, hw, -235f, hw, hipY + 10f)
        path.lineTo(-hw, hipY + 10f)
        path.cubicTo(-hw, -235f, -ww - belly * 0.6f, -245f, -ww - belly * 0.6f, -265f)
        path.cubicTo(-ww - belly * 0.6f - 6f, -290f, -sw - 2f, -320f, -sw, top + 18f)
        path.close()

        val bodyColor = when (look.outfit) { Outfit.UNIFORM -> 0xFFF4F4F0.toInt(); else -> c1 }
        // skirts and gowns first (they hang over the legs)
        if (look.outfit == Outfit.DRESS || look.outfit == Outfit.TRADITIONAL || (look.outfit == Outfit.UNIFORM && !look.male)) {
            val skirtColor = when (look.outfit) { Outfit.UNIFORM -> look.color2; else -> c1 }
            val long = look.outfit == Outfit.TRADITIONAL
            val bottom = if (long) -40f else -105f
            val flare = (if (long) 80f else 95f) * wide
            val sp = Path()
            sp.moveTo(-hw + 4f, hipY - 4f)
            sp.lineTo(hw - 4f, hipY - 4f)
            sp.quadTo(flare - 10f, (hipY + bottom) / 2f, flare, bottom)
            sp.quadTo(0f, bottom + 14f, -flare, bottom)
            sp.quadTo(-flare + 10f, (hipY + bottom) / 2f, -hw + 4f, hipY - 4f)
            sp.close()
            fillShaded(c, sp, skirtColor, -flare, hipY, flare, bottom)
            if (long || look.outfit == Outfit.DRESS) pattern(c, sp, look.color2, hipY, bottom, flare, long)
            outline(c, sp, 4.5f)
            // a few folds
            line.shader = null; line.color = Color.argb(70, 0, 0, 0); line.strokeWidth = 3f
            c.drawLine(-flare * 0.35f, hipY + 30f, -flare * 0.5f, bottom - 6f, line)
            c.drawLine(flare * 0.2f, hipY + 30f, flare * 0.35f, bottom - 4f, line)
        }

        fillShaded(c, path, bodyColor, -sw, top, sw, hipY)
        if (look.outfit == Outfit.TRADITIONAL) pattern(c, path, look.color2, top, hipY, sw, true)
        outline(c, path, 4.5f)

        when (look.outfit) {
            Outfit.SUIT -> {
                // shirt + tie
                val sp = Path()
                sp.moveTo(-20f, top - 2f); sp.lineTo(24f, top - 2f); sp.lineTo(4f, top + 95f); sp.close()
                p.shader = null; p.color = 0xFFF3F1EC.toInt(); c.drawPath(sp, p)
                val tie = Path()
                tie.moveTo(0f, top + 6f); tie.lineTo(10f, top + 6f); tie.lineTo(14f, top + 70f); tie.lineTo(5f, top + 86f); tie.lineTo(-4f, top + 70f); tie.close()
                p.color = look.color2; c.drawPath(tie, p); outline(c, tie, 2.5f)
                // lapels
                line.shader = null; line.color = shade(c1, 0.6f); line.strokeWidth = 4f
                c.drawLine(-22f, top - 2f, 0f, top + 110f, line)
                c.drawLine(26f, top - 2f, 6f, top + 110f, line)
                p.color = 0xFFD4A22B.toInt()
                c.drawCircle(6f, top + 135f, 5f, p); c.drawCircle(6f, top + 165f, 5f, p)
                line.color = shade(c1, 0.6f)
                c.drawLine(-hw + 8f, -258f, -hw + 40f, -258f, line) // pocket
            }
            Outfit.SHIRT -> {
                val col = Path()
                col.moveTo(-22f, top - 4f); col.lineTo(4f, top + 30f); col.lineTo(28f, top - 4f); col.lineTo(18f, top + 22f); col.lineTo(4f, top + 40f); col.lineTo(-10f, top + 20f); col.close()
                p.shader = null; p.color = shade(c1, 1.12f); c.drawPath(col, p); outline(c, col, 2.5f)
                p.color = shade(c1, 0.55f)
                var yy = top + 55f
                while (yy < hipY - 5f) { c.drawCircle(5f, yy, 3.5f, p); yy += 34f }
                if (look.male) { p.color = 0xFF3B2A20.toInt(); c.drawRect(-hw, hipY - 6f, hw, hipY + 10f, p); p.color = 0xFFD4A22B.toInt(); c.drawRect(-2f, hipY - 4f, 14f, hipY + 8f, p) }
            }
            Outfit.TSHIRT -> {
                line.shader = null; line.color = shade(c1, 0.62f); line.strokeWidth = 5f
                r.set(-22f, top - 24f, 30f, top + 18f); c.drawArc(r, 10f, 160f, false, line)
                p.shader = null; p.color = look.color2
                c.drawRoundRect(-sw + 14f, -330f, sw - 14f, -312f, 6f, 6f, p)
            }
            Outfit.UNIFORM -> {
                val col = Path()
                col.moveTo(-22f, top - 4f); col.lineTo(4f, top + 26f); col.lineTo(28f, top - 4f); col.close()
                p.shader = null; p.color = 0xFFFFFFFF.toInt(); c.drawPath(col, p); outline(c, col, 2.5f)
                val tie = Path()
                tie.moveTo(0f, top + 14f); tie.lineTo(10f, top + 14f); tie.lineTo(13f, top + 62f); tie.lineTo(5f, top + 74f); tie.lineTo(-3f, top + 62f); tie.close()
                p.color = look.color2; c.drawPath(tie, p); outline(c, tie, 2f)
            }
            Outfit.DRESS -> {
                // neckline + belt
                p.shader = null; p.color = skin
                r.set(-24f, top - 22f, 30f, top + 30f); c.drawArc(r, 0f, 180f, true, p)
                line.shader = null; line.color = ink; line.strokeWidth = 3f; c.drawArc(r, 0f, 180f, false, line)
                p.color = look.color2; c.drawRect(-ww - 2f, -262f, ww + 2f, -246f, p)
            }
            Outfit.TRADITIONAL -> {
                line.shader = null; line.color = look.color2; line.strokeWidth = 7f
                r.set(-26f, top - 22f, 32f, top + 34f); c.drawArc(r, 0f, 180f, false, line)
                c.drawLine(3f, top + 34f, 3f, top + 110f, line)
            }
        }
        // necklace
        if (!look.male && look.outfit != Outfit.UNIFORM && look.age != Age.CHILD) {
            line.shader = null; line.color = 0xFFE3B341.toInt(); line.strokeWidth = 3f
            r.set(-18f, top - 16f, 26f, top + 22f); c.drawArc(r, 15f, 150f, false, line)
        }
    }

    private fun pattern(c: Canvas, clip: Path, col: Int, top: Float, bottom: Float, half: Float, bold: Boolean) {
        c.save()
        c.clipPath(clip)
        p.shader = null
        p.color = Color.argb(if (bold) 170 else 110, Color.red(col), Color.green(col), Color.blue(col))
        var y = top + 14f
        var row = 0
        while (y < bottom) {
            var x = -half - 20f + (if (row % 2 == 0) 0f else 22f)
            while (x < half + 20f) {
                if (bold) {
                    val d = Path(); d.moveTo(x, y - 10f); d.lineTo(x + 10f, y); d.lineTo(x, y + 10f); d.lineTo(x - 10f, y); d.close()
                    c.drawPath(d, p)
                } else c.drawCircle(x, y, 5f, p)
                x += 44f
            }
            y += 30f; row++
        }
        c.restore()
    }

    // ------------------------------------------------------------------ head
    private fun facePath(): Path {
        val fp = Path()
        val jaw = if (look.male) 62f else 54f
        fp.moveTo(-72f, -10f)
        fp.cubicTo(-74f, -70f, -40f, -96f, 2f, -96f)
        fp.cubicTo(48f, -96f, 80f, -66f, 80f, -12f)
        fp.cubicTo(80f, 30f, jaw + 10f, 62f, 30f, 82f)
        fp.quadTo(10f, 92f, -12f, 84f)
        fp.cubicTo(-48f, 70f, -70f, 40f, -72f, -10f)
        fp.close()
        return fp
    }

    private fun drawBackHair(c: Canvas) {
        val hc = look.hairColor
        if (look.headwrap) return
        when (look.hair) {
            Hair.AFRO -> {
                val ap = Path()
                val cx = -4f; val cy = -52f; val rr = 112f
                for (i in 0 until 22) {
                    val a = i / 22f * 6.283f
                    ap.addCircle(cx + cos(a) * rr * 0.92f, cy + sin(a) * rr * 0.86f, 30f, Path.Direction.CW)
                }
                ap.addCircle(cx, cy, rr * 0.9f, Path.Direction.CW)
                p.shader = null; p.color = ink
                c.save(); c.scale(1.04f, 1.04f, cx, cy); c.drawPath(ap, p); c.restore()
                fillShaded(c, ap, hc, cx - rr, cy - rr, cx + rr, cy + rr)
                texture(c, cx, cy, rr)
            }
            Hair.LONG -> {
                val lp = Path()
                lp.moveTo(-80f, -40f)
                lp.cubicTo(-100f, 60f, -96f, 150f, -70f, 210f)
                lp.lineTo(40f, 200f)
                lp.cubicTo(70f, 140f, 82f, 60f, 70f, -40f)
                lp.close()
                fillShaded(c, lp, hc, -100f, -40f, 80f, 210f); outline(c, lp, 4f)
                line.color = shade(hc, 1.5f); line.strokeWidth = 3f
                c.drawLine(-60f, 0f, -66f, 190f, line); c.drawLine(-20f, 40f, -26f, 196f, line)
            }
            Hair.BRAIDS, Hair.LOCS -> {
                val n = if (look.hair == Hair.BRAIDS) 11 else 8
                val len = if (look.hair == Hair.BRAIDS) 210f else 150f
                val w = if (look.hair == Hair.BRAIDS) 15f else 20f
                for (i in 0 until n) {
                    val x0 = -78f + i * (120f / (n - 1))
                    val x1 = x0 - 14f - (i % 3) * 6f
                    line.shader = null; line.color = ink; line.strokeWidth = w + 6f
                    c.drawLine(x0, -30f, x1, len - (i % 2) * 18f, line)
                    line.color = shade(hc, if (i % 2 == 0) 1.25f else 1.0f); line.strokeWidth = w
                    c.drawLine(x0, -30f, x1, len - (i % 2) * 18f, line)
                    if (look.hair == Hair.BRAIDS) {
                        p.shader = null; p.color = shade(hc, 1.9f)
                        var yy = 0f
                        while (yy < len - 30f) { val k = (yy + 30f) / (len + 30f); c.drawCircle(x0 + (x1 - x0) * k, yy, 2.6f, p); yy += 22f }
                        p.color = 0xFFD4A22B.toInt()
                        c.drawCircle(x1, len - (i % 2) * 18f, 5f, p)
                    }
                }
            }
            Hair.PONYTAIL -> {
                val pp = Path()
                pp.moveTo(-70f, -70f)
                pp.cubicTo(-150f, -40f, -150f, 80f, -118f, 150f)
                pp.cubicTo(-100f, 90f, -96f, 0f, -60f, -40f)
                pp.close()
                fillShaded(c, pp, hc, -150f, -70f, -60f, 150f); outline(c, pp, 4f)
            }
            Hair.BUN -> {
                p.shader = null; p.color = ink
                c.drawCircle(-30f, -112f, 44f, p)
                p.color = hc
                c.drawCircle(-30f, -112f, 40f, p)
                line.color = shade(hc, 1.7f); line.strokeWidth = 3f
                r.set(-56f, -138f, -4f, -86f); c.drawArc(r, 200f, 120f, false, line)
            }
            else -> {}
        }
    }

    private fun texture(c: Canvas, cx: Float, cy: Float, rr: Float) {
        p.shader = null
        p.color = Color.argb(60, 255, 255, 255)
        for (i in 0 until 40) {
            val a = i * 2.39996f
            val d = sqrt(i / 40f) * rr * 0.85f
            c.drawCircle(cx + cos(a) * d, cy + sin(a) * d * 0.9f, 5f, p)
        }
    }

    private fun drawHead(c: Canvas, pose: ToonPose) {
        val em = pose.emotion
        // ear (back side)
        p.shader = null; p.color = ink
        c.drawOval(-88f, -24f, -54f, 26f, p)
        p.color = skinDark
        c.drawOval(-84f, -20f, -58f, 22f, p)
        if (look.earrings) {
            line.shader = null; line.color = 0xFFE3B341.toInt(); line.strokeWidth = 4f
            c.drawCircle(-71f, 34f, 11f, line)
        }
        val fp = facePath()
        fillShaded(c, fp, skin, -72f, -96f, 80f, 92f, radial = true)
        outline(c, fp, 5f)

        // cheeks
        if (em == "love" || em == "happy" || em == "laugh" || (!look.male && em != "angry")) {
            p.shader = RadialGradient(52f, 40f, 26f, Color.argb(if (em == "love") 150 else 80, 230, 80, 90), Color.argb(0, 230, 80, 90), Shader.TileMode.CLAMP)
            c.drawCircle(52f, 40f, 26f, p)
            p.shader = RadialGradient(-28f, 40f, 22f, Color.argb(if (em == "love") 120 else 60, 230, 80, 90), Color.argb(0, 230, 80, 90), Shader.TileMode.CLAMP)
            c.drawCircle(-28f, 40f, 22f, p)
            p.shader = null
        }
        if (em == "angry") {
            p.shader = LinearGradient(0f, -96f, 0f, 10f, Color.argb(90, 200, 20, 20), Color.argb(0, 200, 20, 20), Shader.TileMode.CLAMP)
            c.save(); c.clipPath(fp); c.drawRect(-90f, -100f, 90f, 10f, p); c.restore(); p.shader = null
        }

        // eyes
        val ex1 = 40f; val ex2 = -16f; val ey = 4f
        drawEye(c, ex1, ey, 1f, pose)
        drawEye(c, ex2, ey, 0.86f, pose)
        // brows
        drawBrows(c, ex1, ex2, ey, em, pose)
        // nose
        line.shader = null; line.color = shade(skin, 0.55f); line.strokeWidth = 4.5f
        path.reset(); path.moveTo(58f, 12f); path.quadTo(72f, 34f, 56f, 40f)
        c.drawPath(path, line)
        p.color = shade(skin, 0.6f); c.drawCircle(52f, 39f, 3f, p)
        // mouth
        drawMouth(c, pose)
        if (look.age == Age.OLD) {
            line.color = shade(skin, 0.68f); line.strokeWidth = 2.5f
            c.drawLine(64f, 0f, 72f, -6f, line); c.drawLine(64f, 8f, 73f, 6f, line)
            r.set(18f, 38f, 70f, 80f); c.drawArc(r, 200f, 60f, false, line)
        }
        if (look.beard) drawBeard(c)
        // tears
        if (em == "sad" || pose.action == "cry") {
            val k = (pose.time * 1.3f) % 1f
            p.shader = null; p.color = 0xCC7FC8F8.toInt()
            c.drawCircle(ex1 - 4f, ey + 24f + k * 60f, 6f, p)
            if (pose.action == "cry") c.drawCircle(ex2 - 2f, ey + 24f + ((k + 0.5f) % 1f) * 60f, 5f, p)
        }
        if (em == "scared" || em == "shocked") {
            p.color = 0xCC9AD8FF.toInt()
            val sp = Path(); sp.moveTo(70f, -70f); sp.quadTo(84f, -48f, 76f, -40f); sp.quadTo(64f, -44f, 70f, -70f); sp.close()
            c.drawPath(sp, p); outline(c, sp, 2f)
        }
        drawFrontHair(c)
        if (look.glasses) drawGlasses(c, ex1, ex2, ey)
    }

    private fun drawEye(c: Canvas, x: Float, y: Float, s: Float, pose: ToonPose) {
        val em = pose.emotion
        val big = if (em == "shocked" || em == "scared") 1.15f else 1f
        val w = 19f * s * big
        val h = 24f * big
        val closedSmile = em == "laugh" || pose.action == "laugh"
        if (closedSmile) {
            line.shader = null; line.color = ink; line.strokeWidth = 5f
            r.set(x - w, y - 10f, x + w, y + 14f); c.drawArc(r, 200f, 140f, false, line)
            return
        }
        // white
        r.set(x - w, y - h, x + w, y + h)
        p.shader = null; p.color = ink
        c.drawOval(x - w - 3.5f, y - h - 3.5f, x + w + 3.5f, y + h + 3.5f, p)
        p.color = 0xFFFBF8F2.toInt()
        c.drawOval(r, p)
        // iris + pupil
        val ix = x + (pose.lookX * 7f + 4f) * s
        val iy = y + pose.lookY * 6f + 3f
        c.save()
        val clip = Path(); clip.addOval(r, Path.Direction.CW); c.clipPath(clip)
        val irisR = (if (em == "shocked" || em == "scared") 10f else 14.5f) * s
        p.shader = RadialGradient(ix, iy - 4f, irisR, 0xFF7A4A2A.toInt(), 0xFF2B160C.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(ix, iy, irisR, p)
        p.shader = null
        p.color = 0xFF0D0705.toInt()
        c.drawCircle(ix, iy, irisR * 0.5f, p)
        if (em == "love") {
            p.color = 0xFFE23A5A.toInt()
            val hp = Path()
            hp.moveTo(ix, iy + 8f); hp.cubicTo(ix - 16f, iy - 4f, ix - 6f, iy - 16f, ix, iy - 6f)
            hp.cubicTo(ix + 6f, iy - 16f, ix + 16f, iy - 4f, ix, iy + 8f); hp.close()
            c.drawPath(hp, p)
        }
        p.color = Color.WHITE
        c.drawCircle(ix - irisR * 0.35f, iy - irisR * 0.4f, 4.5f * s, p)
        c.drawCircle(ix + irisR * 0.35f, iy + irisR * 0.3f, 2f * s, p)
        // eyelids (blink + emotion)
        var lid = pose.blink
        lid = when (em) {
            "smug" -> max(lid, 0.45f)
            "sad" -> max(lid, 0.25f)
            "angry" -> max(lid, 0.2f)
            "happy", "love" -> max(lid, 0.12f)
            else -> lid
        }
        if (lid > 0.01f) {
            p.color = skin
            val lp = Path()
            val ly = y - h + 2f * h * lid
            val tiltIn = if (em == "angry") 10f else if (em == "sad") -10f else 0f
            lp.moveTo(x - w - 6f, y - h - 8f); lp.lineTo(x + w + 6f, y - h - 8f)
            lp.lineTo(x + w + 6f, ly - tiltIn * (x / 40f)); lp.lineTo(x - w - 6f, ly + tiltIn * (x / 40f)); lp.close()
            c.drawPath(lp, p)
            line.shader = null; line.color = ink; line.strokeWidth = 4.5f
            c.drawLine(x - w - 2f, ly + tiltIn * (x / 40f), x + w + 2f, ly - tiltIn * (x / 40f), line)
        }
        if (em == "happy" || em == "love" || em == "smug") {
            p.color = skin
            c.drawOval(x - w - 6f, y + h * 0.55f, x + w + 6f, y + h * 1.9f, p)
        }
        c.restore()
        // upper lash line
        line.shader = null; line.color = ink; line.strokeWidth = if (look.male) 5f else 6f
        r.set(x - w - 1f, y - h - 1f, x + w + 1f, y + h + 1f)
        if (lid < 0.95f) c.drawArc(r, 200f, 140f, false, line)
        if (!look.male && lid < 0.9f) {
            line.strokeWidth = 4f
            c.drawLine(x + w * 0.85f, y - h * 0.55f, x + w + 9f, y - h * 0.85f, line)
            c.drawLine(x + w * 0.55f, y - h * 0.85f, x + w + 4f, y - h - 7f, line)
        }
    }

    private fun drawBrows(c: Canvas, ex1: Float, ex2: Float, ey: Float, em: String, pose: ToonPose) {
        line.shader = null
        line.color = if (look.hairColor == 0xFFB9B6B0.toInt()) 0xFF8D8A85.toInt() else shade(look.hairColor, 1.0f)
        line.strokeWidth = if (look.male) 9f else 6.5f
        var lift = when (em) { "shocked", "scared" -> 14f; "sad" -> 4f; "happy", "love" -> 4f; else -> 0f }
        if (pose.talking) lift += pose.mouth * 4f
        val inner = when (em) { "angry" -> 12f; "sad", "scared" -> -10f; else -> 0f }
        val by = ey - 38f - lift
        // near brow: inner end is the left end (towards the other eye)
        c.drawLine(ex1 - 18f, by + inner, ex1 + 20f, by - 4f + (if (em == "smug") -8f else 0f), line)
        c.drawLine(ex2 - 16f, by - 4f, ex2 + 14f, by + inner, line)
    }

    private fun drawMouth(c: Canvas, pose: ToonPose) {
        val em = pose.emotion
        val cx = 32f; val cy = 58f
        val smile = when (em) {
            "happy", "love", "laugh" -> 1f; "smug" -> 0.5f; "sad" -> -0.8f; "angry" -> -0.6f; "scared" -> -0.4f; else -> 0.25f
        }
        var open = pose.mouth
        if (em == "shocked" || em == "scared") open = max(open, 0.55f)
        if (em == "laugh" || pose.action == "laugh") open = max(open, 0.55f + 0.25f * sin(pose.time * 26f))
        val w = (26f + (if (smile > 0) smile * 6f else 0f)) * (1f - pose.mouthRound * 0.4f)
        if (open < 0.08f) {
            line.shader = null; line.color = if (look.male) ink else shade(0xFFA83A4A.toInt(), 0.7f); line.strokeWidth = 5f
            path.reset()
            path.moveTo(cx - w, cy - smile * 6f)
            path.quadTo(cx, cy + smile * 14f, cx + w, cy - smile * 6f - (if (em == "smug") 8f else 0f))
            c.drawPath(path, line)
            if (!look.male) {
                p.shader = null; p.color = Color.argb(170, 168, 58, 74)
                c.drawOval(cx - w * 0.6f, cy + smile * 4f, cx + w * 0.6f, cy + smile * 4f + 8f, p)
            }
            return
        }
        val h = 8f + open * 34f
        val mp = Path()
        mp.moveTo(cx - w, cy - smile * 4f)
        mp.quadTo(cx, cy - 6f + smile * 4f, cx + w, cy - smile * 4f)
        mp.quadTo(cx + w * 0.9f, cy + h, cx, cy + h + smile * 4f)
        mp.quadTo(cx - w * 0.9f, cy + h, cx - w, cy - smile * 4f)
        mp.close()
        p.shader = null; p.color = 0xFF4A1518.toInt()
        c.drawPath(mp, p)
        c.save(); c.clipPath(mp)
        p.color = 0xFFF7F4EE.toInt()
        c.drawRect(cx - w, cy - 14f, cx + w, cy + 4f + open * 3f, p)
        p.color = 0xFFD9606A.toInt()
        c.drawOval(cx - w * 0.6f, cy + h - 12f, cx + w * 0.6f, cy + h + 12f, p)
        c.restore()
        outline(c, mp, 4.5f)
        if (!look.male) {
            line.color = Color.argb(160, 168, 58, 74); line.strokeWidth = 4f
            c.drawPath(mp, line)
        }
    }

    private fun drawBeard(c: Canvas) {
        val bp = Path()
        bp.moveTo(-60f, 30f)
        bp.cubicTo(-50f, 72f, -16f, 96f, 14f, 96f)
        bp.cubicTo(48f, 94f, 72f, 70f, 78f, 28f)
        bp.cubicTo(70f, 58f, 58f, 70f, 34f, 74f)
        bp.cubicTo(10f, 80f, -30f, 70f, -60f, 30f)
        bp.close()
        p.shader = null; p.color = look.hairColor
        c.drawPath(bp, p)
        val ms = Path()
        ms.moveTo(4f, 52f); ms.quadTo(32f, 38f, 62f, 50f); ms.quadTo(32f, 50f, 4f, 52f); ms.close()
        c.drawPath(ms, p)
        outline(c, bp, 2.5f)
    }

    private fun drawFrontHair(c: Canvas) {
        val hc = look.hairColor
        if (look.headwrap) { drawHeadwrap(c); return }
        val cap = Path()
        when (look.hair) {
            Hair.BALD -> {
                p.shader = null; p.color = Color.argb(70, 255, 255, 255)
                c.drawOval(-10f, -90f, 40f, -66f, p)
                if (look.age == Age.OLD) {
                    p.color = hc; c.drawOval(-80f, -30f, -50f, 20f, p)
                }
                return
            }
            Hair.SHORT, Hair.CURLY -> {
                cap.moveTo(-76f, 0f)
                cap.cubicTo(-84f, -80f, -36f, -112f, 10f, -108f)
                cap.cubicTo(58f, -104f, 88f, -70f, 80f, -28f)
                cap.cubicTo(66f, -54f, 40f, -62f, 20f, -60f)
                cap.cubicTo(-10f, -58f, -40f, -50f, -56f, -20f)
                cap.lineTo(-62f, 4f)
                cap.close()
            }
            Hair.AFRO -> {
                cap.moveTo(-74f, -10f)
                cap.cubicTo(-80f, -80f, -30f, -110f, 14f, -106f)
                cap.cubicTo(60f, -100f, 86f, -70f, 80f, -30f)
                cap.cubicTo(70f, -52f, 44f, -60f, 18f, -56f)
                cap.cubicTo(-14f, -52f, -44f, -44f, -60f, -14f)
                cap.close()
            }
            Hair.LONG -> {
                cap.moveTo(-78f, 20f)
                cap.cubicTo(-90f, -80f, -36f, -112f, 14f, -108f)
                cap.cubicTo(64f, -104f, 92f, -64f, 82f, 10f)
                cap.cubicTo(76f, -30f, 60f, -50f, 34f, -60f)
                cap.cubicTo(20f, -30f, -10f, -40f, -30f, -50f)
                cap.cubicTo(-50f, -30f, -60f, 0f, -62f, 30f)
                cap.close()
            }
            else -> { // BRAIDS, LOCS, BUN, PONYTAIL: hair pulled back
                cap.moveTo(-76f, 4f)
                cap.cubicTo(-84f, -80f, -36f, -110f, 12f, -106f)
                cap.cubicTo(58f, -102f, 86f, -70f, 80f, -34f)
                cap.cubicTo(60f, -58f, 30f, -66f, 4f, -64f)
                cap.cubicTo(-28f, -60f, -52f, -40f, -60f, -6f)
                cap.close()
            }
        }
        fillShaded(c, cap, hc, -80f, -110f, 90f, 20f)
        outline(c, cap, 4.5f)
        line.shader = null; line.color = if (lum(hc) < 0.2f) Color.argb(70, 255, 255, 255) else shade(hc, 0.7f); line.strokeWidth = 3f
        when (look.hair) {
            Hair.BRAIDS, Hair.LOCS -> {
                for (i in 0..4) {
                    path.reset(); path.moveTo(-50f + i * 26f, -64f + abs(i - 2) * 3f); path.quadTo(-56f + i * 20f, -100f, -40f + i * 12f, -106f)
                    c.drawPath(path, line)
                }
            }
            Hair.SHORT -> {
                p.shader = null; p.color = Color.argb(50, 255, 255, 255)
                for (i in 0 until 14) c.drawCircle(-50f + (i % 7) * 20f, -92f + (i / 7) * 18f + (i % 2) * 5f, 3f, p)
            }
            Hair.CURLY, Hair.AFRO -> {
                for (i in 0 until 9) {
                    r.set(-66f + i * 16f, -104f + abs(i - 4) * 5f, -48f + i * 16f, -86f + abs(i - 4) * 5f)
                    c.drawArc(r, 180f, 200f, false, line)
                }
            }
            else -> {
                c.drawLine(-20f, -100f, -40f, -50f, line); c.drawLine(20f, -100f, 30f, -66f, line)
            }
        }
    }

    private fun drawHeadwrap(c: Canvas) {
        val col = look.color2
        val hp = Path()
        hp.moveTo(-80f, -4f)
        hp.cubicTo(-100f, -110f, -40f, -190f, 20f, -170f)
        hp.cubicTo(90f, -160f, 100f, -80f, 82f, -22f)
        hp.cubicTo(60f, -56f, 20f, -62f, -10f, -56f)
        hp.cubicTo(-40f, -50f, -60f, -30f, -66f, -2f)
        hp.close()
        fillShaded(c, hp, col, -100f, -190f, 100f, 0f)
        pattern(c, hp, look.color1, -190f, 0f, 100f, true)
        outline(c, hp, 4.5f)
        line.shader = null; line.color = shade(col, 0.6f); line.strokeWidth = 4f
        path.reset(); path.moveTo(-60f, -60f); path.quadTo(0f, -130f, 70f, -70f); c.drawPath(path, line)
        path.reset(); path.moveTo(-40f, -120f); path.quadTo(20f, -170f, 80f, -110f); c.drawPath(path, line)
        // knot
        val kp = Path(); kp.moveTo(-30f, -160f); kp.cubicTo(-90f, -220f, -110f, -150f, -60f, -140f); kp.close()
        fillShaded(c, kp, col, -110f, -220f, -30f, -140f); outline(c, kp, 3.5f)
    }

    private fun drawGlasses(c: Canvas, ex1: Float, ex2: Float, ey: Float) {
        line.shader = null; line.color = 0xFF1E1A1A.toInt(); line.strokeWidth = 5f
        r.set(ex1 - 26f, ey - 26f, ex1 + 28f, ey + 24f); c.drawRoundRect(r, 14f, 14f, line)
        r.set(ex2 - 22f, ey - 26f, ex2 + 22f, ey + 24f); c.drawRoundRect(r, 14f, 14f, line)
        c.drawLine(ex2 + 22f, ey - 6f, ex1 - 26f, ey - 6f, line)
        c.drawLine(ex2 - 22f, ey - 8f, -72f, ey - 14f, line)
        p.shader = null; p.color = Color.argb(55, 255, 255, 255)
        val gp = Path(); gp.moveTo(ex1 - 18f, ey - 20f); gp.lineTo(ex1 - 4f, ey - 20f); gp.lineTo(ex1 - 20f, ey + 4f); gp.close()
        c.drawPath(gp, p)
    }

    // ------------------------------------------------------------------ helpers
    private fun fillShaded(c: Canvas, pp: Path, col: Int, l: Float, t: Float, rr: Float, b: Float, radial: Boolean = false) {
        p.shader = if (radial)
            RadialGradient(l + (rr - l) * 0.62f, t + (b - t) * 0.35f, max(rr - l, b - t) * 0.75f,
                intArrayOf(shade(col, 1.12f), col, shade(col, 0.8f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        else LinearGradient(rr, t, l, b, intArrayOf(shade(col, 1.15f), col, shade(col, 0.78f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawPath(pp, p)
        p.shader = null
    }

    private fun outline(c: Canvas, pp: Path, w: Float) {
        line.shader = null
        line.color = ink
        line.strokeWidth = w
        c.drawPath(pp, line)
    }

    companion object {
        fun shade(col: Int, f: Float): Int {
            val a = Color.alpha(col)
            fun ch(v: Int) = if (f <= 1f) (v * f).toInt().coerceIn(0, 255) else (v + (255 - v) * (f - 1f) * 0.6f).toInt().coerceIn(0, 255)
            return Color.argb(a, ch(Color.red(col)), ch(Color.green(col)), ch(Color.blue(col)))
        }

        fun lum(col: Int): Float = (0.3f * Color.red(col) + 0.59f * Color.green(col) + 0.11f * Color.blue(col)) / 255f
    }
}
