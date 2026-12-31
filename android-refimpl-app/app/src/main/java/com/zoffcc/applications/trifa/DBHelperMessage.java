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
 * All database queries on the table(s) Message (messages of the 1:1 chats), in one place.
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
final class DBHelperMessage
{
    // the first row of a result
    private static final int FIRST_ROW = 0;

    private DBHelperMessage()
    {
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and direction = ? and msg_idv3_hash = ?
     * returns: the number of matching rows.
     */
    static int __db__count_messages_by_friend_direction_and_v3_hash(
            final String tox_friendpubkey,
            final int direction,
            final String msg_idv3_hash)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                msg_idv3_hashEq(msg_idv3_hash).
                count();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ?
     * returns: the number of matching rows.
     */
    static int __db__count_messages_by_friend_pubkey(final String tox_friendpubkey)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                count();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and is_new = ?
     * returns: the number of matching rows.
     */
    static int __db__count_messages_by_friend_pubkey_and_is_new(final String tox_friendpubkey, final boolean is_new)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                is_newEq(is_new).
                count();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and msg_id_hash = ?
     * returns: the number of matching rows.
     */
    static int __db__count_messages_by_friend_pubkey_and_msg_id_hash(
            final String tox_friendpubkey,
            final String msg_id_hash)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                msg_id_hashEq(msg_id_hash).
                count();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and TRIFA_MESSAGE_TYPE = ?
     * order by sent_timestamp asc, sent_timestamp_ms asc
     * returns: the number of matching rows.
     */
    static int __db__count_messages_by_friend_pubkey_and_msg_type_sorted(
            final String tox_friendpubkey,
            final int TRIFA_MESSAGE_TYPE)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                TRIFA_MESSAGE_TYPEEq(TRIFA_MESSAGE_TYPE).
                orderBySent_timestampAsc().
                orderBySent_timestamp_msAsc().
                count();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and text like ?
     * order by sent_timestamp asc, sent_timestamp_ms asc
     * returns: the number of matching rows.
     */
    static int __db__count_messages_by_friend_pubkey_and_text_like_sorted(
            final String tox_friendpubkey,
            final String text_like)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                orderBySent_timestampAsc().
                orderBySent_timestamp_msAsc().
                textLike(text_like).
                count();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ?
     * order by sent_timestamp asc, sent_timestamp_ms asc
     * returns: the number of matching rows.
     */
    static int __db__count_messages_by_friend_pubkey_sorted(final String tox_friendpubkey)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                orderBySent_timestampAsc().
                orderBySent_timestamp_msAsc().
                count();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and direction = ? and msg_id_hash = ? and TRIFA_MESSAGE_TYPE = ?
     * returns: all matching rows.
     */
    static java.util.List<com.zoffcc.applications.sorm.Message> __db__list_messages_by_friend_direction_hash_and_type(
            final String tox_friendpubkey,
            final int direction,
            final String msg_id_hash,
            final int trifa_message_type)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                msg_id_hashEq(msg_id_hash).
                TRIFA_MESSAGE_TYPEEq(trifa_message_type).
                toList();
    }

    /**
     * update Message
     * set text = ?
     * where id = ?
     */
    static void __db__set_message_text_by_id(final long id, final String text)
    {
        orma.updateMessage().
                idEq(id).
                text(text).
                execute();
    }

    /**
     * delete from Message
     * returns: nothing. deletes ALL rows of the table.
     */
    static void __db__delete_messages()
    {
        orma.deleteFromMessage().
                execute();
    }

