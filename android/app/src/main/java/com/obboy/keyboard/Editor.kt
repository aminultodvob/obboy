package com.obboy.keyboard

import android.os.SystemClock
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo

/**
 * Applies the core's results to the app's text field and tells the user's cursor moves
 * apart from the echoes of our own edits, which arrive late and out of step.
 */
class Editor(private val connection: () -> InputConnection?) {
    private var start = UNKNOWN
    private var end = UNKNOWN
    private var composing = 0
    /** The composing text itself. */
    private var open = ""

    /**
     * The app set its text anew while a word was open. The letters are there, but Android no longer
     * knows them as composing. The next change marks them so again, and the word goes on.
     */
    var loose = false
        private set

    /** The same field starts again. */
    fun loosen() {
        loose = composing > 0
    }

    /** The field began anew with the open [word] before its cursor. False if it does not say where the cursor is. */
    fun resume(word: String): Boolean {
        at(place() ?: return false)
        open = word
        composing = word.length
        loosen()
        return true
    }

    /** The open word is no more: the app took it, or the cursor left it. */
    fun drop() {
        loose = false
        composing = 0
    }

    /** Whether the open word still stands before the cursor. Null while nobody answers. */
    private fun stillThere(): Boolean? = connection()?.getTextBeforeCursor(open.length, 0)?.let { it.toString() == open }

    /** The open word stands before the cursor after all, wherever the app has moved both. False if it does not. */
    fun holdOn(cursor: Int = start): Boolean {
        if (composing == 0) return false
        when (stillThere()) {
            false -> return false
            // News of the cursor comes late, and may be of a moment while the app was still at work.
            true -> at(place() ?: cursor)
            // The app has just set its text, which cuts this connection. The field is about to start again.
            null -> if (!answers) return false
        }
        loosen()
        return true
    }

    /** The cursor is here, with the open word before it. */
    private fun at(cursor: Int) {
        start = cursor
        end = cursor
    }

    /** Where the field itself says the cursor is. Null if it does not say, or if text is selected. */
    private fun place(): Int? = connection()?.getExtractedText(ExtractedTextRequest(), 0)
        ?.takeIf { it.selectionStart >= 0 && it.selectionStart == it.selectionEnd }?.let { it.startOffset + it.selectionEnd }

    fun isAt(selectionStart: Int, selectionEnd: Int) = start == selectionStart && end == selectionEnd

    /**
     * True while a change is being made. In our own app the news of it comes back at once, before the change is
     * done and noted here, and would look like a move of the person's.
     */
    var writing = false
        private set

    private inline fun <T> write(change: () -> T): T {
        writing = true
        try {
            return change()
        } finally {
            writing = false
        }
    }

    val hasSelection get() = start != end

    /** Asks the field where the cursor is now. */
    fun find() {
        place()?.let(::at)
    }

    fun begin(selectionStart: Int, selectionEnd: Int) {
        start = minOf(selectionStart, selectionEnd)
        end = maxOf(selectionStart, selectionEnd)
        drop()
    }

    /**
     * The text changes once at most. An app that sets its text anew when it changes makes Android cut this
     * connection at that moment, and a second change would be lost: a word taken out and never put back.
     */
    fun apply(r: Core.Result): Unit = write {
        val ic = connection() ?: return
        // Words for the strip change nothing in the text.
        if (loose && !r.finish && r.commit.isEmpty() && r.delete == 0 && r.composing == open) return
        val writes = r.commit.isNotEmpty() || r.composing.isNotEmpty()
        ic.beginBatchEdit()
        if (loose) {
            loose = false
            if (r.finish) composing = 0
            else if (known && start >= composing) ic.setComposingRegion(start - composing, start)
            else {
                ic.deleteSurroundingText(composing, 0)
                composing = 0
            }
        }
        if (r.finish) {
            ic.finishComposingText()
            composing = 0
        }
        if (r.replaceSelection) {
            // What is written takes the place of the selection by itself.
            if (!writes) ic.commitText("", 1)
            put(0)
        }
        if (r.delete > 0) {
            val at = if (writes && composing == 0) place() else null
            if (at != null && at >= r.delete) {
                // What is written takes the place of this too.
                ic.setComposingRegion(at - r.delete, at)
                begin(at, at)
                composing = r.delete
            } else {
                ic.deleteSurroundingText(r.delete, 0)
                if (known) begin(maxOf(0, start - r.delete), maxOf(0, start - r.delete))
            }
        }
        if (r.commit.isNotEmpty() && r.composing.isNotEmpty() && known) {
            ic.setComposingText(r.commit + r.composing, 1)
            put(r.commit.length + r.composing.length)
            ic.setComposingRegion(start - r.composing.length, start)
            composing = r.composing.length
            open = r.composing
        } else {
            if (r.commit.isNotEmpty()) {
                ic.commitText(r.commit, 1)
                put(r.commit.length)
            }
            if (r.composing.isNotEmpty() || composing > 0) {
                ic.setComposingText(r.composing, 1)
                // An empty composing text is simply gone.
                put(r.composing.length)
                composing = r.composing.length
                open = r.composing
            }
        }
        ic.endBatchEdit()
    }

