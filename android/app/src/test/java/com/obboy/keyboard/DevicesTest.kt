package com.obboy.keyboard

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Insets
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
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
import java.util.concurrent.TimeUnit

/** Every page of the keyboard on every kind of screen: no word cut, no key out of sight, all large enough for a thumb. */
abstract class Devices {
    protected val app get() = RuntimeEnvironment.getApplication()

    protected fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    /** Drawn until what is loaded meanwhile has come. */
    private fun save(name: String, v: View, times: Int) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        repeat(times) {
            idle(60)
            if (times > 1) Thread.sleep(10)
            v.draw(Canvas(b))
        }
        keep(name, b)
    }

    /** The words that do not fit into their place. */
    protected fun cut(v: View): List<String> = when {
        v.visibility != View.VISIBLE -> emptyList()
        v is ViewGroup -> (0 until v.childCount).flatMap { cut(v.getChildAt(it)) }
        v is TextView && v.ellipsize == null && v.text.isNotEmpty() -> {
            val wide = v.width - v.compoundPaddingLeft - v.compoundPaddingRight
            val tall = v.height - v.compoundPaddingTop - v.compoundPaddingBottom
            val lines = v.layout
            val fits = lines.height <= tall + 2 && (0 until lines.lineCount).all { lines.getLineMax(it) <= wide + 1 } && lines.getLineEnd(lines.lineCount - 1) == v.text.length
            if (fits) emptyList() else listOf("${v.text} (${lines.height} in $tall, ${v.paint.measureText("${v.text}")} in $wide)")
        }
        else -> emptyList()
    }

    protected fun look(name: String, qualifiers: String, letters: Float = 1f) {
        RuntimeEnvironment.setQualifiers("bn-$qualifiers")
        RuntimeEnvironment.setFontScale(letters)
        Prefs(app).layout = Core.PROBHAT
        val p = Phone()
        val m = p.activity.resources.displayMetrics
        val one = m.density
        val low = m.heightPixels < 500 * one
        val text = InputType.TYPE_CLASS_TEXT
        for (s in listOf("০১৭১১-১২৩৪৫৬", "আগামীকাল সকাল দশটায় সবাই সময়মতো চলে আসবেন, দেরি করবেন না।", "https://example.com/obboy", "ঠিক আছে")) {
            copied(ClipData.newPlainText("", s))
            idle(5)
        }
        fun check(page: String, times: Int = 1) {
            idle(300)
            save("dev-$name-$page", p.panel, times)
            assertEquals("$name $page", emptyList<String>(), cut(p.panel))
        }
        for (layout in listOf(Core.PROBHAT, Core.PHONETIC)) {
            Prefs(app).layout = layout
            p.open(text, EditorInfo.IME_ACTION_SEND)
            val all = ArrayList<RectF>()
            p.keys.findKey { all += RectF(it.hit); false }
            val sight = RectF(0f, 0f, p.keys.width + .5f, p.keys.height + .5f)
            for (k in all) {
                assertTrue("$name: $k is out of sight", sight.contains(k))
                assertTrue("$name: ${k.width() / one} dp wide", k.width() >= 22 * one)
                assertTrue("$name: ${k.height() / one} dp high", k.height() >= 32 * one)
            }
            val share = p.panel.height / m.heightPixels.toFloat()
            assertTrue("$name: $share of the screen", share < if (low) .58f else .5f)
            check("keys-$layout")
        }
        p.type("bangl")
        check("words")
        p.type(" ")
        p.service.hand(2)
        p.panel.requestLayout()
        check("hand")
        p.service.hand(0)
        p.panel.requestLayout()
        for (part in Drawer.Part.entries) {
            p.panel.openDrawer(part)
            check("$part".lowercase(), times = 6)
        }
        p.service.openTools()
        check("tools")
        p.service.use(ToolsView.Tool.EDIT)
        check("edit")
        p.service.use(ToolsView.Tool.CLIPS)
        check("clips")
        p.service.use(ToolsView.Tool.THEMES)
        check("themes")
        p.service.use(ToolsView.Tool.SIZE)
        check("size")
        p.service.closeSheet()
    }
}

