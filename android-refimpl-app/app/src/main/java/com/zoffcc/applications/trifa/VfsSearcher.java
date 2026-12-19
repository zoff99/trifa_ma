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
import java.util.Locale;

import info.guardianproject.iocipher.File;

/**
 * Searches file names in all folders of the VFS, on a background thread.
 *
 * Looking at every file of a big storage takes a long time, so the
 * listener gets the results found so far about every PROGRESS_INTERVAL_MS
 * and the search can be cancelled. It stops by itself after MAX_RESULTS
 * files. The listener is always called on the main thread.
 */
final class VfsSearcher
{
    // the search stops after this many hits (a longer list is not useful)
    static final int MAX_RESULTS = 500;
    private static final long PROGRESS_INTERVAL_MS = 400L;
    private static final String START_PATH = "/";

    interface Listener
    {
        /**
         * @param results   all hits so far (a new list every time)
         * @param finished  true for the last call
         * @param truncated true if the search stopped at MAX_RESULTS
         */
        void on_results(List<VfsEntry> results, boolean finished, boolean truncated);
    }

    private final Listener listener;
    private final Handler main_handler = new Handler(Looper.getMainLooper());
    private final VfsWalker walker = new VfsWalker();

    VfsSearcher(Listener listener)
    {
        this.listener = listener;
    }

    void cancel()
    {
        walker.cancel();
    }

    void start(String query)
    {
        final String needle = query.toLowerCase(Locale.ROOT);
        final Thread thread = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    search(needle);
                }
                catch (Throwable t)
                {
                    // also errors like a missing native library: never crash the app
                    t.printStackTrace();
                }
            }
        });
        thread.setName("vfs-searcher");
        thread.start();
    }

    private void search(final String needle)
    {
        final List<VfsEntry> hits = new ArrayList<>();
        final long[] last_post = new long[1];
        last_post[0] = System.currentTimeMillis();
        final boolean[] truncated = new boolean[1];

        try
        {
            walker.walk(START_PATH, new VfsWalker.Visitor()
            {
                @Override
                public void on_dir(File dir, String parent_path)
                {
                }

                @Override
                public void on_file(File file, String parent_path)
                {
                    final String name = file.getName();
                    if (name.toLowerCase(Locale.ROOT).contains(needle))
                    {
                        final VfsEntry entry = new VfsEntry();
                        entry.path = file.getPath();
                        entry.name = name;
                        entry.display_name = name;
                        entry.size = file.length();
                        entry.mtime = file.lastModified();
                        entry.kind = VfsFormat.kind_for_name(name);
                        final int slash = parent_path.lastIndexOf('/');
                        entry.parent_label = VfsNames.display_name_for_dir(parent_path.substring(slash + 1));
                        hits.add(entry);

                        if (hits.size() >= MAX_RESULTS)
                        {
                            truncated[0] = true;
                            walker.cancel();
                            return;
                        }
                    }

                    final long now = System.currentTimeMillis();
                    if ((now - last_post[0]) >= PROGRESS_INTERVAL_MS)
                    {
                        last_post[0] = now;
                        post(new ArrayList<>(hits), false, false);
                    }
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        post(new ArrayList<>(hits), true, truncated[0]);
    }

    private void post(final List<VfsEntry> results, final boolean finished, final boolean truncated)
    {
        main_handler.post(new Runnable()
        {
            @Override
            public void run()
            {
                listener.on_results(results, finished, truncated);
            }
        });
    }
}
