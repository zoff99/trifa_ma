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
 * All database queries on the table(s) RelayListDB and BootstrapNodeEntryDB (relays and bootstrap nodes), in one place.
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
final class DBHelperRelay
{
    // the first row of a result
    private static final int FIRST_ROW = 0;

    private DBHelperRelay()
    {
    }

    /**
     * select from BootstrapNodeEntryDB
     * where udp_node = ?
     * returns: the number of matching rows.
     */
    static int __db__count_bootstrap_nodes_by_udp_node(final boolean udp_node)
    {
        return orma.selectFromBootstrapNodeEntryDB().
                udp_nodeEq(udp_node).
                count();
    }

    /**
     * select from RelayListDB
     * where own_relay = ?
     * returns: the number of matching rows.
     */
    static int __db__count_relays_by_own_relay(final boolean own_relay)
    {
        return orma.selectFromRelayListDB().
                own_relayEq(own_relay).
                count();
    }

    /**
     * delete from RelayListDB
     * returns: nothing. deletes ALL rows of the table.
     */
    static void __db__delete_relays()
    {
        orma.deleteFromRelayListDB().
                execute();
    }

    /**
     * delete from RelayListDB
     * where tox_public_key_string = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_relays_by_pubkey(final String tox_public_key_string)
    {
        orma.deleteFromRelayListDB().
                tox_public_key_stringEq(tox_public_key_string).
                execute();
    }

    /**
     * delete from RelayListDB
     * where tox_public_key_string_of_owner = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_relays_by_tox_public_key_string_of_owner(final String tox_public_key_string_of_owner)
    {
        orma.deleteFromRelayListDB().
                tox_public_key_string_of_ownerEq(tox_public_key_string_of_owner).
                execute();
    }

    /**
     * select from RelayListDB
     * where own_relay = ? and tox_public_key_string_of_owner = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.RelayListDB __db__get_relay_by_own_relay_and_owner_row(
            final boolean own_relay,
            final String tox_public_key_string_of_owner)
    {
        return orma.selectFromRelayListDB().
                own_relayEq(own_relay).
                tox_public_key_string_of_ownerEq(tox_public_key_string_of_owner).
                get(FIRST_ROW);
    }

    /**
     * select from RelayListDB
     * where own_relay = ? and tox_public_key_string = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.RelayListDB __db__get_relay_by_own_relay_and_pubkey_row(
            final boolean own_relay,
            final String tox_public_key_string)
    {
        return orma.selectFromRelayListDB().
                own_relayEq(own_relay).
                tox_public_key_stringEq(tox_public_key_string).
                get(FIRST_ROW);
    }

    /**
     * select from RelayListDB
     * where own_relay = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.RelayListDB __db__get_relay_by_own_relay_row(final boolean own_relay)
    {
        return orma.selectFromRelayListDB().
                own_relayEq(own_relay).
                get(FIRST_ROW);
    }

    /**
     * inserts the row into BootstrapNodeEntryDB.
     * returns: the row id of the new row.
     */
    static long __db__insert_bootstrap_node(final com.zoffcc.applications.sorm.BootstrapNodeEntryDB bootstrapnode_row)
    {
        return orma.insertIntoBootstrapNodeEntryDB(bootstrapnode_row);
    }

    /**
     * inserts the row into RelayListDB.
     * returns: the row id of the new row.
     */
    static long __db__insert_relay(final com.zoffcc.applications.sorm.RelayListDB relay_row)
    {
        return orma.insertIntoRelayListDB(relay_row);
    }

    /**
     * select from BootstrapNodeEntryDB
     * where udp_node = ?
     * order by num asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.BootstrapNodeEntryDB> __db__list_bootstrap_nodes_by_udp_node_sorted(
            final boolean udp_node)
    {
        return orma.selectFromBootstrapNodeEntryDB().
                udp_nodeEq(udp_node).
                orderByNumAsc().
                toList();
    }

    /**
     * select from RelayListDB
     * where own_relay = ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.RelayListDB> __db__list_relays_by_own_relay(
            final boolean own_relay)
    {
        return orma.selectFromRelayListDB().
                own_relayEq(own_relay).
                toList();
    }
}
