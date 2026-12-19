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

import android.content.Context;
import android.util.Log;

import java.io.File;

import info.guardianproject.iocipher.VirtualFileSystem;

import static android.content.Context.MODE_PRIVATE;

/**
 * The key of the encrypted files (files.db, IOCipher / libsqlfs, SQLCipher).
 * <p>
 * IMPORTANT, for safety:
 * <ul>
 * <li>Only while nothing else has mounted the files (the change screen runs
 * before MainActivity, in a fresh process). Every thread that touches
 * the files gets its own database connection. A second connection that
 * still has the old key could write pages with the old key into a file
 * that has the new key, and break it.</li>
 * <li>All calls from ONE thread: execSQL() runs on the connection of the
 * thread that mounted.</li>
 * </ul>
 * mount() checks the key itself: with a wrong key it throws. It never
 * creates a missing container. The change uses SQLCipher's PRAGMA rekey on
 * the single connection, in one transaction with a rollback journal: after
 * a crash the file has the old or the new key, never a mix.
 */
final class PasswordChangeVfs
{
    private static final String TAG = "trifa.PwChangeVfs";

    /** A rollback journal for the rekey. The next normal mount switches back to WAL. */
    private static final String SQL_JOURNAL_DELETE = "PRAGMA journal_mode = DELETE;";
    /** For the progress bar: the number of pages, and the size of one page. */
    private static final String SQL_PAGE_COUNT = "PRAGMA page_count;";
    private static final String SQL_PAGE_SIZE = "PRAGMA page_size;";
    /** SQLCipher checks the HMAC of every page. */
    private static final String SQL_CIPHER_INTEGRITY_CHECK = "PRAGMA cipher_integrity_check;";
    /** rawQuery() answers rows as a JSON array: no rows means every page is fine. */
    private static final String JSON_NO_ROWS = "[]";

    private PasswordChangeVfs()
    {
    }

    /** The container file, the same path that MainActivity uses. */
    static File vfs_file(Context c)
    {
        return new File(c.getDir("vfs", MODE_PRIVATE).getAbsolutePath() + "/" + MainActivity.MAIN_VFS_NAME);
    }

    /** True if the container file exists. */
    static boolean exists(Context c)
    {
        return vfs_file(c).exists();
    }

    /** True if somebody has mounted the files: then nothing here may run. */
    static boolean is_mounted()
    {
        try
        {
            return VirtualFileSystem.get().isMounted();
        }
        catch (Throwable t)
        {
            t.printStackTrace();
        }
        // when in doubt: treat it as mounted, so no change starts
        return true;
    }

    /** True if the container opens with this key. Call only from the worker thread. */
    static boolean opens_with(Context c, String key)
    {
        if ((!exists(c)) || (key == null) || (key.length() == 0))
        {
            return false;
        }
        final VirtualFileSystem vfs = VirtualFileSystem.get();
        try
        {
            vfs.mount(vfs_file(c).getAbsolutePath(), key);
            return true;
        }
        catch (Exception e)
        {
            Log.i(TAG, "opens_with:no");
        }
        finally
        {
            unmount_quietly(vfs);
        }
        return false;
    }

    /**
     * For the progress bar: tells the worker how big the journal of the rekey
     * gets. Only reads two numbers. Never throws: the rekey runs anyway.
     */
    private static void report_expected_journal_size(Context c, VirtualFileSystem vfs)
    {
        try
        {
            final long page_count = JournalSize.number_of_json_answer(vfs.rawQuery(SQL_PAGE_COUNT));
            final long page_size = JournalSize.number_of_json_answer(vfs.rawQuery(SQL_PAGE_SIZE));
            PasswordChangeWorker.set_journal_expected_bytes(PasswordChangeWorker.STEP_FILES,
                                                            JournalSize.expected_bytes_for_file(vfs_file(c), page_count,
                                                                                                page_size));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Changes the key of the container from old to new, then mounts it
     * again with the new key and checks every page. Throws if anything is
     * wrong. Call only from the worker thread, and only if is_mounted() is false.
     */
    static void rekey(Context c, String old_key, String new_key) throws Exception
    {
        if (!exists(c))
        {
            throw new Exception("rekey: no container file");
        }
        if (is_mounted())
        {
            throw new Exception("rekey: the files are mounted by somebody else");
        }
        final VirtualFileSystem vfs = VirtualFileSystem.get();
        try
        {
            vfs.mount(vfs_file(c).getAbsolutePath(), old_key);
            // this thread now holds the only connection: leave WAL mode, then rekey on it
            vfs.execSQL(SQL_JOURNAL_DELETE);
            // after leaving WAL mode: the WAL is written into the file now, so its size is final
            report_expected_journal_size(c, vfs);
            vfs.execSQL("PRAGMA rekey = '" + quote(new_key) + "';");
        }
        catch (Exception e)
        {
            // never pass on the message: it can contain the SQL text with the key
            throw new Exception("rekey: failed (" + e.getClass().getSimpleName() + ")");
        }
        finally
        {
            unmount_quietly(vfs);
        }
        verify(c, new_key);
        Log.i(TAG, "rekey:done");
    }

    /** Mounts with the key and lets SQLCipher check every page. Throws if not fine. */
    static void verify(Context c, String key) throws Exception
    {
        final VirtualFileSystem vfs = VirtualFileSystem.get();
        try
        {
            vfs.mount(vfs_file(c).getAbsolutePath(), key);
            final String rows = vfs.rawQuery(SQL_CIPHER_INTEGRITY_CHECK);
            if ((rows == null) || (!rows.trim().equals(JSON_NO_ROWS)))
            {
                throw new Exception("verify: cipher_integrity_check found errors");
            }
        }
        finally
        {
            unmount_quietly(vfs);
        }
    }

    /** Size of the container and its side files, in bytes. */
    static long size_bytes(Context c)
    {
        return PasswordChangeSpace.size_with_side_files(vfs_file(c).getAbsolutePath());
    }

    /** Doubles every ' (SQL text quoting). The keys of the app never contain one. */
    private static String quote(String key)
    {
        return key.replace("'", "''");
    }

    private static void unmount_quietly(VirtualFileSystem vfs)
    {
        try
        {
            if (vfs.isMounted())
            {
                vfs.unmount();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
