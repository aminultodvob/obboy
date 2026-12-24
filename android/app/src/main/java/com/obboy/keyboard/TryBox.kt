package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ImageSpan
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputContentInfo
import android.widget.EditText
import java.nio.ByteBuffer
import kotlin.concurrent.thread
import kotlin.math.min

/** Where the keyboard is tried in the app. Like a chat it takes pictures too, and shows them among the words. */
@SuppressLint("ViewConstructor")
class TryBox(context: Context) : EditText(context) {
    override fun onCreateInputConnection(info: EditorInfo): InputConnection? {
        val line = super.onCreateInputConnection(info) ?: return null
        info.contentMimeTypes = arrayOf("image/*")
        return object : InputConnectionWrapper(line, false) {
            override fun commitContent(what: InputContentInfo, flags: Int, options: Bundle?): Boolean {
                thread(name = "try") { read(what.contentUri)?.let { post { place(it) } } }
                return true
            }
        }
    }

    private val tall = (TALL * resources.displayMetrics.density).toInt()

    /** Slow. The picture, no taller than a few lines, and moving if it does. */
    private fun read(from: Uri): Drawable? = runCatching {
        if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(context.contentResolver.openInputStream(from)!!.use { it.readBytes() }))) { d, about, _ ->
            val by = min(1f, tall / about.size.height.toFloat())
            d.setTargetSize((about.size.width * by).toInt().coerceAtLeast(1), (about.size.height * by).toInt().coerceAtLeast(1))
        } else BitmapDrawable(resources, Photos.upright(context, from, tall)!!)
    }.getOrNull()

    private fun place(picture: Drawable) {
        val by = min(1f, tall / picture.intrinsicHeight.toFloat())
        picture.setBounds(0, 0, (picture.intrinsicWidth * by).toInt(), (picture.intrinsicHeight * by).toInt())
        val one = SpannableString(PICTURE)
        one.setSpan(ImageSpan(picture), 0, one.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.replace(min(selectionStart, selectionEnd), maxOf(selectionStart, selectionEnd), one)
        if (Build.VERSION.SDK_INT >= 28 && picture is AnimatedImageDrawable) picture.start()
    }

    /** The words outlive a turn of the phone. The pictures do not, so what stood for them goes too. */
    override fun onRestoreInstanceState(state: Parcelable?) {
        super.onRestoreInstanceState(state)
        if (PICTURE in text) setText(text.toString().replace(PICTURE, ""))
    }

    companion object {
        /** What stands in the text for a picture. */
        const val PICTURE = "\uFFFC"
        private const val TALL = 96
    }
}
