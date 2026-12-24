package com.obboy.keyboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** What old Androids do otherwise, as far as it can be seen without one. The rest is tried on a virtual phone with Android 8. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OldPhonesTest {
    /** Before Android 9 a path was first painted at its own size, and that picture was stretched. Icons came out blurred. */
    @Test fun iconsAreNotStretched() {
        val page = Bitmap.createBitmap(90, 90, Bitmap.Config.ARGB_8888)
        val c = object : Canvas(page) {
            override fun scale(x: Float, y: Float) = throw AssertionError("stretched")
            override fun concat(m: Matrix?) = throw AssertionError("stretched")
        }
        val icons = Icons(3f)
        icons.draw(c, 45f, 45f, Color.RED, build = Icons.plus)
        icons.draw(c, 45f, 45f, Color.BLUE, scale = .5f, build = Icons.plus)
        // On a grid of 24 the plus goes from 5 to 19, and its lines are 1.8 thick.
        fun at(x: Float, y: Float) = page.getPixel(x.toInt(), y.toInt())
        assertTrue("not in its place", at(45f, 45f - 6 * 3f) == Color.RED && at(45f - 6 * 3f, 45f) == Color.RED)
        assertTrue("too long", at(45f, 45f - 9 * 3f) == 0 && at(45f + 9 * 3f, 45f) == 0)
        assertTrue("too thick", at(45f - 4f, 45f - 6 * 3f) == 0 && at(45f + 1f, 45f - 6 * 3f) == Color.RED)
        assertTrue("the small one is not in its place", at(45f, 45f - 6 * 1.5f) == Color.BLUE && at(45f, 45f - 9 * 1.5f) == Color.RED)
    }
}
