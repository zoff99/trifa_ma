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

import com.zoffcc.applications.sorm.FriendList;
import com.zoffcc.applications.sorm.Message;
import com.zoffcc.applications.sorm.MessageReaction;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;

import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_TYPE_TEXT;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CAPABILITY_MSGV2_REACTION;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_KIND.TOX_FILE_KIND_MESSAGEV2_ALTER;
import static com.zoffcc.applications.trifa.ToxVars.TOX_HASH_LENGTH;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MESSAGEV2_ALTER_TYPE_REACTION;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MESSAGEV2_REACTION_ACTION_REMOVE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MESSAGEV2_REACTION_ACTION_SET;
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
    private static final int MSG_VERSION_V2 = 1;
    private static final int MAX_RESEND_PER_ROUND = 10;
    private static final int MS_PER_SEC = 1000;
    // the receiver is the friend himself, or the relay of the friend
    private static final int TO_FRIEND = 0;
    private static final int TO_RELAY = 1;
    // the action is sent before the emoji
    private static final int ACTION_LENGTH = 1;
    // a raw msgV2 starts with: id of the message, seconds (4 bytes), milliseconds (2 bytes)
    private static final int ALTER_TYPE_POSITION = TOX_HASH_LENGTH + 4 + 2;

    // the user can delete a message while a reaction to it comes in
    private static final Object REACTION_LOCK = new Object();

    // HINT: filled by the UI, emptied by the tox thread
    private static final ConcurrentLinkedQueue<NewReaction> new_reactions = new ConcurrentLinkedQueue<>();

    /** The user wants to react to this message. */
    private static final class NewReaction
    {
        final long message_db_id;
        final String emoji;

        NewReaction(final long message_db_id_, final String emoji_)
        {
            message_db_id = message_db_id_;
            emoji = emoji_;
        }
    }

    private HelperMessageReaction()
    {
    }

    /**
     * Can the user react to this message now? Only to text messages that were sent as msgV2, and
     * only if the friend can use reactions. An older app would take the emoji as the new text of
     * the message.
     */
    static boolean can_react_to_message(final long message_db_id)
    {
        try
        {
            final Message message = DBHelperMessage.__db__get_message_by_id_row(message_db_id);
            return (message.msg_version == MSG_VERSION_V2) &&
                   (message.TRIFA_MESSAGE_TYPE == TRIFA_MSG_TYPE_TEXT.value) &&
                   (message.msg_id_hash != null) && (!message.msg_id_hash.isEmpty()) &&
                   (friend_can_use_reactions(message.tox_friendpubkey));
        }
        catch (Exception e)
        {
            Log.i(TAG, "can_react_to_message:EE:" + e.getMessage());
            return false;
        }
    }

    private static boolean friend_can_use_reactions(final String friend_pubkey)
    {
        final long friend_number = HelperFriend.tox_friend_by_public_key__wrapper(friend_pubkey);
        if (HelperFriend.is_friend_online_real(friend_number) != 0)
        {
            return MainActivity.tox_util_friend_can_reaction_v2(friend_number) == 1;
        }

        // the friend is offline. use what was saved when he was online the last time
        final FriendList friend = HelperFriend.main_get_friend(friend_pubkey);
        return (friend != null) && ((friend.capabilities & TOX_CAPABILITY_MSGV2_REACTION) != 0);
    }

    /**
     * Sets or changes our reaction to a message. Can be called from the UI, the work is done in
     * the tox thread.
     *
     * @param emoji an empty text removes our reaction
     */
    static void react_to_message(final long message_db_id, final String emoji)
    {
        new_reactions.add(new NewReaction(message_db_id, emoji));
    }

    /** HINT: only for the tox thread. It is called very often, almost always there is nothing to do. */
    // FLOW msg-out | out | proc | send the reactions that the user has made
    static void send_new_reactions()
    {
        NewReaction new_reaction = new_reactions.poll();
        while (new_reaction != null)
        {
            try
            {
                use_new_reaction(new_reaction);
            }
            catch (Exception e)
            {
                Log.i(TAG, "send_new_reactions:EE:" + e.getMessage());
            }
            new_reaction = new_reactions.poll();
        }
    }

    private static void use_new_reaction(final NewReaction new_reaction)
    {
        if (!can_react_to_message(new_reaction.message_db_id))
        {
            return;
        }

        final MessageReaction reaction;
        synchronized (REACTION_LOCK)
        {
            final Message message = DBHelperMessage.__db__get_message_by_id_row(new_reaction.message_db_id);
            reaction = make_reaction(message, new_reaction.emoji);
            if ((reaction == null) || (!save_if_newer(reaction)))
            {
                return;
            }
        }
        show_change(reaction);
        send_reaction(reaction);
        HelperMessageEdit.wake_up_friend(reaction.tox_friendpubkey);
    }

    /** @return null if nothing would change, or if it is not possible */
    private static MessageReaction make_reaction(final Message message, final String emoji)
    {
        final MessageReaction last = DBHelperMessageReaction.__db__get_message_reaction_by_friend_direction_and_message(
                message.tox_friendpubkey, DIRECTION_SENT, message.msg_id_hash);
        final String last_emoji = (last == null) ? "" : last.emoji;
        if (emoji.equals(last_emoji))
        {
            return null;
        }

        // HINT: the reaction with the newest time wins. If the clock of this phone was changed,
        //       then the new reaction must still be newer than the last one
        long time_ms = System.currentTimeMillis();
        if (last != null)
        {
            time_ms = Math.max(time_ms, time_of(last) + 1);
        }

        final byte[] emoji_bytes = emoji.getBytes(StandardCharsets.UTF_8);
        int action = TOX_MESSAGEV2_REACTION_ACTION_REMOVE;
        ByteBuffer emoji_buffer = null;
        if (emoji_bytes.length > 0)
        {
            action = TOX_MESSAGEV2_REACTION_ACTION_SET;
            emoji_buffer = ByteBuffer.allocateDirect(emoji_bytes.length);
            emoji_buffer.put(emoji_bytes);
        }

        final ByteBuffer alter_id = HelperGeneric.hexstring_to_bytebuffer(message.msg_id_hash);
        final long raw_size = MainActivity.tox_messagev2_size(ACTION_LENGTH + emoji_bytes.length,
                                                              TOX_FILE_KIND_MESSAGEV2_ALTER.value,
                                                              TOX_MESSAGEV2_ALTER_TYPE_REACTION);
        final ByteBuffer raw_buffer = ByteBuffer.allocateDirect((int) raw_size);
        final ByteBuffer reaction_id = ByteBuffer.allocateDirect(TOX_HASH_LENGTH);
        final long raw_length = MainActivity.tox_messagev2_reaction_wrap(action, emoji_buffer, emoji_bytes.length,
                                                                         alter_id, time_ms / MS_PER_SEC,
                                                                         time_ms % MS_PER_SEC, raw_buffer, reaction_id);
        if (raw_length < 1)
        {
            Log.i(TAG, "make_reaction: error " + raw_length);
            return null;
        }

        final MessageReaction reaction = new MessageReaction();
        reaction.tox_friendpubkey = message.tox_friendpubkey;
        reaction.direction = DIRECTION_SENT;
        reaction.message_id_hash = message.msg_id_hash;
        reaction.msg_id_hash = HelperGeneric.bytebuffer_to_hexstring(reaction_id, true);
        reaction.ts_sec = time_ms / MS_PER_SEC;
        reaction.ts_ms = time_ms % MS_PER_SEC;
        reaction.emoji = emoji;
        reaction.raw_msgv2_bytes = HelperGeneric.bytebuffer_to_hexstring(raw_buffer, true);
        return reaction;
    }

    /**
     * Sends a reaction to the friend, or to his relay if he is offline.
     *
     * @return false if that is not possible now. It is sent again later until we get a receipt
     */
    // FLOW msg-out | out | nat | tox_util_friend_send_reaction_v2
    private static boolean send_reaction(final MessageReaction reaction)
    {
        // HINT: always check the friend, also if it is sent to his relay. The relay can not know
        //       if the app of the friend is too old
        if (!friend_can_use_reactions(reaction.tox_friendpubkey))
        {
            return false;
        }

        int receiver_type = TO_FRIEND;
        long receiver_number = HelperFriend.tox_friend_by_public_key__wrapper(reaction.tox_friendpubkey);
        if (HelperFriend.is_friend_online_real(receiver_number) == 0)
        {
            final String relay_pubkey = HelperRelay.get_relay_for_friend(reaction.tox_friendpubkey);
            if ((reaction.msg_at_relay) || (relay_pubkey == null))
            {
                return false;
            }
            receiver_type = TO_RELAY;
            receiver_number = HelperFriend.tox_friend_by_public_key__wrapper(relay_pubkey);
            // HINT: this is also not 1 if the relay is offline
            if (MainActivity.tox_util_friend_can_correct_message_v2(receiver_number) != 1)
            {
                return false;
            }
        }

        final ByteBuffer raw_buffer = HelperGeneric.hexstring_to_bytebuffer(reaction.raw_msgv2_bytes);
        if (raw_buffer == null)
        {
            return false;
        }
        return MainActivity.tox_util_friend_send_reaction_v2(receiver_number, receiver_type, raw_buffer,
                                                             raw_buffer.capacity()) == 0;
    }

    /** Sends all reactions without a receipt again, the oldest first. HINT: only for the tox thread. */
    static void resend_reactions()
    {
        try
        {
            final List<MessageReaction> reactions =
                    DBHelperMessageReaction.__db__list_message_reactions_by_direction_and_read_sorted(
                            DIRECTION_SENT, false);
            int sent_count = 0;
            for (MessageReaction reaction : reactions)
            {
                if (send_reaction(reaction))
                {
                    sent_count++;
                }
                if (sent_count >= MAX_RESEND_PER_ROUND)
                {
                    break;
                }
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "resend_reactions:EE:" + e.getMessage());
        }
    }

    /**
     * We got a msgV2 receipt.
     *
     * @param sender_pubkey the friend, or the relay that keeps the reaction for him until he is online
     * @return true if it was for a reaction
     */
    // FLOW receipt-in | in | db | receipt for an own reaction -> MessageReaction
    static boolean receipt_for_reaction(final String sender_pubkey, final String reaction_id_hash)
    {
        try
        {
            final MessageReaction reaction = find_waiting_reaction(sender_pubkey, reaction_id_hash);
            if (reaction != null)
            {
                DBHelperMessageReaction.__db__set_message_reaction_read_by_id_and_hash(reaction.id, reaction_id_hash);
                show_change(reaction);
                return true;
            }

            final FriendList friend = HelperRelay.get_friend_for_relay(sender_pubkey);
            if (friend == null)
            {
                return false;
            }
            final MessageReaction reaction_at_relay = find_waiting_reaction(friend.tox_public_key_string,
                                                                            reaction_id_hash);
            if (reaction_at_relay != null)
            {
                DBHelperMessageReaction.__db__set_message_reaction_at_relay_by_id_and_hash(reaction_at_relay.id,
                                                                                           reaction_id_hash);
                return true;
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "receipt_for_reaction:EE:" + e.getMessage());
        }
        return false;
    }

    private static MessageReaction find_waiting_reaction(final String friend_pubkey, final String reaction_id_hash)
    {
        return DBHelperMessageReaction.__db__get_message_reaction_by_friend_direction_hash_and_read(
                friend_pubkey, DIRECTION_SENT, reaction_id_hash, false);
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
                notify_about_reaction(reaction);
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
        MessageReactionMarks.forget();
    }

    /** All messages of this friend were deleted. HINT: call this after the messages are deleted, not before. */
    static void delete_reactions_of_friend(final String friend_pubkey)
    {
        synchronized (REACTION_LOCK)
        {
            DBHelperMessageReaction.__db__delete_message_reactions_by_friend_pubkey(friend_pubkey);
        }
        MessageReactionMarks.forget();
    }

    static long time_of(final MessageReaction reaction)
    {
        return (reaction.ts_sec * MS_PER_SEC) + reaction.ts_ms;
    }

    /** Draws the message again. HINT: does nothing if we do not have the message (yet). */
    private static void show_change(final MessageReaction reaction)
    {
        MessageReactionMarks.forget();
        final Message message = find_message(reaction.tox_friendpubkey, reaction.message_id_hash);
        if (message != null)
        {
            HelperMessageEdit.redraw_message(message);
        }
    }

    /** Only if the friend has reacted to one of our messages, not if he has removed his reaction. */
    private static void notify_about_reaction(final MessageReaction reaction)
    {
        final Message message = find_message(reaction.tox_friendpubkey, reaction.message_id_hash);
        if ((message != null) && (message.direction == DIRECTION_SENT) && (!reaction.emoji.isEmpty()))
        {
            ReactionNotification.show(message, reaction.emoji);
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
