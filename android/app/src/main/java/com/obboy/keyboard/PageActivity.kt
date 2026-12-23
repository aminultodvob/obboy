package com.obboy.keyboard

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** A page of the app. It wears the keyboard's own theme, and draws behind the system's bars. */
abstract class PageActivity : Activity() {
    protected val density by lazy { resources.displayMetrics.density }
    protected fun dp(v: Int) = (v * density).toInt()
    protected var worn: Palette? = null
        private set

    /** Call once the content is set. [pads] gets the room the system's bars need. */
    protected fun spread(pads: (left: Int, top: Int, right: Int, bottom: Int) -> Unit) {
        val content = findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        content.setOnApplyWindowInsetsListener { _, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                pads(i.left, i.top, i.right, i.bottom)
                // Taken care of here, so a preview inside does not make room for the bars again.
                WindowInsets.CONSUMED
            } else @Suppress("DEPRECATION") {
                pads(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
                insets.consumeSystemWindowInsets()
            }
        }
        if (Build.VERSION.SDK_INT in 30..34) {
            @Suppress("DEPRECATION") // From 35 on this is always so.
            window.setDecorFitsSystemWindows(false)
        }
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
        }
    }

    /** True if the look changed. */
    protected fun wear(theme: Palette = Themes.current(this)): Boolean {
        val p = theme.page
        if (p === worn) return false
        worn = p
        window.setBackgroundDrawable(Skin(p.wall, density).drawable())
        barIcons(dark = !p.dark)
        colour(findViewById(android.R.id.content))
        return true
    }

    protected fun colour(v: View) {
        val p = worn ?: return
        if (v is Preview || v is ThemeCard) return
        if (v is ViewGroup) for (i in 0 until v.childCount) colour(v.getChildAt(i))
        if (v is SeekBar) {
            v.thumbTintList = ColorStateList.valueOf(p.accent)
            v.progressTintList = ColorStateList.valueOf(p.accent)
            v.progressBackgroundTintList = ColorStateList.valueOf(p.hint)
        }
        if (v.background != null && v.tag == CARD) v.background = card(p.chosen)
        if (v is TextView) {
            v.setTextColor(if (v.tag == LINK) p.accent else if (v.tag == NOTE) p.hint else p.ink)
            v.setHintTextColor(p.hint)
            v.typeface = Fonts.page(this, if (v.typeface?.isBold == true || v.tag == LINK) 700 else 500)
        }
        val ticks = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(p.accent, p.hint))
        if (v is RadioButton) v.buttonTintList = ticks
        if (v is Switch) {
            v.thumbTintList = ticks
            v.trackTintList = ticks.withAlpha(90)
        }
    }

    protected fun card(color: Int, round: Int = 18) = RippleDrawable(
        ColorStateList.valueOf(worn?.pressed ?: Color.GRAY),
        GradientDrawable().apply { setColor(color); cornerRadius = round * density }, null,
    )

    protected fun text(size: Float, string: Int = 0, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        if (string != 0) setText(string)
        typeface = Fonts.page(context, if (bold) 700 else 500)
    }

    /** The way back, the page's name, and at the end whatever the page needs there. */
    protected fun topBar(title: Int, end: View? = null) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(IconButton(this@PageActivity, Icons.back, R.string.go_back) { finish() }, LinearLayout.LayoutParams(dp(52), dp(56)))
        addView(text(22f, title, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (end != null) addView(end)
    }

    /** One of our line icons, in the page's own ink. */
    @android.annotation.SuppressLint("ViewConstructor")
    protected class IconButton(private val page: PageActivity, private val icon: android.graphics.Path.() -> Unit, name: Int, private val lit: Boolean = false, act: () -> Unit) : View(page) {
        private val icons = Icons(page.density)
        init {
            contentDescription = page.getString(name)
            foreground = page.card(0, 26)
            setOnClickListener { act() }
        }
        override fun onDraw(c: android.graphics.Canvas) =
            icons.draw(c, width / 2f, height / 2f, page.worn?.let { if (lit) it.accent else it.quiet } ?: 0, filled = lit, build = icon)
    }

    private fun barIcons(dark: Boolean) {
        if (Build.VERSION.SDK_INT >= 30) {
            val bits = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (dark) bits else 0, bits)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                if (dark) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else 0
        }
    }

    /** A card with a dashed edge and a plus: make one of your own. */
    protected fun newCard(act: () -> Unit): View = FrameLayout(this).apply {
        contentDescription = getString(R.string.theme_new)
        setOnClickListener { act() }
        addView(object : View(context) {
            private val icons = Icons(density)
            private val words = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = Fonts.get(context, Fonts.BANGLA, 600)
            }
            private val dash = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 1.6f * density
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(6 * density, 5 * density), 0f)
            }
            override fun onMeasure(w: Int, h: Int) = MeasureSpec.getSize(w).let { setMeasuredDimension(it, ThemeCard.height(it, density)) }
            override fun onDraw(c: android.graphics.Canvas) {
                val p = worn ?: return
                val low = height - 32 * density
                dash.color = p.hint
                val r = 14 * density
                c.drawRoundRect(5 * density, 5 * density, width - 5 * density, low + 3 * density, r, r, dash)
                icons.draw(c, width / 2f, low / 2 + 4 * density, p.accent, scale = 1.25f, build = Icons.plus)
                words.color = p.ink
                words.textSize = 13.5f * density
                c.drawText(getString(R.string.theme_new), width / 2f, low + 23.5f * density, words)
            }
        })
    }

    companion object {
        const val CARD = "card"
        const val LINK = "link"
        const val NOTE = "note"
    }
}
