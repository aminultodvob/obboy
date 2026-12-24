package com.obboy.keyboard

import android.graphics.Path
import kotlin.math.max

/** One way to say something: a ground, a friend, the letters and how they move. Any words can wear it. */
class Look(
    private val ink: Ink,
    private val move: Move,
    /** The picture beside the words, and whether it moves by itself. */
    private val pal: String? = null,
    private val acts: Boolean = false,
    /** How far the picture swings and hops if it does not. */
    private val swing: Float = 0f,
    private val hop: Float = 0f,
    /** Where the words go if there is no picture beside them: the middle, the width and the height. */
    private val room: Room = Room(.5f, .88f, .8f),
    /** The picture on a sticker, where the GIF has a scene instead. */
    private val still: String? = pal,
    private val front: Stage.() -> Unit = {},
    private val ground: Stage.() -> Unit,
) {
    /** The whole of a GIF. Without words the picture has it to itself. */
    fun draw(s: Stage, words: String) = s.run {
        ground()
        if (words.isEmpty()) {
            pal(.5f, .5f, .82f)
            return@run front()
        }
        // Beside the picture or below it, wherever the letters come out larger.
        val beside = fits(words, ink, .56f, .84f) > 1.12f * fits(words, ink, .92f, .4f)
        when {
            pal == null -> words(words, ink, move, .5f, room.y, room.w, room.h)
            beside -> {
                pal(.225f, .52f, .58f)
                words(words, ink, move, .695f, .5f, .55f, .84f)
            }
            else -> {
                pal(.5f, .325f, .56f)
                words(words, ink, move, .5f, .79f, .92f, .4f)
            }
        }
        front()
    }

    /** The middle of a sticker: the ground is cut round, and picture and words stand out over its edge. */
    fun sticker(s: Stage, words: String) = s.run {
        if (words.isEmpty() && still != null) return@run pic(still, .5f, .5f, .9f)
        val low = fits(words, ink, .94f, .36f) < .17f
        val y = if (still == null) .5f else if (low) .33f else .4f
        inside({ addCircle(.5f * SIDE, y * SIDE, (if (still == null) .41f else .33f) * SIDE, Path.Direction.CW) }) {
            ground()
            if (still == null) front()
        }
        if (still == null) return@run words(words, ink, Move.NONE, .5f, room.y, .96f, if (room.y == .5f) .8f else room.h)
        pic(still, .5f, y - .035f, if (low) .5f else .6f)
        if (low) words(words, ink, Move.NONE, .5f, .74f, .94f, .44f, -3f) else words(words, ink, Move.NONE, .5f, .78f, .94f, .36f, -4f)
    }

    /** What TalkBack calls it when there are no words. */
    val sign = (pal ?: still)?.split('-')?.joinToString("") { String(Character.toChars(it.toInt(16))) }.orEmpty()

    /** There is something to see even without words. */
    val bare get() = pal != null

    private fun Stage.pal(x: Float, y: Float, size: Float) {
        if (pal == null) return
        if (acts) act(pal, x, y, size)
        else pic(pal, x, y - hop * max(0f, now(2)), size, turn = swing * now(), squash = 1 - hop * .6f * max(0f, -now(2)))
    }

    class Room(val y: Float, val w: Float, val h: Float)

    companion object {
        /** A sticker's side, as chat apps want it. */
        const val SIDE = 512
    }
}

/** What can be sent, in the order it is shown. */
object Looks {
    private const val WHITE = 0xFFFFFFFF
    private const val CREAM = 0xFFFFF3D6
    private const val GOLD = 0xFFFFE08A
    private const val DEEP_GOLD = 0xFFE9A820
    private const val HEART = "2764-fe0f"

