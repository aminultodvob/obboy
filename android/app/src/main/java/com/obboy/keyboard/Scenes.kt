package com.obboy.keyboard

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** Our own pictures for under the keys, drawn here line by line. No picture files, nothing borrowed. */
enum class Scene(val paint: Brush.() -> Unit) {
    /** The Padma by moonlight, one boat going home. */
    RIVER({
        val water = .5f
        sky(0xFF0A1330, .3f to 0xFF14284F, water to 0xFF38507C)
        stars(70, .4f)
        light(.73f, .31f, .5f, 0x66F3DFA6)
        disc(.73f, .31f, 25f, 0xFFF1DDA4)
        disc(.722f, .3f, 5f, 0x22705E33)
        disc(.752f, .325f, 7f, 0x1C705E33)
        cloud(.6f, .37f, 60f, 0x40142748)
        cloud(.9f, .27f, 44f, 0x33142748)
        // The far bank, then nearer trees.
        ridge(water, 10f, 5f, 3, 0xFF22365C)
        bank(water, 0xFF152443)
        band(water, 1f, 0xFF2C4470, 0xFF0A1228)
        // The moon on the water, in broken strokes that widen as they come near.
        for (i in 0 until 26) {
            val y = water + .012f + i * i * .00072f
            val wide = 5f + i * 1.5f
            val x = .73f + (dice.nextFloat() - .5f) * (.02f + i * .0035f)
            stroke(x, y, wide * (.5f + dice.nextFloat() * .7f), .8f + i * .07f, fade(0xFFF1DDA4, .62f - i * .019f))
        }
        repeat(40) {
            val y = water + .03f + dice.nextFloat() * .44f
            stroke(dice.nextFloat(), y, 8f + dice.nextFloat() * 26f, .8f, 0x1FBBD0F0)
        }
        boat(.3f, .665f, 1f)
    }),

    /** The evening everyone goes up to the roof to look for it. */
    CRESCENT({
        sky(0xFF071B2B, .45f to 0xFF0E3A45, .8f to 0xFF1E5A57)
        stars(60, .6f)
        light(.5f, .36f, .42f, 0x4DEFD9A0)
        crescent(.5f, .36f, 27f, 0xFFF0DCA6)
        star(.548f, .325f, 4.2f, 0xFFF0DCA6)
        mosque(.24f, 1f, .8f, 0xFF114049)
        mosque(.8f, 1.02f, 1.05f, 0xFF0A2B35)
        lantern(.09f, .43f, 1f)
        lantern(.23f, .3f, .72f)
        lantern(.91f, .4f, .92f)
        lantern(.775f, .27f, .62f)
    }),

    /** Alpona on a red courtyard, as on the first morning of the year. */
    ALPONA({
        sky(0xFF7E1420, 1f to 0xFF5A0C18)
        light(.5f, .55f, .7f, 0x40D8412F)
        alpona(.5f, .62f, 104f)
        alpona(0f, .4f, 58f)
        alpona(1f, .4f, 58f)
        alpona(.02f, 1f, 64f)
        alpona(.98f, 1f, 64f)
    }),

    /** A red sun over green paddy. */
    PADDY({
        sky(0xFF073B2C, .4f to 0xFF0B5A3F, .62f to 0xFF157A50)
        light(.5f, .46f, .55f, 0x4DE8503C)
        disc(.5f, .47f, 62f, 0xFFC5202F)
        birds(.24f, .27f, 0xFF052A20)
        ridge(.6f, 7f, 5f, 5, 0xFF0A5239)
        field(.63f)
    }),

