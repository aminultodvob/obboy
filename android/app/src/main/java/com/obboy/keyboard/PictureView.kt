package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import android.util.LruCache
import android.view.View
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/** Stickers, or GIFs as they will move. The person's own words come first, in every look there is. */
@SuppressLint("ViewConstructor")
class PictureView(context: Context, worn: Palette, private val moving: Boolean, private val listener: Listener) : Shelf<Thing>(context, worn) {
    interface Listener {
        /** Whether the field takes such pictures. If not they are shared. */
        fun takesPictures(moving: Boolean): Boolean

        /** What stands before the cursor, if it can be set on a picture. */
        fun wordsHere(): String

        /** Calls [done] when the picture is on its way, or could not be made. */
        fun picture(what: Thing, moving: Boolean, share: Boolean, done: () -> Unit)
        fun writeWords(moving: Boolean)

        /** Lets the person choose from the phone's own pictures. */
        fun bringPictures(moving: Boolean)
    }

    override val lead = Lead(Icons.pen, resources.getString(R.string.write_words), resources.getString(R.string.write)) { listener.writeWords(moving) }
    override val beat = if (moving) Painter.HUNDREDTHS * 10L else 0L
    override var note = ""
        private set

    private val art = Art(context, half = density < 2.5f)
    private val painter = Painter(art)

    /** Being made just now, to be sent. */
    private var waiting: Thing? = null

    /** The person's own words. */
    private var words = ""
    private val ownWords = resources.getString(R.string.own_words)

    /** All looks for them, or only the first few, so that the rest is not far below. */
    private var all = false

    /** [written]: the words were written for this, and are not just what stands in the field. */
    fun open(words: String, written: Boolean) {
        this.words = words
        all = written && words.isNotEmpty()
        rest()
        waiting = null
        note = if (listener.takesPictures(moving)) "" else resources.getString(R.string.pictures_shared)
        fill()
    }

    private fun fill() {
        val mine = Part<Thing>(ownWords, null, if (words.isEmpty()) emptyList() else Looks.all.keys.map { Piece(it, words) })
        val recent = Part(resources.getString(R.string.recent), Icons.clock, Pictures.recent(context, moving))
        val brought = Pictures.brought(context, moving)
        val phone = Part(resources.getString(R.string.from_phone), Icons.bring, brought + Door.BRING)
        val ours = Looks.shelves.map { Part<Thing>(resources.getString(it.name), null, it.things) }
        // What someone went to fetch is wanted more than ours.
        put(if (brought.isEmpty()) listOf(mine, recent) + ours + phone else listOf(mine, recent, phone) + ours)
    }

    override fun lay(part: Part<Thing>, wide: Float): List<Line<Thing>> {
        val columns = max(if (moving) 3 else 4, (wide / dp(if (moving) 132f else 96f)).toInt())
        val cell = wide / columns
        val few = 2 * columns
        val things = if (!all && part.name == ownWords && part.things.size > few) part.things.take(few - 1) + Door.MORE else part.things
        return grid(things, columns, wide, if (moving) (cell - 2 * dp(GAP)) * .75f + 2 * dp(GAP) else cell)
    }

    // ---- Drawing ----

    /** What was drawn last, so that a scroll does not set every letter anew. */
    private class Shot(val picture: Picture, val moment: Int)

    private val shots = HashMap<Thing, Shot>()
    private val stills = object : LruCache<Thing, Bitmap>(min(24 shl 20, (Runtime.getRuntime().maxMemory() / 8).toInt())) {
        override fun sizeOf(key: Thing, value: Bitmap) = value.byteCount
    }

    /** GIFs from the phone, playing. */
    private val films = HashMap<Thing, Drawable>()
    private val loading = HashSet<Any>()
    private val seen = HashSet<Thing>()

