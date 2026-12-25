package com.obboy.keyboard

import android.os.Looper
import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The person's own layout in address bars too, and autocorrect that can be turned off from the keys. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xhdpi")
class EverywhereTest {
    private val prefs get() = Prefs(RuntimeEnvironment.getApplication())
    private val bar = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    private val mail = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
    private val password = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

    @Test fun aBrowsersAddressBarTakesAvro() {
        prefs.layout = Core.PHONETIC
        val r = Phone().open(bar).type("amra")
        keep("bar-avro", r.panel)
        assertEquals("আমরা ", r.type(" ").text)
        r.slide()
        assertTrue("a slide changes it: ${prefs.layout}", prefs.layout != Core.PHONETIC)
        prefs.layout = Core.ENGLISH
        r.open(bar)
        keep("bar-english", r.panel)
        assertEquals("addresses stay as typed", "teh ", r.type("teh ").text)
        assertTrue("with their keys", r.keys.findKey { it.code == '/' } != null)
    }

    @Test fun emailBeginsInEnglishAndCanBeChanged() {
        prefs.layout = Core.PHONETIC
        val r = Phone().open(mail)
        assertEquals("ami", r.type("ami").text)
        val slides = generateSequence { r.slide() }.take(3).count { r.keys.findKey { k -> k.kind == Kind.EMOJI } != null }
        assertTrue("Bangla came by", slides > 0)
        assertEquals("only for that field", Core.PHONETIC, prefs.layout)
        r.open(password)
        r.slide()
        assertEquals("never in a password", "ami", r.type("ami").text.trim())
        assertEquals(Core.PHONETIC, prefs.layout)
    }

    @Test fun autocorrectIsOneTapAway() {
        prefs.layout = Core.PHONETIC
        val r = Phone().open(InputType.TYPE_CLASS_TEXT)
        keep("auto-on", r.panel)
        assertEquals(true, r.keys.corrects)
        r.service.autocorrect()
        keep("auto-said", r.panel)
        assertFalse(prefs.smart)
        assertEquals("আম্রা ", r.type("amra ").text)
        r.settle()
        r.open(InputType.TYPE_CLASS_TEXT)
        repeat(8) { r.settle() }
        keep("auto-off", r.panel)
        r.service.autocorrect()
        assertEquals("আমরা ", r.type("amra ").text)
        prefs.layout = Core.ENGLISH
        assertEquals("the ", r.open(InputType.TYPE_CLASS_TEXT).type("teh ").text)
        r.service.autocorrect()
        assertEquals("teh ", r.open(InputType.TYPE_CLASS_TEXT).type("teh ").text)
        r.open(password)
        assertEquals("nothing to turn on or off", null, r.keys.corrects)
    }

    /** The finger is still on the eraser when the box closes under it. It must not go on erasing what the person wrote. */
    @Test fun erasingAnEmptySearchBoxLeavesTheTextAlone() {
        prefs.layout = Core.PHONETIC
        val r = Phone().open(InputType.TYPE_CLASS_TEXT).type("ami bhalo achi")
        val before = r.text
        r.service.searchEmoji()
        r.erase()
        r.settle()
        assertEquals("back at the emoji", Panel.Layer.DRAWER, r.panel.front)
        assertEquals(before, r.text)
    }

    private val phone = InputType.TYPE_CLASS_PHONE
    private val plain = InputType.TYPE_CLASS_TEXT

    /** A search box that asks for a number and takes a name: nobody may be stuck on the number pad. */
    @Test fun namesInANumberField() {
        prefs.layout = Core.PHONETIC
        val r = Phone().open(phone, EditorInfo.IME_ACTION_SEARCH).anything()
        keep("pad", r.panel)
        r.type("017 ")
        r.turn(Page.LETTERS)
        keep("pad-letters", r.panel)
        r.type("amra ").type("17")
        r.turn(Page.PAD).type("5+")
        assertEquals("017 আমরা 175+", r.text)
        r.turn(Page.SYMBOLS)
        keep("pad-symbols", r.panel)
        r.turn(Page.PAD).type("6").turn(Page.SYMBOLS).turn(Page.LETTERS)
        r.slide()
        assertEquals("the choice stays", Core.PROBHAT, prefs.layout)
        assertTrue(r.has(Page.PAD))
        // The next number field begins with numbers again, and leads to the same letters.
        r.open(phone)
        assertTrue(r.has(Page.LETTERS))
        r.turn(Page.LETTERS)
        assertEquals("ক", r.keys.findKey { it.code == 'k' }!!.label)
    }

