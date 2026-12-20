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
 * All database queries on the table(s) TRIFADatabaseGlobalsNew (key / value settings in the database), in one place.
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
final class DBHelperGlobals
{
    // the first row of a result
    private static final int FIRST_ROW = 0;

    private DBHelperGlobals()
    {
    }

    /**
     * select from TRIFADatabaseGlobalsNew
     * where key = ?
     * returns: the number of matching rows.
     */
    static int __db__count_globals_by_key(final String key)
    {
        return orma.selectFromTRIFADatabaseGlobalsNew().
                keyEq(key).
                count();
    }

    /**
     * delete from TRIFADatabaseGlobalsNew
     * where key = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_globals_by_key(final String key)
    {
        orma.deleteFromTRIFADatabaseGlobalsNew().
                keyEq(key).
                execute();
    }

    /**
     * select from TRIFADatabaseGlobalsNew
     * where key = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.TRIFADatabaseGlobalsNew __db__get_global_by_key_row(final String key)
    {
        return orma.selectFromTRIFADatabaseGlobalsNew().
                keyEq(key).
                get(FIRST_ROW);
    }

    /**
     * inserts the row into TRIFADatabaseGlobalsNew.
     * returns: the row id of the new row.
     */
    static long __db__insert_global(final com.zoffcc.applications.sorm.TRIFADatabaseGlobalsNew global_row)
    {
        return orma.insertIntoTRIFADatabaseGlobalsNew(global_row);
    }

    /**
     * update TRIFADatabaseGlobalsNew
     * set value
     * where key = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_global_value_by_key(final String key, final String new_value)
    {
        orma.updateTRIFADatabaseGlobalsNew().
                keyEq(key).
                value(new_value).
                execute();
    }
}
