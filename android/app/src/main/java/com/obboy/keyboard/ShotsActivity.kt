package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Says what is looked at and what is not, then lets the person show us the folder with the phone's screenshots. */
class ShotsActivity : PageActivity() {
    private lateinit var allow: TextView
    private lateinit var refuse: TextView
    private lateinit var state: TextView

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        state = text(15f, bold = true).apply {
            tag = LINK
            gravity = Gravity.CENTER
        }
        val points = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // On its side a phone has room for the picture or for the words.
            if (!resources.low) addView(Badge(), LinearLayout.LayoutParams(dp(236), dp(116)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(14); bottomMargin = dp(16) })
            addView(text(24f, R.string.shots_title, bold = true).apply { gravity = Gravity.CENTER }, wide(bottom = 10))
            addView(state, wide(bottom = 10))
            for (s in listOf(R.string.shots_point_what, R.string.shots_point_how, R.string.shots_point_keep)) addView(
                text(16f, s).apply {
                    setLineSpacing(0f, 1.12f)
                    setPadding(dp(18), dp(14), dp(18), dp(14))
                    tag = CARD
                    background = card(0)
                },
                wide(bottom = 8),
            )
        }
        allow = text(17f, bold = true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { ask() }
        }
        refuse = text(15f, bold = true).apply {
            tag = LINK
            gravity = Gravity.CENTER
            setOnClickListener { leave() }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar(R.string.shots))
            addView(ScrollView(context).apply { isVerticalScrollBarEnabled = false; addView(points) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(allow, LinearLayout.LayoutParams(MATCH_PARENT, dp(58)).apply { topMargin = dp(10) })
            addView(refuse, LinearLayout.LayoutParams(MATCH_PARENT, dp(52)).apply { bottomMargin = dp(4) })
        }
        setContentView(root)
        spread { l, t, r, b -> root.setPadding(dp(18) + l, t, dp(18) + r, b) }
    }

    @Suppress("DEPRECATION") // Its successor needs a library this app has no other use for.
    private fun ask() = try {
        startActivityForResult(Shots.ask(), 1)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.shots_none, Toast.LENGTH_LONG).show()
    }

    /** "Turn it off", or "not now" and never again by itself. */
    private fun leave() {
        val was = Shots.isOn(this)
        Shots.refuse(this)
        if (was) show() else finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val folder = data?.data
        if (result != RESULT_OK || folder == null) return
        if (runCatching { Shots.allow(this, folder) }.isFailure) return Toast.makeText(this, R.string.shots_none, Toast.LENGTH_LONG).show()
        // Back to where the person was going to send it.
        finish()
    }

    override fun onResume() {
        super.onResume()
        wear()
        show()
    }

    private fun show() {
        val p = worn ?: return
        val on = Shots.isOn(this)
        state.visibility = if (on) View.VISIBLE else View.GONE
        if (on) state.text = getString(R.string.shots_on, Shots.name(this))
        allow.setText(if (on) R.string.shots_other else R.string.shots_allow)
        allow.setTextColor(if (on) p.ink else p.onAction)
        allow.background = card(if (on) p.chosen else p.action, 29)
        refuse.setText(if (on) R.string.shots_stop else R.string.later)
    }

    /** What will be seen: the little picture above the keys. */
    @SuppressLint("ViewConstructor")
    private inner class Badge : View(this) {
        private val icons = Icons(density)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Fonts.get(context, Fonts.BANGLA, 500)
            textSize = 14.5f * density
        }
        private val box = RectF()

        private fun rounded(c: Canvas, l: Float, t: Float, r: Float, b: Float, round: Float, color: Int) {
            fill.color = color
            box.set(l * density, t * density, r * density, b * density)
            c.drawRoundRect(box, round * density, round * density, fill)
        }

        override fun onDraw(c: Canvas) {
            val p = worn ?: return
            rounded(c, 0f, 0f, 236f, 116f, 20f, p.ground)
            icons.draw(c, 24 * density, 27 * density, p.quiet, build = Icons.more)
            icons.draw(c, 212 * density, 27 * density, p.quiet, build = Icons.microphone)
            val s = getString(R.string.shots)
            val wide = words.measureText(s) / density + 54
            val left = 118 - wide / 2
            rounded(c, left, 10f, left + wide, 44f, 17f, p.chosen)
            rounded(c, left + 6, 14.5f, left + 31, 39.5f, 6f, p.accent)
            icons.draw(c, (left + 18.5f) * density, 27 * density, p.ground, scale = .7f, build = Icons.picture)
            words.color = p.ink
            c.drawText(s, (left + 40) * density, 32 * density, words)
            // The first keys below it.
            for (line in 0..1) for (i in 0 until 8) {
                val x = 8f + i * 27.6f
                rounded(c, x, 54f + line * 32, x + 23.6f, 80f + line * 32, 6f, p.key)
            }
        }
    }
}
