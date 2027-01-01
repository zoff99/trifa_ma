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

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Locale;

import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_TYPE_TEXT;
import static com.zoffcc.applications.trifa.ToxVars.TOX_HASH_LENGTH;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MESSAGEV2_ALTER_TYPE_REACTION;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MESSAGEV2_REACTION_MAX_EMOJI_LENGTH;

/**
 * Emoji reactions to msgV2 text messages (MessageV2 "reaction").
 * <p>
 * Everybody has only one reaction for each message, the newest one. They are saved in the table
 * MessageReaction. A removed reaction is saved with an empty emoji, or else an older reaction that
 * comes late would bring it back.
 */
final class HelperMessageReaction
{
    private static final String TAG = "trifa.Hlp.MsgReact";

    private static final int DIRECTION_RECEIVED = 0;
    private static final int DIRECTION_SENT = 1;
    private static final int MS_PER_SEC = 1000;
    // a raw msgV2 starts with: id of the message, seconds (4 bytes), milliseconds (2 bytes)
    private static final int ALTER_TYPE_POSITION = TOX_HASH_LENGTH + 4 + 2;

    // the user can delete a message while a reaction to it comes in
    private static final Object REACTION_LOCK = new Object();

    private HelperMessageReaction()
    {
    }

    /** Edits and reactions are both changes to an older message. Is this one a reaction? */
    static boolean is_reaction(final byte[] raw_message)
    {
        return (raw_message.length > ALTER_TYPE_POSITION) &&
               (raw_message[ALTER_TYPE_POSITION] == TOX_MESSAGEV2_ALTER_TYPE_REACTION);
    }

    /**
     * A friend has reacted to a message, or has removed his reaction.
     *
     * @return true if the friend should get a receipt. false if the reaction could
     * not be saved, then the friend sends it again later
     */
    // FLOW msg-in | in | db | save a reaction of a friend -> MessageReaction
    static boolean receive_reaction(final String friend_pubkey, final byte[] raw_message)
    {
        if (raw_message.length < TOX_HASH_LENGTH)
        {
            // it has no id, so there can not be a receipt for it
            return false;
        }

        try
        {
            final ByteBuffer raw_buffer = ByteBuffer.allocateDirect(raw_message.length);
            raw_buffer.put(raw_message);
            final ByteBuffer alter_id = ByteBuffer.allocateDirect(TOX_HASH_LENGTH);
            final ByteBuffer emoji_buffer = ByteBuffer.allocateDirect(TOX_MESSAGEV2_REACTION_MAX_EMOJI_LENGTH);
            final int emoji_length = MainActivity.tox_messagev2_get_reaction(raw_buffer, raw_message.length, alter_id,
                                                                             emoji_buffer);
            final String emoji = get_emoji(emoji_buffer, emoji_length);
            if (emoji == null)
            {
                // HINT: he still gets a receipt, or else he would send it again forever
                Log.i(TAG, "receive_reaction: this reaction is broken, ignore it");
                return true;
            }

            final MessageReaction reaction = new MessageReaction();
            reaction.tox_friendpubkey = friend_pubkey.toUpperCase(Locale.ROOT);
            reaction.direction = DIRECTION_RECEIVED;
            reaction.message_id_hash = HelperGeneric.bytebuffer_to_hexstring(alter_id, true);
            // HINT: the raw message starts with the id of the reaction
            reaction.msg_id_hash = HelperGeneric.bytesToHex(raw_message, 0, TOX_HASH_LENGTH);
            reaction.ts_sec = MainActivity.tox_messagev2_get_ts_sec(raw_buffer);
            reaction.ts_ms = MainActivity.tox_messagev2_get_ts_ms(raw_buffer);
            reaction.rcvd_timestamp = System.currentTimeMillis();
            reaction.emoji = emoji;

            final boolean is_new;
            synchronized (REACTION_LOCK)
            {
                is_new = save_if_newer(reaction);
            }
            if (is_new)
            {
                show_change(reaction);
            }
            return true;
        }
        catch (Exception e)
        {
            Log.i(TAG, "receive_reaction:EE:" + e.getMessage());
            return false;
        }
    }

    /** @return the emoji, an empty text if the reaction was removed, or null if it is broken */
    private static String get_emoji(final ByteBuffer emoji_buffer, final int emoji_length)
    {
        if ((emoji_length < 0) || (emoji_length > TOX_MESSAGEV2_REACTION_MAX_EMOJI_LENGTH))
        {
            return null;
        }
        if (emoji_length == 0)
        {
            return "";
        }

        final byte[] emoji_bytes = new byte[emoji_length];
        emoji_buffer.rewind();
        emoji_buffer.get(emoji_bytes);
        return ReactionEmoji.from_bytes(emoji_bytes);
    }

    /**
     * Saves a reaction, it replaces the older one of the same person to the same message.
     * The same reaction can also come twice, from the friend and from our relay.
     *
     * @return false if we already have this one or a newer one
     */
    private static boolean save_if_newer(final MessageReaction reaction)
    {
        final MessageReaction last = DBHelperMessageReaction.__db__get_message_reaction_by_friend_direction_and_message(
                reaction.tox_friendpubkey, reaction.direction, reaction.message_id_hash);
        if (last == null)
        {
            DBHelperMessageReaction.__db__insert_message_reaction(reaction);
            return true;
        }
        if (time_of(reaction) <= time_of(last))
        {
            return false;
        }
        DBHelperMessageReaction.__db__replace_message_reaction_by_id(last.id, reaction);
        return true;
    }

    /** The user has deleted a message. HINT: call this after the message is deleted, not before. */
    static void delete_reactions_of_message(final Message message)
    {
        if ((message.msg_id_hash == null) || (message.msg_id_hash.isEmpty()))
        {
            // not a msgV2 message, or it was not sent yet. so there are no reactions
            return;
        }

        synchronized (REACTION_LOCK)
        {
            DBHelperMessageReaction.__db__delete_message_reactions_by_friend_and_message(
                    message.tox_friendpubkey, message.msg_id_hash);
        }
    }

    /** All messages of this friend were deleted. HINT: call this after the messages are deleted, not before. */
    static void delete_reactions_of_friend(final String friend_pubkey)
    {
        synchronized (REACTION_LOCK)
        {
            DBHelperMessageReaction.__db__delete_message_reactions_by_friend_pubkey(friend_pubkey);
        }
    }

    static long time_of(final MessageReaction reaction)
    {
        return (reaction.ts_sec * MS_PER_SEC) + reaction.ts_ms;
    }

    /** Draws the message again. HINT: does nothing if we do not have the message (yet). */
    private static void show_change(final MessageReaction reaction)
    {
        final Message message = find_message(reaction.tox_friendpubkey, reaction.message_id_hash);
        if (message != null)
        {
            HelperMessageEdit.redraw_message(message);
        }
    }

    /** You can react to the messages of both persons. HINT: only text messages have such an id. */
    private static Message find_message(final String friend_pubkey, final String message_id_hash)
    {
        final int[] directions = {DIRECTION_SENT, DIRECTION_RECEIVED};
        for (int direction : directions)
        {
            final List<Message> messages = DBHelperMessage.__db__list_messages_by_friend_direction_hash_and_type(
                    friend_pubkey, direction, message_id_hash, TRIFA_MSG_TYPE_TEXT.value);
            if ((messages != null) && (!messages.isEmpty()))
            {
                return messages.get(0);
            }
        }
        return null;
    }
}