    /**
     * delete from Message
     * where tox_friendpubkey = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_messages_by_friend_pubkey(final String tox_friendpubkey)
    {
        orma.deleteFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                execute();
    }

    /**
     * select from Message
     * where filedb_id = ? and direction = ? and tox_friendpubkey = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Message __db__get_message_by_filedb_id_direction_and_friend_row(
            final long filedb_id,
            final int direction,
            final String tox_friendpubkey)
    {
        return orma.selectFromMessage().
                filedb_idEq(filedb_id).
                directionEq(direction).
                tox_friendpubkeyEq(tox_friendpubkey).
                get(FIRST_ROW);
    }

    /**
     * select from Message
     * where filetransfer_id = ? and tox_friendpubkey = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Message __db__get_message_by_filetransfer_id_and_friend_pubkey_row(
            final long filetransfer_id,
            final String tox_friendpubkey)
    {
        return orma.selectFromMessage().
                filetransfer_idEq(filetransfer_id).
                tox_friendpubkeyEq(tox_friendpubkey).
                get(FIRST_ROW);
    }

    /**
     * select from Message
     * where filetransfer_id = ? and tox_friendpubkey = ?
     * order by id desc
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Message __db__get_message_by_filetransfer_id_and_friend_sorted_row(
            final long filetransfer_id,
            final String tox_friendpubkey)
    {
        return orma.selectFromMessage().
                filetransfer_idEq(filetransfer_id).
                tox_friendpubkeyEq(tox_friendpubkey).
                orderByIdDesc().
                get(FIRST_ROW);
    }

    /**
     * select from Message
     * where filetransfer_id = ?
     * order by id desc
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Message __db__get_message_by_filetransfer_id_sorted_row(
            final long filetransfer_id)
    {
        return orma.selectFromMessage().
                filetransfer_idEq(filetransfer_id).
                orderByIdDesc().
                get(FIRST_ROW);
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and sent_timestamp between ? and ? and direction = ?
     * order by sent_timestamp asc
     * limit ?
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Message __db__get_message_by_friend_ts_between_direction_limited(
            final String tox_friendpubkey,
            final long sent_timestamp_from,
            final long sent_timestamp_to,
            final int direction,
            final int rowcount)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                sent_timestampBetween(sent_timestamp_from, sent_timestamp_to).
                directionEq(direction).
                orderBySent_timestampAsc().
                limit(rowcount).
                toList().
                get(FIRST_ROW);
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and sent_timestamp between ? and ? and direction = ? and sent_push = ?
     * order by sent_timestamp asc
     * limit ?
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Message __db__get_message_by_friend_ts_between_direction_push_limited(
            final String tox_friendpubkey,
            final long sent_timestamp_from,
            final long sent_timestamp_to,
            final int direction,
            final int sent_push,
            final int rowcount)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                sent_timestampBetween(sent_timestamp_from, sent_timestamp_to).
                directionEq(direction).
                sent_pushEq(sent_push).
                orderBySent_timestampAsc().
                limit(rowcount).
                toList().
                get(FIRST_ROW);
    }

    /**
     * select from Message
     * where id = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Message __db__get_message_by_id_row(final long id)
    {
        return orma.selectFromMessage().
                idEq(id).
                get(FIRST_ROW);
    }

    /**
     * select from Message
     * where id = ?
     * order by id desc
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Message __db__get_message_by_id_sorted_row(final long id)
    {
        return orma.selectFromMessage().
                idEq(id).
                orderByIdDesc().
                get(FIRST_ROW);
    }

    /**
     * select from Message
     * where msg_idv3_hash = ? and tox_friendpubkey = ? and direction = ? and read = ?
     * order by id desc
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Message __db__get_message_by_v3_hash_friend_direction_read_sorted(
            final String msg_idv3_hash,
            final String tox_friendpubkey,
            final int direction,
            final boolean read)
    {
        return orma.selectFromMessage().
                msg_idv3_hashEq(msg_idv3_hash).
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                readEq(read).
                orderByIdDesc().
                toList().
                get(FIRST_ROW);
    }

    /**
     * inserts the row into Message.
     * returns: the row id of the new row.
     */
    static long __db__insert_message(final com.zoffcc.applications.sorm.Message message_row)
    {
        return orma.insertIntoMessage(message_row);
    }

