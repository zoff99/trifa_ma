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
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.yariksoffice.lingver.Lingver;

import java.util.Locale;

import androidx.core.content.ContextCompat;

/**
 * Icons and texts of the rows on the maintenance page.
 * What a tap on a row does is in MaintenanceActivity.
 */
final class MaintenanceRows
{
    private static final String TAG = "trifa.MaintRows";

    // a function that is safe to use
    private static final int COLOR_NORMAL = R.color.info_accent;
    // a function that writes or shares private data without encryption
    private static final int COLOR_PRIVATE = R.color.maint_private;
    // a function that deletes or replaces something, or shows a secret
    private static final int COLOR_DANGER = R.color.maint_danger;

    private MaintenanceRows()
    {
    }

    /** Sets the icons and texts of all rows. */
    static void fill_all(final Activity activity)
    {
        fill(activity, R.id.button_set_app_language, R.drawable.maint_ic_language, R.string.maint_language_title,
             R.string.language_system_default, COLOR_NORMAL);
        show_current_language(activity);

        fill(activity, R.id.button_full_export, R.drawable.maint_ic_full_export,
             R.string.full_export_confirm_title, R.string.maint_full_export_text, COLOR_NORMAL);
        fill(activity, R.id.button_full_import, R.drawable.maint_ic_full_import,
             R.string.full_import_confirm_title, R.string.maint_replaces_all_text, COLOR_DANGER);
        fill(activity, R.id.button_export_savedata, R.drawable.maint_ic_profile_export,
             R.string.maint_export_profile_title, R.string.maint_export_profile_text, COLOR_PRIVATE);
        fill(activity, R.id.button_import_savedata, R.drawable.maint_ic_profile_import,
             R.string.maint_import_profile_title, R.string.maint_replaces_all_text, COLOR_DANGER);

        fill(activity, R.id.button_sql_vacuum, R.drawable.maint_ic_vacuum,
             R.string.maint_vacuum_title, R.string.maint_vacuum_text, COLOR_NORMAL);
        fill(activity, R.id.button_sql_analyze, R.drawable.maint_ic_analyze,
             R.string.maint_analyze_title, R.string.maint_analyze_text, COLOR_NORMAL);
        fill(activity, R.id.button_clear_glide_cache, R.drawable.maint_ic_cache,
             R.string.maint_cache_title, R.string.maint_cache_text, COLOR_NORMAL);
        fill(activity, R.id.button_fav_emoji_reset, R.drawable.maint_ic_emoji,
             R.string.maint_emoji_title, R.string.maint_emoji_text, COLOR_NORMAL);
        fill(activity, R.id.button_avatar_icons_delete, R.drawable.maint_ic_avatars,
             R.string.maint_avatars_title, R.string.maint_avatars_text, COLOR_DANGER);
        fill(activity, R.id.button_iobrowser_start, R.drawable.maint_ic_browse,
             R.string.maint_browse_title, R.string.maint_browse_text, COLOR_NORMAL);
        fill(activity, R.id.button_convert_outgoing_paths, R.drawable.maint_ic_paths,
             R.string.maint_paths_title, R.string.maint_paths_text, COLOR_NORMAL);

        fill(activity, R.id.button_update_nodelist, R.drawable.maint_ic_nodes_update,
             R.string.maint_nodes_update_title, R.string.maint_nodes_update_text, COLOR_NORMAL);
        fill(activity, R.id.button_reset_nodelist, R.drawable.maint_ic_nodes_reset,
             R.string.maint_nodes_reset_title, R.string.maint_nodes_reset_text, COLOR_NORMAL);
        fill(activity, R.id.button_netprofiler_start, R.drawable.maint_ic_profiler,
             R.string.netprof_title, R.string.maint_profiler_text, COLOR_NORMAL);

        fill(activity, R.id.button_test_notification, R.drawable.maint_ic_notification,
             R.string.maint_notification_title, R.string.maint_notification_text, COLOR_NORMAL);
        fill(activity, R.id.button_test_ringtone, R.drawable.maint_ic_ringtone,
             R.string.pref_title_ringtone, R.string.maint_ringtone_text, COLOR_NORMAL);
        fill(activity, R.id.button_audio_roundtrip_test_start, R.drawable.maint_ic_latency,
             R.string.maint_latency_title, R.string.maint_latency_text, COLOR_NORMAL);
        fill(activity, R.id.button_test_exact_alarm, R.drawable.maint_ic_exact_alarm,
             R.string.maint_exact_title, R.string.maint_exact_text, COLOR_NORMAL);
        fill(activity, R.id.button_test_inexact_alarm, R.drawable.maint_ic_inexact_alarm,
             R.string.maint_inexact_title, R.string.maint_inexact_text, COLOR_NORMAL);

        fill(activity, R.id.button_report_issue, R.drawable.about_ic_report,
             R.string.about_report_title, R.string.maint_report_text, COLOR_NORMAL);
        fill(activity, R.id.share_crash_report, R.drawable.maint_ic_crash,
             R.string.maint_crash_title, R.string.maint_crash_text, COLOR_PRIVATE);
        fill(activity, R.id.reveal_passwords, R.drawable.maint_ic_passwords,
             R.string.maint_show_pw_title, R.string.maint_passwords_text, COLOR_DANGER);

        clip_cards(activity);
    }

    /** Sets the icon and the texts of one row. */
    private static void fill(final Activity activity, final int row_id, final int icon, final int title,
                             final int text, final int color)
    {
        try
        {
            final View row = activity.findViewById(row_id);
            final int icon_color = ContextCompat.getColor(activity, color);

            final ImageView icon_view = row.findViewById(R.id.maint_row_icon);
            icon_view.setImageResource(icon);
            icon_view.setColorFilter(icon_color);

            set_title(row, title);

            final TextView text_view = row.findViewById(R.id.maint_row_text);
            text_view.setText(text);
            if (color == COLOR_NORMAL)
            {
                text_view.setTextColor(ContextCompat.getColor(activity, R.color.info_meta));
            }
            else
            {
                text_view.setTextColor(icon_color);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "fill:EE:" + e.getMessage());
        }
    }

    static void set_title(final View row, final int title)
    {
        ((TextView) row.findViewById(R.id.maint_row_title)).setText(title);
    }

    /** Shows the name of the language that is used now. */
    private static void show_current_language(final Activity activity)
    {
        try
        {
            if (Lingver.getInstance().isFollowingSystemLocale())
            {
                // the row shows "System Default" already
                return;
            }
            final Locale locale = Lingver.getInstance().getLocale();
            final View row = activity.findViewById(R.id.button_set_app_language);
            ((TextView) row.findViewById(R.id.maint_row_text)).setText(locale.getDisplayName(locale));
        }
        catch (Exception e)
        {
            Log.i(TAG, "show_current_language:EE:" + e.getMessage());
        }
    }

    /** The touch effect of the first and last row must not go over the round corners of a card. */
    private static void clip_cards(final Activity activity)
    {
        try
        {
            final ViewGroup page = activity.findViewById(R.id.buttons_large_view);
            for (int i = 0; i < page.getChildCount(); i++)
            {
                if (page.getChildAt(i) instanceof LinearLayout)
                {
                    page.getChildAt(i).setClipToOutline(true);
                }
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "clip_cards:EE:" + e.getMessage());
        }
    }
}
