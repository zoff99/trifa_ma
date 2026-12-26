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
import android.util.Log;
import android.widget.ImageView;
import android.widget.TextView;

import com.zoffcc.applications.trifa.HelperToxNotification.ConnectionState;

/**
 * The white pill in the header of the main screen. It shows the same connection
 * state as the persistent notification: an icon and one word. Only while we sleep
 * to save battery the icon is another one: a moon.
 */
final class MainConnectionPill
{
    private static final String TAG = "trifa.MainConnPill";

    private MainConnectionPill()
    {
    }

    /** The state has changed. Can be called from any thread, and also if there is no main screen. */
    static void update()
    {
        final Activity activity = MainActivity.main_activity_s;
        if (activity == null)
        {
            // onResume() of the main screen calls show() later
            return;
        }

        activity.runOnUiThread(new Runnable()
        {
            @Override
            public void run()
            {
                show(activity);
            }
        });
    }

    /** Only call this on the UI thread. */
    static void show(final Activity activity)
    {
        try
        {
            final ImageView icon = activity.findViewById(R.id.main_connection_icon);
            final TextView text = activity.findViewById(R.id.main_connection_text);
            final ConnectionState state = HelperToxNotification.current_state;
            icon.setImageResource(icon_for(state));
            text.setText(text_for(state));
        }
        catch (Exception e)
        {
            Log.i(TAG, "show:EE:" + e.getMessage());
        }
    }

    private static int icon_for(final ConnectionState state)
    {
        if (state == ConnectionState.SLEEPING)
        {
            return R.drawable.main_ic_connection_sleeping;
        }
        return state.notification_icon;
    }

    private static int text_for(final ConnectionState state)
    {
        switch (state)
        {
            case ONLINE:
                return R.string.main_connection_online;
            case ONLINE_TOR:
                return R.string.main_connection_online_tor;
            case CONNECTING:
                return R.string.main_connection_connecting;
            case SLEEPING:
                return R.string.main_connection_sleeping;
            case LOGGED_OUT:
                return R.string.main_connection_logged_out;
            default:
                return R.string.main_connection_offline;
        }
    }
}
