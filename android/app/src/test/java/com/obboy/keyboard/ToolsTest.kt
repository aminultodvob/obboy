package com.obboy.keyboard

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.Environment
import android.os.Looper
import android.os.PersistableBundle
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

/** What stands above the keys for one tap, a screenshot or something copied, and the page with all the tools. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "bn-w360dp-h640dp-xhdpi")
class ToolsTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val prefs get() = Prefs(app)
    private val text = InputType.TYPE_CLASS_TEXT
    private val chat = arrayOf("image/gif", "image/png", "image/jpeg")
    private val incognito = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING

    @After fun forget() {
        Pictures.forget(app)
        ClipStore.of(app).wipe()
    }

    private fun phone(takes: Array<String>? = chat) = Phone().also { it.takes = takes; prefs.layout = Core.PHONETIC }
    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    private fun save(name: String, v: View) {
        idle(400)
        keep(name, v)
    }

    private fun until(what: String, done: () -> Boolean) {
        for (i in 0..300) {
            if (done()) return
            Thread.sleep(10)
            idle(5)
        }
        fail(what)
    }

    /** Whatever was on its way has come. */
    private fun rest() = repeat(12) { Thread.sleep(10); idle(100) }

    /** A picture of a phone's screen, more or less. */
    private fun picture(w: Int = 540, h: Int = 1200, kind: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), Color.rgb(34, 94, 168), Color.rgb(244, 160, 90), Shader.TileMode.CLAMP)
        c.drawPaint(p)
        p.shader = null
        p.color = Color.WHITE
        for (i in 0..4) c.drawRoundRect(w * .1f, h * (.3f + i * .09f), w * (.9f - i % 2 * .25f), h * (.36f + i * .09f), 20f, 20f, p)
        return ByteArrayOutputStream().also { b.compress(kind, 90, it) }.toByteArray()
    }

    private val now get() = System.currentTimeMillis()

    private fun chip(p: Phone) = p.keys.fresh
    private fun Phone.tapChip() {
        save("last-chip", panel)
        val (x, y) = keys.chipPlace()!!
        touch(MotionEvent.ACTION_DOWN, x, y)
        touch(MotionEvent.ACTION_UP, x, y)
        idle(1)
    }

    private fun Phone.given(i: Int = 0) = Robolectric.buildContentProvider(PictureProvider::class.java).create("com.obboy.keyboard.pictures").get()
        .openFile(given[i].contentUri, "r").use { File("/proc/self/fd/${it.fd}").readBytes() }

    // ---- Screenshots ----

    @Test fun aScreenshotIsOneTapAway() {
        val storage = Storage.on(app)
        Shots.allow(app, Storage.TREE)
        val shot = picture()
        storage.add("old.png", "image/png", now - 3600_000, picture(90, 90))
        storage.add("notes.txt", "text/plain", now, "no".toByteArray())
        storage.add(".pending-3-new.png", "image/png", now, picture(90, 90))
        storage.add("new.png", "image/png", now - 20_000, shot)
        val p = phone().open(text, EditorInfo.IME_ACTION_SEND)
        until("not offered") { chip(p)?.picture != null }
        assertEquals("স্ক্রিনশট", chip(p)!!.words)
        assertEquals("nothing else is even opened", setOf("new.png"), storage.opened.toSet())
        save("chip-shot", p.panel)
        p.tapChip()
        assertNull("gone at once, so that nobody sends it twice", chip(p))
        until("given") { p.given.isNotEmpty() }
        assertEquals("image/png", p.given[0].description.getMimeType(0))
        assertTrue("as it was", shot.contentEquals(p.given()))
        // Sent once is enough, also in the next chat.
        p.open(text)
        rest()
        assertNull(chip(p))
        // The next one is another matter.
        storage.add("newer.png", "image/png", now, picture(200, 100))
        shadowOf(app.contentResolver).getContentObservers(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI).forEach { it.dispatchChange(false, null) }
        until("the new one is not offered while the keyboard is open") { chip(p)?.picture != null }
    }

    @Test fun oldScreenshotsAreNotEvenLookedFor() {
        val storage = Storage.on(app)
        Shots.allow(app, Storage.TREE)
        repeat(5) { storage.add("$it.png", "image/png", now - 3600_000 - it, picture(90, 90)) }
        val p = phone().open(text)
        rest()
        assertNull(chip(p))
        assertEquals("a folder of thousands is left alone", 0, storage.listed)
    }

    @Test fun neverWhereItWouldNotFitOrIsPrivate() {
        val storage = Storage.on(app)
        Shots.allow(app, Storage.TREE)
        storage.add("new.png", "image/png", now, picture(90, 90))
        for ((name, type, options, takes) in listOf(
            Quad("a field for words alone", text, EditorInfo.IME_ACTION_SEND, null),
            Quad("only GIFs", text, EditorInfo.IME_ACTION_SEND, arrayOf("image/gif")),
            Quad("incognito", text, incognito, chat),
            Quad("password", text or InputType.TYPE_TEXT_VARIATION_PASSWORD, EditorInfo.IME_ACTION_DONE, chat),
        )) {
            val p = phone(takes).open(type, options)
            rest()
            assertNull(name, chip(p))
            assertEquals(name, 0, storage.listed)
            assertEquals(name, 0, storage.opened.size)
        }
    }

    private data class Quad(val name: String, val type: Int, val options: Int, val takes: Array<String>?)

    /** Without the folder it is only known that one was taken, and the way to it is shown a few times. */
    @Test fun theWayThereIsShownWhenItIsWanted() {
        val folder = File(Environment.getExternalStorageDirectory(), "Pictures/Screenshots").apply { mkdirs() }
        folder.setLastModified(now - 3600_000)
        val quiet = phone().open(text)
        rest()
        assertNull("nothing was taken", chip(quiet))
        folder.setLastModified(now - 5_000)
        val p = phone().open(text)
        until("not said") { chip(p) != null }
        assertEquals("স্ক্রিনশট দেবেন?", chip(p)!!.words)
        assertNull(chip(p)!!.picture)
        save("chip-offer", p.panel)
        p.tapChip()
        val asked = shadowOf(app).nextStartedActivity
        assertEquals(ShotsActivity::class.java.name, asked.component!!.className)

        val page = Robolectric.buildActivity(ShotsActivity::class.java, asked).setup()
        save("shots-ask", page.get().window.decorView)
        press(page.get().window.decorView, "ফোল্ডারটি দেখিয়ে দিন")
        val ask = shadowOf(page.get()).nextStartedActivityForResult
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, ask.intent.action)
        @Suppress("DEPRECATION")
        assertTrue("${ask.intent.extras}", ask.intent.getParcelableExtra<Uri>("android.provider.extra.INITIAL_URI").toString().endsWith("primary%3APictures%2FScreenshots"))
        val storage = Storage.on(app)
        storage.add("new.png", "image/png", now - 4_000, picture())
        shadowOf(page.get()).receiveResult(ask.intent, Activity.RESULT_OK, Storage.ANSWER)
        assertTrue("back to the chat", page.get().isFinishing)
        assertTrue(Shots.isOn(app))
        p.open(text)
        until("the picture did not come") { chip(p)?.picture != null }

        val again = Robolectric.buildActivity(ShotsActivity::class.java).setup().get()
        save("shots-on", again.window.decorView)
        press(again.window.decorView, "বন্ধ করুন")
        assertFalse(Shots.isOn(app))
        assertEquals("given back", 0, app.contentResolver.persistedUriPermissions.size)
        p.open(text)
        rest()
        assertNull("who said no is not asked again", chip(p))
    }

    /** Whoever opens one of these from a chat is back in the chat afterwards, not on this app's front page. */
    @Test fun theWayBackLeadsToTheChat() {
        for (page in listOf(ShotsActivity::class.java, VoiceActivity::class.java, MakerActivity::class.java, BringActivity::class.java)) {
            assertTrue("$page", app.packageManager.getActivityInfo(ComponentName(app, page), 0).taskAffinity.isNullOrEmpty())
        }
    }

    private fun press(root: View, s: String) = find(root, s)!!.run { performClick() }

    private fun find(v: View, s: String): View? = when {
        v.contentDescription == s || v is TextView && v.text.toString() == s -> v
        v is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it), s) }
        else -> null
    }

    // ---- Copied pictures ----

    private fun copy(bytes: ByteArray, type: String = "image/png", at: Long = now, secret: Boolean = false) {
        val from = Uri.parse("content://gallery/${at}")
        shadowOf(app.contentResolver).registerInputStreamSupplier(from) { bytes.inputStream() }
        val clip = ClipData(ClipDescription("", arrayOf(type)), ClipData.Item(from))
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipStore.SENSITIVE, secret) }
        copied(clip, at)
    }

    @Test fun aCopiedPictureIsKeptAndGiven() {
        val p = phone().open(text, EditorInfo.IME_ACTION_SEND)
        val it = picture(600, 400, Bitmap.CompressFormat.JPEG)
        copy(it, "image/jpeg")
        until("not offered") { chip(p)?.picture != null }
        assertEquals("ছবি", chip(p)!!.words)
        save("chip-picture", p.panel)
        p.tapChip()
        until("given") { p.given.isNotEmpty() }
        assertEquals("image/jpeg", p.given[0].description.getMimeType(0))
        assertTrue("as it was", it.contentEquals(p.given()))
        assertNull(chip(p))
        // It is still in the clipboard, beside the texts.
        copied(ClipData.newPlainText("", "কাল সকাল ১০টায় আসবেন"))
        until("the text is offered") { chip(p)?.words == "কাল সকাল ১০টায় আসবেন" }
        p.service.openClips()
        rest()
        save("clips-pictures", p.panel)
        assertEquals(listOf(false, true), ClipStore.of(app).all.map { c -> c.picture != null })
        val file = ClipStore.of(app).run { file(all[1]) }
        assertTrue(file.exists())
        p.service.paste(ClipStore.of(app).all[1])
        until("given again") { p.given.size == 2 }
        // Gone with the entry.
        ClipStore.of(app).run { remove(all[1]) }
        until("the file stays behind") { !file.exists() }
    }

    @Test fun picturesThatAreNotKept() {
        val s = ClipStore.of(app)
        val files = { s.file(Clip("", 0, picture = "any")).parentFile!!.list().orEmpty().size }
        val p = phone().open(text)
        copy(picture(90, 90), secret = true)
        copy("not a picture".toByteArray())
        rest()
        assertEquals("secret, or no picture at all", 0, s.all.size)
        assertEquals(0, files())
        p.open(text, incognito)
        copy(picture(90, 90))
        rest()
        p.open(text)
        rest()
        assertEquals("copied in incognito", 0, s.all.size)
        prefs.clips = false
        copy(picture(90, 90))
        rest()
        assertEquals("switched off", 0, s.all.size)
        prefs.clips = true
        repeat(15) { copy(picture(40, 40), at = now + it); rest() }
        assertEquals("not without end", 12, s.all.size)
        until("those are gone from the disk") { files() == 12 }
        s.wipe()
        until("everything goes") { files() == 0 }
    }

    /** Where no picture can go the person chooses another app for it. */
    @Test fun aPictureInAFieldForWordsIsShared() {
        val p = phone(takes = null).open(text)
        copy(picture(90, 90))
        until("not kept") { ClipStore.of(app).all.size == 1 }
        rest()
        assertNull("it could not be put here", chip(p))
        p.service.paste(ClipStore.of(app).all[0])
        var sent: Intent? = null
        until("not shared") { sent = sent ?: shadowOf(app).nextStartedActivity; sent != null }
        assertEquals(Intent.ACTION_CHOOSER, sent!!.action)
    }

    /** Some phones copy every screenshot by themselves. */
    @Test fun theSamePictureIsOfferedOnce() {
        val storage = Storage.on(app)
        Shots.allow(app, Storage.TREE)
        val at = now - 10_000
        storage.add("new.png", "image/png", at, picture())
        val p = phone().open(text)
        copy(picture(), at = at + 1500)
        until("not kept") { ClipStore.of(app).all.size == 1 }
        until("not offered") { chip(p)?.words == "স্ক্রিনশট" }
        p.tapChip()
        until("given") { p.given.isNotEmpty() }
        rest()
        assertNull("offered a second time", chip(p))
        assertEquals(1, p.given.size)
    }

    /** Two different ones, a while apart: first the screenshot, then what was copied before it. */
    @Test fun aCopiedPictureWaitsBehindTheScreenshot() {
        val storage = Storage.on(app)
        Shots.allow(app, Storage.TREE)
        storage.add("new.png", "image/png", now - 5000, picture())
        val p = phone().open(text)
        copy(picture(90, 90), at = now - 60_000)
        until("not kept") { ClipStore.of(app).all.size == 1 }
        until("not offered") { chip(p)?.words == "স্ক্রিনশট" }
        p.tapChip()
        until("given") { p.given.size == 1 }
        until("the other one is gone") { chip(p)?.words == "ছবি" }
        p.tapChip()
        until("given") { p.given.size == 2 }
        rest()
        assertNull("offered a second time", chip(p))
    }

    /** What is taken after something was pasted is new, however soon after. */
    @Test fun aScreenshotRightAfterAPastedPicture() {
        val storage = Storage.on(app)
        Shots.allow(app, Storage.TREE)
        val p = phone().open(text)
        copy(picture(90, 90), at = now - 2000)
        until("not offered") { chip(p)?.words == "ছবি" }
        p.tapChip()
        until("given") { p.given.isNotEmpty() }
        // Android 11 tells a file's time in whole seconds, rounded down.
        val second = now / 1000
        until("no new second") { now / 1000 > second }
        storage.add("new.png", "image/png", now / 1000 * 1000, picture())
        shadowOf(app.contentResolver).getContentObservers(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI).forEach { it.dispatchChange(false, null) }
        until("taken for the one that was pasted") { chip(p)?.words == "স্ক্রিনশট" }
    }

    /** The line for a picture's words can hold no picture itself. It goes to the app, whose field it is. */
    @Test fun aPictureWhileWordsAreWritten() {
        val p = phone().open(text, EditorInfo.IME_ACTION_SEND).type("ami")
        p.service.writeWords(false)
        idle(400)
        assertFalse("its line could not be seen", find(p.tools(), "লেখা সম্পাদনা")!!.isEnabled)
        p.service.closeSheet()
        copy(picture(90, 90))
        until("not offered") { chip(p)?.picture != null }
        p.tapChip()
        until("given") { p.given.isNotEmpty() }
        assertNull("the line stays", p.panel.box)
        assertNull("another app was asked", shadowOf(app).nextStartedActivity)
        assertEquals("আমি", p.text)
    }

    // ---- The page of tools ----

    private fun Phone.tools(): ToolsView {
        service.openTools()
        idle(400)
        return panel.tools
    }

    private fun Phone.use(name: String) = tools().let { find(it, "$name, চালু আছে") ?: find(it, "$name, বন্ধ") ?: find(it, name) }!!.also { assertTrue(name, it.isEnabled) }.performClick().also { idle(400) }

    @Test fun everyToolDoesWhatItSays() {
        val p = phone().open(text)
        p.use("ক্লিপবোর্ড"); assertEquals(Panel.Layer.CLIPS, p.panel.front)
        p.use("লেখা সম্পাদনা"); assertEquals(Panel.Layer.EDIT, p.panel.front)
        p.use("GIF"); assertEquals(Drawer.Part.GIFS, p.panel.drawer.part)
        p.use("স্টিকার"); assertEquals(Drawer.Part.STICKERS, p.panel.drawer.part)
        p.use("থিম"); assertEquals(Panel.Layer.THEMES, p.panel.front)
        p.use("উচ্চতা"); assertEquals(Panel.Layer.SIZE, p.panel.front)
        val tall = p.panel.keys.usual
        p.use("সংখ্যার সারি")
        assertEquals(Panel.Layer.KEYS, p.panel.front)
        assertFalse(prefs.numberRow)
        p.panel.requestLayout(); idle(50)
        assertTrue("one row less at once", p.panel.keys.usual < tall && p.panel.keys.findKey { it.code == '1' } == null)
        p.use("সংখ্যার সারি")
        assertTrue(prefs.numberRow && p.panel.keys.findKey { it.code == '1' } != null)
        p.use("অটোকারেক্ট"); assertFalse(prefs.smart)
        p.use("অটোকারেক্ট"); assertTrue(prefs.smart)
        p.use("এক হাতে"); assertEquals(2, p.panel.keys.hand)
        p.service.hand(1)
        p.use("এক হাতে"); assertEquals(0, p.panel.keys.hand)
        p.use("এক হাতে"); assertEquals("the side it was last", 1, p.panel.keys.hand)
        for ((name, page) in mapOf("স্ক্রিনশট" to ShotsActivity::class.java, "সেটিংস" to MainActivity::class.java)) {
            p.use(name)
            assertEquals(page.name, shadowOf(app).nextStartedActivity.component!!.className)
        }
        p.service.hand(0)
    }

    @Test fun toolsThatMakeNoSenseHereAreDim() {
        val p = phone().open(text or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        for ((name, here) in listOf("লেখা সম্পাদনা" to false, "অটোকারেক্ট, চালু আছে" to false, "ভয়েস টাইপিং" to false, "ক্লিপবোর্ড" to true, "থিম" to true)) {
            assertEquals(name, here, find(p.tools(), name)!!.isEnabled)
        }
        save("tools-password", p.panel)
    }

    // ---- Beside the keys ----

    @Test fun threeButtonsBesideTheKeys() {
        val p = phone().open(text)
        p.service.hand(2)
        p.panel.requestLayout(); idle(50)
        save("hand-right", p.panel)
        val height = p.panel.height.toFloat()
        val strip = 46 * p.activity.resources.displayMetrics.density
        fun press(part: Float, right: Boolean) {
            val x = if (right) p.panel.width * .9f else p.panel.width * .1f
            val y = strip + (height - strip) * part
            p.touch(MotionEvent.ACTION_DOWN, x, y)
            save("hand-pressed", p.panel)
            p.touch(MotionEvent.ACTION_UP, x, y)
            idle(300)
        }
        press(.5f, right = false)
        assertEquals("to the other side", 1, prefs.hand)
        save("hand-left", p.panel)
        press(.85f, right = true)
        assertEquals("the height", Panel.Layer.SIZE, p.panel.front)
        p.service.closeSheet()
        press(.15f, right = true)
        assertEquals("both hands", 0, prefs.hand)
    }

    // ---- Pictures of all of it ----

    @Test fun picturesOfTools() {
        for ((name, size) in SIZES) {
            RuntimeEnvironment.setQualifiers("bn-$size")
            val p = phone().open(text, EditorInfo.IME_ACTION_SEND)
            p.tools()
            save("tools-$name", p.panel)
            p.use("লেখা সম্পাদনা")
            save("edit-$name", p.panel)
            p.service.closeSheet()
            save("keys-$name", p.panel)
        }
    }

    @Test fun picturesInOtherThemes() {
        for (theme in listOf(Themes.CALM[1], Themes.SCENES[1], Themes.LIGHTS[0], Themes.COLOURS[0])) {
            Themes.choose(app, theme)
            val p = phone().open(text, EditorInfo.IME_ACTION_SEND)
            save("worn-tools-${theme.id}", p.tools())
            p.use("লেখা সম্পাদনা")
            save("worn-edit-${theme.id}", p.panel)
            p.service.closeSheet()
            p.service.hand(1)
            copied(ClipData.newPlainText("", "কাল সকাল ১০টায় আসবেন"))
            p.panel.requestLayout()
            save("worn-hand-${theme.id}", p.panel)
            p.service.hand(0)
        }
    }

    private companion object {
        val SIZES = mapOf(
            "small" to "w360dp-h640dp-xhdpi", "large" to "w412dp-h915dp-xxhdpi", "tiny" to "w280dp-h653dp-xhdpi",
            "side" to "w640dp-h360dp-land-xhdpi",
        )
    }
}
