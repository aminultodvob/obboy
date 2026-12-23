package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.util.AtomicFile
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs the core's suggestions on a thread of their own, so that no key ever waits for them.
 * What was learnt is kept in the app's private storage, which the phone encrypts and never backs up.
 */
class Words(private val context: Context, private val core: Core, private val arrived: (Core.Result) -> Unit) {
    private val worker = core.worker
    private val main = Handler(Looper.getMainLooper())
    private val waiting = AtomicBoolean()
    private val file get() = File(context.filesDir, FILE)

    /** The learnt words are in. Before that, saving would lose them. Only the worker's thread asks. */
    private var loaded = false

    init {
        live = this
        thread.execute {
            NAMES.forEachIndexed { i, n -> files.getOrPut(n) { map(context, n) }?.let { Core.words(worker, i, it) } }
        }
    }

    /** Answers the last thing typed. */
    fun ask() {
        if (!waiting.compareAndSet(false, true)) return
        thread.execute {
            waiting.set(false)
            if (Core.work(worker)) main.post { core.suggested()?.let(arrived) }
        }
    }

    /** The phone keeps private storage locked until it is first unlocked. */
    fun load() = thread.execute {
        if (loaded || context.getSystemService(UserManager::class.java)?.isUserUnlocked == false) return@execute
        loaded = true
        runCatching { AtomicFile(file).readFully() }.getOrNull()?.let { Core.learnt(worker, it) }
    }

    fun save() = thread.execute {
        if (!loaded) return@execute
        val bytes = Core.save(worker) ?: return@execute
        val f = AtomicFile(file)
        val out = runCatching { f.startWrite() }.getOrNull() ?: return@execute
        try {
            out.write(bytes)
            f.finishWrite(out)
        } catch (_: java.io.IOException) {
            f.failWrite(out)
        }
    }

    fun close() {
        save()
        if (live === this) live = null
    }

    companion object {
        private const val FILE = "words"
        private val NAMES = listOf("bn.dict", "en.dict")

        /** Mapped once and for as long as the app runs. */
        private val files = HashMap<String, ByteBuffer?>()
        private val thread = Executors.newSingleThreadExecutor {
            Thread(it, "words").apply {
                isDaemon = true
                priority = Thread.NORM_PRIORITY - 1
            }
        }

        /** The one the keyboard is using, as long as it runs. */
        @SuppressLint("StaticFieldLeak")
        private var live: Words? = null

        private fun map(context: Context, name: String): ByteBuffer? = runCatching {
            context.assets.openFd(name).use { fd ->
                FileInputStream(fd.fileDescriptor).use {
                    it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length)
                }
            }
        }.recoverCatching {
            // Packed after all: then it has to be copied.
            val all = context.assets.open(name).use { it.readBytes() }
            ByteBuffer.allocateDirect(all.size).put(all)
        }.getOrNull()

        fun forget(context: Context) = thread.execute {
            AtomicFile(File(context.filesDir, FILE)).delete()
            live?.let { Core.learnt(it.worker, ByteArray(0)) }
        }

        /** Waits until everything asked for is done. For tests. */
        fun settle() = thread.submit {}.get()
    }
}