    private val laugh = Look(Ink(WHITE, 0xFFFFF1CC, 0xFFC1272D), Move.SHAKE, "1f602", acts = true) { rays(0xFFFFC83D, 0xFFFFB51F) }
    private val roll = Look(Ink(0xFFFFE14D, 0xFFFFB800, 0xFF4A1D96), Move.HOP, "1f923", acts = true) { bands(0xFF7C3AED, 0xFF8B4DF5) }
    private val love = Look(Ink(WHITE, 0xFFFFE3EC, 0xFFB5123E), Move.BEAT, "1f970", acts = true) {
        shade(0xFFFF8FB1, 0xFFFF4D7E)
        drift(HEART, 9, up = true, clear = .5f)
    }
    private val kiss = Look(Ink(0xFFFF5C8A, 0xFFE11D5B, 0xFF7A0F35, rim = WHITE), Move.POP, "1f618", acts = true) { dots(0xFFFFE4EC, 0xFFFFC2D4) }
    private val heart = Look(Ink(WHITE, 0xFFFFDDE3, 0xFF6B0F1A), Move.BEAT, HEART, hop = .05f) {
        rays(0xFFE63950, 0xFFD92B43)
        glow(.5f, .4f, .6f, 0x66FF8FA3)
    }
    private val cry = Look(Ink(WHITE, 0xFFD9E9FF, 0xFF1E3A6E), Move.WAVE, "1f62d", acts = true, front = { rain(26, 0x66DDEBFF) }) {
        shade(0xFF6C8EBF, 0xFF3F5F94)
        rain()
    }
    private val broken = Look(Ink(WHITE, 0xFFE3E0F5, 0xFF2B2350), Move.WAVE, "1f494", swing = 7f) {
        shade(0xFF6D5BA6, 0xFF3C2F6B)
        rain(24, 0x59DDEBFF)
    }
    private val please = Look(Ink(0xFFFFF7D6, 0xFFFFE28A, 0xFF5B3A8C), Move.SWING, "1f97a", acts = true) { dots(0xFFA98BD9, 0xFF9C7CD1) }
    private val angry = Look(Ink(0xFFFFE94D, 0xFFFFC300, 0xFF4A0712), Move.SHAKE, "1f621", acts = true) {
        plain(0xFFB3131F)
        print(0xFF8E0A17)
        burst(.5f, .42f, .52f, 0xFFFF6B35)
    }
    private val sleep = Look(Ink(CREAM, 0xFFE8D9FF, 0xFF2A2466), Move.WAVE, "1f634", acts = true) {
        shade(0xFF2B2A66, 0xFF5B4B9A)
        stars(22)
    }
    private val cool = Look(Ink(WHITE, 0xFFDDFBF4, 0xFF0B2B2A), Move.SWING, "1f60e", acts = true) { bands(0xFF14B8A6, 0xFF0FA394) }
    private val party = Look(Ink(WHITE, 0xFFFFE9F6, 0xFFB01E7B), Move.POP, "1f973", acts = true) {
        shade(0xFF5B2EA6, 0xFF7E3FC4)
        confetti()
    }
    private val think = Look(Ink(0xFF3B2A1A, 0xFF5C4023, WHITE), Move.TYPE, "1f914", acts = true) {
        plain(0xFFFFE3A3)
        drift("2753", 6, up = true, size = .16f, clear = .4f)
    }
    private val shock = Look(Ink(0xFFFF3B4E, 0xFFD01030, 0xFF2A0A10, rim = WHITE), Move.SHAKE, "1f631", acts = true) {
        plain(0xFF38BDF8)
        print(0xFF0EA5E9)
        burst(.5f, .42f, .55f, 0xFFFFE14D)
    }
    private val okay = Look(Ink(WHITE, 0xFFE2FBE8, 0xFF0B5A35), Move.POP, "1f44d", acts = true) { rays(0xFF2FBF71, 0xFF29B067) }
    private val clap = Look(Ink(WHITE, 0xFFFFEFD6, 0xFFA63A0A), Move.HOP, "1f44f", acts = true) { rays(0xFFFF9F43, 0xFFFF8F24) }
    private val fire = Look(Ink(0xFFFFF27A, 0xFFFF8A00, 0xFF7A0C02), Move.WAVE, "1f525", acts = true) {
        shade(0xFF1C0B0A, 0xFF5A120A)
        glow(.5f, 1.05f, .8f, 0xB3FF5A1F)
        for (i in 0..5) act("1f525", .04f + i * .185f, .93f, .3f + .06f * (i % 2))
    }
    private val hundred = Look(Ink(WHITE, 0xFFFFE8EE, 0xFF8E0E2E), Move.HOP, "1f4af", swing = 6f, hop = .05f) { bands(0xFFFFC83D, 0xFFFFBE1F) }
    private val tea = Look(Ink(WHITE, 0xFFFFEFD9, 0xFF6B3A1A), Move.WAVE, "1f375", acts = true) {
        shade(0xFFE9B57A, 0xFFC98246)
        disc(.5f, .3f, .42f, 0x33FFFFFF)
    }
    private val rice = Look(Ink(WHITE, 0xFFFFF0D0, 0xFF8A2F0B), Move.POP, "1f35b", hop = .05f) { dots(0xFFF4A340, 0xFFEE9630) }
    private val hungry = Look(Ink(WHITE, 0xFFFFF0D0, 0xFF9A3412), Move.HOP, "1f60b", acts = true) { rays(0xFFFB8B4B, 0xFFF97C38) }
    private val morning = Look(Ink(WHITE, 0xFFFFF4C9, 0xFFD9670A), Move.POP, "1f31e", acts = true) {
        shade(0xFF5CC3F2, 0xFFBDE9F7, 0xFFFFE9B0)
        for (i in 0..2) pic("2601-fe0f", ((i * .42f + time * .42f) % 1.26f) - .13f, .2f + .13f * (i % 2), .22f + .05f * i, clear = .92f)
    }
    private val night = Look(Ink(CREAM, 0xFFFFDE9E, 0xFF2B2460, font = Ink.BRUSH), Move.WAVE, "1f319", swing = 6f) {
        shade(0xFF14143C, 0xFF35307A)
        stars(34)
        glow(.5f, .33f, .45f, 0x40FFE7A6)
    }
    private val eid = Look(Ink(GOLD, DEEP_GOLD, 0xFF07302C, font = Ink.BRUSH), Move.BEAT, still = "1f319", front = {
        turn(5f * now(), .12f, 0f) { brush.lantern(.12f, .24f, .95f) }
        turn(5f * now(1, .3f), .88f, 0f) { brush.lantern(.88f, .2f, .85f) }
        glints(GOLD, Triple(.27f, .16f, .05f), Triple(.74f, .13f, .04f), Triple(.16f, .62f, .035f), Triple(.86f, .6f, .045f))
    }) {
        shade(0xFF0A3B3A, 0xFF11605A)
        stars(26, .7f)
        glow(.5f, .3f, .5f, 0x59EFD9A0)
        brush.crescent(.5f, .2f, 34f, 0xFFF3DF9F)
        brush.mosque(.22f, 1.02f, .9f, 0xFF0D4A47)
        brush.mosque(.82f, 1.03f, 1.05f, 0xFF083431)
    }
    private val jumma = Look(Ink(WHITE, 0xFFFFF0C2, 0xFF064E3B), Move.SWING, "1f54c", hop = .02f) {
        shade(0xFF0E8F68, 0xFF0A6B50)
        turn(time * 45, .5f, .42f) { alpona(.5f, .42f, 1f, 0x2BFFFFFF) }
    }
    private val dua = Look(Ink(WHITE, 0xFFFFF3CF, 0xFF0C4A6E), Move.BEAT, "1f932", hop = .03f) {
        shade(0xFF1C7FA8, 0xFF125B80)
        glow(.5f, .3f, .55f, 0x73FFF1BF)
        stars(16, .8f)
    }
    private val salam = Look(Ink(0xFFFFF6D8, GOLD, 0xFF06382E, font = Ink.BRUSH), Move.WAVE) {
        shade(0xFF0F6B53, 0xFF094636)
        turn(time * 45, .5f, .5f) { alpona(.5f, .5f, 1.3f, 0x30F6E3A8) }
    }
    private val namaste = Look(Ink(WHITE, 0xFFFFF1CC, 0xFFA8340A), Move.POP, "1f64f", acts = true) {
        shade(0xFFFFB13D, 0xFFF97316)
        drift("1f33c", 9, up = false, clear = .8f)
    }
    private val boishakh = Look(Ink(WHITE, 0xFFFFE9D6, 0xFF5E0B14, font = Ink.BRUSH), Move.HOP, still = "1f941", front = {
        pic("1f941", .11f, .84f, .27f, turn = 6 * now(2))
        pic("1fa81", .88f, .2f + .03f * now(), .3f, turn = 8 * now())
    }) {
        shade(0xFFD72638, 0xFFB01729)
        turn(time * 45, .5f, .5f) { alpona(.5f, .5f, 1.15f, 0x59FFE9D6) }
    }
    private val flag = Look(Ink(WHITE, 0xFFE9FFF4, 0xFF00392A), Move.WAVE, room = Look.Room(.5f, .84f, .74f), still = "1f1e7-1f1e9") {
        shade(0xFF00805F, 0xFF006A4E)
        disc(.5f, .5f, .4f + .01f * now(), 0xFFF42A41)
        stars(14)
    }
    private val ekush = Look(Ink(0xFF1A1512, 0xFF1A1512, WHITE), Move.NONE, room = Look.Room(.8f, .9f, .32f), front = { minar(.5f, .57f, .47f) }) {
        shade(0xFFF6F1E8, 0xFFE4D9C6)
        disc(.5f, .33f, .25f + .008f * now(), 0xFFD3172E)
    }
    private val road = Look(Ink(WHITE, 0xFFFFF4C9, 0xFF0E4C6E), Move.HOP, room = Look.Room(.31f, .9f, .52f), still = "1f6fa", front = {
        pic("1f6fa", .5f + .02f * now(), .74f - .012f * now(4), .42f, turn = 1.6f * now(4), mirror = true)
    }) {
        shade(0xFF7FD3F2, 0xFFD6F2F5)
        for (i in 0..2) pic("2601-fe0f", 1.13f - (i * .42f + time * .42f) % 1.26f, .12f + .1f * (i % 2), .18f)
        road(.84f, 0xFF4B5563, 0xFFFFFFFF)
    }
    private val jam = Look(Ink(0xFFFFE14D, 0xFFFFB800, 0xFF27303D), Move.SHAKE, room = Look.Room(.31f, .92f, .5f), still = "1f68c", front = {
        pic("1f68c", .17f, .77f - .008f * now(3), .4f, turn = .8f * now(3))
        pic("1f697", .85f, .8f - .008f * now(4, .4f), .34f, turn = 1f * now(4))
        pic("1f6fa", .51f, .81f - .01f * now(4, .2f), .37f, turn = 1.4f * now(5))
    }) {
        shade(0xFFF7B267, 0xFFF4845F)
        disc(.5f, .3f, .3f, 0x40FFFFFF)
        road(.86f, 0xFF3F4653, 0xFFFFFFFF)
    }
    private val six = Look(Ink(WHITE, 0xFFFFF1CC, 0xFF0B4A2A), Move.SHAKE, "1f3cf", swing = 16f) {
        rays(0xFF35A852, 0xFF2E9A49)
        disc(.12f + .82f * time, .62f - .55f * time, .03f, 0xFFD7263D)
        disc(.06f + .82f * time, .66f - .55f * time, .02f, 0x80FFFFFF)
        disc(.01f + .82f * time, .69f - .55f * time, .013f, 0x59FFFFFF)
    }
    private val tiger = Look(Ink(0xFFFFB13D, 0xFFFF7A00, 0xFF2B1608, rim = WHITE), Move.SHAKE, "1f42f", acts = true) { rays(0xFF1F9D66, 0xFF1B8F5C) }
    private val flowers = Look(Ink(0xFFE8407A, 0xFFB5124C, 0xFF5C0A2A, rim = WHITE, font = Ink.BRUSH), Move.POP, "1f490", swing = 5f) {
        shade(0xFFFFF4EC, 0xFFFFDCE4)
        drift("1f338", 9, up = false, clear = .75f)
    }
    private val bloom = Look(Ink(WHITE, 0xFFFFF6D6, 0xFF9A6200), Move.WAVE, "1f33b", swing = 6f) { rays(0xFF7CC6F0, 0xFF8ED0F4) }
    private val puja = Look(Ink(WHITE, 0xFFFFF0F0, 0xFFC1272D, font = Ink.BRUSH), Move.WAVE, front = {
        for (i in 0..13) brush.kash(.02f + i * .075f, 1.04f, 58f + i * 37 % 40, .35f * now(1, i * .07f) + .3f, .8f)
    }) {
        shade(0xFF3FA7E8, 0xFFBFE6FA)
        for (i in 0..2) pic("2601-fe0f", ((i * .42f + time * .42f) % 1.26f) - .13f, .16f + .12f * (i % 2), .26f)
    }
    private val lamp = Look(Ink(GOLD, DEEP_GOLD, 0xFF3A0D2E, font = Ink.BRUSH), Move.BEAT, "1fa94", hop = .02f) {
        shade(0xFF2A0E33, 0xFF5B1B4A)
        glow(.5f, .33f, .55f, 0x80FFB347)
        stars(26, .95f, 0xFFFFD98A)
    }
    private val snow = Look(Ink(WHITE, 0xFFE9F6FF, 0xFF0B5A35), Move.POP, "1f384", swing = 3f) {
        shade(0xFFD62839, 0xFFA8182A)
        drift("2744-fe0f", 11, up = false, size = .1f, clear = .8f)
    }
    private val lotus = Look(Ink(CREAM, 0xFFFFDFA0, 0xFF3B2A6B, font = Ink.BRUSH), Move.WAVE, "1fab7", swing = 3f) {
        shade(0xFF3D3A8C, 0xFF7A5FB5)
        pic("1f315", .82f, .2f, .26f)
        glow(.82f, .2f, .35f, 0x59FFF1BF)
        stars(18, .6f)
        waves(.82f, 0x667FA7E8, 0x804F6FC4)
    }
    private val wedding = Look(Ink(GOLD, DEEP_GOLD, 0xFF4A0A1C, font = Ink.BRUSH), Move.BEAT, "1f48d", swing = 6f, front = {
        glints(0xFFFFF1C2, Triple(.12f, .18f, .07f), Triple(.87f, .22f, .06f), Triple(.2f, .5f, .04f), Triple(.8f, .52f, .05f))
    }) {
        shade(0xFF9B1B3B, 0xFF6E0F28)
        drift("1f339", 7, up = false, size = .12f, clear = .8f)
    }
    private val birthday = Look(Ink(WHITE, 0xFFFFF1CC, 0xFFC2185B), Move.HOP, "1f382", acts = true) {
        shade(0xFF4CC9F0, 0xFF48A9E6)
        drift("1f388", 6, up = true, size = .24f, clear = .95f)
        confetti(18)
    }
    private val cheers = Look(Ink(WHITE, 0xFFFFF0C2, 0xFF5B1A8C), Move.POP, "1f389", acts = true) {
        rays(0xFFFF5D8F, 0xFFFF4A80)
        confetti(22)
    }
    private val winner = Look(Ink(0xFFFFF3B0, 0xFFFFC300, 0xFF1D3557), Move.HOP, "1f3c6", hop = .05f) {
        rays(0xFF3A6EA5, 0xFF336398)
        confetti(20)
    }
    private val star = Look(Ink(0xFFFFF27A, 0xFFFFB800, 0xFF5B1A8C), Move.POP, "1f929", acts = true, front = {
        glints(WHITE, Triple(.12f, .2f, .07f), Triple(.88f, .16f, .08f), Triple(.8f, .52f, .05f), Triple(.17f, .55f, .05f))
    }) { bands(0xFF9D4EDD, 0xFF8F3FD0) }
    private val strong = Look(Ink(WHITE, 0xFFFFF1CC, 0xFF1D3557), Move.BEAT, "1f4aa", acts = true) { bands(0xFFE63946, 0xFFD9303E) }
    private val hug = Look(Ink(WHITE, 0xFFFFF1CC, 0xFF9A3412), Move.WAVE, "1f917", acts = true) { dots(0xFFFFA94D, 0xFFFF9A33) }
    private val bye = Look(Ink(WHITE, 0xFFE3F6FF, 0xFF0B4F7A), Move.SWING, "1f44b", acts = true) { bands(0xFF38BDF8, 0xFF2BB2EF) }
    private val money = Look(Ink(WHITE, 0xFFE6FFE9, 0xFF14532D), Move.SHAKE, "1f4b8", swing = 9f, hop = .04f) {
        plain(0xFF86D993)
        drift("1f4b5", 8, up = false, size = .17f, clear = .75f)
    }
    private val rocket = Look(Ink(0xFFFFF27A, 0xFFFFB800, 0xFF7A1E0C), Move.HOP, "1f680", swing = 5f, hop = .08f) {
        shade(0xFF101033, 0xFF3A2A7A)
        stars(36)
    }
    private val study = Look(Ink(0xFF2456A6, 0xFF173B78, WHITE), Move.TYPE, "1f913", acts = true) {
        plain(0xFFFDFBF3)
        lines(8, 0xFFBFD6EE)
    }
    private val clock = Look(Ink(WHITE, 0xFFFFE8E8, 0xFF7A0F1E), Move.SHAKE, "23f0", swing = 9f) { dots(0xFFFFB703, 0xFFFFA900) }
    private val blown = Look(Ink(0xFFFFE94D, 0xFFFF9F1C, 0xFF3A0D5C), Move.SHAKE, "1f92f", acts = true) {
        plain(0xFFF72585)
        print(0xFFD91A70)
        burst(.5f, .4f, .5f, 0xFF7209B7)
    }
    private val meh = Look(Ink(WHITE, 0xFFE8EEF7, 0xFF33415C), Move.SWING, "1f644", acts = true) { bands(0xFF8DA2C0, 0xFF8197B7) }
    private val silly = Look(Ink(0xFFFFF27A, 0xFFFFC300, 0xFF9D174D), Move.WAVE, "1f92a", acts = true) { bands(0xFFFF70A6, 0xFFFF5C98) }
    private val shy = Look(Ink(WHITE, 0xFFFFE9D6, 0xFF6B3A1A), Move.WAVE, "1f648", acts = true) { dots(0xFFF2A6B8, 0xFFEE97AB) }
    private val luck = Look(Ink(WHITE, 0xFFE2FBE8, 0xFF14532D), Move.WAVE, "1f340", swing = 12f) { rays(0xFFA7E08A, 0xFF9AD97B) }

