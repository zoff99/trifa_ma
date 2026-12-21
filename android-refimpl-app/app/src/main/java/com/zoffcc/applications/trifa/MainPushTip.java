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

import android.preference.PreferenceManager;

/**
 * The yellow push tip at the top of the main list: "Set up push to get
 * messages while the app sleeps". It shows while push is not set up.
 * A tap on the text opens the setup dialog (in MainActivity). The X hides the
 * tip for good, saved in the settings, also when push was never set up.
 */
final class MainPushTip
{
    // the setting that remembers that the tip was closed with its X
    static final String PREF_KEY_HIDE_PUSH_TIP = "hide_setup_push_tip";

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

            final boolean show = (!MainActivity.PREF__hide_setup_push_tip) &&
                                 (TRIFAGlobals.global_notification_token == null);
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
                        hide_for_good(a, tip);
                    }
                });
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static void hide_for_good(final Activity a, final View tip)
    {
        try
        {
            MainActivity.PREF__hide_setup_push_tip = true;
            PreferenceManager.getDefaultSharedPreferences(a).edit().putBoolean(PREF_KEY_HIDE_PUSH_TIP, true).apply();
            tip.setVisibility(View.GONE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
