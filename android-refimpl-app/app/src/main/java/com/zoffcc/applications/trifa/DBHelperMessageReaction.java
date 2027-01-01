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

import com.zoffcc.applications.sorm.MessageReaction;

import java.util.List;

import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * All database queries on the table MessageReaction (emoji reactions in the 1:1 chats), in one place.
 * <p>
 * The names of the methods follow the same rules as in DBHelperMessage.
 * HINT: a removed reaction is still in the table, with an empty emoji.
 */
final class DBHelperMessageReaction
{
    private DBHelperMessageReaction()
    {
    }

    /**
     * insert into MessageReaction
     */
    static void __db__insert_message_reaction(final MessageReaction reaction)
    {
        orma.insertIntoMessageReaction(reaction);
    }

    /**
     * update MessageReaction
     * set msg_id_hash, ts_sec, ts_ms, rcvd_timestamp, emoji, raw_msgv2_bytes, read, msg_at_relay
     * where id = ?
     */
    static void __db__replace_message_reaction_by_id(final long id, final MessageReaction reaction)
    {
        orma.updateMessageReaction().
                idEq(id).
                msg_id_hash(reaction.msg_id_hash).
                ts_sec(reaction.ts_sec).
                ts_ms(reaction.ts_ms).
                rcvd_timestamp(reaction.rcvd_timestamp).
                emoji(reaction.emoji).
                raw_msgv2_bytes(reaction.raw_msgv2_bytes).
                read(reaction.read).
                msg_at_relay(reaction.msg_at_relay).
                execute();
    }

    /**
     * select from MessageReaction
     * where tox_friendpubkey = ? and direction = ? and message_id_hash = ?
     * returns: the reaction of one person to this message, or null.
     */
    static MessageReaction __db__get_message_reaction_by_friend_direction_and_message(
            final String tox_friendpubkey,
            final int direction,
            final String message_id_hash)
    {
        return first_or_null(orma.selectFromMessageReaction().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                message_id_hashEq(message_id_hash).
                limit(1).
                toList());
    }

    /**
     * select from MessageReaction
     * where tox_friendpubkey = ? and direction = ? and msg_id_hash = ? and read = ?
     * returns: the reaction with this id, or null.
     */
    static MessageReaction __db__get_message_reaction_by_friend_direction_hash_and_read(
            final String tox_friendpubkey,
            final int direction,
            final String msg_id_hash,
            final boolean read)
    {
        return first_or_null(orma.selectFromMessageReaction().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                msg_id_hashEq(msg_id_hash).
                readEq(read).
                limit(1).
                toList());
    }

    /**
     * select direction, message_id_hash, emoji, read from MessageReaction
     * where tox_friendpubkey = ?
     * returns: all matching rows. HINT: the other fields are not filled
     */
    static List<MessageReaction> __db__list_message_reaction_states_by_friend(final String tox_friendpubkey)
    {
        return orma.selectFromMessageReaction().
                tox_friendpubkeyEq(tox_friendpubkey).
                toList(new String[]{"direction", "message_id_hash", "emoji", "read"});
    }

    /**
     * select from MessageReaction
     * where direction = ? and read = ?
     * order by ts_sec, ts_ms
     * returns: all matching rows, the oldest first.
     */
    static List<MessageReaction> __db__list_message_reactions_by_direction_and_read_sorted(
            final int direction,
            final boolean read)
    {
        return orma.selectFromMessageReaction().
                directionEq(direction).
                readEq(read).
                orderByTs_secAsc().
                orderByTs_msAsc().
                toList();
    }

    /**
     * update MessageReaction
     * set read = true, raw_msgv2_bytes = ""
     * where id = ? and msg_id_hash = ?
     * HINT: if the reaction was changed in the meantime then it has a new msg_id_hash, and is still not read
     */
    static void __db__set_message_reaction_read_by_id_and_hash(final long id, final String msg_id_hash)
    {
        orma.updateMessageReaction().
                idEq(id).
                msg_id_hashEq(msg_id_hash).
                read(true).
                raw_msgv2_bytes("").
                execute();
    }

    /**
     * update MessageReaction
     * set msg_at_relay = true
     * where id = ? and msg_id_hash = ?
     */
    static void __db__set_message_reaction_at_relay_by_id_and_hash(final long id, final String msg_id_hash)
    {
        orma.updateMessageReaction().
                idEq(id).
                msg_id_hashEq(msg_id_hash).
                msg_at_relay(true).
                execute();
    }

    /**
     * delete from MessageReaction
     * where tox_friendpubkey = ? and message_id_hash = ?
     * returns: nothing. deletes the reactions of both persons to one message.
     */
    static void __db__delete_message_reactions_by_friend_and_message(
            final String tox_friendpubkey,
            final String message_id_hash)
    {
        orma.deleteFromMessageReaction().
                tox_friendpubkeyEq(tox_friendpubkey).
                message_id_hashEq(message_id_hash).
                execute();
    }

    /**
     * delete from MessageReaction
     * where tox_friendpubkey = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_message_reactions_by_friend_pubkey(final String tox_friendpubkey)
    {
        orma.deleteFromMessageReaction().
                tox_friendpubkeyEq(tox_friendpubkey).
                execute();
    }

    /**
     * delete from MessageReaction
     * returns: nothing. deletes ALL rows of the table.
     */
    static void __db__delete_message_reactions()
    {
        orma.deleteFromMessageReaction().
                execute();
    }

    private static MessageReaction first_or_null(final List<MessageReaction> reactions)
    {
        if ((reactions == null) || (reactions.isEmpty()))
        {
            return null;
        }
        return reactions.get(0);
    }
}
