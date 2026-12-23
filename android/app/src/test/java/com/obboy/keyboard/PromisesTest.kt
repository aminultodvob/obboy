package com.obboy.keyboard

import android.content.ClipData
import android.content.ClipboardManager
import android.inputmethodservice.InputMethodService
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** Faults found in the review of phase 7, see docs/REVIEW.md. Each test failed before its fix. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class PromisesTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val clipboard get() = app.getSystemService(ClipboardManager::class.java)
    private val kept get() = ClipStore.of(app).all.map { it.text }

    /** Lets the disk thread work, then runs what it posted. */
    private fun settle() = repeat(10) {
        Thread.sleep(20)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** The phone's clock starts in 1970 here, and a clip's age would make no sense. */
    @Before fun today() {
        SystemClock.setCurrentTimeMillis(1_798_000_000_000)
        ReflectionHelpers.setStaticField(ClipStore::class.java, "shared", null)
    }

    private fun field(private: Boolean) = EditorInfo().apply {
        inputType = InputType.TYPE_CLASS_TEXT
        if (private) imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
    }

    private fun ObboyService.open(f: EditorInfo) {
        onStartInput(f, false)
        started(true)
        onStartInputView(f, false)
        visible(true)
        settle()
    }

    private fun ObboyService.started(on: Boolean) =
        ReflectionHelpers.setField(InputMethodService::class.java, this, "mInputStarted", on)

    private fun ObboyService.visible(on: Boolean) {
        for (f in listOf("mIsInputViewShown", "mDecorViewVisible")) ReflectionHelpers.setField(InputMethodService::class.java, this, f, on)
    }

    private fun copy(s: String) {
        SystemClock.setCurrentTimeMillis(System.currentTimeMillis() + 1000)
        clipboard.setPrimaryClip(ClipData.newPlainText("", s))
        settle()
    }

    private fun service() = Robolectric.buildService(ObboyService::class.java).create().get().apply { onCreateInputView() }

    @Test fun whatIsCopiedInIncognitoIsNeverKept() {
        val s = service()
        s.open(field(private = true))
        copy("hush")
        assertEquals(emptyList<String>(), kept)
        s.open(field(private = false))
        assertEquals("kept once an ordinary field was opened", emptyList<String>(), kept)
        copy("hello")
        assertEquals(listOf("hello"), kept)
    }

    @Test fun norWithTheKeyboardPutAway() {
        val s = service()
        s.open(field(private = true))
        s.visible(false)
        copy("hush")
        s.open(field(private = false))
        assertEquals(emptyList<String>(), kept)
    }

    @Test fun norWhenTheListIsTurnedOnLater() {
        Prefs(app).clips = false
        val s = service()
        s.open(field(private = true))
        copy("hush")
        Prefs(app).clips = true
        s.open(field(private = false))
        assertEquals(emptyList<String>(), kept)
    }

    /** Copied from a page, not from a field: there is a connection, but no field to be private. */
    @Test fun whatIsCopiedFromAPageIsKept() {
        val s = service()
        s.onStartInput(EditorInfo(), false)
        s.started(true)
        copy("from a page")
        assertEquals(listOf("from a page"), kept)
    }

    @Test fun longSpeechIsWrittenWhole() {
        // Far more than anyone says without a pause.
        val said = "শুরু " + "অনেক কথা ".repeat(3000) + "শেষ"
        val c = Core()
        c.field(Core.TEXT, false, "")
        assertEquals(said, c.heard(said, false)!!.composing)
        assertEquals("$said ", c.heard(said, true)!!.commit)

        // Ended by typing instead: nothing said is written twice or lost.
        c.field(Core.TEXT, false, "")
        c.heard(said, false)
        val r = c.space()!!
        assertEquals(said + " ", (if (r.finish) said else "") + r.commit)
    }
}
