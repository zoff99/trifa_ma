/*
 * VFS browser (encrypted storage browser).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.zoffcc.applications.trifa.HelperGeneric.trigger_proper_wakeup_outside_tox_service_thread;
import static com.zoffcc.applications.trifa.MainActivity.HALT_TOX_THREAD;
import static com.zoffcc.applications.trifa.MainActivity.MAIN_VFS_NAME;
import static com.zoffcc.applications.trifa.TRIFAGlobals.HALT_TOX_THREAD_SLEEP_MS;
import static com.zoffcc.applications.trifa.TrifaToxService.vfs;

/**
 * "Compact" of the encrypted storage: frees the space of deleted files
 * (SQLite VACUUM, done by VirtualFileSystem.compact() of IOCipher).
 *
 * This can take several minutes for a big storage, so it runs on a
 * background thread. While it runs, the tox thread is halted with
 * HALT_TOX_THREAD (the same flag the full export uses), and the flag is
 * ALWAYS released at the end, also if the compact failed.
 * The result is reported on the main thread.
 */
final class VfsCompactor
{
    private static final String TAG = "trifa.VfsCompactor";

    // compact may fail with a "busy" error while other threads write, so try again
    private static final int MAX_TRIES = 3;
    private static final long RETRY_WAIT_MS = 1500L;
    // the storage file may have a write ahead log file next to it
    private static final String WAL_FILE_EXTENSION = "-wal";

    // VACUUM builds a full copy of the storage. SQLCipher is built with
    // SQLITE_TEMP_STORE=2, so by default this copy is kept in RAM: a storage
    // of many GB then kills the app. With "temp_store = FILE" the copy goes
    // into an encrypted temp file in this folder (inside the app cache).
    private static final String TEMP_DIR_NAME = "vfs_compact_tmp";
    // must be the same as "PRAGMA cipher_page_size = 8192" in sqlfs.c.
    // with another value the temp copy can not be read (SQLite error 11).
    private static final long CIPHER_PAGE_SIZE_BYTES = 8192L;
    // NOT the page size of the storage (that is 8192, see above). This is
    // the built-in SQLCipher default for NEW databases, like the temp copy
    // ("PRAGMA cipher_default_page_size" gives 4096). It is put back after
    // the compact, and this value is used if the old one can not be read.
    private static final long DEFAULT_CIPHER_PAGE_SIZE_BYTES = 4096L;

    interface Listener
    {
        /**
         * @param success      true if compact worked
         * @param bytes_before size of the storage file(s) before
         * @param bytes_after  size of the storage file(s) after
         * @param error_text   the error if it failed, else null
         */
        void on_finished(boolean success, long bytes_before, long bytes_after, String error_text);
    }

    // only one compact at a time
    private static final AtomicBoolean running = new AtomicBoolean(false);

    private VfsCompactor()
    {
    }

    static boolean is_running()
    {
        return running.get();
    }

    /**
     * True if something else has halted the tox thread (e.g. a full
     * export). Compact must not start then: it would release the flag
     * of the other job when it finishes.
     */
    static boolean is_tox_thread_halted_by_someone_else()
    {
        return HALT_TOX_THREAD;
    }