    // For any words at all.
    private val neon = Look(Ink(WHITE, 0xFFFFD6F3, 0xFFFF2BC2, rim = 0x4DFF2BC2), Move.NONE) {
        shade(0xFF140A26, 0xFF221043)
        glow(.5f, .5f, .75f, if ((time * 24).toInt() in setOf(9, 11)) 0x26FF2BC2 else 0x66FF2BC2)
        stars(12, 1f, 0xFF6CF3FF)
    }
    private val gold = Look(Ink(0xFFFFF1B8, DEEP_GOLD, 0xFF5A3A06), Move.BEAT, front = {
        glints(0xFFFFFBE6, Triple(.1f, .16f, .09f), Triple(.9f, .2f, .07f), Triple(.84f, .84f, .09f), Triple(.15f, .8f, .06f), Triple(.5f, .1f, .05f))
    }) {
        rays(0xFF1B1B1F, 0xFF232329, y = .5f)
        glow(.5f, .5f, .8f, 0x40E9A820)
    }
    private val comic = Look(Ink(0xFFFF3B4E, 0xFFE0142E, 0xFF1A0A0A, rim = WHITE), Move.SHAKE) {
        plain(0xFFFFC300)
        print(0xFFFF9F1C, y = .5f)
        burst(.5f, .5f, .62f, WHITE)
    }
    private val candy = Look(Ink(WHITE, 0xFFFFF0FA, 0xFF7B2CBF), Move.HOP) { bands(0xFFFFB3D9, 0xFFFFC9E5, .2f) }
    private val sea = Look(Ink(WHITE, 0xFFE0FBFF, 0xFF075985), Move.WAVE) {
        shade(0xFFBDEBFA, 0xFF7FD3F2)
        disc(.82f, .2f, .1f, 0xFFFFD166)
        waves(.6f, 0xFF4CC1E8, 0xFF22A6D8, 0xFF0C8BC0, 0xFF0772A3)
    }
    private val paint = Look(Ink(0xFFFFE94D, 0xFFFFB800, 0xFF9B0F2E, rim = WHITE), Move.HOP, front = {
        for ((x, y) in listOf(.07f to .1f, .93f to .1f, .07f to .9f, .93f to .9f)) pic("1f33a", x, y, .3f, turn = 15 * now(1, x))
        for ((x, y) in listOf(.5f to .05f, .5f to .95f)) pic("1f33c", x, y, .2f, turn = 60 * time)
    }) { rays(0xFF0FA3B1, 0xFF0D95A2, y = .5f, n = 16) }
    private val typed = Look(Ink(0xFF1F2937, 0xFF1F2937, WHITE), Move.TYPE) {
        plain(0xFF22C1A1)
        dots(0xFF22C1A1, 0xFF1FB496)
        bubble(.5f, .48f, .92f, .82f, WHITE)
    }

