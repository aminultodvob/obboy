package com.obboy.keyboard

import android.content.res.Resources
import android.os.Build
import android.view.WindowInsets
import kotlin.math.max

/** A phone on its side: much width and little height. A tablet has room either way. */
val Resources.low get() = displayMetrics.run { widthPixels > heightPixels && heightPixels < 500 * density }

/** How much larger everything on the keyboard is than on a phone. A tablet is held further from the eyes. */
val Resources.grown get() = configuration.smallestScreenWidthDp.let { if (it >= 720) 1.2f else if (it >= 600) 1.1f else 1f }

/** One dp on the keyboard, in pixels. */
val Resources.unit get() = displayMetrics.density * grown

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
