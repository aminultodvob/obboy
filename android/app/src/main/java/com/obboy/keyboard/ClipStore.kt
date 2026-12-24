package com.obboy.keyboard

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.min

class Clip(val text: String, val at: Long, val pinned: Boolean = false)

/**
 * What was copied, for 24 hours, or for as long as it is pinned. Kept in the app's private
 * storage, which the phone encrypts and never backs up. Main thread; the disk has its own.
 */
class ClipStore(private val context: Context, private val now: () -> Long = { System.currentTimeMillis() }) {
    private val file by lazy { AtomicFile(File(context.filesDir, "clips.json")) }
    private val main = Handler(Looper.getMainLooper())
    private var clips: List<Clip> = emptyList()
    private var loaded = false

    /** Others who want to know. */
    val watchers = LinkedHashSet<() -> Unit>()

    private fun tell() {
        changed()
        watchers.toList().forEach { it() }
    }

    /** Told whenever the list changes. */
    var changed: () -> Unit = {}

    /** Pinned first, then the newest. */
    val all: List<Clip>
        get() {
            prune()
            return clips.sortedByDescending { it.pinned }
        }

    /** Copied in the last few minutes and not yet pasted. */
    fun fresh(): Clip? = clips.firstOrNull()?.takeIf { now() - it.at in 0..FRESH && it.at != pasted }
    private var pasted = 0L

    fun used(c: Clip) {
        if (c === clips.firstOrNull()) pasted = c.at
        tell()
    }

    fun load() {
        // Before the first unlock after a restart, private storage is still locked.
        if (loaded || context.getSystemService(UserManager::class.java)?.isUserUnlocked == false) return
        loaded = true
        disk.execute {
            val saved = runCatching { read() }.getOrDefault(emptyList())
            main.post {
                if (wiped) return@post
                // Copied while this was being read, and so not on the disk yet.
                val more = clips.isNotEmpty()
                clips = merge(clips + saved)
                if (more) update(clips)
                prune()
                watchTheClock()
                tell()
            }
        }
    }

    /** Erases what is too old, on the disk too, and then calls [done]. */
    fun expire(done: () -> Unit) {
        load()
        // Behind the reading, and then behind the writing.
        disk.execute {
            main.post {
                due = 0
                prune()
                watchTheClock()
                disk.execute { main.post(done) }
            }
        }
    }

    private var due = 0L

    /** Has the phone wake us when the oldest is a day old. It may be up to an hour late, or longer while it sleeps. */
    private fun watchTheClock() {
        if (!loaded) return
        val next = clips.filter { !it.pinned }.minOfOrNull { it.at + KEEP } ?: 0
        if (next == due) return
        due = next
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val ring = PendingIntent.getBroadcast(
            context, 0, Intent(context, ClipsExpired::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (next == 0L) alarms.cancel(ring) else alarms.setAndAllowWhileIdle(AlarmManager.RTC, next, ring)
    }

    /** False if there is nothing to keep, or the app that copied it marked it as secret. */
    fun add(data: ClipData?): Boolean {
        val d = data?.description ?: return false
        if (d.extras?.getBoolean(SENSITIVE) == true) return false
        val text = (0 until data.itemCount).mapNotNull { data.getItemAt(it).text }.joinToString("\n").take(LONGEST)
        if (text.isBlank()) return false
        // Copied before, and since cleared or removed by hand, or copied in private: do not bring it back.
        if (d.timestamp > 0 && d.timestamp == lastSeen) return false
        lastSeen = d.timestamp
        val at = if (d.timestamp > 0) min(d.timestamp, now()) else now()
        val old = clips.firstOrNull { it.text == text }
        update(merge(listOf(Clip(text, at, old?.pinned == true)) + clips))
        return true
    }

    /** Never keeps this one, however often it is looked at. Its text is not even read. */
    fun ignore(copied: ClipDescription?) {
        if (copied != null) lastSeen = copied.timestamp
    }

    private var lastSeen
        get() = Prefs(context).store.getLong("lastClip", 0)
        set(v) = Prefs(context).store.edit().putLong("lastClip", v).apply()

    fun pin(c: Clip) = update(clips.map { if (it === c) Clip(c.text, c.at, !c.pinned) else it })

    fun remove(c: Clip) = update(clips.filter { it !== c })

    /** Everything that is not pinned. */
    fun clear() = update(clips.filter { it.pinned })

    /** Everything, pinned or not, and the file it was in. */
    fun wipe() {
        // What is still being read must not come back.
        wiped = !loaded || clips.isEmpty()
        loaded = true
        clips = emptyList()
        disk.execute { file.delete() }
        watchTheClock()
        tell()
    }
    private var wiped = false

    fun prune() {
        val kept = clips.filter { it.pinned || now() - it.at < KEEP }
        if (kept.size != clips.size) update(kept)
    }

    private fun merge(list: List<Clip>) = list.distinctBy { it.text }.sortedByDescending { it.at }.let { all ->
        val (pinned, other) = all.partition { it.pinned }
        (pinned + other.take(MOST)).sortedByDescending { it.at }
    }

    private fun update(list: List<Clip>) {
        clips = list
        if (loaded) disk.execute { runCatching { write(list) } }
        watchTheClock()
        tell()
    }

    private fun read(): List<Clip> {
        if (!file.baseFile.exists()) return emptyList()
        val a = JSONArray(String(file.readFully()))
        return List(a.length()) { i -> a.getJSONObject(i).run { Clip(getString("t"), getLong("at"), optBoolean("pin")) } }
    }

    private fun write(list: List<Clip>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("t", it.text).put("at", it.at).put("pin", it.pinned)) }
        val out = file.startWrite()
        try {
            out.write(a.toString().toByteArray())
            file.finishWrite(out)
        } catch (e: java.io.IOException) {
            file.failWrite(out)
            throw e
        }
    }

    companion object {
        @android.annotation.SuppressLint("StaticFieldLeak") // Holds the application, which never goes away.
        private var shared: ClipStore? = null

        private val disk = Executors.newSingleThreadExecutor { Thread(it, "clips").apply { isDaemon = true } }

        /** Waits until all is read and written. For tests. */
        fun settle() = disk.submit {}.get()

        /** The keyboard and the app show the same list. */
        fun of(context: Context) = shared ?: ClipStore(context.applicationContext).also { shared = it }

        const val KEEP = 24 * 60 * 60 * 1000L
        private const val FRESH = 5 * 60 * 1000L
        private const val MOST = 300
        private const val LONGEST = 100_000

        /** ClipDescription.EXTRA_IS_SENSITIVE, which older Androids lack but apps already send. */
        const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
    }
}
