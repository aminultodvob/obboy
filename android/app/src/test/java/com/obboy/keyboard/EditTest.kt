package com.obboy.keyboard

import android.content.ClipboardManager
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Two classes, for a native library loads once per process. */
class EditTest : Editing()

@Config(sdk = [26])
class EditOnTheOldestAndroidTest : Editing()

/** The page that works on what is written, on a field that stands in an app. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "bn-w360dp-h640dp-xhdpi")
abstract class Editing {
    private val app get() = RuntimeEnvironment.getApplication()
    private val text = InputType.TYPE_CLASS_TEXT
    private val lines = text or InputType.TYPE_TEXT_FLAG_MULTI_LINE

    private fun page(words: String, type: Int = lines, at: Int = words.length): Phone {
        Prefs(app).layout = Core.PHONETIC
        val p = Phone().open(type).show()
        p.edit.setText(words)
        p.edit.setSelection(at)
        p.tell()
        p.service.use(ToolsView.Tool.EDIT)
        return p.tell()
    }

    private fun find(v: View, s: String): View? = when {
        v.isClickable && v.contentDescription?.startsWith(s) == true -> v
        v is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it), s) }
        else -> null
    }

    private fun Phone.press(vararg what: Int) = apply {
        for (w in what) {
            val v = find(panel.edit, app.getString(w))!!
            assertTrue(app.getString(w), v.isEnabled)
            v.performClick()
            tell()
        }
    }

    private val Phone.at get() = minOf(edit.selectionStart, edit.selectionEnd) to maxOf(edit.selectionStart, edit.selectionEnd)
    private val Phone.marked get() = at.let { (from, to) -> text.substring(from, to) }
    private val board get() = app.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()

    private val left = R.string.edit_left
    private val right = R.string.edit_right
    private val up = R.string.edit_up
    private val down = R.string.edit_down
    private val select = R.string.edit_select

    @Test fun letterByLetterAsTheyAreRead() {
        val p = page("আমি ক্ষমা চাই")
        val stops = List(8) { p.press(left).at.first }
        assertEquals("ই, চা, a gap, মা, ক্ষ, a gap, মি, আ", listOf(12, 10, 9, 7, 4, 3, 1, 0), stops)
        assertEquals("no further", 0 to 0, p.press(left).at)
        assertEquals(1 to 1, p.press(right).at)
        assertEquals("the text is as it was", "আমি ক্ষমা চাই", p.text)
    }

    @Test fun selectingCopyingAndPasting() {
        val p = page("আমি ক্ষমা চাই")
        assertFalse("nothing is selected", find(p.panel.edit, app.getString(R.string.edit_copy))!!.isEnabled)
        p.press(select, left, left)
        assertEquals("চাই", p.marked)
        assertEquals("ই", p.press(right).marked)
        assertEquals("ক্ষমা চাই", p.press(left, left, left, left).marked)
        p.press(R.string.edit_copy)
        assertEquals("ক্ষমা চাই", board)
        // The arrows only move again, first to the edge of what was selected.
        p.press(left)
        assertEquals(4 to 4, p.at)
        p.press(R.string.edit_start, R.string.edit_paste)
        assertEquals("ক্ষমা চাইআমি ক্ষমা চাই", p.text)
        p.press(R.string.edit_all)
        assertEquals(p.text, p.marked)
        p.press(R.string.edit_cut)
        assertEquals("", p.text)
        assertEquals("ক্ষমা চাইআমি ক্ষমা চাই", board)
        p.press(R.string.edit_paste)
        assertEquals("ক্ষমা চাইআমি ক্ষমা চাই", p.text)
    }

    @Test fun fromTheMiddleToEitherEnd() {
        val p = page("এক দুই তিন", at = 3)
        assertEquals("দুই তিন", p.press(select, R.string.edit_end).marked)
        assertEquals("over the place where it began", "এক ", p.press(R.string.edit_start).marked)

        assertEquals("the arrow lets go", 0, p.press(select, up).at.first)
    }

    /** Lines of the app's own, and those that broke because the field is narrow. */
    @Test fun upAndDown() {
        val long = "এক দুই তিন চার পাঁচ ছয় সাত আট নয় দশ এগারো বারো তেরো চৌদ্দ পনেরো ষোলো সতেরো আঠারো উনিশ বিশ একুশ বাইশ"
        val words = "প্রথম লাইনে কিছু লেখা আছে\n$long\nশেষ লাইনেও বেশ কিছু লেখা আছে"
        val p = page(words)
        fun line() = p.edit.layout.getLineForOffset(p.edit.selectionEnd)
        val last = p.edit.layout.lineCount - 1
        assertTrue("the long one is broken: $last", last > 2)
        assertEquals(last, line())
        for (n in last - 1 downTo 0) assertEquals("up to $n", n, p.press(up).run { line() })
        p.press(up, up)
        assertEquals("the very start", 0 to 0, p.at)
        for (n in 1..last) assertEquals("down to $n", n, p.press(down).run { line() })
        p.press(down, down, down)
        assertEquals("the very end", words.length to words.length, p.at)
        assertTrue("and never to the app's next field", p.edit.isFocused)
        assertEquals(words, p.text)
    }

    @Test fun selectingLineByLine() {
        val words = "প্রথম লাইনে কিছু লেখা আছে\nদ্বিতীয় লাইনে আরও কিছু\nশেষ লাইনেও বেশ কিছু লেখা আছে"
        val p = page(words, at = words.indexOf("আরও"))
        p.press(select, down)
        assertEquals(words.indexOf("আরও"), p.at.first)
        assertTrue("${p.at}", p.at.second > words.indexOf("শেষ"))
        p.press(up, up)
        assertEquals("back over where it began", words.indexOf("আরও"), p.at.second)
        assertTrue("${p.at}", p.at.first < words.indexOf('\n'))
        p.press(R.string.edit_all, down)
        assertTrue(p.edit.isFocused)
        assertEquals("all of it", words, p.press(select, R.string.edit_all).marked)
        p.press(down)
        assertEquals("lets go at the end", words.length to words.length, p.at)
        assertTrue(p.edit.isFocused)
    }

    /** What is being written is finished, and typing goes on where the cursor is then. */
    @Test fun inTheMiddleOfAWord() {
        Prefs(app).layout = Core.PHONETIC
        val p = Phone().open(lines).show().type("ami bangla")
        p.tell()
        p.service.use(ToolsView.Tool.EDIT)
        p.press(left, left)
        assertEquals("আমি বাংলা", p.text)
        p.service.closeSheet()
        p.type("k ")
        assertEquals("আমি বাক ংলা".length, p.text.length)
    }

    @Test fun aFieldThatIsNoText() {
        val p = Phone().open(InputType.TYPE_NULL)
        p.service.use(ToolsView.Tool.EDIT)
        for (w in listOf(left, right, up, down)) find(p.panel.edit, app.getString(w))!!.performClick()
        assertEquals(listOf("key 21", "key 22", "key 19", "key 20"), p.sent)
    }
}
