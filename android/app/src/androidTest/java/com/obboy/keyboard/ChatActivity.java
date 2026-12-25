package com.obboy.keyboard;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.InputContentInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.InputStream;

/**
 * Another app, as far as the phone can tell: it comes with the tests, but has a process and rights of its own. Its field
 * takes pictures and says what came, and its button copies one. In Java, for it has no Kotlin library to lean on.
 */
public class ChatActivity extends Activity {
    private int count;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView given = new TextView(this);
        given.setText("nothing yet");
        EditText box = new EditText(this) {
            @Override public InputConnection onCreateInputConnection(EditorInfo info) {
                InputConnection line = super.onCreateInputConnection(info);
                info.contentMimeTypes = new String[] {"image/gif", "image/png", "image/jpeg", "image/webp.wasticker"};
                return new InputConnectionWrapper(line, false) {
                    @Override public boolean commitContent(InputContentInfo what, int flags, Bundle options) {
                        boolean asks = (flags & INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0;
                        new Thread(() -> {
                            if (asks) what.requestPermission();
                            String s = look(what);
                            if (asks) what.releasePermission();
                            runOnUiThread(() -> given.setText(++count + ": " + s));
                        }).start();
                        return true;
                    }
                };
            }
        };
        // As the address bar of a browser does it.
        box.setText(getIntent().getStringExtra("text"));
        box.setSelectAllOnFocus(true);
        // As WhatsApp does it: a box to search in that asks for a number and takes a name too.
        int type = getIntent().getIntExtra("type", 0);
        if (type != 0) box.setRawInputType(type);
        Button copy = new Button(this);
        copy.setText("copy");
        copy.setAllCaps(false);
        copy.setOnClickListener(v -> getSystemService(ClipboardManager.class)
                .setPrimaryClip(ClipData.newUri(getContentResolver(), "", Uri.parse("content://com.obboy.keyboard.test.chat/one.png"))));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(40, 240, 40, 0);
        page.addView(given);
        page.addView(box);
        page.addView(copy);
        setContentView(page);
    }

    /** Its kind and its size, or what went wrong. */
    private String look(InputContentInfo what) {
        String kind = what.getDescription().getMimeType(0);
        try (InputStream in = getContentResolver().openInputStream(what.getContentUri())) {
            Bitmap b = BitmapFactory.decodeStream(in);
            return kind + " " + (b == null ? "not a picture" : b.getWidth() + "x" + b.getHeight());
        } catch (Exception e) {
            return kind + " " + e;
        }
    }
}
