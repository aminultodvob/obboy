package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView

/** The keys, and whatever may stand in their place: always one in front, always the same size. */
@SuppressLint("ViewConstructor")
class Panel(
    context: Context,
    private val clipStore: ClipStore,
    private val host: Host,
    private val makeKeys: (Palette) -> KeyboardView,
) : FrameLayout(context) {
    interface Host : Drawer.Listener, ToolsView.Listener, EditView.Listener, ClipView.Listener, ThemeView.Listener, SizeView.Listener, WordBox.Listener

    enum class Layer { KEYS, DRAWER, TOOLS, EDIT, CLIPS, THEMES, SIZE }

    lateinit var palette: Palette
        private set
    lateinit var keys: KeyboardView
        private set
    val drawer get() = layer(Layer.DRAWER) as Drawer
    val emoji get() = drawer.emoji
    val tools get() = layer(Layer.TOOLS) as ToolsView
    val edit get() = layer(Layer.EDIT) as EditView
    val clips get() = layer(Layer.CLIPS) as ClipView
    val themes get() = layer(Layer.THEMES) as ThemeView
    val size get() = layer(Layer.SIZE) as SizeView

    private val made = arrayOfNulls<View>(Layer.entries.size)
    private var insets: WindowInsets? = null

    /** What stands in front. */
    var front = Layer.KEYS
        private set

    /** Above the keys while the words for a picture are written. */
    var box: WordBox? = null
        private set

    init {
        // Bangla and English run from left to right, whatever language the phone itself speaks.
        layoutDirection = LAYOUT_DIRECTION_LTR
        dress(Themes.current(context))
        // Ready before the first tap on the emoji key.
        EmojiStore.load { }
    }

    /** Puts on a theme. The old look fades away over the new one, and whatever was open stays open. */
    fun dress(p: Palette) {
        val before = if (isLaidOut && width > 0) picture() else null
        val scroll = (made[Layer.THEMES.ordinal] as? ThemeView)?.scroll
        val part = (made[Layer.DRAWER.ordinal] as? Drawer)?.part
        if (childCount > 0) keys.cancelAll()
        removeAllViews()
        made.fill(null)
        box = null
        palette = p
        keys = makeKeys(p)
        put(Layer.KEYS, keys)
        when (front) {
            Layer.DRAWER -> openDrawer(part ?: Drawer.Part.EMOJI)
            else -> show(front)
        }
        if (front == Layer.THEMES) scroll?.let { themes.scroll = it }
        if (before == null) return
        val old = ImageView(context).apply { setImageBitmap(before) }
        addView(old, LayoutParams(width, height))
        old.animate().alpha(0f).setDuration(240).withEndAction { removeView(old) }
    }

    private fun picture() = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    /** Made when it is first asked for, so that the keys are there as soon as they can be. */
    private fun layer(l: Layer): View = made[l.ordinal] ?: put(
        l,
        when (l) {
            Layer.KEYS -> keys
            Layer.DRAWER -> Drawer(context, palette, host)
            Layer.TOOLS -> ToolsView(context, palette, host)
            Layer.EDIT -> EditView(context, palette, host)
            Layer.CLIPS -> ClipView(context, palette, clipStore, host)
            Layer.THEMES -> ThemeView(context, palette, host)
            Layer.SIZE -> SizeView(context, palette, host) { keys }
        },
    )

    private fun put(l: Layer, v: View): View {
        made[l.ordinal] = v
        if (v is Sheet) v.feedback = keys.feedback
        v.visibility = INVISIBLE
        addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        insets?.let(v::dispatchApplyWindowInsets)
        return v
    }

    override fun dispatchApplyWindowInsets(insets: WindowInsets): WindowInsets {
        this.insets = insets
        return super.dispatchApplyWindowInsets(insets)
    }

    /** As tall as the keys. The others would take the whole screen if asked. */
    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val above = if (front == Layer.KEYS && box != null) (WRITING * resources.unit).toInt() else 0
        (keys.layoutParams as LayoutParams).topMargin = above
        keys.measure(widthSpec, heightSpec)
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(keys.measuredHeight + above, MeasureSpec.EXACTLY))
    }

    fun openDrawer(part: Drawer.Part, words: String = "") {
        show(Layer.DRAWER)
        drawer.open(part, words)
    }

    /** A line for words stands above the keys until [written]. */
    fun write(moving: Boolean): WordBox {
        written()
        return WordBox(context, palette, moving, host).also {
            box = it
            addView(it, LayoutParams(LayoutParams.MATCH_PARENT, (WRITING * resources.unit).toInt()))
            insets?.let(it::dispatchApplyWindowInsets)
            show(Layer.KEYS)
        }
    }

    fun written() {
        removeView(box ?: return)
        box = null
    }

    fun show(l: Layer) {
        val before = front
        front = l
        val v = layer(l)
        if (l != Layer.KEYS) keys.cancelAll()
        when (v) {
            is ToolsView -> v.refresh()
            is EditView -> v.open()
            is ClipView -> v.refresh()
            is SizeView -> v.open()
        }
        keys.importantForAccessibility = if (l == Layer.SIZE) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_YES
        settle()
        if (box != null) requestLayout()
        if (before == l || l == Layer.KEYS || !isLaidOut) return
        // It comes in over what was there, so nothing flashes through from behind.
        v.bringToFront()
        made[before.ordinal]?.visibility = VISIBLE
        Sheet.appear(v, ::settle)
    }

    /** Only what is in front can be seen. The keys stay in sight while their size is changed, but only to the eye. */
    private fun settle() {
        made.forEachIndexed { i, v -> v?.visibility = if (i == front.ordinal || front == Layer.SIZE && i == Layer.KEYS.ordinal) VISIBLE else INVISIBLE }
        box?.visibility = if (front == Layer.KEYS) VISIBLE else INVISIBLE
    }

    private companion object {
        /** Height of the line for words. */
        const val WRITING = 50
    }
}
