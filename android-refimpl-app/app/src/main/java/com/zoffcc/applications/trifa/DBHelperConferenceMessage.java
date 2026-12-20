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
 * All database queries on the table(s) ConferenceMessage (messages of the conferences), in one place.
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
final class DBHelperConferenceMessage
{
    // the first row of a result
    private static final int FIRST_ROW = 0;

    private DBHelperConferenceMessage()
    {
    }

    /**
     * select from ConferenceMessage
     * where conference_identifier = ? and is_new = ?
     * returns: the number of matching rows.
     */
    static int __db__count_conference_messages_by_conference_id_and_is_new(
            final String conference_identifier,
            final boolean is_new)
    {
        return orma.selectFromConferenceMessage().
                conference_identifierEq(conference_identifier).
                is_newEq(is_new).
                count();
    }

    /**
     * select from ConferenceMessage
     * where conference_identifier = ? and tox_peerpubkey = ?
     * returns: the number of matching rows.
     */
    static int __db__count_conference_messages_by_id_and_peer(
            final String conference_identifier,
            final String tox_peerpubkey)
    {
        return orma.selectFromConferenceMessage().
                conference_identifierEq(conference_identifier).
                tox_peerpubkeyEq(tox_peerpubkey).
                count();
    }

    /**
     * select from ConferenceMessage
     * where conference_identifier = ? and tox_peerpubkey != ?
     * returns: the number of matching rows.
     */
    static int __db__count_conference_messages_by_id_and_peer_not(
            final String conference_identifier,
            final String tox_peerpubkey_not)
    {
        return orma.selectFromConferenceMessage().
                conference_identifierEq(conference_identifier).
                tox_peerpubkeyNotEq(tox_peerpubkey_not).
                count();
    }

    /**
     * delete from ConferenceMessage
     * returns: nothing. deletes ALL rows of the table.
     */
    static void __db__delete_conference_messages()
    {
        orma.deleteFromConferenceMessage().
                execute();
    }

    /**
     * delete from ConferenceMessage
     * where conference_identifier = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_conference_messages_by_conference_id(final String conference_identifier)
    {
        orma.deleteFromConferenceMessage().
                conference_identifierEq(conference_identifier).
                execute();
    }

    /**
     * select from ConferenceMessage
     * where id = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.ConferenceMessage __db__get_conference_message_by_id_row(final long id)
    {
        return orma.selectFromConferenceMessage().
                idEq(id).
                get(FIRST_ROW);
    }

    /**
     * select from ConferenceMessage
     * where id = ?
     * order by id desc
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.ConferenceMessage __db__get_conference_message_by_id_sorted_row(final long id)
    {
        return orma.selectFromConferenceMessage().
                idEq(id).
                orderByIdDesc().
                get(FIRST_ROW);
    }

    /**
     * select from ConferenceMessage
     * where conference_identifier = ? and tox_peerpubkey = ? and message_id_tox = ? and sent_timestamp > ? and sent_timestamp < ?
     * limit ?
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.ConferenceMessage __db__get_conference_message_by_sender_msg_id_ts_window(
            final String conference_identifier,
            final String tox_peerpubkey,
            final String message_id_tox,
            final long sent_timestamp_gt,
            final long sent_timestamp_lt,
            final int rowcount)
    {
        return orma.selectFromConferenceMessage().
                conference_identifierEq(conference_identifier).
                tox_peerpubkeyEq(tox_peerpubkey).
                message_id_toxEq(message_id_tox).
                sent_timestampGt(sent_timestamp_gt).
                sent_timestampLt(sent_timestamp_lt).
                limit(rowcount).
                toList().
                get(FIRST_ROW);
    }

    /**
     * inserts the row into ConferenceMessage.
     * returns: the row id of the new row.
     */
    static long __db__insert_conference_message(
            final com.zoffcc.applications.sorm.ConferenceMessage conferencemessage_row)
    {
        return orma.insertIntoConferenceMessage(conferencemessage_row);
    }

    /**
     * select from ConferenceMessage
     * where conference_identifier = ? and tox_peerpubkey != ?
     * order by sent_timestamp asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.ConferenceMessage> __db__list_conference_messages_by_id_and_peer_not(
            final String conference_identifier,
            final String tox_peerpubkey_not)
    {
        return orma.selectFromConferenceMessage().
                conference_identifierEq(conference_identifier).
                tox_peerpubkeyNotEq(tox_peerpubkey_not).
                orderBySent_timestampAsc().
                toList();
    }

    /**
     * select from ConferenceMessage
     * where conference_identifier = ? and tox_peerpubkey != ? and text like ?
     * order by sent_timestamp asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.ConferenceMessage> __db__list_conference_messages_by_id_peer_not_text_like(
            final String conference_identifier,
            final String tox_peerpubkey_not,
            final String text_like)
    {
        return orma.selectFromConferenceMessage().
                conference_identifierEq(conference_identifier).
                tox_peerpubkeyNotEq(tox_peerpubkey_not).
                orderBySent_timestampAsc().
                textLike(text_like).
                toList();
    }

    /**
     * select from ConferenceMessage
     * where conference_identifier = ? and tox_peerpubkey != ?
     * order by sent_timestamp desc
     * limit ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.ConferenceMessage> __db__list_conference_messages_newest_by_id_and_peer_not(
            final String conference_identifier,
            final String tox_peerpubkey_not,
            final int rowcount)
    {
        return orma.selectFromConferenceMessage().
                conference_identifierEq(conference_identifier).
                tox_peerpubkeyNotEq(tox_peerpubkey_not).
                orderBySent_timestampDesc().
                limit(rowcount).
                toList();
    }

    /**
     * update ConferenceMessage
     * set is_new
     * where conference_identifier = ? and is_new = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_conference_messages_is_new_by_id_and_is_new(
            final String conference_identifier,
            final boolean is_new,
            final boolean new_is_new)
    {
        orma.updateConferenceMessage().
                conference_identifierEq(conference_identifier).
                is_newEq(is_new).
                is_new(new_is_new).
                execute();
    }
}
