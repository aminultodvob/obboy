package com.obboy.keyboard

import android.app.Activity
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Older phones wait for the vibration to be passed on. No letter may wait with them. */
@RunWith(RobolectricTestRunner::class)
class FeelTest {
    private class Slow(val open: CountDownLatch) : View(RuntimeEnvironment.getApplication()) {
        val by = LinkedBlockingQueue<Thread>()
        override fun performHapticFeedback(what: Int): Boolean {
            by += Thread.currentThread()
            if (Thread.currentThread() !== context.mainLooper.thread) open.await(5, TimeUnit.SECONDS)
            return true
        }
    }

    @Test @Config(sdk = [26]) fun noLetterWaitsOnAndroid8() = noLetterWaits()
    @Test @Config(sdk = [30]) fun noLetterWaitsOnAndroid11() = noLetterWaits()

    private fun noLetterWaits() {
        val open = CountDownLatch(1)
        val v = Slow(open)
        val f = Feedback(v)
        // Far more than fit while the first one hangs. The late ones are dropped, not felt long after.
        repeat(20) { f.key(Kind.CHAR) }
        open.countDown()
        val seen = generateSequence { v.by.poll(500, TimeUnit.MILLISECONDS) }.toList()
        assertTrue("on the main thread", seen.none { it === v.context.mainLooper.thread })
        assertTrue("${seen.size} came", seen.size in 1..3)
        // And it goes on afterwards.
        f.tap()
        assertTrue(v.by.poll(5, TimeUnit.SECONDS) != null)
    }

    @Test fun newerPhonesDoNotWaitAnyway() {
        val v = Slow(CountDownLatch(0))
        Feedback(v).key(Kind.CHAR)
        assertEquals(listOf(v.context.mainLooper.thread), v.by.toList())
    }

    @Test @Config(sdk = [30]) fun offIsOff() {
        val v = Slow(CountDownLatch(0))
        Feedback(v).run { buzz = 0; key(Kind.CHAR); hold() }
        assertEquals(null, v.by.poll(500, TimeUnit.MILLISECONDS))
    }

    /** Emoji, copied texts, themes and height once buzzed whatever the setting said. */
    @Test fun theSettingHoldsInEveryPanel() {
        val context = Robolectric.buildActivity(Activity::class.java).setup().get()
        val p = Panel(context, ClipStore(context), NoHost) { KeyboardView(context, Core(), Rig0, it) }
        repeat(2) {
            for (f in listOf(p.emoji.feedback, p.clips.feedback, p.themes.feedback, p.size.feedback)) assertSame(p.keys.feedback, f)
            // And still after another theme is put on.
            p.dress(Themes.CALM.last())
        }
        val root = File("src/main/java/com/obboy/keyboard")
        val direct = root.listFiles()!!.filter { it.name != "Feel.kt" && "performHapticFeedback" in it.readText() }
        assertEquals("past the setting", emptyList<File>(), direct)
    }
}
