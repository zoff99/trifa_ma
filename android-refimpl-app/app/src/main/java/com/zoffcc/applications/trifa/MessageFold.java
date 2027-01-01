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

import android.content.Context;
import android.util.Log;
import android.view.View;
import android.view.ViewParent;
import android.widget.TextView;

import java.util.Set;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Long messages in the chats are folded, see FoldTextView. The button "Read more" opens a
 * message in the chat, and "Show less" folds it again.
 * <p>
 * Which messages are open is only known while the chat is open, it is not saved.
 */
final class MessageFold
{
    private static final String TAG = "trifa.MessageFold";

    /** The title, the tabs and the message input need about this much of the screen. */
    private static final int CHAT_BARS_HEIGHT_DP = 170;
    /** A folded message is not higher than this part of the message list. */
    private static final float FOLDED_PART_OF_LIST = 0.5f;

    private MessageFold()
    {
    }

    /**
     * Call this for every row of the message list, after its text was set.
     *
     * @param open_messages the ids of all messages that the user has opened in this chat
     */
    static void bind(final View row, final long message_id, final Set<Long> open_messages)
    {
        try
        {
            final View text_view = row.findViewById(R.id.m_text);
            final TextView button = row.findViewById(R.id.chat_fold_button);
            if ((!(text_view instanceof FoldTextView)) || (button == null))
            {
                // not a text message
                return;
            }

            final FoldTextView text = (FoldTextView) text_view;
            show(text, button, open_messages.contains(message_id));
            button.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    open_or_fold(row, text, button, message_id, open_messages);
                }
            });
            button.setOnLongClickListener(new View.OnLongClickListener()
            {
                @Override
                public boolean onLongClick(View v)
                {
                    // the same as a long press on the text: select the message
                    return text.performLongClick();
                }
            });
        }
        catch (Exception e)
        {
            Log.i(TAG, "bind:EE:" + e.getMessage());
        }
    }

    private static void show(final FoldTextView text, final TextView button, final boolean is_open)
    {
        button.setText(is_open ? R.string.chat_fold_less : R.string.chat_fold_more);
        text.set_fold(button, is_open);
    }

    private static void open_or_fold(final View row, final FoldTextView text, final TextView button,
                                     final long message_id, final Set<Long> open_messages)
    {
        try
        {
            final boolean is_open = !open_messages.contains(message_id);
            if (is_open)
            {
                open_messages.add(message_id);
            }
            else
            {
                open_messages.remove(message_id);
            }
            final int bottom = row.getBottom();
            show(text, button, is_open);
            keep_bottom(row, bottom);
        }
        catch (Exception e)
        {
            Log.i(TAG, "open_or_fold:EE:" + e.getMessage());
        }
    }

    /**
     * The end of the message stays where it is, the text opens to the top. So the button stays
     * under the finger, and the next tap folds the message again.
     */
    private static void keep_bottom(final View row, final int bottom)
    {
        final ViewParent parent = row.getParent();
        if (!(parent instanceof RecyclerView))
        {
            return;
        }

        final RecyclerView list = (RecyclerView) parent;
        final int position = list.getChildAdapterPosition(row);
        if ((position == RecyclerView.NO_POSITION) || (!(list.getLayoutManager() instanceof LinearLayoutManager)))
        {
            return;
        }

        // the list can only put the top of a row somewhere, so the new height is needed
        row.measure(View.MeasureSpec.makeMeasureSpec(row.getWidth(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        final int top = bottom - row.getMeasuredHeight() - list.getPaddingTop();
        ((LinearLayoutManager) list.getLayoutManager()).scrollToPositionWithOffset(position, top);
    }

    /**
     * HINT: this uses the height of the screen and not of the list, because the list is lower
     *       while the keyboard is open.
     */
    static int fold_height(final Context context)
    {
        final int screen_height_dp = context.getResources().getConfiguration().screenHeightDp;
        final int list_height_dp = Math.max(screen_height_dp - CHAT_BARS_HEIGHT_DP, 0);
        return ChatUI.dp(context, (int) (list_height_dp * FOLDED_PART_OF_LIST));
    }
}
