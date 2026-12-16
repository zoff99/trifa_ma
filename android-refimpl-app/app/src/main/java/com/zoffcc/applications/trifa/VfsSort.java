/*
 * VFS browser (encrypted storage browser).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Sorting of the lists of the VFS browser.
 */
final class VfsSort
{
    static final int BY_NAME = 0;
    static final int BY_SIZE = 1;
    static final int BY_DATE = 2;

    private VfsSort()
    {
    }

    /**
     * Sort in place. With folders_first, folders stay on top and are
     * sorted by name (folders have no size).
     */
    static void sort(List<VfsEntry> list, final int by, final boolean ascending, final boolean folders_first)
    {
        Collections.sort(list, new Comparator<VfsEntry>()
        {
            @Override
            public int compare(VfsEntry a, VfsEntry b)
            {
                if (folders_first && (a.is_dir != b.is_dir))
                {
                    if (a.is_dir)
                    {
                        return -1;
                    }
                    return 1;
                }

                int result;
                if (by == BY_SIZE)
                {
                    result = Long.compare(a.size, b.size);
                }
                else if (by == BY_DATE)
                {
                    result = Long.compare(a.mtime, b.mtime);
                }
                else
                {
                    result = compare_names(a, b);
                }

                if (!ascending)
                {
                    result = -result;
                }
                if (result == 0)
                {
                    // same size or date: the name makes the order stable
                    result = compare_names(a, b);
                }
                return result;
            }
        });
    }

    private static int compare_names(VfsEntry a, VfsEntry b)
    {
        return a.display_name.toLowerCase(Locale.ROOT).compareTo(b.display_name.toLowerCase(Locale.ROOT));
    }
}
