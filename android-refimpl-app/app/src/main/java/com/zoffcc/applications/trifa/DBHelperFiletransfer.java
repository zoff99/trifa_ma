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
 * All database queries on the table(s) Filetransfer and FileDB (file transfers and received files), in one place.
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
final class DBHelperFiletransfer
{
    // the first row of a result
    private static final int FIRST_ROW = 0;

    private DBHelperFiletransfer()
    {
    }

    /**
     * select from Filetransfer
     * where id = ?
     * returns: the number of matching rows.
     */
    static int __db__count_filetransfers_by_id(final long id)
    {
        return orma.selectFromFiletransfer().
                idEq(id).
                count();
    }

    /**
     * delete from FileDB
     * returns: nothing. deletes ALL rows of the table.
     */
    static void __db__delete_files()
    {
        orma.deleteFromFileDB().
                execute();
    }

    /**
     * delete from FileDB
     * where tox_public_key_string = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_files_by_pubkey(final String tox_public_key_string)
    {
        orma.deleteFromFileDB().
                tox_public_key_stringEq(tox_public_key_string).
                execute();
    }

    /**
     * delete from Filetransfer
     * returns: nothing. deletes ALL rows of the table.
     */
    static void __db__delete_filetransfers()
    {
        orma.deleteFromFiletransfer().
                execute();
    }

    /**
     * delete from Filetransfer
     * where id = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_filetransfers_by_id(final long id)
    {
        orma.deleteFromFiletransfer().
                idEq(id).
                execute();
    }

    /**
     * delete from Filetransfer
     * where tox_public_key_string = ?
     * returns: nothing. deletes all matching rows.
     */
    static void __db__delete_filetransfers_by_pubkey(final String tox_public_key_string)
    {
        orma.deleteFromFiletransfer().
                tox_public_key_stringEq(tox_public_key_string).
                execute();
    }

    /**
     * select from FileDB
     * where id = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.FileDB __db__get_file_by_id_row(final long id)
    {
        return orma.selectFromFileDB().
                idEq(id).
                get(FIRST_ROW);
    }

    /**
     * select from Filetransfer
     * where file_number = ? and tox_public_key_string = ?
     * order by id desc
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Filetransfer __db__get_filetransfer_by_file_number_and_pubkey_sorted(
            final long file_number,
            final String tox_public_key_string)
    {
        return orma.selectFromFiletransfer().
                file_numberEq(file_number).
                tox_public_key_stringEq(tox_public_key_string).
                orderByIdDesc().
                toList().
                get(FIRST_ROW);
    }

    /**
     * select from Filetransfer
     * where id = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Filetransfer __db__get_filetransfer_by_id_row(final long id)
    {
        return orma.selectFromFiletransfer().
                idEq(id).
                get(FIRST_ROW);
    }

    /**
     * select from Filetransfer
     * where id = ?
     * order by id desc
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Filetransfer __db__get_filetransfer_by_id_sorted_row(final long id)
    {
        return orma.selectFromFiletransfer().
                idEq(id).
                orderByIdDesc().
                get(FIRST_ROW);
    }

    /**
     * select from Filetransfer
     * where tox_public_key_string = ? and file_number = ?
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Filetransfer __db__get_filetransfer_by_pubkey_and_file_number_row(
            final String tox_public_key_string,
            final long file_number)
    {
        return orma.selectFromFiletransfer().
                tox_public_key_stringEq(tox_public_key_string).
                file_numberEq(file_number).
                get(FIRST_ROW);
    }

    /**
     * select from Filetransfer
     * where tox_public_key_string = ? and file_number = ?
     * order by id desc
     * returns: the first matching row. throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Filetransfer __db__get_filetransfer_by_pubkey_and_file_number_sorted(
            final String tox_public_key_string,
            final long file_number)
    {
        return orma.selectFromFiletransfer().
                tox_public_key_stringEq(tox_public_key_string).
                file_numberEq(file_number).
                orderByIdDesc().
                toList().
                get(FIRST_ROW);
    }

    /**
     * select from Filetransfer
     * where tox_public_key_string = ? and file_number = ?
     * order by id desc
     * returns: the first matching row (read with "limit 0,1"). throws an exception if there is none (like before).
     */
    static com.zoffcc.applications.sorm.Filetransfer __db__get_filetransfer_by_pubkey_and_file_number_sorted_row(
            final String tox_public_key_string,
            final long file_number)
    {
        return orma.selectFromFiletransfer().
                tox_public_key_stringEq(tox_public_key_string).
                file_numberEq(file_number).
                orderByIdDesc().
                get(FIRST_ROW);
    }

