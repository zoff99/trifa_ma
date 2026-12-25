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
 * All database queries on the table(s) FriendList (friends), in one place.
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
final class DBHelperFriend
{
    // the first row of a result
    private static final int FIRST_ROW = 0;

    private DBHelperFriend()
    {
    }

    /**
     * select from FriendList
     * where tox_public_key_string = ?
     * returns: the number of matching rows.
     */
    static int __db__count_friends_by_pubkey(final String tox_public_key_string)
    {
        return orma.selectFromFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                count();
    }

    /**
     * select from FriendList
     * where tox_public_key_string = ? and is_relay = ?
     * returns: the number of matching rows.
     */
    static int __db__count_friends_by_pubkey_and_is_relay(final String tox_public_key_string, final boolean is_relay)
    {
        return orma.selectFromFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                is_relayEq(is_relay).
                count();
    }

    /**
     * delete from FriendList
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_friends()
    {
        orma.deleteFromFriendList().
                execute();
    }

    /**
     * delete from FriendList
     * where tox_public_key_string = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_friends_by_pubkey(final String tox_public_key_string)
    {
        orma.deleteFromFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                execute();
    }

    /**
     * select from FriendList
     * where tox_public_key_string = ?
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.FriendList __db__get_friend_by_pubkey(final String tox_public_key_string)
    {
        return orma.selectFromFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                toList().
                get(FIRST_ROW);
    }

    /**
     * select from FriendList
     * where tox_public_key_string = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.FriendList __db__get_friend_by_pubkey_row(final String tox_public_key_string)
    {
        return orma.selectFromFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                get(FIRST_ROW);
    }

    /**
     * inserts the row into FriendList.
     * returns: the row id of the new row.
     */
    static long __db__insert_friend(final com.zoffcc.applications.sorm.FriendList friend_row)
    {
        return orma.insertIntoFriendList(friend_row);
    }

