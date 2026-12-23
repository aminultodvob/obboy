package com.obboy.keyboard

import android.content.Context
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * A theme as its owner chose it: a few colours, or a photo. The rest of the palette follows from
 * them, and every letter comes out readable, whatever was chosen.
 */
data class Recipe(
    val id: String,
    val name: Int = 0,
    val label: String = "",
    val ground: Int,
    val key: Int,
    /** How solid the keys are, 0 to 255. */
    val solid: Int = 255,
    /** The keys at the sides, or 0 to follow the ground. */
    val side: Int = 0,
    /** The action key, and what is highlighted. */
    val action: Int,
    /** The letters, or 0 for whichever of light and dark reads best. */
    val ink: Int = 0,
    val radius: Float = 10f,
    val photo: File? = null,
    /** How far the photo is darkened, 0 to 255, and the darkest and lightest that is in it. */
    val dim: Int = 90,
    val low: Int = 0,
    val high: Int = 0,
) {
    val palette: Palette by lazy(::cook)

    private fun cook(): Palette {
        val ground = Shade.firm(ground, 7f)
        val key = Shade.firm(key, 7f)
        val side = if (side == 0) 0 else Shade.firm(side, 6.6f)
        val action = Shade.firm(action, 5.2f)
        val veil = if (photo == null) 0 else Shade.alpha(Color.BLACK, dim)
        val grounds = if (photo == null) listOf(ground, Shade.mix(ground, Color.WHITE, .05f))
        else listOf(low, high).map { Shade.over(veil, it) }
        fun on(color: Int) = grounds.map { Shade.over(color, it) }
        fun best(color: Int, tint: Int) = listOf(Shade.mix(Color.WHITE, tint, .05f), Shade.mix(Color.BLACK, tint, .14f))
            .maxBy { Shade.worst(it, on(color)) }

        // Over a photo a key may have to be more solid than asked for its letter to be read.
        var skin = Shade.alpha(key, solid)
        while (solid < 255 && Shade.worst(best(skin, key), on(skin)) < 6f && skin ushr 24 < 250) skin = Shade.alpha(key, (skin ushr 24) + 6)
        val letters = Shade.readable(if (ink == 0) best(skin, key) else ink, on(skin), 5.6f)
        val middle = on(skin).last()

        val edge = if (side != 0) side else if (photo != null) key else ground
        var flank = Shade.alpha(if (side != 0) side else Shade.firm(Shade.mix(edge, Color.BLACK, .18f), 6.6f), if (photo == null) 255 else maxOf(skin ushr 24, 60))
        while (flank ushr 24 < 250 && Shade.worst(best(flank, edge), on(flank)) < 5f) flank = Shade.alpha(flank, (flank ushr 24) + 6)
        val sides = on(flank)
        val quiet = Shade.readable(if (ink == 0) best(flank, edge) else ink, sides, 5f)

        // What is written on the ground itself: suggestions, panels, the pages of the app.
        // Behind them a photo is calmed with black or white, whichever has to do less.
        fun calm(by: Int, ink: Int): Int {
            var c = Shade.alpha(by, 0)
            while (Shade.worst(ink, grounds.map { Shade.over(c, it) }) < 7f && c ushr 24 < 250) c = Shade.alpha(by, (c ushr 24) + 6)
            return c
        }
        val strip = if (photo == null) 0 else listOf(calm(Color.BLACK, Color.WHITE), calm(Color.WHITE, Color.BLACK)).minBy { it ushr 24 }
        val open = grounds.map { Shade.over(strip, it) }
        val dark = Shade.worst(Color.WHITE, open) >= Shade.worst(Color.BLACK, open)
        val plain = if (dark) Shade.mix(Color.WHITE, ground, .05f) else Shade.mix(Color.BLACK, ground, .14f)
        val card = Shade.alpha(Color.WHITE, if (dark) 22 else 150)
        val cards = open + open.map { Shade.over(card, it) }
        val press = Shade.mix(middle, action, .45f)
        val onAction = Shade.readable(best(action, action), listOf(action), 4.6f)
        val popup = Shade.mix(if (photo == null) key else Color.BLACK, action, .12f) or (255 shl 24)
        val page = Palette(
            id, name, dark, groundTop = if (photo == null) open.last() else Shade.mix(open[0], open[1], .4f), ground = if (photo == null) ground else Shade.mix(grounds[0], grounds[1], .3f),
            keyTop = card, key = card, quietKey = card, numberKey = card, radius = radius,
            ink = Shade.readable(plain, cards, 6f), hint = Shade.readable(Shade.mix(plain, open[0], .3f), cards, 4.6f),
            quiet = Shade.readable(plain, cards, 5.6f), accent = Shade.readable(action, cards, 4.6f),
            chosen = card, actionTop = action, action = action, onAction = onAction, pressed = Shade.alpha(action, 90),
            popup = popup, onPopup = Shade.readable(Color.WHITE, listOf(popup), 4.6f), label = label,
            photo = photo, veil = veil, stripVeil = strip,
        )
        val flat = skin ushr 24 == 255
        return page.copy(
            groundTop = if (photo == null) Shade.mix(ground, Color.WHITE, .05f) else page.groundTop,
            keyTop = skin, key = if (flat) Shade.mix(skin, if (Color.luminance(letters) > Color.luminance(key)) Color.BLACK else Color.WHITE, .06f) else skin,
            edge = if (dark && skin ushr 24 > 20) 0x33FFFFFF else 0,
            shadow = if (flat && photo == null) Shade.alpha(Shade.mix(ground, Color.BLACK, .75f), 60) else 0,
            quietKey = flank, numberKey = flank,
            ink = letters, hint = Shade.readable(Shade.mix(letters, middle, .28f), on(skin), 4.8f),
            quiet = Shade.readable(quiet, sides, 4.7f),
            numberHint = Shade.readable(Shade.mix(quiet, sides[0], .25f), sides, 4.7f),
            accent = Shade.readable(action, on(skin) + sides, 4.6f),
            actionTop = Shade.mix(action, Color.WHITE, if (Color.luminance(onAction) > .5f) 0f else .15f),
            pressed = press, onGround = page,
        )
    }

    fun json(): JSONObject = JSONObject().put("id", id).put("label", label).put("ground", ground).put("key", key)
        .put("solid", solid).put("side", side).put("action", action).put("ink", ink).put("radius", radius.toDouble())
        .put("photo", photo?.name ?: "").put("dim", dim).put("low", low).put("high", high)

    companion object {
        fun of(o: JSONObject, photos: File) = Recipe(
            o.getString("id"), 0, o.getString("label"), o.getInt("ground"), o.getInt("key"), o.getInt("solid"),
            o.getInt("side"), o.getInt("action"), o.getInt("ink"), o.getDouble("radius").toFloat(),
            o.getString("photo").ifEmpty { null }?.let { File(photos, it) }, o.getInt("dim"), o.getInt("low"), o.getInt("high"),
        )

        private fun colours(id: String, name: Int, ground: Long, key: Long, side: Long, action: Long, radius: Float) =
            Recipe(id, name, "", ground.toInt(), key.toInt(), 255, side.toInt(), action.toInt(), radius = radius)

        /** Flowers, fruit, birds and paper. Each is also where a theme of one's own can start. */
        val COLOURS = listOf(
            colours("tea", R.string.theme_tea, 0xFFCFE0C3, 0xFFF7FBF1, 0xFFA9C79A, 0xFF2F6B3A, 12f),
            colours("aparajita", R.string.theme_aparajita, 0xFF1B2A8C, 0xFF3448C5, 0xFF16216E, 0xFFFFE27A, 11f),
            colours("shiuli", R.string.theme_shiuli, 0xFFF6EDE4, 0xFFFFFFFF, 0xFFFAD9BF, 0xFFD9551A, 14f),
            colours("joba", R.string.theme_joba, 0xFF111014, 0xFF211E24, 0xFF19171C, 0xFFF0425F, 10f),
            colours("palash", R.string.theme_palash, 0xFF7A2411, 0xFFB83E1C, 0xFF641B0B, 0xFFFFC145, 8f),
            colours("peacock", R.string.theme_peacock, 0xFF003B46, 0xFF07586A, 0xFF002E37, 0xFF7FE0C3, 12f),
            colours("jam", R.string.theme_jam, 0xFF2C1140, 0xFF532777, 0xFF220B33, 0xFFE7A9F0, 13f),
            colours("paper", R.string.theme_paper, 0xFFEAE3D3, 0xFFFBF8F0, 0xFFDCD2BC, 0xFF22201C, 5f),
            colours("molasses", R.string.theme_molasses, 0xFF3A2318, 0xFF5C3A28, 0xFF2E1A11, 0xFFE9A659, 9f),
            colours("lime", R.string.theme_lime, 0xFF16180F, 0xFF272B1D, 0xFF1B1E13, 0xFFC8F04B, 10f),
        )
    }
}

