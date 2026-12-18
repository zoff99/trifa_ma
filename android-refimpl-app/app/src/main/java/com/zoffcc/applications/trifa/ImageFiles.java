package com.zoffcc.applications.trifa;

import android.content.Context;
import android.net.Uri;

import java.net.URLConnection;
import java.util.Locale;

/**
 * Small helpers about image files, shared by the image viewer and the media gallery.
 */
final class ImageFiles
{
    private ImageFiles()
    {
        // only static helpers
    }

    /**
     * True if the file (a path or a content:// uri) is an image:
     * first by its file name ending, then by its mime type.
     */
    static boolean is_image(final Context c, final String path)
    {
        if (path == null)
        {
            return false;
        }
        try
        {
            String lower = path.toLowerCase(Locale.US);

            // Fast extension check (helps with URIs that have extensions at the end)
            if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".gif") || lower.endsWith(".bmp") || lower.endsWith(".webp")
                || lower.endsWith(".heic") || lower.endsWith(".heif"))
            {
                return true;
            }

            // MIME type from name
            String mimeType = URLConnection.guessContentTypeFromName(lower);
            if (mimeType != null && mimeType.startsWith("image/"))
            {
                return true;
            }

            // Content resolver for URIs (Crucial for SAF files)
            if ((c != null) && lower.startsWith("content://"))
            {
                try
                {
                    String type = c.getContentResolver().getType(Uri.parse(path));
                    if (type != null && type.startsWith("image/"))
                    {
                        return true;
                    }
                }
                catch (Exception ignored)
                {
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return false;
    }
}
