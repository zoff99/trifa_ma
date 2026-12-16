/*
 * VFS browser (encrypted storage browser).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import java.util.ArrayDeque;

import info.guardianproject.iocipher.File;

/**
 * Walks through all folders below a start folder of the VFS, without
 * recursion, so very deep or very large storages do not overflow the stack.
 *
 * The VFS can hold many GB and thousands of files: always run walk() on a
 * background thread and call cancel() when the result is not needed
 * any more (the walk then stops at the next entry).
 */
final class VfsWalker
{
    /**
     * Called for every entry found. Runs on the thread that called walk().
     */
    interface Visitor
    {
        void on_file(File file, String parent_path);

        void on_dir(File dir, String parent_path);
    }

    private volatile boolean cancelled = false;

    void cancel()
    {
        cancelled = true;
    }

    boolean is_cancelled()
    {
        return cancelled;
    }

    void walk(String start_path, Visitor visitor)
    {
        final ArrayDeque<String> pending = new ArrayDeque<>();
        pending.push(start_path);

        while ((!pending.isEmpty()) && (!cancelled))
        {
            final String dir_path = pending.pop();
            try
            {
                final File[] children = new File(dir_path).listFiles();
                if (children == null)
                {
                    continue;
                }

                for (File child : children)
                {
                    if (cancelled)
                    {
                        break;
                    }
                    try
                    {
                        if (child.isDirectory())
                        {
                            visitor.on_dir(child, dir_path);
                            pending.push(child.getPath());
                        }
                        else
                        {
                            visitor.on_file(child, dir_path);
                        }
                    }
                    catch (Exception e)
                    {
                        // one broken entry must not stop the whole walk
                        e.printStackTrace();
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }
}
