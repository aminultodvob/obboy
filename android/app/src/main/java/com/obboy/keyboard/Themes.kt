package com.obboy.keyboard

import android.content.Context
import android.content.res.Configuration
import java.io.File

/** A soft light on the ground. Place and size are parts of the keyboard's width and height. */
class Glow(val x: Float, val y: Float, val r: Float, val color: Int)

/**
 * One theme. Light falls from above, so most surfaces have a top and a bottom colour. Colours may
 * be see-through: on the glass themes the ground shines through the keys.
 */
data class Palette(
    /** Saved in the settings, so never change one. */
    val id: String,
    val name: Int = 0,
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
    /** A picture under the keys: one we drew, or the owner's own. */
    val scene: Scene? = null,
    val photo: File? = null,
    /** Laid over the picture, and once more behind the suggestions. */
    val veil: Int = 0,
    val stripVeil: Int = 0,
    /** Small signs on the number row, where they need their own colour. */
    val numberHint: Int = hint,
    /** Its own name, for a theme the owner made. */
    val label: String = "",
    private val onGround: Palette? = null,
    /** As little on the keys as will do: no small signs, no arrows. */
    val calm: Boolean = false,
) {
    /** The colours for writing on the ground itself, for themes whose keys are nothing like it. */
    val page: Palette get() = onGround ?: this

    /** For the pages of the app, where names stand on the ground itself: its colours without the picture. */
    val wall: Palette get() = when {
        photo != null -> copy(photo = null, ground = groundTop, veil = 0, stripVeil = 0)
        scene != null -> copy(scene = null)
        else -> this
    }

    fun title(context: Context): String = if (name != 0) context.getString(name) else label

    /** The same theme without boxes around the letters. */
    val bare: Palette by lazy {
        val on = page
        // With no key under a letter the picture has to step back.
        val calm = if (scene != null || photo != null) Shade.alpha(ground, 0x59) else 0
        val small = if (scene != null) on.quiet else Shade.readable(on.hint, listOf(groundTop, ground), 4.9f)
        copy(
            keyTop = 0, key = 0, edge = 0, shadow = 0, soft = 0, quietKey = 0, numberKey = 0,
            ink = on.ink, hint = small, quiet = on.quiet, accent = on.accent,
            numberHint = small,
            veil = if (calm == 0) veil else calm.let { if (veil == 0) it else Shade.stack(it, veil) },
        )
    }
}

object Themes {
    private fun c(v: Long) = v.toInt()

    /** Muslin: unbleached cotton and brown ink. */
    private val MUSLIN = Palette(
        "muslin", R.string.theme_muslin, false, calm = true,
        groundTop = c(0xFFF1ECE3), ground = c(0xFFEDE7DD),
        keyTop = c(0xFFFBF8F2), key = c(0xFFFBF8F2), shadow = c(0x1F5B4630), radius = 12f,
        quietKey = 0, numberKey = 0,
        ink = c(0xFF332E29), hint = c(0xFF6E665C), quiet = c(0xFF504942), accent = c(0xFF85522F),
        chosen = c(0xFFFBF8F2),
        actionTop = c(0xFF85522F), action = c(0xFF85522F), onAction = c(0xFFFFFAF2), pressed = c(0xFFE3D8C7),
        popup = c(0xFFFFFDF9), onPopup = c(0xFF332E29),
    )

    /** Dew on young rice. */
    private val DEW = Palette(
        "dew", R.string.theme_dew, false, calm = true,
        groundTop = c(0xFFE6EBE4), ground = c(0xFFE1E7DF),
        keyTop = c(0xFFF6F9F4), key = c(0xFFF6F9F4), shadow = c(0x1F2C4636), radius = 12f,
        quietKey = 0, numberKey = 0,
        ink = c(0xFF26312B), hint = c(0xFF5C6A61), quiet = c(0xFF3F4D45), accent = c(0xFF3B6650),
        chosen = c(0xFFF6F9F4),
        actionTop = c(0xFF4A7560), action = c(0xFF4A7560), onAction = c(0xFFFFFFFF), pressed = c(0xFFCCDACE),
        popup = c(0xFFFCFEFB), onPopup = c(0xFF26312B),
    )

