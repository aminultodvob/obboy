package com.obboy.keyboard

import android.content.Context
import android.content.res.Configuration

/** A soft light on the ground. Place and size are parts of the keyboard's width and height. */
class Glow(val x: Float, val y: Float, val r: Float, val color: Int)

/**
 * One theme. Light falls from above, so most surfaces have a top and a bottom colour. Colours may
 * be see-through: on the glass themes the ground shines through the keys.
 */
class Palette(
    /** Saved in the settings, so never change one. */
    val id: String,
    val name: Int,
    val dark: Boolean,
    val groundTop: Int,
    /** Solid: the system's bar under the keyboard takes it too. */
    val ground: Int,
    val glows: List<Glow> = emptyList(),
    /** Colour of the woven pattern on the ground, or 0. */
    val weave: Int = 0,
    val keyTop: Int,
    val key: Int,
    /** The line where light catches a key's upper edge, or 0. */
    val edge: Int = 0,
    val shadow: Int = 0,
    val soft: Int = 0,
    val radius: Float = 10f,
    val quietKey: Int,
    val numberKey: Int = 0,
    val ink: Int,
    val hint: Int,
    val quiet: Int,
    val accent: Int,
    /** Behind the chosen tab, and cards. */
    val chosen: Int,
    val actionTop: Int,
    val action: Int,
    val onAction: Int,
    val pressed: Int,
    /** Light around a pressed key, or 0. */
    val halo: Int = 0,
    val popup: Int,
    val onPopup: Int,
)

object Themes {
    private fun c(v: Long) = v.toInt()

    /** Rain light: white keys on teal, one kadam-yellow key. */
    private val MONSOON = Palette(
        "monsoon", R.string.theme_monsoon, false,
        groundTop = c(0xFFD6E6E5), ground = c(0xFFB9D1D0),
        glows = listOf(Glow(.1f, 0f, .7f, c(0x80FFFFFF)), Glow(1f, .55f, .6f, c(0x3300898F))),
        keyTop = c(0xFFFFFFFF), key = c(0xFFF6FBFA),
        shadow = c(0x38073A3E), soft = c(0x14073A3E), radius = 11f,
        quietKey = c(0xFFA3C0BF), numberKey = c(0x7AF6FBFA),
        ink = c(0xFF06272B), hint = c(0xFF3F6163), quiet = c(0xFF0C3B40), accent = c(0xFF00555B),
        chosen = c(0xFFF6FBFA),
        actionTop = c(0xFFFFD257), action = c(0xFFFFBE1A), onAction = c(0xFF06272B), pressed = c(0xFFFFE391),
        popup = c(0xFF0B3338), onPopup = c(0xFFF2FCFB),
    )

    /** Moonlight on porcelain: cool white, cobalt ink. */
    private val MOONLIGHT = Palette(
        "moonlight", R.string.theme_moonlight, false,
        groundTop = c(0xFFF3F4F8), ground = c(0xFFDFE2EA),
        glows = listOf(Glow(.85f, 0f, .7f, c(0x66FFFFFF))),
        keyTop = c(0xFFFFFFFF), key = c(0xFFFCFCFE),
        shadow = c(0x2E1B2340), soft = c(0x101B2340), radius = 9f,
        quietKey = c(0xFFCBD0DC),
        ink = c(0xFF12141C), hint = c(0xFF5E6373), quiet = c(0xFF2C3040), accent = c(0xFF2440D8),
        chosen = c(0xFFFFFFFF),
        actionTop = c(0xFF4A66FF), action = c(0xFF2A45E2), onAction = c(0xFFFFFFFF), pressed = c(0xFFCFD8FF),
        popup = c(0xFFFFFFFF), onPopup = c(0xFF12141C),
    )

    /** The clear sky and white clouds of autumn. */
    private val AUTUMN = Palette(
        "autumn", R.string.theme_autumn, false,
        groundTop = c(0xFF9CCBF2), ground = c(0xFFCFE6F8),
        glows = listOf(
            Glow(.16f, .2f, .42f, c(0xD9FFFFFF)), Glow(.44f, .06f, .3f, c(0x99FFFFFF)),
            Glow(.92f, .62f, .5f, c(0xCCFFFFFF)), Glow(.75f, .1f, .5f, c(0x664FA3E3)),
        ),
        keyTop = c(0xD9FFFFFF), key = c(0xBFFFFFFF), edge = c(0xFFFFFFFF),
        shadow = c(0x1F0B3A66), radius = 13f,
        quietKey = c(0x5CFFFFFF), numberKey = c(0x3DFFFFFF),
        ink = c(0xFF08213D), hint = c(0xFF35567A), quiet = c(0xFF12375E), accent = c(0xFF08457F),
        chosen = c(0xCCFFFFFF),
        actionTop = c(0xFF2F86E6), action = c(0xFF1565C4), onAction = c(0xFFFFFFFF), pressed = c(0xFFFFFFFF),
        halo = c(0x662F86E6), popup = c(0xFF0E3A66), onPopup = c(0xFFFFFFFF),
    )

