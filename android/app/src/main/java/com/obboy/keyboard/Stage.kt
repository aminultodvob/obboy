package com.obboy.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Painted letters: two shades from top to bottom, the side one sees below them, and a rim round it all. */
class Ink(val top: Long, val bottom: Long, val side: Long, val rim: Long = 0, val font: String = FAT) {
    companion object {
        const val FAT = "BalooDa2.ttf"
        const val BRUSH = "Galada.ttf"
    }
}

/** How letters move. All of them end where they began. */
enum class Move { NONE, POP, WAVE, HOP, BEAT, SHAKE, SWING, TYPE }

/** The 3D pictures, read from the app and kept for a while. Those that move can be read in [half] their size. */
class Art(context: Context, private val half: Boolean = false) {
    private val app = context.applicationContext
    private val kept = object : LruCache<String, Bitmap>(min(40 shl 20, (Runtime.getRuntime().maxMemory() / 6).toInt())) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** Null until it has been [load]ed. */
    fun ready(name: String): Bitmap? = kept.get(name)

    /** Reads it if need be. Not for the main thread. */
    @Synchronized
    fun load(name: String): Bitmap = kept.get(name) ?: app.assets.open("art/$name.webp").use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = if (half && '/' in name) 2 else 1 })!!
    }.also { kept.put(name, it) }

    fun drop() = kept.evictAll()

    fun font(name: String) = Fonts.get(app, name, 0)
}

/**
 * Where stickers and GIFs are drawn. Places and sizes are parts of the width and the height. [t] goes from 0 to 1
 * and round again, and everything that moves is back in its place by then.
 */
