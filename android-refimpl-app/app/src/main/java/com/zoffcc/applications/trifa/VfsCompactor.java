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
    // compact needs free space twice the size of the data that is kept:
    // once for the temp copy and once for the write ahead log
    private static final long FREE_SPACE_FACTOR = 2L;
    // some extra free space on top, so the phone does not get totally full
    private static final long FREE_SPACE_MARGIN_BYTES = 100L * 1024L * 1024L;

    /**
     * Thrown when the phone has not enough free space for the compact.
     */
    static final class NotEnoughSpaceException extends Exception
    {
        final long needed_bytes;
        final long free_bytes;

        NotEnoughSpaceException(long needed_bytes, long free_bytes)
        {
            super("not enough free space: needed=" + needed_bytes + " free=" + free_bytes);
            this.needed_bytes = needed_bytes;
            this.free_bytes = free_bytes;
        }
    }

    /**
     * The numbers of the storage, for the compact screen and the free space
     * check. A value of -1 means "could not be read".
     */
    static final class SpaceInfo
    {
        // size of the storage file and its write ahead log on the disk now
        long container_bytes = -1L;
        // space of deleted files inside the storage: what compact can free
        long freeable_bytes = -1L;
        // size of the data that stays
        long kept_bytes = -1L;
        // free phone space the compact needs
        long needed_bytes = -1L;
        // free phone space now
        long free_bytes = -1L;

        boolean is_enough_space()
        {
            return (needed_bytes >= 0L) && (free_bytes >= needed_bytes);
        }
    }

    // the state of the compact, for the compact screen
    static final int STATE_IDLE = 0;
    static final int STATE_RUNNING = 1;
    static final int STATE_DONE = 2;
    static final int STATE_NO_SPACE = 3;
    static final int STATE_FAILED = 4;

    // the steps while it runs, in this order
    static final int STEP_NONE = 0;
    static final int STEP_CHECK_SPACE = 1;
    static final int STEP_PAUSE_TOX = 2;
    static final int STEP_REWRITE = 3;
    static final int STEP_SHRINK_LOG = 4;
    static final int STEP_RESUME_TOX = 5;
    static final int STEP_FINISHED = 6;

    /**
     * What the compact does now, or how it ended. get_status() gives a copy,
     * so the screen can read it without any locking.
     */
    static final class Status
    {
        int state = STATE_IDLE;
        int step = STEP_NONE;
        long started_ms = 0L;
        long finished_ms = 0L;
        long bytes_before = 0L;
        long bytes_after = 0L;
        long kept_bytes = 0L;
        long space_needed_bytes = 0L;
        long space_free_bytes = 0L;

        Status copy()
        {
            final Status c = new Status();
            c.state = state;
            c.step = step;
            c.started_ms = started_ms;
            c.finished_ms = finished_ms;
            c.bytes_before = bytes_before;
            c.bytes_after = bytes_after;
            c.kept_bytes = kept_bytes;
            c.space_needed_bytes = space_needed_bytes;
            c.space_free_bytes = space_free_bytes;
            return c;
        }
    }

    // guards "status": written by the compact thread, read by the screen
    private static final Object status_lock = new Object();
    private static final Status status = new Status();

    interface Listener
    {
        /**
         * @param success      true if compact worked
         * @param bytes_before size of the storage file(s) before
         * @param bytes_after  size of the storage file(s) after
         * @param error_text   the error if it failed, else null
         * @param space_needed_bytes if it did not start because of too little
         *                           free space: the space it needs, else 0
         * @param space_free_bytes   the free space then, else 0
         */
        void on_finished(boolean success, long bytes_before, long bytes_after, String error_text,
                         long space_needed_bytes, long space_free_bytes);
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
     * A copy of what the compact does now, or how it ended.
     */
    static Status get_status()
    {
        synchronized (status_lock)
        {
            return status.copy();
        }
    }

    /**
     * Forget the result of the last compact (after the screen showed it).
     * Does nothing while a compact runs.
     */
    static void reset()
    {
        synchronized (status_lock)
        {
            if (status.state != STATE_RUNNING)
            {
                status.state = STATE_IDLE;
                status.step = STEP_NONE;
            }
        }
    }

    private static void set_step(int step)
    {
        synchronized (status_lock)
        {
            status.step = step;
        }
        Log.i(TAG, "step:" + step);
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
                long space_needed_bytes = 0L;
                long space_free_bytes = 0L;
                final long bytes_before = container_size_bytes(app_context);
                synchronized (status_lock)
                {
                    status.state = STATE_RUNNING;
                    status.step = STEP_CHECK_SPACE;
                    status.started_ms = System.currentTimeMillis();
                    status.finished_ms = 0L;
                    status.bytes_before = bytes_before;
                    status.bytes_after = 0L;
                    status.kept_bytes = 0L;
                    status.space_needed_bytes = 0L;
                    status.space_free_bytes = 0L;
                }

                try
                {
                    // check first, before the tox thread is halted
                    check_free_space(app_context);

                    // wake the tox thread up, then stop it. while the flag is
                    // set it can not go back to battery saving sleep.
                    set_step(STEP_PAUSE_TOX);
                    trigger_proper_wakeup_outside_tox_service_thread("VFS_COMPACT");
                    HALT_TOX_THREAD = true;
                    // let the running tox iteration finish
                    Thread.sleep(HALT_TOX_THREAD_SLEEP_MS);

                    set_step(STEP_REWRITE);
                    compact_with_temp_file(app_context);
                    success = true;
                }
                catch (NotEnoughSpaceException e)
                {
                    Log.i(TAG, "compact:" + e.getMessage());
                    error_text = e.getMessage();
                    space_needed_bytes = e.needed_bytes;
                    space_free_bytes = e.free_bytes;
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
                    set_step(STEP_RESUME_TOX);
                    HALT_TOX_THREAD = false;
                    final long bytes_after_now = container_size_bytes(app_context);
                    synchronized (status_lock)
                    {
                        if (success)
                        {
                            status.state = STATE_DONE;
                        }
                        else if (space_needed_bytes > 0L)
                        {
                            status.state = STATE_NO_SPACE;
                        }
                        else
                        {
                            status.state = STATE_FAILED;
                        }
                        status.step = STEP_FINISHED;
                        status.finished_ms = System.currentTimeMillis();
                        status.bytes_after = bytes_after_now;
                        status.space_needed_bytes = space_needed_bytes;
                        status.space_free_bytes = space_free_bytes;
                    }
                    // only now: the screen never sees "not running" without a result
                    running.set(false);
                }

                if (listener == null)
                {
                    // the compact screen reads the result with get_status()
                    return;
                }
                final long bytes_after = container_size_bytes(app_context);
                final boolean success_final = success;
                final String error_final = error_text;
                final long space_needed_final = space_needed_bytes;
                final long space_free_final = space_free_bytes;
                main_handler.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        listener.on_finished(success_final, bytes_before, bytes_after, error_final,
                                             space_needed_final, space_free_final);
                    }
                });
            }
        });
        thread.setName("vfs-compactor");
        thread.start();
    }

    /**
     * Reads the numbers of the storage. This runs SQL on the storage, so
     * call it on a background thread, never on the main thread.
     * Needed space: twice the size of the data that is kept, plus a margin.
     * The temp copy (app cache) and the write ahead log (vfs folder) are
     * normally on the same disk, so the smaller free space of both counts.
     */
    static SpaceInfo read_space_info(Context context)
    {
        final SpaceInfo info = new SpaceInfo();
        info.container_bytes = container_size_bytes(context);
        // if the pages can not be read: use the whole storage file size (bigger, so safe)
        info.kept_bytes = info.container_bytes;

        final long page_count = read_pragma_long("page_count");
        final long freelist_count = read_pragma_long("freelist_count");
        if ((page_count > 0L) && (freelist_count >= 0L) && (freelist_count <= page_count))
        {
            info.kept_bytes = (page_count - freelist_count) * CIPHER_PAGE_SIZE_BYTES;
            info.freeable_bytes = freelist_count * CIPHER_PAGE_SIZE_BYTES;
        }

        info.needed_bytes = (info.kept_bytes * FREE_SPACE_FACTOR) + FREE_SPACE_MARGIN_BYTES;

        try
        {
            final long free_vfs_dir = context.getDir("vfs", Context.MODE_PRIVATE).getUsableSpace();
            final long free_cache_dir = context.getCacheDir().getUsableSpace();
            info.free_bytes = Math.min(free_vfs_dir, free_cache_dir);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return info;
    }

    /**
     * Throws NotEnoughSpaceException if the phone has too little free space.
     * The storage can be many GB, so this is checked before anything starts.
     */
    private static void check_free_space(Context context) throws NotEnoughSpaceException
    {
        final SpaceInfo info = read_space_info(context);
        synchronized (status_lock)
        {
            status.kept_bytes = info.kept_bytes;
        }
        if (!info.is_enough_space())
        {
            throw new NotEnoughSpaceException(info.needed_bytes, Math.max(0L, info.free_bytes));
        }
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
        set_step(STEP_SHRINK_LOG);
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
