package com.obboy.keyboard

import android.graphics.RectF

enum class Kind { CHAR, SHIFT, BACKSPACE, SPACE, ENTER, EMOJI, LANGUAGE, PAGE, GAP }

enum class Page { LETTERS, SYMBOLS, MORE }

/**
 * One key. [code] and [up] name keys on a computer keyboard; the core decides what they write.
 * [literal] skips the layout: the key writes exactly what it shows.
 */
class Key(
    val kind: Kind,
    val weight: Float = 1f,
    val code: Char = '\u0000',
    val up: Char = '\u0000',
    val literal: Boolean = false,
    val upLiteral: Boolean = literal,
    /** Shift swaps [code] and [up]. False for punctuation that only shares a key. */
    val shifts: Boolean = false,
    /** What holding it offers, before the conjuncts of its letter. */
    val hold: List<String> = emptyList(),
    /** How many lines [hold] fills. */
    val lines: Int = 1,
    val page: Page = Page.LETTERS,
) {
    var label = ""
    var hint = ""
    /** What is drawn. */
    val box = RectF()
    /** What answers to touch: no gaps between neighbours. */
    val hit = RectF()
}

object Layouts {
    private val ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    private val SHIFTED = mapOf('[' to '{', ']' to '}')

    /** Holding a letter types the symbol that phone keyboards in Bangladesh have taught people to expect. */
    val HELD = "q৳w%e_r;t<y>u+i=o[p]a@s#d&f*g-h!j?k(l)z\"b'n:m/".chunked(2).associate { it[0] to it.substring(1) }

    /** Holding the full stop: two lines of punctuation, the comma under the finger. */
    private val STOPS = "&%+\"-:'@;/()#!,?".map { it.toString() }

    /** In Bangla the key writes a dari, so the dot itself is here too. */
    private val BANGLA_STOPS = listOf(".") + STOPS.take(8) + "ঃ" + STOPS.drop(8)

    private fun page(p: Page, w: Float) = Key(Kind.PAGE, w, page = p)
    private fun letter(c: Char, w: Float = 1f, first: String? = null) =
        Key(Kind.CHAR, w, c, SHIFTED[c] ?: c.uppercaseChar(), shifts = true, hold = listOfNotNull(first, HELD[c].takeIf { c.isLetter() }))
    private fun plain(c: Char, w: Float = 1f) = Key(Kind.CHAR, w, code = c, literal = true)
    private fun gap() = Key(Kind.GAP, .5f)

    fun build(layout: Int, page: Page, where: Int, numberRow: Boolean, languageKey: Boolean = false): List<List<Key>> {
        // Bangla in an address field is a search, and wants the usual keys.
        val address = where == Core.URL || where == Core.EMAIL
        val field = if (address && layout != Core.ENGLISH) Core.TEXT else where
        val digits = if (numberRow) listOf(digits(layout)) else emptyList()
        val rows = when {
            layout == Core.NUMBER -> numbers()
            page == Page.SYMBOLS -> symbols(layout, field, numberRow)
            page == Page.MORE -> digits + more(layout, field)
            layout == Core.PROBHAT -> digits + probhat()
            else -> digits + qwerty(layout, field)
        }
        return if (languageKey && (address || field == Core.TEXT)) rows.dropLast(1) + listOf(withLanguage(rows.last())) else rows
    }

    /** The extra key takes its place from the space bar. */
    private fun withLanguage(row: List<Key>) = row.flatMap {
        when (it.kind) {
            Kind.EMOJI -> listOf(it, Key(Kind.LANGUAGE))
            // Address fields have no emoji.
            Kind.PAGE -> if (row.any { k -> k.kind == Kind.EMOJI }) listOf(it) else listOf(it, Key(Kind.LANGUAGE))
            Kind.SPACE -> listOf(Key(Kind.SPACE, it.weight - 1f))
            else -> listOf(it)
        }
    }

    /** Flick up for the other kind of digit. */
    private fun digits(layout: Int) = "1234567890".map {
        Key(Kind.CHAR, code = it, up = if (layout == Core.ENGLISH) '০' + (it - '0') else it, upLiteral = true)
    }

    private fun qwerty(layout: Int, field: Int): List<List<Key>> {
        val r = ROWS.map { row -> row.map { letter(it) } }
        return listOf(
            r[0],
            listOf(gap()) + r[1] + gap(),
            listOf(Key(Kind.SHIFT, 1.5f)) + r[2] + Key(Kind.BACKSPACE, 1.5f),
            bottom(layout, field, page(Page.SYMBOLS, 1.3f)),
        )
    }

