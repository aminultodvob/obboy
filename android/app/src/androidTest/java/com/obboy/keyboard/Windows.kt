package com.obboy.keyboard

import android.annotation.SuppressLint
import android.os.Build
import android.view.View
import android.view.inspector.WindowInspector

/** Every window of our own on the phone, the keyboard's too. Android 10 has a name for this. On older phones we look for ourselves. */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi")
@Suppress("UNCHECKED_CAST")
internal fun windows(): List<View> {
    if (Build.VERSION.SDK_INT >= 29) return WindowInspector.getGlobalWindowViews()
    val all = Class.forName("android.view.WindowManagerGlobal")
    val views = all.getDeclaredField("mViews").apply { isAccessible = true }
    return ArrayList(views.get(all.getMethod("getInstance").invoke(null)) as List<View>)
}
