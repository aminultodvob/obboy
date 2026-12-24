package com.obboy.keyboard

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.os.Build

/** The faces on the keys and on stickers, each loaded once per weight. */
object Fonts {
    const val LATIN = "Figtree.ttf"
    const val BANGLA = "NotoSansBengali.ttf"

    private val faces = HashMap<String, Typeface>()

    /** Both faces in one, for the pages of the app. Before Android 10 the phone's own font does it. */
    @Synchronized fun page(context: Context, weight: Int): Typeface = faces.getOrPut("page$weight") {
        if (Build.VERSION.SDK_INT < 29) return Typeface.create(Typeface.DEFAULT, if (weight > 600) Typeface.BOLD else Typeface.NORMAL)
        fun font(file: String) = Font.Builder(context.assets, file).setFontVariationSettings("'wght' $weight").setWeight(weight).build()
        Typeface.CustomFallbackBuilder(FontFamily.Builder(font(LATIN)).build())
            .addCustomFallback(FontFamily.Builder(font(BANGLA)).build())
            .setStyle(FontStyle(weight, FontStyle.FONT_SLANT_UPRIGHT)).build()
    }

    /** [weight] 0 for a face that has only one. Any thread may ask. */
    @Synchronized fun get(context: Context, file: String, weight: Int): Typeface = faces.getOrPut("$file$weight") {
        Typeface.Builder(context.assets, file).apply { if (weight > 0) setFontVariationSettings("'wght' $weight") }.build() ?: Typeface.DEFAULT
    }
}
