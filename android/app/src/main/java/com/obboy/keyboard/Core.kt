package com.obboy.keyboard

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The Rust core. Every typing rule lives there; this only passes messages. Main thread only. */
class Core {
    private val buffer = ByteBuffer.allocateDirect(SIZE).order(ByteOrder.LITTLE_ENDIAN)
    private val address = nativeAddress(buffer)
    private val session = nativeNew()

    /** What the phone must do, in this order: finish, replace selection, delete, commit, compose. */
    class Result(
        flags: Int,
        val layout: Int,
        val delete: Int,
        val commit: String,
        val composing: String,
        val candidates: List<String>,
    ) {
        val finish = flags and 1 != 0
        val replaceSelection = flags and 2 != 0
        val deleteKey = flags and 4 != 0
        val capital = flags and 8 != 0
    }

    fun key(c: Char) = event(0, c.code)
    fun text(s: String) = event(1, 0, s)
    fun space() = event(2)
    fun enter(newline: Boolean) = event(3, if (newline) 1 else 0)
    fun backspace(selection: Boolean) = event(4, if (selection) 1 else 0)
    fun cursorMoved(before: CharSequence) = event(5, 0, before)
    fun field(kind: Int, private: Boolean, before: CharSequence) =
        event(6, kind or if (private) 0x100 else 0, before)
    fun layout(l: Int) = event(7, l)
    fun digits(d: Int) = event(8, d)
    fun pick(i: Int) = event(9, i)

    /** How far the cursor goes to pass one letter at the end of [text], or at its start. */
    fun step(text: CharSequence, back: Boolean): Int = nativeStep(address, put(text), if (back) 1 else 0)

    /** What each key shows in [layout]. */
    fun labels(layout: Int, keys: String): List<String> = labelBytes(layout, keys)

    /** The Bangla each phonetic key would produce next. */
    fun hints(keys: String): List<String> = labelBytes(HINTS, keys)

    private fun labelBytes(which: Int, keys: String): List<String> {
        val n = nativeLabels(session, which, address, put(keys), SIZE)
        var at = 0
        return List(keys.length) {
            if (at >= n) return@List ""
            val len = buffer.get(at).toInt()
            string(at + 1, len).also { at += 1 + len }
        }
    }

    private fun event(kind: Int, arg: Int = 0, text: CharSequence = ""): Result? {
        val size = nativeEvent(session, kind, arg, address, put(text), SIZE)
        if (size !in 1..SIZE) return null
        var at = 12
        fun next(): String {
            val len = buffer.getShort(at).toInt() and 0xffff
            return string(at + 2, len).also { at += 2 + len }
        }
        val count = buffer.getShort(6).toInt()
        val delete = buffer.getInt(8)
        val flags = buffer.get(4).toInt()
        val layout = buffer.get(5).toInt()
        return Result(flags, layout, delete, next(), next(), List(count) { next() })
    }

    private fun put(s: CharSequence): Int {
        val b = s.toString().toByteArray()
        val n = minOf(b.size, SIZE / 4)
        buffer.clear()
        // Keep the end: for text before the cursor, that is the part that matters.
        buffer.put(b, b.size - n, n)
        return n
    }

    private fun string(at: Int, len: Int): String {
        if (len == 0) return ""
        val b = ByteArray(len)
        buffer.position(at)
        buffer.get(b)
        return String(b)
    }

    companion object {
        const val PHONETIC = 0
        const val PROBHAT = 1
        const val ENGLISH = 2
        const val NUMBER = 3

        /** The three layouts go round in a circle. */
        fun beside(layout: Int, step: Int) = (layout + step + 3) % 3

        const val TEXT = 0
        const val EMAIL = 1
        const val URL = 2
        const val PASSWORD = 3
        const val NUMBERS = 4

        private const val HINTS = 255
        private const val SIZE = 16 * 1024

        init {
            System.loadLibrary("obboy")
        }

        /**
         * All emoji of [group], or the best matches for [query], one a line with skin tones behind.
         * Unlike everything else here, this may run on any thread.
         */
        fun emoji(group: Int, query: String): String =
            nativeEmoji(group, query.toByteArray())?.let { String(it) }.orEmpty()

        @JvmStatic private external fun nativeEmoji(group: Int, query: ByteArray): ByteArray?
        @JvmStatic private external fun nativeNew(): Long
        @JvmStatic private external fun nativeAddress(buffer: ByteBuffer): Long
        @JvmStatic private external fun nativeEvent(s: Long, kind: Int, arg: Int, buf: Long, len: Int, cap: Int): Int
        @JvmStatic private external fun nativeStep(buf: Long, len: Int, back: Int): Int
        @JvmStatic private external fun nativeLabels(s: Long, which: Int, buf: Long, len: Int, cap: Int): Int
    }
}
