package com.obboy.keyboard

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.text.style.ImageSpan
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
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
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit

/** GIFs and stickers, from the page they stand on into the app that takes them. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "bn-w360dp-h640dp-xhdpi")
class PicturesTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val text = InputType.TYPE_CLASS_TEXT
    private val incognito = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
    private val whatsapp = arrayOf("image/webp.wasticker", "image/gif", "image/png", "image/jpeg")

    @After fun forget() = Pictures.forget(app)

    private fun phone(takes: Array<String>? = whatsapp) = Phone().also { it.takes = takes; Prefs(app).layout = Core.PHONETIC }
    private fun idle(ms: Long = 0) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    /** Draws as a phone would until everything has come to rest. */
    private fun look(v: View): Bitmap {
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        repeat(12) {
            v.computeScroll()
            v.draw(Canvas(b))
            Thread.sleep(25)
            idle(30)
        }
        return b
    }

    private fun save(name: String, v: View) = keep(name, look(v))

    private fun tap(v: View, at: Pair<Float, Float>) {
        for (a in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val t = SystemClock.uptimeMillis()
            MotionEvent.obtain(t, t, a, at.first, at.second, 0).let { v.dispatchTouchEvent(it); it.recycle() }
        }
        idle(1)
    }

    /** Until the picture is made, and [done]. */
    private fun until(what: String, done: () -> Boolean) {
        for (i in 0..600) {
            if (done()) return
            Thread.sleep(20)
            idle(1)
        }
        fail(what)
    }

    private fun Phone.page(moving: Boolean): PictureView {
        panel.openDrawer(if (moving) Drawer.Part.GIFS else Drawer.Part.STICKERS)
        idle(400)
        return if (moving) panel.drawer.gifs else panel.drawer.stickers
    }

    private fun Phone.read(i: Int = 0) = provider.openFile(given[i].contentUri, "r").use { File("/proc/self/fd/${it.fd}").readBytes() }
    private val provider get() = Robolectric.buildContentProvider(PictureProvider::class.java).create("com.obboy.keyboard.pictures").get()

    @Test fun aGifGoesIntoTheChat() {
        val p = phone().open(text, EditorInfo.IME_ACTION_SEND).type("bhalo")
        val page = p.page(true)
        tap(page, page.place { it is Piece && it.look == "gold" }!!)
        until("a GIF was given") { p.given.isNotEmpty() }
        assertEquals("image/gif", p.given[0].description.getMimeType(0))
        assertEquals("GIF89a", String(p.read(), 0, 6))
        assertEquals("what was written stays", "ভাল", p.text.take(3))
        // It is the first of those used last, when the page is opened again.
        assertEquals(Piece("gold", p.text), Pictures.recent(app, true).single())
        assertEquals(emptyList<Thing>(), Pictures.recent(app, false))
    }

    @Test fun aStickerIsWhatWhatsAppAsksFor() {
        val p = phone().open(text)
        val page = p.page(false)
        tap(page, page.place { it is Piece && it.look == "hug" }!!)
        until("a sticker was given") { p.given.isNotEmpty() }
        assertEquals("image/webp.wasticker", p.given[0].description.getMimeType(0))
        val file = p.read()
        assertTrue("${file.size} bytes", file.size <= 100 * 1024)
        val b = BitmapFactory.decodeByteArray(file, 0, file.size)
        assertEquals(512 to 512, b.width to b.height)
        assertEquals("nothing behind it", 0, Color.alpha(b.getPixel(3, 3)))
        assertEquals("image/webp", provider.getType(p.given[0].contentUri))
    }

    @Test fun eachAppGetsWhatItTakes() {
        fun type(moving: Boolean, vararg field: String) = Pictures.type(arrayOf(*field), moving)
        assertEquals("image/gif", type(true, "image/*"))
        assertEquals("image/gif", type(true, "image/png", "image/gif"))
        assertNull(type(true, "image/png", "image/webp.wasticker"))
        assertEquals("image/webp.wasticker", type(false, "image/gif", "image/webp.wasticker"))
        assertEquals("another app has never heard of WhatsApp's own kind", "image/webp", type(false, "image/*"))
        assertEquals("image/webp", type(false, "*/*"))
        assertEquals("image/png", type(false, "image/png", "image/gif"))
        assertNull(type(false, "image/gif"))
        assertNull(type(false))
        assertNull(Pictures.type(null, true))
    }

    /** The app's own box to try the keyboard in is a small chat. */
    @Test fun theBoxInTheAppShowsWhatComes() {
        val p = phone().open(text)
        val page = p.page(false)
        tap(page, page.place { it is Piece && it.look == "hug" }!!)
        until("a sticker was given") { p.given.isNotEmpty() }
        provider
        Prefs(app).welcome = Prefs.DONE
        fun box() = Robolectric.buildActivity(MainActivity::class.java).setup().get().findViewById<EditText>(R.id.try_here)
        val box = box()
        box.setText("আমার ")
        box.setSelection(box.length())
        val info = EditorInfo()
        val line = box.onCreateInputConnection(info)!!
        assertEquals("image/webp", Pictures.type(info.contentMimeTypes, false))
        assertTrue(line.commitContent(p.given[0], 0, null))
        until("nothing came") { TryBox.PICTURE in box.text }
        val picture = box.text.getSpans(0, box.length(), ImageSpan::class.java).single().drawable.bounds
        assertEquals("a few lines high", 192 to 192, picture.width() to picture.height())
        save("try-box", box.rootView)
        // The words are still there after a turn of the phone, and nothing stands for a picture that is not.
        val turned = box()
        turned.onRestoreInstanceState(box.onSaveInstanceState())
        assertEquals("আমার ", "${turned.text}")
        line.deleteSurroundingText(1, 0)
        assertEquals("আমার ", "${box.text}")
        assertEquals(0, box.text.getSpans(0, box.length(), ImageSpan::class.java).size)
    }

    /** A search box, say. Another app can still have the picture. */
    @Test fun whereNoPictureFitsItIsShared() {
        val p = phone(null).open(text)
        val page = p.page(true)
        assertFalse(p.service.takesPictures(true))
        save("gifs-shared", p.panel)
        tap(page, page.place { it is Piece && it.look == "salam" }!!)
        var next: Intent? = null
        until("a list of apps") { shadowOf(app).nextStartedActivity?.also { next = it } != null }
        assertEquals(Intent.ACTION_CHOOSER, next!!.action)
        @Suppress("DEPRECATION")
        val send = next!!.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals("image/gif", send.type)
        @Suppress("DEPRECATION")
        val uri = send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        assertEquals("the other app may read it", uri, send.clipData!!.getItemAt(0).uri)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertTrue(p.given.isEmpty())
    }

    @Test fun theWordsInTheFieldComeFirst() {
        val p = phone().open(text).type("ami asi")
        val page = p.page(true)
        val mine = page.place { it is Piece && it.words == "আমি আসি" }
        assertTrue("in sight at once", mine != null)
        save("gifs-own-words", p.panel)
        assertTrue("the rest is not far", page.place { it == Door.MORE } != null)
        tap(page, page.place { it == Door.MORE }!!)
        assertNull("all looks now", page.place { it == Door.MORE })
        // Too long for a picture, or none of our business.
        p.open(text)
        p.edit.setText("অনেক লম্বা একটা কথা ".repeat(4))
        p.select(p.edit.length(), p.edit.length())
        assertEquals("", p.service.wordsHere())
        p.open(text, incognito).type("gopon")
        assertEquals("", p.service.wordsHere())
        p.open(text or InputType.TYPE_TEXT_VARIATION_PASSWORD).type("secret")
        assertEquals("", p.service.wordsHere())
    }

    @Test fun wordsAreWrittenInALineOfTheirOwn() {
        val p = phone().open(text).type("tumi")
        val before = p.panel.measuredHeight
        var page = p.page(true)
        tap(page, page.leadPlace())
        p.settle()
        assertEquals(Panel.Layer.KEYS, p.panel.front)
        save("words-empty", p.panel)
        assertTrue("there is room for the line", p.panel.measuredHeight > before)
        // The same smart typing as anywhere else.
        p.type("amra asbo")
        save("words-written", p.panel)
        assertEquals("the app's text is left alone", "তুমি", p.text)
        assertEquals("আমরা আসব", p.panel.box!!.words)
        p.press { it.kind == Kind.ENTER }
        idle(400)
        assertNull("the line is gone", p.panel.box)
        assertEquals(before, p.panel.measuredHeight)
        page = p.panel.drawer.gifs
        assertTrue(page.place { it is Piece && it.words == "আমরা আসব" } != null)
        save("words-gifs", p.panel)
        // The other tab has them too.
        p.panel.drawer.run { val f = javaClass.getDeclaredMethod("turn", Drawer.Part::class.java); f.isAccessible = true; f.invoke(this, Drawer.Part.STICKERS) }
        idle(400)
        assertTrue(p.panel.drawer.stickers.place { it is Piece && it.words == "আমরা আসব" } != null)
        save("words-stickers", p.panel)
        // And back in the app one goes on where one was.
        p.panel.show(Panel.Layer.KEYS)
        assertEquals("তুমি আমার ", p.type(" amar ").text)
    }

    @Test fun leavingTheLineChangesNothing() {
        val p = phone().open(text).type("ami")
        p.service.writeWords(false)
        p.settle()
        p.type("x")
        p.erase()
        p.erase()
        idle(400)
        assertNull("an empty line erased is a line left", p.panel.box)
        assertEquals(Drawer.Part.STICKERS, p.panel.drawer.part)
        assertEquals("আমি", p.text)
        // Another field takes the keys: the line goes with the old one.
        p.service.writeWords(true)
        p.type("kot")
        p.open(text)
        assertNull(p.panel.box)
        assertEquals("আমি", p.type("ami").text)
    }

    /** Whole pages can be copied, and cats walk over phones. */
    @Test fun noMoreWordsThanCanBeRead() {
        val p = phone().open(text)
        p.service.writeWords(true)
        p.settle()
        repeat(40) { p.type("amra ") }
        assertTrue(p.panel.box!!.words.length in 60..WordBox.MOST)
        p.service.leaveWords()
        p.service.writeWords(true)
        p.settle()
        p.service.paste(Clip("ক্ষমা\nচাই ".repeat(9000), 0))
        p.service.paste(Clip("ক্ষমা\nচাই ".repeat(9000), 0))
        val words = p.panel.box!!.words
        assertTrue("${words.length}", words.length in 60..WordBox.MOST)
        assertTrue("no letter is cut in two: $words", words.split(' ').all { it in setOf("ক্ষমা", "চাই", "ক্ষ", "চা") })
        p.press { it.kind == Kind.ENTER }
        idle(400)
        assertTrue(p.panel.drawer.gifs.place { it is Piece && it.words == words } != null)
        val began = System.nanoTime()
        p.panel.drawer.gifs.draw(Canvas(Bitmap.createBitmap(720, 600, Bitmap.Config.ARGB_8888)))
        assertTrue("it takes too long to set them", System.nanoTime() - began < 3_000_000_000)
    }

    @Test fun nothingOfAPrivateFieldIsKept() {
        val p = phone().open(text, incognito)
        val page = p.page(false)
        tap(page, page.place { it is Piece && it.look == "hug" }!!)
        until("a sticker was given") { p.given.isNotEmpty() }
        idle(50)
        assertEquals(emptyList<Thing>(), Pictures.recent(app, false))
        p.service.writeWords(true)
        assertTrue("nothing is learnt from the line either", Fields.isPrivate(p.panel.box!!.info(true)))
    }

    @Test fun picturesFromThePhone() {
        val dir = File(app.cacheDir, "test").apply { mkdirs() }
        val gif = File(dir, "a.gif").apply { outputStream().use { Painter(Art(app)).gif(Piece("okay", "হ্যাঁ"), it) } }
        val photo = File(dir, "b.jpg").apply { outputStream().use { o ->
            Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(20, 120, 200)) }.compress(Bitmap.CompressFormat.JPEG, 90, o)
        } }
        fun bring(f: File, moving: Boolean): Int {
            var n = -1
            Pictures.bring(app, listOf(Uri.fromFile(f)), moving) { n = it }
            until("brought") { n >= 0 }
            return n
        }
        assertEquals(1, bring(gif, true))
        assertEquals("a photo is no GIF", 0, bring(photo, true))
        assertEquals(1, bring(photo, false))
        assertEquals(1 to 1, Pictures.brought(app, true).size to Pictures.brought(app, false).size)

        val p = phone().open(text)
        val page = p.page(false)
        save("stickers-brought", p.panel)
        tap(page, page.place { it is Own }!!)
        until("the photo was given") { p.given.isNotEmpty() }
        val file = p.read()
        val b = BitmapFactory.decodeByteArray(file, 0, file.size)
        assertEquals(512 to 512, b.width to b.height)
        assertEquals("round corners", 0, Color.alpha(b.getPixel(2, 2)))
        val gifs = p.page(true)
        save("gifs-brought", p.panel)
        tap(gifs, gifs.place { it is Own }!!)
        until("the GIF was given") { p.given.size == 2 }
        assertEquals("as it was", gif.length(), p.read(1).size.toLong())
        // Gone for good, also from those used last.
        idle(50)
        assertEquals(1, Pictures.recent(app, true).size)
        Pictures.remove(app, Pictures.brought(app, true).single())
        assertEquals(0, Pictures.recent(app, true).size)
        Pictures.forget(app)
        assertEquals(0, Pictures.brought(app, false).size)
    }

    @Test fun nobodyReadsAnythingElse() {
        val all = provider
        File(app.cacheDir, "secret.gif").writeText("no")
        Pictures.folder(app).mkdirs()
        File(Pictures.folder(app), "obboy-7.gif").writeText("GIF89a")
        val base = "content://com.obboy.keyboard.pictures/"
        assertEquals("image/gif", all.getType(Uri.parse(base + "obboy-7.gif")))
        all.openFile(Uri.parse(base + "obboy-7.gif"), "r").close()
        for (bad in listOf("..%2Fsecret.gif", "../secret.gif", "secret.gif", "x/obboy-7.gif", "obboy-8.gif", "obboy-7.gif%2F..%2F..%2Fsecret.gif", "")) {
            try {
                all.openFile(Uri.parse(base + bad), "r")
                fail("could read $bad")
            } catch (_: FileNotFoundException) { }
        }
        try {
            all.openFile(Uri.parse(base + "obboy-7.gif"), "rw")
            fail("could write")
        } catch (_: FileNotFoundException) { }
    }

    @Test fun pagesLookRight() {
        for ((name, size) in mapOf("small" to "w360dp-h640dp-xhdpi", "large" to "w412dp-h915dp-xxhdpi", "side" to "w640dp-h360dp-land-xhdpi")) {
            RuntimeEnvironment.setQualifiers("bn-$size")
            val p = phone().open(text)
            for (moving in listOf(true, false)) {
                p.page(moving)
                save("${if (moving) "gifs" else "stickers"}-$name", p.panel)
            }
        }
    }
}
