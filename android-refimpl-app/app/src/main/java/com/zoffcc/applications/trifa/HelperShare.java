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

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import java.io.File;

import androidx.core.content.FileProvider;

/**
 * Share files with other apps. This is the workflow the image gallery
 * uses: incoming files are shared through the encrypted VFS content
 * provider, outgoing files through their SAF URI or a FileProvider URI.
 */
public class HelperShare
{
    // A shareable content URI together with its MIME type.
    private static class ShareUriAndType
    {
        Uri uri = null;
        String mime_type = null;
    }

    /**
     * Share one file with another app via the system chooser.
     *
     * @param filename_fullpath full path (or content URI string) of the file
     * @param file_uri          SAF / content URI of the file, or null
     * @param direction         TRIFA_FT_DIRECTION value (incoming / outgoing)
     * @param fallback_mime     MIME type to use when none can be detected
     * @param chooser_title     title shown on the system chooser dialog
     */
    public static void share_file(Activity activity, String filename_fullpath, String file_uri,
                                  int direction, String fallback_mime, String chooser_title)
    {
        try
        {
            ShareUriAndType share = build_share_uri(activity, filename_fullpath, file_uri, direction,
                                                    fallback_mime);
            if (share.uri == null)
            {
                Toast.makeText(activity, "Cannot share: File not found or inaccessible",
                               Toast.LENGTH_SHORT).show();
                return;
            }

            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType(share.mime_type);
            shareIntent.putExtra(Intent.EXTRA_STREAM, share.uri);

            // Explicitly set ClipData so system UI can read the URI
            shareIntent.setClipData(ClipData.newRawUri("", share.uri));

            // Grant read permission to the receiving app
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            // Also grant permission to the chooser itself to ensure smooth handoff
            Intent chooser = Intent.createChooser(shareIntent, chooser_title);
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            activity.startActivity(chooser);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Toast.makeText(activity, "Error sharing file: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Turn one file into a shareable content URI, exactly like the gallery:
     * outgoing SAF URIs are used directly, outgoing local files go through
     * the FileProvider, incoming files through the VFS content provider.
     * The returned uri is null when the file does not exist or is unknown.
     */
    private static ShareUriAndType build_share_uri(Activity activity, String path, String file_uri,
                                                   int direction, String fallback_mime)
    {
        ShareUriAndType share = new ShareUriAndType();
        share.mime_type = fallback_mime;

        String uriStr = file_uri;
        if (uriStr == null || uriStr.isEmpty())
        {
            uriStr = path;
        }

        // Strictly check if the strings are actual URI schemes
        boolean is_uri = uriStr != null
                         && (uriStr.startsWith("content://") || uriStr.startsWith("file://"));
        boolean path_is_uri = path != null
                              && (path.startsWith("content://") || path.startsWith("file://"));

        if (direction == TRIFAGlobals.TRIFA_FT_DIRECTION.TRIFA_FT_DIRECTION_OUTGOING.value)
        {
            if (is_uri || path_is_uri)
            {
                // It's a SAF / content URI. Do NOT wrap in java.io.File!
                String actualUriStr = path;
                if (is_uri)
                {
                    actualUriStr = uriStr;
                }
                share.uri = Uri.parse(actualUriStr);

                // Try to get MIME type from ContentResolver
                try
                {
                    String type = activity.getContentResolver().getType(share.uri);
                    if (type != null)
                    {
                        share.mime_type = type;
                    }
                }
                catch (Exception ignored)
                {
                }
            }
            else if (path != null)
            {
                // It's a real local file path
                File file = new File(path);
                if (file.exists())
                {
                    share.uri = FileProvider.getUriForFile(activity, TRIFAGlobals.EXT2_PROVIDER_AUTHORITY,
                                                           file);
                    share.mime_type = mime_type_from_filename(file.getName(), fallback_mime);
                }
            }
        }
        else
        {
            // Incoming file (VFS)
            if (path != null && !path_is_uri)
            {
                share.uri = Uri.parse(IOCipherContentProvider.FILES_URI + path);
                share.mime_type = mime_type_from_filename(path, fallback_mime);
            }
            else if (path_is_uri)
            {
                // Rare case: incoming URI
                share.uri = Uri.parse(path);
                try
                {
                    String type = activity.getContentResolver().getType(share.uri);
                    if (type != null)
                    {
                        share.mime_type = type;
                    }
                }
                catch (Exception ignored)
                {
                }
            }
        }

        return share;
    }

    // Detect the MIME type from the file extension, with a fallback.
    private static String mime_type_from_filename(String fileName, String fallback_mime)
    {
        int lastDotIndex = fileName.lastIndexOf('.');
        if (lastDotIndex > 0)
        {
            String ext = fileName.substring(lastDotIndex + 1).toLowerCase();
            String detectedMimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (detectedMimeType != null)
            {
                return detectedMimeType;
            }
        }
        return fallback_mime;
    }
}
