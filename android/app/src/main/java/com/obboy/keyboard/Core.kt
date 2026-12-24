package com.obboy.keyboard

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The Rust core. Every typing rule lives there; this only passes messages. Main thread only. */
class Core {
    /** Grows for long speech, and then stays that long: the core may still give it all back. */
    private var buffer = direct(SIZE)
    private var address = nativeAddress(buffer)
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

        /** The candidates guess at the next word. */
        val next = flags and 16 != 0

        /** The other thread has something to do, see [Words]. */
        val work = flags and 32 != 0
    }

    fun key(c: Char) = event(0, c.code)
    fun text(s: String) = event(1, 0, s, whole = true)
    fun space() = event(2)
    fun enter(newline: Boolean) = event(3, if (newline) 1 else 0)
    fun backspace(selection: Boolean) = event(4, if (selection) 1 else 0)
    /** [after] is the character right of the cursor, 0 if there is none. */
    fun cursorMoved(before: CharSequence, after: Int = 0) = event(5, after, before)
    /** [capitals]: nowhere, at the start of sentences, of words, or everywhere. */
    fun field(kind: Int, private: Boolean, before: CharSequence, capitals: Int = 0) =
        event(6, kind or (if (private) 0x100 else 0) or (capitals shl 9), before)
    fun layout(l: Int) = event(7, l)
    fun digits(d: Int) = event(8, d)
    fun pick(i: Int) = event(9, i)
    fun assist(suggest: Boolean, smart: Boolean, learn: Boolean) =
        event(10, (if (suggest) 1 else 0) or (if (smart) 2 else 0) or if (learn) 4 else 0)

    /** What the other thread found, null if it is out of date. */
    fun suggested() = event(11)

    /** What the phone heard so far; [done] when that is final. */
    fun heard(text: String, done: Boolean) = event(12, if (done) 1 else 0, text, whole = true)

    /** Takes back the last backspace. */
    fun restore() = event(13)

    /** For [Words], which may use it on its own thread. */
    val worker: Long by lazy { nativeWorker(session) }

    /** How far the cursor goes to pass one letter at the end of [text], or at its start. */
    fun step(text: CharSequence, back: Boolean): Int = nativeStep(address, put(text), if (back) 1 else 0)

    /** How long the last [n] words of [text] are, with the spaces after them. */
    fun words(text: CharSequence, n: Int): Int = if (n == 0) 0 else nativeStep(address, put(text), n + 1)

    /** The conjuncts [key] offers when it is held. */
    fun conjuncts(layout: Int, key: Char): List<String> =
        labelBytes(CONJUNCTS + layout, key.toString())[0].split(' ').filter { it.isNotEmpty() }

    /** How unlikely each key is to come next, 16 for every halving. Null where nothing is known. */
    fun unlikely(keys: String): List<Int?> = labelBytes(UNLIKELY, keys).map { it.toIntOrNull() }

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

    private fun event(kind: Int, arg: Int = 0, text: CharSequence = "", whole: Boolean = false): Result? {
        val given = put(text, whole)
        val size = nativeEvent(session, kind, arg, address, given, buffer.capacity())
        if (size !in 1..buffer.capacity()) return null
        var at = 12
        fun next(): String {
            val len = buffer.getInt(at)
            return string(at + 4, len).also { at += 4 + len }
        }
        val count = buffer.getShort(6).toInt()
        val delete = buffer.getInt(8)
        val flags = buffer.get(4).toInt()
        val layout = buffer.get(5).toInt()
        return Result(flags, layout, delete, next(), next(), List(count) { next() })
    }

    /** Not [whole] keeps the end: for text before the cursor, that is the part that matters. */
    private fun put(s: CharSequence, whole: Boolean = false): Int {
        val b = s.toString().toByteArray()
        val n = if (whole) b.size else minOf(b.size, SIZE / 4)
        // What comes back can hold it more than once, as text and as candidates.
        if (n > buffer.capacity() / 4) {
            buffer = direct(n * 4)
            address = nativeAddress(buffer)
        }
        buffer.clear()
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
        private fun direct(size: Int) = ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN)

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
        private const val UNLIKELY = 254
        private const val CONJUNCTS = 64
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

        /** [text] cut into whole letters: a conjunct with all its signs is one. */
        fun letters(text: String): List<String> {
            if (text.isEmpty()) return emptyList()
            val room = direct(text.length * 3)
            var rest = text
            val all = ArrayList<String>()
            while (rest.isNotEmpty()) {
                val b = rest.toByteArray()
                room.clear()
                room.put(b)
                val n = nativeStep(nativeAddress(room), b.size, 0).coerceIn(1, rest.length)
                all += rest.take(n)
                rest = rest.drop(n)
            }
            return all
        }

        /** Everything below may run on any thread. */
        fun work(worker: Long) = nativeWork(worker) != 0

        /** [file] must never be released: the core keeps reading it. */
        fun words(worker: Long, which: Int, file: ByteBuffer) =
            nativeWords(worker, which, nativeAddress(file), file.capacity()) != 0

        /** What was learnt before; nothing to forget it all. */
        fun learnt(worker: Long, saved: ByteArray) = nativeLearnt(worker, saved)

        /** What was learnt, or null if that has not changed. */
        fun save(worker: Long): ByteArray? = nativeSave(worker)

        @JvmStatic private external fun nativeWorker(s: Long): Long
        @JvmStatic private external fun nativeWork(w: Long): Int
        @JvmStatic private external fun nativeWords(w: Long, which: Int, data: Long, len: Int): Int
        @JvmStatic private external fun nativeLearnt(w: Long, saved: ByteArray)
        @JvmStatic private external fun nativeSave(w: Long): ByteArray?
        @JvmStatic private external fun nativeEmoji(group: Int, query: ByteArray): ByteArray?
        @JvmStatic private external fun nativeNew(): Long
        @JvmStatic private external fun nativeAddress(buffer: ByteBuffer): Long
        @JvmStatic private external fun nativeEvent(s: Long, kind: Int, arg: Int, buf: Long, len: Int, cap: Int): Int
        @JvmStatic private external fun nativeStep(buf: Long, len: Int, how: Int): Int
        @JvmStatic private external fun nativeLabels(s: Long, which: Int, buf: Long, len: Int, cap: Int): Int
    }
}
