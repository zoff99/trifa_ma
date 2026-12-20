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
 * All database queries on the table(s) GroupDB and GroupPeerDB (groups and their peers), in one place.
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
final class DBHelperGroup
{
    // the first row of a result
    private static final int FIRST_ROW = 0;

    private DBHelperGroup()
    {
    }

    /**
     * delete from GroupDB
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_groups()
    {
        orma.deleteFromGroupDB().
                execute();
    }

    /**
     * delete from GroupDB
     * where group_identifier = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_groups_by_group_id(final String group_identifier)
    {
        orma.deleteFromGroupDB().
                group_identifierEq(group_identifier).
                execute();
    }

    /**
     * select from GroupDB
     * where group_identifier = ?
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.GroupDB __db__get_group_by_group_id(final String group_identifier)
    {
        return orma.selectFromGroupDB().
                group_identifierEq(group_identifier).
                toList().
                get(FIRST_ROW);
    }

    /**
     * select from GroupDB
     * where group_identifier = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.GroupDB __db__get_group_by_group_id_row(final String group_identifier)
    {
        return orma.selectFromGroupDB().
                group_identifierEq(group_identifier).
                get(FIRST_ROW);
    }

    /**
     * select from GroupPeerDB
     * where group_identifier = ? and tox_group_peer_pubkey = ?
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.GroupPeerDB __db__get_group_peer_by_group_id_and_peer_pubkey(
            final String group_identifier,
            final String tox_group_peer_pubkey)
    {
        return orma.selectFromGroupPeerDB().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                toList().
                get(FIRST_ROW);
    }

    /**
     * select from GroupPeerDB
     * where group_identifier = ? and tox_group_peer_pubkey = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.GroupPeerDB __db__get_group_peer_by_group_id_and_peer_pubkey_row(
            final String group_identifier,
            final String tox_group_peer_pubkey)
    {
        return orma.selectFromGroupPeerDB().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                get(FIRST_ROW);
    }

    /**
     * inserts the row into GroupDB.
     * returns: the row id of the new row.
     */
    static long __db__insert_group(final com.zoffcc.applications.sorm.GroupDB group_row)
    {
        return orma.insertIntoGroupDB(group_row);
    }

    /**
     * inserts the row into GroupPeerDB.
     * returns: the row id of the new row.
     */
    static long __db__insert_group_peer(final com.zoffcc.applications.sorm.GroupPeerDB grouppeer_row)
    {
        return orma.insertIntoGroupPeerDB(grouppeer_row);
    }

    /**
     * select from GroupPeerDB
     * where group_identifier = ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupPeerDB> __db__list_group_peers_by_group_id(
            final String group_identifier)
    {
        return orma.selectFromGroupPeerDB().
                group_identifierEq(group_identifier).
                toList();
    }

    /**
     * select from GroupDB
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupDB> __db__list_groups()
    {
        return orma.selectFromGroupDB().
                toList();
    }

    /**
     * select from GroupDB
     * where group_identifier = ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupDB> __db__list_groups_by_group_id(
            final String group_identifier)
    {
        return orma.selectFromGroupDB().
                group_identifierEq(group_identifier).
                toList();
    }

    /**
     * select from GroupDB
     * order by pinned desc, group_active desc, notification_silent asc, name asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupDB> __db__list_groups_sorted_pin_active_silent_name()
    {
        return orma.selectFromGroupDB().
                orderByPinnedDesc().
                orderByGroup_activeDesc().
                orderByNotification_silentAsc().
                orderByNameAsc().
                toList();
    }

    /**
     * select from GroupDB
     * order by notification_silent asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.GroupDB> __db__list_groups_sorted_silent()
    {
        return orma.selectFromGroupDB().
                orderByNotification_silentAsc().
                toList();
    }

    /**
     * update GroupDB
     * set group_active
     * where group_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_active_by_group_id(final String group_identifier, final boolean new_group_active)
    {
        orma.updateGroupDB().
                group_identifierEq(group_identifier).
                group_active(new_group_active).
                execute();
    }

    /**
     * update GroupDB
     * set name
     * where group_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_name_by_group_id(final String group_identifier, final String new_name)
    {
        orma.updateGroupDB().
                group_identifierEq(group_identifier).
                name(new_name).
                execute();
    }

    /**
     * update GroupDB
     * set notification_silent
     * where group_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_notification_silent_by_group_id(
            final String group_identifier,
            final boolean new_notification_silent)
    {
        orma.updateGroupDB().
                group_identifierEq(group_identifier).
                notification_silent(new_notification_silent).
                execute();
    }

    /**
     * update GroupPeerDB
     * set peer_name, Tox_Group_Role, last_update_timestamp
     * where group_identifier = ? and tox_group_peer_pubkey = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_peer_name_role_and_ts_by_group_and_peer(
            final String group_identifier,
            final String tox_group_peer_pubkey,
            final String new_peer_name,
            final int new_Tox_Group_Role,
            final long new_last_update_timestamp)
    {
        orma.updateGroupPeerDB().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                peer_name(new_peer_name).
                Tox_Group_Role(new_Tox_Group_Role).
                last_update_timestamp(new_last_update_timestamp).
                execute();
    }

    /**
     * update GroupPeerDB
     * set notification_silent, last_update_timestamp
     * where group_identifier = ? and tox_group_peer_pubkey = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_peer_silent_and_ts_by_group_and_peer(
            final String group_identifier,
            final String tox_group_peer_pubkey,
            final boolean new_notification_silent,
            final long new_last_update_timestamp)
    {
        orma.updateGroupPeerDB().
                group_identifierEq(group_identifier).
                tox_group_peer_pubkeyEq(tox_group_peer_pubkey).
                notification_silent(new_notification_silent).
                last_update_timestamp(new_last_update_timestamp).
                execute();
    }

    /**
     * update GroupDB
     * set pinned
     * where group_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_pinned_by_group_id(final String group_identifier, final boolean new_pinned)
    {
        orma.updateGroupDB().
                group_identifierEq(group_identifier).
                pinned(new_pinned).
                execute();
    }

    /**
     * update GroupDB
     * set privacy_state, tox_group_number
     * where group_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_privacy_and_number_by_group_id(
            final String group_identifier,
            final int new_privacy_state,
            final long new_tox_group_number)
    {
        orma.updateGroupDB().
                group_identifierEq(group_identifier).
                privacy_state(new_privacy_state).
                tox_group_number(new_tox_group_number).
                execute();
    }

    /**
     * update GroupDB
     * set privacy_state
     * where group_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_privacy_state_by_group_id(final String group_identifier, final int new_privacy_state)
    {
        orma.updateGroupDB().
                group_identifierEq(group_identifier).
                privacy_state(new_privacy_state).
                execute();
    }

    /**
     * update GroupDB
     * set topic
     * where group_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_topic_by_group_id(final String group_identifier, final String new_topic)
    {
        orma.updateGroupDB().
                group_identifierEq(group_identifier).
                topic(new_topic).
                execute();
    }

    /**
     * update GroupDB
     * set group_we_left
     * where group_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_group_we_left_by_group_id(final String group_identifier, final boolean new_group_we_left)
    {
        orma.updateGroupDB().
                group_identifierEq(group_identifier).
                group_we_left(new_group_we_left).
                execute();
    }
}
