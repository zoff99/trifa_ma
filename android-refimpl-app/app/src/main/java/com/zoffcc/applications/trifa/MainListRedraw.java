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

import android.os.Handler;
import android.util.Log;

import static com.zoffcc.applications.trifa.MainActivity.main_handler_s;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_self_connection_status;

/**
 * Draws the friends, conferences and groups on the main list again when our own connection has changed.
 * This is only called when there is a change, nothing here runs all the time.
 */
final class MainListRedraw
{
    private static final String TAG = "trifa.MainListRedraw";

    // Tox needs up to 5 seconds until each group knows about our change to UDP or TCP,
    // and there is no callback for that. So we draw one more time after this time.
    private static final long DRAW_AGAIN_MS = 7 * 1000;

    private static String last_own_connection = "";

    // only one object for the whole app, and it does not keep any screen in memory
    private static final Runnable redraw = new Runnable()
    {
        @Override
        public void run()
        {
            try
            {
                // both are null when the main list is not there (yet)
                final FriendListFragment main_list = MainActivity.friend_list_fragment;
                if ((main_list != null) && (main_list.adapter != null))
                {
                    main_list.adapter.redraw_all_rows();
                }
            }
            catch (Exception e)
            {
                Log.i(TAG, "redraw:EE:" + e.getMessage());
            }
        }
    };

    private MainListRedraw()
    {
    }

    /** Can be called from any thread. Does nothing if our own connection is still the same. */
    static synchronized void own_connection_changed()
    {
        try
        {
            if (main_handler_s == null)
            {
                // there is no main list
                return;
            }

            final String own_connection = HelperToxNotification.current_state + "|" + global_self_connection_status;
            if (own_connection.equals(last_own_connection))
            {
                return;
            }
            last_own_connection = own_connection;

            // remove the old ones first, so there are never more than 2 waiting
            final Handler handler = main_handler_s;
            handler.removeCallbacks(redraw);
            handler.post(redraw);
            handler.postDelayed(redraw, DRAW_AGAIN_MS);
        }
        catch (Exception e)
        {
            Log.i(TAG, "own_connection_changed:EE:" + e.getMessage());
        }
    }
}