    /** A page of what can be sent. */
    class Shelf(val name: Int, val things: List<Piece>)

    private infix fun String.by(look: String) = Piece(look, this)

    /** By name, because names are kept with what was sent. Never rename one. In the order they are offered for a person's own words. */
    val all: Map<String, Look> = linkedMapOf(
        "love" to love, "laugh" to laugh, "gold" to gold, "party" to party, "neon" to neon, "cool" to cool, "comic" to comic,
        "flowers" to flowers, "typed" to typed, "cry" to cry, "candy" to candy, "tiger" to tiger, "paint" to paint, "okay" to okay,
        "fire" to fire, "sea" to sea, "star" to star, "kiss" to kiss, "roll" to roll, "night" to night, "morning" to morning,
        "tea" to tea, "clap" to clap, "shock" to shock, "angry" to angry, "think" to think, "please" to please, "hug" to hug,
        "sleep" to sleep, "bye" to bye, "strong" to strong, "rocket" to rocket, "heart" to heart, "broken" to broken,
        "blown" to blown, "silly" to silly, "shy" to shy, "meh" to meh, "hungry" to hungry, "rice" to rice, "money" to money,
        "hundred" to hundred, "winner" to winner, "six" to six, "road" to road, "jam" to jam, "clock" to clock, "study" to study,
        "bloom" to bloom, "luck" to luck, "birthday" to birthday, "cheers" to cheers, "wedding" to wedding, "salam" to salam,
        "dua" to dua, "eid" to eid, "jumma" to jumma, "namaste" to namaste, "boishakh" to boishakh, "puja" to puja, "lamp" to lamp,
        "snow" to snow, "lotus" to lotus, "flag" to flag, "ekush" to ekush,
    )

