package com.obboy.keyboard

import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import java.io.File
import java.util.concurrent.Executors

/** A picture of the screen, taken a moment ago, and a small one of it to show. */
class Shot(val uri: Uri, val type: String, val at: Long, val size: Long, val small: Bitmap)

/**
 * Finds the screenshot that was just taken. By itself a keyboard could only do so with the right to see every picture
 * on the phone. So the person shows us the one folder they are kept in, once. Nothing else can be seen, and in that
 * folder only the newest file is opened, while it is fresh. Main thread; the looking is done on another.
 */
class Shots(private val context: Context, private val changed: () -> Unit) {
    private var found: Shot? = null

    /** When one was taken that we cannot see, because we were never shown the folder. */
    private var unseen = 0L
    private var used = 0L
    private var watching = false
    private var turn = 0
    private val again = Runnable(::look)

    /** The phone tells everyone that some picture came, though not which. The folder says the rest. */
    private val observer = object : ContentObserver(main) {
        override fun onChange(self: Boolean) {
            main.removeCallbacks(again)
            main.postDelayed(again, SETTLES)
        }
    }

    /** Taken in the last few minutes and not yet sent. */
    val fresh get() = found?.takeIf { it.at > used && isFresh(it.at) }

    /** It is worth asking for the folder: there is something to send just now. Not again and again. */
    val asks get() = !isOn(context) && unseen > used && isFresh(unseen) && Prefs(context).shotsTold <= TELLS

    /** While the keyboard is open for a field that takes pictures. */
    fun start() {
        if (!watching) {
            watching = runCatching { context.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer) }.isSuccess
        }
        look()
    }

    fun stop() {
        turn++
        main.removeCallbacks(again)
        if (watching) context.contentResolver.unregisterContentObserver(observer)
        watching = false
    }

    /** Nothing taken until [at] is offered again. */
    fun used(at: Long) {
        if (at <= used) return
        used = at
        changed()
    }

    private fun look() {
        val mine = ++turn
        val old = found
        val on = isOn(context)
        worker.execute {
            val new = if (on) runCatching { newest(context, old) }.getOrNull() else null
            val time = if (on) 0 else lastTaken().takeIf(::isFresh) ?: 0
            main.post {
                if (mine != turn || new === found && time == unseen) return@post
                if (time > unseen) Prefs(context).run { if (shotsTold <= TELLS) shotsTold++ }
                found = new
                unseen = time
                changed()
            }
        }
    }

    companion object {
        /** As long as a copied text is offered. */
        private const val FRESH = 5 * 60 * 1000L

        /** How often it is said that there is such a thing. */
        private const val TELLS = 3

        /** News of one picture comes in several pieces. */
        private const val SETTLES = 300L
        private const val SMALL = 96
        private val main = Handler(Looper.getMainLooper())
        private val worker = Executors.newSingleThreadExecutor { Thread(it, "shots").apply { isDaemon = true } }

        private fun isFresh(at: Long) = System.currentTimeMillis() - at in -FRESH..FRESH

        fun isOn(context: Context) = Prefs(context).shots.isNotEmpty()

        /** [old] is what was found last time: it need not be opened again if nothing changed. */
        internal fun newest(context: Context, old: Shot?): Shot? {
            val folder = Uri.parse(Prefs(context).shots)
            val resolver = context.contentResolver
            // The person may have taken the permission back in the phone's settings.
            if (resolver.persistedUriPermissions.none { it.isReadPermission && DocumentsContract.getTreeDocumentId(it.uri) == DocumentsContract.getTreeDocumentId(folder) }) return null
            // A folder is as new as the last file that came. That spares us a list of thousands.
            resolver.query(folder, arrayOf(Document.COLUMN_LAST_MODIFIED), null, null, null)?.use {
                if (it.moveToFirst() && !it.isNull(0) && !isFresh(it.getLong(0))) return null
            }
            val id = DocumentsContract.getDocumentId(folder)
            var best: String? = null
            var type = ""
            var at = 0L
            var size = 0L
            resolver.query(
                DocumentsContract.buildChildDocumentsUriUsingTree(folder, id),
                arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val kind = c.getString(2).orEmpty()
                    // A dot before the name: the phone is still writing it.
                    if (c.getLong(3) <= at || c.getLong(4) == 0L || !kind.startsWith("image/") || c.getString(1).startsWith(".")) continue
                    best = c.getString(0)
                    type = kind
                    at = c.getLong(3)
                    size = c.getLong(4)
                }
            }
            if (best == null || !isFresh(at)) return null
            val uri = DocumentsContract.buildDocumentUriUsingTree(folder, best)
            if (old != null && old.uri == uri && old.at == at && old.size == size) return old
            val small = Photos.small(SMALL) { resolver.openInputStream(uri) } ?: return null
            return Shot(uri, type, at, size, small)
        }

        // ---- The folder ----

        /** Asks for the folder, already standing in the one where this phone most likely keeps them. */
        fun ask(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(STORAGE, "primary:${likely()}"))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)

        /** Samsung and Xiaomi keep them beside the camera's pictures, the others beside all pictures. */
        private val places = listOf("Pictures/Screenshots", "DCIM/Screenshots")
            .let { if (Build.MANUFACTURER.lowercase() in setOf("samsung", "xiaomi", "redmi", "poco")) it.reversed() else it }

        /** When something last came into a folder. Android tells every app that much, and nothing about what it was. 0 if there is no such folder. */
        @Suppress("DEPRECATION") // No file is opened here.
        private fun lastIn(place: String) = File(Environment.getExternalStorageDirectory(), place).lastModified()
        private fun lastTaken() = places.maxOf(::lastIn)

        /** The one that was used last. */
        private fun likely() = places.maxBy(::lastIn)

        /** Keeps what the person allowed, and nothing from before. */
        fun allow(context: Context, tree: Uri) {
            refuse(context)
            context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            Prefs(context).shots = inside(context, tree).toString()
        }

        /** The folder itself, or the one for screenshots inside it if the person stopped one too early. */
        private fun inside(context: Context, tree: Uri): Uri {
            val id = DocumentsContract.getTreeDocumentId(tree)
            val itself = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            if (NAMED in id.lowercase()) return itself
            val within = runCatching {
                context.contentResolver.query(
                    DocumentsContract.buildChildDocumentsUriUsingTree(tree, id),
                    arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE), null, null, null,
                )?.use { c ->
                    generateSequence { if (c.moveToNext()) c else null }
                        .firstOrNull { it.getString(2) == Document.MIME_TYPE_DIR && NAMED in it.getString(1).lowercase() }?.getString(0)
                }
            }.getOrNull()
            return if (within == null) itself else DocumentsContract.buildDocumentUriUsingTree(tree, within)
        }

        /** Gives the folder back, and never asks for it by itself again. */
        fun refuse(context: Context) {
            Prefs(context).run {
                shots = ""
                shotsTold = TELLS + 1
            }
            val resolver = context.contentResolver
            for (p in resolver.persistedUriPermissions.toList()) runCatching { resolver.releasePersistableUriPermission(p.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }

        /** What the folder is called, as "Pictures/Screenshots". */
        fun name(context: Context): String? =
            if (isOn(context)) DocumentsContract.getDocumentId(Uri.parse(Prefs(context).shots)).substringAfter(':') else null

        private const val STORAGE = "com.android.externalstorage.documents"
        private const val NAMED = "screenshot"
    }
}
