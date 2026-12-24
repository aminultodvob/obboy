package com.obboy.keyboard

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable

/** A box with round corners. They come before the colour, or Android 8 takes it for a square one. */
fun box(color: Int, radius: Float) = GradientDrawable().apply {
    cornerRadius = radius
    setColor(color)
}

/** The same, for a finger: it darkens to [pressed] under one. */
fun pressable(color: Int, radius: Float, pressed: Int) = RippleDrawable(ColorStateList.valueOf(pressed), box(color, radius), null)
