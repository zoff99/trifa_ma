/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2017 Zoff <zoff@zoff.cc>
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

import android.util.Log;

/**
 * Small helpers around call handling. Everything that has to do with
 * "how many calls are running" lives here, so the rest of the code has
 * exactly one place to look at.
 *
 * This is the starting point for two simultaneous video calls. For now
 * MAX_CALLS is 1 and every helper reproduces today's single call
 * behavior exactly.
 */
public class HelperCall
{
    private static final String TAG = "trifa.HelperCall";

    /** Hard upper limit of simultaneous one-on-one calls. */
    static final int MAX_CALLS = 1;

    /**
     * Tell the native layer whether a call is running. It only uses this
     * to decide how fast the toxav iterate threads should run.
     */
    static void update_av_active_flag()
    {
        try
        {
            int active = 0;

            if (Callstate.count_active() > 0)
            {
                active = 1;
            }

            MainActivity.set_av_call_status(active);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * A call arrived while we are already in a call. Today we ignore it,
     * but we log it so the situation is visible in logcat. Later patches
     * put the second call into a free call slot here.
     */
    static void on_second_incoming_call(long friend_number)
    {
        Log.i(TAG, "second incoming call from friend " + friend_number + " ignored, MAX_CALLS=" + MAX_CALLS);
    }
}