    /** Android 16 cuts the line to the app while the phone turns, and then starts the field again with a new one. */
    @Test fun aNewLineToTheAppAfterThePhoneTurned() {
        prefs.layout = Core.PHONETIC
        val r = Phone().open(plain).type("am")
        r.mute = true
        r.rotate(false)
        assertTrue(r.offers.isEmpty())
        r.mute = false
        r.again()
        r.settle()
        assertTrue("the strip helps before the next letter", "am" in r.offers)
        assertEquals("আমি ", r.type("i ").text)
    }

    /** While the phone turns the app may not say what is in the field. It is asked once more. */
    @Test fun anAppThatIsBusyWhileThePhoneTurns() {
        prefs.layout = Core.PHONETIC
        for (newPage in listOf(false, true)) {
            // It answers again before the next letter, or only when that comes.
            for (soon in listOf(true, false)) {
                val r = Phone().open(plain).type("am")
                r.mute = true
                if (soon) android.os.Handler(Looper.getMainLooper()).postDelayed({ r.mute = false }, 100)
                r.rotate(newPage)
                if (soon) assertTrue("the strip helps", "আমি" in r.offers)
                r.mute = false
                assertEquals("$newPage $soon", "আমি ", r.type("i ").text)
                r.mute = true
                r.rotate(newPage).turn(Page.SYMBOLS)
                r.mute = false
                assertEquals("the page stays", "আমি ১২", r.type("12").text)
            }
            val r = Phone().open(phone).anything().turn(Page.LETTERS).type("am")
            r.mute = true
            r.rotate(newPage)
            r.mute = false
            // A letter can only be typed where there are letters.
            if (!newPage) assertEquals("আমি ", r.type("i ").text)
        }
    }

    /** The letters stay there while the person puts the keyboard away to see what was found, or turns the phone. */
    @Test fun aNameGoesOnInANumberField() {
        prefs.layout = Core.PHONETIC
        for (start in listOf<Phone.() -> Phone>({ reopen() }, { rotate(false) }, { rotate(true) })) {
            val r = Phone().open(phone, EditorInfo.IME_ACTION_SEARCH).anything().show()
            fun keys(s: String) = s.forEach { r.type(it.toString()).tell() }
            r.turn(Page.LETTERS)
            keys("am")
            r.start()
            assertTrue("numbers again", r.has(Page.PAD))
            keys("i ")
            r.start()
            keys("ki")
            assertEquals("আমি কি", r.text)
            r.turn(Page.PAD).start()
            assertTrue("and the numbers stay too", r.has(Page.LETTERS))
            r.turn(Page.LETTERS).open(phone)
            assertTrue("the next one begins with numbers", r.has(Page.LETTERS))
        }
        for (start in listOf<Phone.() -> Phone>({ reopen() }, { rotate(false) })) {
            val r = Phone().open(phone).turn(Page.LETTERS).start()
            assertTrue("nothing written yet", r.has(Page.PAD))
        }
    }

    /** The same for the language chosen in an e-mail field, and with a password there is nothing to choose. */
    @Test fun theLanguageOfAnEmailFieldStays() {
        prefs.layout = Core.PHONETIC
        for (start in listOf<Phone.() -> Phone>({ reopen() }, { rotate(false) }, { rotate(true) })) {
            val r = Phone().open(mail).show()
            repeat(3) { if (r.layout != Core.PHONETIC) r.slide() }
            "am".forEach { r.type(it.toString()).tell() }
            r.start()
            assertEquals(Core.PHONETIC, r.layout)
            assertEquals("আমি ", r.type("i ").text)
            r.open(mail)
            assertEquals("ami", r.type("ami").text)
        }
    }

