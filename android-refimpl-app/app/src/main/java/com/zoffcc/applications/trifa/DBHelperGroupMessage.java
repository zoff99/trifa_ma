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

import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * All database queries on the table(s) GroupMessage (messages of the groups), in one place.
 * <p>
 * Every method name starts with "__db__", so all database access of the app
 * can be found with: grep -rn "__db__"
 * The name says what the query does: get_ (one row), list_ (all rows),
 * count_, insert_, set_ (update) or delete_, then the table and the
 * columns it filters on ("_by_..."). "_sorted" means the query has an
 * "order by", "_limited" a "limit". "_row" means the row is read with
 * a "limit 0,1" query, without "_row" the first row of the full list is used.
 * The javadoc of every method shows the exact query.
 * <p>
 * The methods do exactly what the code at the callers did before: they do NOT
 * catch exceptions. For example a get_ method throws when there is no row,
 * like before, so the try / catch around the callers still works the same way.
 */
final class DBHelperGroupMessage
{
    // the first row of a result
    private static final int FIRST_ROW = 0;

    private DBHelperGroupMessage()
    {
    }

    /**
     * select from GroupMessage
     * where group_identifier = ?
     * returns: the number of matching rows.
     */
    static int __db__count_group_messages_by_group_id(final String group_identifier)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                count();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and is_new = ?
     * returns: the number of matching rows.
     */
    static int __db__count_group_messages_by_group_id_and_is_new(final String group_identifier, final boolean is_new)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                is_newEq(is_new).
                count();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and tox_group_peer_pubkey = ?
     * returns: the number of matching rows.
     */
    static int __db__count_group_messages_by_group_id_and_peer_pubkey(
            final String group_identifier,
            final String tox_group_peer_pubkey)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                count();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and tox_group_peer_pubkey != ?
     * returns: the number of matching rows.
     */
    static int __db__count_group_messages_by_group_id_and_peer_pubkey_not(
            final String group_identifier,
            final String tox_group_peer_pubkey_not)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyNotEq(tox_group_peer_pubkey_not).
                count();
    }

    /**
     * delete from GroupMessage
     * returns: nothing. deletes ALL rows of the table.
     */
    static void __db__delete_group_messages()
    {
        orma.deleteFromGroupMessage().
                execute();
    }

    /**
     * delete from GroupMessage
     * where group_identifier = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_group_messages_by_group_id(final String group_identifier)
    {
        orma.deleteFromGroupMessage().
                group_identifierEq(group_identifier).
                execute();
    }

    /**
     * delete from GroupMessage
     * where group_identifier = ? and tox_group_peer_pubkey = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_group_messages_by_group_id_and_peer_pubkey(
            final String group_identifier,
            final String tox_group_peer_pubkey)
    {
        orma.deleteFromGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                execute();
    }

    /**
     * select from GroupMessage
     * where id = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.GroupMessage __db__get_group_message_by_id_row(final long id)
    {
        return orma.selectFromGroupMessage().
                idEq(id).
                get(FIRST_ROW);
    }

    /**
     * select from GroupMessage
     * where id = ?
     * order by id desc
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.GroupMessage __db__get_group_message_by_id_sorted_row(final long id)
    {
        return orma.selectFromGroupMessage().
                idEq(id).
                orderByIdDesc().
                get(FIRST_ROW);
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and tox_group_peer_pubkey = ? and message_id_tox = ? and text = ?
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.GroupMessage __db__get_group_message_by_sender_msg_id_and_text(
            final String group_identifier,
            final String tox_group_peer_pubkey,
            final String message_id_tox,
            final String text)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                message_id_toxEq(message_id_tox).
                textEq(text).
                toList().
                get(FIRST_ROW);
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and tox_group_peer_pubkey = ? and message_id_tox = ? and sent_timestamp > ? and text = ?
     * limit ?
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.GroupMessage __db__get_group_message_by_sender_msg_id_ts_gt_text(
            final String group_identifier,
            final String tox_group_peer_pubkey,
            final String message_id_tox,
            final long sent_timestamp_gt,
            final String text,
            final int rowcount)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                message_id_toxEq(message_id_tox).
                sent_timestampGt(sent_timestamp_gt).
                textEq(text).
                limit(rowcount).
                toList().
                get(FIRST_ROW);
    }

    /**
     * inserts the row into GroupMessage.
     * returns: the row id of the new row.
     */
    static long __db__insert_group_message(final com.zoffcc.applications.sorm.GroupMessage groupmessage_row)
    {
        return orma.insertIntoGroupMessage(groupmessage_row);
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and TRIFA_MESSAGE_TYPE = ?
     * order by sent_timestamp asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupMessage> __db__list_group_messages_by_group_id_and_msg_type_sorted(
            final String group_identifier,
            final int TRIFA_MESSAGE_TYPE)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                TRIFA_MESSAGE_TYPEEq(TRIFA_MESSAGE_TYPE).
                orderBySent_timestampAsc().
                toList();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and text like ?
     * order by sent_timestamp asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupMessage> __db__list_group_messages_by_group_id_and_text_like_sorted(
            final String group_identifier,
            final String text_like)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                orderBySent_timestampAsc().
                textLike(text_like).
                toList();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ?
     * order by sent_timestamp asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupMessage> __db__list_group_messages_by_group_id_sorted(
            final String group_identifier)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                orderBySent_timestampAsc().
                toList();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ?
     * order by sent_timestamp desc, id desc
     * (id: messages with the same time stay in the order in which they came)
     * limit ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupMessage> __db__list_group_messages_by_group_id_sorted_limited(
            final String group_identifier,
            final int rowcount)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                orderBySent_timestampDesc().
                orderByIdDesc().
                limit(rowcount).
                toList();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and tox_group_peer_pubkey != ?
     * order by sent_timestamp asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupMessage> __db__list_group_messages_by_id_and_peer_not(
            final String group_identifier,
            final String tox_group_peer_pubkey_not)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyNotEq(tox_group_peer_pubkey_not).
                orderBySent_timestampAsc().
                toList();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and direction = ? and TRIFA_MESSAGE_TYPE = ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupMessage> __db__list_group_messages_by_id_direction_and_type(
            final String group_identifier,
            final int direction,
            final int TRIFA_MESSAGE_TYPE)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                directionEq(direction).
                TRIFA_MESSAGE_TYPEEq(TRIFA_MESSAGE_TYPE).
                toList();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and tox_group_peer_pubkey = ? and msg_id_hash = ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupMessage> __db__list_group_messages_by_id_peer_and_msg_id_hash(
            final String group_identifier,
            final String tox_group_peer_pubkey,
            final String msg_id_hash)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                msg_id_hashEq(msg_id_hash).
                toList();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and tox_group_peer_pubkey != ? and text like ?
     * order by sent_timestamp asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupMessage> __db__list_group_messages_by_id_peer_not_text_like(
            final String group_identifier,
            final String tox_group_peer_pubkey_not,
            final String text_like)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyNotEq(tox_group_peer_pubkey_not).
                orderBySent_timestampAsc().
                textLike(text_like).
                toList();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and private_message = ? and tox_group_peer_pubkey != ? and sent_timestamp > ?
     * order by rcvd_timestamp asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupMessage> __db__list_group_messages_by_id_private_peer_not_ts_gt(
            final String group_identifier,
            final int private_message,
            final String tox_group_peer_pubkey_not,
            final long sent_timestamp_gt)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                private_messageEq(private_message).
                tox_group_peer_pubkeyNotEq(tox_group_peer_pubkey_not).
                sent_timestampGt(sent_timestamp_gt).
                orderByRcvd_timestampAsc().
                toList();
    }

    /**
     * select from GroupMessage
     * where group_identifier = ? and tox_group_peer_pubkey != ?
     * order by sent_timestamp desc, id desc
     * (id: messages with the same time stay in the order in which they came)
     * limit ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupMessage> __db__list_group_messages_newest_by_id_and_peer_not(
            final String group_identifier,
            final String tox_group_peer_pubkey_not,
            final int rowcount)
    {
        return orma.selectFromGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyNotEq(tox_group_peer_pubkey_not).
                orderBySent_timestampDesc().
                orderByIdDesc().
                limit(rowcount).
                toList();
    }

    /**
     * update GroupMessage
     * set is_new
     * where group_identifier = ? and is_new = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_message_is_new_by_group_id_and_is_new(
            final String group_identifier,
            final boolean is_new,
            final boolean new_is_new)
    {
        orma.updateGroupMessage().
                group_identifierEq(group_identifier).
                is_newEq(is_new).
                is_new(new_is_new).
                execute();
    }

    /**
     * update GroupMessage
     * set tox_group_peer_role
     * where group_identifier = ? and tox_group_peer_pubkey = ? and tox_group_peer_role = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_message_peer_role_by_group_peer_and_role(final String group_identifier,
                                                                         final String tox_group_peer_pubkey,
                                                                         final int tox_group_peer_role,
                                                                         final int new_tox_group_peer_role)
    {
        orma.updateGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                tox_group_peer_roleEq(tox_group_peer_role).
                tox_group_peer_role(new_tox_group_peer_role).
                execute();
    }

    /**
     * update GroupMessage
     * set sync_confirmations, tox_group_peer_pubkey_syncer_02, tox_group_peer_pubkey_syncer_02_sent_timestamp
     * where group_identifier = ? and tox_group_peer_pubkey = ? and message_id_tox = ? and text = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_message_sync_02_by_sender_msg_id_and_text(
            final String group_identifier,
            final String tox_group_peer_pubkey,
            final String message_id_tox,
            final String text,
            final int new_sync_confirmations,
            final String new_tox_group_peer_pubkey_syncer_02,
            final long new_tox_group_peer_pubkey_syncer_02_sent_timestamp)
    {
        orma.updateGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                message_id_toxEq(message_id_tox).
                textEq(text).
                sync_confirmations(new_sync_confirmations).
                tox_group_peer_pubkey_syncer_02(new_tox_group_peer_pubkey_syncer_02).
                tox_group_peer_pubkey_syncer_02_sent_timestamp(new_tox_group_peer_pubkey_syncer_02_sent_timestamp).
                execute();
    }

    /**
     * update GroupMessage
     * set sync_confirmations, tox_group_peer_pubkey_syncer_03, tox_group_peer_pubkey_syncer_03_sent_timestamp
     * where group_identifier = ? and tox_group_peer_pubkey = ? and message_id_tox = ? and text = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_message_sync_03_by_sender_msg_id_and_text(
            final String group_identifier,
            final String tox_group_peer_pubkey,
            final String message_id_tox,
            final String text,
            final int new_sync_confirmations,
            final String new_tox_group_peer_pubkey_syncer_03,
            final long new_tox_group_peer_pubkey_syncer_03_sent_timestamp)
    {
        orma.updateGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                message_id_toxEq(message_id_tox).
                textEq(text).
                sync_confirmations(new_sync_confirmations).
                tox_group_peer_pubkey_syncer_03(new_tox_group_peer_pubkey_syncer_03).
                tox_group_peer_pubkey_syncer_03_sent_timestamp(new_tox_group_peer_pubkey_syncer_03_sent_timestamp).
                execute();
    }

    /**
     * update GroupMessage
     * set sync_confirmations
     * where group_identifier = ? and tox_group_peer_pubkey = ? and message_id_tox = ? and text = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_message_sync_count_by_sender_msg_id_and_text(
            final String group_identifier,
            final String tox_group_peer_pubkey,
            final String message_id_tox,
            final String text,
            final int new_sync_confirmations)
    {
        orma.updateGroupMessage().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                message_id_toxEq(message_id_tox).
                textEq(text).
                sync_confirmations(new_sync_confirmations).
                execute();
    }
}
