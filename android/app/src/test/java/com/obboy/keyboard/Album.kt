package com.obboy.keyboard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import java.io.File

/** Pictures to look at, in `app/build/shots`. There are hundreds, so they are written the quick way. */
internal fun keep(name: String, b: Bitmap) = File(System.getProperty("shots")!!).apply { mkdirs() }
    .resolve("$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }

internal fun keep(name: String, v: View) = keep(name, Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) })
