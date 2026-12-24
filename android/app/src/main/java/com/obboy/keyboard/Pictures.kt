package com.obboy.keyboard

import android.content.ClipDescription
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.os.UserManager
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.Executors

/** What stands on a page of pictures. */
sealed interface Thing

/** Words, and the look they wear. Without words it is the picture alone. */
data class Piece(val look: String, val words: String) : Thing

/** Brought from the phone: the name of a file in [Pictures.own]. */
data class Own(val file: String) : Thing

/** Not to send, but to go on: bring another from the phone, or see the rest. */
enum class Door : Thing { BRING, MORE }

/** Pictures on their way into an app, those brought from the phone, and the last ones sent. */
object Pictures {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "pictures") }
    private val main = Handler(Looper.getMainLooper())
    private const val HOUR = 60 * 60_000L
    private const val DAY = 24 * HOUR
    private const val RECENT = 24

    /** The shorter side of a photo that has to be written anew. */
    private const val LARGE = 1600

    const val GIF = "image/gif"
    const val WEBP = "image/webp"
    const val PNG = "image/png"
    const val JPEG = "image/jpeg"

    /** What WhatsApp calls a sticker: 512 pixels square, and no more than 100 KB. */
    const val STICKER = "image/webp.wasticker"
    private const val STICKER_SIZE = 100 * 1024

    /** Not before the phone has been unlocked once: until then there is no place for private files. */
    fun open(context: Context) = context.getSystemService(UserManager::class.java).isUserUnlocked

    fun folder(context: Context) = File(context.cacheDir, "pictures")
    fun authority(context: Context) = "${context.packageName}.pictures"
    private fun uri(context: Context, file: File): Uri = Uri.Builder().scheme("content").authority(authority(context)).path(file.name).build()

    /** What to make for a field that takes [field]. Null if it has no use for any of it. */
    fun type(field: Array<String>?, moving: Boolean): String? = (if (moving) listOf(GIF) else listOf(STICKER, WEBP, PNG)).firstOrNull { ours ->
        // WhatsApp's own word means nothing to an app that takes just any picture.
        field.orEmpty().any { if (ours == STICKER) it == ours else ClipDescription.compareMimeTypes(ours, it) }
    }

    /** The same for a picture that is there already, of the kind [has]. As it is where that will do. */
    fun kind(field: Array<String>?, has: String): String? = listOf(has, PNG, JPEG, WEBP).firstOrNull { ours ->
        ours in ENDINGS && field.orEmpty().any { ClipDescription.compareMimeTypes(ours, it) }
    }

    /** What we can keep and hand on, and how such files end. */
    val ENDINGS = mapOf(GIF to "gif", PNG to "png", JPEG to "jpg", WEBP to "webp")

    /** Makes a file of the kind [type] and hands over its address on the main thread, or null if it could not be made. */
    fun make(context: Context, what: Thing, type: String, done: (Uri?) -> Unit) = make(context, type, done) { write(context, what, type, it) }

    /** Hands on the picture at [from], which is of the kind [has]. */
    fun copy(context: Context, from: Uri, has: String, type: String, done: (Uri?) -> Unit) = make(context, type, done) { to ->
        if (type == has) context.contentResolver.openInputStream(from)!!.use { input -> to.outputStream().use(input::copyTo) }
        else to.outputStream().use { Photos.upright(context, from, LARGE)!!.compress(if (type == PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it) }
    }

    private fun make(context: Context, type: String, done: (Uri?) -> Unit, write: (File) -> Unit) = worker.execute {
        val made = runCatching {
            val file = File(folder(context).apply { mkdirs() }, "obboy-${System.currentTimeMillis()}.${ENDINGS[type] ?: "webp"}")
            write(file)
            uri(context, file)
        }.getOrNull()
        main.post { done(made) }
    }

    private var cleaned = 0L

    /** An app may still be reading what was sent a moment ago, so files stay for a day. Called often, does it seldom. */
    fun clean(context: Context) {
        val now = System.currentTimeMillis()
        if (now - cleaned in 0..HOUR) return
        cleaned = now
        worker.execute { folder(context).listFiles()?.forEach { if (now - it.lastModified() > DAY) it.delete() } }
    }

    private fun write(context: Context, what: Thing, type: String, to: File) {
        val painter by lazy { Painter(Art(context)) }
        when (what) {
            is Own -> {
                val from = File(own(context), what.file)
                if (type == PNG) to.outputStream().use { BitmapFactory.decodeFile(from.path).compress(Bitmap.CompressFormat.PNG, 100, it) }
                else from.copyTo(to)
            }
            is Piece -> when (type) {
                GIF -> to.outputStream().buffered().use { painter.gif(what, it) }
                PNG -> to.outputStream().use { painter.sticker(what, Look.SIDE).compress(Bitmap.CompressFormat.PNG, 100, it) }
                else -> to.writeBytes(webp(painter.sticker(what, Look.SIDE)))
            }
            is Door -> throw IllegalArgumentException()
        }
    }

    /** As good as it can be while it is small enough for a sticker. */
    private fun webp(b: Bitmap): ByteArray {
        @Suppress("DEPRECATION") // Its two successors are not there before Android 11.
        val kind = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        val out = ByteArrayOutputStream()
        for (quality in listOf(90, 75, 55, 35, 15)) {
            out.reset()
            b.compress(kind, quality, out)
            if (out.size() <= STICKER_SIZE) break
        }
        return out.toByteArray()
    }

    /** For fields that take no pictures: any other app may have it. */
    fun share(from: Uri, type: String): Intent = Intent.createChooser(
        Intent(Intent.ACTION_SEND).setType(if (type == STICKER) WEBP else type).putExtra(Intent.EXTRA_STREAM, from)
            .apply { clipData = android.content.ClipData("", arrayOf(type), android.content.ClipData.Item(from)) }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        null,
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    // ---- Brought from the phone ----

    fun own(context: Context) = File(context.filesDir, "own").apply { mkdirs() }

    /** The newest first. */
    fun brought(context: Context, moving: Boolean): List<Own> =
        if (!open(context)) emptyList() else own(context).list().orEmpty().filter { it.endsWith(if (moving) ".gif" else ".webp") }.sortedDescending().map(::Own)

    /** Copies them, so that they stay when the file they came from is gone. [done] hears on the main thread how many could be. */
    fun bring(context: Context, from: List<Uri>, moving: Boolean, done: (Int) -> Unit) = worker.execute {
        val now = System.currentTimeMillis()
        val n = from.withIndex().count { (i, uri) ->
            // Those chosen first are to stand first.
            val file = File(own(context), "${now + from.size - i}.${if (moving) "gif" else "webp"}")
            val fine = runCatching { if (moving) copy(context, uri, file) else file.writeBytes(webp(Painter.cut(Photos.upright(context, uri, Look.SIDE)!!))) }
            fine.isSuccess.also { if (!it) file.delete() }
        }
        main.post { done(n) }
    }

    private fun copy(context: Context, from: Uri, to: File) = context.contentResolver.openInputStream(from)!!.use { input ->
        val head = ByteArray(4)
        require(input.read(head) == 4 && String(head) == "GIF8")
        to.outputStream().use { out ->
            out.write(head)
            val block = ByteArray(1 shl 16)
            var size = 0L
            while (true) {
                val n = input.read(block)
                if (n < 0) break
                size += n
                require(size < LARGEST)
                out.write(block, 0, n)
            }
        }
    }

    private var came: Pair<Boolean, Long>? = null

    /** Tells the keyboard to open their page when it is next there. */
    fun announce(moving: Boolean) {
        came = moving to SystemClock.elapsedRealtime()
    }

    /** Whether GIFs or stickers were brought a moment ago. Null if none were, and the second time. */
    fun arrived(): Boolean? = came?.takeIf { SystemClock.elapsedRealtime() - it.second < 60_000 }?.first.also { came = null }

    fun remove(context: Context, what: Own) = File(own(context), what.file).delete()

    /** Chat apps refuse larger ones. */
    private const val LARGEST = 15L shl 20

    // ---- The last ones sent ----

    private fun list(context: Context) = File(context.filesDir, "pictures.json")

    fun recent(context: Context, moving: Boolean): List<Thing> {
        if (!open(context)) return emptyList()
        val all = runCatching { JSONObject(list(context).readText()).getJSONArray(key(moving)) }.getOrNull() ?: return emptyList()
        return List(all.length()) { i -> all.getJSONArray(i).let { if (it.length() == 1) Own(it.getString(0)) else Piece(it.getString(0), it.getString(1)) } }
            .filter { if (it is Piece) it.look in Looks.all else it is Own && File(own(context), it.file).exists() }
    }

    private fun key(moving: Boolean) = if (moving) "gif" else "sticker"

    /** Never called for private fields: the words may be the person's own. */
    fun remember(context: Context, what: Thing, moving: Boolean) {
        val now = JSONObject()
        for (m in listOf(true, false)) {
            val all = recent(context, m).let { if (m == moving) (listOf(what) + it).distinct().take(RECENT) else it }
            now.put(key(m), JSONArray(all.mapNotNull { if (it is Piece) JSONArray(listOf(it.look, it.words)) else if (it is Own) JSONArray(listOf(it.file)) else null }))
        }
        list(context).writeText(now.toString())
    }

    /** Everything, also what was drawn. */
    fun forget(context: Context) {
        list(context).delete()
        folder(context).deleteRecursively()
        own(context).deleteRecursively()
    }
}

/** Lets the one app that was handed a picture read it, and nobody else. */
class PictureProvider : ContentProvider() {
    override fun onCreate() = true

    private fun file(uri: Uri): File {
        // Nothing but our own names: no way leads out of the folder.
        val name = uri.lastPathSegment?.takeIf { NAME.matches(it) && uri.pathSegments.size == 1 } ?: throw FileNotFoundException()
        return File(Pictures.folder(context!!), name).takeIf { it.isFile } ?: throw FileNotFoundException()
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException()
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = uri.lastPathSegment?.substringAfterLast('.').let { end -> Pictures.ENDINGS.entries.firstOrNull { it.value == end }?.key ?: Pictures.WEBP }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor {
        val f = file(uri)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns, 1).apply {
            addRow(columns.map { if (it == OpenableColumns.DISPLAY_NAME) f.name else if (it == OpenableColumns.SIZE) f.length() else null })
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

    private companion object {
        val NAME = Regex("obboy-[0-9]+\\.(gif|png|webp|jpg)")
    }
}
