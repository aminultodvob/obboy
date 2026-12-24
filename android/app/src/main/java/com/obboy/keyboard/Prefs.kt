package com.obboy.keyboard

import android.content.Context
import android.content.SharedPreferences

/** Settings only, never typed text. Readable before the first unlock after a restart. */
class Prefs(private val context: Context) {
    val store: SharedPreferences =
        context.createDeviceProtectedStorageContext().getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** How far the first run went. */
    var welcome: Int
        get() = store.getInt("welcome", NEVER)
        set(v) = store.edit().putInt("welcome", v).apply()

    /** The language of the app's own pages, empty for the phone's. */
    var language: String
        get() = store.getString("language", null).orEmpty()
        set(v) = store.edit().putString("language", v).apply()

    /** The practice lessons that were finished, as "layout-number". */
    var lessons: Set<String>
        get() = store.getStringSet("lessons", null).orEmpty()
        set(v) = store.edit().putStringSet("lessons", v).apply()

    /** The layout in use when the keyboard was last open. */
    var layout: Int
        get() = store.getInt("layout", Core.PHONETIC)
        set(v) = store.edit().putInt("layout", v).apply()

    var dayTheme: String
        get() = store.getString("dayTheme", null) ?: "muslin"
        set(v) = store.edit().putString("dayTheme", v).apply()

    var nightTheme: String
        get() = store.getString("nightTheme", null) ?: "kohl"
        set(v) = store.edit().putString("nightTheme", v).apply()

    /** The keyboard goes light and dark with the phone. */
    var autoTheme: Boolean
        get() = store.getBoolean("autoTheme", true)
        set(v) = store.edit().putBoolean("autoTheme", v).apply()

    /** Which of the two to wear when it does not. */
    var darkTheme: Boolean
        get() = store.getBoolean("darkTheme", false)
        set(v) = store.edit().putBoolean("darkTheme", v).apply()

    /** The themes the owner made, as JSON. */
    var ownThemes: String
        get() = store.getString("ownThemes", null) ?: "[]"
        set(v) = store.edit().putString("ownThemes", v).apply()

    /** Boxes around the letters. */
    var keyShapes: Boolean
        get() = store.getBoolean("keyShapes", true)
        set(v) = store.edit().putBoolean("keyShapes", v).apply()

    var numberRow: Boolean
        get() = store.getBoolean("numberRow", true)
        set(v) = store.edit().putBoolean("numberRow", v).apply()

    /** A key for changing the layout, beside sliding the space bar. */
    var languageKey: Boolean
        get() = store.getBoolean("languageKey", false)
        set(v) = store.edit().putBoolean("languageKey", v).apply()

    /** Height of the keys, in percent of the usual. */
    var height: Int
        get() = store.getInt("height", 100)
        set(v) = store.edit().putInt("height", v).apply()

    /** The same with the phone on its side. As upright until it is changed there. */
    var heightSide: Int
        get() = store.getInt("heightSide", height)
        set(v) = store.edit().putInt("heightSide", v).apply()

    /** The one for how the phone is held now. */
    var heightNow: Int
        get() = if (onItsSide) heightSide else height
        set(v) = if (onItsSide) heightSide = v else height = v

    val onItsSide get() = context.resources.displayMetrics.run { widthPixels > heightPixels }

    /** Larger letters on the same keys. On from the start where the phone's own letters are. */
    var large: Boolean
        get() = store.getBoolean("large", context.resources.configuration.fontScale >= 1.3f)
        set(v) = store.edit().putBoolean("large", v).apply()

    /** Phonetic keys show the Bangla they would produce next, in place of their symbol. */
    var hints: Boolean
        get() = store.getBoolean("hints", false)
        set(v) = store.edit().putBoolean("hints", v).apply()

    /** Offer words above the keys. */
    var suggest: Boolean
        get() = store.getBoolean("suggest", true)
        set(v) = store.edit().putBoolean("suggest", v).apply()

    /** The space bar takes the best word, not the exact spelling. */
    var smart: Boolean
        get() = store.getBoolean("smart", true)
        set(v) = store.edit().putBoolean("smart", v).apply()

    /** Remember the words this person uses. */
    var learn: Boolean
        get() = store.getBoolean("learn", true)
        set(v) = store.edit().putBoolean("learn", v).apply()

    /** Keep what is copied for a day. */
    var clips: Boolean
        get() = store.getBoolean("clips", true)
        set(v) = store.edit().putBoolean("clips", v).apply()

    /** The folder with the phone's screenshots, as the person allowed it. Empty without. */
    var shots: String
        get() = store.getString("shots", null).orEmpty()
        set(v) = store.edit().putString("shots", v).apply()

    /** How often a screenshot was offered above the keys before we were shown the folder. */
    var shotsTold: Int
        get() = store.getInt("shotsTold", 0)
        set(v) = store.edit().putInt("shotsTold", v).apply()

    var digits: Int
        get() = store.getInt("digits", 0)
        set(v) = store.edit().putInt("digits", v).apply()

    /** Small signs in the corners of keys: 0 as the theme has it, 1 always, 2 never. */
    var signs: Int
        get() = store.getInt("signs", 0)
        set(v) = store.edit().putInt("signs", v).apply()

    /** One hand: 0 both, 1 the keys stand to the left, 2 to the right. */
    var hand: Int
        get() = store.getInt("hand", 0)
        set(v) = store.edit().putInt("hand", v).apply()

    /** The side the keys go to when one hand is asked for again: the one it was last. */
    var thumb: Int
        get() = store.getInt("thumb", 2)
        set(v) = store.edit().putInt("thumb", v).apply()

    /** 0 none, 1 light, 2 as the phone does it, 3 strong. */
    var buzz: Int
        get() = store.getInt("buzz", 2)
        set(v) = store.edit().putInt("buzz", v).apply()

    /** Loudness of the keys in percent, 0 for silence. */
    var sound: Int
        get() = store.getInt("sound", 0)
        set(v) = store.edit().putInt("sound", v).apply()

    /** A microphone above the keys. */
    var voice: Boolean
        get() = store.getBoolean("voice", true)
        set(v) = store.edit().putBoolean("voice", v).apply()

    companion object {
        const val NEVER = 0
        const val STARTED = 1
        const val DONE = 2
    }
}
