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
import android.util.Log;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.zoffcc.applications.trifa.TrifaToxService.vfs;

/**
 * Runs one freehand SQL statement on the database of the encrypted
 * storage (for example "ANALYZE" or "PRAGMA integrity_check").
 *
 * - statements that return rows (SELECT, PRAGMA, EXPLAIN, WITH) use
 *   VirtualFileSystem.rawQuery(), the rows come back as JSON text
 * - everything else (ANALYZE, CREATE, UPDATE, ...) uses
 *   VirtualFileSystem.execSQL(), which returns no rows
 *
 * It can take a long time on a big storage, so it runs on a background
 * thread and the result is reported on the main thread.
 */
final class VfsSqlRunner
{
    private static final String TAG = "trifa.VfsSqlRunner";

    // cut the result text here, so a huge result does not fill the screen
    private static final int MAX_RESULT_CHARS = 20000;
    private static final String RESULT_CUT_TEXT = "\n... (cut)";

    // the first words of statements that return rows
    private static final String[] ROW_STATEMENTS = new String[]{"select", "pragma", "explain", "with"};

    interface Listener
    {
        /**
         * @param success    true if the statement worked
         * @param text       the rows (JSON) or the error text, may be empty
         * @param elapsed_ms how long it took
         */
        void on_finished(boolean success, String text, long elapsed_ms);
    }

    // only one statement at a time
    private static final AtomicBoolean running = new AtomicBoolean(false);

    private VfsSqlRunner()
    {
    }

    static boolean is_running()
    {
        return running.get();
    }

    /**
     * True if the statement returns rows (and needs rawQuery).
     */
    static boolean returns_rows(String sql)
    {
        final String lower = sql.trim().toLowerCase(Locale.ROOT);
        for (String word : ROW_STATEMENTS)
        {
            if (lower.startsWith(word))
            {
                return true;
            }
        }
        return false;
    }

    static void start(final String sql, final Listener listener)
    {
        if (!running.compareAndSet(false, true))
        {
            return;
        }

        final Handler main_handler = new Handler(Looper.getMainLooper());

        final Thread thread = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                boolean success = false;
                String text = "";
                final long start_ms = System.currentTimeMillis();

                try
                {
                    text = run_statement(sql);
                    success = true;
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    Log.i(TAG, "run:EE:" + e.getMessage());
                    text = String.valueOf(e.getMessage());
                }
                finally
                {
                    running.set(false);
                }

                final boolean success_final = success;
                final String text_final = cut_text(text);
                final long elapsed_ms = System.currentTimeMillis() - start_ms;
                main_handler.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        listener.on_finished(success_final, text_final, elapsed_ms);
                    }
                });
            }
        });
        thread.setName("vfs-sql-runner");
        thread.start();
    }

    private static String run_statement(String sql)
    {
        if (returns_rows(sql))
        {
            final String rows = vfs.rawQuery(sql);
            if (rows == null)
            {
                return "";
            }
            return rows;
        }

        vfs.execSQL(sql);
        return "";
    }

    private static String cut_text(String text)
    {
        if (text.length() <= MAX_RESULT_CHARS)
        {
            return text;
        }
        return text.substring(0, MAX_RESULT_CHARS) + RESULT_CUT_TEXT;
    }
}
