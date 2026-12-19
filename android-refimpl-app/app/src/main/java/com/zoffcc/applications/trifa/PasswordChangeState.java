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
import android.content.SharedPreferences;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

import androidx.preference.PreferenceManager;

/**
 * What the app remembers about a change of the password protection.
 * <p>
 * Two small marker files in the app's files folder. They NEVER contain a
 * password or a key:
 * <ul>
 * <li>"pw_change_request": the user asked for a change in the settings.
 * The app restarts and shows the change screen before anything is opened.</li>
 * <li>"pw_change_state": a change has started and is not finished yet.
 * It holds only the direction (to a password, or to a random key).
 * While it exists, MainActivity must not open the data: the files may
 * use different keys right now.</li>
 * </ul>
 * The random key of a change "to a random key" is stored in the preferences
 * as "pending" before anything is changed, because after a crash it is the
 * only way to open the files that were already changed. That is the same
 * place where the random key lives anyway after the change.
 */
final class PasswordChangeState
{
    private static final String TAG = "trifa.PwChangeState";

    /** The change goes from a random key to a password. */
    static final int DIRECTION_TO_PASSWORD = 1;
    /** The change goes from a password to a random key. */
    static final int DIRECTION_TO_AUTO_KEY = 2;
    /** No change has started (or the marker file can not be read). */
    static final int DIRECTION_NONE = 0;

    /** Preference with the random key ("skip" mode). Empty or missing: password mode. */
    static final String PREF_DB_KEY = "DB_secrect_key";
    /** Preference with the new random key while a change "to a random key" runs. */
    static final String PREF_PENDING_DB_KEY = "DB_secrect_key_pending";

    private static final String REQUEST_FILE_NAME = "pw_change_request";
    private static final String STATE_FILE_NAME = "pw_change_state";
    private static final String TMP_FILE_ENDING = ".tmp";
    private static final String STATE_DIRECTION_PREFIX = "direction=";
    /** The state file is a few bytes, a bigger one is not read. */
    private static final int STATE_FILE_MAX_BYTES = 256;

    private PasswordChangeState()
    {
    }

    // ---------------- request (set in the settings) ----------------

