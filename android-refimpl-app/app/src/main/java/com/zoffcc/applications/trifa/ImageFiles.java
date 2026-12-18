package com.zoffcc.applications.trifa;

import android.content.Context;
import android.net.Uri;

import java.net.URLConnection;
import java.util.Locale;

/**
 * Small helpers about image and video files, used by the image and video viewer.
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

    /**
     * True if the file (a path or a content:// uri) is a video, by its mime
     * type: first guessed from the file name, then asked from the storage
     * framework for content:// uris. The same rule the Media tab uses.
     */
    static boolean is_video(final Context c, final String path)
    {
        if (path == null)
        {
            return false;
        }
        try
        {
            final String lower = path.toLowerCase(Locale.US);

            final String mime_from_name = URLConnection.guessContentTypeFromName(lower);
            if ((mime_from_name != null) && mime_from_name.startsWith("video/"))
            {
                return true;
            }

            if ((c != null) && lower.startsWith("content://"))
            {
                try
                {
                    final String type = c.getContentResolver().getType(Uri.parse(path));
                    if ((type != null) && type.startsWith("video/"))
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
