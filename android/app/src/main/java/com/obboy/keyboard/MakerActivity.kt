package com.obboy.keyboard

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

/** A theme of one's own. The real keyboard stands on top and changes with every touch. */
class MakerActivity : PageActivity() {
    private lateinit var made: Recipe
    private var known = false
    private val preview by lazy { Preview(this, null) }
    private val tabs = ArrayList<TextView>()
    private val body by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
    private var tab = 0
    private val save by lazy {
        text(15.5f, R.string.save, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(20), 0, dp(20), 0)
            setOnClickListener { keep() }
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val old = intent.getStringExtra(ID)?.let { id -> Recipes.own(this).firstOrNull { it.id == id } }
        known = old != null
        made = state?.getString("made")?.let { Recipe.of(JSONObject(it), Recipes.photos(this)) } ?: old
            ?: Recipe.COLOURS.first { it.id == "aparajita" }.copy(id = "own-${System.currentTimeMillis()}", name = 0)
        tab = state?.getInt("tab") ?: 0

        val end = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            if (known) addView(IconButton(this@MakerActivity, Icons.bin, R.string.remove) { askRemove() }, LinearLayout.LayoutParams(dp(48), dp(48)))
            addView(save, LinearLayout.LayoutParams(WRAP_CONTENT, dp(40)).apply { marginEnd = dp(14); marginStart = dp(4) })
        }
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(body)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar(if (known) R.string.theme_edit else R.string.theme_new, end))
            addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(14), dp(4), dp(14), dp(10)) })
            addView(starts())
            addView(tabRow(), LinearLayout.LayoutParams(MATCH_PARENT, dp(40)).apply { setMargins(dp(14), dp(10), dp(14), dp(4)) })
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
        spread { l, t, r, b ->
            root.setPadding(l, t, r, 0)
            scroll.setPadding(0, 0, 0, b + dp(16))
        }
        fill()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("made", made.json().toString())
        out.putInt("tab", tab)
    }

    /** Ready-made sets of colours. A photo already chosen stays. */
    private fun starts() = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        clipToPadding = false
        setPadding(dp(10), 0, dp(10), 0)
        addView(LinearLayout(context).apply {
            for (r in Recipe.COLOURS) addView(Start(r), LinearLayout.LayoutParams(dp(62), dp(50)))
        })
    }

    private inner class Start(val r: Recipe) : View(this) {
        private val skin = Skin(r.palette, density)
        private val box = android.graphics.RectF()
        private val round = android.graphics.Path()
        init {
            contentDescription = r.palette.title(context)
            setOnClickListener {
                made = made.copy(
                    ground = r.ground, key = r.key, side = r.side, action = r.action, ink = 0, radius = r.radius,
                    solid = if (made.photo == null) 255 else made.solid,
                )
                fill()
            }
        }
        override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) = skin.size(w - dp(8), h - dp(8))
        override fun onDraw(c: android.graphics.Canvas) {
            c.translate(dp(4).toFloat(), dp(4).toFloat())
            val w = width - dp(8f)
            val h = height - dp(8f)
            box.set(0f, 0f, w, h)
            round.rewind()
            round.addRoundRect(box, dp(12f), dp(12f), android.graphics.Path.Direction.CW)
            c.clipPath(round)
            skin.ground(c)
            box.set(dp(8f), dp(9f), w / 2 - dp(2f), h - dp(9f))
            skin.key(c, box, Skin.Surface.KEY)
            box.set(w / 2 + dp(2f), dp(9f), w - dp(8f), h - dp(9f))
            skin.key(c, box, Skin.Surface.ACTION)
        }
        private fun dp(v: Float) = v * density
    }

    /** All four in one size. Large letters on a small phone make them a little smaller, so that no name is cut. */
    private fun tabRow() = LinearLayout(this).apply {
        val names = listOf(R.string.maker_ground, R.string.maker_keys, R.string.maker_side, R.string.maker_shape)
        for ((i, name) in names.withIndex()) {
            val t = text(14.5f, name, bold = true).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                setPadding(dp(4), 0, dp(4), 0)
                setOnClickListener { tab = i; fill() }
            }
            tabs += t
            addView(t, LinearLayout.LayoutParams(WRAP_CONTENT, MATCH_PARENT, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        val room = resources.displayMetrics.widthPixels - dp(28 + 14 * names.size + 4)
        val need = tabs.sumOf { it.paint.measureText("${it.text}").toDouble() }.toFloat()
        if (need > room) for (t in tabs) t.setTextSize(TypedValue.COMPLEX_UNIT_PX, t.textSize * room / need)
    }

    /** Puts the theme on the preview and on this page, and shows the controls of the open tab. */
    private fun fill() {
        body.removeAllViews()
        when (tab) {
            0 -> {
                photoRow()
                if (made.photo == null) colours(R.string.maker_ground_colour, made.ground) { made.copy(ground = it) }
                else slider(R.string.maker_dim, made.dim * 100 / 230) { made.copy(dim = it * 230 / 100) }
            }
            1 -> {
                colours(R.string.maker_key_colour, made.key) { made.copy(key = it) }
                slider(R.string.maker_solid, made.solid * 100 / 255) { made.copy(solid = it * 255 / 100) }
                colours(R.string.maker_ink, made.ink, auto = true) { made.copy(ink = it) }
                body.addView(text(13.5f, R.string.maker_readable).apply {
                    tag = NOTE
                    setPadding(dp(20), dp(10), dp(20), 0)
                })
            }
            2 -> {
                colours(R.string.maker_action, made.action) { made.copy(action = it) }
                colours(R.string.maker_side_colour, made.side, auto = true) { made.copy(side = it) }
            }
            else -> slider(R.string.maker_radius, (made.radius * 5).toInt()) { made.copy(radius = it / 5f) }
        }
        show()
    }

    private fun show() {
        val theme = made.palette
        preview.refresh(theme)
        wear(theme)
        val p = worn!!
        colour(body)
        tabs.forEachIndexed { i, t ->
            t.background = card(if (i == tab) p.action else p.chosen, 20)
            t.setTextColor(if (i == tab) p.onAction else p.ink)
            t.isSelected = i == tab
        }
        save.background = card(p.action, 20)
        save.setTextColor(p.onAction)
        for (i in 0 until body.childCount) (body.getChildAt(i) as? Swatches)?.let { it.ring = p.ink; it.chosen = it.chosen }
    }

    private fun change(r: Recipe) {
        made = r
        show()
    }

    private fun head(name: Int) = text(15.5f, name, bold = true).apply { setPadding(dp(20), dp(16), dp(20), dp(4)) }

    private fun colours(name: Int, now: Int, auto: Boolean = false, set: (Int) -> Recipe) {
        body.addView(head(name))
        body.addView(Swatches(this, auto) { change(set(it)) }.apply { chosen = now })
    }

    private fun slider(name: Int, now: Int, set: (Int) -> Recipe) {
        val label = head(name)
        body.addView(label)
        body.addView(SeekBar(this).apply {
            max = 100
            progress = now
            contentDescription = getString(name)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, byUser: Boolean) {
                    if (byUser) change(set(value))
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = Unit
            })
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(44)).apply { setMargins(dp(6), 0, dp(6), 0) })
    }

    private fun photoRow() {
        fun button(name: Int, act: () -> Unit) = text(16f, name).apply {
            tag = CARD
            background = card(0)
            gravity = Gravity.CENTER
            setOnClickListener { act() }
        }
        body.addView(LinearLayout(this).apply {
            addView(button(if (made.photo == null) R.string.maker_photo else R.string.maker_photo_other) { pickPhoto() }, LinearLayout.LayoutParams(0, dp(54), 1f))
            if (made.photo != null) addView(button(R.string.maker_photo_remove) { made = made.copy(photo = null, solid = 255); fill() },
                LinearLayout.LayoutParams(0, dp(54), 1f).apply { marginStart = dp(10) })
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(dp(18), dp(10), dp(18), 0) })
        body.addView(text(13.5f, R.string.maker_photo_note).apply { tag = NOTE; setPadding(dp(20), dp(8), dp(20), 0) })
    }

    /** The system's own picker: the app sees the one photo that was chosen and needs no permission. */
    private fun pickPhoto() {
        val ask = if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES)
        else Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE)
        try {
            startActivityForResult(ask.setType("image/*"), PHOTO)
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(this, R.string.maker_photo_bad, Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val from = data?.data ?: return
        if (request == PHOTO && result == RESULT_OK) take(from)
    }

    fun take(from: Uri) = Thread {
        val kept = try { Photos.keep(this, from) } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            if (kept == null) return@runOnUiThread Toast.makeText(this, R.string.maker_photo_bad, Toast.LENGTH_LONG).show()
            // Dark glass over the photo, and the photo's own colours for the rest.
            made = made.copy(
                photo = kept.file, low = kept.low, high = kept.high, solid = 70, ink = 0, side = 0,
                key = Shade.mix(kept.common, android.graphics.Color.BLACK, .8f), ground = kept.common,
            )
            fill()
        }
    }.start()

    private fun keep() {
        val r = made.copy(label = made.label.ifEmpty { newLabel() })
        Recipes.save(this, r)
        Themes.choose(this, r.palette)
        finish()
    }

    private fun newLabel(): String {
        val taken = Recipes.own(this).map { it.label }
        return generateSequence(1) { it + 1 }.map { getString(R.string.theme_mine, it) }.first { it !in taken }
    }

    private fun askRemove() {
        AlertDialog.Builder(this).setMessage(R.string.theme_remove)
            .setPositiveButton(R.string.remove) { _, _ -> Recipes.remove(this, made.id); finish() }
            .setNegativeButton(R.string.cancel, null).show()
    }

    companion object {
        const val ID = "id"
        private const val PHOTO = 1
    }
}