    /** Every kind of number field has the way out, but not a PIN. */
    @Test fun everyNumberFieldLeadsToLetters() {
        val r = Phone()
        for (t in listOf(phone, InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_DATETIME)) {
            for (l in listOf(Core.PHONETIC, Core.PROBHAT, Core.ENGLISH)) {
                prefs.layout = l
                r.open(t).turn(Page.LETTERS).turn(Page.PAD).turn(Page.SYMBOLS).turn(Page.MORE).turn(Page.SYMBOLS).turn(Page.LETTERS)
                assertTrue(r.has(Page.PAD))
                assertEquals(l, prefs.layout)
            }
        }
        r.open(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        assertFalse(r.has(Page.LETTERS))
        r.type("12")
        assertEquals("12", r.text)
    }

    /** The app's own button turns the box from numbers into text and back. */
    @Test fun theAppTurnsTheFieldAround() {
        prefs.layout = Core.PHONETIC
        val r = Phone().open(phone)
        r.become(plain).type("amra ")
        assertEquals("আমরা ", r.text)
        r.become(phone)
        assertTrue(r.has(Page.LETTERS))
        r.turn(Page.LETTERS).become(phone)
        assertTrue("the same field keeps its letters", r.has(Page.PAD))
        // English was for the address. The message is still in Avro.
        r.become(mail).become(plain)
        assertEquals(Core.PHONETIC, prefs.layout)
        r.type("ami")
        assertTrue(r.text.endsWith("আমি"))
    }

    /** Some apps start the same field again after every letter. The symbols must not run away. */
    @Test fun theSamePageAfterARestart() {
        prefs.layout = Core.ENGLISH
        val r = Phone().open(plain).turn(Page.SYMBOLS)
        r.type("1").become(plain).type("2").become(plain).type("%")
        assertEquals("12%", r.text)
        r.become(mail)
        assertTrue("another kind of field begins with letters", r.has(Page.SYMBOLS))
        r.become(plain).turn(Page.SYMBOLS).open(plain)
        assertTrue("and so does another field", r.has(Page.SYMBOLS))
    }

    /** The box starts again after every letter, as Android does itself whenever an app sets the text anew. */
    private fun Phone.restless(told: Boolean = false) = apply {
        edit.addTextChangedListener(object : android.text.TextWatcher {
            private var mine = false
            private var cursor = 0
            private var from = 0
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                if (!mine) cursor = a + c
            }
            override fun afterTextChanged(s: android.text.Editable) {
                if (mine) return
                mine = true
                // In our own app the keyboard hears of the cursor while it is still writing.
                if (told) service.onUpdateSelection(from, from, cursor, cursor, -1, -1)
                from = cursor
                edit.setText(s.toString())
                cut()
                edit.setSelection(cursor)
                mine = false
                val to = cursor
                android.os.Handler(Looper.getMainLooper()).post {
                    // Android 11 tells of the cursor at the start and back again before it starts the field anew.
                    if (told) for ((a, b) in listOf(to to 0, 0 to to)) service.onUpdateSelection(a, a, b, b, -1, -1)
                    again()
                }
            }
        })
    }

    @Test fun avroWhereTheAppSetsTheTextAnew() = listOf(false, true).forEach { told ->
        prefs.layout = Core.PHONETIC
        val r = Phone().open(plain).restless(told)
        r.type("amar sonar ")
        assertEquals("আমার সোনার ", r.text)
        r.type("bangl")
        r.erase()
        r.type("la ")
        assertEquals("আমার সোনার বাংলা ", r.text)
        // Bringing back what was typed before a correction, in one change too.
        r.type("amra ")
        r.erase()
        assertEquals("আমার সোনার বাংলা আম্রা", r.text)
        repeat(4) { r.erase() }
        // The app empties the box while a word is still open, as after sending.
        r.type("ami")
        r.edit.setText("")
        r.settle()
        r.type("k ")
        assertEquals("ক ", r.text)
    }

    @Test fun capsLockStaysWhenTheAppStartsTheFieldAgain() {
        prefs.layout = Core.ENGLISH
        val r = Phone().open(plain)
        // Quick enough to be a double tap.
        repeat(2) { r.press(wait = false) { it.kind == Kind.SHIFT } }
        r.become(plain)
        r.press { it.code == 'o' }
        r.become(plain)
        r.press { it.code == 'k' }
        assertEquals("OK", r.text)
    }

    /** Enter in a box of one line that names no action: a new line would be lost there, and the app waits for the key. */
    @Test fun enterReachesTheApp() {
        prefs.layout = Core.ENGLISH
        val r = Phone().open(plain, EditorInfo.IME_ACTION_NONE)
        r.type("a")
        r.press { it.kind == Kind.ENTER }
        assertEquals("a", r.text)
        assertEquals(listOf("key 66"), r.sent)
        // Of many lines: a line.
        r.open(plain or InputType.TYPE_TEXT_FLAG_MULTI_LINE, EditorInfo.IME_ACTION_NONE).type("a")
        r.press { it.kind == Kind.ENTER }
        assertEquals("a\n", r.text)
        // An app may name an action of its own.
        r.open(plain)
        r.edit.setImeActionLabel("Go!", 77)
        r.become(plain)
        r.press { it.kind == Kind.ENTER }
        assertEquals("action 77", r.sent.last())
    }

