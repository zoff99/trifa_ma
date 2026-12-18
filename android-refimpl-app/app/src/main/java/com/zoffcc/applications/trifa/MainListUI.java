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
    private static final int VALUE_20 = 20;
    private static final int VALUE_8 = 8;
    private static final int VALUE_16 = 16;
    private static final int VALUE_13 = 13;
    private static final int VALUE_11 = 11;
    private static final int VALUE_120 = 120;
    private static final int VALUE_4 = 4;
    private static final float VALUE_0_72F = 0.72f;
    private static final float VALUE_0_95F = 0.95f;
    private static final float VALUE_0_9F = 0.9f;

    // ---- text size follows the setting "Font size" (the same one the chat uses) ----
    // The name grows like the chat text, but stays between these limits (in sp),
    // because a very large name would hide most of itself.
    private static final float NAME_SIZE_MIN_SP = 13f;
    private static final float NAME_SIZE_MAX_SP = 26f;
    // Status message and time grow at half that rate, within these factors.
    private static final float OTHER_SCALE_MIN = 0.85f;
    private static final float OTHER_SCALE_MAX = 1.5f;
    // The list uses the size of the step below the chosen one, because the
    // chat text sizes are too big for a list row (1 = one step lower).
    private static final int FONT_STEP_OFFSET = 1;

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

        final ImageView userStatus = row.findViewById(R.id.f_user_status_icon);
        if (userStatus != null)
        {
            userStatus.setAlpha(VALUE_0_9F);
        }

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
                line.setBackgroundColor(Color.TRANSPARENT);
                line.setElevation(0f);
                line.setPadding(dp(c, VALUE_20), dp(c, VALUE_8), dp(c, VALUE_20), dp(c, VALUE_8));
                if (selected)
                {
                    // selectable() would replace this color with the ripple
                    // background, so the tint is only set on selected rows
                    line.setBackgroundColor(color(c, R.color.main_list_selected_tint));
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
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, nameTextSizeSp());
                name.setTypeface(Typeface.DEFAULT_BOLD);
                name.setMaxLines(1);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setPadding(0, 0, 0, 0);
            }

            final TextView status = row.findViewById(R.id.f_status_message);
            if (status != null)
            {
                status.setTextColor(color(c, R.color.main_list_metadata));
                status.setTextSize(TypedValue.COMPLEX_UNIT_SP, VALUE_13 * otherTextScale());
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
            final TextView ip = row.findViewById(R.id.f_ip_addr_text);
            if (ip != null)
            {
                ip.setVisibility(View.GONE);
            }

            final TextView last = row.findViewById(R.id.f_last_online_timestamp);
            if (last != null)
            {
                last.setTextColor(color(c, R.color.main_list_metadata));
                last.setTextSize(TypedValue.COMPLEX_UNIT_SP, VALUE_11 * otherTextScale());
                last.setTypeface(Typeface.DEFAULT);
                last.setMaxLines(1);
                last.setEllipsize(TextUtils.TruncateAt.END);
                last.setMaxWidth(dp(c, VALUE_120));
                last.setBackground(null);
                last.setPadding(0, 0, 0, 0);
            }

            final TextView unread = row.findViewById(R.id.f_unread_count);
            if (unread != null)
            {
                if (unread.getVisibility() != View.VISIBLE || TextUtils.isEmpty(unread.getText()) || "0".contentEquals(unread.getText()))
                {
                    unread.setVisibility(View.GONE);
                }
                unread.setBackgroundResource(R.drawable.main_list_unread_badge);
                unread.setTextColor(color(c, R.color.main_list_badge_text));
                unread.setTextSize(TypedValue.COMPLEX_UNIT_SP, VALUE_11);
                unread.setTypeface(Typeface.DEFAULT_BOLD);
                unread.setGravity(android.view.Gravity.CENTER);
                unread.setMinWidth(dp(c, VALUE_20));
                unread.setMinHeight(dp(c, VALUE_20));
                unread.setPadding(dp(c, VALUE_4), 0, dp(c, VALUE_4), 0);
                ViewGroup.LayoutParams lp = unread.getLayoutParams();
                if (lp != null)
                {
                    lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                    lp.height = dp(c, VALUE_20);
                    unread.setLayoutParams(lp);
                }
            }

            final ImageView notification = row.findViewById(R.id.f_notification);
            if (notification != null)
            {
                notification.setAlpha(VALUE_0_72F);
                ViewGroup.LayoutParams lp = notification.getLayoutParams();
                if (lp != null)
                {
                    lp.width = dp(c, VALUE_16);
                    lp.height = dp(c, VALUE_16);
                    notification.setLayoutParams(lp);
                }
            }

            final ImageView presence = row.findViewById(R.id.f_status_icon);
            if (presence != null)
            {
                presence.setAlpha(VALUE_0_95F);
            }

            final ImageView relay = row.findViewById(R.id.f_relay_icon);
            if (relay != null)
            {
                relay.setAlpha(VALUE_0_9F);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * How much bigger (or smaller) the list text is, compared to the
     * default step. 1.0 means the size of the default step. This is the
     * same size table the chat messages use, shifted down by FONT_STEP_OFFSET.
     */
    private static float fontSizeRatio()
    {
        try
        {
            final int[] sizes = TRIFAGlobals.MESSAGE_TEXT_SIZE;
            int index = MainActivity.PREF__global_font_size - FONT_STEP_OFFSET;
            if (index < 0)
            {
                index = 0;
            }
            if (index >= sizes.length)
            {
                index = sizes.length - 1;
            }
            return (float) sizes[index] / (float) sizes[MainActivity.PREF_GLOBAL_FONT_SIZE_DEFAULT];
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return 1.0f;
        }
    }

    /**
     * Size of the friend / group name in sp: 16 sp times the ratio above,
     * but never below 13 or above 26 sp.
     */
    static float nameTextSizeSp()
    {
        final float size = VALUE_16 * fontSizeRatio();
        return Math.max(NAME_SIZE_MIN_SP, Math.min(NAME_SIZE_MAX_SP, size));
    }

    /**
     * Factor for the status message and the time. They follow the font
     * setting at half the rate of the name, so the name stays the main text.
     */
    static float otherTextScale()
    {
        final float scale = 1.0f + (fontSizeRatio() - 1.0f) / 2.0f;
        return Math.max(OTHER_SCALE_MIN, Math.min(OTHER_SCALE_MAX, scale));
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
