package com.obboy.keyboard

/**
 * Monsoon: white keys on rain teal, with one round kadam-yellow action key. Light falls from
 * above, so each surface has a top and a bottom colour across the whole keyboard.
 */
class Palette(
    val ground: Int,
    val groundTop: Int,
    val keyTop: Int,
    val key: Int,
    /** The bright line where light catches a key's upper edge. */
    val shine: Int,
    val shadow: Int,
    val soft: Int,
    val ink: Int,
    val hint: Int,
    val quiet: Int,
    val accent: Int,
    val quietKey: Int,
    /** Behind the chosen tab or layout. */
    val chosen: Int,
    val numberKey: Int,
    val actionTop: Int,
    val action: Int,
    val onAction: Int,
    val pressed: Int,
    val popup: Int,
    val onPopup: Int,
) {
    companion object {
        private fun c(v: Long) = v.toInt()

        val LIGHT = Palette(
            ground = c(0xFFBAD1D0), groundTop = c(0xFFCFE0DF),
            keyTop = c(0xFFFFFFFF), key = c(0xFFF6FBFA), shine = c(0xFFFFFFFF),
            shadow = c(0x38073A3E), soft = c(0x14073A3E),
            ink = c(0xFF06272B), hint = c(0xFF47696B), quiet = c(0xFF0C3B40), accent = c(0xFF005E64),
            quietKey = c(0xFFA3C0BF), chosen = c(0xFFF6FBFA),
            numberKey = c(0xFFDDEAE9),
            actionTop = c(0xFFFFD257), action = c(0xFFFFBE1A), onAction = c(0xFF06272B), pressed = c(0xFFFFE391),
            popup = c(0xFF0B3338), onPopup = c(0xFFF2FCFB),
        )
        val DARK = Palette(
            ground = c(0xFF041416), groundTop = c(0xFF082022),
            keyTop = c(0xFF1C4147), key = c(0xFF14343A), shine = c(0x1FFFFFFF),
            shadow = c(0x66000000), soft = 0,
            ink = c(0xFFF4FCFB), hint = c(0xFF93B4B5), quiet = c(0xFFC9E2E1), accent = c(0xFF86DCD8),
            quietKey = c(0xFF0C272B), chosen = c(0xFF1C4147),
            numberKey = c(0xFF0C272B),
            actionTop = c(0xFFFFD257), action = c(0xFFFFBE1A), onAction = c(0xFF06272B), pressed = c(0xFF3C6A6E),
            popup = c(0xFF2B5A60), onPopup = c(0xFFFFFFFF),
        )
    }
}