/** Phones held upright, from the outside of a folded one to a large one, and the smallest on its side. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "bn-w360dp-h640dp-xhdpi")
class DevicesTest : Devices() {
    @Test fun narrow() = look("narrow", "w280dp-h653dp-xhdpi")
    @Test fun small() = look("small", "w320dp-h533dp-hdpi")
    @Test fun usual() = look("usual", "w360dp-h640dp-xhdpi")
    @Test fun large() = look("large", "w412dp-h915dp-xxhdpi")
    @Test fun largeLetters() = look("letters", "w360dp-h640dp-xhdpi", 1.5f)
    @Test fun smallSideways() = look("small-side", "w533dp-h320dp-land-hdpi")
    @Test fun largeLettersSideways() = look("letters-side", "w640dp-h360dp-land-xhdpi", 1.5f)
}

/** Phones on their side, unfolded ones, and tablets. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "bn-w360dp-h640dp-xhdpi")
class WideDevicesTest : Devices() {
    @Test fun usualSideways() = look("side", "w640dp-h360dp-land-xhdpi")
    @Test fun largeSideways() = look("large-side", "w915dp-h412dp-land-xxhdpi")
    @Test fun fold() = look("fold", "w673dp-h841dp-420dpi")
    @Test fun smallTablet() = look("tab", "w600dp-h1024dp-hdpi")
    @Test fun smallTabletSideways() = look("tab-side", "w1024dp-h600dp-land-hdpi")
    @Test fun tablet() = look("pad", "w800dp-h1280dp-xhdpi")
    @Test fun tabletSideways() = look("pad-side", "w1280dp-h800dp-land-xhdpi")
}

/** The app's own pages on the same screens. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "bn-w360dp-h640dp-xhdpi")
class PagesOnDevicesTest : Devices() {
    private fun pages(name: String, qualifiers: String, letters: Float = 1f) {
        for (language in listOf("bn", "en")) {
            RuntimeEnvironment.setQualifiers("$language-$qualifiers")
            RuntimeEnvironment.setFontScale(letters)
            Prefs(app).welcome = Prefs.DONE
            val lost = ArrayList<String>()
            fun <A : Activity> look(page: Class<A>, what: String, intent: Intent? = null) {
                val v = Robolectric.buildActivity(page, intent).setup().get().window.decorView
                idle(50)
                keep("page-$name-$language-$what", v)
                lost += cut(v).map { "$what: $it" }
            }
            look(MainActivity::class.java, "home")
            look(WelcomeActivity::class.java, "welcome")
            look(PracticeActivity::class.java, "practice")
            look(PrivacyActivity::class.java, "privacy")
            look(ThemesActivity::class.java, "themes")
            look(MakerActivity::class.java, "maker")
            look(VoiceActivity::class.java, "voice")
            look(ShotsActivity::class.java, "shots")
            for (p in SettingsActivity.Part.entries) look(SettingsActivity::class.java, "$p".lowercase(), Intent().putExtra(SettingsActivity.PART, p.ordinal))
            assertEquals("$name $language", emptyList<String>(), lost)
        }
    }

    /** Above the open keyboard one sees what to write, the keys that write it, and what one has written: on the first run and in every lesson. */
    @Test fun lessonsAreInSightAboveTheKeyboard() = lessons(1f)
    @Test fun lessonsInLargeLettersToo() = lessons(1.3f)

    private fun lessons(letters: Float) {
        val lost = ArrayList<String>()
        turnedOn(app)
        chosen(app)
        for (screen in listOf("w320dp-h533dp-hdpi", "w360dp-h640dp-xhdpi", "w533dp-h320dp-land-hdpi", "w640dp-h360dp-land-xhdpi", "w915dp-h412dp-land-xxhdpi")) {
            RuntimeEnvironment.setQualifiers("bn-$screen")
            RuntimeEnvironment.setFontScale(letters)
            Prefs(app).welcome = Prefs.DONE
            val keyboard = Phone().run { open(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_DONE); panel.height }
            fun look(page: Activity, what: String, lesson: Lesson) {
                val root = page.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
                val top = (24 * page.resources.displayMetrics.density).toInt()
                root.dispatchApplyWindowInsets(
                    WindowInsets.Builder().setInsets(WindowInsets.Type.statusBars(), Insets.of(0, top, 0, 0)).setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, keyboard)).build(),
                )
                val field = page.findViewById<TextView>(R.id.practice_field)
                field.requestFocus()
                for ((i, line) in lesson.lines.withIndex()) {
                    idle(700)
                    if (what.endsWith("0") && letters == 1f) keep("lesson-${screen.substringBefore("dp-")}-$what-$i", page.window.decorView)
                    for (part in all(field.rootView).filter { it === field || it.id == R.id.goal || it.id == R.id.goal_keys }) {
                        val seen = Rect()
                        val whole = part.getGlobalVisibleRect(seen) && seen.height() == part.height && seen.bottom <= root.height - keyboard
                        if (!whole) lost += "$screen, $what, line $i: ${part.javaClass.simpleName} of ${part.height} is seen from ${seen.top} to ${seen.bottom} of ${root.height - keyboard}"
                    }
                    field.text = line.joinToString(" ") { it.word } + " "
                }
            }
            for (layout in listOf(Core.PHONETIC, Core.PROBHAT)) {
                Prefs(app).layout = layout
                look(Robolectric.buildActivity(WelcomeActivity::class.java).setup(Bundle().apply { putInt("at", 2) }).get(), "first-${layout}0", Lessons.of(layout)[0])
                for ((n, lesson) in Lessons.of(layout).withIndex()) {
                    look(Robolectric.buildActivity(LessonActivity::class.java, LessonActivity.ask(app, layout, n)).setup().get(), "$layout-$n", lesson)
                }
            }
        }
        assertEquals("${lost.size} are not in sight", emptyList<String>(), lost.take(12))
    }

    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()

    @Test fun narrow() = pages("narrow", "w280dp-h653dp-xhdpi")
    @Test fun usual() = pages("usual", "w360dp-h640dp-xhdpi")
    @Test fun largeLetters() = pages("letters", "w360dp-h640dp-xhdpi", 1.5f)
    @Test fun sideways() = pages("side", "w640dp-h360dp-land-xhdpi")
    @Test fun fold() = pages("fold", "w673dp-h841dp-420dpi")
    @Test fun tablet() = pages("pad", "w800dp-h1280dp-xhdpi")
    @Test fun tabletSideways() = pages("pad-side", "w1280dp-h800dp-land-xhdpi")
}
