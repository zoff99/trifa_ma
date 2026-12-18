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
import android.app.ProgressDialog;
import android.net.Uri;
import android.util.Log;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * Export selected chat files into a folder the user picks with the
 * Storage Access Framework (DocumentExporter). Received files are read
 * from the encrypted VFS, sent files from their SAF URI or local path.
 * The folder is remembered, so the picker only appears the first time.
 * Existing files are never overwritten: a colliding name gets a
 * date-time suffix, then hex counters until it is free.
 * Used by the save (diskette) action of the friend and group chat lists.
 */
public class HelperFileExport
{
    private static final String TAG = "trifa.HlpFileExport";

    // copy buffer size, same as the other export helpers
    private static final int BUFFER_SIZE = 8192;

    // One selected file to export. Exactly ONE of the three source
    // fields is set: vfs_path for a received file inside the encrypted
    // VFS, content_uri for a sent file picked via SAF, local_path for a
    // sent file that lives at a real path on disk. file_name is the name
    // the exported copy gets in the destination folder.
    public static class ExportFile
    {
        public String vfs_path = null;
        public String content_uri = null;
        public String local_path = null;
        public String file_name = null;
    }

    /**
     * Set the source of a sent (outgoing) file. filename_fullpath is
     * either a SAF / content URI string or a real local file path,
     * exactly like in HelperShare. When it is empty no source is set,
     * and the export skips the file later.
     */
    public static void set_outgoing_source(ExportFile file, String filename_fullpath)
    {
        try
        {
            if (filename_fullpath == null || filename_fullpath.isEmpty())
            {
                return;
            }

            if (filename_fullpath.startsWith("content://") || filename_fullpath.startsWith("file://"))
            {
                file.content_uri = filename_fullpath;
            }
            else
            {
                file.local_path = filename_fullpath;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Fallback export name: the last part of a path or URI string
     * (everything after the final '/'). Returns "exported_file" when
     * nothing usable is there, so the name is never empty.
     */
    public static String name_from_path(String path)
    {
        try
        {
            if (path != null && !path.isEmpty())
            {
                // lastIndexOf returns -1 when there is no '/', and
                // substring(0) then simply returns the whole string
                int last_slash = path.lastIndexOf('/');
                String name = path.substring(last_slash + 1);
                if (!name.isEmpty())
                {
                    return name;
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return "exported_file";
    }

    /**
     * Export the given files. If no destination folder is saved yet, the
     * SAF folder picker opens first and the export runs after the user
     * has picked a folder. When the export finishes (or the picker is
     * cancelled) the message selection is cleared and the rows redraw.
     */
    public static void export_files(final Activity activity, final DocumentExporter exporter,
                                    final List<ExportFile> files)
    {
        try
        {
            if (activity == null || exporter == null)
            {
                return;
            }

            if (files == null || files.isEmpty())
            {
                ToolbarActionMode.clear_all_message_selections();
                return;
            }

            Runnable onSuccess = new Runnable()
            {
                @Override
                public void run()
                {
                    // runs on the UI thread: show progress, then copy on a worker thread
                    ProgressDialog progress = null;
                    try
                    {
                        progress = ProgressDialog.show(activity, "", activity.getString(R.string.export_files_running));
                        progress.setCanceledOnTouchOutside(false);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }

                    final ProgressDialog progress_final = progress;
                    new Thread(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            final int exported = copy_files(activity, exporter, files);
                            activity.runOnUiThread(new Runnable()
                            {
                                @Override
                                public void run()
                                {
                                    finish_export(activity, progress_final, exported, files.size());
                                }
                            });
                        }
                    }).start();
                }
            };

            DocumentExporter.ErrorCallback onError = new DocumentExporter.ErrorCallback()
            {
                @Override
                public void onError(String message)
                {
                    // picker cancelled or failed: drop the selection so no rows stay highlighted
                    Toast.makeText(activity, activity.getString(R.string.export_cancelled_or_failed) + " " + message, Toast.LENGTH_SHORT).show();
                    ToolbarActionMode.clear_all_message_selections();
                }
            };

            exporter.ensureDirectory(onSuccess, onError);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            ToolbarActionMode.clear_all_message_selections();
        }
    }

    // background thread: copy every file from its source (VFS, SAF URI
    // or local path) into the selected folder.
    // returns how many files were exported successfully.
    private static int copy_files(Activity activity, DocumentExporter exporter, List<ExportFile> files)
    {
        int exported = 0;
        for (ExportFile file : files)
        {
            InputStream in = null;
            OutputStream out = null;
            try
            {
                in = open_input_stream(activity, file);
                if (in == null)
                {
                    // source missing or file does not exist: skip it
                    continue;
                }

                // never overwrite: a taken name gets a date-time suffix,
                // then hex counters until it is free (createFileUriUnique)
                Uri dest = exporter.createFileUriUnique(file.file_name, guess_mime_type(file.file_name));
                if (dest == null)
                {
                    continue;
                }

                out = activity.getContentResolver().openOutputStream(dest);
                if (out == null)
                {
                    continue;
                }

                byte[] buffer = new byte[BUFFER_SIZE];
                int length;
                while ((length = in.read(buffer)) > 0)
                {
                    out.write(buffer, 0, length);
                }
                out.flush();
                exported++;
            }
            catch (Exception e)
            {
                e.printStackTrace();
                Log.i(TAG, "copy_files:" + e.getMessage());
            }
            finally
            {
                // Ensure streams are closed even if an exception occurs
                if (in != null)
                {
                    try
                    {
                        in.close();
                    }
                    catch (Exception ignored)
                    {
                    }
                }
                if (out != null)
                {
                    try
                    {
                        out.close();
                    }
                    catch (Exception ignored)
                    {
                    }
                }
            }
        }
        return exported;
    }

    // Open the source of one export file for reading. Returns null when
    // the file does not exist or no source is set, so the caller simply
    // skips it. Errors are thrown to the caller, which catches them per
    // file, so one bad file cannot stop the whole export.
    private static InputStream open_input_stream(Activity activity, ExportFile file) throws Exception
    {
        if (file.vfs_path != null)
        {
            // received file: read from the encrypted VFS
            info.guardianproject.iocipher.File vfs_file = new info.guardianproject.iocipher.File(file.vfs_path);
            if (!vfs_file.exists())
            {
                return null;
            }
            return new info.guardianproject.iocipher.FileInputStream(vfs_file);
        }

        if (file.content_uri != null)
        {
            // sent file: read through the Storage Access Framework
            return activity.getContentResolver().openInputStream(Uri.parse(file.content_uri));
        }

        if (file.local_path != null)
        {
            // sent file: read from a real path on disk
            java.io.File local_file = new java.io.File(file.local_path);
            if (!local_file.exists())
            {
                return null;
            }
            return new java.io.FileInputStream(local_file);
        }

        // no source set: nothing to read
        return null;
    }

    // UI thread: dismiss the progress dialog, tell the user the result and
    // clear the message selection so no rows stay highlighted.
    private static void finish_export(Activity activity, ProgressDialog progress, int exported, int total)
    {
        try
        {
            if (progress != null)
            {
                progress.dismiss();
            }
        }
        catch (Exception ignored)
        {
        }

        String message;
        if (exported == total)
        {
            message = activity.getString(R.string.export_files_done);
        }
        else
        {
            message = activity.getString(R.string.export_files_count) + " " + exported + " / " + total;
        }
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
        ToolbarActionMode.clear_all_message_selections();
    }

    // Detect the MIME type from the file extension, with a fallback.
    private static String guess_mime_type(String file_name)
    {
        try
        {
            int lastDotIndex = file_name.lastIndexOf('.');
            if (lastDotIndex > 0)
            {
                String ext = file_name.substring(lastDotIndex + 1).toLowerCase();
                String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                if (mime != null)
                {
                    return mime;
                }
            }
        }
        catch (Exception ignored)
        {
        }
        return "application/octet-stream";
    }
}
