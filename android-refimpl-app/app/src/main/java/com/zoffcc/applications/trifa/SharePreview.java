/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2026 Zoff <zoff@zoff.cc>
 * <p>
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * version 2 as published by the Free Software Foundation.
 * <p>
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * <p>
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the
 * Free Software Foundation, Inc., 51 Franklin Street, Fifth Floor,
 * Boston, MA  02110-1301, USA.
 */

package com.zoffcc.applications.trifa;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Parcelable;
import android.provider.OpenableColumns;

import java.util.ArrayList;
import java.util.List;

/**
 * Describes what another app shares to TRIfA, so the friend picker can show it:
 * the kind (text, photos, files), how many, a name and the total size.
 * <p>
 * ShareActivity calls put_extras() before it opens the picker.
 * Nothing here is logged: names and text are private.
 */
final class SharePreview
{
    // ---- the extras the picker reads ----
    static final String EXTRA_KIND = "share_preview_kind";
    static final String EXTRA_COUNT = "share_preview_count";
    static final String EXTRA_TITLE = "share_preview_title";
    static final String EXTRA_BYTES = "share_preview_bytes";
    // true: exactly one image is shared, no video or other file
    static final String EXTRA_ONE_IMAGE = "share_preview_one_image";

    // ---- values of EXTRA_KIND ----
    static final int KIND_NONE = 0;
    static final int KIND_TEXT = 1;
    static final int KIND_PHOTOS = 2;
    static final int KIND_FILES = 3;

    /** a shared text is cut to this many characters for the preview */
    private static final int TEXT_PREVIEW_MAX_CHARS = 200;

    private static final String IMAGE_TYPE_START = "image/";

    /** size is not known */
    static final long BYTES_UNKNOWN = -1L;

    private SharePreview()
    {
    }

    /**
     * Reads the share intent and puts the preview extras into the picker intent.
     * Never throws: if anything goes wrong the picker simply shows no preview.
     */
    static void put_extras(Context context, Intent share_intent, String action, String type, Intent picker_intent)
    {
        try
        {
            if ((context == null) || (share_intent == null) || (picker_intent == null))
            {
                return;
            }

            // ----- shared text -----
            final String text = share_intent.getStringExtra(Intent.EXTRA_TEXT);
            if (Intent.ACTION_SEND.equals(action) && ("text/plain".equals(type)) && (text != null))
            {
                picker_intent.putExtra(EXTRA_KIND, KIND_TEXT);
                picker_intent.putExtra(EXTRA_COUNT, 1);
                picker_intent.putExtra(EXTRA_TITLE, short_text(text));
                picker_intent.putExtra(EXTRA_BYTES, BYTES_UNKNOWN);
                return;
            }

            // ----- shared files -----
            final List<Uri> uris = shared_uris(share_intent, action);
            if (uris.isEmpty())
            {
                return;
            }

            int kind = KIND_FILES;
            if ((type != null) && (type.startsWith("image/")))
            {
                kind = KIND_PHOTOS;
            }

            String title = null;
            if (uris.size() == 1)
            {
                title = display_name(context, uris.get(0));
            }

            picker_intent.putExtra(EXTRA_KIND, kind);
            picker_intent.putExtra(EXTRA_COUNT, uris.size());
            picker_intent.putExtra(EXTRA_TITLE, title);
            picker_intent.putExtra(EXTRA_BYTES, total_size(context, uris));
            picker_intent.putExtra(EXTRA_ONE_IMAGE, (uris.size() == 1) && is_image(context, uris.get(0), type));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The one image that is shared, or null. */
    static Uri shared_image(Intent share_intent, String action)
    {
        final List<Uri> uris = shared_uris(share_intent, action);
        if (uris.size() == 1)
        {
            return uris.get(0);
        }
        return null;
    }

    /** Is this file an image? The other app can say a wrong type, so first ask for the type of the file. */
    private static boolean is_image(Context context, Uri uri, String share_type)
    {
        String file_type = null;
        try
        {
            file_type = context.getContentResolver().getType(uri);
        }
        catch (Exception e)
        {
            // some apps do not allow this. then use the type of the share.
        }

        if (file_type == null)
        {
            file_type = share_type;
        }
        return (file_type != null) && (file_type.startsWith(IMAGE_TYPE_START));
    }

    /** the first line of the text, at most TEXT_PREVIEW_MAX_CHARS characters */
    private static String short_text(String text)
    {
        String t = text.trim();
        final int newline = t.indexOf('\n');
        if (newline > 0)
        {
            t = t.substring(0, newline).trim();
        }
        if (t.length() > TEXT_PREVIEW_MAX_CHARS)
        {
            int cut = TEXT_PREVIEW_MAX_CHARS;
            // do not cut in the middle of an emoji (surrogate pair)
            if (Character.isHighSurrogate(t.charAt(cut - 1)))
            {
                cut = cut - 1;
            }
            t = t.substring(0, cut);
        }
        return t;
    }

    /** the file(s) of ACTION_SEND or ACTION_SEND_MULTIPLE */
    private static List<Uri> shared_uris(Intent share_intent, String action)
    {
        final List<Uri> result = new ArrayList<>();
        try
        {
            if (Intent.ACTION_SEND.equals(action))
            {
                final Parcelable p = share_intent.getParcelableExtra(Intent.EXTRA_STREAM);
                if (p instanceof Uri)
                {
                    result.add((Uri) p);
                }
            }
            else if (Intent.ACTION_SEND_MULTIPLE.equals(action))
            {
                final ArrayList<Parcelable> list = share_intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                if (list != null)
                {
                    for (Parcelable p : list)
                    {
                        if (p instanceof Uri)
                        {
                            result.add((Uri) p);
                        }
                    }
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return result;
    }

    /** the file name the other app gives us, or the last part of the path */
    private static String display_name(Context context, Uri uri)
    {
        Cursor c = null;
        try
        {
            c = context.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if ((c != null) && c.moveToFirst())
            {
                final String name = c.getString(0);
                if ((name != null) && (name.length() > 0))
                {
                    return name;
                }
            }
        }
        catch (Exception e)
        {
            // some apps do not allow the query. that is ok, use the path below.
        }
        finally
        {
            close_quietly(c);
        }

        try
        {
            return uri.getLastPathSegment();
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /** the size of all files together, or BYTES_UNKNOWN if one size is not known */
    private static long total_size(Context context, List<Uri> uris)
    {
        long total = 0;
        for (Uri uri : uris)
        {
            final long size = file_size(context, uri);
            if (size < 0)
            {
                return BYTES_UNKNOWN;
            }
            total = total + size;
        }
        return total;
    }

    private static long file_size(Context context, Uri uri)
    {
        Cursor c = null;
        try
        {
            c = context.getContentResolver().query(uri, new String[]{OpenableColumns.SIZE}, null, null, null);
            if ((c != null) && c.moveToFirst() && (!c.isNull(0)))
            {
                return c.getLong(0);
            }
        }
        catch (Exception e)
        {
            // some apps do not allow the query. then the size is just not shown.
        }
        finally
        {
            close_quietly(c);
        }
        return BYTES_UNKNOWN;
    }

    private static void close_quietly(Cursor c)
    {
        try
        {
            if (c != null)
            {
                c.close();
            }
        }
        catch (Exception ignored)
        {
        }
    }
}
