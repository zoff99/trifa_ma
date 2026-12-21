/*
 * Original main conversation-list presentation helper for TRIfA.
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Shared decoration for the combined friend/conference/group list. It keeps the
 * legacy row IDs and click/swipe behavior, while applying a flat original
 * conversation-list style after the existing holders bind their data.
 */
final class MainListUI
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int LAST_MAX_W_DP = 120;
    // the name is a bit smaller than MAIN_LIST_NAME_SP (15sp instead of 16sp at the normal size)
    private static final float NAME_SIZE_FACTOR = 15f / 16f;
    // status line base size in sp (times MAIN_LIST_SMALL_TEXT_FACTOR)
    private static final float STATUS_BASE_SP = 12.5f;

    private MainListUI()
    {
    }

    static void decorate(View row, int type, boolean selected)
    {
        if (row == null)
        {
            return;
        }
        final Context c = row.getContext();

        style_row_background(row, selected, c);

        style_row_texts(row, c);

        final ImageView avatar = row.findViewById(R.id.f_avatar_icon);
        if (avatar instanceof de.hdodenhof.circleimageview.CircleImageView)
        {
            ((de.hdodenhof.circleimageview.CircleImageView) avatar).setBorderWidth(0);
        }
    }

    /** Part of decorate(): styles the row background and its selection. */
    private static void style_row_background(final View row, final boolean selected, final Context c)
    {
        try
        {
            View card = row.findViewById(R.id.outside_friend_info_container);
            if (card == null)
            {
                card = row.findViewById(R.id.f_conf_container_parent);
            }
            if (card != null)
            {
                card.setBackground(null);
                card.setElevation(0f);
            }

            View line = row.findViewById(R.id.friend_line_container);
            if (line == null)
            {
                line = row.findViewById(R.id.f_conf_container_parent);
            }
            if (line != null)
            {
                line.setElevation(0f);
                final View new_tag = row.findViewById(R.id.f_new_tag);
                if (selected)
                {
                    // selectable() would replace this color with the ripple
                    // background, so the tint is only set on selected rows
                    line.setBackgroundColor(color(c, R.color.main_list_selected_tint));
                }
                else if ((new_tag != null) && (new_tag.getVisibility() == View.VISIBLE))
                {
                    // a friend added in the last hour: light yellow row, still with the ripple
                    selectable_with_color(line, color(c, R.color.main_list_new_row));
                }
                else
                {
                    selectable(line);
                }
            }

            // the accent circle with a check mark covers the avatar of selected rows
            final View select_check = row.findViewById(R.id.f_select_check);
            if (select_check != null)
            {
                if (selected)
                {
                    select_check.setVisibility(View.VISIBLE);
                }
                else
                {
                    select_check.setVisibility(View.GONE);
                }
            }

            final TextView name = row.findViewById(R.id.f_name);
            if (name != null)
            {
                name.setTextColor(color(c, R.color.main_list_text));
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, TextSizes.get(TextSizes.MAIN_LIST_NAME_SP) * NAME_SIZE_FACTOR);
                name.setTypeface(Typeface.DEFAULT_BOLD);
                name.setMaxLines(1);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setPadding(0, 0, 0, 0);
            }

            final TextView status = row.findViewById(R.id.f_status_message);
            if (status != null)
            {
                status.setTextColor(color(c, R.color.main_list_metadata));
                status.setTextSize(TypedValue.COMPLEX_UNIT_SP, TextSizes.main_list_small_sp(STATUS_BASE_SP));
                status.setTypeface(Typeface.DEFAULT);
                status.setMaxLines(1);
                status.setEllipsize(TextUtils.TruncateAt.END);
                status.setBackground(null);
                status.setPadding(0, 0, 0, 0);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of decorate(): styles the texts of a list row. */
    private static void style_row_texts(final View row, final Context c)
    {
        try
        {
            // the IP address pill, the badge and the bell are drawn by the
            // row holders (MainListRow), only the time is styled here
            final TextView last = row.findViewById(R.id.f_last_online_timestamp);
            if (last != null)
            {
                last.setTextColor(color(c, R.color.main_list_metadata));
                last.setTextSize(TypedValue.COMPLEX_UNIT_SP, TextSizes.main_list_small_sp(TextSizes.MAIN_LIST_LAST_LINE_BASE_SP));
                last.setTypeface(Typeface.DEFAULT);
                last.setMaxLines(1);
                last.setEllipsize(TextUtils.TruncateAt.END);
                last.setMaxWidth(dp(c, LAST_MAX_W_DP));
                last.setBackground(null);
                last.setPadding(0, 0, 0, 0);
                // no empty line for "online now": the badge then sits in the middle
                if (last.getText().length() == 0)
                {
                    last.setVisibility(View.GONE);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The normal ripple background, on top of a color. */
    private static void selectable_with_color(View v, int color)
    {
        try
        {
            TypedValue tv = new TypedValue();
            if (v.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true))
            {
                final android.graphics.drawable.Drawable ripple = androidx.core.content.ContextCompat.getDrawable(
                        v.getContext(), tv.resourceId);
                v.setBackground(new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[]{new android.graphics.drawable.ColorDrawable(color),
                                                                 ripple}));
            }
            else
            {
                v.setBackgroundColor(color);
            }
        }
        catch (Exception ignored)
        {
        }
    }

    private static void selectable(View v)
    {
        try
        {
            TypedValue tv = new TypedValue();
            if (v.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true))
            {
                v.setBackgroundResource(tv.resourceId);
            }
        }
        catch (Exception ignored)
        {
        }
    }

    /**
     * Select or unselect one row (by its list key).
     * Used by the row holders on a click while selection mode is active.
     */
    static void toggle_row_selection(String key)
    {
        try
        {
            // the selection bars (listener) redraw the rows
            MainListSelection.toggle(key);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static int color(Context c, int res)
    {
        return c.getResources().getColor(res);
    }

    private static int dp(Context c, int value)
    {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, c.getResources().getDisplayMetrics()));
    }
}
