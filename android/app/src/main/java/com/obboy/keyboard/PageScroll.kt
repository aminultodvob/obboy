package com.obboy.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.widget.ScrollView
import android.widget.TextView

/**
 * A page that fades out below the clock and goes on behind the system's lower bar and the keyboard, as far as it is padded.
 * What is being written stays above them. A ScrollView by itself counts the padding as room, and leaves the cursor behind the keys.
 */
@SuppressLint("ViewConstructor")
class PageScroll(context: Context) : ScrollView(context) {
    init {
        isVerticalScrollBarEnabled = false
        clipToPadding = false
        isVerticalFadingEdgeEnabled = true
        setFadingEdgeLength((16 * resources.displayMetrics.density).toInt())
    }

    /** Only at the top. So no room is kept for it below what is written either. */
    override fun getBottomFadingEdgeStrength() = 0f

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect) =
        super.computeScrollDeltaToGetChildRectOnScreen(Rect(rect.left, rect.top, rect.right, rect.bottom + paddingBottom - verticalFadingEdgeLength))

    /** The keyboard came, grew or went. */
    override fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        super.setPadding(left, top, right, bottom)
        post { (findFocus() as? TextView)?.run { bringPointIntoView(selectionEnd) } }
    }
}
