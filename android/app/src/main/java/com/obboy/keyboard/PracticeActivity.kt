package com.obboy.keyboard

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Short lessons for Avro's spellings and for Probhat's keys, and what fingers can do besides tapping. */
class PracticeActivity : PageActivity() {
    private val prefs by lazy { Prefs(this) }
    private val list by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
    private val tabs = ArrayList<TextView>()
    private val layout get() = if (prefs.layout == Core.PROBHAT) Core.PROBHAT else Core.PHONETIC

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setTitle(R.string.practice)
        for ((i, name) in listOf(R.string.phonetic, R.string.probhat).withIndex()) tabs += text(16f, name, bold = true).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setOnClickListener {
                prefs.layout = i
                fill()
            }
        }
        val page = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(list)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar(R.string.practice))
            addView(LinearLayout(context).apply {
                setPadding(dp(18), dp(2), dp(18), dp(10))
                for ((i, t) in tabs.withIndex()) addView(t, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { if (i > 0) marginStart = dp(8) })
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(page, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
        spread { l, t, r, b ->
            root.setPadding(l, t, r, 0)
            page.setPadding(dp(18), 0, dp(18), b + dp(20))
        }
    }

    private fun fill() {
        val p = worn ?: return
        list.removeAllViews()
        val layout = layout
        for ((i, l) in Lessons.of(layout).withIndex()) list.addView(LinearLayout(this).apply {
            tag = CARD
            background = card(0)
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(64)
            setPadding(dp(18), dp(12), dp(16), dp(12))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text(17f, l.title, bold = true))
                addView(text(15f).apply {
                    tag = NOTE
                    text = l.lines.flatten().joinToString("  ") { it.word }
                }, wide(top = 2))
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if ("$layout-$i" in prefs.lessons) {
                addView(android.widget.ImageView(context).apply {
                    setImageDrawable(getDrawable(R.drawable.tick)!!.mutate().apply { setTint(p.accent) })
                    contentDescription = getString(R.string.done)
                })
            }
            setOnClickListener { startActivity(LessonActivity.ask(context, layout, i)) }
        }, wide(bottom = 8))
        list.addView(text(18f, R.string.tricks, bold = true), wide(top = 18, bottom = 8))
        for (t in listOf(R.string.trick_up, R.string.trick_slide, R.string.trick_hold_space, R.string.trick_erase, R.string.trick_hold)) {
            list.addView(text(16f, t).apply {
                tag = CARD
                background = card(0)
                setLineSpacing(0f, 1.12f)
                setPadding(dp(18), dp(12), dp(18), dp(12))
            }, wide(bottom = 8))
        }
        list.addView(text(15f, R.string.welcome_again, bold = true).apply {
            tag = LINK
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setOnClickListener { startActivity(Intent(context, WelcomeActivity::class.java)) }
        }, wide(top = 8))
        colour(list)
        for ((i, t) in tabs.withIndex()) {
            t.setTextColor(if (i == layout) p.onAction else p.ink)
            t.background = card(if (i == layout) p.action else p.chosen, 24)
            t.isSelected = i == layout
        }
    }

    override fun onResume() {
        super.onResume()
        wear()
        fill()
    }
}
