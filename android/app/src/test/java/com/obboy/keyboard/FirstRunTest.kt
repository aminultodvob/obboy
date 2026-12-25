package com.obboy.keyboard

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.util.concurrent.TimeUnit

/** From the first opening of the app to the first line written, the lessons, and the page that deletes what is kept. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class FirstRunTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val prefs get() = Prefs(app)

    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun Activity.words() = all(window.decorView).filterIsInstance<TextView>().map { it.text.toString() }
    private fun Activity.shows(string: Int) = getString(string) in words()
    private fun Activity.press(string: Int) {
        val label = all(window.decorView).last { it is TextView && it.text.toString() == getString(string) }
        generateSequence(label) { it.parent as? View }.first { it.hasOnClickListeners() }.performClick()
        idle(0)
    }
    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    private fun turnedOn() = turnedOn(app)
    private fun chosen() = chosen(app)

    private fun welcome() = Robolectric.buildActivity(WelcomeActivity::class.java).setup()
    private fun ActivityController<*>.look() { windowFocusChanged(false); windowFocusChanged(true); idle(0) }

    @Test fun someoneNewIsLedToTheirFirstLine() {
        val home = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        assertEquals(WelcomeActivity::class.java.name, shadowOf(home).nextStartedActivity.component!!.className)
        val c = welcome()
        val a = c.get()
        a.press(R.string.step_choose)
        assertTrue("the second step waits for the first", a.shows(R.string.step_enable))
        a.press(R.string.step_enable)
        assertEquals(Settings.ACTION_INPUT_METHOD_SETTINGS, shadowOf(a).nextStartedActivity.action)
        idle(1000)
        assertNull(shadowOf(a).nextStartedActivity)
        turnedOn()
        idle(1000)
        assertEquals("it comes back by itself", WelcomeActivity::class.java.name, shadowOf(a).nextStartedActivity.component!!.className)
        idle(5000)
        assertNull("once", shadowOf(a).nextStartedActivity)
        c.look()
        assertFalse(a.shows(R.string.how))
        chosen()
        c.look()
        idle(700)
        assertTrue(a.shows(R.string.how))
        a.press(R.string.how_loose)
        val field = a.findViewById<EditText>(R.id.practice_field)
        field.setText("অব্যয")
        assertTrue(a.shows(R.string.tip_space))
        field.setText("অব্বয় ")
        assertTrue(a.shows(R.string.wrong))
        field.setText("অব্যয় ")
        assertTrue(a.shows(R.string.right))
        idle(700)
        assertEquals("", field.text.toString())
        field.setText("আমি বাংলায় লিখছি ")
        idle(700)
        assertTrue(a.shows(R.string.well_done))
        a.press(R.string.begin)
        assertTrue(a.isFinishing)
        assertNull("only the first time", shadowOf(Robolectric.buildActivity(MainActivity::class.java).setup().get()).nextStartedActivity)
    }

    @Test fun someoneWhoAlreadyTypesWithItIsNotAsked() {
        turnedOn()
        chosen()
        assertNull(shadowOf(Robolectric.buildActivity(MainActivity::class.java).setup().get()).nextStartedActivity)
        assertEquals(Prefs.DONE, prefs.welcome)
    }

    @Test fun eachAnswerSetsTheKeyboardUp() {
        val want = mapOf(
            WelcomeActivity.How.LOOSE to Triple(Core.PHONETIC, true, false),
            WelcomeActivity.How.EXACT to Triple(Core.PHONETIC, false, false),
            WelcomeActivity.How.PROBHAT to Triple(Core.PROBHAT, true, false),
            WelcomeActivity.How.NEW to Triple(Core.PHONETIC, true, true),
        )
        for ((h, w) in want) {
            h.set(prefs)
            assertEquals(h.name, w, Triple(prefs.layout, prefs.smart, prefs.hints))
        }
    }

    @Test fun wordsAreCounted() {
        val line = Lesson(0, 0, "আমি=ami বাংলায়=banglay").lines[0]
        for ((text, enter, n) in listOf(
            Triple("", false, 0), Triple("আম", false, 0), Triple("আমি", false, 0), Triple("আমি", true, 1), Triple("আমি ", false, 1),
            Triple("  আমি  ব", false, 1), Triple("আমি বাংলায় ", false, 2), Triple("আমি বাংলায\u09bc ", false, 2),
            Triple("তুমি ", false, -1), Triple("আমি বাংলা ", false, -1), Triple("আমি বাংলায় আর ", false, -1),
        )) assertEquals("'$text'", n, Lessons.done(line, text, enter))
    }

    @Test fun lessonsLeadOnAndAreRemembered() {
        turnedOn()
        chosen()
        prefs.layout = Core.ENGLISH
        val a = Robolectric.buildActivity(LessonActivity::class.java, LessonActivity.ask(app, Core.PROBHAT, 1)).setup().get()
        assertEquals("the keyboard opens with the lesson's layout", Core.PROBHAT, prefs.layout)
        a.findViewById<EditText>(R.id.practice_field).setText("কলম নদী দেশ ")
        idle(700)
        assertTrue(a.shows(R.string.well_done))
        assertEquals(setOf("1-1"), prefs.lessons)
        a.press(R.string.next_lesson)
        assertEquals(2, shadowOf(a).nextStartedActivity.getIntExtra("number", 0))
        val list = Robolectric.buildActivity(PracticeActivity::class.java).setup().get()
        assertEquals(1, all(list.window.decorView).count { it.contentDescription == app.getString(R.string.done) })
        list.press(R.string.phonetic)
        assertEquals(Core.PHONETIC, prefs.layout)
    }

    /** Many phones turn their screen whenever they are tilted. */
    @Test fun turningThePhoneKeepsThePlace() {
        turnedOn()
        chosen()
        val lesson = Robolectric.buildActivity(LessonActivity::class.java, LessonActivity.ask(app, Core.PHONETIC, 0)).setup()
        val first = Robolectric.buildActivity(WelcomeActivity::class.java).setup()
        first.get().press(R.string.how_loose)
        for (c in listOf(lesson, first)) {
            fun field() = c.get().findViewById<EditText>(R.id.practice_field)
            field().setText("অব্যয় ")
            idle(700)
            field().setText("আমি ")
            c.recreate()
            idle(0)
            assertEquals("আমি ", field().text.toString())
            assertFalse("${c.get()}: a word that was right is called wrong", c.get().shows(R.string.wrong))
            field().setText("আমি বাংলায় লিখছি ")
            idle(700)
            assertTrue("${c.get()}", c.get().shows(R.string.well_done))
            c.recreate()
            idle(0)
            assertTrue("${c.get()} begins again", c.get().shows(R.string.well_done))
        }
        lesson.get().press(R.string.next_lesson)
        assertTrue(lesson.get().isFinishing)
        first.get().press(R.string.begin)
        assertTrue(first.get().isFinishing)
    }

    @Test fun oneButtonDeletesAllThatIsKept() {
        val clips = ClipStore.of(app)
        clips.load()
        ClipStore.settle()
        idle(0)
        clips.add(ClipData.newPlainText("", "মায়ের নম্বর"))
        clips.pin(clips.all[0])
        EmojiStore.remember(app, "🌧️")
        val photo = File(Recipes.photos(app), "a.jpg").apply { writeText("x") }
        Recipes.save(app, Recipe.COLOURS[0].copy(id = "own-1", name = 0, label = "আমার", photo = photo))
        File(app.filesDir, "words").writeText("x")
        Pictures.remember(app, Piece("gold", "আমি আসছি"), moving = true)
        File(Pictures.own(app), "1.gif").writeText("GIF89a")
        Pictures.folder(app).mkdirs()
        File(Pictures.folder(app), "obboy-1.png").writeText("x")
        prefs.height = 115
        val a = Robolectric.buildActivity(PrivacyActivity::class.java).setup().get()
        a.press(R.string.wipe)
        assertEquals("not without asking", 1, clips.all.size)
        (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        Words.settle()
        ClipStore.settle()
        Thread.sleep(200)
        idle(0)
        assertTrue(clips.all.isEmpty() && EmojiStore.recent(app).isEmpty() && Recipes.own(app).isEmpty())
        assertTrue(Pictures.recent(app, true).isEmpty() && Pictures.brought(app, true).isEmpty())
        val left = listOf(app.filesDir, Recipes.photos(app), Pictures.folder(app)).flatMap { d -> d.walk().filter { it.isFile }.toList() }
        assertEquals("files left", emptyList<File>(), left)
        assertEquals("settings stay", 115, prefs.height)
    }

    // ---- As someone's mother would see it: a small phone and large letters ----

    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun smallPhoneEnglish() = pictures("en")
    @Test @Config(qualifiers = "bn-w320dp-h568dp-xhdpi") fun smallPhoneBangla() = pictures("bn")
    @Test @Config(qualifiers = "bn-w411dp-h891dp-420dpi") fun largePhoneBangla() = pictures("large", 1f)

    private fun pictures(name: String, letters: Float = 1.3f) {
        RuntimeEnvironment.setFontScale(letters)
        val c = welcome()
        save("first-$name-1", c.get())
        turnedOn()
        c.look()
        save("first-$name-2", c.get())
        chosen()
        c.look()
        idle(700)
        save("first-$name-3", c.get())
        c.get().press(R.string.how_new)
        save("first-$name-4", c.get())
        val field = c.get().findViewById<EditText>(R.id.practice_field)
        field.setText("অব্যয় ")
        idle(700)
        field.setText("আমি ")
        idle(0)
        saveTyping("first-$name-5", c.get(), Core.PHONETIC, "banglay")
        field.setText("আমি বাংলায় লিখছি ")
        idle(700)
        save("first-$name-6", c.get())
        save("app-$name-home", Robolectric.buildActivity(MainActivity::class.java).setup().get(), long = true)
        save("app-$name-practice", Robolectric.buildActivity(PracticeActivity::class.java).setup().get(), long = true)
        saveTyping("app-$name-lesson", Robolectric.buildActivity(LessonActivity::class.java, LessonActivity.ask(app, Core.PROBHAT, 5)).setup().get(), Core.PROBHAT, "")
        save("app-$name-privacy", Robolectric.buildActivity(PrivacyActivity::class.java).setup().get(), long = true)
        for (p in SettingsActivity.Part.entries) {
            save("app-$name-${p.name.lowercase()}", Robolectric.buildActivity(SettingsActivity::class.java, Intent().putExtra(SettingsActivity.PART, p.ordinal)).setup().get(), long = true)
        }
        save("app-$name-voice-ask", Robolectric.buildActivity(VoiceActivity::class.java).setup().get())
    }

    /** With the keyboard open below, as the phone shows it. */
    private fun saveTyping(name: String, a: Activity, layout: Int, typed: String) {
        val v = a.window.decorView
        val (w, h) = v.width to v.height
        val core = Core()
        core.layout(layout)
        val keys = KeyboardView(a, core, Rig0, Themes.current(a)).apply {
            living = prefs.hints
            signs = prefs.signs
            slides = true
            startField(layout, Core.TEXT, KeyboardView.Action.DONE, false)
            typed.forEach { core.key(it) }
            update(layout, false, if (typed.isEmpty()) emptyList() else listOf("বাংলায়", typed), false)
            measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), 0)
            layout(0, 0, measuredWidth, measuredHeight)
        }
        idle(0)
        val top = h - keys.height
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(top, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, top)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        v.draw(c)
        c.translate(0f, top.toFloat())
        keys.draw(c)
        keep(name, b)
    }

    /** [long]: as tall as the page is, to see what one has to scroll to. */
    private fun save(name: String, a: Activity, long: Boolean = false) {
        idle(0)
        val v = a.window.decorView
        if (long) {
            v.measure(View.MeasureSpec.makeMeasureSpec(v.width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(v.width * 5, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        }
        keep(name, v)
    }
}

/** Before Android 13 the app itself remembers its language. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26], qualifiers = "w360dp-h640dp-xhdpi")
class LanguageTest {
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun home() = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    private fun Activity.label(s: String) = all(window.decorView).firstOrNull { it is TextView && it.text.toString() == s }

    @Test fun theOtherLanguageIsOneTapAway() {
        val prefs = Prefs(RuntimeEnvironment.getApplication()).apply { welcome = Prefs.DONE }
        RuntimeEnvironment.setFontScale(1.3f)
        home().label("বাংলা")!!.performClick()
        assertEquals("bn", prefs.language)
        val bangla = home()
        assertTrue(bangla.label("থিম") != null)
        assertEquals("large letters stay large", 1.3f, bangla.resources.configuration.fontScale)
        bangla.label("English")!!.performClick()
        assertTrue(home().label("Themes") != null)
    }
}
