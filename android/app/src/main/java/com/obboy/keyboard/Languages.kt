package com.obboy.keyboard

import android.app.Activity
import android.app.LocaleManager
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** The app speaks the phone's language until someone picks another. From Android 13 on the phone itself remembers it. */
object Languages {
    fun isBangla(a: Activity) = a.resources.configuration.locales[0].language == "bn"

    fun choose(a: Activity, tag: String) {
        Prefs(a).language = tag
        if (Build.VERSION.SDK_INT >= 33) a.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        else a.recreate()
    }

    /** Call before the activity reads anything of its resources. */
    fun speak(a: Activity, tag: String) {
        if (Build.VERSION.SDK_INT >= 33 || tag.isEmpty()) return
        a.applyOverrideConfiguration(Configuration().apply {
            // 0 leaves the size of the letters as the phone has it.
            fontScale = 0f
            setLocale(Locale.forLanguageTag(tag))
        })
    }
}
