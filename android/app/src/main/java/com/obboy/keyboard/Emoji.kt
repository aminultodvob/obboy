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
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "emoji").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val pen = Paint()
    private var latest = 0

    var groups: List<List<Emoji>> = emptyList()
        private set

    /** Calls back on the main thread, at once if everything is loaded. */
    fun load(ready: () -> Unit) {
        if (groups.isNotEmpty()) return ready()
        worker.execute {
            val all = List(GROUPS) { parse(Core.emoji(it, "")) }
            main.post {
                groups = all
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

    fun recent(context: Context): List<String> =
        Prefs(context).store.getString("recentEmoji", "")!!.split(' ').filter { it.isNotEmpty() }

    fun forget(context: Context) = Prefs(context).store.edit().remove("recentEmoji").apply()

    /** Never called for private fields. */
    fun remember(context: Context, emoji: String) {
        val list = (listOf(emoji) + recent(context)).distinct().take(RECENT)
        Prefs(context).store.edit().putString("recentEmoji", list.joinToString(" ")).apply()
    }
}