    /** The water lily: petals, and the green of its leaves. */
    private val LILY = Palette(
        "lily", R.string.theme_lily, false,
        groundTop = c(0xFFFCE4EE), ground = c(0xFFF7D3E1),
        glows = listOf(
            Glow(0f, .1f, .55f, c(0x99FFB5D0)), Glow(1f, .3f, .55f, c(0x80FFF4DD)),
            Glow(.5f, .95f, .6f, c(0x66BFE6C6)),
        ),
        keyTop = c(0xF2FFFFFF), key = c(0xD9FFFFFF), edge = c(0xFFFFFFFF),
        shadow = c(0x26901648), radius = 16f,
        quietKey = c(0x66E58FB2), numberKey = c(0x66FFFFFF),
        ink = c(0xFF3A0F24), hint = c(0xFF7B4560), quiet = c(0xFF5A1737), accent = c(0xFFA8104F),
        chosen = c(0xE6FFFFFF),
        actionTop = c(0xFFEE4C8B), action = c(0xFFCC1A60), onAction = c(0xFFFFFFFF), pressed = c(0xFFFFC2D9),
        popup = c(0xFFFFFFFF), onPopup = c(0xFF3A0F24),
    )

    private val MONSOON_NIGHT = Palette(
        "monsoon_night", R.string.theme_monsoon_night, true,
        groundTop = c(0xFF0A2629), ground = c(0xFF041416),
        glows = listOf(Glow(.05f, 0f, .7f, c(0x47107A80)), Glow(1f, .7f, .5f, c(0x26107A80))),
        keyTop = c(0xFF1E464C), key = c(0xFF15373D), edge = c(0x26FFFFFF),
        shadow = c(0x66000000), radius = 11f,
        quietKey = c(0xFF0D2A2F), numberKey = c(0x660D2A2F),
        ink = c(0xFFF4FCFB), hint = c(0xFF93B4B5), quiet = c(0xFFC9E2E1), accent = c(0xFF86DCD8),
        chosen = c(0xFF1C4147),
        actionTop = c(0xFFFFD257), action = c(0xFFFFBE1A), onAction = c(0xFF06272B), pressed = c(0xFF3C6A6E),
        popup = c(0xFF2B5A60), onPopup = c(0xFFFFFFFF),
    )

    /** The night of no moon: true black, which costs an OLED screen nothing, and old gold. */
    private val NEW_MOON = Palette(
        "new_moon", R.string.theme_new_moon, true,
        groundTop = c(0xFF000000), ground = c(0xFF000000),
        keyTop = c(0xFF1D1C1B), key = c(0xFF131211), edge = c(0x33F0D9A8), radius = 9f,
        quietKey = c(0xFF080807),
        ink = c(0xFFF7F1E6), hint = c(0xFF9C9282), quiet = c(0xFFD8CBB2), accent = c(0xFFE9C583),
        chosen = c(0xFF1D1C1B),
        actionTop = c(0xFFF6DFB0), action = c(0xFFCFA051), onAction = c(0xFF1B1206), pressed = c(0xFF54452A),
        halo = c(0x40E9C583), popup = c(0xFF2C2821), onPopup = c(0xFFFFF8EA),
    )

    /** Dusk: the last light behind glass keys. */
    private val DUSK = Palette(
        "dusk", R.string.theme_dusk, true,
        groundTop = c(0xFF561A3C), ground = c(0xFF1A0E2E),
        glows = listOf(
            Glow(.1f, 0f, .75f, c(0xE68F3126)), Glow(.8f, .02f, .6f, c(0xB3852050)),
            Glow(.95f, .6f, .6f, c(0x99502A86)), Glow(.1f, .75f, .55f, c(0x80701F5E)),
        ),
        keyTop = c(0x29FFFFFF), key = c(0x1CFFFFFF), edge = c(0x66FFFFFF), radius = 13f,
        quietKey = c(0x33120820), numberKey = c(0x1F120820),
        ink = c(0xFFFFFFFF), hint = c(0xFFF6DCD8), quiet = c(0xFFFFE9E0), accent = c(0xFFFFD9A0),
        chosen = c(0x38FFFFFF),
        actionTop = c(0xFFFFC27A), action = c(0xFFFF8552), onAction = c(0xFF35101F), pressed = c(0x73FFFFFF),
        halo = c(0x80FFB070), popup = c(0xFF5B2A5C), onPopup = c(0xFFFFFFFF),
    )

