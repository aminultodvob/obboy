package com.obboy.keyboard

import android.content.Context
import android.graphics.Typeface

/** The two faces on the keys, each loaded once per weight. */
object Fonts {
    const val LATIN = "Figtree.ttf"
    const val BANGLA = "NotoSansBengali.ttf"

    private val faces = HashMap<String, Typeface>()

    fun get(context: Context, file: String, weight: Int): Typeface = faces.getOrPut("$file$weight") {
        Typeface.Builder(context.assets, file).setFontVariationSettings("'wght' $weight").build() ?: Typeface.DEFAULT
    }
}
