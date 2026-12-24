package com.obboy.keyboard

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.SpannableString
import android.text.TextUtils
import android.text.style.RelativeSizeSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.NumberFormat

/** One subject of settings at a time. [MainActivity] has a door to each. */
class SettingsActivity : PageActivity() {
    enum class Part(val title: Int, val view: Int) {
        KEYS(R.string.keys, R.id.part_keys),
        WORDS(R.string.words, R.id.part_words),
        VOICE(R.string.voice, R.id.part_voice),
        TOUCH(R.string.touch, R.id.part_touch),
        CLIPS(R.string.clips, R.id.part_clips),
    }

    private val part by lazy { Part.entries[intent.getIntExtra(PART, 0).coerceIn(Part.entries.indices)] }
    private val preview by lazy { findViewById<Preview>(R.id.preview) }
    private val clips by lazy { ClipStore.of(this) }
    private val showClips = { fillClips() }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        title = getString(part.title)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar(part.title))
        }
        val page = layoutInflater.inflate(R.layout.settings, root, false) as ScrollView
        root.addView(page, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        setContentView(root)
        spread { l, t, r, b ->
            root.setPadding(l, t, r, 0)
            page.setPadding(dp(18), 0, dp(18), b + dp(20))
        }
        findViewById<View>(part.view).visibility = View.VISIBLE

        val prefs = Prefs(this)
        when (part) {
            Part.KEYS -> keys(prefs, page)
            Part.WORDS -> {
                switch(R.id.suggest, R.string.suggest, R.string.suggest_note, prefs.suggest) { prefs.suggest = it }
                switch(R.id.smart, R.string.smart, R.string.smart_note, prefs.smart) { prefs.smart = it }
                switch(R.id.learn, R.string.learn, R.string.learn_note, prefs.learn) { prefs.learn = it }
                findViewById<View>(R.id.forget).setOnClickListener { askToForget() }
            }
            Part.VOICE -> {
                switch(R.id.voice, R.string.voice, R.string.voice_note, prefs.voice) { prefs.voice = it }
                findViewById<View>(R.id.voice_allow).setOnClickListener { startActivity(Intent(this, VoiceActivity::class.java)) }
            }
            Part.TOUCH -> touch(prefs)
            Part.CLIPS -> {
                switch(R.id.clips, R.string.clips_keep, R.string.clips_keep_note, prefs.clips) { prefs.clips = it }
                findViewById<View>(R.id.clips_clear).setOnClickListener { clips.clear() }
                findViewById<View>(R.id.shots).setOnClickListener { startActivity(Intent(this, ShotsActivity::class.java)) }
                clips.load()
            }
        }
    }

    private fun keys(prefs: Prefs, page: ScrollView) {
        height(R.id.height, R.id.height_label, R.string.height, prefs.height) { prefs.height = it }
        height(R.id.height_side, R.id.height_side_label, R.string.height_side, prefs.heightSide) { prefs.heightSide = it }
        choice(R.id.hand, listOf(R.id.hand_wide, R.id.hand_left, R.id.hand_right), prefs.hand) { prefs.hand = it }
        choice(R.id.digits, listOf(R.id.digits_auto, R.id.digits_bangla, R.id.digits_english), prefs.digits) { prefs.digits = it }
        choice(R.id.signs, listOf(R.id.signs_theme, R.id.signs_always, R.id.signs_never), prefs.signs) { prefs.signs = it }
        switch(R.id.number_row, R.string.number_row, R.string.number_row_note, prefs.numberRow) { prefs.numberRow = it }
        switch(R.id.large, R.string.large, R.string.large_note, prefs.large) { prefs.large = it }
        switch(R.id.key_shapes, R.string.key_shapes, R.string.key_shapes_note, prefs.keyShapes) { prefs.keyShapes = it }
        switch(R.id.language_key, R.string.language_key, R.string.language_key_note, prefs.languageKey) { prefs.languageKey = it }
        switch(R.id.hints, R.string.hints, R.string.hints_note, prefs.hints) { prefs.hints = it }
        // Every setting here changes the preview, so it stays in sight.
        val all = findViewById<View>(R.id.part_keys)
        page.setOnScrollChangeListener { _, _, y, _, _ ->
            val room = (all.height - preview.bottom).coerceAtLeast(0)
            preview.translationY = (y - preview.top).coerceIn(0, room).toFloat()
        }
    }

    private fun touch(prefs: Prefs) {
        val root = findViewById<View>(R.id.part_touch)
        level(R.id.buzz, R.id.buzz_label, BUZZ.size - 1, prefs.buzz, { getString(R.string.buzz, getString(BUZZ[it])) }) {
            prefs.buzz = it
            Feedback(root).apply { buzz = it }.tap()
        }
        level(R.id.sound, R.id.sound_label, 10, prefs.sound / 10, { getString(R.string.sound, if (it == 0) getString(R.string.off) else percent(it * 10)) }) {
            prefs.sound = it * 10
            Feedback(root).apply { buzz = 0; sound = it * 10 }.key(Kind.CHAR)
        }
    }

    private fun choice(group: Int, buttons: List<Int>, now: Int, set: (Int) -> Unit) = findViewById<RadioGroup>(group).run {
        check(buttons[now])
        setOnCheckedChangeListener { _, id ->
            set(buttons.indexOf(id))
            preview.refresh()
        }
    }

    /** A name, a line on what it does, and the preview shows it at once. */
    private fun switch(id: Int, name: Int, note: Int, on: Boolean, set: (Boolean) -> Unit) = findViewById<Switch>(id).run {
        text = noted(getString(name), getString(note))
        isChecked = on
        setOnCheckedChangeListener { _, now ->
            set(now)
            preview.refresh()
            wear()
        }
    }

    private fun noted(title: String, note: String) = SpannableString("$title\n$note").apply { setSpan(RelativeSizeSpan(.82f), title.length, length, 0) }

    private fun askToForget() {
        AlertDialog.Builder(this)
            .setMessage(R.string.forget_ask)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.forget_yes) { _, _ ->
                Words.forget(this)
                Toast.makeText(this, R.string.forgotten, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun percent(n: Int) = NumberFormat.getPercentInstance(resources.configuration.locales[0]).format(n / 100.0)

    /** A slider that says its value above it, and lets it be felt at once. */
    private fun level(id: Int, label: Int, top: Int, now: Int, name: (Int) -> String, set: (Int) -> Unit) {
        val text = findViewById<TextView>(label)
        val bar = findViewById<SeekBar>(id)
        fun show(v: Int) {
            text.text = name(v)
            bar.contentDescription = name(v)
        }
        bar.max = top
        bar.progress = now
        show(now)
        bar.setOnSeekBarChangeListener(slid { show(it); set(it) })
    }

    private fun slid(act: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, value: Int, byUser: Boolean) = act(value)
        override fun onStartTrackingTouch(bar: SeekBar) = Unit
        override fun onStopTrackingTouch(bar: SeekBar) = Unit
    }

    private fun height(id: Int, label: Int, name: Int, now: Int, set: (Int) -> Unit) = level(
        id, label, (SizeView.TALLEST - SizeView.LOWEST) / SizeView.STEP, (now - SizeView.LOWEST) / SizeView.STEP,
        { getString(name, percent(SizeView.LOWEST + it * SizeView.STEP)) },
    ) {
        set(SizeView.LOWEST + it * SizeView.STEP)
        preview.refresh()
    }

    /** What was copied, to copy again, keep or remove. */
    private fun fillClips() {
        val list = findViewById<LinearLayout>(R.id.clips_list)
        val all = clips.all
        list.removeAllViews()
        for (c in all) list.addView(LinearLayout(this).apply {
            tag = CARD
            background = card(0)
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(60)
            if (c.picture != null) addView(ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = GradientDrawable().apply { setColor(worn?.hint ?: 0); cornerRadius = 10 * density }
                clipToOutline = true
                contentDescription = getString(R.string.picture)
                clips.look(c, dp(64)) { setImageBitmap(it) }
            }, LinearLayout.LayoutParams(dp(64), dp(64)).apply { setMargins(dp(12), dp(10), 0, dp(10)) })
            addView(text(16f).apply {
                text = c.text.take(300)
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(18), dp(12), 0, dp(12))
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(
                IconButton(this@SettingsActivity, Icons.pin, if (c.pinned) R.string.unpin else R.string.pin, lit = c.pinned) { clips.pin(c) },
                LinearLayout.LayoutParams(dp(48), dp(56)),
            )
            addView(IconButton(this@SettingsActivity, Icons.cross, R.string.remove) { clips.remove(c) }, LinearLayout.LayoutParams(dp(48), dp(56)))
            setOnClickListener {
                if (c.picture == null) copy(ClipData.newPlainText("", c.text))
                else Pictures.copy(applicationContext, Uri.fromFile(clips.file(c)), c.type, c.type) { if (it != null) copy(ClipData.newUri(contentResolver, "", it)) }
            }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        colour(list)
        findViewById<View>(R.id.clips_empty).visibility = if (all.isEmpty()) View.VISIBLE else View.GONE
        findViewById<View>(R.id.clips_clear).visibility = if (all.any { !it.pinned }) View.VISIBLE else View.GONE
    }

    private fun copy(what: ClipData) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(what)
        Toast.makeText(this, R.string.clips_copied, Toast.LENGTH_SHORT).show()
    }

    override fun onResume() {
        super.onResume()
        wear()
        if (part == Part.KEYS) preview.refresh()
        if (part == Part.VOICE) {
            val can = Voice.available(this)
            findViewById<View>(R.id.voice).isEnabled = can
            findViewById<View>(R.id.voice_none).visibility = if (can) View.GONE else View.VISIBLE
            findViewById<View>(R.id.voice_allow).visibility = if (can && !Voice.allowed(this)) View.VISIBLE else View.GONE
        }
        if (part == Part.CLIPS) {
            clips.watchers += showClips
            fillClips()
            val note = Shots.name(this)?.let { getString(R.string.shots_on, it) } ?: getString(R.string.shots_title)
            findViewById<TextView>(R.id.shots).text = noted(getString(R.string.shots), note)
        }
    }

    override fun onPause() {
        clips.watchers -= showClips
        super.onPause()
    }

    companion object {
        const val PART = "part"
        private val BUZZ = listOf(R.string.off, R.string.buzz_light, R.string.buzz_phone, R.string.buzz_strong)
    }
}
