package com.obboy.keyboard

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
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
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = LARGE)
class ThemesTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Test fun everyThemeIsReadable() {
        val poor = (Themes.ALL + Themes.ALL.map { it.bare }).mapNotNull { p -> unreadable(p).ifEmpty { null }?.let { "${p.id}${if (p.key == 0) " bare" else ""}: $it" } }
        assertEquals("", poor.joinToString("\n"))
    }

    /** Whatever colours are chosen, even the same for everything. */
    @Test fun themesOfOnesOwnAreReadableToo() {
        val dice = Random(3)
        fun any() = 0xFF shl 24 or dice.nextInt(0x1000000)
        val poor = ArrayList<String>()
        repeat(60) {
            val r = Recipe(
                "own-$it", ground = any(), key = any(), solid = if (it % 3 == 0) dice.nextInt(256) else 255,
                side = if (it % 2 == 0) any() else 0, action = any(), ink = if (it % 4 == 0) any() else 0,
            )
            unreadable(r.palette).let { bad -> if (bad.isNotEmpty()) poor += "$r $bad" }
            unreadable(r.palette.bare).let { bad -> if (bad.isNotEmpty()) poor += "bare $r $bad" }
        }
        assertEquals("", poor.joinToString("\n"))
    }

    /** Photos at their worst: snow, night, and both side by side. */
    @Test fun lettersOnAPhotoAreReadable() {
        for ((name, low, high) in listOf(Triple("snow", 0xFFDDDDDD, 0xFFFFFFFF), Triple("night", 0xFF000000, 0xFF222222), Triple("both", 0xFF000000, 0xFFFFFFFF))) {
            val b = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
            for (x in 0 until 400 step 40) for (y in 0 until 400 step 40) {
                val color = (if ((x + y) / 40 % 2 == 0) low else high).toInt()
                for (i in 0 until 40) for (j in 0 until 40) b.setPixel(x + i, y + j, color)
            }
            val kept = Photos.keep(app, photo("$name.jpg", b))!!
            for ((solid, dim) in listOf(0 to 0, 70 to 90, 255 to 200)) {
                val r = Recipe("own", ground = kept.common, key = Color.BLACK, solid = solid, action = Color.RED, photo = kept.file, dim = dim, low = kept.low, high = kept.high)
                assertEquals("$name $solid $dim", "", unreadable(r.palette))
            }
        }
    }

    @Test fun aPhotoIsTurnedUprightAndMadeSmall() {
        val b = Bitmap.createBitmap(3000, 2000, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val uri = photo("side.jpg", b)
        ExifInterface(uri.path!!).run { setAttribute(ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() }
        val kept = Photos.load(Photos.keep(app, uri)!!.file, 2000)!!
        assertTrue("${kept.width} x ${kept.height}", kept.width in 900..1080 && kept.height == kept.width)
    }

    @Test fun aThemeIsMadeWornChangedAndRemoved() {
        val maker = Robolectric.buildActivity(MakerActivity::class.java).setup().get()
        click(maker, app.getString(R.string.maker_shape))
        click(maker, app.getString(R.string.save))
        assertTrue(maker.isFinishing)
        val made = Recipes.own(app).single()
        assertEquals("My theme 1", made.palette.title(app))
        assertEquals(made.id, Themes.current(app).id)
        assertTrue("the same object, so nothing is drawn anew for nothing", Themes.current(app) === Themes.current(app))
        Recipes.save(app, made.copy(action = Color.GREEN))
        assertEquals(Color.GREEN, Recipes.own(app).single().action)
        Recipes.remove(app, made.id)
        assertEquals("one that is gone falls back", if (made.palette.dark) "kohl" else "muslin", Themes.current(app).id)
    }

    @Test fun photosNoThemeUsesAreRemoved() {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val kept = Photos.keep(app, photo("a.jpg", b))!!
        val r = Recipe.COLOURS[0].copy(id = "own-1", name = 0, photo = kept.file)
        Recipes.save(app, r)
        assertTrue(kept.file.exists())
        Recipes.remove(app, "own-1")
        assertTrue(!kept.file.exists())
    }

    @Test fun picturesOfThePages() {
        val sunset = Bitmap.createBitmap(1200, 1200, Bitmap.Config.ARGB_8888)
        Brush(Canvas(sunset), 1200f, 1200f).run { Scene.KASH.paint(this) }
        val kept = Photos.keep(app, photo("kash.jpg", sunset))!!
        val own = Recipe.COLOURS[1].copy(id = "own-1", name = 0, label = "নদীর ধারে", photo = kept.file, low = kept.low, high = kept.high, solid = 70, side = 0, key = Shade.mix(kept.common, Color.BLACK, .8f))
        Recipes.save(app, own)
        for ((look, theme) in listOf("bn-notnight" to "kash", "en-night" to "river", "bn-night" to "joba")) {
            RuntimeEnvironment.setQualifiers("+$look")
            Themes.choose(app, Themes.ALL.first { it.id == theme })
            val page = Robolectric.buildActivity(ThemesActivity::class.java).setup().get()
            save("page-themes-$look", page.window.decorView)
        }
        RuntimeEnvironment.setQualifiers("+bn-night")
        for ((i, name) in listOf(R.string.maker_ground, R.string.maker_keys, R.string.maker_side, R.string.maker_shape).withIndex()) {
            val maker = Robolectric.buildActivity(MakerActivity::class.java, android.content.Intent().putExtra(MakerActivity.ID, if (i == 0) "own-1" else null)).setup().get()
            click(maker, maker.getString(name))
            save("page-maker-$i", maker.window.decorView)
        }
        val holder = Robolectric.buildActivity(Activity::class.java).setup().get()
        holder.setContentView(ColourPicker(holder, 0xFF12A594.toInt()))
        save("page-picker", holder.window.decorView)
    }

    private fun click(a: Activity, name: String) {
        fun find(v: View): View? = if (v is TextView && v.text.toString() == name && v.isClickable) v
        else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        find(a.window.decorView)!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun photo(name: String, b: Bitmap): Uri {
        val f = File(app.cacheDir, name)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return Uri.fromFile(f)
    }

    private fun save(name: String, v: View) {
        shadowOf(Looper.getMainLooper()).idle()
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        val dir = File(System.getProperty("shots")!!).apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun unreadable(p: Palette): String {
        val w = 720
        val h = 560
        val skin = Skin(p, 2f)
        skin.size(w, h, 92f, h.toFloat())
        val seen = HashMap<Skin.Surface?, IntArray>()
        for (s in Skin.Surface.entries + null) {
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            skin.ground(c)
            if (s != null) for (x in 0..9) for (y in 0..4) {
                skin.key(c, RectF(x * 72f + 6, 92 + y * 92f + 6, x * 72f + 66, 92 + y * 92f + 84), s)
            }
            seen[s] = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        }
        val poor = ArrayList<String>()
        fun check(what: String, color: Int, on: Skin.Surface?, least: Float) {
            val at = seen[on]!!
            // Where letters stand: all but the worst few points in a hundred of the middle of each key.
            val all = ArrayList<Float>()
            if (on == null) for (x in 20 until w step 7) for (y in 30..62 step 8) all += Shade.contrast(color, at[y * w + x])
            else for (x in 0..9) for (y in 0..4) for (dx in 16..56 step 8) for (dy in 18..74 step 8) {
                all += Shade.contrast(color, at[(92 + y * 92 + dy) * w + x * 72 + dx])
            }
            all.sort()
            val worst = all[all.size * 3 / 100]
            if (worst < least) poor += "$what %.1f".format(worst)
        }
        check("letters", p.ink, Skin.Surface.KEY, 5f)
        check("small signs", p.hint, Skin.Surface.KEY, 4.5f)
        check("quiet keys", p.quiet, Skin.Surface.QUIET, 4.5f)
        check("numbers", p.quiet, Skin.Surface.NUMBER, 4.5f)
        check("numbers' signs", p.numberHint, Skin.Surface.NUMBER, 4.5f)
        check("first suggestion", p.page.accent, null, 4.5f)
        check("suggestions", p.page.quiet, null, 4.5f)
        check("action", p.onAction, Skin.Surface.ACTION, 3.5f)
        if (Shade.contrast(p.onAction, p.action) < 4.5f) poor += "chosen"
        if (Shade.contrast(p.onPopup, p.popup) < 4.5f) poor += "popup"
        return poor.joinToString()
    }
}
