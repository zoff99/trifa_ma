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
 * All database queries on the table(s) ConferenceDB and ConferencePeerCacheDB (conferences), in one place.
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
final class DBHelperConference
{
    // the first row of a result
    private static final int FIRST_ROW = 0;

    private DBHelperConference()
    {
    }

    /**
     * delete from ConferencePeerCacheDB
     * returns: nothing. deletes ALL rows of the table.
     */
    static void __db__delete_conference_peer_caches()
    {
        orma.deleteFromConferencePeerCacheDB().
                execute();
    }

    /**
     * delete from ConferenceDB
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_conferences()
    {
        orma.deleteFromConferenceDB().
                execute();
    }

    /**
     * delete from ConferenceDB
     * where conference_identifier = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_conferences_by_conference_id(final String conference_identifier)
    {
        orma.deleteFromConferenceDB().
                conference_identifierEq(conference_identifier).
                execute();
    }

    /**
     * select from ConferenceDB
     * where conference_active = ? and conference_identifier = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.ConferenceDB __db__get_conference_by_active_and_conference_id_row(
            final boolean conference_active,
            final String conference_identifier)
    {
        return orma.selectFromConferenceDB().
                conference_activeEq(conference_active).
                conference_identifierEq(conference_identifier).
                get(FIRST_ROW);
    }

    /**
     * select from ConferenceDB
     * where conference_identifier = ?
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.ConferenceDB __db__get_conference_by_conference_id(
            final String conference_identifier)
    {
        return orma.selectFromConferenceDB().
                conference_identifierEq(conference_identifier).
                toList().
                get(FIRST_ROW);
    }

    /**
     * select from ConferenceDB
     * where conference_identifier = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.ConferenceDB __db__get_conference_by_conference_id_row(
            final String conference_identifier)
    {
        return orma.selectFromConferenceDB().
                conference_identifierEq(conference_identifier).
                get(FIRST_ROW);
    }

    /**
     * select from ConferenceDB
     * where tox_conference_number = ? and conference_active = ?
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.ConferenceDB __db__get_conference_by_tox_conference_number_and_active(
            final long tox_conference_number,
            final boolean conference_active)
    {
        return orma.selectFromConferenceDB().
                tox_conference_numberEq(tox_conference_number).
                conference_activeEq(conference_active).
                toList().
                get(FIRST_ROW);
    }

    /**
     * inserts the row into ConferenceDB.
     * returns: the row id of the new row.
     */
    static long __db__insert_conference(final com.zoffcc.applications.sorm.ConferenceDB conference_row)
    {
        return orma.insertIntoConferenceDB(conference_row);
    }

    /**
     * select from ConferenceDB
     * where conference_active = ? and tox_conference_number != ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.ConferenceDB> __db__list_conferences_by_active_and_number_not(
            final boolean conference_active,
            final long tox_conference_number_not)
    {
        return orma.selectFromConferenceDB().
                conference_activeEq(conference_active).
                tox_conference_numberNotEq(tox_conference_number_not).
                toList();
    }

    /**
     * select from ConferenceDB
     * where conference_identifier = ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.ConferenceDB> __db__list_conferences_by_conference_id(
            final String conference_identifier)
    {
        return orma.selectFromConferenceDB().
                conference_identifierEq(conference_identifier).
                toList();
    }

    /**
     * select from ConferenceDB
     * order by conference_active desc, notification_silent asc
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.ConferenceDB> __db__list_conferences_sorted()
    {
        return orma.selectFromConferenceDB().
                orderByConference_activeDesc().
                orderByNotification_silentAsc().
                toList();
    }

    /**
     * update ConferenceDB
     * set conference_active, tox_conference_number
     * where conference_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_conference_active_and_number_by_id(
            final String conference_identifier,
            final boolean new_conference_active,
            final long new_tox_conference_number)
    {
        orma.updateConferenceDB().
                conference_identifierEq(conference_identifier).
                conference_active(new_conference_active).
                tox_conference_number(new_tox_conference_number).
                execute();
    }

    /**
     * update ConferenceDB
     * set conference_active, tox_conference_number
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_conference_active_and_tox_conference_number(
            final boolean new_conference_active,
            final long new_tox_conference_number)
    {
        orma.updateConferenceDB().
                conference_active(new_conference_active).
                tox_conference_number(new_tox_conference_number).
                execute();
    }

    /**
     * update ConferenceDB
     * set conference_active, kind, tox_conference_number
     * where conference_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_conference_active_kind_and_number_by_id(
            final String conference_identifier,
            final boolean new_conference_active,
            final int new_kind,
            final long new_tox_conference_number)
    {
        orma.updateConferenceDB().
                conference_identifierEq(conference_identifier).
                conference_active(new_conference_active).
                kind(new_kind).
                tox_conference_number(new_tox_conference_number).
                execute();
    }

    /**
     * update ConferenceDB
     * set name
     * where conference_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_conference_name_by_conference_id(final String conference_identifier, final String new_name)
    {
        orma.updateConferenceDB().
                conference_identifierEq(conference_identifier).
                name(new_name).
                execute();
    }

    /**
     * update ConferenceDB
     * set notification_silent
     * where conference_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_conference_notification_silent_by_conference_id(
            final String conference_identifier,
            final boolean new_notification_silent)
    {
        orma.updateConferenceDB().
                conference_identifierEq(conference_identifier).
                notification_silent(new_notification_silent).
                execute();
    }

    /**
     * update ConferenceDB
     * set pinned
     * where conference_identifier = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_conference_pinned_by_conference_id(
            final String conference_identifier,
            final boolean new_pinned)
    {
        orma.updateConferenceDB().
                conference_identifierEq(conference_identifier).
                pinned(new_pinned).
                execute();
    }
}
