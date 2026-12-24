package com.obboy.keyboard

import android.graphics.RectF

enum class Kind { CHAR, SHIFT, BACKSPACE, SPACE, ENTER, EMOJI, LANGUAGE, PAGE, GAP }

/** [PAD] is only a way back to the number pad, which is a layout of its own. */
enum class Page { LETTERS, SYMBOLS, MORE, PAD }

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
    /** Written in place of [up] when the second sign is more than one letter. */
    val upText: String? = null,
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
    private val HELD = "q৳w%e_r;t<y>u+i=o[p]a@s#d&f*g-h!j?k(l)z\"b'n:m/".chunked(2).associate { it[0] to it.substring(1) }

    /** Holding the full stop: two lines of punctuation, the comma under the finger. */
    private val STOPS = "&%+\"-:'@;/()#!,?".map { it.toString() }

    /** In Bangla the key writes a dari, so the dot itself is here too. */
    private val BANGLA_STOPS = listOf(".") + STOPS.take(8) + "ঃ" + STOPS.drop(8)

    private fun page(p: Page, w: Float) = Key(Kind.PAGE, w, page = p)
    private fun letter(c: Char, w: Float = 1f, first: String? = null, secret: Boolean = false) =
        Key(Kind.CHAR, w, c, SHIFTED[c] ?: c.uppercaseChar(), shifts = true, hold = listOfNotNull(first, if (secret && c == 'q') "$" else HELD[c].takeIf { c.isLetter() }))
    private fun plain(c: Char, w: Float = 1f) = Key(Kind.CHAR, w, code = c, literal = true)
    private fun gap() = Key(Kind.GAP, .5f)

    /**
     * [letters] is false where a number field takes nothing else, as for a PIN. [banglaDigits] is what the digits
     * write by themselves, which the person can choose.
     */
    fun build(
        layout: Int, page: Page, where: Int, numberRow: Boolean, languageKey: Boolean = false, letters: Boolean = false,
        banglaDigits: Boolean = layout != Core.ENGLISH,
    ): List<List<Key>> {
        // Bangla in an address field is a search, and wants the usual keys.
        val address = where == Core.URL || where == Core.EMAIL
        // So does a name in a field that asked for a number.
        val number = where == Core.NUMBERS
        val field = if (address && layout != Core.ENGLISH || number) Core.TEXT else where
        val first = page(if (number) Page.PAD else Page.SYMBOLS, 1.3f)
        val digits = if (numberRow) listOf(digits(layout, where, banglaDigits)) else emptyList()
        val rows = when {
            layout == Core.NUMBER && !letters -> numbers()
            page == Page.SYMBOLS -> symbols(layout, field, number, banglaDigits)
            page == Page.MORE -> more(layout, field, number)
            layout == Core.NUMBER -> pad()
            layout == Core.PROBHAT -> digits + probhat(first)
            else -> digits + qwerty(layout, field, first)
        }
        return if (languageKey && layout != Core.NUMBER && (address || field == Core.TEXT)) rows.dropLast(1) + listOf(withLanguage(rows.last())) else rows
    }

    /** The extra key takes its place from the space bar. */
    private fun withLanguage(row: List<Key>) = row.flatMap {
        when (it.kind) {
            Kind.EMOJI -> listOf(it, Key(Kind.LANGUAGE))
            // Address fields have no emoji.
            Kind.PAGE -> if (it !== row[0] || row.any { k -> k.kind == Kind.EMOJI }) listOf(it) else listOf(it, Key(Kind.LANGUAGE))
            Kind.SPACE -> listOf(Key(Kind.SPACE, it.weight - 1f))
            else -> listOf(it)
        }
    }

    /** Flick up or hold for the other kind of digit. */
    private fun digits(layout: Int, field: Int, bangla: Boolean) = "1234567890".map {
        // Never Bangla in a password.
        if (field == Core.PASSWORD) return@map plain(it)
        // An app that asked for a number understands only these.
        if (field == Core.NUMBERS || layout == Core.NUMBER) return@map Key(Kind.CHAR, code = it)
        val other = if (bangla) it else '০' + (it - '0')
        Key(Kind.CHAR, code = it, up = other, upLiteral = true, hold = listOf(other.toString()))
    }

    private fun qwerty(layout: Int, field: Int, first: Key): List<List<Key>> {
        val r = ROWS.map { row -> row.map { letter(it, secret = field == Core.PASSWORD) } }
        return listOf(
            r[0],
            listOf(gap()) + r[1] + gap(),
            listOf(Key(Kind.SHIFT, 1.5f)) + r[2] + Key(Kind.BACKSPACE, 1.5f),
            bottom(layout, field, first),
        )
    }

    /** Every key where Probhat users in Bangladesh have it on their phones: twelve, nine, nine. */
    private fun probhat(first: Key): List<List<Key>> = listOf(
        "qwertyuiop[]".map { letter(it) },
        listOf(Key(Kind.GAP, .6f)) + ROWS[1].map { if (it == 'f') letter(it, 1.2f, "ৎ") else letter(it, 1.2f) } + Key(Kind.GAP, .6f),
        listOf(Key(Kind.SHIFT, 1.5f)) + ROWS[2].map { if (it == 'z') letter(it, 1f, "\u09cd\u09af") else letter(it) } + listOf(
            // On a computer ৃ is Shift and the comma, ঁ is Shift and the full stop, ঞ is Shift and 7.
            Key(Kind.CHAR, code = '<', up = '&', shifts = true, hold = listOf("ঞ", "ৎ")),
            Key(Kind.CHAR, code = '/', up = '>', shifts = true, hold = listOf("ৎ", "ঞ", ZWNJ, ZWJ)),
            Key(Kind.BACKSPACE, 1.5f),
        ),
        bottom(Core.PROBHAT, Core.TEXT, first),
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

    /** A sign with another in its corner. */
    private fun pair(c: Char, second: Char) =
        Key(Kind.CHAR, code = c, up = second, literal = true, hold = listOf(second.toString()))

    /** A sign that keeps its relatives under a hold. */
    private fun family(c: Char, vararg more: String) = Key(Kind.CHAR, code = c, literal = true, hold = more.toList())

    /**
     * Both symbol pages stand key for key where phone keyboards in Bangladesh have them (owner's
     * decision). They are four rows even with a number row, as their first row is the digits.
     */
    private fun symbols(layout: Int, field: Int, number: Boolean, bangla: Boolean) = listOf(
        digits(layout, if (number) Core.NUMBERS else field, bangla),
        listOf(
            plain('@'), plain('#'), if (field == Core.PASSWORD) plain('$') else pair('৳', '$'), plain('%'), plain('&'),
            pair('*', '★'), pair('-', '_'), plain('+'), pair('(', '<'), pair(')', '>'),
        ),
        listOf(page(Page.MORE, 1.5f)) + "!\"'".map { plain(it) } +
            (if (field == Core.PASSWORD) plain(':') else pair(':', 'ঃ')) + ";/?".map { plain(it) } + Key(Kind.BACKSPACE, 1.5f),
        under(layout, number),
    )

    private fun more(layout: Int, field: Int, number: Boolean): List<List<Key>> {
        // In Avro these two are part of spelling: ^ after a letter is a chandrabindu.
        val avro = layout == Core.PHONETIC
        // A password gets no Bangla, and nothing that cannot be seen.
        val secret = field == Core.PASSWORD
        return listOf(
            listOf(
                plain('~'), if (avro) Key(Kind.CHAR, code = '`') else plain('`'), family('|', "॥").takeIf { !secret } ?: plain('|'),
                if (secret) plain('€') else pair('ঽ', '৺'), plain('√'), pair('π', 'Π'), plain('÷'), plain('×'), plain('{'), plain('}'),
            ),
            listOf(
                if (secret) plain('¥') else plain(TAB), family('£', "€", "₹", "¥"), plain('$'), plain('℅'),
                Key(Kind.CHAR, code = '^', up = '→', literal = !avro, upLiteral = true, hold = listOf("→")),
                pair('°', '•'), family('_', "—", "–", "…"), pair('=', '≠'), plain('['), plain(']'),
            ),
            listOf(
                page(Page.SYMBOLS, 1.5f),
                if (secret) plain('¢')
                else Key(Kind.CHAR, code = ZWNJ[0], up = 'র', literal = true, upText = RYA, hold = listOf(RYA, ZWJ)),
            ) + "®©™\\<>".map { plain(it) } + Key(Kind.BACKSPACE, 1.5f),
            under(layout, number),
        )
    }

    /** Here the full stop is a full stop in every layout. The dari is the first thing under a hold. */
    private fun under(layout: Int, number: Boolean): List<Key> {
        val stop = when (layout) {
            Core.ENGLISH, Core.NUMBER -> Key(Kind.CHAR, code = '.', hold = STOPS, lines = 2)
            else -> Key(Kind.CHAR, code = '.', literal = true, hold = listOf("।") + BANGLA_STOPS.drop(1), lines = 2)
        }
        val back = if (number) listOf(page(Page.PAD, 1.2f)) else emptyList()
        return listOf(page(Page.LETTERS, 1.5f)) + back + plain(',') + Key(Kind.SPACE, 5f - 1.2f * back.size) + stop + Key(Kind.ENTER, 1.5f)
    }

    /**
     * The number pad with a way out. Search boxes ask for a number and take a name too, so letters, a space and
     * every symbol are one tap away. The digits stand as on any phone.
     */
    private fun pad(): List<List<Key>> {
        val side = .75f
        return listOf(
            listOf(plain('+', side)) + "123".map { plain(it) } + Key(Kind.BACKSPACE, side),
            listOf(Key(Kind.CHAR, side, '-', '/', literal = true, hold = listOf("/", ":", "(", ")"))) +
                "456".map { plain(it) } + plain(' ', side),
            listOf(Key(Kind.CHAR, side, '*', '#', literal = true, hold = listOf("#"))) +
                "789".map { plain(it) } + page(Page.SYMBOLS, side),
            listOf(page(Page.LETTERS, side), plain('.'), plain('0'), plain(','), Key(Kind.ENTER, side)),
        )
    }

    /** Plain ASCII: number and phone fields refuse Bangla digits. */
    private fun numbers() = listOf(
        "123".map { plain(it) } + Key(Kind.BACKSPACE, .8f),
        "456".map { plain(it) } + Key(Kind.CHAR, .8f, '-', literal = true),
        "789".map { plain(it) } + Key(Kind.CHAR, .8f, '+', literal = true, hold = listOf("*", "#", "(", ")", "/", ":")),
        listOf(plain('.'), plain('0'), plain(',')) + Key(Kind.ENTER, .8f),
    )

    const val TAB = '\t'

    /** র‍্য as in র‍্যাব. Without the joiner it turns into a reph. */
    private const val RYA = "র\u200d্য"
    const val ZWNJ = "\u200c"
    const val ZWJ = "\u200d"
}