    /** Krishnachura in the heat of the year. */
    FLAME_TREE({
        sky(0xFFFFF3DF, .55f to 0xFFFFE6CB, 1f to 0xFFFBD6B4)
        light(.1f, .1f, .6f, 0x99FFFFFF)
        branch(1.03f, .1f, .5f, .36f, 7f)
        branch(.8f, .2f, .34f, .16f, 4f)
        branch(1.02f, .5f, .74f, .64f, 5f)
        branch(-.03f, .86f, .24f, .76f, 5f)
        for ((x, y, s) in listOf(
            Triple(.52f, .35f, 1.05f), Triple(.62f, .27f, 1.25f), Triple(.74f, .24f, 1.15f), Triple(.87f, .2f, 1.4f),
            Triple(.38f, .19f, .8f), Triple(.97f, .34f, 1.2f), Triple(.75f, .63f, .95f), Triple(.88f, .56f, 1.2f),
            Triple(.99f, .66f, 1f), Triple(.05f, .84f, 1.1f), Triple(.19f, .78f, .9f),
        )) blossom(x, y, s)
        repeat(16) { petal(dice.nextFloat(), .3f + dice.nextFloat() * .68f, 3.4f + dice.nextFloat() * 2f, dice.nextFloat() * 360, 0xB3E8452C) }
    }),

    /** The pitch from high in the stand, freshly mown. */
    PITCH({
        for (i in 0 until 12) strip(i / 12f, (i + 1) / 12f, if (i % 2 == 0) 0xFF14663A else 0xFF115833)
        light(.5f, .5f, .75f, 0x2EC9F2A0)
        pitch(0x80F3FBEF)
        light(0f, 0f, .5f, 0x4D04190F)
        light(1f, 1f, .5f, 0x4D04190F)
    }),

    /** Kash grass by the river at the end of a clear autumn day. */
    KASH({
        sky(0xFFDCEBF7, .45f to 0xFFF6EAE0, 1f to 0xFFF3D9C4)
        cloud(.24f, .3f, 74f, 0xB3FFFFFF)
        cloud(.8f, .2f, 58f, 0x99FFFFFF)
        light(.78f, .47f, .4f, 0x80FFE7B8)
        ridge(.6f, 5f, 4f, 9, 0xFFC9D3D4)
        band(.6f, .8f, 0xFFD5E2E8, 0xFFE7E3DB)
        ridge(.73f, 8f, 5f, 11, 0xFFC2C6A4)
        for (i in 0 until 26) {
            val near = i / 26f
            val x = (i * .381966f) % 1f
            kash(x, 1.03f, 74f + near * 64f + dice.nextFloat() * 22f, (dice.nextFloat() * .5f + .35f), .7f + near * .55f)
        }
    }),

    /** First light over the hills of Bandarban, mist still in the valleys. */
    HILLS({
        sky(0xFFF7E3D7, .3f to 0xFFFBE9DA, .7f to 0xFFE3E6EC)
        light(.3f, .32f, .5f, 0xB3FFF3D6)
        disc(.3f, .33f, 15f, 0xFFFFF6DE)
        val far = listOf(0xFFD3DCE8, 0xFFBECDDD, 0xFFA5BBCF, 0xFF8CA8BF)
        far.forEachIndexed { i, color ->
            val y = .4f + i * .135f
            ridge(y, 24f + i * 5f, 2.1f + i * .55f, 21 + i, color)
            band(y + .02f, y + .16f, 0x00F1EFEE, 0x80F1EFEE)
            band(y + .16f, y + .4f, 0x80F1EFEE, 0x00F1EFEE)
        }
        birds(.6f, .24f, 0xFF8CA0B4)
    }),
}

/** Places are parts of the width and height, sizes are dp on a phone 360 dp wide. */
class Brush(private val c: Canvas, private val w: Float, private val h: Float) {
    private val u = w / 360f
    val dice = Random(7)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val path = Path()

    private fun fill(color: Long): Paint {
        p.reset()
        p.isAntiAlias = true
        p.isDither = true
        p.color = color.toInt()
        return p
    }