    /** "No suggestions" is about dictionaries. Loose Avro still needs its words, but nothing is learnt or corrected in English. */
    @Test fun looseAvroWhereAnAppWantsNoSuggestions() {
        prefs.layout = Core.PHONETIC
        val quiet = plain or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        val r = Phone().open(quiet).type("amra taka ")
        assertEquals("আমরা টাকা ", r.text)
        prefs.layout = Core.ENGLISH
        r.open(quiet).type("teh ")
        assertEquals("teh ", r.text)
        assertEquals("nothing to switch", null, r.keys.corrects)
        r.open(bar)
        assertEquals("nor here", null, r.keys.corrects)
        r.slide()
        assertEquals("but here", true, r.keys.corrects)
        r.open(plain)
        assertEquals(true, r.keys.corrects)
    }

    /** Whatever is typed, a box that keeps starting again ends with the same text as a quiet one. */
    @Test fun aRestlessBoxGetsTheSameText() {
        for ((layout, letters) in listOf(Core.PHONETIC to "amrkonishbt.,", Core.PROBHAT to "amrkoiSh/.".lowercase(), Core.ENGLISH to "teohiandm.,")) {
            prefs.layout = layout
            val dice = java.util.Random(layout + 5L)
            val calm = Phone().open(plain)
            val restless = Phone().open(plain).restless(told = layout != Core.PROBHAT)
            repeat(60) {
                val n = dice.nextInt(letters.length + 6)
                val where = dice.nextInt(calm.text.length + 1)
                for (r in listOf(calm, restless)) when {
                    n < letters.length -> r.type(letters[n].toString())
                    n < letters.length + 3 -> r.type(" ")
                    n < letters.length + 5 -> r.erase()
                    else -> r.select(where, where)
                }
                assertEquals("$layout, step $it", calm.text, restless.text)
            }
        }
    }

    /** Every button in the strip has its own place, on the narrowest phone too. */
    @Test @Config(qualifiers = "w320dp-h533dp-xhdpi") fun theStripFitsANarrowPhone() {
        prefs.layout = Core.PHONETIC
        val r = Phone().open(plain)
        r.keys.hears = true
        r.keys.showSwitcher(true)
        r.settle()
        val at = r.keys.toolPlaces()
        assertTrue("$at", at.size >= 6)
        for ((a, b) in at.zipWithNext()) assertTrue("$at", b - a >= 80)
        assertTrue(at.first() >= 40 && at.last() <= r.keys.width - 40)
        keep("strip-narrow", r.panel)
    }

    /** The flick on a digit is for the digits the key itself does not write. */
    @Test fun theOtherKindOfDigit() {
        for ((digits, layout, other) in listOf(
            Triple(0, Core.PHONETIC, '1'), Triple(0, Core.ENGLISH, '১'),
            Triple(1, Core.ENGLISH, '1'), Triple(2, Core.PHONETIC, '১'), Triple(2, Core.PROBHAT, '১'),
        )) {
            prefs.digits = digits
            prefs.layout = layout
            val key = Phone().open(plain).keys.findKey { it.code == '1' }!!
            assertEquals("$digits $layout", other, key.up)
            assertEquals("$digits $layout", listOf(other.toString()), key.hold)
            assertTrue("$digits $layout", key.label != other.toString())
        }
    }

    /** Whatever a key can write in a password, by a tap, a flick or a hold. */
    @Test fun noBanglaInAPassword() {
        prefs.layout = Core.PHONETIC
        for (digits in 0..2) for (page in listOf(Page.LETTERS, Page.SYMBOLS, Page.MORE)) {
            for (k in Layouts.build(Core.ENGLISH, page, Core.PASSWORD, true, banglaDigits = digits == 1).flatten()) {
                val all = k.hold + listOfNotNull(k.upText) + k.up.toString() + k.code.toString()
                assertTrue("$page $all", all.none { w -> w.any { it in '\u0980'..'\u09ff' || it == '।' || it == '\u200c' || it == '\u200d' } })
            }
        }
    }

    /** The same over a selection, and after putting the cursor somewhere else. */
    @Test fun writingOverASelectionInARestlessBox() {
        prefs.layout = Core.PHONETIC
        val ends = listOf(false, true).map { restless ->
            val r = Phone().open(plain)
            if (restless) r.restless(told = true)
            r.type("amar sonar bangla ").select(0, 4).type("k").type("i ")
            val one = r.text
            r.select(one.length, one.length).type("ma").select(2, 2).type("o").erase()
            listOf(one, r.text)
        }
        assertTrue("${ends[0]}", ends[0][0].startsWith("কি"))
        assertEquals(ends[0], ends[1])
    }

    @Test fun aPasswordIsNeverRead() {
        prefs.layout = Core.PHONETIC
        for (type in listOf(password, InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)) {
            val r = Phone().open(type).type("12").select(1, 1).type("3").become(type).type("4").select(0, 2)
            r.erase()
            r.select(0, 0).type("5")
            assertEquals("$type ${r.text}", 0, r.read)
        }
    }

