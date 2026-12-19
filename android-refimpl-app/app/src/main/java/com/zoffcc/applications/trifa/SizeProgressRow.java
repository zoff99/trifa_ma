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
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * One thick progress bar with "3.4 GB / ~8.1 GB" and "42 %" under it, for
 * a step that writes a file whose end size can be estimated (for example
 * the journal of a rekey). Used on the password change screen.
 * <p>
 * While the step runs, the bar and the percent stop at 99 %: the step may
 * still need some time after the file is complete. When the next step has
 * started, the bar is full and shows 100 %. The bar never goes back, even
 * when the file is deleted at the end of the step.
 */
final class SizeProgressRow
{
    // the bar counts in tenths of a percent (android:max="1000" in the layout)
    private static final int BAR_MAX = 1000;
    private static final int BAR_LIMIT_WHILE_RUNNING = 990;
    private static final long PERCENT_LIMIT_WHILE_RUNNING = 99L;
    private static final long PERCENT = 100L;
    private static final String PERCENT_SIGN = " %";
    private static final String AMOUNT_SEPARATOR = " / ~";

    private final ProgressBar bar;
    private final View numbers;
    private final TextView amount;
    private final TextView percent;
    // the most of the file seen in this run
    private long bytes_seen = 0L;

    SizeProgressRow(Activity activity, int bar_id, int numbers_id, int amount_id, int percent_id)
    {
        bar = activity.findViewById(bar_id);
        numbers = activity.findViewById(numbers_id);
        amount = activity.findViewById(amount_id);
        percent = activity.findViewById(percent_id);
    }

    /** For a new run: forget the sizes seen before. */
    void reset()
    {
        bytes_seen = 0L;
    }

    /** The step has not started yet (or there is nothing to show). Never throws. */
    void hide()
    {
        try
        {
            bar.setVisibility(View.GONE);
            numbers.setVisibility(View.GONE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The step runs now. expected_bytes: the end size, or -1 if not known
     * yet (then the bar just moves). current_bytes: the size now. Never throws.
     */
    void show_running(long expected_bytes, long current_bytes)
    {
        try
        {
            bar.setVisibility(View.VISIBLE);
            if (expected_bytes <= 0L)
            {
                set_moving(true);
                numbers.setVisibility(View.GONE);
                return;
            }
            bytes_seen = Math.max(bytes_seen, current_bytes);
            numbers.setVisibility(View.VISIBLE);
            amount.setText(VfsFormat.format_size(bytes_seen) + AMOUNT_SEPARATOR + VfsFormat.format_size(expected_bytes));
            if (bytes_seen <= 0L)
            {
                // nothing written yet
                set_moving(true);
                percent.setText("");
                return;
            }
            set_moving(false);
            bar.setProgress((int) Math.min((long) BAR_LIMIT_WHILE_RUNNING, (bytes_seen * BAR_MAX) / expected_bytes));
            percent.setText(Math.min(PERCENT_LIMIT_WHILE_RUNNING, (bytes_seen * PERCENT) / expected_bytes) + PERCENT_SIGN);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The step is finished. With a known end size: a full bar and "100 %".
     * Without one, the step had nothing to write: no bar. Never throws.
     */
    void show_done(long expected_bytes)
    {
        try
        {
            if (expected_bytes <= 0L)
            {
                hide();
                return;
            }
            bar.setVisibility(View.VISIBLE);
            set_moving(false);
            bar.setProgress(BAR_MAX);
            numbers.setVisibility(View.VISIBLE);
            // the real written size if it was seen, else the expected size
            final long done_bytes = (bytes_seen > 0L) ? bytes_seen : expected_bytes;
            amount.setText(VfsFormat.format_size(done_bytes) + AMOUNT_SEPARATOR + VfsFormat.format_size(expected_bytes));
            percent.setText(PERCENT + PERCENT_SIGN);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Switches between "moving" and "shows the progress", only if it changes. */
    private void set_moving(boolean moving)
    {
        if (bar.isIndeterminate() != moving)
        {
            bar.setIndeterminate(moving);
        }
    }
}
