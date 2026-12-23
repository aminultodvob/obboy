package com.obboy.keyboard

import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

/** Sums with colours. */
object Shade {
    fun alpha(color: Int, a: Int) = color and 0xFFFFFF or (a.coerceIn(0, 255) shl 24)

    fun mix(a: Int, b: Int, t: Float): Int {
        fun part(shift: Int) = ((a ushr shift and 255) * (1 - t) + (b ushr shift and 255) * t + .5f).toInt() shl shift
        return part(24) or part(16) or part(8) or part(0)
    }

    /** What is seen where [color] lies over a solid [ground]. */
    fun over(color: Int, ground: Int) = mix(ground, color or (255 shl 24), (color ushr 24) / 255f) or (255 shl 24)

    /** One see-through colour that looks like [top] laid over [below]. */
    fun stack(top: Int, below: Int): Int {
        val a = (top ushr 24) / 255f
        val b = (below ushr 24) / 255f
        val all = a + b * (1 - a)
        return if (all == 0f) 0 else alpha(mix(below, top, a / all), (all * 255 + .5f).toInt())
    }

    fun contrast(a: Int, b: Int): Float {
        val x = Color.luminance(a or (255 shl 24))
        val y = Color.luminance(b or (255 shl 24))
        return (max(x, y) + .05f) / (min(x, y) + .05f)
    }

    fun worst(ink: Int, grounds: List<Int>) = grounds.minOf { contrast(ink, it) }

    /** [color], or the nearest to it on which some ink can be read well. Halfway between light and dark, none can. */
    fun firm(color: Int, least: Float = 6.2f): Int {
        val solid = color or (255 shl 24)
        val white = contrast(Color.WHITE, solid)
        val black = contrast(Color.BLACK, solid)
        if (max(white, black) >= least) return color
        val away = if (white * 1.15f >= black) Color.BLACK else Color.WHITE
        for (i in 1..20) mix(solid, away, i / 40f).let {
            if (contrast(if (away == Color.BLACK) Color.WHITE else Color.BLACK, it) >= least) return alpha(it, color ushr 24)
        }
        return color
    }

    /** [ink], made lighter or darker only as far as it must be to be read on every one of [grounds]. */
    fun readable(ink: Int, grounds: List<Int>, least: Float): Int {
        if (worst(ink, grounds) >= least) return ink
        val end = if (worst(Color.WHITE, grounds) >= worst(Color.BLACK, grounds)) Color.WHITE else Color.BLACK
        for (i in 1..20) mix(ink, end, i / 20f).let { if (worst(it, grounds) >= least) return it }
        return end
    }
}