    /** Many phones turn their screen whenever they are tilted, also in the middle of a word. */
    @Test fun turningThePhoneDoesNotBreakTheWord() {
        prefs.layout = Core.PHONETIC
        for (newPage in listOf(false, true)) {
            val r = Phone().open(InputType.TYPE_CLASS_TEXT).type("ami am").rotate(newPage)
            assertTrue("new page $newPage: the strip still helps", "আমি" in r.offers)
            assertEquals("new page $newPage", "আমি আমি ", r.type("i ").text)
            assertEquals("corrected as always", "আমি আমি আমরা ", r.type("amr").rotate(newPage).type("a ").text)
            assertEquals("at once too", "আমি আমি আমরা আপনি ", r.type("apni").rotate(newPage).type(" ").text)
            r.type("ami").rotate(newPage).rotate(newPage).erase()
            assertEquals("the last letter typed is erased", "আমি আমি আমরা আপনি আম", r.text)
            r.rotate(newPage).select(4, 4)
            assertEquals("a word is over when the cursor leaves it", "আমি কআমি আমরা আপনি আম", r.type("k").text)
            // Without a word from the field nothing is guessed.
            for (silent in listOf<Phone.() -> Unit>({ mute = true }, { placeless = true })) {
                val q = Phone().apply(silent).open(InputType.TYPE_CLASS_TEXT).type("ami am").rotate(newPage)
                assertEquals("আমি আমই", q.type("i").text)
            }
        }
    }

    /** Android then tells once more how the field began, with all of the address selected. It no longer is. */
    @Test fun anAddressBarThatIsStartedAgain() {
        prefs.layout = Core.PHONETIC
        for (start in listOf<Phone.() -> Phone>({ rotate(false) }, { reopen() })) {
            val r = Phone().open(bar, selected = "example.org").show()
            fun keys(s: String) = s.forEach { r.type(it.toString()).tell() }
            fun erase() = r.erase().also { r.tell() }
            keys("amra")
            r.start()
            erase()
            assertEquals("the last letter goes", "আম্র", r.text)
            keys("a ")
            r.start()
            erase()
            assertEquals("the space goes, and no more", "আমরা", r.text)
            keys(" am")
            r.start()
            keys("i ")
            assertEquals("আমরা আমি ", r.text)
            r.edit.setSelection(0, 5)
            r.tell().start()
            erase()
            assertEquals("what is selected now goes", "আমি ", r.text)
        }
    }

    /** The same where the text is never read. */
    @Test fun aPasswordThatIsStartedAgain() {
        for (start in listOf<Phone.() -> Phone>({ rotate(false) }, { reopen() })) {
            val r = Phone().open(password, selected = "old one").show()
            "abc".forEach { r.type(it.toString()).tell() }
            r.start()
            r.erase()
            assertEquals("ab", r.tell().text)
            assertEquals("never read", 0, r.read)
        }
    }

    /** The keyboard is put away to see the page, and called back with a tap where the cursor is already. */
    @Test fun theKeyboardGoesAndComesBack() {
        prefs.layout = Core.PHONETIC
        val r = Phone().open(InputType.TYPE_CLASS_TEXT).show()
        fun keys(s: String) = s.forEach { r.type(it.toString()).tell() }
        keys("ami ")
        r.reopen()
        keys("ki")
        assertEquals("আমি কি", r.text)
        keys(" am")
        r.reopen()
        keys("i")
        assertEquals("আমি কি আমি", r.text)
    }

    /** Autocorrect turned on in the middle of a word counts for this word. */
    @Test fun autocorrectInTheMiddleOfAWord() {
        prefs.layout = Core.PHONETIC
        prefs.smart = false
        val r = Phone().open(InputType.TYPE_CLASS_TEXT).type("amra")
        for ((best, text) in listOf("আমরা" to "আমরা ", "আম্রা" to "আমরা আম্রা ")) {
            r.service.autocorrect()
            r.settle()
            assertEquals("the strip shows at once what the space will take", best, r.offers.first())
            assertEquals(text, r.type(" ").text)
            r.type("amra")
        }
    }

    /** Games and terminals may never say what is in the field. The cursor still ends a word. */
    @Test fun aFieldThatNeverAnswers() {
        prefs.layout = Core.PHONETIC
        val r = Phone().apply { mute = true }.open(plain).type("ami ").type("ka").select(0, 0).type("k ")
        assertEquals("ক আমি কা", r.text)
    }
}
