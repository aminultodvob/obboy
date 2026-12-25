package com.obboy.keyboard

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Insets
import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.EditText
import android.widget.RadioButton
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** The front page has a door to every setting, and each page changes what it says it does. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class HomeTest {
    @org.junit.Before fun known() { Prefs(org.robolectric.RuntimeEnvironment.getApplication()).welcome = Prefs.DONE }

    private fun home() = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    private fun page(p: SettingsActivity.Part): Activity =
        Robolectric.buildActivity(SettingsActivity::class.java, android.content.Intent().putExtra(SettingsActivity.PART, p.ordinal)).setup().get()

    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()

    /** Taps the nearest thing around these words that can be tapped. */
    private fun Activity.press(words: String) {
        val label = all(window.decorView).last { it is TextView && it.text.toString() == words }
        generateSequence(label) { it.parent as? View }.first { it.hasOnClickListeners() }.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** The phone's list of keyboards shows one line. A subtype would put its own name above ours. */
    @Test fun thePhonesListSaysObboyKeyboardAndNothingElse() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val service = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_SERVICES).services!!.single { it.name.endsWith("ObboyService") }
        assertEquals("Obboy Keyboard", app.getString(service.labelRes))
        val x = app.resources.getXml(R.xml.method)
        while (x.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) assertFalse(x.name == "subtype")
    }

    @Test fun everyDoorOpensItsPage() {
        val home = home()
        for (p in SettingsActivity.Part.entries) {
            home.press(home.getString(p.title))
            val asked = shadowOf(home).nextStartedActivity
            assertEquals(SettingsActivity::class.java.name, asked.component!!.className)
            val page = Robolectric.buildActivity(SettingsActivity::class.java, asked).setup().get()
            assertEquals(home.getString(p.title), page.title)
            for (q in SettingsActivity.Part.entries) {
                assertEquals("$p shows $q", p == q, page.findViewById<View>(q.view).visibility == View.VISIBLE)
            }
        }
        home.press(home.getString(R.string.themes))
        assertEquals(ThemesActivity::class.java.name, shadowOf(home).nextStartedActivity.component!!.className)
    }

    private fun Activity.says(name: String) = all(window.decorView).any { it is TextView && it.text.toString() == name }

    /** The arrow at the top once kept the colour of the theme before, and was hardly seen on the new one. */
    @Test fun iconsChangeWithTheTheme() {
        for (page in listOf(home(), Robolectric.buildActivity(ThemesActivity::class.java).setup().get())) {
            val icons = all(page.window.decorView).filter { v -> v.javaClass.name.startsWith("com.obboy") && v.javaClass.declaredMethods.any { it.name == "onDraw" } }
            assertTrue("only ${icons.size} on ${page.title}", icons.size > 5)
            for (v in icons) shadowOf(v).clearWasInvalidated()
            Themes.choose(page, Themes.ALL.first { it.id == "kohl" })
            if (page is MainActivity) shadowOf(Looper.getMainLooper()).idle() else all(page.window.decorView).filterIsInstance<ThemeCard>().first { it.theme.id == "kohl" }.performClick()
            for (v in icons.filter { it.isAttachedToWindow }) assertTrue("${v.javaClass.simpleName} ${v.contentDescription} on ${page.title} keeps its colour", shadowOf(v).wasInvalidated())
            Themes.choose(page, Themes.ALL.first { it.id == "muslin" })
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** The keyboard changes themes and layouts while the page is open above it. */
    @Test fun theFrontPageFollowsTheKeyboard() {
        val home = home()
        val kohl = Themes.ALL.first { it.id == "kohl" }
        assertFalse(home.says(kohl.title(home)))
        Themes.choose(home, kohl)
        Prefs(home).layout = Core.PROBHAT
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("the page still names the old theme", home.says(kohl.title(home)))
        assertTrue("the page has the old colours", home.worn!!.dark)
        assertTrue("the page still names the old layout", home.says(home.getString(R.string.probhat)))
    }

    /** On its side a phone leaves two lines above the keyboard. The one being written must be there. */
    @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    @Test fun whatIsWrittenStaysAboveTheKeyboard() {
        val home = home()
        val field = home.findViewById<EditText>(R.id.try_here)
        val root = home.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        val page = all(root).first { it is PageScroll }
        fun keyboard(high: Int) {
            root.dispatchApplyWindowInsets(
                WindowInsets.Builder().setInsets(WindowInsets.Type.statusBars(), Insets.of(0, TOP, 0, 0)).setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, high)).build(),
            )
            shadowOf(Looper.getMainLooper()).idle()
        }
        /** Where the line with the cursor is on the screen, once the page has slid there. */
        fun line(): Rect {
            // On a phone drawing the next pictures does these two.
            field.viewTreeObserver.dispatchOnPreDraw()
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
            page.computeScroll()
            val r = Rect()
            field.layout.getLineBounds(field.layout.getLineForOffset(field.selectionEnd), r)
            val at = IntArray(2).also(field::getLocationInWindow)
            r.offset(at[0] + field.totalPaddingLeft, at[1] + field.totalPaddingTop)
            return r
        }
        val foot = root.height - KEYS
        keyboard(KEYS)
        field.requestFocus()
        field.setText(List(9) { "আমার সোনার বাংলা" }.joinToString("\n"))
        for ((name, at) in listOf("last" to field.length(), "first" to 0, "middle" to field.length() / 2)) {
            field.setSelection(at)
            val r = line()
            assertTrue("the $name line is at ${r.top} to ${r.bottom}, seen is $TOP to $foot", r.top >= TOP && r.bottom <= foot)
        }
        // Closed and opened again, without another letter.
        field.setSelection(field.length())
        keyboard(0)
        line()
        page.scrollTo(0, 0)
        keyboard(KEYS)
        val r = line()
        assertTrue("opened again, it is at ${r.top} to ${r.bottom}, seen is $TOP to $foot", r.top >= TOP && r.bottom <= foot)
    }

    @Test fun theLayoutIsChosenFromTheFrontPage() {
        val home = home()
        home.press(home.getString(R.string.layout))
        val list = (ShadowDialog.getLatestDialog() as AlertDialog).listView
        shadowOf(list).performItemClick(1)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(Core.PROBHAT, Prefs(home).layout)
        assertTrue(all(home.window.decorView).any { it is TextView && it.text.toString() == home.getString(R.string.probhat) })
    }

    @Test fun oneHandAndDigitsAreSaved() {
        val a = page(SettingsActivity.Part.KEYS)
        a.findViewById<RadioButton>(R.id.hand_right).performClick()
        a.findViewById<RadioButton>(R.id.digits_english).performClick()
        assertEquals(2, Prefs(a).hand)
        assertEquals(2, Prefs(a).digits)
    }

    @Test fun clipsAreCopiedAgainAndRemoved() {
        val a = page(SettingsActivity.Part.CLIPS)
        val store = ClipStore.of(a)
        assertEquals(View.VISIBLE, a.findViewById<View>(R.id.clips_empty).visibility)
        store.add(ClipData.newPlainText("", "ধন্যবাদ"))
        assertEquals(View.GONE, a.findViewById<View>(R.id.clips_empty).visibility)
        a.press("ধন্যবাদ")
        assertEquals("ধন্যবাদ", a.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text)
        all(a.findViewById(R.id.clips_list)).first { it.contentDescription == a.getString(R.string.remove) }.performClick()
        assertTrue(store.all.isEmpty())
        assertFalse(a.findViewById<View>(R.id.clips_clear).visibility == View.VISIBLE)
    }

    @Test fun pictures() = shots("small")
    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi") fun sideways() = shots("landscape")

    private fun shots(size: String) {
        val a = home()
        Prefs(a).hand = 2
        keep("home-$size", a.window.decorView)
        keep("keys-$size", page(SettingsActivity.Part.KEYS).window.decorView)
        val themes = Robolectric.buildActivity(ThemesActivity::class.java).setup().get()
        keep("themes-page-$size", themes.window.decorView)
    }

    private companion object {
        /** The system's bar and our keyboard on the phone's side, in pixels. */
        const val TOP = 48
        const val KEYS = 410
    }
}