    /**
     * Size of the storage file on the disk, including the write ahead log.
     */
    static long container_size_bytes(Context context)
    {
        try
        {
            final String path = context.getDir("vfs", Context.MODE_PRIVATE).getAbsolutePath() + "/" + MAIN_VFS_NAME;
            long size = new File(path).length();
            size += new File(path + WAL_FILE_EXTENSION).length();
            return size;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return 0L;
    }

    /**
     * Rough guess how much a compact can free: the storage file minus
     * the bytes of all the files (from the storage scan). The real value
     * differs a bit, because the database needs some space for itself.
     * Never below 0.
     */
    static long estimate_reclaimable_bytes(long container_bytes, long files_total_bytes)
    {
        final long estimate = container_bytes - files_total_bytes;
        if (estimate < 0L)
        {
            return 0L;
        }
        return estimate;
    }

    static void start(final Context context, final Listener listener)
    {
        if (!running.compareAndSet(false, true))
        {
            return;
        }

        final Handler main_handler = new Handler(Looper.getMainLooper());
        final Context app_context = context.getApplicationContext();

        final Thread thread = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                boolean success = false;
                String error_text = null;
                final long bytes_before = container_size_bytes(app_context);

                try
                {
                    // wake the tox thread up, then stop it. while the flag is
                    // set it can not go back to battery saving sleep.
                    trigger_proper_wakeup_outside_tox_service_thread("VFS_COMPACT");
                    HALT_TOX_THREAD = true;
                    // let the running tox iteration finish
                    Thread.sleep(HALT_TOX_THREAD_SLEEP_MS);

                    compact_with_temp_file(app_context);
                    success = true;
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    Log.i(TAG, "compact:EE:" + e.getMessage());
                    error_text = e.getMessage();
                }
                finally
                {
                    // ALWAYS let the tox thread run again, also after an error
                    HALT_TOX_THREAD = false;
                    running.set(false);
                }

                final long bytes_after = container_size_bytes(app_context);
                final boolean success_final = success;
                final String error_final = error_text;
                main_handler.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        listener.on_finished(success_final, bytes_before, bytes_after, error_final);
                    }
                });
            }
        });
        thread.setName("vfs-compactor");
        thread.start();
    }

    /**
     * Runs the compact with the temporary copy of the storage in an
     * encrypted temp file, not in RAM. All settings are made on the
     * database connection of THIS thread, the same one compact() uses.
     * They are undone at the end, also after an error.
     */
    private static void compact_with_temp_file(Context context) throws Exception
    {
        final File temp_dir = get_temp_dir(context);
        final long old_default_page_size = read_pragma_long("cipher_default_page_size");
        try
        {
            vfs.execSQL("PRAGMA temp_store_directory = '" + sql_quote(temp_dir.getAbsolutePath()) + "';");
            vfs.execSQL("PRAGMA temp_store = FILE;");
            vfs.execSQL("PRAGMA cipher_default_page_size = " + CIPHER_PAGE_SIZE_BYTES + ";");
            compact_with_retries();
        }
        finally
        {
            undo_temp_file_settings(old_default_page_size);
        }
    }

    /**
     * Undo the settings of compact_with_temp_file(). Every step has its
     * own try/catch, so one failing step does not skip the others.
     */
    private static void undo_temp_file_settings(long old_default_page_size)
    {
        try
        {
            vfs.execSQL("PRAGMA temp_store = DEFAULT;");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            long page_size = old_default_page_size;
            if (page_size <= 0L)
            {
                page_size = DEFAULT_CIPHER_PAGE_SIZE_BYTES;
            }
            vfs.execSQL("PRAGMA cipher_default_page_size = " + page_size + ";");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            // a failed compact can leave a big write ahead log file: shrink it again
            vfs.execSQL("PRAGMA wal_checkpoint(TRUNCATE);");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The folder for the temp copy. SQLite deletes the temp file right
     * after it opens it, so nothing is left there after the compact.
     */
    private static File get_temp_dir(Context context) throws IOException
    {
        final File temp_dir = new File(context.getCacheDir(), TEMP_DIR_NAME);
        if (!temp_dir.isDirectory())
        {
            if (!temp_dir.mkdirs())
            {
                throw new IOException("can not create the temp folder");
            }
        }
        return temp_dir;
    }

    /**
     * Makes a text safe to put between single quotes in SQL.
     */
    private static String sql_quote(String text)
    {
        return text.replace("'", "''");
    }

    /**
     * Reads a number from a "PRAGMA name;" query of the storage database.
     * rawQuery() gives JSON like [{"page_count":57719}].
     *
     * @return the number, or -1 if it can not be read
     */
    private static long read_pragma_long(String pragma_name)
    {
        try
        {
            final String json = vfs.rawQuery("PRAGMA " + pragma_name + ";");
            return new JSONArray(json).getJSONObject(0).getLong(pragma_name);
        }
        catch (Exception e)
        {
            Log.i(TAG, "read_pragma_long:EE:" + pragma_name + ":" + e.getMessage());
        }
        return -1L;
    }

    private static void compact_with_retries() throws Exception
    {
        Exception last_error = null;
        for (int i = 0; i < MAX_TRIES; i++)
        {
            try
            {
                vfs.compact();
                return;
            }
            catch (Exception e)
            {
                last_error = e;
                Log.i(TAG, "compact:try " + (i + 1) + " failed:" + e.getMessage());
                Thread.sleep(RETRY_WAIT_MS);
            }
        }
        throw last_error;
    }
}
