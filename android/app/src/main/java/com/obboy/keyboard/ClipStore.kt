package com.obboy.keyboard

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.Executors
import kotlin.math.min

/** Text, or the name of the file that holds a copied [picture]. [small] is there only for a picture copied just now. */
class Clip(val text: String, val at: Long, val pinned: Boolean = false, val picture: String? = null, val small: Bitmap? = null) {
    /** The same is not kept twice. */
    val key get() = picture ?: text
    val type get() = picture?.substringAfterLast('.').let { end -> Pictures.ENDINGS.entries.firstOrNull { it.value == end }?.key ?: Pictures.PNG }
}

/**
 * What was copied, for 24 hours, or for as long as it is pinned. Kept in the app's private
 * storage, which the phone encrypts and never backs up. Main thread; the disk has its own.
 */
class ClipStore(private val context: Context, private val now: () -> Long = { System.currentTimeMillis() }) {
    private val file by lazy { AtomicFile(File(context.filesDir, "clips.json")) }
    private val folder get() = File(context.filesDir, "clips")

    /** Where a copied picture is. */
    fun file(c: Clip) = File(folder, c.picture ?: "")

    /** The picture itself, in time, its shorter side about [side] pixels long. */
    fun look(c: Clip, side: Int, done: (Bitmap) -> Unit) = disk.execute {
        runCatching { Photos.upright(context, Uri.fromFile(file(c)), side) }.getOrNull()?.let { main.post { done(it) } }
    }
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
            // Left over from a copy that was cut short.
            folder.listFiles()?.forEach { f -> if (saved.none { it.picture == f.name }) f.delete() }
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
        val picture = if (d.hasMimeType("image/*")) (0 until data.itemCount).firstNotNullOfOrNull { data.getItemAt(it).uri } else null
        if (text.isBlank() && picture == null) return false
        // Copied before, and since cleared or removed by hand, or copied in private: do not bring it back.
        if (d.timestamp > 0 && d.timestamp == lastSeen) return false
        lastSeen = d.timestamp
        // One of ours, copied again in the app.
        if (picture?.authority == Pictures.authority(context)) return false
        val at = if (d.timestamp > 0) min(d.timestamp, now()) else now()
        if (picture != null) return true.also { bring(picture, at) }
        val old = clips.firstOrNull { it.key == text }
        update(merge(listOf(Clip(text, at, old?.pinned == true)) + clips))
        return true
    }

    /** The other app lends us the picture only until the next thing is copied, so we take a copy at once. */
    private fun bring(from: Uri, at: Long) {
        // What is there already must be known first, or this would look like something left over.
        load()
        val before = wipes
        disk.execute {
            val c = runCatching { hold(from, at) }.getOrNull()
            // What was only on its way goes, and all of it if it was no picture after all.
            folder.listFiles()?.forEach { if (it.name.startsWith("$at.") && it.name != c?.picture) it.delete() }
            if (c != null) main.post { if (before == wipes) update(merge(listOf(c) + clips)) else drop(listOf(c)) }
        }
    }

    /** The picture as a file of ours. What we could not hand on as it is becomes a photo like any other. */
    private fun hold(from: Uri, at: Long): Clip {
        val raw = File(folder.apply { mkdirs() }, "$at.new")
        context.contentResolver.openInputStream(from)!!.use { input -> raw.outputStream().use { check(input.copyTo(it, LARGEST)) } }
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(raw.path, o)
        val ending = Pictures.ENDINGS[o.outMimeType]
        val kept = File(folder, "$at.${ending ?: "jpg"}")
        if (ending != null) check(raw.renameTo(kept))
        else kept.outputStream().use { Photos.upright(context, Uri.fromFile(raw), 1600)!!.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Clip("", at, picture = kept.name, small = Photos.small(SMALL) { kept.inputStream() }!!)
    }

    /** False if there is more of it than [most]. */
    private fun InputStream.copyTo(out: OutputStream, most: Long): Boolean {
        val block = ByteArray(1 shl 16)
        var size = 0L
        while (true) {
            val n = read(block)
            if (n < 0) return true
            size += n
            if (size > most) return false
            out.write(block, 0, n)
        }
    }

    private fun drop(gone: List<Clip>) = gone.mapNotNull { c -> c.picture?.let { file(c) } }.takeIf { it.isNotEmpty() }?.let { files -> disk.execute { files.forEach(File::delete) } }

    /** Never keeps this one, however often it is looked at. Its text is not even read. */
    fun ignore(copied: ClipDescription?) {
        if (copied != null) lastSeen = copied.timestamp
    }

    private var lastSeen
        get() = Prefs(context).store.getLong("lastClip", 0)
        set(v) = Prefs(context).store.edit().putLong("lastClip", v).apply()

    fun pin(c: Clip) = update(clips.map { if (it === c) Clip(c.text, c.at, !c.pinned, c.picture, c.small) else it })

    fun remove(c: Clip) = update(clips.filter { it !== c })

    /** Everything that is not pinned. */
    fun clear() = update(clips.filter { it.pinned })

    /** Everything, pinned or not, and the file it was in. */
    fun wipe() {
        // What is still being read must not come back.
        wiped = !loaded || clips.isEmpty()
        loaded = true
        wipes++
        clips = emptyList()
        disk.execute {
            file.delete()
            folder.deleteRecursively()
        }
        watchTheClock()
        tell()
    }
    private var wiped = false

    /** How often everything went. */
    private var wipes = 0

    fun prune() {
        val kept = clips.filter { it.pinned || now() - it.at < KEEP }
        if (kept.size != clips.size) update(kept)
    }

    private fun merge(list: List<Clip>) = list.distinctBy { it.key }.sortedByDescending { it.at }.let { all ->
        val (pinned, other) = all.partition { it.pinned }
        val (pictures, texts) = other.partition { it.picture != null }
        (pinned + texts.take(MOST) + pictures.take(MOST_PICTURES)).sortedByDescending { it.at }
    }

    private fun update(list: List<Clip>) {
        drop(clips.filter { c -> c.picture != null && list.none { it.picture == c.picture } })
        clips = list
        if (loaded) disk.execute { runCatching { write(list) } }
        watchTheClock()
        tell()
    }

    private fun read(): List<Clip> {
        if (!file.baseFile.exists()) return emptyList()
        val a = JSONArray(String(file.readFully()))
        return List(a.length()) { i -> a.getJSONObject(i).run { Clip(getString("t"), getLong("at"), optBoolean("pin"), optString("pic").ifEmpty { null }) } }
            .filter { it.picture == null || file(it).exists() }
    }

    private fun write(list: List<Clip>) {
        val a = JSONArray()
        // Without a picture there is no "pic".
        list.forEach { a.put(JSONObject().put("t", it.text).put("at", it.at).put("pin", it.pinned).putOpt("pic", it.picture)) }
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

        /** Pictures are kept in smaller numbers, and none larger than this. */
        private const val MOST_PICTURES = 12
        private const val LARGEST = 10L shl 20
        private const val SMALL = 96

        /** ClipDescription.EXTRA_IS_SENSITIVE, which older Androids lack but apps already send. */
        const val SENSITIVE = "android.content.extra.IS_SENSITIVE"
    }
}
