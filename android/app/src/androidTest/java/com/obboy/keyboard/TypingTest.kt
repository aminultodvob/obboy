package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Point
import android.os.Build
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.InputDevice
import android.view.MotionEvent
import android.view.inspector.WindowInspector
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The installed keyboard, opened by the system, typed on by touching the screen. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
class TypingTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(test)
    private val app = test.targetContext

    @Before fun open() {
        val id = "${app.packageName}/.ObboyService"
        device.executeShellCommand("ime enable $id")
        device.executeShellCommand("ime set $id")
        Prefs(app).run { layout = Core.PHONETIC; dayTheme = "muslin"; nightTheme = "kohl"; autoTheme = true; hand = 0; welcome = Prefs.DONE; smart = true; hints = false }
        app.startActivity(
            Intent(app, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        val field = device.wait(Until.findObject(By.res(app.packageName, "try_here")), WAIT)
        assertNotNull("the app did not open", field)
        field.click()
        until("the keyboard did not open") { view()?.isShown == true && view()!!.height > 0 }
        SystemClock.sleep(800)
        listen()
    }

    @After fun upright() {
        device.setOrientationNatural()
        device.executeShellCommand("cmd uimode night no")
    }

    private fun view(): KeyboardView? =
        WindowInspector.getGlobalWindowViews().firstNotNullOfOrNull { it.findViewByClass() }

    private fun android.view.View.findViewByClass(): KeyboardView? = when (this) {
        is KeyboardView -> this
        // The app's own small picture of the keyboard is one too.
        is Preview -> null
        is android.view.ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).findViewByClass() }
        else -> null
    }

    private fun at(match: (Key) -> Boolean): Point {
        var p: Point? = null
        test.runOnMainSync {
            val v = view()!!
            val xy = IntArray(2).also(v::getLocationOnScreen)
            v.findKey(match)?.let { p = Point(xy[0] + it.box.centerX().toInt(), xy[1] + it.box.centerY().toInt()) }
        }
        return p ?: error("no such key")
    }

    private fun at(k: Kind) = at { it.kind == k }
    private fun at(c: Char) = at { it.kind == Kind.CHAR && it.code == c }

    /** What was sent, and what the keys felt, for when a letter goes missing. */
    private val touches = ArrayList<String>()
    private val felt = java.util.Collections.synchronizedList(ArrayList<String>())

    @SuppressLint("ClickableViewAccessibility")
    private fun listen() = test.runOnMainSync {
        view()?.setOnTouchListener { v, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) felt += "${e.x.toInt()},${e.y.toInt()} at ${SystemClock.uptimeMillis() % 100000} of ${v.hashCode()}"
            false
        }
    }

    private fun story(): String {
        var now = ""
        test.runOnMainSync {
            now = WindowInspector.getGlobalWindowViews().joinToString("\n") { w ->
                val xy = IntArray(2).also(w::getLocationOnScreen)
                "window ${w.width}x${w.height} at ${xy[0]},${xy[1]} shown ${w.isShown} focus ${w.hasWindowFocus()} box ${w.findViewById<EditText>(R.id.try_here)?.run { "[$text] $isFocused" }}"
            } + "\nkeys ${view()?.run { "${hashCode()} shown $isShown ${width}x$height" }}"
        }
        val system = device.executeShellCommand("dumpsys window").lines().filter { "mCurrentFocus" in it || "imeLayeringTarget" in it || "Application Not Responding" in it }.take(6)
        return "sent ${touches.takeLast(12)}\nfelt ${felt.takeLast(12)}\n$now\n$system\n"
    }

    @get:org.junit.Rule val clock = object : org.junit.rules.TestWatcher() {
        private var began = 0L
        override fun starting(d: org.junit.runner.Description) { began = SystemClock.uptimeMillis() }
        override fun finished(d: org.junit.runner.Description) = test.sendStatus(0, android.os.Bundle().apply {
            putString("stream", "\nTook ${(SystemClock.uptimeMillis() - began) / 1000} s: ${d.methodName}\n")
        })
    }

    private fun touch(action: Int, down: Long, p: Point) {
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, p.x.toFloat(), p.y.toFloat(), 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        val sent = SystemClock.uptimeMillis()
        val taken = test.uiAutomation.injectInputEvent(e, true)
        if (action == MotionEvent.ACTION_DOWN) touches += "${p.x},${p.y} at ${sent % 100000} taken $taken in ${SystemClock.uptimeMillis() - sent} ms"
        e.recycle()
    }

    private fun tap(p: Point) {
        val now = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, now, p)
        touch(MotionEvent.ACTION_UP, now, p)
    }

    private fun slide(from: Point, dp: Int) {
        val now = SystemClock.uptimeMillis()
        val to = Point(from.x + (dp * app.resources.displayMetrics.density).toInt(), from.y)
        touch(MotionEvent.ACTION_DOWN, now, from)
        touch(MotionEvent.ACTION_MOVE, now, to)
        touch(MotionEvent.ACTION_UP, now, to)
    }

    private fun type(s: String) {
        for (c in s) when {
            c == ' ' -> tap(at(Kind.SPACE))
            c.isUpperCase() -> { tap(at(Kind.SHIFT)); tap(at(c.lowercaseChar())) }
            else -> tap(at(c))
        }
    }

    private fun text(): String {
        var s = ""
        test.runOnMainSync {
            s = WindowInspector.getGlobalWindowViews().firstNotNullOf { it.findViewById<EditText>(R.id.try_here) }.text.toString()
        }
        return s
    }

    private fun until(why: String, ok: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + WAIT
        while (SystemClock.uptimeMillis() < end) {
            var good = false
            test.runOnMainSync { good = ok() }
            if (good) return
            SystemClock.sleep(100)
        }
        error("$why\n${story()}")
    }

    private fun shows(want: String) {
        val end = SystemClock.uptimeMillis() + 5000
        while (text() != want && SystemClock.uptimeMillis() < end) SystemClock.sleep(100)
        if (text() == want) return
        assertEquals(story(), want, text())
    }

    private fun shot(name: String) {
        SystemClock.sleep(500)
        val dir = app.getExternalFilesDir("shots")!!
        device.takeScreenshot(File(dir, "$name.png"))
    }

    /** From opening the app for the first time to a right Bangla sentence, with the system's own pages in between. */
    @Test fun theFirstRunLeadsToASentence() {
        val id = "${app.packageName}/.ObboyService"
        device.executeShellCommand("ime disable $id")
        Prefs(app).welcome = Prefs.NEVER
        val began = SystemClock.uptimeMillis()
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        fun find(string: Int, wait: Long = WAIT) = device.wait(Until.findObject(By.text(app.getString(string))), wait)
        assertNotNull("no first run", find(R.string.step_enable_note))
        shot("first-1")
        find(R.string.step_enable)!!.click()
        assertTrue("the phone's settings did not open", device.wait(Until.gone(By.text(app.getString(R.string.step_enable_note))), WAIT))
        SystemClock.sleep(1000)
        // The switch itself looks different on every phone.
        device.executeShellCommand("ime enable $id")
        val alone = find(R.string.step_choose_note, 5000) != null
        if (!alone) device.pressBack()
        assertNotNull("did not come back", find(R.string.step_choose_note))
        shot("first-2")
        find(R.string.step_choose)!!.click()
        SystemClock.sleep(1500)
        shot("first-3")
        device.executeShellCommand("ime set $id")
        if (find(R.string.how, 3000) == null) device.pressBack()
        assertNotNull("not asked how they type", find(R.string.how))
        shot("first-4")
        find(R.string.how_loose)!!.click()
        until("the keyboard did not open") { view()?.isShown == true && view()!!.height > 0 }
        SystemClock.sleep(800)
        shot("first-5")
        type("obboy ")
        // "Right!" is gone in a moment. The next line comes only after a right word, and it stays.
        assertNotNull("the first word was not right", device.wait(Until.findObject(By.text("আমি বাংলায় লিখছি")), WAIT))
        SystemClock.sleep(1500)
        type("ami banglay likhchi ")
        assertNotNull("the sentence was not right", find(R.string.well_done))
        shot("first-6")
        test.sendStatus(0, android.os.Bundle().apply {
            putString("stream", "\nFirst run: came back by itself: $alone, ${(SystemClock.uptimeMillis() - began) / 1000} s from opening to a sentence\n")
        })
    }

    @Test fun typesBanglaAndEnglish() {
        val space = at(Kind.SPACE)
        assertTrue("the keyboard is not at the bottom: $space", space.y > device.displayHeight * 3 / 4)
        type("amar sOnar bangla ")
        shows("আমার সোনার বাংলা ")
        shot("typed")
        slide(at(Kind.SPACE), 70)
        type("ok ")
        shows("আমার সোনার বাংলা ok ")
        repeat(3) { tap(at(Kind.BACKSPACE)) }
        shows("আমার সোনার বাংলা ")
    }

    @Test fun copiedTextIsOneTapAway() {
        val board = app.getSystemService(android.content.ClipboardManager::class.java)
        val secret = android.content.ClipData.newPlainText("", "secret-word").apply {
            description.extras = android.os.PersistableBundle().apply { putBoolean(ClipStore.SENSITIVE, true) }
        }
        test.runOnMainSync { board.setPrimaryClip(secret) }
        SystemClock.sleep(1000)
        test.runOnMainSync { assertEquals(null, view()!!.fresh.takeIf { it == "secret-word" }) }
        test.runOnMainSync { board.setPrimaryClip(android.content.ClipData.newPlainText("", "কপি করা লেখা")) }
        until("not offered") { view()!!.fresh == "কপি করা লেখা" }
        shot("chip")
        test.runOnMainSync { service().openClips() }
        shot("clipboard")
        val card = device.wait(Until.findObject(By.text("কপি করা লেখা")), WAIT)
        card.click()
        shows("কপি করা লেখা")
        test.runOnMainSync { assertEquals("used once, no longer offered", null, view()!!.fresh) }
        type("k ")
        shows("কপি করা লেখাক ")
    }

    @Test fun aThemeIsPutOnFromTheKeyboard() {
        test.runOnMainSync { service().openThemes() }
        shot("themes")
        val card = By.desc(app.getString(R.string.theme_still_night))
        device.wait(Until.findObject(card), WAIT)
        // The app above has a card of its own for it.
        device.findObjects(card).maxBy { it.visibleBounds.centerY() }.click()
        until("the theme did not change") { Themes.current(app).id == "still_night" }
        SystemClock.sleep(500)
        shot("themes-still-night")
        test.runOnMainSync { service().closeSheet() }
        SystemClock.sleep(300)
        type("ami ")
        shows("আমি ")
        shot("still-night")
    }

    @Test fun emojiByTapAndBySearch() {
        test.runOnMainSync { EmojiStore.load { } }
        until("the emoji did not load") { EmojiStore.groups.isNotEmpty() }
        tap(at(Kind.EMOJI))
        until("the emoji did not open") { emojiView()?.isShown == true }
        shot("emoji")
        tap(emojiAt("😀"))
        shows("😀")
        // The search box is in the middle of the bottom row.
        test.runOnMainSync { service().searchEmoji() }
        until("the keys did not come back") { view()?.isShown == true }
        type("hasi")
        until("nothing found") { view()!!.search!!.results.isNotEmpty() }
        shot("search")
        assertEquals("the app's text must not change while searching", "😀", text())
        test.runOnMainSync { view()!!.search!!.let { service().pick(0) } }
        shows("😀😀")
        test.runOnMainSync { service().closeSearch(); service().closeSheet() }
        type("k ")
        shows("😀😀ক ")
        repeat(3) { tap(at(Kind.BACKSPACE)) }
        shows("😀")
    }

    private fun emojiView(): EmojiView? = (view()?.parent as? Panel)?.emoji
    private fun service() = view()!!.context as ObboyService

    private fun emojiAt(s: String): Point {
        var p: Point? = null
        test.runOnMainSync {
            val v = emojiView()!!
            val xy = IntArray(2).also(v::getLocationOnScreen)
            v.find(s)?.let { (x, y) -> p = Point(xy[0] + x.toInt(), xy[1] + y.toInt()) }
        }
        return p ?: error("$s is not on screen")
    }

    @Test fun suggestions() {
        type("amra")
        SystemClock.sleep(500)
        shot("suggestions")
        type(" taka obboy")
        SystemClock.sleep(500)
        type(" ")
        shows("আমরা টাকা অব্যয় ".replace("য\u09bc", "\u09df"))
        shot("next-word")
    }

    @Test fun aConjunctByHoldingAndWordsBySliding() {
        type("r")
        val k = at('k')
        val now = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, now, k)
        SystemClock.sleep(700)
        shot("conjuncts")
        // Which side it opens to depends on the width of the phone.
        var side = k
        test.runOnMainSync {
            val xy = IntArray(2).also(view()!!::getLocationOnScreen)
            side = Point(xy[0] + view()!!.findInMenu("ক্ষ")!!.first.toInt(), k.y)
        }
        touch(MotionEvent.ACTION_MOVE, now, side)
        touch(MotionEvent.ACTION_UP, now, side)
        type("a ")
        shows("রক্ষা ")
        slide(at(Kind.BACKSPACE), -36)
        shows("")
        test.runOnMainSync { service().hand(2) }
        SystemClock.sleep(500)
        shot("one-hand")
        type("ami ")
        shows("আমি ")
        test.runOnMainSync { service().hand(0) }
    }

    private fun onField(act: (EditText) -> Unit) = test.runOnMainSync {
        act(WindowInspector.getGlobalWindowViews().firstNotNullOf { it.findViewById(R.id.try_here) })
    }
    private fun has(match: (Key) -> Boolean) = view()?.findKey(match) != null
    private fun page(to: Page): (Key) -> Boolean = { it.kind == Kind.PAGE && it.page == to }

    /** A search box that asks for a number and takes a name, with a button of its own that turns it into text. */
    @Test fun fromNumbersToNamesAndBack() {
        onField {
            it.setRawInputType(InputType.TYPE_CLASS_PHONE)
            app.getSystemService(InputMethodManager::class.java).restartInput(it)
        }
        until("no number pad") { has(page(Page.LETTERS)) }
        shot("number-pad")
        for (c in "017") tap(at(c))
        shows("017")
        tap(at(page(Page.LETTERS)))
        until("no letters") { has { it.code == 'k' } }
        type(" ami ")
        shows("017 আমি ")
        shot("letters-for-a-number")
        tap(at(page(Page.PAD)))
        until("no way back to the numbers") { has(page(Page.LETTERS)) }
        tap(at('5'))
        shows("017 আমি 5")
        // Of many lines, as it was: Android moves the cursor to the start of a box that becomes a single line.
        onField { it.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE }
        until("the app's own button does nothing") { has { it.code == 'k' } }
        type(" ami ")
        shows("017 আমি 5 আমি ")
    }

    /** Some apps set the text anew after every letter, and Android then starts the field again. */
    @Test fun aBoxThatStartsAgainAfterEveryLetter() {
        onField { box ->
            box.addTextChangedListener(object : TextWatcher {
                private var mine = false
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable) {
                    if (mine) return
                    mine = true
                    box.setText(s.toString())
                    box.setSelection(box.length())
                    mine = false
                }
            })
        }
        for (c in "amar bangla ") { type(c.toString()); SystemClock.sleep(150) }
        shows("আমার বাংলা ")
        // Bringing back what was typed before a correction, and going on from there.
        for (c in "amra ") { type(c.toString()); SystemClock.sleep(150) }
        shows("আমার বাংলা আমরা ")
        tap(at(Kind.BACKSPACE))
        shows("আমার বাংলা আম্রা")
    }

    @Test fun movingTheCursorWhileComposing() {
        type("bangla")
        shows("বাংলা")
        test.runOnMainSync {
            WindowInspector.getGlobalWindowViews()
                .firstNotNullOf { it.findViewById<EditText>(R.id.try_here) }.setSelection(0)
        }
        SystemClock.sleep(500)
        type("k ")
        shows("ক বাংলা")
    }

    @Test fun sidewaysAndDark() {
        shot("light")
        device.executeShellCommand("cmd uimode night yes")
        SystemClock.sleep(1500)
        shot("dark")
        device.setOrientationLeft()
        SystemClock.sleep(1500)
        shot("sideways")
        // Still works after being rebuilt twice.
        device.setOrientationNatural()
        SystemClock.sleep(1500)
        if (view()?.isShown != true) device.findObject(By.res(app.packageName, "try_here")).click()
        until("the keyboard did not come back") { view()?.isShown == true }
        SystemClock.sleep(800)
        type("ami ")
        shows("আমি ")
    }

    private companion object {
        const val WAIT = 20_000L
    }
}
