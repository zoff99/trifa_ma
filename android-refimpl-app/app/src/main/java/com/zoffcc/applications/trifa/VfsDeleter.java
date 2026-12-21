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
 * Deletes files of the VFS on a background thread.
 *
 * Deleting many files (or very large ones) can take a long time, so the
 * listener gets the progress and the user can cancel: the files deleted
 * until then stay deleted. The listener is always called on the main thread.
 * Only files are deleted, never folders.
 */
final class VfsDeleter
{
    interface Listener
    {
        void on_progress(int done, int total);

        /**
         * @param deleted_paths paths that were really deleted
         * @param failed        number of files that could not be deleted
         * @param cancelled     true if the user cancelled before the end
         */
        void on_finished(List<String> deleted_paths, int failed, boolean cancelled);
    }

    private final Listener listener;
    private final Handler main_handler = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled = false;

    VfsDeleter(Listener listener)
    {
        this.listener = listener;
    }

    void cancel()
    {
        cancelled = true;
    }

    void start(final List<String> paths)
    {
        // own copy: the caller may change its list while we are running
        final List<String> paths_copy = new ArrayList<>(paths);
        final Thread thread = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    delete_all(paths_copy);
                }
                catch (Throwable t)
                {
                    // also errors like a missing native library: never crash the app
                    t.printStackTrace();
                }
            }
        });
        thread.setName("vfs-deleter");
        thread.start();
    }

    private void delete_all(List<String> paths)
    {
        final List<String> deleted = new ArrayList<>();
        int failed = 0;
        final int total = paths.size();

        for (int i = 0; i < total; i++)
        {
            if (cancelled)
            {
                break;
            }

            final String path = paths.get(i);
            try
            {
                final File file = new File(path);
                if (file.isFile() && file.delete())
                {
                    deleted.add(path);
                    // an uri given out for this file must not work any more
                    IOCipherContentProvider.forget_vfs_path(path);
                }
                else
                {
                    failed++;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
                failed++;
            }

            post_progress(i + 1, total);
        }

        post_finished(deleted, failed, cancelled);
    }

    private void post_progress(final int done, final int total)
    {
        main_handler.post(new Runnable()
        {
            @Override
            public void run()
            {
                listener.on_progress(done, total);
            }
        });
    }

    private void post_finished(final List<String> deleted, final int failed, final boolean was_cancelled)
    {
        main_handler.post(new Runnable()
        {
            @Override
            public void run()
            {
                listener.on_finished(deleted, failed, was_cancelled);
            }
        });
    }
}
