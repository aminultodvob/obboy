package com.obboy.keyboard

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The pictures for Google Play, drawn by the app's own code with nothing added. 1080 by 2160:
 * Play takes no picture more than twice as tall as it is wide.
 */
@RunWith(RobolectricTestRunner::class)
class StoreTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Test @Config(qualifiers = "bn-w360dp-h720dp-xxhdpi") fun bangla() = pictures("bn")
    @Test @Config(qualifiers = "en-w360dp-h720dp-xxhdpi") fun english() = pictures("en")

    /** The icon as a round launcher cuts it, to look at. */
    @Test fun icon() {
        val icon = app.getDrawable(R.mipmap.icon) as android.graphics.drawable.AdaptiveIconDrawable
        val b = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.clipPath(android.graphics.Path().apply { addCircle(216f, 216f, 216f, android.graphics.Path.Direction.CW) })
        for (d in listOf(icon.background, icon.foreground)) d.apply { setBounds(-108, -108, 540, 540) }.draw(c)
        File(System.getProperty("shots")!!, "icon.png").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun pictures(name: String) {
        val service = "com.obboy.keyboard.ObboyService"
        shadowOf(app.getSystemService(InputMethodManager::class.java)).setEnabledInputMethodInfoList(listOf(InputMethodInfo(app.packageName, service, "Obboy", null)))
        Settings.Secure.putString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD, "${app.packageName}/$service")
        Prefs(app).welcome = Prefs.DONE

        wear("muslin")
        picture("$name-1-type", page("আজ আকাশটা খুব সুন্দর।\nবিকেলে সবাই মিলে নদীর ধারে "), keyboard(Core.PHONETIC, listOf("বেড়াতে", "বেড়াতেই", "berate")))
        wear("kohl")
        picture("$name-2-probhat", page("প্রভাতে যাঁরা লেখেন,\nতাঁদের প্রতিটি অক্ষর আছে আগের "), keyboard(Core.PROBHAT, listOf("জায়গায়", "মতো", "মতোই")))
        wear("still_night")
        val word = page("আজকের পাঠ:\nবাংলা ভাষার শি")
        picture("$name-3-joined", word, keyboard(Core.PHONETIC, listOf("শিক্ষা", "শিখি", "শি"), hold = 'k'))
        wear("muslin")
        picture("$name-4-themes", start(ThemesActivity::class.java))
        picture("$name-5-stickers", page("কাল ঈদ! দাদুবাড়ি যাচ্ছি, সকালেই রওনা। "), panel { openDrawer(Drawer.Part.STICKERS) })
        wear("sal")
        picture("$name-6-emoji", page("শুভ সকাল! আজ ছুটির দিন "), panel { openDrawer(Drawer.Part.EMOJI) })
        wear("mist")
        listOf("https://bn.wikipedia.org", "বাসা ১২, রোড ৫, ধানমন্ডি, ঢাকা", "বিকেল ৪টায় দেখা হবে, লাইব্রেরির সামনে।").forEachIndexed { i, s ->
            ClipStore.of(app).add(ClipData.newPlainText("", s))
            idle(60L * i)
        }
        picture("$name-7-clipboard", page("চলে এসো। ঠিকানা: "), panel { show(Panel.Layer.CLIPS) })
        wear("muslin")
        picture("$name-8-privacy", start(PrivacyActivity::class.java))
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    private fun wear(id: String) = Themes.choose(app, Themes.ALL.first { it.id == id })

    private fun start(page: Class<out Activity>): Activity = Robolectric.buildActivity(page).setup().get()

    /** Something being written, in whatever app. */
    private fun page(text: String): Activity = Robolectric.buildActivity(Activity::class.java).setup().get().apply {
        val p = Themes.current(this).page
        setContentView(EditText(this).apply {
            background = Skin(p.wall, resources.displayMetrics.density).drawable()
            gravity = android.view.Gravity.TOP
            val d = resources.displayMetrics.density.toInt()
            setPadding(24 * d, 40 * d, 24 * d, 0)
            setLineSpacing(0f, 1.2f)
            textSize = 25f
            typeface = Fonts.page(context, 500)
            setTextColor(p.ink)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setText(text)
            requestFocus()
            setSelection(text.length)
        }, android.view.ViewGroup.LayoutParams(-1, -1))
    }

    private fun keyboard(layout: Int, words: List<String>, hold: Char? = null): (Activity) -> View = { a ->
        KeyboardView(a, Core().apply { layout(layout) }, Rig0, Themes.current(a)).apply {
            slides = true
            hears = true
            startField(layout, Core.TEXT, KeyboardView.Action.SEND, false)
            update(layout, false, words, false)
            // Holding a key needs a window.
            Robolectric.buildActivity(Activity::class.java).setup().get().setContentView(this)
            lay(this, a)
            if (hold != null) {
                val b = findKey { it.code == hold }!!.box
                val e = android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_DOWN, b.centerX(), b.centerY(), 0)
                dispatchTouchEvent(e)
                idle(500)
            }
        }
    }

    private fun panel(open: Panel.() -> Unit): (Activity) -> View = { a ->
        EmojiStore.load { }
        for (i in 0..500) if (EmojiStore.groups.isEmpty()) { Thread.sleep(20); idle(0) }
        Panel(a, ClipStore.of(a), NoHost) { KeyboardView(a, Core(), Rig0, it) }.apply {
            keys.startField(Core.PHONETIC, Core.TEXT, KeyboardView.Action.SEND, false)
            lay(this, a)
            open()
            idle(500)
            lay(this, a)
            // Pictures are made one by one, on other threads, once they are to be seen.
            val nowhere = Canvas(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888))
            repeat(40) {
                draw(nowhere)
                Thread.sleep(20)
                idle(30)
            }
        }
    }

    private fun lay(v: View, a: Activity) {
        v.measure(View.MeasureSpec.makeMeasureSpec(a.window.decorView.width, View.MeasureSpec.EXACTLY), 0)
        v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        idle(0)
    }

    private fun picture(name: String, a: Activity, below: ((Activity) -> View)? = null) {
        idle(0)
        val v = a.window.decorView
        val (w, h) = v.width to v.height
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val keys = below?.invoke(a)
        if (keys != null) {
            val top = h - keys.height
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(top, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, w, top)
            v.draw(c)
            c.translate(0f, top.toFloat())
            keys.draw(c)
        } else v.draw(c)
        b.setHasAlpha(false)
        val f = File(System.getProperty("shots")!!, "store-$name.png").apply { parentFile!!.mkdirs() }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
