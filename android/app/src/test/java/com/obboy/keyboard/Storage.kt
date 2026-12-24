package com.obboy.keyboard

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream

/** The part of the phone that shows its folders to apps, with only what a test puts there. */
internal class Storage : ContentProvider() {
    private class File(val name: String, val type: String, val at: Long, val bytes: ByteArray)

    private val files = ArrayList<File>()
    private lateinit var app: Application

    /** When something last came into the folder. */
    var changed = 0L

    /** How often the whole folder was gone through, and which files were opened. */
    var listed = 0
    val opened = ArrayList<String>()

    fun add(name: String, type: String, at: Long, bytes: ByteArray) {
        files += File(name, type, at, bytes)
        changed = maxOf(changed, at)
        shadowOf(app.contentResolver).registerInputStreamSupplier(uri(name)) { opened += name; ByteArrayInputStream(bytes) }
    }

    fun uri(name: String): Uri = DocumentsContract.buildDocumentUriUsingTree(TREE, "$FOLDER/$name")

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?): Cursor {
        val c = MatrixCursor(projection!!)
        fun row(id: String, name: String, type: String, at: Long, size: Long) = c.addRow(projection.map {
            when (it) {
                Document.COLUMN_DOCUMENT_ID -> id
                Document.COLUMN_DISPLAY_NAME -> name
                Document.COLUMN_MIME_TYPE -> type
                Document.COLUMN_LAST_MODIFIED -> at
                else -> size
            }
        })
        if (uri.lastPathSegment == "children") {
            listed++
            for (f in files) row("$FOLDER/${f.name}", f.name, f.type, f.at, f.bytes.size.toLong())
        } else row(FOLDER, "Screenshots", Document.MIME_TYPE_DIR, changed, 0)
        return c
    }

    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0

    companion object {
        private const val FOLDER = "primary:Pictures/Screenshots"
        val TREE: Uri = DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", FOLDER)

        fun on(app: Application): Storage = Robolectric.buildContentProvider(Storage::class.java).create("com.android.externalstorage.documents").get().also { it.app = app }

        /** What the phone's own chooser gives back. */
        val ANSWER: Intent get() = Intent().setData(TREE)
    }
}
