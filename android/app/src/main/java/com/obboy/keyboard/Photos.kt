// The platform's own reader is enough: from Android 8 on it reads streams, and only the angle is asked of it.
@file:SuppressLint("ExifInterface")

package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.lang.ref.WeakReference
import kotlin.math.max
import kotlin.math.min

/** Photos the owner put under the keys. Copied small into the app's own folder, and never sent anywhere. */
object Photos {
    private var last: Pair<String, WeakReference<Bitmap>>? = null

    /** At least [wide] pixels wide if the file is, and not much more. Files are never changed, so one in hand stays good. */
    fun load(file: File, wide: Int): Bitmap? {
        val name = "$file@$wide"
        last?.let { (n, b) -> if (n == name) b.get()?.let { return it } }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        if (o.outWidth <= 0) return null
        o.inJustDecodeBounds = false
        o.inSampleSize = sample(o.outWidth, wide)
        return BitmapFactory.decodeFile(file.path, o)?.also { last = name to WeakReference(it) }
    }

    private fun sample(has: Int, needs: Int): Int {
        var n = 1
        while (has / (n * 2) >= needs) n *= 2
        return n
    }

    class Kept(val file: File, val low: Int, val high: Int, val common: Int)

    /** Slow. Turned the right way up, and its shorter side at least [side] pixels long if the file has them. */
    fun upright(context: Context, from: Uri, side: Int): Bitmap? {
        val open = { context.contentResolver.openInputStream(from) }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0) return null
        o.inJustDecodeBounds = false
        o.inSampleSize = sample(min(o.outWidth, o.outHeight), side)
        val raw = open()?.use { BitmapFactory.decodeStream(it, null, o) } ?: return null
        val turn = when (runCatching { open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrNull()) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        return if (turn == 0f) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { setRotate(turn) }, true)
    }

    /** Slow. The middle of a picture, [side] pixels square. */
    fun small(side: Int, open: () -> InputStream?): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0) return null
        o.inJustDecodeBounds = false
        o.inSampleSize = sample(min(o.outWidth, o.outHeight), side)
        val raw = open()?.use { BitmapFactory.decodeStream(it, null, o) } ?: return null
        val cut = min(raw.width, raw.height)
        val m = Matrix().apply { setScale(side / cut.toFloat(), side / cut.toFloat()) }
        return Bitmap.createBitmap(raw, (raw.width - cut) / 2, (raw.height - cut) / 2, cut, cut, m, true)
    }

    /** Slow. Cut to about the shape of a keyboard, and measured. */
    fun keep(context: Context, from: Uri): Kept? {
        val upright = upright(context, from, WIDE) ?: return null
        val tall = min(upright.height, upright.width)
        val cut = Bitmap.createBitmap(upright, 0, (upright.height - tall) / 2, upright.width, tall)
        val by = min(1f, WIDE / cut.width.toFloat())
        val small = Bitmap.createScaledBitmap(cut, max(1, (cut.width * by).toInt()), max(1, (cut.height * by).toInt()), true)
        val file = File(Recipes.photos(context), "${System.currentTimeMillis()}.jpg")
        file.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return measure(small, file)
    }

    private fun measure(b: Bitmap, file: File): Kept {
        val tiny = Bitmap.createScaledBitmap(b, 48, 48, true)
        val all = IntArray(48 * 48).also { tiny.getPixels(it, 0, 48, 0, 0, 48, 48) }.sortedBy { Color.luminance(it) }
        fun mean(shift: Int) = all.sumOf { it ushr shift and 255 } / all.size
        return Kept(file, all[all.size / 40], all[all.size * 39 / 40], Color.rgb(mean(16), mean(8), mean(0)))
    }

    private const val WIDE = 1080
}
