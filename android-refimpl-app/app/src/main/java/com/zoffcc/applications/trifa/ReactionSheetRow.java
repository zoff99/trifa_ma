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
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.zoffcc.applications.sorm.Message;

import java.util.Arrays;

/**
 * The row of emojis in the sheet that opens when you tap a message, and in the small bar that
 * opens when you tap the smiley of a message. Our own reaction is marked, a tap on it removes it.
 * It is only there if the app of the friend can use reactions.
 */
final class ReactionSheetRow
{
    private static final String TAG = "trifa.ReactSheetRow";

    // thumbs up, red heart, tears of joy, open mouth, crying, folded hands
    private static final String[] QUICK_EMOJIS = {"\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDE02", "\uD83D\uDE2E", "\uD83D\uDE22", "\uD83D\uDE4F"};

    private final Context context;
    // closes the sheet or the bar after a tap
    private final Runnable close;
    private final Message message;
    private final LinearLayout row;
    private final String own_emoji;

    private ReactionSheetRow(final Context context_, final Runnable close_, final LinearLayout rows,
                             final Message message_)
    {
        context = context_;
        close = close_;
        message = message_;
        row = (LinearLayout) LayoutInflater.from(context).inflate(R.layout.chat_sheet_reactions, rows, false);
        own_emoji = MessageReactionMarks.get(message).own_emoji;
    }

    static void add(final Context context, final BottomSheetDialog dialog, final LinearLayout rows,
                    final Message message)
    {
        try
        {
            if (HelperMessageReaction.can_react_to_message(message.id))
            {
                final Runnable close = new Runnable()
                {
                    @Override
                    public void run()
                    {
                        dialog.dismiss();
                    }
                };
                final ReactionSheetRow reactions = new ReactionSheetRow(context, close, rows, message);
                reactions.fill();
                rows.addView(reactions.row);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "add:EE:" + e.getMessage());
        }
    }

    /** @return the row for the small bar, or null if the user can not react to this message now */
    static View make_for_bar(final Context context, final Runnable close, final Message message)
    {
        if (!HelperMessageReaction.can_react_to_message(message.id))
        {
            return null;
        }
        final ReactionSheetRow reactions = new ReactionSheetRow(context, close, null, message);
        reactions.fill();
        return reactions.row;
    }

    private void fill()
    {
        if ((!own_emoji.isEmpty()) && (!Arrays.asList(QUICK_EMOJIS).contains(own_emoji)))
        {
            // it was selected from all emojis, so it is not in the list
            add_emoji(own_emoji);
        }
        for (String emoji : QUICK_EMOJIS)
        {
            add_emoji(emoji);
        }
        add_more_button();
    }

    private void add_emoji(final String emoji)
    {
        final boolean is_own = emoji.equals(own_emoji);
        final View item = LayoutInflater.from(context).inflate(R.layout.chat_sheet_reaction, row, false);
        final TextView emoji_view = item.findViewById(R.id.chat_sheet_reaction_emoji);
        emoji_view.setText(emoji);
        if (is_own)
        {
            emoji_view.setBackgroundResource(R.drawable.chat_reaction_selected_bg);
        }
        item.setSelected(is_own);
        item.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                close.run();
                HelperMessageReaction.react_to_message(message.id, is_own ? "" : emoji);
            }
        });
        row.addView(item);
    }

    private void add_more_button()
    {
        final View button = LayoutInflater.from(context).inflate(R.layout.chat_sheet_reaction_more, row, false);
        button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                close.run();
                ReactionPicker.show(context, message.id);
            }
        });
        row.addView(button);
    }
}
