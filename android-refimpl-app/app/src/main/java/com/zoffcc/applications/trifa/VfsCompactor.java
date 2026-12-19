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
import android.system.Os;
import android.system.StructStat;
import android.util.Log;

import org.json.JSONArray;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

import info.guardianproject.iocipher.VirtualFileSystem;

import static com.zoffcc.applications.trifa.MainActivity.HALT_TOX_THREAD;
import static com.zoffcc.applications.trifa.MainActivity.MAIN_VFS_NAME;

/**
 * "Compact" of the encrypted storage: frees the space of deleted files
 * (SQLite VACUUM, done by VirtualFileSystem.compact() of IOCipher).
 * <p>
 * It runs at the NEXT app start, in a fresh process, before anything else
 * opens the storage (the user asks for it, the app restarts). Then the
 * compact is the only connection to the storage, and when it closes the
 * storage, SQLite cuts the storage file to its real size. While the app
 * runs this is not possible: every thread keeps its own connection open,
 * and the storage file would not get smaller.
 * <p>
 * This can take several minutes for a big storage, so it runs on a
 * background thread. The progress and the result are read with
 * get_status() (VfsCompactActivity).
 */
final class VfsCompactor
{
    private static final String TAG = "trifa.VfsCompactor";
    // every compact gets a number, so its log lines can be found together
    private static volatile int run_number = 0;
    // while the compact runs, the file sizes are logged this often
    private static final long SIZE_WATCH_INTERVAL_MS = 5000L;
    // st_blocks of stat() counts blocks of this size
    private static final long STAT_BLOCK_SIZE_BYTES = 512L;

    // compact may fail with a "busy" error while other threads write, so try again
    private static final int MAX_TRIES = 3;
    private static final long RETRY_WAIT_MS = 1500L;
    // the marker file in the app's files folder: "compact at the next start".
    // it holds nothing, it only exists or not.
    private static final String REQUEST_FILE_NAME = "vfs_compact_request";
    // the storage file may have a write ahead log file next to it
    private static final String WAL_FILE_EXTENSION = "-wal";
    // and a shared memory file (the index of the write ahead log)
    private static final String SHM_FILE_EXTENSION = "-shm";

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
    // the write ahead log: one header at the start, then every page with a
    // small header of its own. VACUUM writes every kept page into it once.
    private static final long WAL_HEADER_BYTES = 32L;
    private static final long WAL_FRAME_HEADER_BYTES = 24L;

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
    // the storage did not open with the given key (wrong password): nothing changed
    static final int STATE_WRONG_KEY = 5;