    /** Every key where Probhat users in Bangladesh have it on their phones: twelve, nine, nine. */
    private fun probhat(): List<List<Key>> = listOf(
        "qwertyuiop[]".map { letter(it) },
        listOf(Key(Kind.GAP, .6f)) + ROWS[1].map { if (it == 'f') letter(it, 1.2f, "ৎ") else letter(it, 1.2f) } + Key(Kind.GAP, .6f),
        listOf(Key(Kind.SHIFT, 1.5f)) + ROWS[2].map { if (it == 'z') letter(it, 1f, "\u09cd\u09af") else letter(it) } + listOf(
            // On a computer ৃ is Shift and the comma, ঁ is Shift and the full stop, ঞ is Shift and 7.
            Key(Kind.CHAR, code = '<', up = '&', shifts = true, hold = listOf("ঞ", "ৎ")),
            Key(Kind.CHAR, code = '/', up = '>', shifts = true, hold = listOf("ৎ", "ঞ", ZWNJ, ZWJ)),
            Key(Kind.BACKSPACE, 1.5f),
        ),
        bottom(Core.PROBHAT, Core.TEXT, page(Page.SYMBOLS, 1.3f)),
    )

    private fun bottom(layout: Int, field: Int, first: Key): List<Key> {
        val left = when (field) {
            Core.EMAIL -> plain('@')
            Core.URL -> plain('/')
            else -> Key(Kind.CHAR, code = ',', up = '?', literal = true)
        }
        val right = when {
            field == Core.EMAIL || field == Core.URL -> plain('.')
            layout == Core.ENGLISH -> Key(Kind.CHAR, code = '.', up = '!', hold = STOPS, lines = 2)
            layout == Core.PROBHAT -> Key(Kind.CHAR, code = '.', up = '!', upLiteral = true, hold = BANGLA_STOPS, lines = 2)
            // In Avro ^ is chandrabindu.
            else -> Key(Kind.CHAR, code = '.', up = '^', hold = BANGLA_STOPS, lines = 2)
        }
        // Address and password fields have no use for emoji.
        val typing = when (field) {
            Core.TEXT -> listOf(Key(Kind.EMOJI))
            else -> listOf(plain(if (field == Core.URL) '-' else '_', 1.15f))
        }
        val space = 10f - first.weight - typing.sumOf { it.weight.toDouble() }.toFloat() - 3.5f
        return listOf(first) + typing + left + Key(Kind.SPACE, space) + right + Key(Kind.ENTER, 1.5f)
    }

    private fun symbols(layout: Int, field: Int, tall: Boolean) = listOfNotNull(
        digits(layout),
        "@#৳_&-+()/".map { plain(it) },
        // The extra row saves a trip to the second page.
        if (tall) "$€%=<>[]{}".map { plain(it) } else null,
        listOf(page(Page.MORE, 1.5f)) + "*\"':;!?".map {
            // Trained Avro users write visarga with a colon.
            if (it == ':' && layout == Core.PHONETIC) Key(Kind.CHAR, code = it, up = it, upLiteral = true) else plain(it)
        } + Key(Kind.BACKSPACE, 1.5f),
        bottom(layout, field, page(Page.LETTERS, 1.3f)),
    )

    private fun more(layout: Int, field: Int) = listOf(
        "~`|^°•×÷=%".map { if (layout == Core.PHONETIC && it in "`^") Key(Kind.CHAR, code = it) else plain(it) },
        "$€£₹{}[]<>".map { plain(it) },
        listOf(page(Page.SYMBOLS, 1.5f)) + "\\©®™…—॥".map { plain(it) } + Key(Kind.BACKSPACE, 1.5f),
        bottom(layout, field, page(Page.LETTERS, 1.3f)),
    )

    /** Plain ASCII: number and phone fields refuse Bangla digits. */
    private fun numbers() = listOf(
        "123".map { plain(it) } + Key(Kind.BACKSPACE, .8f),
        "456".map { plain(it) } + Key(Kind.CHAR, .8f, '-', literal = true),
        "789".map { plain(it) } + Key(Kind.CHAR, .8f, '+', literal = true, hold = listOf("*", "#", "(", ")", "/", ":")),
        listOf(plain('.'), plain('0'), plain(',')) + Key(Kind.ENTER, .8f),
    )

    const val ZWNJ = "\u200c"
    const val ZWJ = "\u200d"
}
