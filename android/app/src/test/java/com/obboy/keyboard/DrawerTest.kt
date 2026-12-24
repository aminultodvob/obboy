package com.obboy.keyboard

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** What can be said without letters. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "bn-w360dp-h640dp-xhdpi")
class DrawerTest {
    private val activity: Activity by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }
    private val said = ArrayList<String>()
    private var erased = 0
    private val host = object : Panel.Host by NoHost {
        override fun emoji(s: String) { said += s }
        override fun face(s: String) { said += s }
        override fun backspace() { erased++ }
    }

    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    private fun panel() = Panel(activity, ClipStore(activity), host) { KeyboardView(activity, Core(), Rig0, it) }.also {
        activity.setContentView(FrameLayout(activity).apply { addView(it) })
        for (i in 0..500) if (EmojiStore.groups.isEmpty()) { Thread.sleep(20); idle(1) }
        idle(1)
    }

    private fun tap(v: View, at: Pair<Float, Float>) {
        for (a in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val t = SystemClock.uptimeMillis()
            MotionEvent.obtain(t, t, a, at.first, at.second, 0).let { v.dispatchTouchEvent(it); it.recycle() }
        }
        idle(1)
    }

    /** Draws until everything has come to rest, as a phone would. */
    private fun look(v: View): Bitmap {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        repeat(30) {
            idle(30)
            v.computeScroll()
            v.draw(Canvas(b))
        }
        return b
    }

    private fun save(name: String, v: View) = keep(name, look(v))

    private fun View.named(name: Int): View? {
        if (contentDescription == context.getString(name)) return this
        if (this is ViewGroup) for (i in 0 until childCount) getChildAt(i).named(name)?.let { return it }
        return null
    }

    @Test fun theBarBelowChangesTheShelf() {
        val p = panel()
        p.openDrawer(Drawer.Part.EMOJI)
        idle(400)
        tap(p.emoji, p.emoji.find("😀")!!)
        p.drawer.named(R.string.faces)!!.performClick()
        idle(400)
        assertEquals(Drawer.Part.FACES, p.drawer.part)
        assertEquals(View.INVISIBLE, p.emoji.visibility)
        tap(p.drawer.faces, p.drawer.faces.place { it == ":-)" }!!)
        assertEquals(listOf("😀", ":-)"), said)
        // A tab leads to its part, and the tabs move along so that the next ones can be reached.
        assertNull(p.drawer.faces.place { it == "ಠ_ಠ" })
        for (name in activity.resources.getStringArray(R.array.face_groups).drop(1)) {
            look(p)
            val at = p.drawer.faces.tab(name)!!
            assertTrue("$name at ${at.first}", at.first in 0f..p.width.toFloat())
            tap(p.drawer.faces, at)
            if (name == "রাগ") assertNotNull(p.drawer.faces.place { it == "ಠ_ಠ" })
        }
    }

    /** A phone set to Arabic turns its own pages around. The keyboard's lines are drawn from left to right and stay so. */
    @Test @Config(qualifiers = "ar-ldrtl-w640dp-h360dp-land-xhdpi") fun aPhoneThatReadsFromRightToLeft() {
        val p = panel()
        assertEquals("the phone", View.LAYOUT_DIRECTION_RTL, activity.window.decorView.layoutDirection)
        p.openDrawer(Drawer.Part.FACES)
        idle(400)
        save("drawer-arabic", p)
        fun View.left() = IntArray(2).also(::getLocationInWindow)[0]
        assertTrue("the four pages stand before the bar", p.drawer.named(R.string.faces)!!.left() < p.width / 2)
        assertTrue("the eraser stands after it", p.drawer.named(R.string.erase)!!.left() > p.width / 2)
        p.show(Panel.Layer.EDIT)
        idle(400)
        assertTrue("left is left", p.edit.named(R.string.edit_left)!!.left() < p.edit.named(R.string.edit_right)!!.left())
    }

    @Test fun eachFaceHasRoomAndNoneIsLost() {
        val p = panel()
        p.openDrawer(Drawer.Part.FACES)
        idle(400)
        assertTrue("${EmojiStore.faces.map { it.size }}", EmojiStore.faces.size == 15 && EmojiStore.faces.all { it.size >= 5 })
        assertEquals("a name for each group and one for the recent", 16, activity.resources.getStringArray(R.array.face_groups).size)
    }

    @Test fun lastUsedComesFirst() {
        EmojiStore.rememberFace(activity, "( ´ ▽ ` )っ旦")
        EmojiStore.rememberFace(activity, "¯\\_(ツ)_/¯")
        EmojiStore.rememberFace(activity, "( ´ ▽ ` )っ旦")
        assertEquals(listOf("( ´ ▽ ` )っ旦", "¯\\_(ツ)_/¯"), EmojiStore.recentFaces(activity))
        EmojiStore.forget(activity)
        assertEquals(emptyList<String>(), EmojiStore.recentFaces(activity))
    }

    @Test fun holdingTheEraserGoesOn() {
        val p = panel()
        p.openDrawer(Drawer.Part.EMOJI)
        idle(400)
        val key = p.drawer.named(R.string.erase)!!
        val t = SystemClock.uptimeMillis()
        MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, 10f, 10f, 0).let(key::dispatchTouchEvent)
        assertEquals("at once", 1, erased)
        idle(1000)
        assertTrue("$erased", erased > 5)
        MotionEvent.obtain(t, t + 1000, MotionEvent.ACTION_UP, 10f, 10f, 0).let(key::dispatchTouchEvent)
        val n = erased
        idle(1000)
        assertEquals(n, erased)
    }

    private fun pictures(size: String) {
        for (night in listOf("notnight", "night")) {
            RuntimeEnvironment.setQualifiers("+$night")
            EmojiStore.remember(activity, "❤️")
            EmojiStore.remember(activity, "😂")
            for (f in listOf("(づ ◕‿◕ )づ", "¯\\_(ツ)_/¯", ":-)", "( ˘▽˘)っ♨", ";-)")) EmojiStore.rememberFace(activity, f)
            val p = panel()
            for (part in Drawer.Part.entries) {
                p.openDrawer(part)
                save("drawer-$size-$night-${part.name.lowercase()}", p)
            }
        }
    }

    @Test fun picturesSmall() = pictures("small")
    @Test @Config(qualifiers = "bn-w412dp-h915dp-xxhdpi") fun picturesLarge() = pictures("large")
    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi") fun picturesSideways() = pictures("side")
    @Test @Config(qualifiers = "bn-w320dp-h533dp-xhdpi") fun picturesTiny() = pictures("tiny")
}
