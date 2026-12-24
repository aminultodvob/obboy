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
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

/** The height by dragging, upright and on the side, and larger letters. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class SizeTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val prefs get() = Prefs(app)

    /** The panel as the service has it, at the bottom of the screen, where a taller one grows upwards. */
    private inner class Rig : Panel.Host by NoHost {
        val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(activity)
        val panel: Panel

        init {
            panel = Panel(activity, ClipStore(app), this) { p ->
                KeyboardView(activity, Core(), Rig0, p).apply {
                    numberRow = true
                    slides = true
                    tallness = prefs.heightNow / 100f
                    large = prefs.large
                    startField(Core.PHONETIC, Core.TEXT, KeyboardView.Action.SEND, false)
                }
            }
            root.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM))
            activity.setContentView(root)
            settle()
        }

        override fun resize(percent: Int, settled: Boolean) {
            panel.keys.tallness = percent / 100f
            if (settled) prefs.heightNow = percent
        }

        override fun closeSheet() = panel.show(Panel.Layer.KEYS)

        fun settle() = shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS)

        /** From the middle of the keyboard, by places on the screen, as the panel moves meanwhile. */
        fun drag(up: Float) {
            var y = root.height - panel.height / 2f
            fun send(action: Int) {
                val t = SystemClock.uptimeMillis()
                MotionEvent.obtain(t, t, action, root.width / 2f, y, 0).let { root.dispatchTouchEvent(it); it.recycle() }
                settle()
            }
            send(MotionEvent.ACTION_DOWN)
            repeat(20) { y -= up / 20; send(MotionEvent.ACTION_MOVE) }
            send(MotionEvent.ACTION_UP)
        }

        fun press(name: Int) = find(panel.size, activity.getString(name))!!.performClick().also { settle() }

        private fun find(v: View, s: String): View? = when {
            v.contentDescription == s || v is TextView && v.text.toString() == s -> v
            v is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it), s) }
            else -> null
        }
    }

    private fun save(name: String, v: View) {
        val dir = File(System.getProperty("shots")!!).apply { mkdirs() }
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theKeyboardFollowsTheFinger() {
        val r = Rig()
        val before = r.panel.height
        r.panel.show(Panel.Layer.SIZE)
        r.settle()
        assertEquals("the keys stay in sight", View.VISIBLE, r.panel.keys.visibility)
        r.drag(up = 160f)
        val grown = r.panel.height - before
        // The first pixels only tell a drag from a tap.
        val slop = android.view.ViewConfiguration.get(r.activity).scaledTouchSlop
        assertEquals("slop $slop", 160f - slop, grown.toFloat(), 8f)
        assertEquals(100 + 100 * grown / r.panel.keys.usual, prefs.height.toFloat(), 1f)
        r.drag(up = -300f)
        assertTrue("lower than usual: ${prefs.height}", prefs.height in 80..95)
        r.drag(up = -900f)
        assertEquals(80, prefs.height)
        r.drag(up = 900f)
        assertEquals("no more than there is room for", r.panel.keys.tallest, prefs.height)
        r.press(R.string.size_usual)
        assertEquals(100, prefs.height)
        assertEquals(before, r.panel.height)
    }

    @Test fun andWithoutADrag() {
        val r = Rig()
        r.panel.show(Panel.Layer.SIZE)
        r.press(R.string.size_more)
        assertEquals(105, prefs.height)
        repeat(9) { r.press(R.string.size_less) }
        assertEquals(80, prefs.height)
        r.press(R.string.done)
        assertEquals(View.VISIBLE, r.panel.keys.visibility)
        assertEquals(View.INVISIBLE, r.panel.size.visibility)
    }

    @Test fun onItsSideThePhoneHasItsOwnHeight() {
        prefs.height = 115
        assertEquals("as upright until it is changed", 115, prefs.heightSide)
        RuntimeEnvironment.setQualifiers("+land")
        val r = Rig()
        r.panel.show(Panel.Layer.SIZE)
        r.press(R.string.size_usual)
        repeat(2) { r.press(R.string.size_less) }
        assertEquals(90, prefs.heightNow)
        save("size-land", r.panel)
        RuntimeEnvironment.setQualifiers("+port")
        assertEquals("upright it is as it was", 115, prefs.heightNow)
    }

    @Test fun shots() {
        for (theme in listOf("muslin", "kohl")) {
            if (theme == "kohl") RuntimeEnvironment.setQualifiers("+night")
            val r = Rig()
            save("tools-$theme", r.panel)
            r.panel.show(Panel.Layer.SIZE)
            r.settle()
            save("size-$theme", r.panel)
        }
        RuntimeEnvironment.setQualifiers("+bn-notnight")
        Rig().run { panel.show(Panel.Layer.SIZE); settle(); save("size-bn", panel) }
        prefs.large = true
        for ((name, layout) in listOf("avro" to Core.PHONETIC, "probhat" to Core.PROBHAT, "english" to Core.ENGLISH)) {
            val r = Rig()
            r.panel.keys.update(layout, false, listOf("আমরা", "আমরাই", "amra"))
            r.settle()
            save("large-$name", r.panel)
        }
    }
}
