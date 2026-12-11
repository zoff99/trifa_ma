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
 * Export selected chat files from the encrypted VFS into a folder the
 * user picks with the Storage Access Framework (DocumentExporter).
 * The folder is remembered, so the picker only appears the first time.
 * Used by the save (diskette) action of the friend and group chat lists.
 */
public class HelperFileExport
{
    private static final String TAG = "trifa.HlpFileExport";

    // copy buffer size, same as the other export helpers
    private static final int BUFFER_SIZE = 8192;

    // One selected file to export: where it lives inside the encrypted
    // VFS and which name it should get in the destination folder.
    public static class ExportFile
    {
        public String vfs_path = null;
        public String file_name = null;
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
                        progress = ProgressDialog.show(activity, "", "exporting files ...");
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
                    Toast.makeText(activity, "Export cancelled or failed: " + message, Toast.LENGTH_SHORT).show();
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

    // background thread: copy every file from the VFS into the selected folder.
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
                info.guardianproject.iocipher.File vfs_file = new info.guardianproject.iocipher.File(file.vfs_path);
                if (!vfs_file.exists())
                {
                    continue;
                }

                Uri dest = exporter.createFileUri(file.file_name, guess_mime_type(file.file_name));
                if (dest == null)
                {
                    continue;
                }

                in = new info.guardianproject.iocipher.FileInputStream(vfs_file);
                out = activity.getContentResolver().openOutputStream(dest);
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
            message = "Files exported to the selected folder";
        }
        else
        {
            message = "Exported " + exported + " of " + total + " files";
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