class Stage(
    private val c: Canvas,
    private val wide: Float,
    private val tall: Float,
    private val t: Float,
    private val art: Art,
    /** Which picture to draw, if it is there yet. */
    private val find: (String) -> Bitmap?,
) {
    private val p = Paint()
    private val path = Path()
    private val from = Rect()
    private val to = RectF()

    private fun fill(color: Long): Paint {
        p.reset()
        p.flags = Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
        p.color = color.toInt()
        return p
    }

    private fun line(color: Long, thick: Float) = fill(color).apply {
        style = Paint.Style.STROKE
        strokeWidth = thick * tall
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun swing(x: Float) = sin(x * TAU)
    private fun fade(color: Long, by: Float) = (color and 0xFFFFFF) or ((by.coerceIn(0f, 1f) * (color ushr 24 and 0xFF).toFloat()).toLong() shl 24)

    // ---- Grounds ----

    fun plain(color: Long) = c.drawPaint(fill(color))

    fun shade(vararg colors: Long) = c.drawPaint(fill(0xFF000000).apply {
        shader = LinearGradient(0f, 0f, 0f, tall, IntArray(colors.size) { colors[it].toInt() }, null, Shader.TileMode.CLAMP)
    })

    fun glow(x: Float, y: Float, r: Float, color: Long) = c.drawPaint(fill(0xFF000000).apply {
        shader = RadialGradient(x * wide, y * tall, r * tall, color.toInt(), (color and 0xFFFFFF).toInt(), Shader.TileMode.CLAMP)
    })

    fun disc(x: Float, y: Float, r: Float, color: Long) = c.drawCircle(x * wide, y * tall, r * tall, fill(color))

    /** Rays that go round. */
    fun rays(ground: Long, ray: Long, x: Float = .5f, y: Float = .42f, n: Int = 12) {
        plain(ground)
        val r = hypot(wide, tall)
        val step = TAU / n
        path.rewind()
        for (i in 0 until n) {
            val a = (i + t) * step
            path.moveTo(x * wide, y * tall)
            path.lineTo(x * wide + cos(a) * r, y * tall + sin(a) * r)
            path.lineTo(x * wide + cos(a + step / 2) * r, y * tall + sin(a + step / 2) * r)
            path.close()
        }
        c.drawPath(path, fill(ray))
    }

    /** Slanting bands that slide along. */
    fun bands(ground: Long, band: Long, thick: Float = .16f) {
        plain(ground)
        val d = thick * tall
        path.rewind()
        var x = -tall + (t - 1) * 2 * d
        while (x < wide) {
            path.moveTo(x, tall)
            path.lineTo(x + tall, 0f)
            path.lineTo(x + tall + d, 0f)
            path.lineTo(x + d, tall)
            path.close()
            x += 2 * d
        }
        c.drawPath(path, fill(band))
    }

    /** A field of dots that drifts. */
    fun dots(ground: Long, dot: Long, gap: Float = .13f, r: Float = .026f) {
        plain(ground)
        val d = gap * tall
        val ink = fill(dot)
        var row = 0
        var y = -d + t * d
        while (y < tall + d) {
            var x = -d + t * d + (row % 2) * d / 2
            while (x < wide + d) {
                c.drawCircle(x, y, r * tall, ink)
                x += d
            }
            y += d / 2
            row++
        }
    }

    /** Dots that grow towards the edge, as in old comics. */
    fun print(dot: Long, x: Float = .5f, y: Float = .45f) {
        val d = .066f * tall
        val ink = fill(dot)
        var row = 0
        var py = 0f
        while (py < tall + d) {
            var px = (row % 2) * d / 2
            while (px < wide + d) {
                val far = hypot(px - x * wide, py - y * tall) / tall
                val r = (far - .36f + .03f * swing(t)) * .1f
                if (r > .003f) c.drawCircle(px, py, min(r, .036f) * tall, ink)
                px += d
            }
            py += d / 2
            row++
        }
    }

    /** A jagged star behind a shout. */
    fun burst(x: Float, y: Float, r: Float, color: Long, points: Int = 16) {
        val beat = 1 + .045f * swing(t * 2)
        path.rewind()
        for (i in 0 until points * 2) {
            val a = (i / (points * 2f)) * TAU
            val d = r * tall * beat * (if (i % 2 == 0) 1f + .12f * ((i / 2) % 3 - 1) else .7f)
            val px = x * wide + cos(a) * d * 1.18f
            val py = y * tall + sin(a) * d
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        c.drawPath(path, fill(color))
    }

    /** Water, or hills, or cloth: [layers] of slow waves from [y] down. */
    fun waves(y: Float, vararg layers: Long) = layers.forEachIndexed { i, color ->
        path.rewind()
        path.moveTo(0f, tall)
        val foot = (y + i * .085f) * tall
        for (s in 0..40) {
            val x = s / 40f
            val way = if (i % 2 == 0) t else -t
            path.lineTo(x * wide, foot + swing(x * 2 + way + i * .37f) * .018f * tall + swing(x * 3 - way + i * .2f) * .009f * tall)
        }
        path.lineTo(wide, tall)
        path.close()
        c.drawPath(path, fill(color))
    }

    // ---- Things in the air ----

    fun stars(n: Int, down: Float = 1f, color: Long = 0xFFFFF3C9) {
        val dice = Random(5)
        repeat(n) {
            val x = dice.nextFloat()
            val y = dice.nextFloat() * down
            val shine = .5f + .5f * swing(t * (1 + it % 2) + dice.nextFloat())
            spark(x * wide, y * tall, (.008f + dice.nextFloat() * .016f) * tall * (.55f + .45f * shine), fade(color, .35f + .65f * shine))
        }
    }

    /** A star with four thin points. */
    private fun spark(x: Float, y: Float, r: Float, color: Long) {
        path.rewind()
        path.moveTo(x, y - r)
        path.quadTo(x, y, x + r, y)
        path.quadTo(x, y, x, y + r)
        path.quadTo(x, y, x - r, y)
        path.quadTo(x, y, x, y - r)
        path.close()
        c.drawPath(path, fill(color))
    }

    /** A few large glints that come and go. */
    fun glints(color: Long = 0xFFFFFFFF, vararg at: Triple<Float, Float, Float>) = at.forEachIndexed { i, (x, y, r) ->
        spark(x * wide, y * tall, r * tall * max(0f, .35f + .65f * swing(t + i * .37f)), color)
    }

    /** Pictures that rise from below, or fall from above. */
    fun drift(name: String, n: Int, up: Boolean, size: Float = .13f, seed: Int = 3, clear: Float = 1f) {
        val dice = Random(seed)
        repeat(n) {
            val at = (t + it / n.toFloat()) % 1
            val x = ((it * .618f + dice.nextFloat() * .2f) % 1f) + .025f * swing(at * 2 + it * .3f)
            val y = if (up) 1.15f - at * 1.3f else -.15f + at * 1.3f
            pic(name, x, y, size * (.65f + dice.nextFloat() * .6f), turn = (if (up) 14f else 40f) * swing(at + it * .4f), clear = clear)
        }
    }

    fun confetti(n: Int = 34) {
        val dice = Random(11)
        val colors = longArrayOf(0xFFFFD23F, 0xFFFF4D6D, 0xFF3DDC97, 0xFF4CC9F0, 0xFFFFFFFF, 0xFFFF9F1C)
        repeat(n) {
            val at = (t + dice.nextFloat()) % 1
            val x = dice.nextFloat() + .03f * swing(at * 2)
            c.save()
            c.translate(x * wide, (-.06f + at * 1.12f) * tall)
            c.rotate(dice.nextFloat() * 360 + at * 360)
            c.scale(1f, cos((at * 2 + dice.nextFloat()) * TAU))
            val w = (.016f + dice.nextFloat() * .012f) * tall
            c.drawRoundRect(-w, -w * .6f, w, w * .6f, w * .25f, w * .25f, fill(colors[it % colors.size]))
            c.restore()
        }
    }

    fun rain(n: Int = 40, color: Long = 0x8CDDEBFF) {
        val dice = Random(4)
        val ink = line(color, .009f)
        repeat(n) {
            val at = (t * 2 + dice.nextFloat()) % 1
            val x = dice.nextFloat() * 1.2f - .1f - at * .1f
            val y = -.1f + at * 1.2f
            c.drawLine(x * wide, y * tall, (x - .012f) * wide, (y + .075f) * tall, ink)
        }
    }

    // ---- Pictures ----

    /** A picture round (x, y), [size] of the height. */
    fun pic(name: String, x: Float, y: Float, size: Float, turn: Float = 0f, squash: Float = 1f, clear: Float = 1f, mirror: Boolean = false) {
        val b = find(name) ?: return
        from.set(0, 0, b.width, b.height)
        put(b, x, y, size, turn, squash, clear, mirror)
    }

    /** The same picture, moving by itself. */
    fun act(name: String, x: Float, y: Float, size: Float, turn: Float = 0f) {
        val b = find("moving/$name") ?: return
        val i = (t * FRAMES).toInt() % FRAMES
        val s = b.width / COLUMNS
        from.set(i % COLUMNS * s, i / COLUMNS * s, i % COLUMNS * s + s, i / COLUMNS * s + s)
        put(b, x, y, size, turn, 1f, 1f, false)
    }

    private fun put(b: Bitmap, x: Float, y: Float, size: Float, turn: Float, squash: Float, clear: Float, mirror: Boolean) {
        val r = size * tall / 2
        c.save()
        c.translate(x * wide, y * tall)
        if (turn != 0f) c.rotate(turn)
        c.scale(if (mirror) -1f else 1f, 1f)
        to.set(-r / squash, r - 2 * r * squash, r / squash, r)
        c.drawBitmap(b, from, to, fill(0xFF000000).apply { alpha = (clear * 255).toInt() })
        c.restore()
    }

    // ---- Words ----

    /** [text] as large as it fits into the box round (x, y). */
    fun words(text: String, ink: Ink, move: Move, x: Float, y: Float, w: Float, h: Float, turn: Float = 0f) {
        val set = setting(text, ink.font, w * wide, h * tall)
        if (set.size <= 0f) return
        c.save()
        c.translate(x * wide, y * tall)
        c.rotate(turn + if (move == Move.SWING) 4f * swing(t) else 0f)
        if (move == Move.BEAT) (1 + .07f * max(0f, swing(t * 2)) + .03f * max(0f, swing(t * 2 + .25f))).let { c.scale(it, it) }
        if (move == Move.SHAKE) Random((t * FRAMES).toInt()).let { c.translate((it.nextFloat() - .5f) * .035f * tall, (it.nextFloat() - .5f) * .035f * tall) }
        val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        pen.typeface = art.font(ink.font)
        pen.textSize = set.size
        pen.strokeJoin = Paint.Join.ROUND
        val deep = set.size * .075f
        // Rims first, then sides, then faces, so that no letter lies on its neighbour's face.
        if (ink.rim != 0L) letters(set, move) { s, lx, ly ->
            pen.style = Paint.Style.FILL_AND_STROKE
            pen.strokeWidth = set.size * .3f
            pen.color = ink.rim.toInt()
            c.drawText(s, lx, ly, pen)
            c.drawText(s, lx, ly + deep, pen)
        }
        letters(set, move) { s, lx, ly ->
            pen.style = Paint.Style.FILL_AND_STROKE
            pen.strokeWidth = set.size * .13f
            pen.color = ink.side.toInt()
            for (i in 0..3) c.drawText(s, lx, ly + deep * i / 3, pen)
        }
        pen.style = Paint.Style.FILL
        letters(set, move) { s, lx, ly ->
            pen.shader = LinearGradient(0f, ly - set.size * .62f, 0f, ly, ink.top.toInt(), ink.bottom.toInt(), Shader.TileMode.CLAMP)
            c.drawText(s, lx, ly, pen)
        }
        c.restore()
    }

    /** Goes through the letters, each where it is just now. Where they keep together they go a line at a time, for a better join. */
    private inline fun letters(set: Setting, move: Move, draw: (String, Float, Float) -> Unit) {
        val apart = move == Move.POP || move == Move.WAVE || move == Move.HOP || move == Move.TYPE
        if (!apart) return set.lines.forEach { draw(it.text, it.left, it.foot) }
        var i = 0
        for (l in set.lines) for ((k, s) in l.letters.withIndex()) {
            val part = i++ / max(1, set.count).toFloat()
            if (s.isBlank()) continue
            val x = l.left + l.at[k]
            when (move) {
                Move.WAVE -> draw(s, x, l.foot + swing(t - part) * .075f * set.size)
                Move.HOP -> {
                    val at = t * 1.5f - part * .9f
                    draw(s, x, l.foot - if (at in 0f..0.5f) swing(at) * .24f * set.size else 0f)
                }
                Move.TYPE -> if ((t + .55f) % 1 > part * .5f) draw(s, x, l.foot)
                else -> {
                    // Whole when the loop begins, gone near its end, and then one after another they are back.
                    val now = (t + .42f) % 1
                    val at = (now - part * .3f) / .13f
                    if (at <= 0f) continue
                    val grow = if (now > .94f) (1 - now) / .06f else if (at >= 1f) 1f else 1 + 2.7f * (at - 1) * (at - 1) * (at - 1) + 1.7f * (at - 1) * (at - 1)
                    val mid = x + l.widths[k] / 2
                    c.save()
                    c.scale(grow, grow, mid, l.foot - set.size * .3f)
                    draw(s, x, l.foot)
                    c.restore()
                }
            }
        }
    }

    private class Line(val text: String, val letters: List<String>, val at: FloatArray, val widths: FloatArray, val left: Float, val foot: Float)

    /** Words broken into lines, as large as will fit. */
    private class Setting(val size: Float, val lines: List<Line>, val count: Int)

    private fun setting(text: String, font: String, w: Float, h: Float): Setting {
        val key = "$font|$w|$h|$text"
        settings.get(key)?.let { return it }
        val pen = Paint().apply { typeface = art.font(font); textSize = 100f }
        // Between two lines of letters, and what stands above and below them all, in parts of their size.
        val step = if (font == Ink.BRUSH) 1.02f else 1.0f
        val around = .36f
        val parts = text.split(' ', '\n').filter { it.isNotEmpty() }
        var best = 0f
        var lines = listOf(text)
        val wide = FloatArray(parts.size) { pen.measureText(parts[it]) }
        for (n in 1..min(4, parts.size)) {
            val broken = split(parts, wide, pen.measureText(" "), n)
            val size = min(w / (broken.maxOf { pen.measureText(it) } / 100 + .2f), h / (n * step + around))
            if (size > best) {
                best = size
                lines = broken
            }
        }
        best = min(best, .46f * tall)
        pen.textSize = best
        val high = (lines.size * step + around) * best
        val all = lines.mapIndexed { i, s ->
            val letters = Core.letters(s)
            val widths = FloatArray(letters.size) { pen.measureText(letters[it]) }
            val at = FloatArray(letters.size)
            for (k in 1 until at.size) at[k] = at[k - 1] + widths[k - 1]
            Line(s, letters, at, widths, -pen.measureText(s) / 2, -high / 2 + (i * step + .93f) * best)
        }
        return Setting(best, all, all.sumOf { it.letters.size }).also { settings.put(key, it) }
    }

    /** Into [n] lines, the widest of them as narrow as can be. The words are so [wide], with [gap] between them. */
    private fun split(parts: List<String>, wide: FloatArray, gap: Float, n: Int): List<String> {
        // For so many lines, from each word on: how wide the widest is, and with which word the second begins.
        val least = Array(n + 1) { FloatArray(parts.size + 1) { Float.MAX_VALUE } }
        val next = Array(n + 1) { IntArray(parts.size + 1) }
        least[0][parts.size] = 0f
        for (lines in 1..n) for (from in 0..parts.size - lines) {
            var w = -gap
            for (to in from + 1..parts.size - lines + 1) {
                w += wide[to - 1] + gap
                val widest = max(w, least[lines - 1][to])
                // Of two that are as good, the one whose first lines are fuller.
                if (widest <= least[lines][from]) {
                    least[lines][from] = widest
                    next[lines][from] = to
                }
            }
        }
        var at = 0
        return List(n) { i -> parts.subList(at, next[n - i][at]).joinToString(" ").also { at = next[n - i][at] } }
    }

    /** How large the letters would be in a box. */
    fun fits(text: String, ink: Ink, w: Float, h: Float) = setting(text, ink.font, w * wide, h * tall).size / tall

    /** Our own scenes, for the grounds that need them. */
    val brush by lazy { Brush(c, wide, tall) }
    fun now(times: Int = 1, shift: Float = 0f) = swing(t * times + shift)
    fun turn(degrees: Float, x: Float, y: Float, draw: () -> Unit) {
        c.save()
        c.rotate(degrees, x * wide, y * tall)
        draw()
        c.restore()
    }
    fun inside(shape: Path.() -> Unit, draw: () -> Unit) {
        val clip = Path().apply(shape)
        c.save()
        c.clipPath(clip)
        draw()
        c.restore()
    }
    val time get() = t
    val broad get() = wide / tall
    /** One round alpona without shades, for behind words. */
    fun alpona(x: Float, y: Float, r: Float, color: Long) {
        c.save()
        c.translate(x * wide, y * tall)
        val d = r * tall / 2
        val thin = line(color, .007f)
        fun petals(n: Int, from: Float, to: Float, wide: Float) = repeat(n) {
            c.save()
            c.rotate(360f * it / n)
            path.rewind()
            path.moveTo(0f, -from * d)
            path.cubicTo(wide * d, -(from + (to - from) * .35f) * d, wide * .8f * d, -(from + (to - from) * .75f) * d, 0f, -to * d)
            path.cubicTo(-wide * .8f * d, -(from + (to - from) * .75f) * d, -wide * d, -(from + (to - from) * .35f) * d, 0f, -from * d)
            path.close()
            c.drawPath(path, thin)
            c.restore()
        }
        fun beads(n: Int, at: Float, size: Float) = repeat(n) {
            val a = (it + .5f) / n * TAU
            c.drawCircle(cos(a) * at * d, sin(a) * at * d, size * d, fill(color))
        }
        petals(8, .06f, .3f, .1f)
        c.drawCircle(0f, 0f, .36f * d, line(color, .007f))
        beads(24, .41f, .013f)
        line(color, .007f)
        petals(16, .46f, .72f, .085f)
        beads(16, .74f, .016f)
        c.drawCircle(0f, 0f, .8f * d, line(color, .01f))
        petals(24, .84f, .98f, .055f)
        beads(48, 1.03f, .009f)
        c.restore()
    }

    /** The Shaheed Minar, our own drawing: [high] is its height, and it stands at (x, foot). */
    fun minar(x: Float, foot: Float, high: Float) {
        c.save()
        c.translate(x * wide, foot * tall)
        val k = high * tall / 464
        c.scale(k, k)
        fun frame(mid: Float, w: Float, top: Float, neck: Float, post: Float, bars: Int, slant: Float) {
            val l = mid - w / 2
            val r = mid + w / 2
            // The side frames turn towards the middle.
            fun at(px: Float, y: Float) = if (y == 0f) 0f else y + slant * (px - mid) / w
            fun part(a: Float, b: Float, color: Long, up: Float = neck, down: Float = 0f, wide: Boolean = false) {
                val g = if (wide) 1.07f else 1f
                path.rewind()
                path.moveTo(mid + (a - mid) * g, at(a, up))
                path.lineTo(mid + (b - mid) * g, at(b, up))
                path.lineTo(b, at(b, down))
                path.lineTo(a, at(a, down))
                path.close()
                c.drawPath(path, fill(color))
            }
            val gap = (w - 2 * post) / (bars + 1)
            for (i in 1..bars) (l + post + gap * i).let {
                part(it - 2, it + 2, 0xFF8F8A83)
                part(it - 2, it + 2, 0xFFA9A49C, top + post, neck, true)
            }
            for ((a, b) in listOf(l to l + post, r - post to r)) {
                part(a, b, 0xFFB9B3A9)
                part(a, b, WHITE, top, neck, true)
            }
            part(l, r, WHITE, top, top + post, true)
        }
        frame(-342f, 104f, -230f, -160f, 15f, 3, 14f)
        frame(342f, 104f, -230f, -160f, 15f, 3, -14f)
        frame(-198f, 132f, -308f, -220f, 18f, 3, 12f)
        frame(198f, 132f, -308f, -220f, 18f, 3, -12f)
        frame(0f, 208f, -464f, -324f, 25f, 4, 0f)
        for ((i, color) in longArrayOf(0xFFB9B4AC, 0xFF96918A, 0xFF736F69).withIndex()) {
            val w = 400f + 50 * i
            c.drawRect(-w, 16f * i, w, 16f * i + 16, fill(color))
        }
        c.restore()
    }

    /** A bubble to talk in. */
    fun bubble(x: Float, y: Float, w: Float, h: Float, color: Long) {
        val r = .1f * tall
        val left = (x - w / 2) * wide
        val foot = (y + h / 2) * tall
        c.drawRoundRect(left, (y - h / 2) * tall, (x + w / 2) * wide, foot, r, r, fill(color))
        path.rewind()
        path.moveTo(left + r, foot - r)
        path.lineTo(left + r * .7f, foot + r * .8f)
        path.lineTo(left + r * 2.4f, foot - 1)
        path.close()
        c.drawPath(path, fill(color))
    }

    /** Lines to write on. */
    fun lines(n: Int, color: Long) {
        for (i in 1..n) c.drawRect(0f, i * tall / (n + 1), wide, i * tall / (n + 1) + .006f * tall, fill(color))
    }

    fun road(y: Float, color: Long, mark: Long) {
        c.drawRect(0f, y * tall, wide, tall, fill(color))
        val d = .3f * tall
        var x = -t * d
        while (x < wide) {
            c.drawRoundRect(x, (y + .1f) * tall, x + d * .55f, (y + .125f) * tall, 4f, 4f, fill(mark))
            x += d
        }
    }

    companion object {
        const val FRAMES = 24
        const val COLUMNS = 6
        private const val TAU = 2 * PI.toFloat()
        private const val WHITE = 0xFFFFFFFF
        private val settings = LruCache<String, Setting>(160)
    }
}
