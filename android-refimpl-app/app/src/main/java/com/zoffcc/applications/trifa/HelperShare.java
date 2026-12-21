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

import com.zoffcc.applications.sorm.GroupMessage;
import com.zoffcc.applications.sorm.Message;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import androidx.core.content.FileProvider;

/**
 * Share files with other apps. This is the workflow the image viewer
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
                Toast.makeText(activity, R.string.share_file_not_found,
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
            Toast.makeText(activity, activity.getString(R.string.share_error_file) + " " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Turn one file into a shareable content URI, exactly like the image viewer:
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

        parse_share_uri(activity, path, direction, fallback_mime, share, uriStr);

        return share;
    }

    /** Part of build_share_uri(): turns the path into a content uri and finds its type. */
    private static void parse_share_uri(final Activity activity, final String path, final int direction, final String fallback_mime, final ShareUriAndType share, final String uriStr)
    {
        try
        {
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
                    // random token uri, the other app does not see the real path
                    share.uri = IOCipherContentProvider.uri_for_vfs_path(path);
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
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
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

    // One selected chat file to share. direction is the TRIFA_FT_DIRECTION
    // value, so incoming and outgoing files are handled like in the image viewer.
    public static class FileToShare
    {
        public String filename_fullpath = null;
        public int direction = 0;
    }

    /**
     * Share one or more files via the system chooser. A single file uses
     * the same ACTION_SEND intent as the image viewer; several files use one
     * ACTION_SEND_MULTIPLE intent that carries all URIs.
     */
    public static void share_files(Activity activity, List<FileToShare> files, String chooser_title)
    {
        try
        {
            if (files == null || files.isEmpty())
            {
                return;
            }

            if (files.size() == 1)
            {
                FileToShare f = files.get(0);
                share_file(activity, f.filename_fullpath, null, f.direction,
                           "application/octet-stream", chooser_title);
                return;
            }

            // Several files: collect all shareable URIs first.
            ArrayList<Uri> uris = new ArrayList<>();
            for (FileToShare f : files)
            {
                ShareUriAndType share = build_share_uri(activity, f.filename_fullpath, null, f.direction,
                                                        "application/octet-stream");
                if (share.uri != null)
                {
                    uris.add(share.uri);
                }
            }

            if (uris.isEmpty())
            {
                Toast.makeText(activity, R.string.share_file_not_found,
                               Toast.LENGTH_SHORT).show();
                return;
            }

            Intent shareIntent = new Intent(Intent.ACTION_SEND_MULTIPLE);
            // Mixed file types: let the receiving app decide per file.
            shareIntent.setType("*/*");
            shareIntent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);

            // ClipData must list every URI so the system can grant access to all of them
            ClipData clip = ClipData.newRawUri("", uris.get(0));
            for (int i = 1; i < uris.size(); i++)
            {
                clip.addItem(new ClipData.Item(uris.get(i)));
            }
            shareIntent.setClipData(clip);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            Intent chooser = Intent.createChooser(shareIntent, chooser_title);
            chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(chooser);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Toast.makeText(activity, activity.getString(R.string.share_error_files) + " " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Share the files currently selected in the friend chat message list.
     * Only file messages are shared; other selected rows are ignored.
     */
    public static void share_selected_messages(Activity activity)
    {
        try
        {
            List<FileToShare> files = new ArrayList<>();
            for (Long message_id : MainActivity.selected_messages)
            {
                try
                {
                    Message m = DBHelperMessage.__db__get_message_by_id_row(message_id);
                    if (m.TRIFA_MESSAGE_TYPE == TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE.value)
                    {
                        FileToShare f = new FileToShare();
                        f.filename_fullpath = m.filename_fullpath;
                        f.direction = m.direction;
                        files.add(f);
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }

            String title = activity.getString(R.string.share_files_title);
            if (files.size() == 1)
            {
                title = activity.getString(R.string.share_file_title);
            }
            share_files(activity, files, title);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Share the files currently selected in the group chat message list.
     * Only file messages are shared; other selected rows are ignored.
     */
    public static void share_selected_group_messages(Activity activity)
    {
        try
        {
            List<FileToShare> files = new ArrayList<>();
            for (Long message_id : MainActivity.selected_group_messages)
            {
                try
                {
                    GroupMessage m = DBHelperGroupMessage.__db__get_group_message_by_id_row(message_id);
                    if (m.TRIFA_MESSAGE_TYPE == TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE.value)
                    {
                        FileToShare f = new FileToShare();
                        f.filename_fullpath = m.filename_fullpath;
                        f.direction = m.direction;
                        files.add(f);
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }

            String title = activity.getString(R.string.share_files_title);
            if (files.size() == 1)
            {
                title = activity.getString(R.string.share_file_title);
            }
            share_files(activity, files, title);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
