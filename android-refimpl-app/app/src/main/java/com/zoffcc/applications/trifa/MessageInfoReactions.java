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
import android.text.SpannableString;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.vanniktech.emoji.EmojiManager;
import com.zoffcc.applications.sorm.Message;
import com.zoffcc.applications.sorm.MessageReaction;

/** The part of the message info sheet with the reactions: who has reacted, and when. */
final class MessageInfoReactions
{
    private static final String TAG = "trifa.MsgInfoReact";

    private static final int DIRECTION_RECEIVED = 0;
    private static final int DIRECTION_SENT = 1;
    private static final int EMOJI_SIZE_SP = 18;

    private MessageInfoReactions()
    {
    }

    static void add(final Context context, final LinearLayout rows, final Message message)
    {
        try
        {
            if (MessageReactionMarks.get(message).is_empty())
            {
                return;
            }

            final View part = LayoutInflater.from(context).inflate(R.layout.chat_sheet_versions, rows, false);
            ((TextView) part.findViewById(R.id.chat_versions_title)).setText(R.string.chat_info_reactions);
            final LinearLayout reaction_rows = part.findViewById(R.id.chat_versions_rows);
            add_row(context, reaction_rows, message, DIRECTION_RECEIVED,
                    HelperFriend.get_friend_name_from_pubkey(message.tox_friendpubkey));
            add_row(context, reaction_rows, message, DIRECTION_SENT, context.getString(R.string.chat_you));
            rows.addView(part);
        }
        catch (Exception e)
        {
            Log.i(TAG, "add:EE:" + e.getMessage());
        }
    }

    private static void add_row(final Context context, final LinearLayout rows, final Message message,
                                final int direction, final String name)
    {
        final MessageReaction reaction = DBHelperMessageReaction.__db__get_message_reaction_by_friend_direction_and_message(
                message.tox_friendpubkey, direction, message.msg_id_hash);
        if ((reaction == null) || (reaction.emoji.isEmpty()))
        {
            return;
        }

        String value = reaction.emoji + "  " +
                       UiFormat.long_date_time_format_or_empty(HelperMessageReaction.time_of(reaction));
        if ((direction == DIRECTION_SENT) && (!reaction.read))
        {
            final int state = reaction.msg_at_relay ? R.string.chat_relayed : R.string.chat_info_via_none;
            value = value + "\n" + context.getString(state);
        }

        // the same emoji pictures as in the chat
        final SpannableString value_with_pictures = new SpannableString(value);
        final float emoji_size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, EMOJI_SIZE_SP,
                                                           context.getResources().getDisplayMetrics());
        EmojiManager.getInstance().replaceWithImages(context, value_with_pictures, emoji_size);
        ChatMessageSheet.add_info_row(context, rows, name, value_with_pictures);
    }
}