    /** Text of any length, past the core, which only needs to know what is before the cursor. */
    fun paste(s: String): Unit = write {
        val ic = connection() ?: return
        ic.beginBatchEdit()
        ic.finishComposingText()
        drop()
        ic.commitText(s, 1)
        put(s.length)
        ic.endBatchEdit()
    }

    /** Hands the app a picture. What is being written is finished first. False if the app does not take it. */
    fun picture(p: InputContentInfo): Boolean = write {
        val ic = connection() ?: return false
        ic.finishComposingText()
        drop()
        return ic.commitContent(p, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null)
    }

    /** Moves the cursor by one letter, as long as [size] says. False if it cannot go further. */
    fun step(forward: Boolean, size: (CharSequence) -> Int): Boolean = write {
        val ic = connection() ?: return false
        if (!known) return false
        close(ic)
        val text = (if (forward) ic.getTextAfterCursor(CONTEXT, 0) else ic.getTextBeforeCursor(CONTEXT, 0)) ?: ""
        val n = size(text)
        if (n == 0) return false
        val at = maxOf(0, if (forward) end + n else start - n)
        ic.setSelection(at, at)
        start = at
        end = at
        return true
    }

    // ---- For the page that works on what is written ----

    /** What is being written is finished, so that something else can be done with the text. */
    fun close(): Unit = write { connection()?.let(::close) }

    private fun close(ic: InputConnection) {
        if (composing > 0) ic.finishComposingText()
        drop()
    }

    /** The end of the selection that stays where it is while the other one moves. */
    private var fixed = UNKNOWN

    /** Decides which end that is: the one it was, or if the person selected this by hand, the one further from the move. */
    private fun fix(forward: Boolean) {
        if (start == end) fixed = start
        else if (fixed != start && fixed != end) fixed = if (forward) start else end
    }

    private fun InputConnection.select(from: Int, to: Int) {
        start = minOf(from, to)
        end = maxOf(from, to)
        setSelection(start, end)
    }

    /** Lets go of what is selected, at its end or its start. */
    fun release(atEnd: Boolean): Unit = write {
        val at = if (atEnd) end else start
        connection()?.select(at, at)
    }

    /** Selects one letter more or less, as long as [size] says. False if it cannot go further. */
    fun stretch(forward: Boolean, size: (CharSequence) -> Int): Boolean = write {
        val ic = connection() ?: return false
        if (!known) return false
        close(ic)
        fix(forward)
        val moving = if (fixed == start) end else start
        val text = when {
            // Back over what is already selected.
            forward && moving < fixed -> ic.getSelectedText(0)?.take(CONTEXT)
            !forward && moving > fixed -> ic.getSelectedText(0)?.takeLast(CONTEXT)
            forward -> ic.getTextAfterCursor(CONTEXT, 0)
            else -> ic.getTextBeforeCursor(CONTEXT, 0)
        }
        val n = size(text ?: "")
        if (n == 0) return false
        ic.select(fixed, maxOf(0, if (forward) moving + n else moving - n))
        return true
    }

    /** To the very end of the text or its start. When [marking] everything on the way is selected. */
    fun edge(atEnd: Boolean, marking: Boolean): Boolean = write {
        val ic = connection() ?: return false
        if (!known) return false
        close(ic)
        val to = if (atEnd) end + (ic.getTextAfterCursor(FAR, 0) ?: return false).length else 0
        if (marking) fix(atEnd) else fixed = to
        ic.select(fixed, to)
        return true
    }

