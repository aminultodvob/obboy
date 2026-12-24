package com.obboy.keyboard

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The 255 colours that serve a set of [pictures] best. Each dot is given as [short] makes it. */
class Colours(pictures: List<ShortArray>) {
    private val counts = IntArray(1 shl 16).also { all -> for (p in pictures) for (d in p) all[d.toInt() and 0xFFFF]++ }
    private val used = counts.indices.filter { counts[it] > 0 }.toIntArray()

    /** Red, green and blue of each, one after another. */
    val table = ByteArray(256 * 3)
    private val nearest = ByteArray(1 shl 16)

    /** A picture by the places of its colours in the [table]. */
    fun of(picture: ShortArray) = ByteArray(picture.size) { nearest[picture[it].toInt() and 0xFFFF] }

    private class Box(val from: Int, val until: Int, val weight: Long, val spread: Int, val channel: Int)

    private fun box(from: Int, until: Int): Box {
        var weight = 0L
        val low = intArrayOf(255, 255, 255)
        val high = IntArray(3)
        for (i in from until until) {
            weight += counts[used[i]]
            for (k in 0..2) part(used[i], k).let { low[k] = min(low[k], it); high[k] = max(high[k], it) }
        }
        val spread = IntArray(3) { high[it] - low[it] }
        val channel = if (spread[1] >= spread[0] && spread[1] >= spread[2]) 1 else if (spread[0] >= spread[2]) 0 else 2
        return Box(from, until, weight, spread[channel], channel)
    }

    /** Cuts the busiest box of colours in two at its middle, again and again, and takes the average of each. */
    init {
        val boxes = arrayListOf(box(0, used.size))
        while (boxes.size < SIZE) {
            // Large areas matter, and so do colours that are far apart.
            val i = boxes.indices.filter { boxes[it].spread > 0 }.maxByOrNull { sqrt(boxes[it].weight.toDouble()) * boxes[it].spread } ?: break
            val b = boxes[i]
            val sorted = used.copyOfRange(b.from, b.until).sortedBy { part(it, b.channel) }
            sorted.forEachIndexed { k, v -> used[b.from + k] = v }
            var half = b.weight / 2
            var cut = b.from
            while (cut < b.until - 2 && half >= counts[used[cut]]) half -= counts[used[cut++]]
            boxes[i] = box(b.from, cut + 1)
            boxes += box(cut + 1, b.until)
        }
        val means = IntArray(boxes.size * 3)
        boxes.forEachIndexed { i, b ->
            for (k in 0..2) {
                var sum = 0L
                for (j in b.from until b.until) sum += part(used[j], k).toLong() * counts[used[j]]
                means[i * 3 + k] = (sum / max(1, b.weight)).toInt()
                table[i * 3 + k] = means[i * 3 + k].toByte()
            }
        }
        for (c in used) {
            var best = 0
            var least = Int.MAX_VALUE
            for (i in boxes.indices) {
                val r = part(c, 0) - means[i * 3]
                val g = part(c, 1) - means[i * 3 + 1]
                val b = part(c, 2) - means[i * 3 + 2]
                val far = 3 * r * r + 5 * g * g + 2 * b * b
                if (far < least) {
                    least = far
                    best = i
                }
            }
            nearest[c] = best.toByte()
        }
    }

    companion object {
        const val SIZE = 255

        /** 5 bits of red, 6 of green, 5 of blue. */
        fun short(dot: Int) = (dot shr 8 and 0xF800) or (dot shr 5 and 0x7E0) or (dot shr 3 and 0x1F)

        private fun part(short: Int, channel: Int) = when (channel) {
            0 -> (short shr 11).let { it shl 3 or (it shr 2) }
            1 -> (short shr 5 and 63).let { it shl 2 or (it shr 4) }
            else -> (short and 31).let { it shl 3 or (it shr 2) }
        }
    }
}

/** Writes GIFs that go round for ever. After the first picture only what has changed is written. */
object Gif {
    /** One colour of the table is there to be seen through. */
    private const val CLEAR = 255