    /** A misty winter morning. */
    private val MIST = Palette(
        "mist", R.string.theme_mist, false, calm = true,
        groundTop = c(0xFFE5E9ED), ground = c(0xFFE0E5EA),
        keyTop = c(0xFFF6F8FA), key = c(0xFFF6F8FA), shadow = c(0x1F2B3C4E), radius = 12f,
        quietKey = 0, numberKey = 0,
        ink = c(0xFF262E37), hint = c(0xFF5C6773), quiet = c(0xFF414C58), accent = c(0xFF3E5E7E),
        chosen = c(0xFFF6F8FA),
        actionTop = c(0xFF4E6E8E), action = c(0xFF4E6E8E), onAction = c(0xFFFFFFFF), pressed = c(0xFFCBD6E1),
        popup = c(0xFFFCFDFE), onPopup = c(0xFF262E37),
    )

    /** Sandalwood paste. */
    private val SANDAL = Palette(
        "sandal", R.string.theme_sandal, false, calm = true,
        groundTop = c(0xFFF1E7E2), ground = c(0xFFEDE1DC),
        keyTop = c(0xFFFBF5F2), key = c(0xFFFBF5F2), shadow = c(0x1F5E3A34), radius = 12f,
        quietKey = 0, numberKey = 0,
        ink = c(0xFF3A2B2A), hint = c(0xFF75605D), quiet = c(0xFF57423F), accent = c(0xFF8C4A45),
        chosen = c(0xFFFBF5F2),
        actionTop = c(0xFF9A5750), action = c(0xFF9A5750), onAction = c(0xFFFFFFFF), pressed = c(0xFFE6CFC8),
        popup = c(0xFFFFFBF9), onPopup = c(0xFF3A2B2A),
    )

    /** Kohl, and lamplight on brass. */
    private val KOHL = Palette(
        "kohl", R.string.theme_kohl, true, calm = true,
        groundTop = c(0xFF1B1A19), ground = c(0xFF181716),
        keyTop = c(0xFF262422), key = c(0xFF262422), radius = 12f,
        quietKey = 0, numberKey = 0,
        ink = c(0xFFE8E1D6), hint = c(0xFF9C9388), quiet = c(0xFFC9C0B4), accent = c(0xFFDCC197),
        chosen = c(0xFF2B2926),
        actionTop = c(0xFFDCC197), action = c(0xFFDCC197), onAction = c(0xFF2A2115), pressed = c(0xFF443E36),
        popup = c(0xFF36322D), onPopup = c(0xFFF2EBE0),
    )

    /** Late, when the street is quiet. */
    private val STILL_NIGHT = Palette(
        "still_night", R.string.theme_still_night, true, calm = true,
        groundTop = c(0xFF161A21), ground = c(0xFF13171D),
        keyTop = c(0xFF1F252D), key = c(0xFF1F252D), radius = 12f,
        quietKey = 0, numberKey = 0,
        ink = c(0xFFDDE4EC), hint = c(0xFF8D98A5), quiet = c(0xFFBAC5D1), accent = c(0xFFA9C3DE),
        chosen = c(0xFF252C35),
        actionTop = c(0xFFA9C3DE), action = c(0xFFA9C3DE), onAction = c(0xFF14212E), pressed = c(0xFF36424F),
        popup = c(0xFF2D3641), onPopup = c(0xFFEAF0F6),
    )

    /** The sal forest after sunset. */
    private val SAL = Palette(
        "sal", R.string.theme_sal, true, calm = true,
        groundTop = c(0xFF151B18), ground = c(0xFF121815),
        keyTop = c(0xFF1D2622), key = c(0xFF1D2622), radius = 12f,
        quietKey = 0, numberKey = 0,
        ink = c(0xFFDEE6E0), hint = c(0xFF8B9A91), quiet = c(0xFFB8C6BD), accent = c(0xFFA6CBB2),
        chosen = c(0xFF232D28),
        actionTop = c(0xFFA6CBB2), action = c(0xFFA6CBB2), onAction = c(0xFF13241A), pressed = c(0xFF34443B),
        popup = c(0xFF2B3731), onPopup = c(0xFFEAF1EC),
    )

    /** Coffee, and the clay cup. */
    private val COFFEE = Palette(
        "coffee", R.string.theme_coffee, true, calm = true,
        groundTop = c(0xFF1F1816), ground = c(0xFF1B1513),
        keyTop = c(0xFF2A211E), key = c(0xFF2A211E), radius = 12f,
        quietKey = 0, numberKey = 0,
        ink = c(0xFFEBDFD6), hint = c(0xFFA39389), quiet = c(0xFFCFC0B5), accent = c(0xFFE0B093),
        chosen = c(0xFF302622),
        actionTop = c(0xFFE0B093), action = c(0xFFE0B093), onAction = c(0xFF301C11), pressed = c(0xFF4A3930),
        popup = c(0xFF3B2F2A), onPopup = c(0xFFF5EAE2),
    )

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