    /** A line up or down. Only the app knows where its lines break, so it gets the key for it. */
    fun line(down: Boolean, marking: Boolean): Boolean {
        val ic = connection() ?: return false
        write { close(ic) }
        val rest = if (down) ic.getTextAfterCursor(NEAR, 0) else ic.getTextBeforeCursor(NEAR, 0)
        // Where the text ends the key would lead into the app's next field.
        if (rest != null && rest.length < NEAR && '\n' !in rest) return rest.isNotEmpty() && edge(down, marking)
        if (marking && known) {
            fix(down)
            // The app moves the end that was named last.
            if (start != end) write { ic.setSelection(fixed, if (fixed == start) end else start) }
        }
        sendKey(if (down) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP, marking)
        return true
    }

    /** Select all, copy, cut or paste: the app does it, as when its own menu is used. */
    fun menu(action: Int) {
        close()
        connection()?.performContextMenuAction(action)
    }

    // ---- Sliding from the erase key ----

    /** Where the cursor stood when marking began. */
    private var anchor = UNKNOWN

    /** Marks text before the cursor, as long as [size] says. The cursor's own place is kept. */
    fun mark(size: (CharSequence) -> Int): Boolean = write {
        val ic = connection() ?: return false
        if (!known) return false
        if (anchor == UNKNOWN) {
            if (start != end) return false
            close(ic)
            anchor = end
        }
        // Read from where the mark began, whatever is marked now.
        ic.beginBatchEdit()
        ic.setSelection(anchor, anchor)
        val n = size(ic.getTextBeforeCursor(MARKED, 0) ?: "")
        start = maxOf(0, anchor - n)
        end = anchor
        ic.setSelection(start, end)
        ic.endBatchEdit()
        return true
    }

    fun endMark() {
        anchor = UNKNOWN
    }

    /** Text of length [n] now stands where the composing text or the selection was. */
    private fun put(n: Int) {
        if (!known) return
        val at = start - composing + n
        start = at
        end = at
        composing = 0
    }

    private val known get() = start != UNKNOWN

    /** True if the cursor went somewhere we did not put it. */
    fun selectionChanged(oldStart: Int, oldEnd: Int, newStart: Int, newEnd: Int): Boolean {
        if (newStart == start && newEnd == end) return false
        val fromHere = start == oldStart && end == oldEnd
        val onTheWay = newStart == newEnd && start == end &&
            (newStart - oldStart).toLong() * (start - newStart) >= 0
        if (known && !fromHere && onTheWay) return false
        // Some versions of Android tell of the app's own changes before they start the field again.
        if (newStart == newEnd && holdOn(newStart) || cut) return false
        begin(newStart, newEnd)
        return true
    }

    fun textBefore(): CharSequence {
        val text = connection()?.getTextBeforeCursor(CONTEXT, 0)
        answers = text != null
        return text ?: ""
    }

    /** Some fields never say what is in them, and any may be too busy for it. */
    var answers = false
        private set

    /** This field used to answer and does not any more. Asks for no letters at all, so it is fit for passwords. */
    private val cut get() = answers && connection()?.getTextBeforeCursor(0, 0) == null

    /** The character right of the cursor, 0 if there is none. */
    fun after(): Int = connection()?.getTextAfterCursor(2, 0)?.takeIf { it.isNotEmpty() }?.let { Character.codePointAt(it, 0) } ?: 0

    /** A key of an ordinary keyboard, for apps that listen to those, and with [shift] held down if need be. */
    fun sendKey(code: Int, shift: Boolean = false) {
        val ic = connection() ?: return
        val now = SystemClock.uptimeMillis()
        val meta = if (shift) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
        fun send(action: Int, code: Int) = ic.sendKeyEvent(
            // The finger is still on the glass: without this the app would think it had left it for real keys.
            KeyEvent(now, now, action, code, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE),
        )
        if (shift) send(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT)
        send(KeyEvent.ACTION_DOWN, code)
        send(KeyEvent.ACTION_UP, code)
        if (shift) send(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT)
    }

    companion object {
        private const val UNKNOWN = -1
        const val CONTEXT = 64
        /** As far back as words can be marked in one go. */
        private const val MARKED = 1000

        /** Hardly any line on a phone is shorter. */
        private const val NEAR = 14
        private const val FAR = 100_000
    }
}