    /**
     * select from Message
     * where filetransfer_id = ? and tox_friendpubkey = ?
     * order by id desc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.Message> __db__list_messages_by_filetransfer_id_and_friend_sorted(
            final long filetransfer_id,
            final String tox_friendpubkey)
    {
        return orma.selectFromMessage().
                filetransfer_idEq(filetransfer_id).
                tox_friendpubkeyEq(tox_friendpubkey).
                orderByIdDesc().
                toList();
    }

    /**
     * select from Message
     * where filetransfer_id = ?
     * order by id desc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.Message> __db__list_messages_by_filetransfer_id_sorted(
            final long filetransfer_id)
    {
        return orma.selectFromMessage().
                filetransfer_idEq(filetransfer_id).
                orderByIdDesc().
                toList();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and TRIFA_MESSAGE_TYPE = ?
     * order by sent_timestamp asc, sent_timestamp_ms asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.Message> __db__list_messages_by_friend_pubkey_and_msg_type_sorted(
            final String tox_friendpubkey,
            final int TRIFA_MESSAGE_TYPE)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                TRIFA_MESSAGE_TYPEEq(TRIFA_MESSAGE_TYPE).
                orderBySent_timestampAsc().
                orderBySent_timestamp_msAsc().
                toList();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and text like ?
     * order by sent_timestamp asc, sent_timestamp_ms asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.Message> __db__list_messages_by_friend_pubkey_and_text_like_sorted(
            final String tox_friendpubkey,
            final String text_like)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                orderBySent_timestampAsc().
                orderBySent_timestamp_msAsc().
                textLike(text_like).
                toList();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ?
     * order by sent_timestamp asc, sent_timestamp_ms asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.Message> __db__list_messages_by_friend_pubkey_sorted(
            final String tox_friendpubkey)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                orderBySent_timestampAsc().
                orderBySent_timestamp_msAsc().
                toList();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ?
     * order by sent_timestamp desc, sent_timestamp_ms desc, id desc
     * (id: messages with the same time stay in the order in which they came)
     * limit ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.Message> __db__list_messages_by_friend_pubkey_sorted_limited(
            final String tox_friendpubkey,
            final int rowcount)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                orderBySent_timestampDesc().
                orderBySent_timestamp_msDesc().
                orderByIdDesc().
                limit(rowcount).
                toList();
    }

    /**
     * select from Message
     * where tox_friendpubkey = ? and TRIFA_MESSAGE_TYPE = ? and state = ? and filedb_id != ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.Message> __db__list_messages_by_friend_type_state_filedb_not(
            final String tox_friendpubkey,
            final int TRIFA_MESSAGE_TYPE,
            final int state,
            final long filedb_id_not)
    {
        return orma.selectFromMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                TRIFA_MESSAGE_TYPEEq(TRIFA_MESSAGE_TYPE).
                stateEq(state).
                filedb_idNotEq(filedb_id_not).
                toList();
    }

    /**
     * select from Message
     * where msg_id_hash = ? and tox_friendpubkey = ? and direction = ? and read = ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.Message> __db__list_messages_by_hash_friend_direction_and_read(
            final String msg_id_hash,
            final String tox_friendpubkey,
            final int direction,
            final boolean read)
    {
        return orma.selectFromMessage().
                msg_id_hashEq(msg_id_hash).
                tox_friendpubkeyEq(tox_friendpubkey).
                directionEq(direction).
                readEq(read).
                toList();
    }

    /**
     * update Message
     * set filedb_id
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_filedb_id_by_id(final long id, final long new_filedb_id)
    {
        orma.updateMessage().
                idEq(id).
                filedb_id(new_filedb_id).
                execute();
    }

    /**
     * update Message
     * set filename_fullpath
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_filename_fullpath_by_id(final long id, final String new_filename_fullpath)
    {
        orma.updateMessage().
                idEq(id).
                filename_fullpath(new_filename_fullpath).
                execute();
    }

    /**
     * update Message
     * set filetransfer_id
     * where filetransfer_id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_filetransfer_id_by_filetransfer_id(
            final long filetransfer_id,
            final long new_filetransfer_id)
    {
        orma.updateMessage().
                filetransfer_idEq(filetransfer_id).
                filetransfer_id(new_filetransfer_id).
                execute();
    }

    /**
     * update Message
     * set filetransfer_kind
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_filetransfer_kind_by_id(final long id, final int new_filetransfer_kind)
    {
        orma.updateMessage().
                idEq(id).
                filetransfer_kind(new_filetransfer_kind).
                execute();
    }

    /**
     * update Message
     * set ft_accepted
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_ft_accepted_by_id(final long id, final boolean new_ft_accepted)
    {
        orma.updateMessage().
                idEq(id).
                ft_accepted(new_ft_accepted).
                execute();
    }

    /**
     * update Message
     * set ft_outgoing_queued
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_ft_outgoing_queued_by_id(final long id, final boolean new_ft_outgoing_queued)
    {
        orma.updateMessage().
                idEq(id).
                ft_outgoing_queued(new_ft_outgoing_queued).
                execute();
    }

    /**
     * update Message
     * set ft_outgoing_started
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_ft_outgoing_started_by_id(final long id, final boolean new_ft_outgoing_started)
    {
        orma.updateMessage().
                idEq(id).
                ft_outgoing_started(new_ft_outgoing_started).
                execute();
    }

    /**
     * update Message
     * set message_id
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_id_by_id(final long id, final long new_message_id)
    {
        orma.updateMessage().
                idEq(id).
                message_id(new_message_id).
                execute();
    }

    /**
     * update Message
     * set is_new
     * where tox_friendpubkey = ? and is_new = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_is_new_by_friend_pubkey_and_is_new(
            final String tox_friendpubkey,
            final boolean is_new,
            final boolean new_is_new)
    {
        orma.updateMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                is_newEq(is_new).
                is_new(new_is_new).
                execute();
    }

    /**
     * update Message
     * set is_new
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_is_new_by_id(final long id, final boolean new_is_new)
    {
        orma.updateMessage().
                idEq(id).
                is_new(new_is_new).
                execute();
    }

    /**
     * update Message
     * set msg_at_relay
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_msg_at_relay_by_id(final long id, final boolean new_msg_at_relay)
    {
        orma.updateMessage().
                idEq(id).
                msg_at_relay(new_msg_at_relay).
                execute();
    }

    /**
     * update Message
     * set read, raw_msgv2_bytes, rcvd_timestamp
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_read_and_rcvd_by_id(
            final long id,
            final boolean new_read,
            final String new_raw_msgv2_bytes,
            final long new_rcvd_timestamp)
    {
        orma.updateMessage().
                idEq(id).
                read(new_read).
                raw_msgv2_bytes(new_raw_msgv2_bytes).
                rcvd_timestamp(new_rcvd_timestamp).
                execute();
    }

    /**
     * update Message
     * set resend_count
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_resend_count_by_id(final long id, final int new_resend_count)
    {
        orma.updateMessage().
                idEq(id).
                resend_count(new_resend_count).
                execute();
    }

    /**
     * update Message
     * set sent_push
     * where tox_friendpubkey = ? and id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_sent_push_by_friend_pubkey_and_id(
            final String tox_friendpubkey,
            final long id,
            final int new_sent_push)
    {
        orma.updateMessage().
                tox_friendpubkeyEq(tox_friendpubkey).
                idEq(id).
                sent_push(new_sent_push).
                execute();
    }

    /**
     * update Message
     * set state
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_state_by_id(final long id, final int new_state)
    {
        orma.updateMessage().
                idEq(id).
                state(new_state).
                execute();
    }

    /**
     * update Message
     * set text, sent_timestamp, msg_version, filename_fullpath, raw_msgv2_bytes, msg_id_hash
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_message_text_and_v2_fields_by_id(
            final long id,
            final String new_text,
            final long new_sent_timestamp,
            final int new_msg_version,
            final String new_filename_fullpath,
            final String new_raw_msgv2_bytes,
            final String new_msg_id_hash)
    {
        orma.updateMessage().
                idEq(id).
                text(new_text).
                sent_timestamp(new_sent_timestamp).
                msg_version(new_msg_version).
                filename_fullpath(new_filename_fullpath).
                raw_msgv2_bytes(new_raw_msgv2_bytes).
                msg_id_hash(new_msg_id_hash).
                execute();
    }
}