    private val RIVER = Palette(
        "river", R.string.theme_river, true, scene = Scene.RIVER,
        groundTop = c(0xFF0A1330),
        ground = c(0xFF0A1228),
        keyTop = c(0x660B1636),
        key = c(0x800B1636),
        edge = c(0x4DBBD0F0),
        radius = 11f,
        quietKey = c(0x99060D22),
        numberKey = c(0x59060D22),
        ink = c(0xFFFFFFFF),
        hint = c(0xFFD6E0F4),
        quiet = c(0xFFE6EDFB),
        accent = c(0xFFFFE0A3),
        chosen = c(0x33FFFFFF),
        actionTop = c(0xFFFBE7B5),
        action = c(0xFFF1D58F),
        onAction = c(0xFF141B33),
        pressed = c(0x80F1DDA4),
        halo = c(0x66F1DDA4),
        popup = c(0xFF2B3D6B),
        onPopup = c(0xFFFFFFFF),
    )

    private val CRESCENT = Palette(
        "eid", R.string.theme_eid, true, scene = Scene.CRESCENT,
        groundTop = c(0xFF071B2B),
        ground = c(0xFF0D3338),
        keyTop = c(0x73062029),
        key = c(0x73062029),
        edge = c(0x59EFD9A0),
        radius = 13f,
        quietKey = c(0xA6041820),
        numberKey = c(0x66041820),
        ink = c(0xFFFFFFFF),
        hint = c(0xFFE9EFE6),
        quiet = c(0xFFF1EBD8),
        accent = c(0xFFFFE3A0),
        chosen = c(0x33FFFFFF),
        actionTop = c(0xFFFFE0A0),
        action = c(0xFFEDBB5C),
        onAction = c(0xFF0B2730),
        pressed = c(0x80EDBB5C),
        halo = c(0x80FFC66B),
        popup = c(0xFF17545A),
        onPopup = c(0xFFFFFFFF),
    )

    private val ALPONA = Palette(
        "alpona", R.string.theme_alpona, true, scene = Scene.ALPONA,
        groundTop = c(0xFF7E1420),
        ground = c(0xFF5A0C18),
        keyTop = c(0x66480610),
        key = c(0x73480610),
        edge = c(0x4DF6E3CF),
        radius = 9f,
        quietKey = c(0x99360409),
        numberKey = c(0x73360409),
        ink = c(0xFFFFFFFF),
        hint = c(0xFFFFE9DC),
        quiet = c(0xFFFFEEE0),
        accent = c(0xFFFFDF9E),
        chosen = c(0x2EFFFFFF),
        actionTop = c(0xFFFFF4E4),
        action = c(0xFFF6E3CF),
        onAction = c(0xFF6B0F1B),
        pressed = c(0x80F6D9B0),
        halo = c(0x59FFD9A0),
        popup = c(0xFF9E2430),
        onPopup = c(0xFFFFFFFF),
    )

    private val PADDY = Palette(
        "paddy", R.string.theme_paddy, true, scene = Scene.PADDY,
        groundTop = c(0xFF073B2C),
        ground = c(0xFF052A1D),
        keyTop = c(0x66032418),
        key = c(0x80032418),
        edge = c(0x40CFF5DD),
        radius = 10f,
        quietKey = c(0xA6021A11),
        numberKey = c(0x66021A11),
        ink = c(0xFFFFFFFF),
        hint = c(0xFFDDF2E5),
        quiet = c(0xFFE3F5EA),
        accent = c(0xFFFFE08A),
        chosen = c(0x2EFFFFFF),
        actionTop = c(0xFFE8424F),
        action = c(0xFFC5202F),
        onAction = c(0xFFFFFFFF),
        pressed = c(0x99C5202F),
        halo = c(0x80E8424F),
        popup = c(0xFF12613F),
        onPopup = c(0xFFFFFFFF),
    )

    private val PITCH = Palette(
        "pitch", R.string.theme_pitch, true, scene = Scene.PITCH,
        groundTop = c(0xFF0D4A2B),
        ground = c(0xFF0B4125),
        keyTop = c(0x59042513),
        key = c(0x66042513),
        edge = c(0x40EFFBE6),
        radius = 8f,
        quietKey = c(0x99031C0E),
        numberKey = c(0x73031C0E),
        ink = c(0xFFFFFFFF),
        hint = c(0xFFE8F7E6),
        quiet = c(0xFFEEFAEA),
        accent = c(0xFFF6FF9E),
        chosen = c(0x33FFFFFF),
        actionTop = c(0xFFFFFFFF),
        action = c(0xFFEAF2E4),
        onAction = c(0xFF0B3A20),
        pressed = c(0x80FFFFFF),
        popup = c(0xFF1D7A49),
        onPopup = c(0xFFFFFFFF),
    )

