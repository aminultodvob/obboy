package com.obboy.keyboard

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.io.OutputStream
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Turns a piece into a picture that can be sent. Slow, so never on the main thread. */
class Painter(private val art: Art) {
    /** One picture of a GIF. */
    fun frame(p: Piece, t: Float, into: Bitmap) {
        val stage = Stage(Canvas(into), into.width.toFloat(), into.height.toFloat(), t, art, art::load)
        Looks.of(p).draw(stage, p.words)
    }

    /** Writes the whole loop as a GIF. Its pictures are drawn, and packed, side by side on as many cores as are free. */
    fun gif(p: Piece, out: OutputStream) {
        val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
        try {
            // Read before the threads ask for them all at once.
            frame(p, 0f, Bitmap.createBitmap(GIF_WIDE / 8, GIF_TALL / 8, Bitmap.Config.ARGB_8888))
            val all = pool.each(Stage.FRAMES) { i ->
                val picture = Bitmap.createBitmap(GIF_WIDE, GIF_TALL, Bitmap.Config.ARGB_8888)
                frame(p, i / Stage.FRAMES.toFloat(), picture)
                val dots = IntArray(GIF_WIDE * GIF_TALL)
                picture.getPixels(dots, 0, GIF_WIDE, 0, 0, GIF_WIDE, GIF_TALL)
                picture.recycle()
                ShortArray(dots.size) { Colours.short(dots[it]).toShort() }
            }
            val colours = Colours(all)
            val dots = pool.each(all.size) { colours.of(all[it]) }
            val parts = pool.each(all.size) { Gif.picture(dots[it], dots.getOrNull(it - 1), GIF_WIDE, GIF_TALL, HUNDREDTHS) }
            Gif.write(out, GIF_WIDE, GIF_TALL, colours, parts)
        } finally {
            pool.shutdown()
        }
    }

    private fun <T> ExecutorService.each(n: Int, work: (Int) -> T): List<T> = invokeAll(List(n) { Callable { work(it) } }).map { it.get() }

    /** A sticker with nothing behind it and a white edge, as if it had been cut out with scissors. */
    fun sticker(p: Piece, side: Int): Bitmap {
        val inner = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val k = side / Look.SIDE.toFloat()
        Canvas(inner).run {
            scale(.93f, .93f, side / 2f, side / 2f)
            scale(k, k)
            Looks.of(p).sticker(Stage(this, Look.SIDE.toFloat(), Look.SIDE.toFloat(), 0f, art, art::load), p.words)
        }
        return edged(inner)
    }

    companion object {
        /** Cuts [inner] out along its shape, with a white edge and a soft shadow. */
        private fun edged(inner: Bitmap): Bitmap {
            val side = inner.width
            val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val shape = inner.extractAlpha()
            val edge = .022f * side
            val at = IntArray(2)
            val soft = inner.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(edge * 1.1f, BlurMaskFilter.Blur.NORMAL) }, at)
            c.drawBitmap(soft, at[0].toFloat(), at[1] + edge * .7f, Paint().apply { color = 0x59000000 })
            val white = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = -1 }
            for (i in 0 until 40) {
                val a = i / 20f * PI.toFloat()
                c.drawBitmap(shape, cos(a) * edge, sin(a) * edge, white)
            }
            c.drawBitmap(inner, 0f, 0f, null)
            return out
        }

        /** A photo as a sticker, its corners round. What has been cut out already stays as it is. */
        fun cut(photo: Bitmap): Bitmap {
            val side = Look.SIDE
            val bare = photo.hasAlpha() && Color.alpha(photo.getPixel(0, 0)) == 0
            val by = side * (if (bare) 1f else .93f) / max(photo.width, photo.height)
            val w = photo.width * by
            val h = photo.height * by
            val inner = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            val c = Canvas(inner)
            val place = RectF((side - w) / 2, (side - h) / 2, (side + w) / 2, (side + h) / 2)
            if (!bare) c.clipPath(Path().apply { addRoundRect(place, .09f * side, .09f * side, Path.Direction.CW) })
            c.drawBitmap(photo, null, place, Paint(Paint.FILTER_BITMAP_FLAG))
            return if (bare) inner else edged(inner)
        }

        const val GIF_WIDE = 400
        const val GIF_TALL = 300
        /** How long each picture of a GIF stays, in hundredths of a second. */
        const val HUNDREDTHS = 9
    }
}