    /** True if the user asked for a change and the app has not shown the change screen yet. */
    static boolean is_request_pending(Context c)
    {
        try
        {
            return file_of(c, REQUEST_FILE_NAME).exists();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return false;
    }

    /** Remembers that the user asked for a change. Throws if it could not be written. */
    static void set_request(Context c) throws Exception
    {
        write_file_atomic(file_of(c, REQUEST_FILE_NAME), "1");
    }

    /** Forgets the request (change done or cancelled). */
    static void clear_request(Context c)
    {
        delete_quietly(file_of(c, REQUEST_FILE_NAME));
    }

    /**
     * For the full import: removes everything of a password change of the OLD
     * data on this phone (both marker files, their ".tmp" files, and the pending
     * random key preference). They belong to the old data and must never act on
     * the imported data. Never throws. Returns how many were there (for the log).
     */
    static int delete_all_for_import(Context c)
    {
        int found = 0;
        final String[] names = {REQUEST_FILE_NAME, REQUEST_FILE_NAME + TMP_FILE_ENDING, STATE_FILE_NAME,
                                STATE_FILE_NAME + TMP_FILE_ENDING};
        for (String name : names)
        {
            try
            {
                final File f = file_of(c, name);
                if (f.exists())
                {
                    found++;
                    delete_quietly(f);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        try
        {
            if (get_pref(c, PREF_PENDING_DB_KEY).length() > 0)
            {
                found++;
                remove_pref(c, PREF_PENDING_DB_KEY);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return found;
    }

    // ---------------- change in progress ----------------

    /** The direction of a change that has started and is not finished, or DIRECTION_NONE. */
    static int get_change_in_progress(Context c)
    {
        try
        {
            final File f = file_of(c, STATE_FILE_NAME);
            if (!f.exists())
            {
                return DIRECTION_NONE;
            }
            final String text = read_small_file(f);
            if (text.equals(STATE_DIRECTION_PREFIX + DIRECTION_TO_PASSWORD))
            {
                return DIRECTION_TO_PASSWORD;
            }
            if (text.equals(STATE_DIRECTION_PREFIX + DIRECTION_TO_AUTO_KEY))
            {
                return DIRECTION_TO_AUTO_KEY;
            }
            Log.i(TAG, "get_change_in_progress:unknown content");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return DIRECTION_NONE;
    }

    /** True if the state file exists at all, even if it can not be read. */
    static boolean has_change_in_progress_file(Context c)
    {
        try
        {
            return file_of(c, STATE_FILE_NAME).exists();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        // when in doubt: blocked
        return true;
    }

    /** Remembers that a change has started. Throws if it could not be written. */
    static void set_change_in_progress(Context c, int direction) throws Exception
    {
        if ((direction != DIRECTION_TO_PASSWORD) && (direction != DIRECTION_TO_AUTO_KEY))
        {
            throw new Exception("set_change_in_progress: bad direction");
        }
        write_file_atomic(file_of(c, STATE_FILE_NAME), STATE_DIRECTION_PREFIX + direction);
    }

    /** The change is finished (or nothing had been changed). Throws if the file stays. */
    static void clear_change_in_progress(Context c) throws Exception
    {
        final File f = file_of(c, STATE_FILE_NAME);
        if (f.exists() && (!f.delete()))
        {
            throw new Exception("clear_change_in_progress: could not delete the state file");
        }
    }

    /**
     * True while MainActivity must not open the data: a change is in
     * progress, or a change was requested and the change screen comes first.
     */
    static boolean must_block_main_activity(Context c)
    {
        return has_change_in_progress_file(c) || is_request_pending(c);
    }

    // ---------------- preferences ----------------

    /** True if the user unlocks with a password (no random key in the preferences). */
    static boolean is_password_mode(Context c)
    {
        return get_pref(c, PREF_DB_KEY).length() == 0;
    }

    /** A preference text, or "" if it is missing. */
    static String get_pref(Context c, String name)
    {
        try
        {
            final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(c);
            final String value = prefs.getString(name, "");
            if (value != null)
            {
                return value;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return "";
    }

    /** Stores a preference text on disk right now (commit). Throws if that failed. */
    static void set_pref(Context c, String name, String value) throws Exception
    {
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(c);
        if (!prefs.edit().putString(name, value).commit())
        {
            throw new Exception("set_pref: commit failed");
        }
    }

    /** Removes a preference on disk right now (commit). Throws if that failed. */
    static void remove_pref(Context c, String name) throws Exception
    {
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(c);
        if (!prefs.edit().remove(name).commit())
        {
            throw new Exception("remove_pref: commit failed");
        }
    }

    /**
     * Removes a pending random key that has no change in progress any more
     * (for example left from a crash before the state file was written).
     */
    static void remove_stale_pending_key(Context c)
    {
        try
        {
            if ((!has_change_in_progress_file(c)) && (get_pref(c, PREF_PENDING_DB_KEY).length() > 0))
            {
                remove_pref(c, PREF_PENDING_DB_KEY);
                Log.i(TAG, "remove_stale_pending_key:removed");
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---------------- files ----------------

    private static File file_of(Context c, String name)
    {
        return new File(c.getFilesDir(), name);
    }

    /**
     * Writes a small text file so that it is never half written: first into
     * "<name>.tmp", synced to the storage, then renamed in one step.
     */
    private static void write_file_atomic(File target, String text) throws Exception
    {
        final File tmp = new File(target.getAbsolutePath() + TMP_FILE_ENDING);
        FileOutputStream out = null;
        try
        {
            out = new FileOutputStream(tmp);
            out.write(text.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            out.getFD().sync();
        }
        finally
        {
            if (out != null)
            {
                out.close();
            }
        }
        if (!tmp.renameTo(target))
        {
            delete_quietly(tmp);
            throw new Exception("write_file_atomic: rename failed");
        }
    }

    private static String read_small_file(File f) throws Exception
    {
        final byte[] buffer = new byte[STATE_FILE_MAX_BYTES];
        int length = 0;
        FileInputStream in = null;
        try
        {
            in = new FileInputStream(f);
            while (length < buffer.length)
            {
                final int got = in.read(buffer, length, buffer.length - length);
                if (got < 0)
                {
                    break;
                }
                length = length + got;
            }
        }
        finally
        {
            if (in != null)
            {
                in.close();
            }
        }
        return new String(buffer, 0, length, StandardCharsets.US_ASCII).trim();
    }

    private static void delete_quietly(File f)
    {
        try
        {
            if (f.exists())
            {
                f.delete();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