    fun of(p: Piece): Look = all[p.look] ?: laugh

    val shelves = listOf(
        Shelf(R.string.art_everyday, listOf(
            "আসসালামু আলাইকুম" by "salam", "নমস্কার" by "namaste", "কেমন আছো?" by "hug", "শুভ সকাল" by "morning", "শুভ রাত্রি" by "night",
            "ধন্যবাদ" by "flowers", "ঠিক আছে" by "okay", "চা হবে?" by "tea", "আসছি…" by "road", "জ্যামে আছি" by "jam", "এক মিনিট!" by "clock",
            "ভাত খেয়েছো?" by "rice", "খিদে পেয়েছে" by "hungry", "ঘুম পাচ্ছে" by "sleep", "চলো!" by "rocket", "পরীক্ষা চলছে" by "study",
            "ভালো থেকো" by "bloom", "বাই বাই" by "bye",
        )),
        Shelf(R.string.art_fun, listOf(
            "হাহাহা" by "laugh", "হাসতে হাসতে শেষ" by "roll", "জোস!" by "cool", "পুরাই আগুন!" by "fire", "ওরে বাবা!" by "shock",
            "মাথা নষ্ট!" by "blown", "হালুম!" by "tiger", "ছক্কা!" by "six", "কী বলো?" by "think", "একশোতে একশো!" by "hundred",
            "পাগল নাকি?" by "silly", "ধুর!" by "meh", "টাকা দে!" by "money", "প্যারা নাই, চিল" by "sea",
        )),
        Shelf(R.string.art_feelings, listOf(
            "ভালোবাসি" by "love", "মিস করছি" by "kiss", "তুমি আমার" by "heart", "মন খারাপ" by "cry", "সরি" by "please", "রাগ করেছি" by "angry",
            "বুকে আয়" by "hug", "লজ্জা পেলাম" by "shy", "কষ্ট পেলাম" by "broken",
        )),
        Shelf(R.string.art_wishes, listOf(
            "শুভ জন্মদিন" by "birthday", "অভিনন্দন" by "cheers", "সাবাশ!" by "clap", "অসাধারণ!" by "star", "তুমি পারবে!" by "strong",
            "সেরা!" by "winner", "শুভকামনা" by "luck", "শুভ বিবাহ" by "wedding", "শুভ বিবাহবার্ষিকী" by "wedding", "আলহামদুলিল্লাহ" by "dua",
            "ইনশাআল্লাহ" by "salam", "মাশাআল্লাহ" by "gold", "দোয়া করবেন" by "dua",
        )),
        Shelf(R.string.art_feasts, listOf(
            "ঈদ মোবারক" by "eid", "রমজান মোবারক" by "eid", "জুমা মোবারক" by "jumma", "সালামি কই?" by "money", "শুভ নববর্ষ" by "boishakh",
            "শারদীয় শুভেচ্ছা" by "puja", "শুভ দীপাবলি" by "lamp", "শুভ বড়দিন" by "snow", "শুভ বুদ্ধপূর্ণিমা" by "lotus",
            "মহান বিজয় দিবস" by "flag", "মহান স্বাধীনতা দিবস" by "flag", "সাবাশ বাংলাদেশ" by "tiger", "অমর একুশে" by "ekush",
        )),
    ) + Shelf(R.string.art_bare, all.filterValues { it.bare }.keys.map { "" by it })
}
