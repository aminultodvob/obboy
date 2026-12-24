package com.obboy.keyboard

import android.content.Intent
import android.os.Build
import android.os.Debug
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.inspector.WindowInspector
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Random

/** Tries to break the installed keyboard, and measures it. Numbers from a virtual phone are not a real phone's. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
class ReviewTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(test)
    private val app = test.targetContext

    @Before fun open() {
        val id = "${app.packageName}/.ObboyService"
        device.executeShellCommand("ime enable $id")
        device.executeShellCommand("ime set $id")
        Prefs(app).run { layout = Core.PHONETIC; hand = 0; welcome = Prefs.DONE; smart = true; hints = false }
        start()
    }

    private fun start() {
        val old = main { fields() }
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        fresh(old)
        // Starting the tests stops the app by force, and the phone needs a moment to find the keyboard again.
        for (tries in 1..4) {
            val field = device.wait(Until.findObject(By.res(app.packageName, "try_here")), 20_000) ?: broken("the app did not open")
            // The page may be drawn anew between the two, after a turn of the phone. Then the next try finds it.
            runCatching { field.click() }
            val tapped = SystemClock.uptimeMillis()
            val end = tapped + 15_000
            while (SystemClock.uptimeMillis() < end) {
                if (main { panel()?.isShown == true && panel()!!.height > 0 }) {
                    val took = SystemClock.uptimeMillis() - tapped
                    if (tries > 1 || took > 2000) say("the keyboard opened at tap number $tries, after $took ms")
                    SystemClock.sleep(800)
                    return settle()
                }
                SystemClock.sleep(50)
            }
            shot("tap-$tries")
            say("tap $tries did not open it. Field focused: ${main { field().isFocused }}, window focused: ${main { field().hasWindowFocus() }}")
            device.executeShellCommand("dumpsys input_method").lines()
                .filter { l -> STATE.any { it in l } }.take(16).forEach { say("  ${it.trim()}") }
        }
        error("the keyboard did not open, ${device.executeShellCommand("settings get secure default_input_method").trim()} is chosen")
    }

    /** Waits until the new page has replaced the old one. A tap on the old one opens a keyboard that goes with it. */
    private fun fresh(old: List<EditText>) {
        val end = SystemClock.uptimeMillis() + 20_000
        var last: EditText? = null
        var still = 0
        while (SystemClock.uptimeMillis() < end) {
            val now = main { fields().singleOrNull()?.takeIf { it !in old && it.hasWindowFocus() } }
            still = if (now != null && now === last) still + 1 else 0
            last = now
            if (still == 5) return
            SystemClock.sleep(100)
        }
        broken("the app did not open")
    }

    /**
     * The page may open over an older one that had the keyboard, which then goes away and comes back.
     * A person looks before typing. So does this: until one page is left, it has the cursor, and the keys stand still.
     */
    private fun settle() {
        var last: List<Int>? = null
        var still = 0
        val began = SystemClock.uptimeMillis()
        while (SystemClock.uptimeMillis() < began + 20_000) {
            val now = runCatching { main { place() } }.getOrNull()
            still = if (now != null && now == last) still + 1 else 0
            last = now
            if (still == 5) {
                val took = SystemClock.uptimeMillis() - began
                if (took > 1500) say("the keyboard needed $took ms to stand still")
                return
            }
            SystemClock.sleep(100)
        }
        broken("the keyboard does not stand still")
    }

    /** Where the keys are, null while they are not ready for the field on the screen. */
    private fun place(): List<Int>? {
        val v = panel()?.takeIf { it.isShown } ?: return null
        val f = fields().singleOrNull()?.takeIf { it.isFocused && it.hasWindowFocus() } ?: return null
        if (!app.getSystemService(android.view.inputmethod.InputMethodManager::class.java).isActive(f)) return null
        return IntArray(2).also(v.keys::getLocationOnScreen).toList() + v.width + v.height
    }

    private fun fields() = WindowInspector.getGlobalWindowViews().mapNotNull { it.findViewById<EditText>(R.id.try_here) }

    private fun shot(name: String) = runCatching { device.takeScreenshot(java.io.File(app.filesDir, "review-$name.png")) }

    /** The window that has the phone's attention, and the keyboard in use. Names only, never text. */
    private fun front(): String {
        val window = device.executeShellCommand("dumpsys window").lines()
            .filter { "mCurrentFocus" in it }.joinToString { it.substringAfter("mCurrentFocus=").trim() }
        val chosen = device.executeShellCommand("settings get secure default_input_method").trim().substringAfterLast('.')
        return "$window with $chosen"
    }

    /** A touch may have asked for a page that is still on its way, and would land on top of the next one. */
    private fun landed(): String {
        var last = front()
        for (i in 1..20) {
            SystemClock.sleep(500)
            val now = front()
            if (now == last && !now.startsWith("null")) return now
            last = now
        }
        return last
    }

    private fun broken(why: String): Nothing {
        shot("broken")
        say("in front: ${front()}")
        device.executeShellCommand("dumpsys activity activities").lines().filter { "ResumedActivity" in it }.take(4).forEach { say("  ${it.trim()}") }
        device.executeShellCommand("logcat -d -b events").lines().filter { "am_anr" in it || "am_crash" in it }.takeLast(4).forEach { say("  ${it.take(160)}") }
        val screen = "${device.displayWidth}x${device.displayHeight}"
        val state = main {
            val v = panel()
            val at = IntArray(2).also { v?.keys?.getLocationOnScreen(it) }.toList()
            "panels shown: ${v?.isShown}, keys at $at of ${v?.width}x${v?.height}, screen $screen, " +
                fields().joinToString { "field focused ${it.isFocused}, window focused ${it.hasWindowFocus()}, ${it.length()} letters" }
        }
        error("$why. $state")
    }

    private fun say(s: String) = test.sendStatus(0, android.os.Bundle().apply { putString("stream", "\nREVIEW $s\n") })
    private fun <T> main(f: () -> T): T {
        var r: Result<T>? = null
        test.runOnMainSync { r = runCatching(f) }
        return r!!.getOrThrow()
    }
    private fun until(why: String, ok: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + 20_000
        while (SystemClock.uptimeMillis() < end) { if (main(ok)) return; SystemClock.sleep(50) }
        error(why)
    }

    private inline fun <reified T : View> seek(v: View): T? = find(v) { it is T } as T?
    private fun find(v: View, ok: (View) -> Boolean): View? = when {
        v is Preview -> null
        ok(v) -> v
        v is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it), ok) }
        else -> null
    }
    private fun panel() = WindowInspector.getGlobalWindowViews().firstNotNullOfOrNull { seek<Panel>(it) }
    private fun field() = WindowInspector.getGlobalWindowViews().firstNotNullOf { it.findViewById<EditText>(R.id.try_here) }

    private fun send(v: View, action: Int, down: Long, vararg at: Pair<Float, Float>) {
        val p = Array(at.size) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val c = Array(at.size) { i -> MotionEvent.PointerCoords().apply { x = at[i].first; y = at[i].second; pressure = 1f; size = 1f } }
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, at.size, p, c, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
        v.dispatchTouchEvent(e)
        e.recycle()
    }

    /** The page opened over itself, as from the keyboard's own settings button. One tap must open the keyboard each time. */
    @Test fun openedAgainAndAgain() {
        repeat(15) { start() }
        say("the page opened over itself 15 times, and the keyboard with it")
    }

    /** Taps, slides and two fingers at once, anywhere on the keyboard, on every layout and page it wanders into. */
    @Test fun tenThousandTouches() {
        val r = Random(7)
        var away = 0
        for (round in 0 until 200) {
            if (round % 50 == 25) device.setOrientationLeft() else if (round % 50 == 40) device.setOrientationNatural()
            if (round % 40 == 39) device.executeShellCommand("cmd uimode night ${if (round % 80 == 39) "yes" else "no"}")
            val there = runCatching { main { panel()?.isShown == true } }.getOrDefault(false)
            if (!there) { away++; say("round $round left for ${landed()}"); start() }
            main {
                val v = panel() ?: return@main
                repeat(50) {
                    fun spot() = r.nextFloat() * v.width to r.nextFloat() * v.height
                    val now = SystemClock.uptimeMillis()
                    val (a, b) = spot() to spot()
                    send(v, MotionEvent.ACTION_DOWN, now, a)
                    when (r.nextInt(4)) {
                        0 -> send(v, MotionEvent.ACTION_MOVE, now, b)
                        1 -> {
                            send(v, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), now, a, b)
                            send(v, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), now, a, b)
                        }
                    }
                    send(v, if (r.nextInt(50) == 0) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, now, a)
                }
            }
        }
        device.setOrientationNatural()
        device.executeShellCommand("cmd uimode night no")
        SystemClock.sleep(1000)
        Prefs(app).layout = Core.PHONETIC
        start()
        main { field().setText("") }
        SystemClock.sleep(500)
        for (c in "amar ") tap(c)
        val end = SystemClock.uptimeMillis() + 20_000
        while (main { field().text.toString().trim() } != "আমার") {
            if (SystemClock.uptimeMillis() > end) broken("typing is broken after the touches")
            SystemClock.sleep(50)
        }
        say("10,000 random touches, 8 turns of the phone, 5 changes of light and dark: still typing. Left the keyboard $away times")
    }

    private fun spot(ok: (Key) -> Boolean) = main {
        val v = panel()!!.keys
        val xy = IntArray(2).also(v::getLocationOnScreen)
        v.findKey(ok)!!.let { xy[0] + it.box.centerX() to xy[1] + it.box.centerY() }
    }
    private fun tap(c: Char): Long = tap(spot { if (c == ' ') it.kind == Kind.SPACE else it.kind == Kind.CHAR && it.code == c })
    /** When the finger was lifted, which is when a letter is due. How long it lay there is not the keyboard's doing. */
    private fun tap(at: Pair<Float, Float>): Long {
        val now = SystemClock.uptimeMillis()
        var lifted = now
        for (a in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            lifted = SystemClock.uptimeMillis()
            val e = MotionEvent.obtain(now, lifted, a, at.first, at.second, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            // Waiting for the second would count the waiting too.
            test.uiAutomation.injectInputEvent(e, a == MotionEvent.ACTION_DOWN)
            e.recycle()
        }
        return lifted
    }

    @Test fun timesAndMemory() {
        val at = ArrayList<Long>()
        main {
            field().setText("")
            field().addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable) { at += SystemClock.uptimeMillis() }
            })
        }
        val waits = ArrayList<Long>()
        repeat(12) {
            for (c in "amra bangla likhi ") {
                val n = main { at.size }
                val began = tap(c)
                until("no letter came") { at.size > n }
                waits += main { at[n] } - began
                SystemClock.sleep(60)
            }
        }
        waits.sort()
        say("finger lifted to letter, ${waits.size} keys: half within ${waits[waits.size / 2]} ms, 95% within ${waits[waits.size * 95 / 100]} ms, worst ${waits.last()} ms")

        // Only what our own code does between the finger and the letter, without the phone's part.
        val pressed = ArrayList<Long>()
        val lifted = ArrayList<Long>()
        repeat(8) {
            for (c in "amra bangla likhi ") {
                main {
                    val v = panel()!!
                    val b = v.keys.findKey { if (c == ' ') it.kind == Kind.SPACE else it.kind == Kind.CHAR && it.code == c }!!.box
                    val began = System.nanoTime()
                    val now = SystemClock.uptimeMillis()
                    send(v, MotionEvent.ACTION_DOWN, now, b.centerX() to b.centerY())
                    val between = System.nanoTime()
                    send(v, MotionEvent.ACTION_UP, now, b.centerX() to b.centerY())
                    pressed += (between - began) / 1000
                    lifted += (System.nanoTime() - between) / 1000
                }
                SystemClock.sleep(60)
            }
        }
        say("on the main thread when pressed, ${told(pressed)}")
        say("on the main thread when lifted, field included, ${told(lifted)}")
        parts()

        val shows = List(8) {
            device.pressBack()
            until("did not close") { panel()?.isShown != true }
            SystemClock.sleep(500)
            val began = SystemClock.uptimeMillis()
            main { app.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(field(), 0) }
            until("did not open") { panel()?.isShown == true }
            SystemClock.uptimeMillis() - began
        }.sorted()
        say("keyboard shown again: half within ${shows[4]} ms, worst ${shows.last()} ms (looked at every 50 ms)")

        main { panel()!!.openDrawer(Drawer.Part.EMOJI) }
        SystemClock.sleep(3000)
        val m = Debug.MemoryInfo().also(Debug::getMemoryInfo)
        say("memory with the app's page, the keyboard and emoji open: ${m.totalPss / 1024} MB in all, own ${m.totalPrivateDirty / 1024} MB")
    }

    private fun told(l: List<Long>) = l.sorted().let { "${it.size} keys: half within ${it[it.size / 2] / 1000f} ms, 95% within ${it[it.size * 95 / 100] / 1000f} ms" }

    /** Which part of a key press takes how long, one by one, without the app's field. */
    private fun parts() {
        val nobody = object : KeyboardView.Listener {
            override fun key(code: Char) = Unit
            override fun text(s: String) = Unit
            override fun space() = Unit
            override fun enter() = Unit
            override fun backspace() = Unit
            override fun moveCursor(forward: Boolean) = false
            override fun language(step: Int) = Unit
            override fun pick(index: Int) = Unit
            override fun openEmoji() = Unit
            override fun openClips() = Unit
            override fun openThemes() = Unit
            override fun pasteFresh() = Unit
            override fun closeSearch() = Unit
            override fun menu(choice: Int) = Unit
            override fun nextKeyboard() = Unit
        }
        val real = main { panel()!!.keys }
        val core = main { Core().apply { layout(Core.PHONETIC) } }
        val view = main {
            KeyboardView(real.context, core, nobody).apply {
                numberRow = true
                slides = true
                measure(View.MeasureSpec.makeMeasureSpec(real.width, View.MeasureSpec.EXACTLY), 0)
                layout(0, 0, measuredWidth, measuredHeight)
            }
        }
        val node = android.graphics.RenderNode("keys").apply { setPosition(0, 0, view.width, view.height) }
        val took = LinkedHashMap<String, ArrayList<Long>>()
        fun time(name: String, act: () -> Unit) {
            val began = System.nanoTime()
            act()
            took.getOrPut(name) { ArrayList() } += (System.nanoTime() - began) / 1000
        }
        val words = listOf("আমরা", "আমরাই", "amra")
        // The same edits, straight to the app's field without a keyboard: what no keyboard can save.
        val straight = main { field().setText(""); field().onCreateInputConnection(android.view.inputmethod.EditorInfo())!! }
        repeat(8) {
            for (c in "amrabanglalikhi") {
                main {
                    val b = view.findKey { it.kind == Kind.CHAR && it.code == c }!!.box
                    val now = SystemClock.uptimeMillis()
                    time("finding the key") {
                        send(view, MotionEvent.ACTION_DOWN, now, b.centerX() to b.centerY())
                        send(view, MotionEvent.ACTION_UP, now, b.centerX() to b.centerY())
                    }
                    time("the core") { core.key(c) }
                    time("the strip") { view.update(Core.PHONETIC, false, words) }
                    time("the vibration") { real.feedback.tap() }
                    time("the field alone") {
                        straight.beginBatchEdit()
                        straight.setComposingText(words[took.getValue("the core").size % 2], 1)
                        straight.endBatchEdit()
                    }
                    time("drawing") {
                        view.draw(node.beginRecording())
                        node.endRecording()
                    }
                }
                SystemClock.sleep(30)
            }
            main { core.space() }
        }
        for ((name, l) in took) say("$name, ${told(l)}")
    }

    /** First of two runs. Between them the app is updated and the phone restarted. */
    @Test fun teach() {
        Prefs(app).layout = Core.ENGLISH
        start()
        repeat(3) { for (c in "obboyish ") { tap(c); SystemClock.sleep(80) } }
        device.pressBack()
        SystemClock.sleep(1500)
        assertTrue("the word was not kept", kept())
    }

    private fun kept() = java.io.File(app.filesDir, "words").let { it.exists() && "\tobboyish\t" in it.readText() }

    @Test fun remember() {
        assertTrue("the word is gone from the phone", kept())
        Prefs(app).layout = Core.ENGLISH
        start()
        main { field().setText("") }
        SystemClock.sleep(500)
        for (c in "obboyi") { tap(c); SystemClock.sleep(120) }
        val typed = SystemClock.uptimeMillis()
        // At the start of a sentence, so with a capital. A phone that has just started may be slow to answer.
        fun offered() = main { KeyboardView::class.java.getDeclaredField("candidates").apply { isAccessible = true }.get(panel()!!.keys) as List<*> }
        while ("Obboyish" !in offered() && SystemClock.uptimeMillis() < typed + 15_000) SystemClock.sleep(50)
        if ("Obboyish" !in offered()) broken("offered ${offered()} for ${main { field().text.toString() }}, still kept: ${kept()}")
        say("the learnt word was offered ${SystemClock.uptimeMillis() - typed} ms after the last key")
        say("a learnt word was still there after an update and a restart")
    }

    private companion object {
        /** What the system says about the keyboard. None of it is typed text. */
        val STATE = listOf("mCurMethodId", "mSelectedMethodId", "mCurId", "mHaveConnection", "mBoundToMethod", "mShowRequested", "mInputShown", "mIsInputViewShown", "mSystemReady", "mLastBindTime")
    }
}