    /**
     * inserts the row into Filetransfer.
     * returns: the row id of the new row.
     */
    static long __db__insert_filetransfer(final com.zoffcc.applications.sorm.Filetransfer filetransfer_row)
    {
        return orma.insertIntoFiletransfer(filetransfer_row);
    }

    /**
     * select from FileDB
     * where tox_public_key_string = ? and direction = ? and is_in_VFS = ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.FileDB> __db__list_files_by_pubkey_and_direction_and_is_in_vfs(
            final String tox_public_key_string,
            final int direction,
            final boolean is_in_VFS)
    {
        return orma.selectFromFileDB().
                tox_public_key_stringEq(tox_public_key_string).
                directionEq(direction).
                is_in_VFSEq(is_in_VFS).
                toList();
    }

    /**
     * select from Filetransfer
     * where file_number != ?
     * returns: all matching rows as a list (empty list if there are none).
     */
    static java.util.List<com.zoffcc.applications.sorm.Filetransfer> __db__list_filetransfers_by_file_number_not(
            final long file_number_not)
    {
        return orma.selectFromFiletransfer().
                file_numberNotEq(file_number_not).
                toList();
    }

    /**
     * update Filetransfer
     * set ft_accepted, transfer_start_ts
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_filetransfer_accepted_and_start_ts_by_id(
            final long id,
            final boolean new_ft_accepted,
            final long new_transfer_start_ts)
    {
        orma.updateFiletransfer().
                idEq(id).
                ft_accepted(new_ft_accepted).
                transfer_start_ts(new_transfer_start_ts).
                execute();
    }

    /**
     * update Filetransfer
     * set tox_public_key_string, direction, file_number, kind, state, path_name, message_id, file_name, fos_open, filesize, current_position, tox_file_id_hex
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_filetransfer_all_fields_by_id(
            final long id,
            final String new_tox_public_key_string,
            final int new_direction,
            final long new_file_number,
            final int new_kind,
            final int new_state,
            final String new_path_name,
            final long new_message_id,
            final String new_file_name,
            final boolean new_fos_open,
            final long new_filesize,
            final long new_current_position,
            final String new_tox_file_id_hex)
    {
        orma.updateFiletransfer().
                idEq(id).
                tox_public_key_string(new_tox_public_key_string).
                direction(new_direction).
                file_number(new_file_number).
                kind(new_kind).
                state(new_state).
                path_name(new_path_name).
                message_id(new_message_id).
                file_name(new_file_name).
                fos_open(new_fos_open).
                filesize(new_filesize).
                current_position(new_current_position).
                tox_file_id_hex(new_tox_file_id_hex).
                execute();
    }

    /**
     * update Filetransfer
     * set file_number, state
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_filetransfer_file_number_and_state(final long new_file_number, final int new_state)
    {
        orma.updateFiletransfer().
                file_number(new_file_number).
                state(new_state).
                execute();
    }

    /**
     * update Filetransfer
     * set ft_outgoing_started
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_filetransfer_ft_outgoing_started_by_id(final long id, final boolean new_ft_outgoing_started)
    {
        orma.updateFiletransfer().
                idEq(id).
                ft_outgoing_started(new_ft_outgoing_started).
                execute();
    }

    /**
     * update Filetransfer
     * set current_position
     * where tox_public_key_string = ? and file_number = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_filetransfer_position_by_pubkey_and_file_number(
            final String tox_public_key_string,
            final long file_number,
            final long new_current_position)
    {
        orma.updateFiletransfer().
                tox_public_key_stringEq(tox_public_key_string).
                file_numberEq(file_number).
                current_position(new_current_position).
                execute();
    }

    /**
     * update Filetransfer
     * set state
     * where id = ?
     * returns: nothing. sets the new values on all matching rows.
     */
    static void __db__set_filetransfer_state_by_id(final long id, final int new_state)
    {
        orma.updateFiletransfer().
                idEq(id).
                state(new_state).
                execute();
    }
}
