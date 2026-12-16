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
import android.content.DialogInterface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

/**
 * Owns the views of the selection mode of the main list and keeps them
 * in sync with MainListSelection. Create it once in MainActivity.onCreate
 * after setContentView().
 */
final class MainListSelectionBars implements MainListSelection.Listener
{
    // height of the bottom bar in dp (the same value as in activity_main.xml),
    // the list gets this much bottom margin so the bar does not cover rows
    private static final int BOTTOM_BAR_HEIGHT_DP = 72;

    private final Activity activity;
    private final View top_bar;
    private final TextView count_text;
    private final View more_button;
    private final View bottom_bar;
    private final View messages_only_button;
    private final View list_container;

    MainListSelectionBars(Activity activity)
    {
        this.activity = activity;
        this.top_bar = activity.findViewById(R.id.main_select_bar);
        this.count_text = activity.findViewById(R.id.main_select_count);
        this.more_button = activity.findViewById(R.id.main_select_more);
        this.bottom_bar = activity.findViewById(R.id.main_select_bottom_bar);
        this.messages_only_button = activity.findViewById(R.id.main_select_btn_msgs);
        this.list_container = activity.findViewById(R.id.drawer_container);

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

        more_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                show_menu_of_single_item(true);
            }
        });

        messages_only_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                confirm_and_delete(true);
            }
        });

        activity.findViewById(R.id.main_select_btn_delete).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                confirm_and_delete(false);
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
            update_bottom_bar();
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

            // the item menu only makes sense for exactly one selected row
            if (MainListSelection.count() == 1)
            {
                more_button.setVisibility(View.VISIBLE);
            }
            else
            {
                more_button.setVisibility(View.GONE);
            }
            top_bar.setVisibility(View.VISIBLE);
        }
        else
        {
            top_bar.setVisibility(View.GONE);
        }
    }

    /**
     * The "more" menu (info, create group, leave, ...) of the one selected
     * row. The row holder builds the menu, we only find the holder.
     * If the row was scrolled out of view, scroll to it and try once more.
     */
    private void show_menu_of_single_item(final boolean may_retry)
    {
        try
        {
            final List<String> keys = MainListSelection.keys();
            if ((keys.size() != 1) || (MainActivity.friend_list_fragment == null)
                || (MainActivity.friend_list_fragment.adapter == null))
            {
                return;
            }

            final int position = MainActivity.friend_list_fragment.adapter.position_of_key(keys.get(0));
            if (position < 0)
            {
                return;
            }

            final RecyclerView list_view = MainActivity.friend_list_fragment.listingsView;
            final RecyclerView.ViewHolder holder = list_view.findViewHolderForAdapterPosition(position);
            if (holder == null)
            {
                if (may_retry)
                {
                    list_view.scrollToPosition(position);
                    more_button.post(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            show_menu_of_single_item(false);
                        }
                    });
                }
                return;
            }

            if (holder instanceof FriendListHolder)
            {
                ((FriendListHolder) holder).show_item_menu(more_button, false);
            }
            else if (holder instanceof ConferenceListHolder)
            {
                ((ConferenceListHolder) holder).show_item_menu(more_button, false);
            }
            else if (holder instanceof GroupListHolder)
            {
                ((GroupListHolder) holder).show_item_menu(more_button, false);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void update_bottom_bar()
    {
        final boolean active = MainListSelection.is_active();

        if (active)
        {
            bottom_bar.setVisibility(View.VISIBLE);
        }
        else
        {
            bottom_bar.setVisibility(View.GONE);
        }

        // groups and conferences have no "messages & files only" action,
        // so the button is hidden (not greyed out) and "Delete" gets the full width
        if (MainListSelection.has_group_or_conference())
        {
            messages_only_button.setVisibility(View.GONE);
        }
        else
        {
            messages_only_button.setVisibility(View.VISIBLE);
        }

        set_list_bottom_margin(active);
    }

    private void set_list_bottom_margin(boolean bar_is_visible)
    {
        int margin_px = 0;
        if (bar_is_visible)
        {
            margin_px = (int) (BOTTOM_BAR_HEIGHT_DP * activity.getResources().getDisplayMetrics().density);
        }

        final ViewGroup.LayoutParams lp = list_container.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams)
        {
            ((ViewGroup.MarginLayoutParams) lp).bottomMargin = margin_px;
            list_container.setLayoutParams(lp);
        }
    }

    /**
     * Ask once for all selected rows, then run the delete action.
     */
    private void confirm_and_delete(final boolean messages_and_files_only)
    {
        final int count = MainListSelection.count();
        if (count < 1)
        {
            return;
        }

        final String message;
        if (messages_and_files_only)
        {
            message = activity.getResources().getQuantityString(R.plurals.main_select_confirm_delete_msgs, count, count);
        }
        else
        {
            message = activity.getResources().getQuantityString(R.plurals.main_select_confirm_delete, count, count);
        }

        final AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setMessage(message);
        builder.setNegativeButton(R.string.main_select_confirm_cancel, null);
        builder.setPositiveButton(R.string.main_select_confirm_yes, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                MainListDelete.run_for_selection(messages_and_files_only);
            }
        });
        builder.create().show();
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
