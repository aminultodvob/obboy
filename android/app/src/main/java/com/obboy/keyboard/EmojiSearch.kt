package com.obboy.keyboard

/** The small text box of the emoji search. It types through a core of its own, so every layout works in it. */
class EmojiSearch(layout: Int, private val changed: (KeyboardView.Search) -> Unit) {
    val core = Core().apply {
        field(Core.TEXT, true, "")
        layout(layout)
    }
    private var done = ""
    private var composing = ""

    /** The bare keys: `love` typed in phonetic should find hearts too. */
    private var keys = ""
    var results: List<Emoji> = emptyList()
        private set

    fun key(c: Char) = then(c.toString()) { core.key(c) }
    fun text(s: String) = then(s) { core.text(s) }
    fun space() = then(" ") { core.space() }

    /** False when there was nothing left to erase. */
    fun backspace(): Boolean {
        if (done.isEmpty() && composing.isEmpty()) return false
        keys = keys.dropLast(1)
        apply(core.backspace(false))
        return true
    }

    /** Results still on their way must not bring the box back. */
    fun close() = EmojiStore.search(emptyList()) { }

    private fun then(typed: String, act: () -> Core.Result?) {
        keys += typed
        apply(act())
    }

    private fun apply(r: Core.Result?) {
        r ?: return
        if (r.finish) {
            done += composing
            composing = ""
        }
        done = done.dropLast(r.delete)
        if (r.commit.isNotEmpty()) {
            done += r.commit
            composing = ""
        }
        composing = r.composing
        val query = done + composing
        // The old results stay in sight until the new ones arrive.
        changed(KeyboardView.Search(query, results))
        EmojiStore.search(listOf(query, keys)) {
            results = it
            changed(KeyboardView.Search(query, it))
        }
    }
}
