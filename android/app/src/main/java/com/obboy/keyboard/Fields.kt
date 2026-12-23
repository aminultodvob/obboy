package com.obboy.keyboard

import android.text.InputType
import android.view.inputmethod.EditorInfo

/** Translates Android's description of a text field into the core's words. */
object Fields {
    fun kind(info: EditorInfo): Int {
        val type = info.inputType
        val variation = type and InputType.TYPE_MASK_VARIATION
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> Core.NUMBERS
            InputType.TYPE_CLASS_TEXT -> when (variation) {
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
                -> Core.EMAIL
                InputType.TYPE_TEXT_VARIATION_URI -> Core.URL
                InputType.TYPE_TEXT_VARIATION_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                -> Core.PASSWORD
                else -> Core.TEXT
            }
            // Terminals and games: raw keys, nothing composing, nothing remembered.
            else -> Core.PASSWORD
        }
    }

    fun isSecret(info: EditorInfo): Boolean = kind(info) == Core.PASSWORD ||
        info.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_NUMBER &&
        info.inputType and InputType.TYPE_MASK_VARIATION == InputType.TYPE_NUMBER_VARIATION_PASSWORD

    fun isPrivate(info: EditorInfo): Boolean =
        isSecret(info) || info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0

    /**
     * False where the app asks for no suggestions, or would show its own. An address bar asks because of addresses,
     * and there the core helps with Bangla only.
     */
    fun wantsWords(info: EditorInfo): Boolean = !isPrivate(info) &&
        info.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
        (info.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0 || kind(info) == Core.URL)

    /** Where another layout can be chosen. */
    fun takesLayouts(info: EditorInfo) = kind(info).let { it == Core.TEXT || it == Core.URL || it == Core.EMAIL }

    /** Where the app wants capitals, as [Core.field] takes it. More than one may be set. */
    fun capitals(info: EditorInfo): Int = when {
        info.inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT -> 0
        info.inputType and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0 -> 3
        info.inputType and InputType.TYPE_TEXT_FLAG_CAP_WORDS != 0 -> 2
        info.inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES != 0 -> 1
        else -> 0
    }

    fun action(info: EditorInfo): KeyboardView.Action {
        if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return KeyboardView.Action.NEW_LINE
        return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEND -> KeyboardView.Action.SEND
            EditorInfo.IME_ACTION_SEARCH -> KeyboardView.Action.SEARCH
            EditorInfo.IME_ACTION_NEXT -> KeyboardView.Action.NEXT
            EditorInfo.IME_ACTION_DONE -> KeyboardView.Action.DONE
            EditorInfo.IME_ACTION_GO -> KeyboardView.Action.GO
            else -> KeyboardView.Action.NEW_LINE
        }
    }
}