    // the steps while it runs, in this order
    static final int STEP_NONE = 0;
    static final int STEP_OPEN = 1;
    static final int STEP_CHECK_SPACE = 2;
    static final int STEP_REWRITE = 3;
    static final int STEP_SHRINK = 4;
    static final int STEP_CLOSE = 5;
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
        log_info("step:" + step_name(step));
    }

    /** The name of a step, for the log. */
    private static String step_name(int step)
    {
        switch (step)
        {
            case STEP_OPEN:
                return "OPEN";
            case STEP_CHECK_SPACE:
                return "CHECK_SPACE";
            case STEP_REWRITE:
                return "REWRITE";
            case STEP_SHRINK:
                return "SHRINK";
            case STEP_CLOSE:
                return "CLOSE";
            case STEP_FINISHED:
                return "FINISHED";
            default:
                return "NONE";
        }
    }

    /**
     * One line in the log. ONLY numbers, steps, times and SQLite error
     * codes are logged here: never file names, folder paths, keys or any
     * content of the storage.
     */
    private static void log_info(String msg)
    {
        Log.i(TAG, "compact#" + run_number + ":" + msg);
    }

    /** The sizes of the storage file and its write ahead log, for the log (no paths). */
    private static String sizes_for_log(Context context)
    {
        try
        {
            final String path = context.getDir("vfs", Context.MODE_PRIVATE).getAbsolutePath() + "/" + MAIN_VFS_NAME;
            final long main_bytes = new File(path).length();
            final long wal_bytes = new File(path + WAL_FILE_EXTENSION).length();
            final long shm_bytes = new File(path + SHM_FILE_EXTENSION).length();
            return "main_file=" + main_bytes + " wal_file=" + wal_bytes + " shm_file=" + shm_bytes + " sum=" +
                   (main_bytes + wal_bytes) + " " + stat_for_log(path);
        }
        catch (Exception e)
        {
            return "sizes_unknown:" + e.getClass().getSimpleName();
        }
    }

    /**
     * For the log: inode number, hard link count and the space the storage
     * file really uses on the disk. Shows if the file is sparse, or if it
     * was replaced on the disk while it is mounted. No paths are logged.
     */
    private static String stat_for_log(String path)
    {
        try
        {
            final StructStat st = Os.stat(path);
            return "inode=" + st.st_ino + " links=" + st.st_nlink + " on_disk=" + (st.st_blocks * STAT_BLOCK_SIZE_BYTES);
        }
        catch (Exception e)
        {
            return "stat_unknown:" + e.getClass().getSimpleName();
        }
    }

    /**
     * For the log only: a thread that logs the file sizes every
     * SIZE_WATCH_INTERVAL_MS while the compact runs. It only reads file
     * sizes (no database access), so it can not disturb the compact.
     */
    private static Thread start_size_watcher(final Context context)
    {
        final Thread watcher = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    while (!Thread.currentThread().isInterrupted())
                    {
                        Thread.sleep(SIZE_WATCH_INTERVAL_MS);
                        log_info("watch " + sizes_for_log(context));
                    }
                }
                catch (InterruptedException e)
                {
                    // the compact is over: end quietly
                }
                catch (Exception e)
                {
                    log_info("watch:EE:" + e.getClass().getSimpleName());
                }
            }
        });
        watcher.setName("vfs-compact-watch");
        watcher.start();
        return watcher;
    }

    /** Stops the size watcher (null is ok). */
    private static void stop_size_watcher(Thread watcher)
    {
        try
        {
            if (watcher != null)
            {
                watcher.interrupt();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * True if something has halted the tox thread (e.g. a full export runs).
     * The app must not restart for a compact then: it would stop that job.
     */
    static boolean is_tox_thread_halted_by_someone_else()
    {
        return HALT_TOX_THREAD;
    }

    /**
     * For the progress bar: how big the write ahead log gets while the
     * storage is rewritten (every kept page once). Returns -1 if the size
     * of the kept data is not known yet.
     */
    static long expected_wal_bytes(Status s)
    {
        if ((s == null) || (s.kept_bytes <= 0L))
        {
            return -1L;
        }
        final long kept_pages = s.kept_bytes / CIPHER_PAGE_SIZE_BYTES;
        return WAL_HEADER_BYTES + (kept_pages * (CIPHER_PAGE_SIZE_BYTES + WAL_FRAME_HEADER_BYTES));
    }

    /** For the progress bar: the size of the write ahead log now. Never throws. */
    static long wal_file_bytes(Context context)
    {
        try
        {
            return new File(storage_path(context) + WAL_FILE_EXTENSION).length();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return 0L;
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
     * Starts the compact on its own thread. Call it ONLY at the app start,
     * in a fresh process, before anything has opened the storage (see
     * VfsCompactActivity): then this compact is the only connection, and
     * when it closes the storage at the end, SQLite cuts the storage file
     * to its real size. Its progress and result are read with get_status().
     * <p>
     * The key is only kept in memory for the time of the compact, and it is
     * never logged. Returns false if a compact runs already.
     */
    static boolean start(final Context context, final String db_key)
    {
        if (!running.compareAndSet(false, true))
        {
            return false;
        }

        final Context app_context = context.getApplicationContext();

        final Thread thread = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                run_compact(app_context, db_key);
            }
        });
        thread.setName("vfs-compactor");
        try
        {
            thread.start();
        }
        catch (Throwable t)
        {
            // the thread could not start: nothing runs, so allow a new try
            t.printStackTrace();
            running.set(false);
            return false;
        }
        return true;
    }

    /**
     * The compact itself, on the compact thread. The steps:
     * open the storage alone, check the free space, rewrite (VACUUM),
     * shrink the storage file, close the storage. The storage is ALWAYS
     * closed at the end, also after an error.
     */
    private static void run_compact(Context app_context, String db_key)
    {
        int end_state = STATE_FAILED;
        long space_needed_bytes = 0L;
        long space_free_bytes = 0L;
        boolean mounted_here = false;
        run_number++;
        final long run_start_ms = System.currentTimeMillis();
        log_info("START " + sizes_for_log(app_context));
        final long bytes_before = container_size_bytes(app_context);
        synchronized (status_lock)
        {
            status.state = STATE_RUNNING;
            status.step = STEP_OPEN;
            status.started_ms = run_start_ms;
            status.finished_ms = 0L;
            status.bytes_before = bytes_before;
            status.bytes_after = 0L;
            status.kept_bytes = 0L;
            status.space_needed_bytes = 0L;
            status.space_free_bytes = 0L;
        }

        try
        {
            // ---- open the storage alone ----
            set_step(STEP_OPEN);
            final VirtualFileSystem v = VirtualFileSystem.get();
            if (v.isMounted())
            {
                // somebody has opened the storage already: then this is not the only
                // connection, and the storage file could not get smaller. do nothing.
                throw new Exception("the storage is open already");
            }
            try
            {
                v.mount(storage_path(app_context), db_key);
                mounted_here = true;
            }
            catch (Exception e)
            {
                // never pass on the message: it could contain the key
                log_info("open: the storage did not open with this key (" + e.getClass().getSimpleName() + ")");
                end_state = STATE_WRONG_KEY;
                return;
            }
            log_info("open: ok, this is the only connection");
            // from here on the compact really runs: forget the request now, so that a
            // crash or a killed app can never lead to a restart loop. VACUUM is one
            // transaction: if it is stopped, the storage stays as it was.
            clear_request(app_context);

            // ---- check the free space ----
            set_step(STEP_CHECK_SPACE);
            check_free_space(app_context);

            // ---- rewrite, then shrink ----
            set_step(STEP_REWRITE);
            compact_with_temp_file(app_context);
            end_state = STATE_DONE;
        }
        catch (NotEnoughSpaceException e)
        {
            log_info("NOT ENOUGH SPACE: " + e.getMessage());
            space_needed_bytes = e.needed_bytes;
            space_free_bytes = e.free_bytes;
            end_state = STATE_NO_SPACE;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            log_info("FAILED: " + e.getClass().getSimpleName() + ":" + e.getMessage());
        }
        finally
        {
            // ---- close the storage: the last connection cuts the file to its real size ----
            if (mounted_here)
            {
                set_step(STEP_CLOSE);
                unmount_quietly();
            }
            final long bytes_after_now = container_size_bytes(app_context);
            log_info("END state=" + end_state + " duration_ms=" + (System.currentTimeMillis() - run_start_ms) +
                     " before_sum=" + bytes_before + " after_sum=" + bytes_after_now + " freed=" +
                     (bytes_before - bytes_after_now) + " " + sizes_for_log(app_context));
            synchronized (status_lock)
            {
                status.state = end_state;
                status.step = STEP_FINISHED;
                status.finished_ms = System.currentTimeMillis();
                status.bytes_after = bytes_after_now;
                status.space_needed_bytes = space_needed_bytes;
                status.space_free_bytes = space_free_bytes;
            }
            // only now: the screen never sees "not running" without a result
            running.set(false);
        }
    }

    /** Closes the storage. Never throws. */
    private static void unmount_quietly()
    {
        try
        {
            final VirtualFileSystem v = VirtualFileSystem.get();
            if (v.isMounted())
            {
                v.unmount();
            }
            log_info("close: ok");
        }
        catch (Exception e)
        {
            e.printStackTrace();
            log_info("close:EE:" + e.getClass().getSimpleName());
        }
    }

    /** The storage file, the same path that MainActivity uses. */
    private static String storage_path(Context context)
    {
        return context.getDir("vfs", Context.MODE_PRIVATE).getAbsolutePath() + "/" + MAIN_VFS_NAME;
    }

    // ---------------- the request (compact at the next app start) ----------------

    /** True if the user asked to compact the storage at the next app start. */
    static boolean is_request_pending(Context c)
    {
        try
        {
            return new File(c.getFilesDir(), REQUEST_FILE_NAME).exists();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return false;
    }

    /** Remembers that the user asked for a compact. Throws if it could not be written. */
    static void set_request(Context c) throws Exception
    {
        final File f = new File(c.getFilesDir(), REQUEST_FILE_NAME);
        if ((!f.exists()) && (!f.createNewFile()))
        {
            throw new IOException("could not write the compact request");
        }
        log_info("request: set");
    }

    /** Forgets the request (compact started, or cancelled). Never throws. */
    static void clear_request(Context c)
    {
        try
        {
            final File f = new File(c.getFilesDir(), REQUEST_FILE_NAME);
            if (f.exists() && (!f.delete()))
            {
                log_info("request: could not delete it");
            }
            else
            {
                log_info("request: cleared");
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Reads the numbers of the storage. This runs SQL on the storage, so
     * call it on a background thread, never on the main thread.
     * Needed space: twice the size of the data that is kept, plus a margin.
     * The temp copy (app cache) and the write ahead log (vfs folder) are
     * normally on the same disk, so the smaller free space of both counts.
     */
    static SpaceInfo read_space_info(Context context, String reason)
    {
        log_info("read_space_info:for=" + reason + " thread=" + Thread.currentThread().getName() + " " +
                 sizes_for_log(context));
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
        else
        {
            log_info("read_space_info:pages not usable, page_count=" + page_count + " freelist_count=" + freelist_count);
        }
        // only for the log: the real page size (SQLCipher answers it as "cipher_page_size"),
        // the auto vacuum mode and the journal mode of the storage
        read_pragma_long("page_size", "cipher_page_size");
        read_pragma_long("auto_vacuum");
        log_pragma_raw("journal_mode");

        info.needed_bytes = (info.kept_bytes * FREE_SPACE_FACTOR) + FREE_SPACE_MARGIN_BYTES;

        try
        {
            final long free_vfs_dir = context.getDir("vfs", Context.MODE_PRIVATE).getUsableSpace();
            final long free_cache_dir = context.getCacheDir().getUsableSpace();
            info.free_bytes = Math.min(free_vfs_dir, free_cache_dir);
            log_info("read_space_info:free_vfs_dir=" + free_vfs_dir + " free_cache_dir=" + free_cache_dir);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        log_info("read_space_info:container=" + info.container_bytes + " freeable=" + info.freeable_bytes + " kept=" +
                 info.kept_bytes + " needed=" + info.needed_bytes + " free=" + info.free_bytes + " enough=" +
                 info.is_enough_space());
        return info;
    }

    /** For the log: page count and free pages of the storage now. */
    private static void log_pages(String where)
    {
        log_info("pages:" + where + " page_count=" + read_pragma_long("page_count") + " freelist_count=" +
                 read_pragma_long("freelist_count"));
    }

    /**
     * Throws NotEnoughSpaceException if the phone has too little free space.
     * The storage can be many GB, so this is checked before anything starts.
     */
    private static void check_free_space(Context context) throws NotEnoughSpaceException
    {
        final SpaceInfo info = read_space_info(context, "free_space_check");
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
        log_info("temp folder ok, free_bytes=" + temp_dir.getUsableSpace());
        final long old_default_page_size = read_pragma_long("cipher_default_page_size");
        try
        {
            VirtualFileSystem.get().execSQL("PRAGMA temp_store_directory = '" + sql_quote(temp_dir.getAbsolutePath()) + "';");
            VirtualFileSystem.get().execSQL("PRAGMA temp_store = FILE;");
            VirtualFileSystem.get().execSQL("PRAGMA cipher_default_page_size = " + CIPHER_PAGE_SIZE_BYTES + ";");
            log_info("temp settings set");
            read_pragma_long("temp_store");
            read_pragma_long("cipher_default_page_size");
            log_pages("BEFORE_VACUUM");
            log_pragma_raw("wal_checkpoint(TRUNCATE)");
            log_info("before compact() " + sizes_for_log(context));
            final Thread watcher = start_size_watcher(context);
            try
            {
                compact_with_retries();
            }
            finally
            {
                stop_size_watcher(watcher);
            }
            log_info("after compact() " + sizes_for_log(context));
            log_pages("AFTER_VACUUM");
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
        set_step(STEP_SHRINK);
        try
        {
            VirtualFileSystem.get().execSQL("PRAGMA temp_store = DEFAULT;");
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
            VirtualFileSystem.get().execSQL("PRAGMA cipher_default_page_size = " + page_size + ";");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            // a failed compact can leave a big write ahead log file: shrink it again.
            // the answer is [{"busy":0,"log":N,"checkpointed":N}]: busy=1 means other
            // connections still read, then the storage file can not get smaller yet.
            final String checkpoint = VirtualFileSystem.get().rawQuery("PRAGMA wal_checkpoint(TRUNCATE);");
            log_info("wal_checkpoint(TRUNCATE) result=" + checkpoint);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            log_info("wal_checkpoint:EE:" + e.getClass().getSimpleName() + ":" + e.getMessage());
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
        return read_pragma_long(pragma_name, pragma_name);
    }

    /**
     * Like read_pragma_long(name), for a pragma whose answer uses another
     * column name (SQLCipher answers "page_size" as "cipher_page_size").
     */
    private static long read_pragma_long(String pragma_name, String answer_key)
    {
        try
        {
            final String json = VirtualFileSystem.get().rawQuery("PRAGMA " + pragma_name + ";");
            final long value = new JSONArray(json).getJSONObject(0).getLong(answer_key);
            // the answer of a number pragma holds only its name and the number
            log_info("pragma " + pragma_name + "=" + value + " raw=" + json);
            return value;
        }
        catch (Exception e)
        {
            log_info("pragma " + pragma_name + ":EE:" + e.getClass().getSimpleName() + ":" + e.getMessage());
        }
        return -1L;
    }

    /**
     * For the log only: the raw answer of a pragma. Only use it for pragmas
     * that answer with modes or numbers (journal_mode, wal_checkpoint).
     */
    private static void log_pragma_raw(String pragma_name)
    {
        try
        {
            log_info("pragma " + pragma_name + " raw=" + VirtualFileSystem.get().rawQuery("PRAGMA " + pragma_name + ";"));
        }
        catch (Exception e)
        {
            log_info("pragma " + pragma_name + ":EE:" + e.getClass().getSimpleName() + ":" + e.getMessage());
        }
    }

    private static void compact_with_retries() throws Exception
    {
        Exception last_error = null;
        for (int i = 0; i < MAX_TRIES; i++)
        {
            final long try_start_ms = System.currentTimeMillis();
            try
            {
                log_info("vfs.compact() try " + (i + 1) + " of " + MAX_TRIES);
                VirtualFileSystem.get().compact();
                log_info("vfs.compact() try " + (i + 1) + " OK, ms=" + (System.currentTimeMillis() - try_start_ms));
                return;
            }
            catch (Exception e)
            {
                last_error = e;
                log_info("vfs.compact() try " + (i + 1) + " FAILED, ms=" + (System.currentTimeMillis() - try_start_ms) +
                         " " + e.getClass().getSimpleName() + ":" + e.getMessage());
                Thread.sleep(RETRY_WAIT_MS);
            }
        }
        throw last_error;
    }
}
