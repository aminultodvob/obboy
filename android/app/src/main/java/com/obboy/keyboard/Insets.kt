package com.obboy.keyboard

import android.os.Build
import android.view.WindowInsets
import kotlin.math.max

object Insets {
    /** What the system bar and the camera cut-out take: from the bottom, and from each side. */
    fun of(insets: WindowInsets): Pair<Float, Float> {
        if (Build.VERSION.SDK_INT >= 30) {
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            return i.bottom.toFloat() to max(i.left, i.right).toFloat()
        }
        @Suppress("DEPRECATION")
        return insets.systemWindowInsetBottom.toFloat() to
            max(insets.systemWindowInsetLeft, insets.systemWindowInsetRight).toFloat()
    }
}
