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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

import info.guardianproject.iocipher.File;

/**
 * Reads the whole VFS once, in the background, and collects
 *  - the total size and the number of files
 *  - the size of each file kind (video, images, audio, ...)
 *  - the largest files
 *
 * This can take a very long time (many GB, thousands of files), so the
 * result is reported step by step: the listener gets a partial Snapshot
 * about every PROGRESS_INTERVAL_MS and a last one with finished = true.
 * The listener is always called on the main thread.
 * The last finished result is kept in memory, so opening the browser
 * again does not have to scan everything again.
 */
final class VfsScanner
{
    // how many of the largest files are kept
    static final int LARGEST_COUNT = 200;
    // how often partial results are sent to the screen
    private static final long PROGRESS_INTERVAL_MS = 400L;
    // the scan starts at the root of the VFS
    private static final String START_PATH = "/";

    /**
     * Result of a scan, complete or partial. Not changed after creation.
     */
    static final class Snapshot
    {
        long total_bytes = 0L;
        long file_count = 0L;
        // bytes per VfsEntry.KIND_*
        final long[] bytes_per_kind = new long[VfsEntry.KIND_COUNT];
        // biggest file first
        List<VfsEntry> largest = new ArrayList<>();
        boolean finished = false;
        boolean cancelled = false;

        /**
         * A file was deleted: take it out of the numbers and the list
         * without scanning everything again. The list of the largest
         * files then has less than LARGEST_COUNT entries until the next scan.
         */
        void remove_file(String path, long size, int kind)
        {
            total_bytes -= size;
            file_count -= 1L;
            bytes_per_kind[kind] -= size;
            for (int i = 0; i < largest.size(); i++)
            {
                if (largest.get(i).path.equals(path))
                {
                    largest.remove(i);
                    break;
                }
            }
        }
    }

    interface Listener
    {
        void on_snapshot(Snapshot snapshot);
    }

    // last complete result (null if there is none yet)
    private static volatile Snapshot last_result = null;

    private final Listener listener;
    private final Handler main_handler = new Handler(Looper.getMainLooper());
    private final VfsWalker walker = new VfsWalker();

    VfsScanner(Listener listener)
    {
        this.listener = listener;
    }

    static Snapshot get_last_result()
    {
        return last_result;
    }

    /**
     * Call after files were deleted: the old numbers are not correct any more.
     */
    static void invalidate_last_result()
    {
        last_result = null;
    }

    void start()
    {
        final Thread thread = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    scan();
                }
                catch (Throwable t)
                {
                    // also errors like a missing native library: never crash the app
                    t.printStackTrace();
                }
            }
        });
        thread.setName("vfs-scanner");
        thread.start();
    }

    void cancel()
    {
        walker.cancel();
    }

    private void scan()
    {
        // the smallest of the kept files is on top, so it can be replaced quickly
        final PriorityQueue<VfsEntry> largest_heap = new PriorityQueue<>(LARGEST_COUNT + 1, new Comparator<VfsEntry>()
        {
            @Override
            public int compare(VfsEntry a, VfsEntry b)
            {
                return Long.compare(a.size, b.size);
            }
        });
        final long[] bytes_per_kind = new long[VfsEntry.KIND_COUNT];
        final long[] totals = new long[2]; // 0 = total bytes, 1 = file count
        final long[] last_post = new long[1];
        last_post[0] = System.currentTimeMillis();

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
                    final long size = file.length();
                    final String name = file.getName();
                    final int kind = VfsFormat.kind_for_name(name);

                    totals[0] += size;
                    totals[1] += 1L;
                    bytes_per_kind[kind] += size;

                    if ((largest_heap.size() < LARGEST_COUNT) || (size > largest_heap.peek().size))
                    {
                        final VfsEntry entry = new VfsEntry();
                        entry.path = file.getPath();
                        entry.name = name;
                        entry.display_name = name;
                        entry.size = size;
                        entry.mtime = file.lastModified();
                        entry.kind = kind;
                        entry.parent_label = VfsNames.display_name_for_dir(last_segment(parent_path));
                        largest_heap.add(entry);
                        if (largest_heap.size() > LARGEST_COUNT)
                        {
                            largest_heap.poll();
                        }
                    }

                    final long now = System.currentTimeMillis();
                    if ((now - last_post[0]) >= PROGRESS_INTERVAL_MS)
                    {
                        last_post[0] = now;
                        post(build_snapshot(totals, bytes_per_kind, largest_heap, false));
                    }
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        final boolean was_cancelled = walker.is_cancelled();
        final Snapshot done = build_snapshot(totals, bytes_per_kind, largest_heap, true);
        done.cancelled = was_cancelled;
        if (!was_cancelled)
        {
            last_result = done;
        }
        post(done);
    }

    private static Snapshot build_snapshot(long[] totals, long[] bytes_per_kind, PriorityQueue<VfsEntry> heap, boolean finished)
    {
        final Snapshot s = new Snapshot();
        s.total_bytes = totals[0];
        s.file_count = totals[1];
        System.arraycopy(bytes_per_kind, 0, s.bytes_per_kind, 0, VfsEntry.KIND_COUNT);
        s.largest = new ArrayList<>(heap);
        Collections.sort(s.largest, new Comparator<VfsEntry>()
        {
            @Override
            public int compare(VfsEntry a, VfsEntry b)
            {
                return Long.compare(b.size, a.size);
            }
        });
        s.finished = finished;
        return s;
    }

    private void post(final Snapshot snapshot)
    {
        main_handler.post(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    listener.on_snapshot(snapshot);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private static String last_segment(String path)
    {
        if (path == null)
        {
            return "";
        }
        final int slash = path.lastIndexOf('/');
        return path.substring(slash + 1);
    }
}
