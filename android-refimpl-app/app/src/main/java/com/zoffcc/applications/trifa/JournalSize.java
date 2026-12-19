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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.Iterator;

/**
 * Sizes of the rollback journal of a password change (PRAGMA rekey with
 * journal_mode = DELETE), for the progress bars of the change screen.
 * <p>
 * The rekey rewrites every page of the database FILE. Before a page is changed,
 * SQLite copies the old page into the journal file ("name-journal"): the
 * page number (4 bytes), the page, and a check sum (4 bytes). So the journal
 * grows from 0 to about pages * (page_size + 8) bytes, and its size now
 * against that end size is the progress. At the end SQLite deletes it.
 * <p>
 * The number of pages comes from the file size, not from "PRAGMA page_count":
 * the rekey goes through every page of the file (SQLite takes that number
 * from the file size). On Android a file over 2 GB is never made shorter by
 * SQLite / SQLCipher, so the file can have many more pages than page_count.
 */
final class JournalSize
{
    /** SQLite names the rollback journal like the database plus this ending. */
    private static final String JOURNAL_FILE_ENDING = "-journal";
    /** Every page in the journal has a page number (4 bytes) and a check sum (4 bytes). */
    private static final long JOURNAL_PAGE_EXTRA_BYTES = 8L;

    private JournalSize()
    {
    }

    /** How big the journal gets, or -1 if a number is not usable. */
    static long expected_bytes(long page_count, long page_size)
    {
        if ((page_count <= 0L) || (page_size <= 0L))
        {
            return -1L;
        }
        return page_count * (page_size + JOURNAL_PAGE_EXTRA_BYTES);
    }

    /**
     * How big the journal of the rekey of this database file gets: the pages
     * of the file (from its size now), but never fewer than page_count.
     * Call it in journal_mode DELETE, right before the rekey. Returns -1 if a
     * number is not usable. Never throws.
     */
    static long expected_bytes_for_file(File db_file, long page_count, long page_size)
    {
        try
        {
            if (page_size <= 0L)
            {
                return -1L;
            }
            // a part of a page at the end counts as a whole page, like SQLite does it
            final long file_pages = (db_file.length() + page_size - 1L) / page_size;
            return expected_bytes(Math.max(page_count, file_pages), page_size);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return -1L;
    }

    /** The size of the journal of this database file now (0 if there is none). Never throws. */
    static long file_bytes(File db_file)
    {
        try
        {
            return new File(db_file.getAbsolutePath() + JOURNAL_FILE_ENDING).length();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return 0L;
    }

    /**
     * The number of a one-number answer of IOCipher's rawQuery(), which looks
     * like [{"page_count":991337}]. The name of the column is not used: SQLCipher
     * answers "PRAGMA page_size" as "cipher_page_size". Returns -1 if not usable.
     * Never throws.
     */
    static long number_of_json_answer(String json)
    {
        try
        {
            final JSONObject row = new JSONArray(json).getJSONObject(0);
            final Iterator<String> names = row.keys();
            if (!names.hasNext())
            {
                return -1L;
            }
            return Long.parseLong(row.getString(names.next()).trim());
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return -1L;
    }
}
