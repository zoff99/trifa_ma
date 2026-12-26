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

import android.preference.PreferenceManager;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;

/**
 * Hides and shows the search field and the status pills of the main list.
 * The arrow next to the pills hides them. Then only a small line stays,
 * and a tap on that line shows them again.
 * This is saved in the settings, but it is not on the settings screen.
 */
final class MainSearchBar
{
    private static final String TAG = "trifa.MainSearchBar";

    // the setting: its key, and its value when the user never changed it
    static final String PREF_KEY = "main_search_bar_shown";
    static final boolean PREF_DEFAULT = true;

    private MainSearchBar()
    {
    }

    /** Call it once, after the search field of the main list is set up. */
    static void setup(final MainActivity activity)
    {
        try
        {
            activity.findViewById(R.id.main_search_bar_hide).setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    save_and_show(activity, false);
                }
            });
            activity.findViewById(R.id.main_search_bar_show).setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    save_and_show(activity, true);
                }
            });

            show(activity, PreferenceManager.getDefaultSharedPreferences(activity).getBoolean(PREF_KEY, PREF_DEFAULT));
        }
        catch (Exception e)
        {
            Log.i(TAG, "setup:EE:" + e.getMessage());
        }
    }

    private static void save_and_show(final MainActivity activity, final boolean shown)
    {
        try
        {
            PreferenceManager.getDefaultSharedPreferences(activity).edit().putBoolean(PREF_KEY, shown).apply();
            show(activity, shown);
        }
        catch (Exception e)
        {
            Log.i(TAG, "save_and_show:EE:" + e.getMessage());
        }
    }

    private static void show(final MainActivity activity, final boolean shown)
    {
        if (!shown)
        {
            clear_search(activity);
        }

        set_visible(activity.findViewById(R.id.main_search_field), shown);
        set_visible(activity.findViewById(R.id.icon_container), shown);
        set_visible(activity.findViewById(R.id.main_search_bar_show), !shown);

        int push_tip_margin = R.dimen.main_push_tip_margin_top;
        if (!shown)
        {
            push_tip_margin = R.dimen.main_push_tip_margin_top_search_bar_hidden;
        }
        final View push_tip = activity.findViewById(R.id.main_push_tip);
        final ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) push_tip.getLayoutParams();
        params.topMargin = activity.getResources().getDimensionPixelSize(push_tip_margin);
        push_tip.setLayoutParams(params);
    }

    /** A hidden search must not filter the list: nobody could see why chats are missing. */
    private static void clear_search(final MainActivity activity)
    {
        if (MainActivity.main_search_edittext.getText().length() > 0)
        {
            // this also saves the empty search and shows all chats again
            MainActivity.main_search_edittext.setText("");
        }
        activity.set_main_search_open(false, true);
    }

    private static void set_visible(final View view, final boolean visible)
    {
        if (visible)
        {
            view.setVisibility(View.VISIBLE);
        }
        else
        {
            view.setVisibility(View.GONE);
        }
    }
}
