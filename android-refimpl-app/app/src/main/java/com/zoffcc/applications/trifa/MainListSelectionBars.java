/*
 * Top and bottom bars shown while rows of the main list are selected.
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import android.app.Activity;
import android.view.View;
import android.widget.TextView;

/**
 * Owns the views of the selection mode of the main list and keeps them
 * in sync with MainListSelection. Create it once in MainActivity.onCreate
 * after setContentView().
 */
final class MainListSelectionBars implements MainListSelection.Listener
{
    private final Activity activity;
    private final View top_bar;
    private final TextView count_text;

    MainListSelectionBars(Activity activity)
    {
        this.activity = activity;
        this.top_bar = activity.findViewById(R.id.main_select_bar);
        this.count_text = activity.findViewById(R.id.main_select_count);

        activity.findViewById(R.id.main_select_close).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                MainListSelection.clear();
            }
        });

        activity.findViewById(R.id.main_select_all).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                select_all_visible_rows();
            }
        });

        MainListSelection.set_listener(this);
    }

    @Override
    public void onSelectionChanged()
    {
        try
        {
            update_top_bar();
            redraw_list_rows();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void update_top_bar()
    {
        if (MainListSelection.is_active())
        {
            count_text.setText(activity.getString(R.string.main_select_count, MainListSelection.count()));
            top_bar.setVisibility(View.VISIBLE);
        }
        else
        {
            top_bar.setVisibility(View.GONE);
        }
    }

    private void select_all_visible_rows()
    {
        if ((MainActivity.friend_list_fragment == null) || (MainActivity.friend_list_fragment.adapter == null))
        {
            return;
        }
        MainListSelection.add_all(MainActivity.friend_list_fragment.adapter.visible_item_keys());
    }

    private void redraw_list_rows()
    {
        if ((MainActivity.friend_list_fragment != null) && (MainActivity.friend_list_fragment.adapter != null))
        {
            MainActivity.friend_list_fragment.adapter.refresh_selection_look();
        }
    }
}