    private fun line(color: Long, wide: Float) = fill(color).apply {
        style = Paint.Style.STROKE
        strokeWidth = wide * u
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun fade(color: Long, by: Float) = (color and 0xFFFFFF) or ((by.coerceIn(0f, 1f) * 255).toLong() shl 24)

    fun sky(top: Long, vararg to: Pair<Float, Long>) {
        val colors = intArrayOf(top.toInt(), *to.map { it.second.toInt() }.toIntArray())
        val stops = floatArrayOf(0f, *to.map { it.first }.toFloatArray())
        c.drawPaint(fill(0xFF000000).apply { shader = LinearGradient(0f, 0f, 0f, h, colors, stops, Shader.TileMode.CLAMP) })
    }

    fun light(x: Float, y: Float, r: Float, color: Long) = c.drawPaint(fill(0xFF000000).apply {
        shader = RadialGradient(x * w, y * h, r * w, color.toInt(), (color and 0xFFFFFF).toInt(), Shader.TileMode.CLAMP)
    })

    fun disc(x: Float, y: Float, r: Float, color: Long) = c.drawCircle(x * w, y * h, r * u, fill(color))

    fun band(from: Float, to: Float, top: Long, bottom: Long) = c.drawRect(0f, from * h, w, to * h, fill(0xFF000000).apply {
        shader = LinearGradient(0f, from * h, 0f, to * h, top.toInt(), bottom.toInt(), Shader.TileMode.CLAMP)
    })

    fun strip(from: Float, to: Float, color: Long) = c.drawRect(from * w, 0f, to * w + 1, h, fill(color))

    fun stroke(x: Float, y: Float, long: Float, thick: Float, color: Long) =
        c.drawLine(x * w - long * u / 2, y * h, x * w + long * u / 2, y * h, line(color, thick))

    fun stars(n: Int, down: Float) = repeat(n) {
        val y = dice.nextFloat() * down
        disc(dice.nextFloat(), y, .4f + dice.nextFloat() * .75f, fade(0xFFE8EDFF, (.75f - y) * (.3f + dice.nextFloat() * .7f)))
    }

    /** A long low cloud with a flat foot. */
    fun cloud(x: Float, y: Float, wide: Float, color: Long) {
        path.rewind()
        val l = x * w - wide * u / 2
        val b = y * h
        for ((at, r) in listOf(.16f to .1f, .34f to .17f, .56f to .2f, .76f to .13f)) {
            path.addCircle(l + at * wide * u, b - r * .6f * wide * u, r * wide * u, Path.Direction.CW)
        }
        path.addRoundRect(l, b - .13f * wide * u, l + wide * u, b + .03f * wide * u, .08f * wide * u, .08f * wide * u, Path.Direction.CW)
        c.save()
        c.clipRect(0f, 0f, w, b + .03f * wide * u)
        c.drawPath(path, fill(color))
        c.restore()
    }

    /** Hills: a few slow waves laid over one another. */
    fun ridge(y: Float, tall: Float, waves: Float, seed: Int, color: Long) {
        val r = Random(seed)
        val parts = List(5) { Triple(waves * (1 + it * .83f), r.nextFloat() * 6.28f, 1f / (1 + it * 1.25f)) }
        path.rewind()
        path.moveTo(0f, h)
        for (i in 0..120) {
            val x = i / 120f
            val up = parts.sumOf { (f, at, a) -> (sin(x * f * 6.28f + at) * a).toDouble() }.toFloat()
            path.lineTo(x * w, y * h - up * tall * u * .55f)
        }
        path.lineTo(w, h)
        path.close()
        c.drawPath(path, fill(color))
    }

    /** Trees along the far bank, and palms standing out of them. */
    fun bank(y: Float, color: Long) {
        var x = -.02f
        while (x < 1.02f) {
            val r = 3f + dice.nextFloat() * 6f
            if (x !in .5f..0.93f || r < 5f) disc(x, y - r * .25f * u / h, r, color)
            x += .013f
        }
        c.drawRect(0f, y * h - 2.4f * u, w, y * h, fill(color))
        for ((at, tall) in listOf(.06f to 27f, .1f to 20f, .17f to 24f, .47f to 17f)) palm(at, y, tall, color)
    }

    fun palm(x: Float, y: Float, tall: Float, color: Long) {
        val tx = x * w + tall * .12f * u
        val ty = y * h - tall * u
        path.rewind()
        path.moveTo(x * w, y * h)
        path.quadTo(x * w + tall * .14f * u, y * h - tall * .5f * u, tx, ty)
        c.drawPath(path, line(color, tall * .055f))
        for (a in listOf(-172, -142, -100, -62, -28, 4, 28, 155)) {
            val rad = a * PI.toFloat() / 180
            val r = tall * .4f * u
            path.rewind()
            path.moveTo(tx, ty)
            path.quadTo(tx + cos(rad) * r * .6f, ty + sin(rad) * r * .75f - r * .12f, tx + cos(rad) * r, ty + sin(rad) * r + r * .34f)
            c.drawPath(path, line(color, tall * .07f))
        }
    }

    /** A country boat: the hull high at both ends, the woven hood, the boatman standing at the stern. */
    fun boat(x: Float, y: Float, size: Float) {
        c.save()
        c.translate(x * w, y * h)
        c.scale(u * size, u * size)
        val dark = 0xFF060C1C
        val k = 1 / u
        for (i in 0 until 7) c.drawLine(-46f + i * 3.4f, 9f + i * 2.4f, 46f - i * 5f, 9f + i * 2.4f, line(fade(dark, .5f - i * .06f), 1.6f * k))
        path.rewind()
        path.moveTo(-64f, -13f)
        path.cubicTo(-44f, 3f, -22f, 4f, 0f, 4f)
        path.cubicTo(24f, 4f, 44f, 2f, 60f, -9f)
        path.cubicTo(48f, 9f, 30f, 11f, 0f, 11f)
        path.cubicTo(-32f, 11f, -50f, 7f, -64f, -13f)
        path.close()
        c.drawPath(path, fill(dark))
        path.rewind()
        path.moveTo(-23f, 5f)
        path.cubicTo(-22f, -17f, 18f, -17f, 21f, 5f)
        path.close()
        c.drawPath(path, fill(0xFF0B1530))
        for (i in 0..5) {
            path.rewind()
            path.moveTo(-19f + i * 7.2f, 4f)
            path.quadTo(-17f + i * 6.8f, -9f, -12.5f + i * 5.2f, -12f)
            c.drawPath(path, line(0x3DA9BCE0, .6f * k))
        }
        // A lamp inside.
        c.drawCircle(17f, -1f, 9f, fill(0xFF000000).apply {
            shader = RadialGradient(17f, -1f, 9f, 0xB3FFB457.toInt(), 0x00FFB457, Shader.TileMode.CLAMP)
        })
        c.drawCircle(17f, -1f, 1.5f, fill(0xFFFFD08A))
        // He leans on the oar.
        c.drawCircle(-41f, -27f, 2.7f, fill(dark))
        path.rewind()
        path.moveTo(-43.6f, -23.6f); path.lineTo(-38.4f, -23.6f); path.lineTo(-38f, -12f); path.lineTo(-37f, -1f)
        path.lineTo(-44.5f, -1f); path.lineTo(-43.8f, -12f)
        path.close()
        c.drawPath(path, fill(dark))
        c.drawLine(-39.5f, -21f, -48f, -15.5f, line(dark, 1.7f * k))
        c.drawLine(-46.5f, -25f, -61f, 17f, line(dark, 1.2f * k))
        c.restore()
    }

    fun crescent(x: Float, y: Float, r: Float, color: Long) {
        path.rewind()
        path.addCircle(x * w, y * h, r * u, Path.Direction.CW)
        val bite = Path().apply { addCircle(x * w + r * .42f * u, y * h - r * .2f * u, r * .83f * u, Path.Direction.CW) }
        path.op(bite, Path.Op.DIFFERENCE)
        c.drawPath(path, fill(color))
    }

    fun star(x: Float, y: Float, r: Float, color: Long) {
        path.rewind()
        for (i in 0 until 10) {
            val a = i * PI.toFloat() / 5 - PI.toFloat() / 2
            val d = if (i % 2 == 0) r else r * .42f
            val px = x * w + cos(a) * d * u
            val py = y * h + sin(a) * d * u
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        c.drawPath(path, fill(color))
    }

    /** Three domes and two minarets, windows lit. */
    fun mosque(x: Float, y: Float, size: Float, color: Long) {
        c.save()
        c.translate(x * w, y * h)
        c.scale(u * size, u * size)
        path.rewind()
        path.addRect(-62f, -44f, 62f, 6f, Path.Direction.CW)
        fun dome(cx: Float, foot: Float, r: Float) {
            path.moveTo(cx - r * .82f, foot)
            path.cubicTo(cx - r * 1.35f, foot - r * .85f, cx - r * .55f, foot - r * 1.35f, cx, foot - r * 1.9f)
            path.cubicTo(cx + r * .55f, foot - r * 1.35f, cx + r * 1.35f, foot - r * .85f, cx + r * .82f, foot)
            path.close()
            path.addRect(cx - .5f, foot - r * 2.35f, cx + .5f, foot - r * 1.8f, Path.Direction.CW)
            path.addCircle(cx, foot - r * 2.1f, 1.3f, Path.Direction.CW)
        }
        dome(0f, -44f, 23f)
        dome(-38f, -44f, 13f)
        dome(38f, -44f, 13f)
        for (s in listOf(-1, 1)) {
            path.addRect(s * 72f - 4.5f, -92f, s * 72f + 4.5f, 6f, Path.Direction.CW)
            path.addRect(s * 72f - 7f, -72f, s * 72f + 7f, -69f, Path.Direction.CW)
            path.addRect(s * 72f - 6.4f, -94f, s * 72f + 6.4f, -91.5f, Path.Direction.CW)
            dome(s * 72f, -93f, 5.5f)
        }
        path.fillType = Path.FillType.WINDING
        c.drawPath(path, fill(color))
        fun arch(cx: Float, foot: Float, wide: Float, tall: Float) {
            path.rewind()
            path.moveTo(cx - wide / 2, foot)
            path.lineTo(cx - wide / 2, foot - tall * .6f)
            path.quadTo(cx - wide / 2, foot - tall * .85f, cx, foot - tall)
            path.quadTo(cx + wide / 2, foot - tall * .85f, cx + wide / 2, foot - tall * .6f)
            path.lineTo(cx + wide / 2, foot)
            path.close()
            c.drawPath(path, fill(0xFF000000).apply {
                shader = LinearGradient(0f, foot - tall, 0f, foot, 0x73F2C772, 0xA6F2B45C.toInt(), Shader.TileMode.CLAMP)
            })
        }
        arch(0f, 4f, 17f, 32f)
        for (a in listOf(-46f, -28f, 28f, 46f)) arch(a, 0f, 9f, 22f)
        c.restore()
    }

    /** A pierced brass lantern on its chain. */
    fun lantern(x: Float, y: Float, size: Float) {
        light(x, y, .15f * size, 0x59FFC66B)
        c.drawLine(x * w, 0f, x * w, y * h - 17f * size * u, line(0x59E7C787, .7f))
        c.save()
        c.translate(x * w, y * h)
        c.scale(u * size, u * size)
        val brass = 0xFFC89A4B
        val k = 1 / u
        c.drawCircle(0f, -17.5f, 2f, line(brass, .9f * k))
        path.rewind()
        path.moveTo(-6.5f, -9f); path.quadTo(-2.5f, -10.5f, 0f, -15.5f); path.quadTo(2.5f, -10.5f, 6.5f, -9f); path.close()
        c.drawPath(path, fill(brass))
        path.rewind()
        path.moveTo(-6f, -9f); path.lineTo(-9.5f, 0f); path.lineTo(-5.5f, 11f); path.lineTo(5.5f, 11f); path.lineTo(9.5f, 0f); path.lineTo(6f, -9f); path.close()
        c.drawPath(path, fill(0xFF000000).apply {
            shader = RadialGradient(0f, 2f, 12f, 0xFFFFD98B.toInt(), 0xFFC97A2B.toInt(), Shader.TileMode.CLAMP)
        })
        c.drawPath(path, line(brass, 1f * k))
        for (s in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(s * 2.2f, -9f); path.lineTo(s * 3.4f, 0f); path.lineTo(s * 2f, 11f)
            c.drawPath(path, line(brass, .8f * k))
        }
        c.drawLine(-9.5f, 0f, 9.5f, 0f, line(brass, .8f * k))
        c.drawRect(-6.5f, 11f, 6.5f, 13f, fill(brass))
        c.drawCircle(0f, 15f, 1.6f, fill(brass))
        c.restore()
    }

    /** One round alpona, ring by ring, the way it grows under a hand: petals, dots, vines. */
    fun alpona(x: Float, y: Float, r: Float) {
        c.save()
        c.translate(x * w, y * h)
        c.scale(u, u)
        val rice = 0xFFF6E3CF
        val k = 1 / u
        fun ring(at: Float, thick: Float, by: Float = .5f) = c.drawCircle(0f, 0f, at * r, line(fade(rice, by), thick * k))
        fun around(n: Int, turn: Float = 0f, draw: () -> Unit) = repeat(n) {
            c.save()
            c.rotate(360f * (it + turn) / n)
            draw()
            c.restore()
        }
        fun leaf(from: Float, to: Float, wide: Float) {
            path.rewind()
            path.moveTo(0f, -from * r)
            path.cubicTo(wide * r, -(from + (to - from) * .35f) * r, wide * r * .8f, -(from + (to - from) * .75f) * r, 0f, -to * r)
            path.cubicTo(-wide * r * .8f, -(from + (to - from) * .75f) * r, -wide * r, -(from + (to - from) * .35f) * r, 0f, -from * r)
            path.close()
        }
        c.drawCircle(0f, 0f, .045f * r, fill(fade(rice, .62f)))
        around(8) { leaf(.07f, .24f, .055f); c.drawPath(path, fill(fade(rice, .5f))) }
        ring(.28f, 1.5f)
        around(24) { c.drawCircle(0f, -.325f * r, .013f * r, fill(fade(rice, .55f))) }
        ring(.37f, .8f)
        around(12) {
            leaf(.385f, .62f, .085f)
            c.drawPath(path, line(fade(rice, .55f), 1.4f * k))
            leaf(.43f, .56f, .036f)
            c.drawPath(path, fill(fade(rice, .45f)))
        }
        around(12, .5f) { c.drawCircle(0f, -.585f * r, .018f * r, fill(fade(rice, .5f))) }
        ring(.66f, 2f, .42f)
        ring(.695f, .7f, .42f)
        around(20) {
            path.rewind()
            path.moveTo(-.1f * r, -.72f * r)
            path.cubicTo(-.06f * r, -.86f * r, .075f * r, -.88f * r, .07f * r, -.79f * r)
            path.cubicTo(.065f * r, -.74f * r, .01f * r, -.755f * r, .02f * r, -.8f * r)
            c.drawPath(path, line(fade(rice, .42f), 1.4f * k))
        }
        around(20, .5f) { leaf(.86f, .97f, .028f); c.drawPath(path, fill(fade(rice, .34f))) }
        around(60) { c.drawCircle(0f, -1f * r, .0085f * r, fill(fade(rice, .34f))) }
        c.restore()
    }

    fun birds(x: Float, y: Float, color: Long) {
        for ((dx, dy, s) in listOf(Triple(0f, 0f, 6f), Triple(15f, -7f, 4.6f), Triple(27f, 1f, 3.8f), Triple(-14f, 7f, 4.2f), Triple(9f, 9f, 3.4f))) {
            val px = x * w + dx * u
            val py = y * h + dy * u
            path.rewind()
            path.moveTo(px - s * u, py - s * .3f * u)
            path.quadTo(px - s * .45f * u, py - s * .62f * u, px, py)
            path.quadTo(px + s * .45f * u, py - s * .62f * u, px + s * u, py - s * .3f * u)
            c.drawPath(path, line(color, s * .2f))
        }
    }

    /** Paddy, blade over blade, darker as it comes near, with ripe ears bent over. */
    fun field(from: Float) {
        val greens = listOf(0xFF1B8450, 0xFF126B40, 0xFF0C5233, 0xFF073A25)
        greens.forEachIndexed { i, color ->
            val foot = from + .09f + i * .105f
            ridge(foot, 3f, 3f, 40 + i, color)
            val tall = 13f + i * 9f
            var x = -.02f
            while (x < 1.02f) {
                val lean = (dice.nextFloat() - .42f) * tall * .75f
                val up = tall * (.7f + dice.nextFloat() * .5f)
                val px = x * w
                path.rewind()
                path.moveTo(px, foot * h + 3 * u)
                path.quadTo(px + lean * .2f * u, foot * h - up * .65f * u, px + lean * u, foot * h - up * u)
                c.drawPath(path, line(color, .9f + i * .35f))
                if (i in 1..2 && dice.nextInt(7) == 0) {
                    for (g in 0..4) {
                        val t = g / 4f
                        c.drawCircle(px + (lean + t * 5f) * u, foot * h - (up - t * t * 6f) * u, (.9f + i * .22f) * u, fill(0xB3C9A94E))
                    }
                }
                x += .0085f + i * .0022f
            }
        }
    }

    fun branch(x1: Float, y1: Float, x2: Float, y2: Float, thick: Float) {
        val (ax, ay) = x1 * w to y1 * h
        val (bx, by) = x2 * w to y2 * h
        val n = 14
        for (i in 0 until n) {
            fun at(t: Float) = (ax + (bx - ax) * t) to (ay + (by - ay) * t - sin(t * PI.toFloat()) * 9f * u)
            val (px, py) = at(i / n.toFloat())
            val (qx, qy) = at((i + 1) / n.toFloat())
            c.drawLine(px, py, qx, qy, line(0xFF8A6450, thick * (1 - i / (n + 3f))))
            if (i > 3 && i % 3 == 0) fern(qx, qy, if (i % 2 == 0) 60f else -130f)
        }
    }

    /** Its leaves are like small ferns. */
    private fun fern(x: Float, y: Float, turn: Float) {
        c.save()
        c.translate(x, y)
        c.rotate(turn)
        c.scale(u, u)
        c.drawLine(0f, 0f, 27f, 0f, line(0xFF9DB07A, .8f / u))
        for (i in 1..8) for (s in listOf(-1f, 1f)) {
            c.save()
            c.translate(i * 3.2f, 0f)
            c.rotate(s * 62f)
            val long = 7.5f - kotlin.math.abs(i - 4) * .8f
            c.drawOval(0f, -1f, long, 1f, fill(0xFFA9BC82))
            c.restore()
        }
        c.restore()
    }

    /** A cluster: five spoon-shaped petals to a flower, one of them pale, and long stamens. */
    fun blossom(x: Float, y: Float, size: Float) {
        val reds = longArrayOf(0xFFE23B25, 0xFFEE5A34, 0xFFF0713F, 0xFFD42F22)
        for ((dx, dy, s) in listOf(Triple(-11f, 4f, .8f), Triple(10f, 7f, .85f), Triple(4f, -9f, .75f), Triple(-3f, 1f, 1f))) {
            c.save()
            c.translate(x * w + dx * size * u, y * h + dy * size * u)
            c.scale(u * size * s, u * size * s)
            c.rotate(dice.nextFloat() * 72)
            val color = reds[dice.nextInt(reds.size)]
            for (i in 0 until 5) {
                c.save()
                c.rotate(i * 72f)
                path.rewind()
                path.moveTo(0f, 0f)
                path.cubicTo(-1.6f, -4f, -6.4f, -6.5f, -4.6f, -11f)
                path.cubicTo(-3f, -13.4f, 3f, -13.4f, 4.6f, -11f)
                path.cubicTo(6.4f, -6.5f, 1.6f, -4f, 0f, 0f)
                path.close()
                c.drawPath(path, fill(if (i == 0) 0xFFFBE3BE else color))
                c.drawPath(path, line(0x1A5A0C05, .5f / u))
                c.restore()
            }
            for (i in 0 until 7) {
                val a = (i * 21f - 60f) * PI.toFloat() / 180
                c.drawLine(0f, 0f, cos(a) * 8f, sin(a) * 8f, line(0x99B0201A, .45f / u))
                c.drawCircle(cos(a) * 8f, sin(a) * 8f, .8f, fill(0xFFF5C04A))
            }
            c.restore()
        }
    }

    fun petal(x: Float, y: Float, size: Float, turn: Float, color: Long) {
        c.save()
        c.translate(x * w, y * h)
        c.rotate(turn)
        c.scale(u * size, u * size)
        path.rewind()
        path.moveTo(0f, 1f)
        path.cubicTo(-.9f, .3f, -.8f, -.9f, 0f, -1f)
        path.cubicTo(.8f, -.9f, .5f, .3f, 0f, 1f)
        path.close()
        c.drawPath(path, fill(color))
        c.restore()
    }

    /** The markings of a football pitch lying on its side, true to their proportions. */
    fun pitch(color: Long) {
        val l = 16f * u
        val t = max(58f * u, h * .2f)
        val b = h - 14f * u
        val r = w - l
        val chalk = line(color, 1.5f)
        val m = (b - t) / 68f
        val mid = (t + b) / 2
        c.drawRect(l, t, r, b, chalk)
        c.drawLine(w / 2, t, w / 2, b, chalk)
        c.drawCircle(w / 2, mid, 9.15f * m, chalk)
        for (s in listOf(1f, -1f)) {
            val goal = if (s > 0) l else r
            fun box(deep: Float, half: Float) =
                c.drawRect(minOf(goal, goal + s * deep * m), mid - half * m, maxOf(goal, goal + s * deep * m), mid + half * m, chalk)
            box(16.5f, 20.16f)
            box(5.5f, 9.16f)
            val spot = goal + s * 11 * m
            c.save()
            c.clipRect(minOf(goal + s * 16.5f * m, goal + s * 30 * m), t, maxOf(goal + s * 16.5f * m, goal + s * 30 * m), b)
            c.drawCircle(spot, mid, 9.15f * m, chalk)
            c.restore()
            c.drawCircle(spot, mid, 1.5f * u, fill(color))
            line(color, 1.5f)
            for (y in listOf(t, b)) {
                c.save()
                c.clipRect(l, t, r, b)
                c.drawCircle(goal, y, 2.4f * m, chalk)
                c.restore()
            }
        }
        c.drawCircle(w / 2, mid, 2f * u, fill(color))
    }

    /** One stem of kash: the plume is many fine hairs, all blown the same way. */
    fun kash(x: Float, foot: Float, tall: Float, lean: Float, size: Float) {
        val fx = x * w
        val fy = foot * h
        val tx = fx + lean * tall * .42f * u
        val ty = fy - tall * u
        path.rewind()
        path.moveTo(fx, fy)
        path.quadTo(fx + lean * tall * .06f * u, fy - tall * .6f * u, tx, ty)
        c.drawPath(path, line(0xFFB3B58C, 1.1f * size))
        for (s in listOf(-1f, 1f)) {
            path.rewind()
            path.moveTo(fx, fy)
            path.quadTo(fx + s * 5f * size * u, fy - tall * .35f * u, fx + (s * 17f + lean * 8f) * size * u, fy - tall * .46f * u)
            c.drawPath(path, line(0xFFBDC096, 1.2f * size))
        }
        val n = 34
        for (i in 0 until n) {
            val t = i / (n - 1f)
            // Down the stem from its tip.
            val q = 1 - t * .42f
            val px = (1 - q) * (1 - q) * fx + 2 * q * (1 - q) * (fx + lean * tall * .06f * u) + q * q * tx
            val py = (1 - q) * (1 - q) * fy + 2 * q * (1 - q) * (fy - tall * .6f * u) + q * q * ty
            val long = (5f + sin(t * PI.toFloat() * .86f + .3f) * 12f) * size * u
            for (s in listOf(-.55f, .2f, 1f)) {
                val ex = px + (s * .52f + lean * .75f) * long
                val ey = py - long * (.62f - .1f * s) + dice.nextFloat() * 2 * u
                path.rewind()
                path.moveTo(px, py)
                path.quadTo(px + s * .18f * long, py - long * .5f, ex, ey)
                c.drawPath(path, line(if (s > .5f) 0xB3E9DCD0 else 0xD9FFFDF9, .95f * size))
            }
        }
    }

    /** The grain of paper. It also hides the steps in long, soft shades. */
    fun grain() {
        val n = 96
        val dots = IntArray(n * n) {
            val v = dice.nextInt(-9, 10)
            if (v < 0) (-v shl 24) else (v shl 24) or 0xFFFFFF
        }
        c.drawPaint(fill(0xFF000000).apply {
            shader = BitmapShader(Bitmap.createBitmap(dots, n, n, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        })
    }
}
