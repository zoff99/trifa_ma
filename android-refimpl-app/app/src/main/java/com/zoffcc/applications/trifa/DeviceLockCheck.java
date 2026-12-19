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

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Asks for the phone's own screen lock (PIN, pattern, password, fingerprint)
 * before something sensitive, so that nobody who just picks up the unlocked
 * phone can do it.
 * <p>
 * Used like this:
 * <pre>
 *   int r = DeviceLockCheck.open(activity, REQUEST_CODE, title, text);
 *   RESULT_NO_LOCK:      the phone has no screen lock, go on (nothing to check)
 *   RESULT_CHECK_OPENED: wait for onActivityResult(REQUEST_CODE, ...):
 *                        RESULT_OK means confirmed, anything else means no
 *   RESULT_ERROR:        a lock is set but could not be checked: do NOT go on
 * </pre>
 * Works on every Android version of the app (5.0 and newer). Android 10 and
 * newer mark this way as old, but it still works there.
 */
final class DeviceLockCheck
{
    private static final String TAG = "trifa.DeviceLockCheck";

    /** The phone has no secure screen lock: nothing to check. */
    static final int RESULT_NO_LOCK = 0;
    /** The check is open: the answer comes in onActivityResult(). */
    static final int RESULT_CHECK_OPENED = 1;
    /** A lock is set (or that is unknown) but it could not be checked. */
    static final int RESULT_ERROR = 2;

    private DeviceLockCheck()
    {
    }

    /** Opens the phone's screen lock check, see the class comment. Never throws. */
    @SuppressWarnings("deprecation")
    static int open(Activity activity, int request_code, String title, String text)
    {
        Intent intent;
        try
        {
            final KeyguardManager keyguard = (KeyguardManager) activity.getSystemService(Context.KEYGUARD_SERVICE);
            if (keyguard == null)
            {
                Log.i(TAG, "open:no KeyguardManager");
                return RESULT_ERROR;
            }
            // null means: the phone has no secure screen lock
            intent = keyguard.createConfirmDeviceCredentialIntent(title, text);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return RESULT_ERROR;
        }
        if (intent == null)
        {
            Log.i(TAG, "open:the phone has no screen lock");
            return RESULT_NO_LOCK;
        }
        try
        {
            activity.startActivityForResult(intent, request_code);
            return RESULT_CHECK_OPENED;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return RESULT_ERROR;
    }
}
