/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2017 - 2026 Zoff <zoff@zoff.cc>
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

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import com.luseen.autolinklibrary.EmojiTextViewLinks;
import com.zoffcc.applications.sorm.GroupMessage;

import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.MainActivity.PREF__messageview_paging;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_PAGING_LOAD_ALL_HASH;

public class GroupMessageListHolder_paging extends RecyclerView.ViewHolder implements View.OnClickListener
{

    // ---- named constants (extracted from inline magic numbers) ----


    private GroupMessage message_;
    private Context context;

    EmojiTextViewLinks textView;
    ViewGroup textView_container;
    ViewGroup layout_message_container;
    boolean is_selected = false;

    public GroupMessageListHolder_paging(View itemView, Context c)
    {
        super(itemView);

        this.context = c;

        textView_container = (ViewGroup) itemView.findViewById(R.id.m_container);
        textView = (EmojiTextViewLinks) itemView.findViewById(R.id.m_text);
        layout_message_container = (ViewGroup) itemView.findViewById(R.id.layout_message_container);
    }

    public void bindMessageList(GroupMessage m)
    {
        message_ = m;
        is_selected = false;
        ChatPagingRow.bind(context, textView, textView_container, layout_message_container, onclick_listener, m.text,
                           m.tox_group_peer_pubkey);
    }

    @Override
    public void onClick(View v)
    {
        do_click();
    }

    private final View.OnClickListener onclick_listener = new View.OnClickListener()
    {
        @Override
        public void onClick(final View v)
        {
            do_click();
        }
    };

    private void do_click()
    {
        try
        {
            if (message_.message_id_tox.equals(MESSAGE_PAGING_LOAD_ALL_HASH))
            {
                // "load all messages" dummy entry: load the full history for this group,
                // stay at the top so the user keeps their place
                GroupMessageListFragment.load_all_messages = true;
                if (MainActivity.group_message_list_fragment != null)
                {
                    MainActivity.group_message_list_fragment.update_all_messages(true, PREF__messageview_paging);
                    MainActivity.group_message_list_fragment.is_at_bottom = false;
                    MainActivity.group_message_list_fragment.listingsView.scrollToPosition(0);
                }
            }
        }
        catch (Exception ignored)
        {
        }
    }
}
