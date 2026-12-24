package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout

/** What can be said without letters: emoji, GIFs, stickers, and faces made of signs. One bar below changes between them. */
@SuppressLint("ViewConstructor")
class Drawer(context: Context, private val worn: Palette, private val listener: Listener) : Sheet(context, worn) {
    interface Listener : Sheet.Listener, EmojiView.Listener, FaceView.Listener, PictureView.Listener

    /** In the order they stand on the bar. */
    enum class Part(val icon: Path.() -> Unit, val title: Int) {
        EMOJI(Icons.smile, R.string.emoji),
        GIFS(Icons.gif, R.string.gifs),
        STICKERS(Icons.sticker, R.string.stickers),
        FACES(Icons.face, R.string.faces),
    }

    /** The one that is open. */
    var part = Part.EMOJI
        private set
    private val room = FrameLayout(context)
    private val pages = arrayOfNulls<View>(Part.entries.size)
    private val buttons = Part.entries.map { Button(it) }

    val emoji get() = page(Part.EMOJI) as EmojiView
    val gifs get() = page(Part.GIFS) as PictureView
    val stickers get() = page(Part.STICKERS) as PictureView
    val faces get() = page(Part.FACES) as FaceView

    init {
        val letters = button(key(text(15.5f, palette.quiet, 600).apply { setText(R.string.letters) })) { listener.closeSheet() }
        // A phone on its side has little height: its bar lies in one line with the page's own.
        if (low) addView(
            FrameLayout(context).apply {
                addView(room, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(
                    row(letters to LayoutParams(dp(NARROW), MATCH), *buttons.map { it to LayoutParams(dp(PART), MATCH) }.toTypedArray()),
                    FrameLayout.LayoutParams(WRAP, dp(LINE), Gravity.TOP or Gravity.START),
                )
                addView(eraser(listener), FrameLayout.LayoutParams(dp(NARROW), dp(LINE), Gravity.TOP or Gravity.END))
            },
            LayoutParams(MATCH, 0, 1f),
        ) else {
            addView(room, LayoutParams(MATCH, 0, 1f))
            addView(
                row(letters to LayoutParams(dp(60), dp(40)), *buttons.map { it to LayoutParams(0, dp(40), 1f) }.toTypedArray(), eraser(listener) to LayoutParams(dp(60), dp(40))).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(6), 0, dp(6), 0)
                },
                LayoutParams(MATCH, dp(50)),
            )
        }
    }

    /** Made when it is first asked for: most people open one or two of them. */
    private fun page(p: Part): View = pages[p.ordinal] ?: when (p) {
        Part.EMOJI -> EmojiView(context, worn, listener)
        Part.GIFS, Part.STICKERS -> PictureView(context, worn, p == Part.GIFS, listener)
        Part.FACES -> FaceView(context, worn, listener)
    }.also {
        it.feedback = feedback
        if (low) it.share(before = dp(NARROW + PART * Part.entries.size).toFloat(), after = dp(NARROW).toFloat())
        it.visibility = INVISIBLE
        pages[p.ordinal] = it
        room.addView(it, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    /** Written for the GIFs and stickers. If there are none, those in the field go on them. */
    private var words = ""

    fun open(p: Part, words: String = "") {
        this.words = words
        turn(p)
    }

    private fun turn(p: Part) {
        part = p
        val front = page(p)
        when (front) {
            is EmojiView -> front.open()
            is FaceView -> front.open()
            is PictureView -> front.open(words.ifEmpty { listener.wordsHere() }, written = words.isNotEmpty())
        }
        for (v in pages) v?.visibility = if (v === front) VISIBLE else INVISIBLE
        appear(front)
        for (b in buttons) {
            b.isSelected = b.part == p
            b.invalidate()
        }
    }

    private companion object {
        /** Of a page's own bar, in dp, and what ours take beside it. */
        const val LINE = 46
        const val NARROW = 54
        const val PART = 42
    }

    /** One of the buttons on the bar. A light lies behind the open one. */
    private inner class Button(val part: Part) : View(context) {
        private val icons = Icons(resources.unit)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.chosen }

        init {
            contentDescription = context.getString(part.title)
            button(this) { if (this@Drawer.part != part) turn(part) }
        }

        override fun onDraw(c: Canvas) {
            val x = width / 2f
            val y = height / 2f
            val half = minOf(x - dp(2), dp(26).toFloat())
            if (isSelected) c.drawRoundRect(x - half, y - dp(17), x + half, y + dp(17), dp(17).toFloat(), dp(17).toFloat(), fill)
            icons.draw(c, x, y, if (isSelected) palette.accent else palette.hint, build = part.icon)
        }
    }
}
