package com.obboy.keyboard

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch

/** Every theme, all free. A tap puts one on, here and on the keyboard. */
class ThemesActivity : PageActivity() {
    private val list by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
    private var cards = emptyList<ThemeCard>()
    private var auto: Switch? = null
    private var shown: List<Recipe>? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(list)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar(R.string.themes))
            addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
        spread(MOST) { l, t, r, b ->
            root.setPadding(l, t, r, 0)
            scroll.setPadding(dp(14), 0, dp(14), b + dp(20))
        }
        fill()
    }

    private fun fill() {
        val own = Recipes.own(this)
        shown = own
        list.removeAllViews()
        cards = emptyList()
        list.addView(Switch(this).apply {
            setText(R.string.theme_auto)
            textSize = 17f
            tag = CARD
            background = card(0)
            minHeight = dp(56)
            setPadding(dp(16), 0, dp(16), 0)
            isChecked = Prefs(context).autoTheme
            setOnCheckedChangeListener { _, on ->
                if (on != Prefs(context).autoTheme) Themes.follow(context, on)
                look()
            }
            auto = this
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { marginStart = dp(5); marginEnd = dp(5); topMargin = dp(4) })
        group(R.string.themes_own, own.map { it.palette }, own)
        group(R.string.themes_calm, Themes.CALM)
        group(R.string.themes_scenes, Themes.SCENES)
        group(R.string.themes_lights, Themes.LIGHTS)
        group(R.string.themes_colours, Themes.COLOURS)
        wear()
        colour(list)
        cards.forEach { it.on(worn!!) }
    }

    private fun look() {
        wear()
        cards.forEach { it.on(worn!!) }
        list.invalidateAll()
    }

    private fun group(title: Int, themes: List<Palette>, own: List<Recipe>? = null) {
        list.addView(text(17f, title, bold = true).apply { setPadding(dp(6), dp(18), 0, dp(6)) })
        val views = ArrayList<View>()
        if (own != null) views += newCard { edit(null) }
        themes.forEachIndexed { i, theme ->
            val card = ThemeCard(this).apply {
                this.theme = theme
                setOnClickListener {
                    Themes.choose(context, theme)
                    look()
                    // Choosing by day a dark one ends the changing by itself.
                    auto?.isChecked = Prefs(context).autoTheme
                }
            }
            cards = cards + card
            views += if (own == null) card else FrameLayout(this).apply {
                addView(card)
                val pen = PenButton(this@ThemesActivity, theme) { edit(own[i]) }
                addView(pen, FrameLayout.LayoutParams(dp(44), dp(44), android.view.Gravity.TOP or android.view.Gravity.END))
            }
        }
        val columns = ThemeCard.columns(resources.configuration.screenWidthDp.coerceAtMost(MOST).toFloat(), 172)
        for (line in views.chunked(columns)) list.addView(LinearLayout(this).apply {
            for (v in line) addView(v, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            repeat(columns - line.size) { addView(View(context), LinearLayout.LayoutParams(0, 1, 1f)) }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(6) })
    }

    private fun LinearLayout.invalidateAll() {
        for (i in 0 until childCount) (getChildAt(i) as? LinearLayout)?.let { r -> for (j in 0 until r.childCount) r.getChildAt(j).let { it.invalidate(); (it as? FrameLayout)?.getChildAt(0)?.invalidate() } }
    }

    private fun edit(r: Recipe?) = startActivity(Intent(this, MakerActivity::class.java).putExtra(MakerActivity.ID, r?.id))

    override fun onResume() {
        super.onResume()
        if (Recipes.own(this) !== shown) fill() else if (wear()) cards.forEach { it.on(worn!!) }
    }

    private companion object {
        /** Pictures can fill more of a tablet than lines of text. */
        const val MOST = 1000
    }
}
