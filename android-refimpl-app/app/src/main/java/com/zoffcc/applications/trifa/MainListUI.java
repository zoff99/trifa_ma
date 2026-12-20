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
    private static final int LINE_PAD_H_DP = 20;
    private static final int BADGE_SIZE_DP = 20;
    private static final int LINE_PAD_V_DP = 8;
    private static final int ICON_DP = 16;
    private static final int BADGE_TEXT_SP = 11;
    private static final int LAST_MAX_W_DP = 120;
    private static final int BADGE_PAD_H_DP = 4;
    private static final float NOTIFY_ALPHA = 0.72f;
    private static final float PRESENCE_ALPHA = 0.95f;
    private static final float STATUS_ALPHA = 0.9f;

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
            userStatus.setAlpha(STATUS_ALPHA);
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
                line.setPadding(dp(c, LINE_PAD_H_DP), dp(c, LINE_PAD_V_DP), dp(c, LINE_PAD_H_DP), dp(c, LINE_PAD_V_DP));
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
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, TextSizes.get(TextSizes.MAIN_LIST_NAME_SP));
                name.setTypeface(Typeface.DEFAULT_BOLD);
                name.setMaxLines(1);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setPadding(0, 0, 0, 0);
            }

            final TextView status = row.findViewById(R.id.f_status_message);
            if (status != null)
            {
                status.setTextColor(color(c, R.color.main_list_metadata));
                status.setTextSize(TypedValue.COMPLEX_UNIT_SP, TextSizes.main_list_small_sp(TextSizes.MAIN_LIST_STATUS_BASE_SP));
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
                last.setTextSize(TypedValue.COMPLEX_UNIT_SP, TextSizes.main_list_small_sp(TextSizes.MAIN_LIST_LAST_LINE_BASE_SP));
                last.setTypeface(Typeface.DEFAULT);
                last.setMaxLines(1);
                last.setEllipsize(TextUtils.TruncateAt.END);
                last.setMaxWidth(dp(c, LAST_MAX_W_DP));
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
                unread.setTextSize(TypedValue.COMPLEX_UNIT_SP, BADGE_TEXT_SP);
                unread.setTypeface(Typeface.DEFAULT_BOLD);
                unread.setGravity(android.view.Gravity.CENTER);
                unread.setMinWidth(dp(c, BADGE_SIZE_DP));
                unread.setMinHeight(dp(c, BADGE_SIZE_DP));
                unread.setPadding(dp(c, BADGE_PAD_H_DP), 0, dp(c, BADGE_PAD_H_DP), 0);
                ViewGroup.LayoutParams lp = unread.getLayoutParams();
                if (lp != null)
                {
                    lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                    lp.height = dp(c, BADGE_SIZE_DP);
                    unread.setLayoutParams(lp);
                }
            }

            final ImageView notification = row.findViewById(R.id.f_notification);
            if (notification != null)
            {
                notification.setAlpha(NOTIFY_ALPHA);
                ViewGroup.LayoutParams lp = notification.getLayoutParams();
                if (lp != null)
                {
                    lp.width = dp(c, ICON_DP);
                    lp.height = dp(c, ICON_DP);
                    notification.setLayoutParams(lp);
                }
            }

            final ImageView presence = row.findViewById(R.id.f_status_icon);
            if (presence != null)
            {
                presence.setAlpha(PRESENCE_ALPHA);
            }

            final ImageView relay = row.findViewById(R.id.f_relay_icon);
            if (relay != null)
            {
                relay.setAlpha(STATUS_ALPHA);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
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
