package com.obboy.keyboard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** One lesson, and on to the next. */
class LessonActivity : PageActivity() {
    private val prefs by lazy { Prefs(this) }
    private val layout by lazy { intent.getIntExtra(LAYOUT, Core.PHONETIC) }
    private val number by lazy { intent.getIntExtra(NUMBER, 0).coerceIn(Lessons.of(layout).indices) }
    private val body by lazy { LinearLayout(this).apply { orientation = LinearLayout.VERTICAL } }
    private lateinit var drill: Drill
    private lateinit var choose: TextView
    private var praise: TextView? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val lesson = Lessons.of(layout)[number]
        setTitle(lesson.title)
        // The keyboard asks for it when the field opens.
        prefs.layout = layout
        drill = Drill(this, lesson, layout, ::finished)
        choose = button(R.string.practice_choose) { if (enabled) input.showInputMethodPicker() else startActivity(Intent(this, WelcomeActivity::class.java)) }
        body.addView(choose, wide(bottom = 10))
        body.addView(drill)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar(lesson.title))
            addView(ScrollView(context).apply { isVerticalScrollBarEnabled = false; setPadding(dp(18), 0, dp(18), 0); addView(body) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
        spread { l, t, r, b -> root.setPadding(l, t, r, b) }
    }

    private fun finished() {
        prefs.lessons += "$layout-$number"
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(body.windowToken, 0)
        val last = number == Lessons.of(layout).size - 1
        body.removeAllViews()
        praise = text(26f, R.string.well_done, bold = true).apply { gravity = Gravity.CENTER }
        body.addView(praise, wide(top = 28, bottom = 20))
        val next = button(if (last) R.string.all_lessons else R.string.next_lesson) {
            if (!last) startActivity(ask(this, layout, number + 1))
            finish()
        }.apply { gravity = Gravity.CENTER }
        body.addView(next, wide())
        colour(body)
        lit(next)
    }

    private fun dress() {
        wear()
        if (praise != null) return
        choose.visibility = if (chosen) View.GONE else View.VISIBLE
        lit(choose)
        drill.show()
    }

    override fun onResume() {
        super.onResume()
        dress()
    }

    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (!focused) return
        dress()
        if (praise == null && chosen) drill.start()
    }

    companion object {
        private const val LAYOUT = "layout"
        private const val NUMBER = "number"
        fun ask(context: Context, layout: Int, number: Int): Intent =
            Intent(context, LessonActivity::class.java).putExtra(LAYOUT, layout).putExtra(NUMBER, number)
    }
}