    /** [parts] are what [picture] made of each picture. */
    fun write(out: OutputStream, wide: Int, tall: Int, colours: Colours, parts: List<ByteArray>) {
        out.write("GIF89a".toByteArray())
        out.short(wide)
        out.short(tall)
        out.write(byteArrayOf(0xF7.toByte(), 0, 0)) // One table of 256 colours for all.
        out.write(colours.table)
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11))
        out.write("NETSCAPE2.0".toByteArray())
        out.write(byteArrayOf(3, 1, 0, 0, 0))
        parts.forEach(out::write)
        out.write(0x3B)
        out.flush()
    }

    fun picture(now: ByteArray, old: ByteArray?, wide: Int, tall: Int, hundredths: Int): ByteArray {
        var left = 0
        var top = 0
        var right = wide - 1
        var bottom = tall - 1
        if (old != null) {
            fun same(x: Int, y: Int) = now[y * wide + x] == old[y * wide + x]
            while (top < bottom && (0 until wide).all { same(it, top) }) top++
            while (bottom > top && (0 until wide).all { same(it, bottom) }) bottom--
            while (left < right && (top..bottom).all { same(left, it) }) left++
            while (right > left && (top..bottom).all { same(right, it) }) right--
        }
        val out = ByteArrayOutputStream(1 shl 15)
        // Stays in place for the next one, and has a colour one can see through.
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 5))
        out.short(hundredths)
        out.write(byteArrayOf(CLEAR.toByte(), 0, 0x2C))
        out.short(left)
        out.short(top)
        out.short(right - left + 1)
        out.short(bottom - top + 1)
        out.write(byteArrayOf(0, 8))
        val pack = Pack(out)
        for (y in top..bottom) for (i in y * wide + left..y * wide + right) pack.add(if (old != null && now[i] == old[i]) CLEAR else now[i].toInt() and 0xFF)
        pack.end()
        return out.toByteArray()
    }

    private fun OutputStream.short(v: Int) {
        write(v and 0xFF)
        write(v shr 8 and 0xFF)
    }

    /** The way GIFs are packed, called LZW: runs of dots seen before are written as one number. */
    private class Pack(private val out: OutputStream) {
        private val keys = IntArray(TABLE)
        private val codes = IntArray(TABLE)
        private val block = ByteArray(255)
        private var filled = 0
        private var bits = 0
        private var held = 0
        private var width = 9
        private var next = FIRST
        private var run = -1

        init {
            put(RESET)
            keys.fill(-1)
        }

        fun add(dot: Int) {
            if (run < 0) {
                run = dot
                return
            }
            val key = run shl 8 or dot
            var at = key * 0x9E3779B1.toInt() ushr 19
            while (keys[at] != -1 && keys[at] != key) at = (at + 1) and (TABLE - 1)
            if (keys[at] == key) {
                run = codes[at]
                return
            }
            put(run)
            run = dot
            if (next < LAST) {
                keys[at] = key
                codes[at] = next++
                if (next - 1 == 1 shl width && width < 12) width++
            } else {
                put(RESET)
                keys.fill(-1)
                width = 9
                next = FIRST
            }
        }

        fun end() {
            put(run)
            put(STOP)
            if (bits > 0) byte(held and 0xFF)
            flush()
            out.write(0)
        }

        private fun put(code: Int) {
            held = held or (code shl bits)
            bits += width
            while (bits >= 8) {
                byte(held and 0xFF)
                held = held ushr 8
                bits -= 8
            }
        }

        private fun byte(b: Int) {
            block[filled++] = b.toByte()
            if (filled == block.size) flush()
        }

        private fun flush() {
            if (filled == 0) return
            out.write(filled)
            out.write(block, 0, filled)
            filled = 0
        }
    }

    private const val RESET = 256
    private const val STOP = 257
    private const val FIRST = 258
    private const val LAST = 4096
    private const val TABLE = 1 shl 13
}
