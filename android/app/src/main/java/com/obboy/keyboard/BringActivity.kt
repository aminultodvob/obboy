package com.obboy.keyboard

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast

/**
 * Lets the person choose GIFs, or pictures for stickers, in the phone's own picker. The app sees only what was
 * chosen, and needs no permission for it. Nothing of this page itself can be seen.
 */
class BringActivity : PageActivity() {
    private val moving by lazy { intent.getBooleanExtra(MOVING, true) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (state != null) return
        val ask = if (Build.VERSION.SDK_INT >= 33) Intent(MediaStore.ACTION_PICK_IMAGES).putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MOST)
        else Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        try {
            startActivityForResult(ask.setType(if (moving) Pictures.GIF else "image/*"), 1)
        } catch (_: ActivityNotFoundException) {
            fail()
            finish()
        }
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        val many = data?.clipData
        val all = if (many != null) List(many.itemCount) { many.getItemAt(it).uri } else listOfNotNull(data?.data)
        if (result != RESULT_OK || all.isEmpty()) return finish()
        take(all.take(MOST))
    }

    fun take(all: List<Uri>) = Pictures.bring(applicationContext, all, moving) { n ->
        if (n < all.size) fail()
        if (n > 0) Pictures.announce(moving)
        finish()
    }

    private fun fail() = Toast.makeText(this, if (moving) R.string.bring_bad_gif else R.string.maker_photo_bad, Toast.LENGTH_LONG).show()

    companion object {
        private const val MOVING = "moving"
        private const val MOST = 20

        fun ask(context: Context, moving: Boolean): Intent =
            Intent(context, BringActivity::class.java).putExtra(MOVING, moving).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
