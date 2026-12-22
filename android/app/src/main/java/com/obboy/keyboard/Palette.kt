package com.obboy.keyboard

/** Monsoon: white keys on rain teal, with a kadam-yellow action key. */
class Palette(
    val ground: Int,
    val key: Int,
    val edge: Int,
    val ink: Int,
    val hint: Int,
    val quiet: Int,
    val quietKey: Int,
    val action: Int,
    val onAction: Int,
    val pressed: Int,
) {
    companion object {
        private fun c(v: Long) = v.toInt()

        val LIGHT = Palette(
            ground = c(0xFFBFD6D5), key = c(0xFFFCFFFE), edge = c(0x2E06272B), ink = c(0xFF06272B),
            hint = c(0xFF005E64), quiet = c(0xFF0C3B40), quietKey = c(0xFFA2C1C0),
            action = c(0xFFFFC629), onAction = c(0xFF06272B), pressed = c(0xFFFFE391),
        )
        val DARK = Palette(
            ground = c(0xFF05181B), key = c(0xFF14363B), edge = 0, ink = c(0xFFF2FCFB),
            hint = c(0xFF86DCD8), quiet = c(0xFFC3E2E0), quietKey = c(0xFF0B262A),
            action = c(0xFFFFC629), onAction = c(0xFF06272B), pressed = c(0xFF5B5023),
        )
    }
}
