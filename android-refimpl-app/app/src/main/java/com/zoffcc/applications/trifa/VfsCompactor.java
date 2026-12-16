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

import java.io.File;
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

                    compact_with_retries();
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
