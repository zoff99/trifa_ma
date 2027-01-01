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

import android.util.Log;

import com.zoffcc.applications.sorm.Message;
import com.zoffcc.applications.sorm.MessageReaction;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_TYPE_TEXT;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CAPABILITY_MSGV2_REACTION;

/**
 * Tells the message list which messages of a friend have reactions.
 * <p>
 * All reactions of the open chat are loaded once, so that the database is not
 * needed again for every row of the list.
 */
final class MessageReactionMarks
{
    private static final String TAG = "trifa.MsgReactMarks";

    private static final int DIRECTION_SENT = 1;
    private static final int MSG_VERSION_V2 = 1;

    /** The reactions to one message. An empty text means: no reaction. */
    static final class Mark
    {
        String own_emoji = "";
        String friend_emoji = "";
        // the friend does not have our reaction yet
        boolean own_is_waiting = false;

        boolean is_empty()
        {
            return (own_emoji.isEmpty()) && (friend_emoji.isEmpty());
        }
    }

    private static final Mark NO_REACTIONS = new Mark();

    // which friend the marks belong to, null: load them again
    private static String friend_pubkey = null;
    private static boolean friend_can_use_reactions = false;
    private static final Map<String, Mark> marks = new HashMap<>();

    private MessageReactionMarks()
    {
    }

    /** Call this after the reactions, or the capabilities of a friend, have changed in the database. */
    static synchronized void forget()
    {
        friend_pubkey = null;
        marks.clear();
    }

    /** @return never null */
    static synchronized Mark get(final Message message)
    {
        try
        {
            if ((message.msg_id_hash == null) || (message.msg_id_hash.isEmpty()))
            {
                // not a msgV2 message, or it was not sent yet
                return NO_REACTIONS;
            }

            if (!message.tox_friendpubkey.equals(friend_pubkey))
            {
                load(message.tox_friendpubkey);
            }

            final Mark mark = marks.get(message.msg_id_hash);
            return (mark == null) ? NO_REACTIONS : mark;
        }
        catch (Exception e)
        {
            Log.i(TAG, "get:EE:" + e.getMessage());
            return NO_REACTIONS;
        }
    }

    /**
     * Should the message list offer to react to this message? Only if we have not reacted yet.
     * <p>
     * HINT: this is called for every row, so it only uses what is saved in the database. Never call
     *       the JNI code here, the tox thread could wait for this class at the same time. When the
     *       user reacts, then HelperMessageReaction.can_react_to_message() checks it again.
     */
    static synchronized boolean can_add_reaction(final Message message)
    {
        // HINT: get() also loads friend_can_use_reactions
        final boolean has_own_reaction = !get(message).own_emoji.isEmpty();
        return (!has_own_reaction) &&
               (message.msg_version == MSG_VERSION_V2) &&
               (message.TRIFA_MESSAGE_TYPE == TRIFA_MSG_TYPE_TEXT.value) &&
               (message.msg_id_hash != null) && (!message.msg_id_hash.isEmpty()) &&
               (message.tox_friendpubkey.equals(friend_pubkey)) &&
               (friend_can_use_reactions);
    }

    private static void load(final String new_friend_pubkey)
    {
        forget();
        final List<MessageReaction> reactions =
                DBHelperMessageReaction.__db__list_message_reaction_states_by_friend(new_friend_pubkey);
        for (MessageReaction reaction : reactions)
        {
            Mark mark = marks.get(reaction.message_id_hash);
            if (mark == null)
            {
                mark = new Mark();
                marks.put(reaction.message_id_hash, mark);
            }
            if (reaction.direction == DIRECTION_SENT)
            {
                mark.own_emoji = reaction.emoji;
                mark.own_is_waiting = !reaction.read;
            }
            else
            {
                mark.friend_emoji = reaction.emoji;
            }
        }

        final long capabilities = HelperFriend.get_friend_capabilities_from_pubkey(new_friend_pubkey);
        friend_can_use_reactions = (capabilities & TOX_CAPABILITY_MSGV2_REACTION) != 0;
        friend_pubkey = new_friend_pubkey;
    }
}
