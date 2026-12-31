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

import com.zoffcc.applications.sorm.MessageEdit;

import java.util.List;

import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * All database queries on the table MessageEdit (edits of messages of the 1:1 chats), in one place.
 * <p>
 * The names of the methods follow the same rules as in DBHelperMessage.
 */
final class DBHelperMessageEdit
{
    private DBHelperMessageEdit()
    {
    }

    /**
     * insert into MessageEdit
     */
    static void __db__insert_message_edit(final MessageEdit edit)
    {
        orma.insertIntoMessageEdit(edit);
    }

    /**
     * select from MessageEdit
     * where tox_friendpubkey = ? and direction = ? and msg_id_hash = ?
     * returns: the number of matching rows.
     */
    static int __db__count_message_edits_by_friend_direction_and_hash(
            final String tox_friendpubkey,
            final int direction,
            final String msg_id_hash)
    {
        return orma.selectFromMessageEdit().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                msg_id_hashEq(msg_id_hash).
                count();
    }

    /**
     * select from MessageEdit
     * where tox_friendpubkey = ? and direction = ? and alter_id_hash = ? and msg_id_hash != alter_id_hash
     * returns: the newest edit of a message, or null if it was never edited.
     * HINT: the row with the original text is not an edit
     */
    static MessageEdit __db__get_newest_message_edit_by_friend_direction_and_alter_id(
            final String tox_friendpubkey,
            final int direction,
            final String alter_id_hash)
    {
        final List<MessageEdit> edits = orma.selectFromMessageEdit().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                alter_id_hashEq(alter_id_hash).
                msg_id_hashNotEq(alter_id_hash).
                orderByTs_secDesc().
                orderByTs_msDesc().
                orderByIdDesc().
                limit(1).
                toList();
        if ((edits == null) || (edits.isEmpty()))
        {
            return null;
        }
        return edits.get(0);
    }

    /**
     * select from MessageEdit
     * where tox_friendpubkey = ? and direction = ? and alter_id_hash = ? and msg_id_hash != alter_id_hash
     * returns: at most max_count edits of a message, the newest first.
     * HINT: the row with the original text is not an edit
     */
    static List<MessageEdit> __db__list_newest_message_edits_by_friend_direction_and_alter_id(
            final String tox_friendpubkey,
            final int direction,
            final String alter_id_hash,
            final int max_count)
    {
        return orma.selectFromMessageEdit().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                alter_id_hashEq(alter_id_hash).
                msg_id_hashNotEq(alter_id_hash).
                orderByTs_secDesc().
                orderByTs_msDesc().
                orderByIdDesc().
                limit(max_count).
                toList();
    }

    /**
     * select from MessageEdit
     * where direction = ? and read = ?
     * order by ts_sec, ts_ms
     * returns: all matching rows, the oldest first.
     */
    static List<MessageEdit> __db__list_message_edits_by_direction_and_read_sorted(
            final int direction,
            final boolean read)
    {
        return orma.selectFromMessageEdit().
                directionEq(direction).
                readEq(read).
                orderByTs_secAsc().
                orderByTs_msAsc().
                toList();
    }

    /**
     * select from MessageEdit
     * where tox_friendpubkey = ? and direction = ? and msg_id_hash = ? and read = ?
     * returns: the number of matching rows.
     */
    static int __db__count_message_edits_by_friend_direction_hash_and_read(
            final String tox_friendpubkey,
            final int direction,
            final String msg_id_hash,
            final boolean read)
    {
        return orma.selectFromMessageEdit().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                msg_id_hashEq(msg_id_hash).
                readEq(read).
                count();
    }

    /**
     * select direction, alter_id_hash, msg_id_hash, read, msg_at_relay from MessageEdit
     * where tox_friendpubkey = ?
     * order by ts_sec, ts_ms, id
     * returns: all matching rows, the oldest first. HINT: the other fields (like the text) are not filled
     */
    static List<MessageEdit> __db__list_message_edit_states_by_friend_sorted(final String tox_friendpubkey)
    {
        return orma.selectFromMessageEdit().
                tox_friendpubkeyEq(tox_friendpubkey).
                orderByTs_secAsc().
                orderByTs_msAsc().
                orderByIdAsc().
                toList(new String[]{"direction", "alter_id_hash", "msg_id_hash", "read", "msg_at_relay"});
    }

    /**
     * select from MessageEdit
     * where tox_friendpubkey = ? and direction = ? and msg_id_hash = ?
     * returns: the edit with this id, or null.
     */
    static MessageEdit __db__get_message_edit_by_friend_direction_and_hash(
            final String tox_friendpubkey,
            final int direction,
            final String msg_id_hash)
    {
        final List<MessageEdit> edits = orma.selectFromMessageEdit().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                msg_id_hashEq(msg_id_hash).
                limit(1).
                toList();
        if ((edits == null) || (edits.isEmpty()))
        {
            return null;
        }
        return edits.get(0);
    }

    /**
     * update MessageEdit
     * set read = true, raw_msgv2_bytes = ""
     * where tox_friendpubkey = ? and direction = ? and msg_id_hash = ?
     */
    static void __db__set_message_edit_read_by_friend_direction_and_hash(
            final String tox_friendpubkey,
            final int direction,
            final String msg_id_hash)
    {
        orma.updateMessageEdit().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                msg_id_hashEq(msg_id_hash).
                read(true).
                raw_msgv2_bytes("").
                execute();
    }

    /**
     * update MessageEdit
     * set msg_at_relay = true
     * where tox_friendpubkey = ? and direction = ? and msg_id_hash = ?
     */
    static void __db__set_message_edit_at_relay_by_friend_direction_and_hash(
            final String tox_friendpubkey,
            final int direction,
            final String msg_id_hash)
    {
        orma.updateMessageEdit().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                msg_id_hashEq(msg_id_hash).
                msg_at_relay(true).
                execute();
    }

    /**
     * delete from MessageEdit
     * where tox_friendpubkey = ? and direction = ? and alter_id_hash = ?
     * returns: nothing. deletes all edits and the original text of one message.
     */
    static void __db__delete_message_edits_by_friend_direction_and_alter_id(
            final String tox_friendpubkey,
            final int direction,
            final String alter_id_hash)
    {
        orma.deleteFromMessageEdit().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                alter_id_hashEq(alter_id_hash).
                execute();
    }

    /**
     * delete from MessageEdit
     * where tox_friendpubkey = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_message_edits_by_friend_pubkey(final String tox_friendpubkey)
    {
        orma.deleteFromMessageEdit().
                tox_friendpubkeyEq(tox_friendpubkey).
                execute();
    }

    /**
     * delete from MessageEdit
     * returns: nothing. deletes ALL rows of the table.
     */
    static void __db__delete_message_edits()
    {
        orma.deleteFromMessageEdit().
                execute();
    }
}