    /** What is in sight, for the worker: it need not draw what has scrolled away. */
    @Volatile private var wanted: Set<Thing> = emptySet()
    private var whole = true
    private val clip = Path()
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Fonts.get(context, Fonts.BANGLA, 600)
        textAlign = Paint.Align.CENTER
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
        strokeCap = Paint.Cap.ROUND
        color = -1
    }

    override fun onDraw(c: Canvas) {
        seen.clear()
        super.onDraw(c)
        shots.keys.retainAll(seen)
        films.keys.retainAll(seen)
        if (wanted != seen) wanted = HashSet(seen)
        if (waiting != null) postInvalidateOnAnimation()
    }

    override fun paint(c: Canvas, thing: Thing, box: RectF, down: Boolean) {
        seen += thing
        val g = dp(GAP) + if (down) dp(2f) else 0f
        box.inset(g, g)
        when (thing) {
            is Piece -> if (moving) gif(c, thing, box) else sticker(c, thing, box) { painter.sticker(thing, it) }
            is Own -> if (moving) film(c, thing, box) else sticker(c, thing, box) { BitmapFactory.decodeFile(file(thing).path) }
            is Door -> door(c, thing, box)
        }
        if (thing != waiting) return
        val r = dp(14f)
        fill.color = 0x8C000000.toInt()
        c.drawCircle(box.centerX(), box.centerY(), r * 1.6f, fill)
        c.drawArc(box.centerX() - r, box.centerY() - r, box.centerX() + r, box.centerY() + r, SystemClock.uptimeMillis() / 3 % 360f, 260f, false, ring)
    }

    private fun file(o: Own) = File(Pictures.own(context), o.file)

    private fun door(c: Canvas, d: Door, box: RectF) {
        fill.color = palette.chosen
        c.drawRoundRect(box, dp(12f), dp(12f), fill)
        icons.draw(c, box.centerX(), box.centerY() - dp(9f), palette.accent, build = if (d == Door.BRING) Icons.plus else Icons.more)
        label.color = palette.quiet
        label.textSize = dp(12.5f)
        val s = name(d)
        // Smaller where the words are longer than the tile is wide.
        label.textSize *= min(1f, (box.width() - dp(8f)) / label.measureText(s))
        c.drawText(s, box.centerX(), box.centerY() + dp(18f), label)
    }

    private inline fun framed(c: Canvas, box: RectF, draw: () -> Unit) {
        clip.rewind()
        clip.addRoundRect(box, dp(10f), dp(10f), Path.Direction.CW)
        c.save()
        c.clipPath(clip)
        c.translate(box.left, box.top)
        draw()
        c.restore()
    }

    private fun gif(c: Canvas, p: Piece, box: RectF) {
        // Each begins at its own moment, so that they are not all set anew at once.
        val now = SystemClock.uptimeMillis() + (p.hashCode() and 15) * 23
        val moment = if (moves()) (now / beat % Stage.FRAMES).toInt() else 0
        val w = box.width()
        val h = box.height()
        // While the list glides they stand still, so that it glides.
        val shot = shots[p]?.takeIf { it.picture.width == w.toInt() && it.moment >= 0 && (gliding || it.moment == moment) } ?: Picture().let {
            whole = true
            val stage = Stage(it.beginRecording(w.toInt(), h.toInt()), w, h, moment / Stage.FRAMES.toFloat(), art, ::find)
            Looks.of(p).draw(stage, p.words)
            it.endRecording()
            Shot(it, if (whole) moment else -1).also { s -> shots[p] = s }
        }
        framed(c, box) { c.drawPicture(shot.picture) }
    }

    private fun find(name: String): Bitmap? {
        art.ready(name)?.let { return it }
        whole = false
        load(name) { art.load(name) }
        return null
    }

    private fun sticker(c: Canvas, p: Thing, box: RectF, make: (Int) -> Bitmap) {
        val b = stills.get(p)
        if (b != null) return c.drawBitmap(b, null, box, smooth)
        val side = box.width().toInt()
        load(p) { if (p in wanted || wanted.isEmpty()) stills.put(p, make(side)) }
        fill.color = palette.chosen
        c.drawCircle(box.centerX(), box.centerY(), side * .32f, fill)
    }

    private fun film(c: Canvas, o: Own, box: RectF) {
        val d = films[o]
        if (d == null) {
            val tall = box.height()
            load(o) { film(file(o), tall.toInt())?.let { post { films[o] = it; if (Build.VERSION.SDK_INT >= 28 && it is AnimatedImageDrawable) it.start() } } }
            fill.color = palette.chosen
            return c.drawRoundRect(box, dp(10f), dp(10f), fill)
        }
        // As much as fits, from the middle.
        val by = max(box.width() / d.intrinsicWidth, box.height() / d.intrinsicHeight)
        val w = (d.intrinsicWidth * by / 2).toInt()
        val h = (d.intrinsicHeight * by / 2).toInt()
        val x = (box.width() / 2).toInt()
        val y = (box.height() / 2).toInt()
        d.setBounds(x - w, y - h, x + w, y + h)
        framed(c, box) { d.draw(c) }
    }

    /** Playing where Android can, otherwise its first picture. */
    private fun film(f: File, tall: Int): Drawable? {
        if (Build.VERSION.SDK_INT >= 28) runCatching {
            return ImageDecoder.decodeDrawable(ImageDecoder.createSource(f)) { d, info, _ ->
                val by = min(1f, 1.5f * tall / min(info.size.width, info.size.height))
                d.setTargetSize(max(1, (info.size.width * by).toInt()), max(1, (info.size.height * by).toInt()))
            }
        }
        return BitmapFactory.decodeFile(f.path)?.let { BitmapDrawable(resources, it) }
    }

    /** Off the main thread, and draws again when it is there. */
    private fun load(what: Any, work: () -> Unit) {
        if (!loading.add(what)) return
        worker.execute {
            runCatching(work)
            post {
                loading -= what
                invalidate()
            }
        }
    }

    /** Nothing is kept while nobody looks. */
    override fun onVisibilityChanged(changed: View, visibility: Int) {
        super.onVisibilityChanged(changed, visibility)
        if (visibility != VISIBLE) drop()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) drop()
    }

    private fun drop() {
        shots.clear()
        films.clear()
        stills.evictAll()
        art.drop()
    }

    // ---- Sending ----

    override fun name(thing: Thing) = when (thing) {
        is Piece -> thing.words.ifEmpty { Looks.of(thing).sign }
        is Own -> resources.getString(R.string.from_phone_one, Pictures.brought(context, moving).indexOf(thing) + 1)
        Door.BRING -> resources.getString(R.string.from_phone)
        Door.MORE -> resources.getString(R.string.more_looks)
    }

    override fun pick(thing: Thing) = when (thing) {
        Door.BRING -> listener.bringPictures(moving)
        Door.MORE -> {
            all = true
            layOut()
        }
        else -> send(thing, share = false)
    }

    override fun choices(thing: Thing) = when (thing) {
        is Door -> emptyList()
        is Piece -> listOf(R.string.send, R.string.share)
        is Own -> listOf(R.string.send, R.string.share, R.string.remove)
    }.map(resources::getString)

    override fun choose(thing: Thing, choice: Int) {
        if (choice < 2) return send(thing, share = choice == 1)
        Pictures.remove(context, thing as Own)
        fill()
    }

    private fun send(p: Thing, share: Boolean) {
        if (waiting != null) return
        waiting = p
        invalidate()
        listener.picture(p, moving, share) {
            waiting = null
            invalidate()
        }
    }

    private companion object {
        const val GAP = 3f
        val worker = Executors.newSingleThreadExecutor { Thread(it, "previews") }!!
    }
}