    /** The paint on a rickshaw's hood: peacock blue, hot pink, marigold. */
    private val RICKSHAW = Palette(
        "rickshaw", R.string.theme_rickshaw, true,
        groundTop = c(0xFF0B1E57), ground = c(0xFF070D2B),
        glows = listOf(
            Glow(0f, .05f, .55f, c(0xB3A3155C)), Glow(1f, .1f, .6f, c(0x99006D7A)),
            Glow(.55f, .9f, .6f, c(0x663B2BC4)),
        ),
        keyTop = c(0x26FFFFFF), key = c(0x1AFFFFFF), edge = c(0x5982E9FF), radius = 12f,
        quietKey = c(0x40030720), numberKey = c(0x26030720),
        ink = c(0xFFFFFFFF), hint = c(0xFFCBDAF7), quiet = c(0xFFE0E9FF), accent = c(0xFFFFD84A),
        chosen = c(0x33FFFFFF),
        actionTop = c(0xFFFFE066), action = c(0xFFFFC21A), onAction = c(0xFF1A1036), pressed = c(0xCCE01F78),
        halo = c(0xB3FF3D94), popup = c(0xFFD01C70), onPopup = c(0xFFFFFFFF),
    )

    /** Jamdani cloth: ivory thread woven through indigo. */
    private val JAMDANI = Palette(
        "jamdani", R.string.theme_jamdani, true,
        groundTop = c(0xFF1D2754), ground = c(0xFF131A3B), weave = c(0x33EBDDBF),
        keyTop = c(0xFF33407A), key = c(0xFF283364), edge = c(0x40F2E6CC),
        shadow = c(0x66060A1E), radius = 7f,
        quietKey = c(0xFF1A2249), numberKey = c(0xFF1A2249),
        ink = c(0xFFFBF5E7), hint = c(0xFFB9B9CC), quiet = c(0xFFE6DDC8), accent = c(0xFFF3DFB0),
        chosen = c(0xFF33407A),
        actionTop = c(0xFFFBF1DA), action = c(0xFFE8D5AB), onAction = c(0xFF1A2249), pressed = c(0xFF5D6AA6),
        popup = c(0xFF47558F), onPopup = c(0xFFFFFAEE),
    )

    /** A slate: letters alone, no boxes around them. */
    private val SLATE = Palette(
        "slate", R.string.theme_slate, true,
        groundTop = c(0xFF22262B), ground = c(0xFF1B1E22),
        keyTop = 0, key = 0, radius = 14f, quietKey = 0,
        ink = c(0xFFF4F6F8), hint = c(0xFF8F98A3), quiet = c(0xFFC3CAD2), accent = c(0xFF7FE3B0),
        chosen = c(0xFF31373E),
        actionTop = c(0xFF8AEBBB), action = c(0xFF5FD69C), onAction = c(0xFF08261A), pressed = c(0xFF454D57),
        popup = c(0xFF3A424B), onPopup = c(0xFFFFFFFF),
    )

    val ALL = listOf(MOONLIGHT, NEW_MOON, DUSK, JAMDANI, RICKSHAW, AUTUMN, LILY, SLATE, MONSOON, MONSOON_NIGHT)

    private fun byId(id: String, dark: Boolean) =
        ALL.firstOrNull { it.id == id && it.dark == dark } ?: if (dark) MONSOON_NIGHT else MONSOON

    private fun night(context: Context) = context.resources.configuration.uiMode and
        Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    fun current(context: Context): Palette = Prefs(context).run {
        val dark = if (autoTheme) night(context) else darkTheme
        byId(if (dark) nightTheme else dayTheme, dark)
    }

    /**
     * Shows at once, whatever the phone's own mode is. The last light and the last dark theme are
     * both remembered, for when the keyboard follows the phone.
     */
    fun choose(context: Context, p: Palette) = Prefs(context).run {
        if (p.dark) nightTheme = p.id else dayTheme = p.id
        if (p.dark != night(context)) autoTheme = false
        darkTheme = p.dark
    }

    fun follow(context: Context, on: Boolean) = Prefs(context).run {
        darkTheme = current(context).dark
        autoTheme = on
    }
}
