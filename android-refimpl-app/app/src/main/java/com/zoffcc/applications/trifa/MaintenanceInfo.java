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

import android.app.Activity;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;

/**
 * Fills the information cards on the maintenance page.
 * Every entry has a name on the left and a value on the right.
 */
final class MaintenanceInfo
{
    private static final String TAG = "trifa.MaintInfo";

    // the first view on a card is its title, the lines come after it
    private static final int TITLE_VIEWS = 1;
    private static final String NO_VALUE = "?";

    private MaintenanceInfo()
    {
    }

    /** Adds a line like "Messages ... 12480". */
    static void add_count(final Activity activity, final int card_id, final int name, final String count)
    {
        add_line(activity, card_id, R.layout.maint_count, activity.getString(name), count);
    }

    /** Adds a technical line like "sqlite_version ... 3.50.4". */
    static void add_value(final Activity activity, final int card_id, final String name, final String value)
    {
        add_line(activity, card_id, R.layout.maint_value, name, value);
    }

    /** Adds the version of a library: the name, and the value on the next line. */
    static void add_version(final Activity activity, final int card_id, final String name, final String value)
    {
        add_line(activity, card_id, R.layout.maint_version, name, value);
    }

    /** Shows all files of a folder with their sizes, and the size of all files together. */
    static void show_files(final Activity activity, final int card_id, final File folder)
    {
        try
        {
            final LinearLayout card = activity.findViewById(card_id);
            // the sizes can be shown again: remove the old lines
            card.removeViews(TITLE_VIEWS, card.getChildCount() - TITLE_VIEWS);

            long size_of_all_files = 0;
            final File[] files = folder.listFiles();
            if (files != null)
            {
                sort_files(files);
                for (final File file : files)
                {
                    if (file.isFile())
                    {
                        final long size = file.length();
                        size_of_all_files = size_of_all_files + size;
                        add_value(activity, card_id, file.getName(), UiFormat.format_bytes_for_ui(size));
                    }
                }
            }

            add_line(activity, card_id, R.layout.maint_total, activity.getString(R.string.maint_files_total),
                     UiFormat.format_bytes_for_ui(size_of_all_files));
        }
        catch (Exception e)
        {
            Log.i(TAG, "show_files:EE:" + e.getMessage());
        }
    }

    /** Short names first, then from Z to A. This gives: main.db, main.db-wal, main.db-shm */
    private static void sort_files(final File[] files)
    {
        Arrays.sort(files, new Comparator<File>()
        {
            @Override
            public int compare(final File file1, final File file2)
            {
                final String name1 = file1.getName();
                final String name2 = file2.getName();
                if (name1.length() != name2.length())
                {
                    return name1.length() - name2.length();
                }
                return name2.compareTo(name1);
            }
        });
    }

    private static void add_line(final Activity activity, final int card_id, final int layout,
                                 final String name, final String value)
    {
        try
        {
            final LinearLayout card = activity.findViewById(card_id);
            final View line = LayoutInflater.from(activity).inflate(layout, card, false);
            ((TextView) line.findViewById(R.id.maint_info_name)).setText(name);

            final TextView value_view = line.findViewById(R.id.maint_info_value);
            if (value == null)
            {
                value_view.setText(NO_VALUE);
            }
            else
            {
                value_view.setText(value);
            }
            card.addView(line);
        }
        catch (Exception e)
        {
            Log.i(TAG, "add_line:EE:" + e.getMessage());
        }
    }
}
