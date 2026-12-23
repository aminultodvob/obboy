package com.obboy.keyboard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Rings when a copied text is a day old, so that it goes though nobody opened the keyboard. */
class ClipsExpired : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val busy: PendingResult? = goAsync()
        ClipStore.of(context).expire { busy?.finish() }
    }
}
