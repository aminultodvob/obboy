package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.text.InputType
import android.text.Selection
import android.text.SpannableStringBuilder
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import kotlin.math.max
import kotlin.math.min

/**
 * The line above the keys in which the words for a picture are written. To the keys it is a field like that of any
 * app, so every layout, every suggestion and every gesture works in it.
 */
@SuppressLint("ViewConstructor")
class WordBox(context: Context, worn: Palette, val moving: Boolean, private val listener: Listener) : View(context) {
    interface Listener {
        /** Back to the pictures without new words. */
        fun leaveWords()
        fun wordsReady()

        /** The finger has moved the cursor. */
        fun wordsTouched()
    }

    private val palette = worn.page
    private val density = resources.unit
    private fun dp(v: Float) = v * density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.get(context, Fonts.BANGLA, 500) }
    private val icons = Icons(density)
    private val ground: Drawable = Skin(palette, density).drawable()
    private val feedback = Feedback(this)
    private val hint = resources.getString(R.string.words_hint)
    private val go = resources.getString(if (moving) R.string.gifs else R.string.stickers)
    private var side = 0f

    /** What has been written, with the open word underlined. */
    private val letters = SpannableStringBuilder().also { Selection.setSelection(it, 0) }
    val empty get() = letters.isEmpty()
    val full get() = letters.length >= MOST

    /** No more than can be read on a picture, and no letter cut in two. */
    val words: String
        get() {
            val all = letters.trim().toString()
            var n = 0
            for (l in Core.letters(all.take(MOST + 1))) if (n + l.length <= MOST) n += l.length else break
            return all.take(n).trimEnd()
        }

    val field: InputConnection = object : BaseInputConnection(this, true) {
        override fun getEditable() = letters
        override fun getExtractedText(request: ExtractedTextRequest?, flags: Int) = ExtractedText().apply {
            text = letters
            selectionStart = Selection.getSelectionStart(letters)
            selectionEnd = Selection.getSelectionEnd(letters)
        }
        override fun commitText(text: CharSequence?, at: Int) = super.commitText(text, at).also { invalidate() }
        override fun setComposingText(text: CharSequence?, at: Int) = super.setComposingText(text, at).also { invalidate() }
        override fun setComposingRegion(from: Int, to: Int) = super.setComposingRegion(from, to).also { invalidate() }
        override fun finishComposingText() = super.finishComposingText().also { invalidate() }
        override fun deleteSurroundingText(before: Int, after: Int) = super.deleteSurroundingText(before, after).also { invalidate() }
        override fun setSelection(from: Int, to: Int) = super.setSelection(from, to).also { invalidate() }
    }

    /** What the keys are told about it. In a private field nothing is learnt from here either. */
    fun info(private: Boolean) = EditorInfo().apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        imeOptions = EditorInfo.IME_ACTION_DONE or if (private) EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else 0
        packageName = context.packageName
        initialSelStart = Selection.getSelectionStart(letters)
        initialSelEnd = Selection.getSelectionEnd(letters)
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        side = Insets.of(insets).second
        invalidate()
        return insets
    }

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) = ground.setBounds(0, 0, w, h)

    // ---- Drawing ----

    private val box = RectF()
    private val button = RectF()

    /** How far the text has moved to the left so that the cursor stays in sight. */
    private var moved = 0f
    private fun wide(until: Int) = ink.measureText(letters, 0, until)

    override fun onDraw(c: Canvas) {
        ground.draw(c)
        val y = height / 2f + dp(1f)
        val r = dp(17f)
        ink.textSize = dp(14.5f)
        button.set(width - side - dp(8f) - ink.measureText(go) - dp(34f), y - r, width - side - dp(8f), y + r)
        box.set(side + dp(42f), y - r, button.left - dp(6f), y + r)
        icons.draw(c, side + dp(22f), y, palette.quiet, build = Icons.back)
        fill.color = palette.chosen
        c.drawRoundRect(box, r, r, fill)
        fill.color = palette.action
        c.drawRoundRect(button, r, r, fill)
        ink.color = palette.onAction
        c.drawText(go, button.left + dp(14f), y + ink.textSize * .335f, ink)
        icons.draw(c, button.right - dp(13f), y, palette.onAction, scale = .62f, build = Icons.forward)
        ink.textSize = dp(if (empty) 14.5f else 17f)
        val foot = y + ink.textSize * .335f
        c.save()
        c.clipRect(box.left + dp(8f), box.top, box.right - dp(8f), box.bottom)
        val left = box.left + dp(14f)
        if (empty) {
            ink.color = palette.hint
            c.drawText(hint, left + dp(4f), foot, ink)
        }
        val from = Selection.getSelectionStart(letters)
        val to = Selection.getSelectionEnd(letters)
        val at = wide(max(from, to))
        val room = box.width() - dp(30f)
        moved = moved.coerceIn(max(0f, at - room), max(0f, min(at, wide(letters.length) - room)))
        val x = left - moved
        if (from != to) {
            fill.color = palette.accent
            fill.alpha = 60
            c.drawRect(x + wide(min(from, to)), y - dp(12f), x + at, y + dp(12f), fill)
        }
        ink.color = palette.ink
        c.drawText(letters, 0, letters.length, x, foot, ink)
        fill.color = palette.accent
        val open = BaseInputConnection.getComposingSpanStart(letters)
        if (open >= 0) c.drawRect(x + wide(open), foot + dp(6f), x + wide(BaseInputConnection.getComposingSpanEnd(letters)), foot + dp(7.2f), fill)
        if (from == to) c.drawRoundRect(x + at, y - dp(10f), x + at + dp(1.8f), y + dp(10f), dp(1f), dp(1f), fill)
        c.restore()
    }

    // ---- Touch ----

    @SuppressLint("ClickableViewAccessibility") // TalkBack taps through KeyNodes.
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked != MotionEvent.ACTION_UP) return true
        feedback.tap()
        when {
            e.x < box.left -> listener.leaveWords()
            e.x > box.right -> listener.wordsReady()
            else -> {
                // Between two whole letters, never inside one.
                ink.textSize = dp(17f)
                var at = 0
                var x = box.left + dp(14f) - moved
                for (l in Core.letters(letters.toString())) {
                    val w = ink.measureText(l)
                    if (e.x < x + w / 2) break
                    x += w
                    at += l.length
                }
                field.finishComposingText()
                field.setSelection(at, at)
                listener.wordsTouched()
            }
        }
        return true
    }

    // ---- TalkBack ----

    private val nodes = KeyNodes(this) {
        val tall = height.toFloat()
        listOf(
            KeyNodes.Item(1, resources.getString(R.string.back), RectF(0f, 0f, box.left, tall), false, emptyList()) { listener.leaveWords() },
            KeyNodes.Item(2, words.ifEmpty { hint }, RectF(box.left, 0f, box.right, tall), false, emptyList()) { },
            KeyNodes.Item(3, go, RectF(box.right, 0f, width.toFloat(), tall), false, emptyList()) { listener.wordsReady() },
        )
    }

    override fun getAccessibilityNodeProvider() = nodes

    companion object {
        /** Longer words could not be read on a picture. */
        const val MOST = 90
    }
}
