package com.obboy.keyboard

import android.app.AlertDialog
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/** What is kept, where, for how long, and one button that deletes it. */
class PrivacyActivity : PageActivity() {
    private val delete by lazy { button(R.string.wipe) { ask() } }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setTitle(R.string.privacy_title)
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(16f, R.string.privacy_short).apply { setLineSpacing(0f, 1.15f) }, wide(top = 6, bottom = 14))
            for ((name, what) in KEPT) addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                tag = CARD
                background = card(0)
                setPadding(dp(18), dp(14), dp(18), dp(14))
                addView(text(17f, name, bold = true))
                addView(text(15f, what).apply { setLineSpacing(0f, 1.12f) }, wide(top = 3))
            }, wide(bottom = 8))
            addView(delete, wide(top = 12))
            addView(text(14f, R.string.wipe_note).apply { tag = NOTE }, wide(top = 8))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar(R.string.privacy_title))
        }
        val page = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(list)
        }
        root.addView(page, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        setContentView(root)
        spread { l, t, r, b ->
            root.setPadding(l, t, r, 0)
            page.setPadding(dp(18), 0, dp(18), b + dp(20))
        }
    }

    private fun ask() {
        AlertDialog.Builder(this)
            .setMessage(R.string.wipe_ask)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.wipe_yes) { _, _ -> wipe() }
            .show()
    }

    private fun wipe() {
        Words.forget(this)
        ClipStore.of(this).wipe()
        EmojiStore.forget(this)
        Pictures.forget(this)
        Recipes.removeAll(this)
        wear()
        lit(delete)
        Toast.makeText(this, R.string.wiped, Toast.LENGTH_SHORT).show()
    }

    override fun onResume() {
        super.onResume()
        wear()
        lit(delete)
    }

    private companion object {
        val KEPT = listOf(
            R.string.kept_words to R.string.kept_words_note,
            R.string.kept_clips to R.string.kept_clips_note,
            R.string.kept_emoji to R.string.kept_emoji_note,
            R.string.kept_pictures to R.string.kept_pictures_note,
            R.string.kept_shots to R.string.kept_shots_note,
            R.string.kept_themes to R.string.kept_themes_note,
            R.string.kept_never to R.string.kept_never_note,
            R.string.kept_voice to R.string.kept_voice_note,
        )
    }
}
