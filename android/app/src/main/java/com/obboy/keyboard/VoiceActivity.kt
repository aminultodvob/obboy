package com.obboy.keyboard

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Says what becomes of a voice, then asks for the microphone. A keyboard cannot ask by itself. */
class VoiceActivity : PageActivity() {
    private lateinit var allow: TextView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val points = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(Badge(), LinearLayout.LayoutParams(dp(132), dp(132)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(10); bottomMargin = dp(14) })
            addView(text(24f, R.string.voice_title, bold = true).apply { gravity = Gravity.CENTER }, wide(bottom = 16))
            for (s in listOf(R.string.voice_point_tap, R.string.voice_point_service, R.string.voice_point_keep)) addView(
                text(16f, s).apply {
                    setLineSpacing(0f, 1.12f)
                    setPadding(dp(18), dp(14), dp(18), dp(14))
                    tag = CARD
                    background = card(0)
                },
                wide(bottom = 8),
            )
        }
        allow = text(17f, R.string.voice_allow, bold = true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { ask() }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar(R.string.voice))
            addView(ScrollView(context).apply { isVerticalScrollBarEnabled = false; addView(points) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(allow, LinearLayout.LayoutParams(MATCH_PARENT, dp(58)).apply { topMargin = dp(10); bottomMargin = dp(14) })
        }
        setContentView(root)
        spread { l, t, r, b -> root.setPadding(dp(18) + l, t, dp(18) + r, b) }
    }

    private fun wide(bottom: Int) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(bottom) }

    private fun ask() {
        // Asked before and refused for good: only the phone's settings can change it now.
        if (Prefs(this).store.getBoolean(ASKED, false) && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            return
        }
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        // Empty when the question was only interrupted.
        if (results.isNotEmpty()) Prefs(this).store.edit().putBoolean(ASKED, true).apply()
        showButton()
    }

    override fun onResume() {
        super.onResume()
        wear()
        showButton()
    }

    /** Back to the field the person came from, where the keyboard now listens. */
    private fun showButton() {
        if (Voice.allowed(this)) return finish()
        val p = worn ?: return
        val refused = Prefs(this).store.getBoolean(ASKED, false) && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        allow.setText(if (refused) R.string.voice_settings else R.string.voice_allow)
        allow.setTextColor(p.onAction)
        allow.background = card(p.action, 29)
    }

    @SuppressLint("ViewConstructor")
    private inner class Badge : View(this) {
        private val icons = Icons(density)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val p = worn ?: return
            val x = width / 2f
            ring.color = p.accent
            for ((r, a) in listOf(64 to 26, 52 to 40)) {
                ring.alpha = a
                c.drawCircle(x, x, r * density, ring)
            }
            ring.color = p.action
            c.drawCircle(x, x, 40 * density, ring)
            icons.draw(c, x, x, p.onAction, scale = 1.8f, build = Icons.microphone)
        }
    }

    private companion object {
        const val ASKED = "askedForMicrophone"
    }
}
