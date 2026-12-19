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

/**
 * The passphrase of the Tox profile (savedata.tox and its mid file), through
 * the native functions of jni-c-toxcore. Only used while tox is NOT running.
 * <p>
 * The result numbers are the same as SAVEDATA_PW_RESULT_* in jni-c-toxcore.c.
 * Older native libraries do not have these functions: then every call
 * returns RESULT_NOT_AVAILABLE instead of crashing.
 */
final class PasswordChangeToxSave
{
    private static final String TAG = "trifa.PwChangeToxSave";

    static final int RESULT_OK = 0;
    static final int RESULT_NO_FILE = 1;
    static final int RESULT_NOT_ENCRYPTED = 2;
    /** The profile was changed, only the mid file (a cache) was not. */
    static final int RESULT_MID_NOT_CHANGED = 3;
    static final int RESULT_WRONG_PASSPHRASE = -1;
    static final int RESULT_IO_ERROR = -2;
    static final int RESULT_BAD_ARGUMENT = -3;
    static final int RESULT_TOO_BIG = -4;
    static final int RESULT_VERIFY_FAILED = -5;
    static final int RESULT_TOX_RUNNING = -6;
    static final int RESULT_ENCRYPT_FAILED = -7;
    /** Not a native result: the native library is too old for this. */
    static final int RESULT_NOT_AVAILABLE = -100;
    /** Not a native result: some other Java error. */
    static final int RESULT_JAVA_ERROR = -101;

    private PasswordChangeToxSave()
    {
    }

    /** The folder of savedata.tox, the same that MainActivity gives to init(). */
    static String datadir(Context c)
    {
        return c.getFilesDir().getAbsolutePath();
    }

    /** True if the native library has the passphrase functions. */
    static boolean is_available()
    {
        try
        {
            // empty arguments: the function only answers "bad argument", it changes nothing
            MainActivity.tox_savedata_check_passphrase("", "");
            return true;
        }
        catch (UnsatisfiedLinkError e)
        {
            Log.i(TAG, "is_available:native library too old");
        }
        catch (Throwable t)
        {
            t.printStackTrace();
        }
        return false;
    }

    /** Can savedata.tox be decrypted with this database key? Returns a RESULT_* number. */
    static int check(Context c, String db_key)
    {
        try
        {
            final String tox_passphrase = PasswordKeys.tox_passphrase_from_db_key(db_key);
            return MainActivity.tox_savedata_check_passphrase(datadir(c), tox_passphrase);
        }
        catch (UnsatisfiedLinkError e)
        {
            return RESULT_NOT_AVAILABLE;
        }
        catch (Throwable t)
        {
            t.printStackTrace();
        }
        return RESULT_JAVA_ERROR;
    }

    /**
     * Re-encrypts savedata.tox and its mid file from the old to the new
     * database key (both are turned into tox passphrases here). Before that
     * the native code removes every older copy of both files (temp files),
     * so no file with the old key stays. With old == new it only removes them.
     * Returns a RESULT_* number.
     */
    static int change(Context c, String old_db_key, String new_db_key)
    {
        try
        {
            final String old_passphrase = PasswordKeys.tox_passphrase_from_db_key(old_db_key);
            final String new_passphrase = PasswordKeys.tox_passphrase_from_db_key(new_db_key);
            return MainActivity.tox_savedata_change_passphrase(datadir(c), old_passphrase, new_passphrase);
        }
        catch (UnsatisfiedLinkError e)
        {
            return RESULT_NOT_AVAILABLE;
        }
        catch (Throwable t)
        {
            t.printStackTrace();
        }
        return RESULT_JAVA_ERROR;
    }

    /** True if a result of change() means the profile now uses the new key (or has nothing to change). */
    static boolean change_worked(int result)
    {
        return (result == RESULT_OK) || (result == RESULT_NO_FILE) || (result == RESULT_NOT_ENCRYPTED)
               || (result == RESULT_MID_NOT_CHANGED);
    }
}
