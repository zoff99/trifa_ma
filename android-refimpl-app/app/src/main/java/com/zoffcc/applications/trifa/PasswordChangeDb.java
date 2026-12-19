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
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static android.content.Context.MODE_PRIVATE;

/**
 * The key of the messages database (main.db, SQLCipher through sqlite-jdbc).
 * <p>
 * The database is opened here with its own connection, never through
 * OrmaDatabase, and only while the app has NOT opened it (the change screen
 * runs before MainActivity). The key is given exactly like OrmaDatabase does:
 * as the "password" of the connection, which sqlite-jdbc turns into
 * PRAGMA key = '...'.
 * <p>
 * The change uses SQLCipher's own PRAGMA rekey. It rewrites every page in
 * ONE transaction with a rollback journal (the journal keeps the old pages
 * with the old key). After a crash at any moment, the file has either the
 * old key or the new key, never a mix. The journal needs about as much free
 * space as the database itself.
 */
final class PasswordChangeDb
{
    private static final String TAG = "trifa.PwChangeDb";

    private static final String JDBC_DRIVER_CLASS = "org.sqlite.JDBC";
    private static final String JDBC_URL_PREFIX = "jdbc:sqlite:";
    /** Reads the database schema: fails with the wrong key. */
    private static final String SQL_READ_SCHEMA = "SELECT count(*) FROM sqlite_master;";
    /** A rollback journal for the rekey (WAL would also work, but this is the simpler, well known way). */
    private static final String SQL_JOURNAL_DELETE = "PRAGMA journal_mode = DELETE;";
    /** For the progress bar: the number of pages, and the size of one page. */
    private static final String SQL_PAGE_COUNT = "PRAGMA page_count;";
    private static final String SQL_PAGE_SIZE = "PRAGMA page_size;";
    /** SQLCipher checks the HMAC of every page: no row means every page is fine. */
    private static final String SQL_CIPHER_INTEGRITY_CHECK = "PRAGMA cipher_integrity_check;";
    /** What PRAGMA rekey answers when it worked. */
    private static final String REKEY_ANSWER_OK = "ok";

    private PasswordChangeDb()
    {
    }

    /** The database file, the same path that MainActivity uses. */
    static File db_file(Context c)
    {
        return new File(c.getDir("dbs", MODE_PRIVATE).getAbsolutePath() + "/" + MainActivity.MAIN_DB_NAME);
    }

    /** True if the database file exists. A missing file is never created here. */
    static boolean exists(Context c)
    {
        return db_file(c).exists();
    }

    /** True if the database opens with this key. Never creates the file. */
    static boolean opens_with(Context c, String key)
    {
        if (!exists(c))
        {
            return false;
        }
        Connection conn = null;
        Statement stmt = null;
        try
        {
            conn = open(c, key);
            stmt = conn.createStatement();
            final ResultSet rs = stmt.executeQuery(SQL_READ_SCHEMA);
            final boolean ok = rs.next();
            rs.close();
            return ok;
        }
        catch (Exception e)
        {
            // wrong key (or damaged file): do not log the message, it can contain SQL with the key
            Log.i(TAG, "opens_with:no");
        }
        finally
        {
            close_quietly(stmt, conn);
        }
        return false;
    }

    /**
     * Changes the key of the database from old to new, then opens it again
     * with the new key and checks every page. Throws if anything is wrong.
     */
    static void rekey(Context c, String old_key, String new_key) throws Exception
    {
        if (!exists(c))
        {
            throw new Exception("rekey: no database file");
        }
        Connection conn = null;
        Statement stmt = null;
        try
        {
            conn = open(c, old_key);
            stmt = conn.createStatement();
            // also ends a WAL file of the last run: its pages are written into the database first
            stmt.execute(SQL_JOURNAL_DELETE);
            // after leaving WAL mode: the WAL is written into the file now, so its size is final
            report_expected_journal_size(c, stmt);
            final ResultSet rs = stmt.executeQuery("PRAGMA rekey = '" + quote(new_key) + "';");
            String answer = "";
            if (rs.next())
            {
                answer = rs.getString(1);
            }
            rs.close();
            if (!REKEY_ANSWER_OK.equals(answer))
            {
                throw new Exception("rekey: unexpected answer");
            }
        }
        catch (Exception e)
        {
            // never pass on the message: it can contain the SQL text with the key
            throw new Exception("rekey: failed (" + e.getClass().getSimpleName() + ")");
        }
        finally
        {
            close_quietly(stmt, conn);
        }
        verify(c, new_key);
        Log.i(TAG, "rekey:done");
    }

    /**
     * For the progress bar: tells the worker how big the journal of the rekey
     * gets. Only reads two numbers. Never throws: the rekey runs anyway.
     */
    private static void report_expected_journal_size(Context c, Statement stmt)
    {
        try
        {
            final long page_count = read_number(stmt, SQL_PAGE_COUNT);
            final long page_size = read_number(stmt, SQL_PAGE_SIZE);
            PasswordChangeWorker.set_journal_expected_bytes(PasswordChangeWorker.STEP_MESSAGES,
                                                            JournalSize.expected_bytes_for_file(db_file(c), page_count,
                                                                                                page_size));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The number of a one-number answer (a PRAGMA), or -1. Never throws. */
    private static long read_number(Statement stmt, String sql)
    {
        ResultSet rs = null;
        try
        {
            rs = stmt.executeQuery(sql);
            if (rs.next())
            {
                return Long.parseLong(rs.getString(1).trim());
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        finally
        {
            try
            {
                if (rs != null)
                {
                    rs.close();
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        return -1L;
    }

    /** Opens with the key and lets SQLCipher check every page. Throws if not fine. */
    static void verify(Context c, String key) throws Exception
    {
        Connection conn = null;
        Statement stmt = null;
        try
        {
            conn = open(c, key);
            stmt = conn.createStatement();
            final ResultSet rs = stmt.executeQuery(SQL_CIPHER_INTEGRITY_CHECK);
            final boolean has_errors = rs.next();
            rs.close();
            if (has_errors)
            {
                throw new Exception("verify: cipher_integrity_check found errors");
            }
        }
        finally
        {
            close_quietly(stmt, conn);
        }
    }

    /** Size of the database file and its side files, in bytes. */
    static long size_bytes(Context c)
    {
        final String path = db_file(c).getAbsolutePath();
        return PasswordChangeSpace.size_with_side_files(path);
    }

    private static Connection open(Context c, String key) throws Exception
    {
        if ((key == null) || (key.length() == 0))
        {
            throw new Exception("open: empty key");
        }
        Class.forName(JDBC_DRIVER_CLASS);
        // "user" is always null, the key is the "password" (same as OrmaDatabase.init())
        return DriverManager.getConnection(JDBC_URL_PREFIX + db_file(c).getAbsolutePath(), null, key);
    }

    /** Doubles every ' the same way sqlite-jdbc does for PRAGMA key. */
    private static String quote(String key)
    {
        return key.replace("'", "''");
    }

    private static void close_quietly(Statement stmt, Connection conn)
    {
        try
        {
            if (stmt != null)
            {
                stmt.close();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        try
        {
            if (conn != null)
            {
                conn.close();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