    private val FLAME_TREE = Palette(
        "flame_tree", R.string.theme_flame_tree, false, scene = Scene.FLAME_TREE,
        groundTop = c(0xFFFFF3DF),
        ground = c(0xFFFBD6B4),
        keyTop = c(0xCCFFFFFF),
        key = c(0xBFFFFFFF),
        edge = c(0xFFFFFFFF),
        shadow = c(0x1F7A2A10),
        radius = 12f,
        quietKey = c(0x99FFE3C9),
        numberKey = c(0x99FFF3E4),
        ink = c(0xFF3A1408),
        hint = c(0xFF6B3A26),
        quiet = c(0xFF4E1D0D),
        accent = c(0xFF9A2410),
        chosen = c(0xCCFFFFFF),
        actionTop = c(0xFFEE5A34),
        action = c(0xFFCF3319),
        onAction = c(0xFFFFFFFF),
        pressed = c(0xFFFFC4A8),
        popup = c(0xFF6A1F10),
        onPopup = c(0xFFFFFFFF),
    )

    private val KASH = Palette(
        "kash", R.string.theme_kash, false, scene = Scene.KASH,
        groundTop = c(0xFFDCEBF7),
        ground = c(0xFFD9D9BC),
        keyTop = c(0xC7FFFFFF),
        key = c(0xB8FFFFFF),
        edge = c(0xFFFFFFFF),
        shadow = c(0x1F4A4A2A),
        radius = 14f,
        quietKey = c(0x99E3E6D2),
        numberKey = c(0x80FFFFFF),
        ink = c(0xFF23291A),
        hint = c(0xFF4F573F),
        quiet = c(0xFF343C27),
        accent = c(0xFF2F5A7A),
        chosen = c(0xCCFFFFFF),
        actionTop = c(0xFF4C83A8),
        action = c(0xFF2F6489),
        onAction = c(0xFFFFFFFF),
        pressed = c(0xFFFFE7B8),
        popup = c(0xFF38422A),
        onPopup = c(0xFFFFFFFF),
    )

    private val HILLS = Palette(
        "hills", R.string.theme_hills, false, scene = Scene.HILLS,
        groundTop = c(0xFFF7E3D7),
        ground = c(0xFFC9D6E2),
        keyTop = c(0xBFFFFFFF),
        key = c(0xB3FFFFFF),
        edge = c(0xFFFFFFFF),
        shadow = c(0x1F1C3550),
        radius = 11f,
        quietKey = c(0x8CD9E4EE),
        numberKey = c(0x80FFFFFF),
        ink = c(0xFF14263A),
        hint = c(0xFF3D5268),
        quiet = c(0xFF21384F),
        accent = c(0xFF8A3B12),
        chosen = c(0xCCFFFFFF),
        actionTop = c(0xFFF0995C),
        action = c(0xFFD9772F),
        onAction = c(0xFF23100A),
        pressed = c(0xFFFFDDC0),
        popup = c(0xFF22405C),
        onPopup = c(0xFFFFFFFF),
    )

    /** Quiet colours for long writing: no pure white, no pure black, one accent. */
    val CALM = listOf(MUSLIN, KOHL, DEW, STILL_NIGHT, MIST, SAL, SANDAL, COFFEE)
    val SCENES = listOf(RIVER, FLAME_TREE, CRESCENT, KASH, PADDY, HILLS, ALPONA, PITCH)
    val LIGHTS = listOf(MOONLIGHT, NEW_MOON, DUSK, JAMDANI, RICKSHAW, AUTUMN, LILY, SLATE, MONSOON, MONSOON_NIGHT)
    val COLOURS = Recipe.COLOURS.map { it.palette }
    val ALL = CALM + SCENES + LIGHTS + COLOURS

    /** Those the owner made come first. */
    fun all(context: Context) = Recipes.own(context).map { it.palette } + ALL

    private fun byId(context: Context, id: String, dark: Boolean) =
        ALL.firstOrNull { it.id == id && it.dark == dark }
            ?: Recipes.own(context).firstOrNull { it.id == id && it.palette.dark == dark }?.palette
            ?: if (dark) MONSOON_NIGHT else MONSOON

    private fun night(context: Context) = context.resources.configuration.uiMode and
        Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    fun current(context: Context): Palette = Prefs(context).run {
        val dark = if (autoTheme) night(context) else darkTheme
        byId(context, if (dark) nightTheme else dayTheme, dark).let { if (keyShapes) it else it.bare }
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
