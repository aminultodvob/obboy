package com.obboy.keyboard

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Process
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Every number that decides how touch feels. Lengths are in dp, times in milliseconds. */
object Feel {
    class Knob(val name: String, val usual: Int, val low: Int, val high: Int) {
        var now = usual
    }

    /** How far up a finger moves to mean the second letter. */
    val flick = Knob("flick", 16, 8, 40)
    val hold = Knob("hold", 340, 180, 700)
    /** How far along the space bar a slide changes the layout. */
    val slide = Knob("slide", 44, 24, 90)
    /** How far the finger moves for each letter the cursor passes. */
    val steer = Knob("steer", 9, 4, 20)
    /** How far left of where it began a finger on Backspace starts to pick words, and then for each word. */
    val wipe = Knob("wipe", 22, 10, 50)
    /** How wide fingers spread around the middle of a key. */
    val spread = Knob("spread", 10, 5, 16)
    /** How much the likely next letter counts, in percent. 0 turns it off. */
    val likely = Knob("likely", 70, 0, 150)

    val ALL = listOf(flick, hold, slide, steer, wipe, spread, likely)

    /** Changed only from the hidden page, see [MainActivity]. */
    fun load(prefs: Prefs) = ALL.forEach { it.now = prefs.store.getInt("feel_${it.name}", it.usual) }

    fun set(prefs: Prefs, k: Knob, v: Int) {
        k.now = v
        prefs.store.edit().putInt("feel_${k.name}", v).apply()
    }
}

/** What the fingers feel and hear. Silent and still wherever the phone is. */
class Feedback(private val view: View) {
    var buzz = 2
    var sound = 0
    private val audio by lazy { view.context.getSystemService(AudioManager::class.java) }

    @Suppress("DEPRECATION") // The new way in begins with Android 12.
    private val motor by lazy { view.context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator? }

    fun key(kind: Kind) {
        shake(HapticFeedbackConstants.KEYBOARD_TAP)
        if (sound != 0) aside { play(kind, sound / 100f) }
    }

    private fun play(kind: Kind, loud: Float) {
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val which = when (kind) {
            Kind.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            Kind.BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
            Kind.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            else -> AudioManager.FX_KEYPRESS_STANDARD
        }
        audio.playSoundEffect(which, loud)
    }

    fun tap() = shake(HapticFeedbackConstants.KEYBOARD_TAP)
    fun hold() = shake(HapticFeedbackConstants.LONG_PRESS)
    fun tick() = shake(HapticFeedbackConstants.CLOCK_TICK)

    private fun shake(what: Int) {
        val how = buzz
        when {
            how == 0 -> Unit
            how != 2 -> aside { drive(what, how) }
            // Since Android 15 the phone passes it on without keeping us waiting.
            Build.VERSION.SDK_INT >= 35 -> view.performHapticFeedback(what)
            // Before, every buzz held up the next letter, by 5 to 30 ms on Android 11.
            else -> aside { view.performHapticFeedback(what) }
        }
    }

    private fun drive(what: Int, how: Int) {
        val m = motor?.takeIf { it.hasVibrator() } ?: return
        val light = how == 1 || what == HapticFeedbackConstants.CLOCK_TICK
        val effect = when {
            Build.VERSION.SDK_INT >= 29 ->
                VibrationEffect.createPredefined(if (light) VibrationEffect.EFFECT_TICK else VibrationEffect.EFFECT_HEAVY_CLICK)
            else -> VibrationEffect.createOneShot(if (light) 8 else 24, if (light) 60 else 255)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            // As touch, so the phone's own setting decides whether it happens at all.
            m.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            @Suppress("DEPRECATION")
            if (Settings.System.getInt(view.context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0) m.vibrate(effect)
        }
    }

    private companion object {
        /** One buzz and one sound may wait. On a phone that cannot keep up the rest are dropped, not felt long after. */
        val hands = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, ArrayBlockingQueue(2), { act ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_DISPLAY)
                act.run()
            }, "feel").apply { isDaemon = true }
        }, ThreadPoolExecutor.DiscardPolicy())

        /** The keyboard may be put away in the meantime. Then there is nothing left to feel. */
        fun aside(act: () -> Unit) = hands.execute { runCatching(act) }
    }
}
