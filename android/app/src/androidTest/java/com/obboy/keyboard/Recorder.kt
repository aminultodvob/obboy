package com.obboy.keyboard

import android.annotation.TargetApi
import android.graphics.RenderNode
import android.view.View

/**
 * Draws a view the way the screen has it drawn, so that it can be timed. Android has let apps do this since version 10.
 * Its own class, because JUnit looks at every name a test mentions, and an older phone does not know [RenderNode].
 */
@TargetApi(29)
internal class Recorder(private val view: View) {
    private val node = RenderNode("keys").apply { setPosition(0, 0, view.width, view.height) }

    fun draw() {
        view.draw(node.beginRecording())
        node.endRecording()
    }
}