/** The themes the owner made. They stay on the phone, photos too. */
object Recipes {
    private var read: String? = null
    private var list: List<Recipe> = emptyList()

    fun photos(context: Context) = File(context.createDeviceProtectedStorageContext().filesDir, "photos").apply { mkdirs() }

    /** The same objects as long as nothing was changed, so views can tell whether they must be redrawn. */
    @Synchronized fun own(context: Context): List<Recipe> {
        val saved = Prefs(context).ownThemes
        if (saved != read) {
            read = saved
            val before = list
            list = JSONArray(saved).let { a -> List(a.length()) { Recipe.of(a.getJSONObject(it), photos(context)) } }
                .map { new -> before.firstOrNull { it == new } ?: new }
        }
        return list
    }

    fun save(context: Context, r: Recipe) {
        val old = own(context)
        write(context, if (old.any { it.id == r.id }) old.map { if (it.id == r.id) r else it } else listOf(r) + old)
    }

    fun remove(context: Context, id: String) = write(context, own(context).filter { it.id != id })

    fun removeAll(context: Context) = write(context, emptyList())

    private fun write(context: Context, all: List<Recipe>) {
        Prefs(context).ownThemes = JSONArray(all.map { it.json() }).toString()
        val kept = all.mapNotNull { it.photo?.name }
        photos(context).listFiles()?.filter { it.name !in kept }?.forEach { it.delete() }
    }
}
