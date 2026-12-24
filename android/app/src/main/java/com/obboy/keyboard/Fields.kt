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

    /** An ordinary message, where words may be learnt and English put right. Not an address, a number or a name to look up. */
    fun isProse(info: EditorInfo): Boolean = !isPrivate(info) && kind(info) == Core.TEXT &&
        info.inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS == 0

    /**
     * Where words are offered. Bangla needs them to be spelt right at all, so only privacy stands in the way. An app
     * that asks for no suggestions means a dictionary, and gets none for English.
     */
    fun wantsWords(info: EditorInfo, layout: Int): Boolean = !isPrivate(info) &&
        (layout == Core.PHONETIC || layout == Core.PROBHAT || layout == Core.ENGLISH && isProse(info))

    /** Where another layout can be chosen: everywhere but in passwords and PINs. */
    fun takesLayouts(info: EditorInfo) = !isSecret(info)

    /** Where the app wants capitals, as [Core.field] takes it. More than one may be set. */
    fun capitals(info: EditorInfo): Int = when {
        info.inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT -> 0
        info.inputType and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0 -> 3
        info.inputType and InputType.TYPE_TEXT_FLAG_CAP_WORDS != 0 -> 2
        info.inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES != 0 -> 1
        else -> 0
    }

    /** An action only this app knows. */
    private fun hasOwnAction(info: EditorInfo) = info.actionLabel != null && info.actionId != 0
    fun actionId(info: EditorInfo) = if (hasOwnAction(info)) info.actionId else info.imeOptions and EditorInfo.IME_MASK_ACTION

    /** Elsewhere a line break would be lost, and the app waits for the key. */
    fun hasLines(info: EditorInfo) = info.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
        info.inputType and (InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_IME_MULTI_LINE) != 0

    fun action(info: EditorInfo): KeyboardView.Action {
        if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return KeyboardView.Action.NEW_LINE
        if (hasOwnAction(info)) return KeyboardView.Action.GO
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
