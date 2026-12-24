package com.obboy.keyboard

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Looper
import android.os.SystemClock
import android.os.UserManager
import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.io.File

/** Faults found in the review of phase 7, see docs/REVIEW.md. Each test failed before its fix. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class PromisesTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val clipboard get() = app.getSystemService(ClipboardManager::class.java)
    private val kept get() = ClipStore.of(app).all.map { it.text }

    /** Lets the disk thread work, then runs what it posted. */
    private fun settle() = repeat(10) {
        ClipStore.settle()
        Thread.sleep(20)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private var now = System.currentTimeMillis()

    /** Nothing is in memory any more. The disk is as it was. */
    @Before fun newProcess() = ReflectionHelpers.setStaticField(ClipStore::class.java, "shared", ClipStore(app) { now })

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
        now += 1000
        // The clock the phone's clipboard goes by.
        SystemClock.setCurrentTimeMillis(now)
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

    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val onDisk get() = File(app.filesDir, "clips.json").run { if (exists()) readText() else "" }

    /** The process may be long gone, so a new one is what wakes up. */
    @Suppress("DEPRECATION")
    private fun ring() {
        val due = alarms.scheduledAlarms.minBy { it.triggerAtMs }
        now = due.triggerAtMs
        app.getSystemService(AlarmManager::class.java).cancelAll()
        newProcess()
        val to = shadowOf(due.operation).savedIntent.component!!
        assertTrue("known to the phone", !app.packageManager.getReceiverInfo(to, 0).exported)
        (Class.forName(to.className).getDeclaredConstructor().newInstance() as BroadcastReceiver).onReceive(app, Intent())
        settle()
    }

    @Test fun aDayLaterItIsGoneFromThePhoneThoughNothingWasOpened() {
        val s = ClipStore.of(app)
        s.load()
        settle()
        val began = now
        copyTo(s, "one")
        copyTo(s, "stays")
        s.pin(s.all.first { it.text == "stays" })
        now = began + 60 * 60 * 1000
        copyTo(s, "two")

        ring()
        assertTrue(now <= began + ClipStore.KEEP + 5000)
        assertTrue("one" !in onDisk && "two" in onDisk && "stays" in onDisk)
        ring()
        assertTrue("two" !in onDisk && "stays" in onDisk)
        assertTrue("nothing left to wait for", alarms.scheduledAlarms.isEmpty())
    }

    /** Alarms do not survive a restart of the phone, but the keyboard starts with it. */
    @Test fun alsoAfterARestart() {
        val s = ClipStore.of(app)
        s.load()
        settle()
        copyTo(s, "one")
        app.getSystemService(AlarmManager::class.java).cancelAll()
        assertTrue(alarms.scheduledAlarms.isEmpty())
        newProcess()
        // The keyboard is there before the first unlock, the app's storage is not.
        val users = shadowOf(app.getSystemService(UserManager::class.java))
        users.setUserUnlocked(false)
        service()
        settle()
        assertTrue(alarms.scheduledAlarms.isEmpty())
        users.setUserUnlocked(true)
        app.sendBroadcast(Intent(Intent.ACTION_USER_UNLOCKED))
        settle()
        assertEquals(1, alarms.scheduledAlarms.size)
        ring()
        assertTrue("one" !in onDisk)
    }

    private fun copyTo(s: ClipStore, text: String) {
        now += 1000
        s.add(ClipData.newPlainText("", text))
        settle()
    }
}
