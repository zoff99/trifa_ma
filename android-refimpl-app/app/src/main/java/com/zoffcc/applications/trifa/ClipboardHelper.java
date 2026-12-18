package com.zoffcc.applications.trifa;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.Toast;

/**
 * Copies text to the clipboard. Used by the info screens to copy keys and ids.
 */
final class ClipboardHelper
{
    /** Label of the clip (not shown to the user). */
    private static final String CLIP_LABEL = "tox";

    private ClipboardHelper()
    {
        // only static helpers
    }

    /** Copies the text and shows a short "copied" message. Empty text is not copied. */
    static void copy_text(final Context c, final String text)
    {
        try
        {
            if ((c == null) || (text == null) || (text.length() == 0))
            {
                return;
            }
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null)
            {
                return;
            }
            cm.setPrimaryClip(ClipData.newPlainText(CLIP_LABEL, text));
            Toast.makeText(c, R.string.info_copied, Toast.LENGTH_SHORT).show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
