package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import java.util.regex.Pattern
import kotlin.math.abs

/** The installed keyboard, opened by the system, typed on by touching the screen. */
@RunWith(AndroidJUnit4::class)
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
        // Still on its way in, the page would feel the tap somewhere else.
        var place = field.visibleBounds
        var still = 0
        val end = SystemClock.uptimeMillis() + WAIT
        while (still < 5 && SystemClock.uptimeMillis() < end) {
            SystemClock.sleep(100)
            val now = device.findObject(By.res(app.packageName, "try_here"))?.visibleBounds ?: continue
            still = if (now == place) still + 1 else 0
            place = now
        }
        device.click(place.centerX(), place.centerY())
        until("the keyboard did not open after a tap at $place") { view()?.isShown == true && view()!!.height > 0 }
        SystemClock.sleep(800)
        listen()
    }

    @After fun upright() {
        device.setOrientationNatural()
        device.executeShellCommand("cmd uimode night no")
    }

    private fun view(): KeyboardView? =
        windows().firstNotNullOfOrNull { it.findViewByClass() }

    private fun View.findViewByClass(): KeyboardView? = when (this) {
        is KeyboardView -> this
        // The app's own small picture of the keyboard is one too.
        is Preview -> null
        is android.view.ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).findViewByClass() }
        else -> null
    }

    /** Where on the screen something is that a view knows the place of. */
    private fun <V : View> placeIn(find: () -> V, place: (V) -> Pair<Float, Float>?): Point {
        var p: Point? = null
        test.runOnMainSync {
            val v = find()
            val xy = IntArray(2).also(v::getLocationOnScreen)
            place(v)?.let { (x, y) -> p = Point(xy[0] + x.toInt(), xy[1] + y.toInt()) }
        }
        return p ?: error("it is not on the screen\n${story()}")
    }

    private fun at(match: (Key) -> Boolean) = placeIn({ view()!! }) { v -> v.findKey(match)?.box?.run { centerX() to centerY() } }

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

    /** What the keyboard believes of the field, and what the field says. Only numbers, never what is written. */
    private fun belief(): String {
        var s = ""
        test.runOnMainSync {
            fun of(o: Any, name: String): Any? = o.javaClass.getDeclaredField(name).run { isAccessible = true; get(o) }
            val k = service()
            val e = of(k, "editor")!!
            val i = of(k, "info") as android.view.inputmethod.EditorInfo
            val line = k.currentInputConnection
            val x = line?.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
            s = "told ${i.initialSelStart}..${i.initialSelEnd}, same ${i === k.currentInputEditorInfo}, at ${of(e, "start")}..${of(e, "end")}, " +
                "open ${of(e, "composing")}, loose ${of(e, "loose")}, doubt ${of(k, "doubt")}, answers ${of(e, "answers")}, " +
                "field ${x?.selectionStart}..${x?.selectionEnd} of ${x?.text?.length}, before ${line?.getTextBeforeCursor(64, 0)?.length}"
        }
        return s
    }

    private fun story(): String {
        var now = ""
        test.runOnMainSync {
            now = windows().joinToString("\n") { w ->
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
        override fun finished(d: org.junit.runner.Description) = say("Took ${(SystemClock.uptimeMillis() - began) / 1000} s: ${d.methodName}")
    }

    /** Into the record of the run. */
    private fun say(s: String) = test.sendStatus(0, android.os.Bundle().apply { putString("stream", "\n$s\n") })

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
            s = windows().firstNotNullOf { it.findViewById<EditText>(R.id.try_here) }.text.toString()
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
        say("First run: came back by itself: $alone, ${(SystemClock.uptimeMillis() - began) / 1000} s from opening to a sentence")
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
        lateinit var board: android.content.ClipboardManager
        // Android 8 gives it only to a thread that waits for news.
        test.runOnMainSync { board = app.getSystemService(android.content.ClipboardManager::class.java) }
        val secret = android.content.ClipData.newPlainText("", "secret-word").apply {
            description.extras = android.os.PersistableBundle().apply { putBoolean(ClipStore.SENSITIVE, true) }
        }
        test.runOnMainSync { board.setPrimaryClip(secret) }
        SystemClock.sleep(1000)
        test.runOnMainSync { assertEquals(null, view()!!.fresh?.takeIf { it.words == "secret-word" }) }
        test.runOnMainSync { board.setPrimaryClip(android.content.ClipData.newPlainText("", "কপি করা লেখা")) }
        until("not offered") { view()!!.fresh?.words == "কপি করা লেখা" }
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

    private fun emojiAt(s: String) = placeIn({ emojiView()!! }) { it.find(s) }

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
        val side = Point(placeIn({ view()!! }) { it.findInMenu("ক্ষ") }.x, k.y)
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
        act(windows().firstNotNullOf { it.findViewById(R.id.try_here) })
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

    // ---- With another app, which has a process and rights of its own ----

    private val chat = test.context.packageName

    private fun openChat(text: String = "", type: Int = 0) {
        app.startActivity(Intent().setClassName(chat, "com.obboy.keyboard.ChatActivity").putExtra("text", text).putExtra("type", type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        tapChat()
    }

    private fun tapChat() {
        val box = device.wait(Until.findObject(By.pkg(chat).clazz(EditText::class.java)), WAIT)
        assertNotNull("the other app is not in front\n${story()}", box)
        box.click()
        until("no keyboard in the other app") { view()?.isShown == true && view()!!.height > 0 && service().currentInputEditorInfo?.packageName == chat }
        SystemClock.sleep(800)
    }

    /** The kind and size of what came there, as the [n]th thing. */
    private fun given(n: Int): String {
        val line = device.wait(Until.findObject(By.pkg(chat).text(Pattern.compile("$n: .*"))), WAIT) ?: error("nothing came\n${story()}")
        return line.text.substringAfter(": ")
    }

    private fun tapChip() = tap(placeIn({ view()!! }) { it.chipPlace() })

    @Test fun picturesReachAnotherApp() {
        openChat()
        tap(at(Kind.EMOJI))
        for ((part, what) in listOf(Drawer.Part.STICKERS to "image/webp.wasticker 512x512", Drawer.Part.GIFS to "image/gif 400x300")) {
            device.wait(Until.findObject(By.desc(app.getString(part.title))), WAIT)!!.click()
            fun page() = (view()!!.parent as Panel).drawer.run { if (part == Drawer.Part.GIFS) gifs else stickers }
            until("$part did not open") { page().isShown && page().place { it is Piece } != null }
            SystemClock.sleep(1500)
            shot("chat-$part".lowercase())
            tap(placeIn(::page) { v -> v.place { it is Piece } })
            assertEquals(what, given(if (part == Drawer.Part.GIFS) 2 else 1))
        }
    }

    @Test fun aPictureCopiedInAnotherApp() {
        openChat()
        device.findObject(By.pkg(chat).text("copy")).click()
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.O) {
            // Android 8.0 lets nobody open a picture that another app copied: "the system cannot issue a Uri permission grant".
            SystemClock.sleep(3000)
            test.runOnMainSync { assertEquals("offered, though it cannot be opened", null, view()!!.fresh) }
            type("ami ")
            assertNotNull("typing is broken", device.wait(Until.findObject(By.pkg(chat).text("আমি ")), WAIT))
            return
        }
        until("not offered") { view()!!.fresh?.picture != null }
        shot("chat-copied")
        tapChip()
        assertEquals("image/png 320x200", given(1))
        test.runOnMainSync { service().openClips() }
        device.wait(Until.findObject(By.desc(app.getString(R.string.picture))), WAIT)!!.click()
        assertEquals("image/png 320x200", given(2))
    }

    private fun offered() {
        val end = SystemClock.uptimeMillis() + WAIT
        while (SystemClock.uptimeMillis() < end) {
            var there = false
            test.runOnMainSync { there = view()!!.fresh?.picture != null }
            if (there) return
            SystemClock.sleep(200)
        }
        error("the picture is not offered\n${shots()}\n${story()}")
    }

    /** What the phone has in its folder, and what the keyboard knows of it: names and times. */
    private fun shots(): String {
        val folder = device.executeShellCommand("ls -lla /sdcard/Pictures/Screenshots").trim()
        val own = (ObboyService::class.java.getDeclaredField("shots\$delegate").apply { isAccessible = true }.get(service()) as Lazy<*>).value
        val known = listOf("used", "unseen").joinToString { "$it ${Shots::class.java.getDeclaredField(it).apply { isAccessible = true }.get(own)}" }
        return "now ${System.currentTimeMillis()}, $known, told ${Prefs(app).shotsTold} times\n$folder"
    }

    /** All of it for real: the phone takes the picture, its own page lends us the folder, and the other app gets it. */
    @Test fun aScreenshotIsOneTapAway() {
        test.runOnMainSync { Shots.refuse(app) }
        Prefs(app).shotsTold = 0
        openChat()
        device.executeShellCommand("input keyevent 120")
        val end = SystemClock.uptimeMillis() + WAIT
        var told = false
        while (!told && SystemClock.uptimeMillis() < end) {
            SystemClock.sleep(200)
            test.runOnMainSync { told = view()!!.fresh != null }
        }
        say("Without the folder, the phone tells of a new screenshot: $told")
        if (!told) say(shots())
        shot("chat-offer")
        // The phone's own small picture of it lies over the keys for a while.
        SystemClock.sleep(8000)
        if (told) tapChip() else app.startActivity(Intent(app, ShotsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val show = device.wait(Until.findObject(By.text(app.getString(R.string.shots_allow))), WAIT)
        assertNotNull("the page did not open\n${story()}", show)
        shot("folder-1")
        show.click()
        val yes = By.res("android:id/button1")
        val use = device.wait(Until.findObject(yes), WAIT)
        assertNotNull("the phone's page for folders did not open\n${story()}", use)
        shot("folder-2")
        use.click()
        // Androids before 10 do not ask again.
        val allow = device.wait(Until.findObject(By.copy(yes).text(Pattern.compile("(?i)allow"))), if (Build.VERSION.SDK_INT >= 29) WAIT else 4000)
        assertTrue("not asked\n${story()}", allow != null || Build.VERSION.SDK_INT < 29)
        shot("folder-3")
        allow?.click()
        // Our own app is open too, but this began in the chat.
        tapChat()
        offered()
        shot("chat-screenshot")
        tapChip()
        val whole = "image/png ${device.displayWidth}x${device.displayHeight}"
        assertEquals(whole, given(1))
        until("still offered") { view()!!.fresh == null }
        // Another one, while the keyboard stays open.
        SystemClock.sleep(2000)
        device.executeShellCommand("input keyevent 120")
        offered()
        SystemClock.sleep(8000)
        tapChip()
        assertEquals(whole, given(2))
        test.runOnMainSync { Shots.refuse(app) }
    }

    /** Android 8 took our round boxes for square ones, and a finger or the cursor in them coloured the corners too. */
    @Test fun boxesAreRound() {
        var seen = 0
        fun look(v: View) {
            val box = (v.background as? RippleDrawable)?.takeIf { it.numberOfLayers > 0 }?.getDrawable(0) as? GradientDrawable
            if (box != null) {
                seen++
                assertTrue("$v says that it fills its corners", box.opacity != PixelFormat.OPAQUE)
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) look(v.getChildAt(i))
        }
        test.runOnMainSync {
            service().openClips()
            windows().forEach(::look)
        }
        assertTrue("only $seen boxes", seen > 5)
        // Just inside the corner of the field stands what is beside it.
        val at = IntArray(2)
        onField { it.getLocationOnScreen(at) }
        SystemClock.sleep(1000)
        val screen = test.uiAutomation.takeScreenshot().copy(Bitmap.Config.ARGB_8888, false)
        val y = at[1] + 2
        val (inside, beside) = screen.getPixel(at[0] + 2, y) to screen.getPixel(at[0] - 6, y)
        for (part in listOf(Color::red, Color::green, Color::blue)) assertTrue("the corner is coloured", abs(part(inside) - part(beside)) < 3)
    }

    @Test fun movingTheCursorWhileComposing() {
        type("bangla")
        shows("বাংলা")
        test.runOnMainSync {
            windows()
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
        turned(sideways = false)
        type("ami ")
        shows("আমি ")
    }

    /** Most apps build their page anew then, and its fields. The word goes on where it was. */
    @Test fun turningInTheMiddleOfAWord() {
        type("ami am")
        shows("আমি আম")
        device.setOrientationLeft()
        SystemClock.sleep(1500)
        if (view()?.isShown != true) device.findObject(By.res(app.packageName, "try_here")).click()
        turned(sideways = true)
        type("r")
        shows("আমি আম্র")
        device.setOrientationNatural()
        SystemClock.sleep(1500)
        if (view()?.isShown != true) device.findObject(By.res(app.packageName, "try_here")).click()
        turned(sideways = false)
        type("a ")
        shows("আমি আমরা ")
    }

    /** An app that keeps its field then. Android tells the keyboard once more how that field began, not how it is. */
    @Test fun turningInAnotherApp() {
        openChat("example.org")
        fun turned(sideways: Boolean) {
            if (sideways) device.setOrientationLeft() else device.setOrientationNatural()
            SystemClock.sleep(2000)
            until("the keyboard did not stay") { view()?.isShown == true && sideways == view()!!.resources.displayMetrics.run { widthPixels > heightPixels } }
            say("Turned: ${belief()}")
            SystemClock.sleep(1500)
            say("Later: ${belief()}")
            assertTrue("the word is not open any more: ${belief()}", "open 0" !in belief())
        }
        type("ami am")
        say("Written: ${belief()}")
        turned(sideways = true)
        // When the field began the whole address was selected, and nothing is now.
        tap(at(Kind.BACKSPACE))
        type("mr")
        shot("chat-sideways")
        say("Sideways: ${belief()}")
        turned(sideways = false)
        type("a ")
        // Before Android 9 the field has the focus from the start, and the tap that opens the keyboard ends the selection.
        val written = device.wait(Until.findObject(By.pkg(chat).text(Pattern.compile("(example.org)?আমি আমরা "))), 5000)
        assertNotNull("it says ${device.findObject(By.pkg(chat).clazz(EditText::class.java))?.text}\n${story()}", written)
    }

    /** A name in a box for numbers. The keyboard is put away to see what was found, and called back. */
    @Test fun aNameInABoxForNumbers() {
        openChat(type = InputType.TYPE_CLASS_PHONE)
        tap(at(page(Page.LETTERS)))
        until("no letters") { has { it.code == 'k' } }
        type("ami")
        device.pressBack()
        until("the keyboard did not go") { view()?.isShown != true }
        SystemClock.sleep(800)
        tapChat()
        test.runOnMainSync { assertTrue("numbers again", has { it.code == 'k' }) }
        type(" ki")
        val written = device.wait(Until.findObject(By.pkg(chat).text("আমি কি")), 5000)
        assertNotNull("it says ${device.findObject(By.pkg(chat).clazz(EditText::class.java))?.text}\n${story()}", written)
    }

    /** The page and the keyboard are made anew when the phone is turned. What is typed before both stand still may still go to the old ones. */
    private fun turned(sideways: Boolean) {
        var seen: Pair<View, View>? = null
        var since = 0L
        until("the phone is still turning") {
            val field = windows().mapNotNull { it.findViewById<EditText>(R.id.try_here) }.singleOrNull()
            val keys = view()?.takeIf { it.isShown && it.height > 0 }
            val root = field?.rootView
            val right = root != null && keys != null && sideways == root.width > root.height && keys.width in root.width * 4 / 5..root.width
            val now = if (right) field to keys else null
            if (now != seen) since = SystemClock.uptimeMillis()
            seen = now
            now != null && SystemClock.uptimeMillis() - since > 1000
        }
    }

    /** On its side a phone has room for two lines above the keyboard. The one being written is among them, also right after the turn. */
    @Test fun theLineBeingWrittenIsInSight() {
        fun inSight(then: String) = until("$then the line being written is out of sight") {
            val field = windows().mapNotNull { it.findViewById<EditText>(R.id.try_here) }.singleOrNull()
            val keys = view()?.takeIf { it.isShown && it.height > 0 }
            if (field?.layout == null || keys == null) return@until false
            val line = Rect()
            field.layout.getLineBounds(field.layout.getLineForOffset(field.selectionEnd), line)
            val at = IntArray(2).also(field::getLocationOnScreen)
            line.offset(0, at[1] + field.totalPaddingTop)
            keys.getLocationOnScreen(at)
            @Suppress("DEPRECATION") val bar = field.rootWindowInsets.systemWindowInsetTop
            line.top >= bar && line.bottom <= at[1]
        }
        val lines = List(12) { "আমার সোনার বাংলা " }.joinToString("\n")
        onField { it.setText(lines); it.setSelection(it.length()) }
        inSight("upright")
        device.setOrientationLeft()
        SystemClock.sleep(3000)
        if (view()?.isShown != true) {
            device.findObject(By.res(app.packageName, "try_here")).click()
            onField { it.setSelection(it.length()) }
        }
        turned(sideways = true)
        inSight("on its side")
        shot("long-sideways")
        type("ami ")
        shows("${lines}আমি ")
        inSight("after a word")
        device.setOrientationNatural()
        SystemClock.sleep(3000)
        if (view()?.isShown != true) return
        turned(sideways = false)
        inSight("upright again")
    }

    private companion object {
        const val WAIT = 20_000L
    }
}
