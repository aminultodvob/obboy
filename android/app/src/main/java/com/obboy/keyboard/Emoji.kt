package com.obboy.keyboard

import android.content.Context
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/** One emoji and, for hands and people, its skin tones. */
class Emoji(val base: String, val tones: List<String>)

/**
 * The emoji this phone can draw. The list and the search live in the core; loading and
 * searching run on their own thread, and answers that come too late are dropped.
 */
object EmojiStore {
    private const val GROUPS = 9
    private const val RECENT = 36

    /** Where the core keeps the faces made of signs, and how many groups there are. */
    private const val FACES = 100
    private const val FACE_GROUPS = 15
    private const val RECENT_FACES = 24
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "emoji").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val pen = Paint()
    private var latest = 0

    var groups: List<List<Emoji>> = emptyList()
        private set

    /** Faces made of signs, in the groups the core has them in. */
    var faces: List<List<String>> = emptyList()
        private set

    /** Calls back on the main thread, at once if everything is loaded. */
    fun load(ready: () -> Unit) {
        if (groups.isNotEmpty()) return ready()
        worker.execute {
            val all = List(GROUPS) { parse(Core.emoji(it, "")) }
            val signs = List(FACE_GROUPS) { Core.emoji(FACES + it, "").lines().filter(::drawable) }
            main.post {
                groups = all
                faces = signs
                ready()
            }
        }
    }

    fun search(readings: List<String>, found: (List<Emoji>) -> Unit) {
        val mine = ++latest
        val query = readings.filter { it.isNotBlank() }.joinToString("\n")
        if (query.isEmpty()) return found(emptyList())
        worker.execute {
            val r = parse(Core.emoji(0, query))
            main.post { if (mine == latest) found(r) }
        }
    }

    private fun parse(lines: String) = lines.lineSequence().mapNotNull { line ->
        val parts = line.split(' ').filter { it.isNotEmpty() }
        val base = parts.firstOrNull() ?: return@mapNotNull null
        // Newer than this phone's emoji font: it would show as an empty box.
        if (!pen.hasGlyph(base)) null else Emoji(base, parts.drop(1).filter(pen::hasGlyph))
    }.toList()

    /** The phone has every sign in it. Marks that sit on other signs cannot be asked about alone. */
    private fun drawable(face: String) = face.isNotEmpty() && face.codePoints().allMatch {
        it == ' '.code || Character.getType(it) == Character.NON_SPACING_MARK.toInt() || pen.hasGlyph(String(Character.toChars(it)))
    }

    fun recent(context: Context): List<String> =
        Prefs(context).store.getString("recentEmoji", "")!!.split(' ').filter { it.isNotEmpty() }

    /** One a line, for some have spaces in them. */
    fun recentFaces(context: Context): List<String> =
        Prefs(context).store.getString("recentFaces", "")!!.lines().filter { it.isNotEmpty() }

    fun forget(context: Context) = Prefs(context).store.edit().remove("recentEmoji").remove("recentFaces").apply()

    /** Never called for private fields. */
    fun rememberFace(context: Context, face: String) {
        val list = (listOf(face) + recentFaces(context)).distinct().take(RECENT_FACES)
        Prefs(context).store.edit().putString("recentFaces", list.joinToString("\n")).apply()
    }

    /** Never called for private fields. */
    fun remember(context: Context, emoji: String) {
        val list = (listOf(emoji) + recent(context)).distinct().take(RECENT)
        Prefs(context).store.edit().putString("recentEmoji", list.joinToString(" ")).apply()
    }
}