    /**
     * select from FriendList
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.FriendList> __db__list_friends()
    {
        return orma.selectFromFriendList().
                toList();
    }

    /**
     * select from FriendList
     * where is_relay != ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.FriendList> __db__list_friends_by_is_relay_not(
            final boolean is_relay_not)
    {
        return orma.selectFromFriendList().
                is_relayNotEq(is_relay_not).
                toList();
    }

    /**
     * select from FriendList
     * where tox_public_key_string = ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.FriendList> __db__list_friends_by_pubkey(
            final String tox_public_key_string)
    {
        return orma.selectFromFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                toList();
    }

    /**
     * select from FriendList
     * where is_relay != ? and added_timestamp > ?
     * order by TOX_CONNECTION_on_off desc, notification_silent asc, last_online_timestamp desc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.FriendList> __db__list_friends_by_relay_not_added_gt_sorted(
            final boolean is_relay_not,
            final long added_timestamp_gt)
    {
        return orma.selectFromFriendList().
                is_relayNotEq(is_relay_not).
                added_timestampGt(added_timestamp_gt).
                orderByTOX_CONNECTION_on_offDesc().
                orderByNotification_silentAsc().
                orderByLast_online_timestampDesc().
                toList();
    }

    /**
     * select from FriendList
     * where is_relay != ? and added_timestamp <= ?
     * order by TOX_CONNECTION_on_off desc, notification_silent asc, last_online_timestamp desc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.FriendList> __db__list_friends_by_relay_not_added_le_sorted(
            final boolean is_relay_not,
            final long added_timestamp_le)
    {
        return orma.selectFromFriendList().
                is_relayNotEq(is_relay_not).
                added_timestampLe(added_timestamp_le).
                orderByTOX_CONNECTION_on_offDesc().
                orderByNotification_silentAsc().
                orderByLast_online_timestampDesc().
                toList();
    }

    /**
     * select from FriendList
     * where is_relay != ? and TOX_CONNECTION_real != ?
     * order by pinned desc, last_online_timestamp desc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.FriendList> __db__list_friends_by_relay_not_conn_not_sorted_pin_lastseen(
            final boolean is_relay_not,
            final int TOX_CONNECTION_real_not)
    {
        return orma.selectFromFriendList().
                is_relayNotEq(is_relay_not).
                TOX_CONNECTION_realNotEq(TOX_CONNECTION_real_not).
                orderByPinnedDesc().
                orderByLast_online_timestampDesc().
                toList();
    }

    /**
     * select from FriendList
     * where is_relay != ? and TOX_CONNECTION_real != ?
     * order by pinned desc, TOX_CONNECTION_on_off desc, notification_silent asc, last_online_timestamp desc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.FriendList> __db__list_friends_by_relay_not_conn_not_sorted_pin_online(
            final boolean is_relay_not,
            final int TOX_CONNECTION_real_not)
    {
        return orma.selectFromFriendList().
                is_relayNotEq(is_relay_not).
                TOX_CONNECTION_realNotEq(TOX_CONNECTION_real_not).
                orderByPinnedDesc().
                orderByTOX_CONNECTION_on_offDesc().
                orderByNotification_silentAsc().
                orderByLast_online_timestampDesc().
                toList();
    }

    /**
     * select from FriendList
     * where is_relay != ?
     * order by TOX_CONNECTION_on_off desc, notification_silent asc, last_online_timestamp desc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.FriendList> __db__list_friends_by_relay_not_sorted_online_silent(
            final boolean is_relay_not)
    {
        return orma.selectFromFriendList().
                is_relayNotEq(is_relay_not).
                orderByTOX_CONNECTION_on_offDesc().
                orderByNotification_silentAsc().
                orderByLast_online_timestampDesc().
                toList();
    }

    /**
     * select from FriendList
     * where is_relay != ?
     * order by pinned desc, TOX_CONNECTION_on_off desc, notification_silent asc, last_online_timestamp desc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.FriendList> __db__list_friends_by_relay_not_sorted_pin_online_silent(
            final boolean is_relay_not)
    {
        return orma.selectFromFriendList().
                is_relayNotEq(is_relay_not).
                orderByPinnedDesc().
                orderByTOX_CONNECTION_on_offDesc().
                orderByNotification_silentAsc().
                orderByLast_online_timestampDesc().
                toList();
    }

    /**
     * update FriendList
     * set alias_name
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_alias_name_by_pubkey(final String tox_public_key_string, final String new_alias_name)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                alias_name(new_alias_name).
                execute();
    }

    /**
     * update FriendList
     * set avatar_pathname, avatar_filename, avatar_ftid_hex, avatar_update, avatar_update_timestamp
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_avatar_all_by_pubkey(
            final String tox_public_key_string,
            final String new_avatar_pathname,
            final String new_avatar_filename,
            final String new_avatar_ftid_hex,
            final boolean new_avatar_update,
            final long new_avatar_update_timestamp)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                avatar_pathname(new_avatar_pathname).
                avatar_filename(new_avatar_filename).
                avatar_ftid_hex(new_avatar_ftid_hex).
                avatar_update(new_avatar_update).
                avatar_update_timestamp(new_avatar_update_timestamp).
                execute();
    }

    /**
     * update FriendList
     * set avatar_pathname
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_avatar_pathname_by_pubkey(
            final String tox_public_key_string,
            final String new_avatar_pathname)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                avatar_pathname(new_avatar_pathname).
                execute();
    }

    /**
     * update FriendList
     * set avatar_update, avatar_update_timestamp
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_avatar_update_by_pubkey(
            final String tox_public_key_string,
            final boolean new_avatar_update,
            final long new_avatar_update_timestamp)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                avatar_update(new_avatar_update).
                avatar_update_timestamp(new_avatar_update_timestamp).
                execute();
    }

    /**
     * update FriendList
     * set capabilities
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_capabilities_by_pubkey(final String tox_public_key_string, final long new_capabilities)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                capabilities(new_capabilities).
                execute();
    }

    /**
     * update FriendList
     * set TOX_CONNECTION
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_connection(final int new_TOX_CONNECTION)
    {
        orma.updateFriendList().
                TOX_CONNECTION(new_TOX_CONNECTION).
                execute();
    }

    /**
     * update FriendList
     * set TOX_CONNECTION, TOX_CONNECTION_on_off
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_connection_and_connection_on_off_by_pubkey(
            final String tox_public_key_string,
            final int new_TOX_CONNECTION,
            final int new_TOX_CONNECTION_on_off)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                TOX_CONNECTION(new_TOX_CONNECTION).
                TOX_CONNECTION_on_off(new_TOX_CONNECTION_on_off).
                execute();
    }

    /**
     * update FriendList
     * set TOX_CONNECTION_on_off
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_connection_on_off(final int new_TOX_CONNECTION_on_off)
    {
        orma.updateFriendList().
                TOX_CONNECTION_on_off(new_TOX_CONNECTION_on_off).
                execute();
    }

    /**
     * update FriendList
     * set TOX_CONNECTION_on_off_real
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_connection_on_off_real(final int new_TOX_CONNECTION_on_off_real)
    {
        orma.updateFriendList().
                TOX_CONNECTION_on_off_real(new_TOX_CONNECTION_on_off_real).
                execute();
    }

    /**
     * update FriendList
     * set TOX_CONNECTION_real
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_connection_real(final int new_TOX_CONNECTION_real)
    {
        orma.updateFriendList().
                TOX_CONNECTION_real(new_TOX_CONNECTION_real).
                execute();
    }

    /**
     * update FriendList
     * set TOX_CONNECTION_real, TOX_CONNECTION_on_off_real
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_connection_real_by_pubkey(
            final String tox_public_key_string,
            final int new_TOX_CONNECTION_real,
            final int new_TOX_CONNECTION_on_off_real)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                TOX_CONNECTION_real(new_TOX_CONNECTION_real).
                TOX_CONNECTION_on_off_real(new_TOX_CONNECTION_on_off_real).
                execute();
    }

    /**
     * update FriendList
     * set ip_addr_str
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_ip_addr_str_by_pubkey(final String tox_public_key_string, final String new_ip_addr_str)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                ip_addr_str(new_ip_addr_str).
                execute();
    }

    /**
     * update FriendList
     * set is_relay
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_is_relay_by_pubkey(final String tox_public_key_string, final boolean new_is_relay)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                is_relay(new_is_relay).
                execute();
    }

    /**
     * update FriendList
     * set last_online_timestamp
     * where last_online_timestamp = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_last_online_by_last_online(
            final long last_online_timestamp,
            final long new_last_online_timestamp)
    {
        orma.updateFriendList().
                last_online_timestampEq(last_online_timestamp).
                last_online_timestamp(new_last_online_timestamp).
                execute();
    }

    /**
     * update FriendList
     * set last_online_timestamp_real
     * where last_online_timestamp_real = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_last_online_real_by_last_online_real(
            final long last_online_timestamp_real,
            final long new_last_online_timestamp_real)
    {
        orma.updateFriendList().
                last_online_timestamp_realEq(last_online_timestamp_real).
                last_online_timestamp_real(new_last_online_timestamp_real).
                execute();
    }

    /**
     * update FriendList
     * set last_online_timestamp
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_last_online_timestamp_by_pubkey(
            final String tox_public_key_string,
            final long new_last_online_timestamp)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                last_online_timestamp(new_last_online_timestamp).
                execute();
    }

    /**
     * update FriendList
     * set last_online_timestamp_real
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_last_online_timestamp_real_by_pubkey(
            final String tox_public_key_string,
            final long new_last_online_timestamp_real)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                last_online_timestamp_real(new_last_online_timestamp_real).
                execute();
    }

    /**
     * update FriendList
     * set msgv3_capability
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_msgv3_capability_by_pubkey(
            final String tox_public_key_string,
            final long new_msgv3_capability)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                msgv3_capability(new_msgv3_capability).
                execute();
    }

    /**
     * update FriendList
     * set name
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_name_by_pubkey(final String tox_public_key_string, final String new_name)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                name(new_name).
                execute();
    }

    /**
     * update FriendList
     * set notification_silent
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_notification_silent_by_pubkey(
            final String tox_public_key_string,
            final boolean new_notification_silent)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                notification_silent(new_notification_silent).
                execute();
    }

    /**
     * update FriendList
     * set pinned
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_pinned_by_pubkey(final String tox_public_key_string, final boolean new_pinned)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                pinned(new_pinned).
                execute();
    }

    /**
     * update FriendList
     * set push_url
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_push_url_by_pubkey(final String tox_public_key_string, final String new_push_url)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                push_url(new_push_url).
                execute();
    }

    /**
     * update FriendList
     * set status_message
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_status_message_by_pubkey(
            final String tox_public_key_string,
            final String new_status_message)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                status_message(new_status_message).
                execute();
    }

    /**
     * update FriendList
     * set TOX_USER_STATUS
     * where tox_public_key_string = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_friend_user_status_by_pubkey(
            final String tox_public_key_string,
            final int new_TOX_USER_STATUS)
    {
        orma.updateFriendList().
                tox_public_key_stringEq(tox_public_key_string).
                TOX_USER_STATUS(new_TOX_USER_STATUS).
                execute();
    }
}
