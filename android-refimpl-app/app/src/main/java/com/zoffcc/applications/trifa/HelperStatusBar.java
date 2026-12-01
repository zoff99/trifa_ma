/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2017 Zoff <zoff@zoff.cc>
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
import android.os.Build;
import android.view.Window;

import androidx.core.content.ContextCompat;

/**
 * Small helper to keep the Android OS status bar (the very top system bar
 * with clock / battery / network icons) the same color as the app header.
 *
 * Without this, some screens still used the old theme colorPrimaryDark,
 * which is blue, even though the app header below it is teal / dark green.
 */
public class HelperStatusBar
{
    /**
     * Set the OS status bar color from a color resource.
     *
     * The color resource may have day / night variants, for example
     * R.color.info_header or R.color.main_list_header. ContextCompat
     * resolves the correct variant for the current UI mode.
     *
     * This is a no-op below Android 5.0, where the status bar color
     * cannot be changed by apps.
     */
    public static void set_status_bar_color(final Activity activity, final int color_res)
    {
        try
        {
            if (activity == null)
            {
                return;
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP)
            {
                return;
            }

            final Window window = activity.getWindow();
            if (window == null)
            {
                return;
            }

            final int color = ContextCompat.getColor(activity, color_res);
            window.setStatusBarColor(color);
        }
        catch (Exception e)
        {
            // Never crash just because the status bar color could not be set.
            e.printStackTrace();
        }
    }
}
