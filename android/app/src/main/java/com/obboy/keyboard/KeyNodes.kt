package com.obboy.keyboard

import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityNodeProvider

/** Tells TalkBack about the keys, which are drawings and not views. */
class KeyNodes(private val view: View, private val items: () -> List<Item>) : AccessibilityNodeProvider() {
    /** One thing that can be tapped. [more] is what holding it would offer. */
    class Item(val id: Int, val name: String, val place: RectF, val isKey: Boolean, val more: List<String>, val tap: (String?) -> Unit)

    private val manager = view.context.getSystemService(AccessibilityManager::class.java)
    private var focused = View.NO_ID
    private var hovered = View.NO_ID

    @Suppress("DEPRECATION") // Its replacement begins with Android 11 and 13.
    override fun createAccessibilityNodeInfo(id: Int): AccessibilityNodeInfo? {
        if (id == View.NO_ID) {
            val host = AccessibilityNodeInfo.obtain(view)
            view.onInitializeAccessibilityNodeInfo(host)
            items().forEach { host.addChild(view, it.id) }
            return host
        }
        val item = items().firstOrNull { it.id == id } ?: return null
        return AccessibilityNodeInfo.obtain(view, id).apply {
            packageName = view.context.packageName
            className = "android.widget.Button"
            contentDescription = item.name
            setParent(view)
            isEnabled = true
            isClickable = true
            isVisibleToUser = view.isShown
            isImportantForAccessibility = true
            val r = Rect().also(item.place::roundOut)
            setBoundsInParent(r)
            val at = IntArray(2).also(view::getLocationOnScreen)
            r.offset(at[0], at[1])
            setBoundsInScreen(r)
            // Lets people type by lifting the finger, if they chose that in TalkBack.
            if (Build.VERSION.SDK_INT >= 29) isTextEntryKey = item.isKey
            isAccessibilityFocused = id == focused
            addAction(AccessibilityAction.ACTION_CLICK)
            addAction(if (id == focused) AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS else AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS)
            item.more.forEachIndexed { i, s -> addAction(AccessibilityAction(MORE + i, s)) }
        }
    }

    override fun performAction(id: Int, action: Int, args: Bundle?): Boolean {
        val item = items().firstOrNull { it.id == id } ?: return id == View.NO_ID && view.performAccessibilityAction(action, args)
        when (action) {
            AccessibilityNodeInfo.ACTION_CLICK -> {
                item.tap(null)
                send(id, AccessibilityEvent.TYPE_VIEW_CLICKED)
            }
            AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> {
                if (focused == id) return false
                focused = id
                view.invalidate()
                send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED)
            }
            AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS -> {
                if (focused != id) return false
                focused = View.NO_ID
                send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED)
            }
            in MORE until MORE + item.more.size -> item.tap(item.more[action - MORE])
            else -> return false
        }
        return true
    }

    /** A finger that explores the screen, or [View.NO_ID] when it left. */
    fun hover(id: Int) {
        if (id == hovered) return
        val old = hovered
        hovered = id
        if (id != View.NO_ID) send(id, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER)
        if (old != View.NO_ID) send(old, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
    }

    /** The keys changed their meaning. */
    fun changed() {
        view.parent?.requestSendAccessibilityEvent(
            view,
            event(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED).apply {
                setSource(view)
                contentChangeTypes = AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE
            },
        )
    }

    private fun send(id: Int, type: Int) {
        if (!manager.isEnabled) return
        val e = event(type).apply {
            setSource(view, id)
            contentDescription = items().firstOrNull { it.id == id }?.name
        }
        view.parent?.requestSendAccessibilityEvent(view, e)
    }

    @Suppress("DEPRECATION")
    private fun event(type: Int) = AccessibilityEvent.obtain(type).apply {
        packageName = view.context.packageName
        className = "android.widget.Button"
        isEnabled = true
    }

    private companion object {
        /** Our own actions start above the system's. */
        const val MORE = 0x02000000
    }
}
