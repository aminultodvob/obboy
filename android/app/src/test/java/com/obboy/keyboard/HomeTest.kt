package com.obboy.keyboard

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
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
import java.io.File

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
        save("home-$size", a.window.decorView)
        save("keys-$size", page(SettingsActivity.Part.KEYS).window.decorView)
        val themes = Robolectric.buildActivity(ThemesActivity::class.java).setup().get()
        save("themes-page-$size", themes.window.decorView)
    }

    private fun save(name: String, v: View) {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        val f = File(System.getProperty("shots")!!, "$name.png").apply { parentFile!!.mkdirs() }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
