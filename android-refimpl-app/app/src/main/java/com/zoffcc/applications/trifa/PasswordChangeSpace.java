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

import android.os.StatFs;

import java.io.File;

/**
 * Free storage space for a change of the password protection.
 * <p>
 * The databases are changed one after the other. Each change writes a
 * journal that can become as big as the database. So the change needs as
 * much free space as the BIGGER database, plus a safety margin.
 */
final class PasswordChangeSpace
{
    /** 10% more than the biggest database ... */
    private static final long MARGIN_PERCENT = 10;
    /** ... plus this much, for small databases and anything else that writes meanwhile. */
    private static final long MARGIN_BYTES = 50L * 1024L * 1024L;
    private static final long PERCENT_100 = 100;

    /** Side files that SQLite writes next to a database. */
    private static final String[] SIDE_FILE_ENDINGS = {"-wal", "-shm", "-journal"};

    private PasswordChangeSpace()
    {
    }

    /** Free space needed to change databases of these sizes. */
    static long needed_bytes(long db_bytes, long vfs_bytes)
    {
        final long biggest = Math.max(db_bytes, vfs_bytes);
        return biggest + ((biggest * MARGIN_PERCENT) / PERCENT_100) + MARGIN_BYTES;
    }

    /** Free space on the storage of this folder, in bytes. 0 if it can not be found out. */
    static long free_bytes(File folder)
    {
        try
        {
            final StatFs stat = new StatFs(folder.getAbsolutePath());
            return stat.getAvailableBytes();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return 0;
    }

    /** Size of a database file plus its SQLite side files, in bytes. Missing files count 0. */
    static long size_with_side_files(String path)
    {
        long total = file_size(new File(path));
        for (String ending : SIDE_FILE_ENDINGS)
        {
            total = total + file_size(new File(path + ending));
        }
        return total;
    }

    private static long file_size(File f)
    {
        try
        {
            if (f.exists())
            {
                return f.length();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return 0;
    }
}
