package com.obboy.keyboard

import android.content.Context
import android.content.SharedPreferences

/** Settings only, never typed text. Readable before the first unlock after a restart. */
class Prefs(context: Context) {
    val store: SharedPreferences =
        context.createDeviceProtectedStorageContext().getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** The Bangla layout the language key returns to. */
    var bangla: Int
        get() = store.getInt("bangla", Core.PHONETIC)
        set(v) = store.edit().putInt("bangla", v).apply()

    /** The layout in use when the keyboard was last open. */
    var layout: Int
        get() = store.getInt("layout", bangla)
        set(v) = store.edit().putInt("layout", v).apply()

    var numberRow: Boolean
        get() = store.getBoolean("numberRow", true)
        set(v) = store.edit().putBoolean("numberRow", v).apply()

    /** Phonetic keys show the Bangla they would produce next, in place of their symbol. */
    var hints: Boolean
        get() = store.getBoolean("hints", false)
        set(v) = store.edit().putBoolean("hints", v).apply()

    /** Keep what is copied for a day. */
    var clips: Boolean
        get() = store.getBoolean("clips", true)
        set(v) = store.edit().putBoolean("clips", v).apply()

    var digits: Int
        get() = store.getInt("digits", 0)
        set(v) = store.edit().putInt("digits", v).apply()
}
