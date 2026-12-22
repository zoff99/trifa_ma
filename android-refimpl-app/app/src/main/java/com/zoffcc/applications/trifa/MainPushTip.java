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
import android.content.SharedPreferences;
import android.view.View;
import android.widget.TextView;

import android.preference.PreferenceManager;

/**
 * The yellow push tip at the top of the main list: "Set up push to get
 * messages while the app sleeps". It shows while push is not set up.
 * It also shows when push has stopped working and must be set up again.
 * A tap on the text opens the push setup sheet. The X hides the
 * tip for good, saved in the settings, also when push was never set up.
 */
final class MainPushTip
{
    // the setting that remembers that the tip was closed with its X
    static final String PREF_KEY_HIDE_PUSH_TIP = "hide_setup_push_tip";
    // the same for the other tip: push was set up, but it does not work any more
    private static final String PREF_KEY_HIDE_PUSH_AGAIN_TIP = "hide_setup_push_again_tip";

    private MainPushTip()
    {
    }

    /** Shows or hides the tip. Call it when the main list is (re)shown. */
    static void update(final Activity a)
    {
        try
        {
            final View tip = a.findViewById(R.id.main_push_tip);
            if (tip == null)
            {
                return;
            }
            final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(a);
            if (settings.getBoolean(PREF_KEY_HIDE_PUSH_TIP, false))
            {
                MainActivity.PREF__hide_setup_push_tip = true;
            }

            final boolean has_push_address = (TRIFAGlobals.global_notification_token != null);
            // there is a push address but no push app: it was set up with the old "Tox ma Notify"
            // app, or the push app was uninstalled. nothing can wake up TRIfA any more
            final boolean stopped_working = (has_push_address) && (PushDistributor.app_in_use(a) == null);

            if ((has_push_address) && (!stopped_working))
            {
                // push works: show the tip again if push stops working some time later
                settings.edit().remove(PREF_KEY_HIDE_PUSH_AGAIN_TIP).apply();
            }

            final boolean show;
            if (stopped_working)
            {
                show = !settings.getBoolean(PREF_KEY_HIDE_PUSH_AGAIN_TIP, false);
            }
            else
            {
                show = (!MainActivity.PREF__hide_setup_push_tip) && (!has_push_address);
            }

            final TextView text = a.findViewById(R.id.main_push_tip_text);
            if (text != null)
            {
                if (stopped_working)
                {
                    text.setText(R.string.main_push_tip_again);
                }
                else
                {
                    text.setText(R.string.main_push_tip_text);
                }
            }

            if (show)
            {
                tip.setVisibility(View.VISIBLE);
            }
            else
            {
                tip.setVisibility(View.GONE);
            }

            final View close = a.findViewById(R.id.main_push_tip_close);
            if (close != null)
            {
                close.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        hide_for_good(a, tip, stopped_working);
                    }
                });
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static void hide_for_good(final Activity a, final View tip, final boolean stopped_working)
    {
        try
        {
            final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(a);
            if (stopped_working)
            {
                settings.edit().putBoolean(PREF_KEY_HIDE_PUSH_AGAIN_TIP, true).apply();
            }
            else
            {
                MainActivity.PREF__hide_setup_push_tip = true;
                settings.edit().putBoolean(PREF_KEY_HIDE_PUSH_TIP, true).apply();
            }
            tip.setVisibility(View.GONE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
