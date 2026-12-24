package com.obboy.keyboard

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

/** Draws every sticker and GIF, to be looked at. */
@RunWith(RobolectricTestRunner::class)
class ArtTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val art = Art(context)

    private val painter = Painter(art)
    private fun gif(p: Piece, t: Float, wide: Int = 400) = Bitmap.createBitmap(wide, wide * 3 / 4, Bitmap.Config.ARGB_8888).also { painter.frame(p, t, it) }

    private fun save(name: String, b: Bitmap) = File(System.getProperty("shots")!!).apply { mkdirs() }
        .resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun sheet(name: String, all: List<Bitmap>, columns: Int, ground: Int) {
        val w = all[0].width + 8
        val h = all[0].height + 8
        val b = Bitmap.createBitmap(columns * w, (all.size + columns - 1) / columns * h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b).apply { drawColor(ground) }
        all.forEachIndexed { i, x -> c.drawBitmap(x, (i % columns) * w + 4f, (i / columns) * h + 4f, null) }
        save(name, b)
    }

    @Test fun everyLookIsUsedAndEveryPieceHasOne() {
        val used = Looks.shelves.flatMap { it.things }.map { it.look }.toSet()
        assertTrue("${used - Looks.all.keys}", Looks.all.keys.containsAll(used))
    }

    @Test fun gifs() = sheet("art-gifs", Looks.shelves.flatMap { it.things }.map { gif(it, 0f, 300) }, 6, 0xFF222222.toInt())
    @Test fun moving() = sheet("art-moving", listOf("laugh", "eid", "road", "party", "tea", "boishakh", "fire", "six").flatMap { l ->
        val p = Looks.shelves.flatMap { it.things }.firstOrNull { it.look == l } ?: Piece(l, "আজ পার্টি")
        List(8) { gif(p, it / 8f, 220) }
    }, 8, 0xFF222222.toInt())
    @Test fun stickers() = sheet("art-stickers", Looks.shelves.flatMap { it.things }.map { painter.sticker(it, 256) }, 8, 0xFFE5DDD5.toInt())
    @Test fun files() {
        val out = File(System.getProperty("shots")!!).apply { mkdirs() }
        for (l in listOf("laugh", "eid", "road", "party", "boishakh", "gold")) {
            val from = System.nanoTime()
            out.resolve("art-$l.gif").outputStream().buffered().use { painter.gif(Piece(l, "ঈদ মোবারক"), it) }
            println("GIF $l ${out.resolve("art-$l.gif").length()} bytes ${(System.nanoTime() - from) / 1_000_000} ms")
        }
        val from = System.nanoTime()
        val b = painter.sticker(Piece("tiger", "হালুম!"), Look.SIDE)
        println("STICKER ${(System.nanoTime() - from) / 1_000_000} ms")
        save("art-sticker-large", b)
    }

    @Test fun own() = sheet("art-own", Looks.all.keys.map { gif(Piece(it, "কাল বিকেলে দেখা হবে বন্ধু"), 0f, 300) }, 7, 0xFF222222.toInt())
}
