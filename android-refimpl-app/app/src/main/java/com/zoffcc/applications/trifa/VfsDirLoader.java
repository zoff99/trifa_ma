/*
 * VFS browser (encrypted storage browser).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

import info.guardianproject.iocipher.File;

/**
 * Reads one folder of the VFS on a background thread.
 *
 * A folder can hold thousands of files and every size and date needs
 * a call into the encrypted storage, so this is slow. The listener gets
 * the progress (files read so far) and later the finished list.
 * The listener is always called on the main thread. Call cancel() when the
 * user leaves the folder before it is loaded, the result is then dropped.
 */
final class VfsDirLoader
{
    // how often the progress is sent to the screen
    private static final long PROGRESS_INTERVAL_MS = 300L;

    interface Listener
    {
        void on_progress(int done, int total);

        void on_loaded(String dir_path, List<VfsEntry> entries);

        void on_error(String dir_path);
    }

    private final Listener listener;
    private final Handler main_handler = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled = false;

    VfsDirLoader(Listener listener)
    {
        this.listener = listener;
    }

    void cancel()
    {
        cancelled = true;
    }

    void start(final String dir_path)
    {
        final Thread thread = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    load(dir_path);
                }
                catch (Throwable t)
                {
                    // also errors like a missing native library: never crash the app
                    t.printStackTrace();
                }
            }
        });
        thread.setName("vfs-dir-loader");
        thread.start();
    }

    private void load(final String dir_path)
    {
        try
        {
            final File[] children = new File(dir_path).listFiles();
            if (children == null)
            {
                post_error(dir_path);
                return;
            }

            final int total = children.length;
            final List<VfsEntry> entries = new ArrayList<>(total);
            long last_post = System.currentTimeMillis();

            for (int i = 0; i < total; i++)
            {
                if (cancelled)
                {
                    return;
                }

                try
                {
                    entries.add(read_entry(children[i]));
                }
                catch (Exception e)
                {
                    // skip entries that can not be read
                    e.printStackTrace();
                }

                final long now = System.currentTimeMillis();
                if ((now - last_post) >= PROGRESS_INTERVAL_MS)
                {
                    last_post = now;
                    post_progress(i + 1, total);
                }
            }

            post_loaded(dir_path, entries);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            post_error(dir_path);
        }
    }

    private static VfsEntry read_entry(File file)
    {
        final VfsEntry entry = new VfsEntry();
        entry.path = file.getPath();
        entry.name = file.getName();
        entry.is_dir = file.isDirectory();
        entry.mtime = file.lastModified();

        if (entry.is_dir)
        {
            entry.kind = VfsEntry.KIND_FOLDER;
            entry.size = 0L;
            entry.display_name = VfsNames.display_name_for_dir(entry.name);
        }
        else
        {
            entry.kind = VfsFormat.kind_for_name(entry.name);
            entry.size = file.length();
            entry.display_name = entry.name;
        }
        return entry;
    }

    private void post_progress(final int done, final int total)
    {
        main_handler.post(new Runnable()
        {
            @Override
            public void run()
            {
                if (!cancelled)
                {
                    listener.on_progress(done, total);
                }
            }
        });
    }

    private void post_loaded(final String dir_path, final List<VfsEntry> entries)
    {
        main_handler.post(new Runnable()
        {
            @Override
            public void run()
            {
                if (!cancelled)
                {
                    listener.on_loaded(dir_path, entries);
                }
            }
        });
    }

    private void post_error(final String dir_path)
    {
        main_handler.post(new Runnable()
        {
            @Override
            public void run()
            {
                if (!cancelled)
                {
                    listener.on_error(dir_path);
                }
            }
        });
    }
}
