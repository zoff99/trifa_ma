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
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import com.zoffcc.applications.trifa.HelperToxNotification.ConnectionState;

/**
 * The pill in the header of the main screen. It shows the same connection
 * state as the persistent notification: an icon and one word. Only while we sleep
 * to save battery the icon is another one: a moon.
 * The pill is white. Only in dark mode it is darker while we are online or connecting.
 */
final class MainConnectionPill
{
    private static final String TAG = "trifa.MainConnPill";

    // the setting: its key, and its values (see pref_main_connection_pill_values)
    static final String PREF_KEY = "main_connection_pill";
    static final String PREF_WITH_TEXT = "text";
    static final String PREF_ONLY_ICON = "icon";
    static final String PREF_HIDDEN = "hidden";
    static final String PREF_DEFAULT = PREF_WITH_TEXT;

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
            final View pill = activity.findViewById(R.id.main_connection_pill);
            final ImageView icon = activity.findViewById(R.id.main_connection_icon);
            final TextView text = activity.findViewById(R.id.main_connection_text);
            final ConnectionState state = HelperToxNotification.current_state;
            icon.setImageResource(icon_for(state));
            text.setText(text_for(state));
            text.setTextColor(ContextCompat.getColor(activity, text_color_for(state)));
            pill.setBackgroundResource(background_for(state));

            final String wanted = PreferenceManager.getDefaultSharedPreferences(activity).getString(PREF_KEY, PREF_DEFAULT);
            pill.setVisibility(PREF_HIDDEN.equals(wanted) ? View.GONE : View.VISIBLE);
            show_text(pill, text, !PREF_ONLY_ICON.equals(wanted));
        }
        catch (Exception e)
        {
            Log.i(TAG, "show:EE:" + e.getMessage());
        }
    }

    private static void show_text(final View pill, final TextView text, final boolean with_text)
    {
        text.setVisibility(with_text ? View.VISIBLE : View.GONE);
        // without the text the same space on both sides makes the pill a circle
        final int space_at_icon = pill.getPaddingStart();
        final int space_at_text = pill.getResources().getDimensionPixelSize(R.dimen.main_connection_pill_text_padding);
        pill.setPaddingRelative(space_at_icon, 0, with_text ? space_at_text : space_at_icon, 0);
        // for screen readers, also if the text is not visible
        pill.setContentDescription(text.getText());
    }

    private static int icon_for(final ConnectionState state)
    {
        if (state == ConnectionState.SLEEPING)
        {
            return R.drawable.main_ic_connection_sleeping;
        }
        return state.notification_icon;
    }

    /** In light mode all backgrounds are white, see values/main_list_ui.xml and values-night. */
    private static int background_for(final ConnectionState state)
    {
        switch (state)
        {
            case ONLINE:
            case CONNECTING:
                return R.drawable.main_connection_pill_calm_bg;
            case ONLINE_TOR:
                return R.drawable.main_connection_pill_tor_bg;
            default:
                return R.drawable.main_connection_pill_bg;
        }
    }

    /** The text color that fits to background_for(). */
    private static int text_color_for(final ConnectionState state)
    {
        switch (state)
        {
            case ONLINE:
            case CONNECTING:
                return R.color.main_connection_pill_calm_text;
            case ONLINE_TOR:
                return R.color.main_connection_pill_tor_text;
            default:
                return R.color.main_connection_pill_text;
        }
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
