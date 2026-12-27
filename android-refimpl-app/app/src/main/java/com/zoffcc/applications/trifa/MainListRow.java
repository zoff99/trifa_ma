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

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

/**
 * The look of one row of the main list (friends, groups, conferences),
 * shared by FriendListHolder, GroupListHolder and ConferenceListHolder:
 * <ul>
 * <li>a ring around the avatar: the connection (green UDP, orange TCP, grey none)</li>
 * <li>a dot on the avatar: the status of a friend or the state of a group</li>
 * <li>on the right: a crossed out bell for muted rows and the unread badge
 * (only an outline when muted)</li>
 * </ul>
 * Nothing here throws: errors are only printed.
 */
final class MainListRow
{
    // ring around the avatar and the line around the dot, in dp
    private static final float RING_STROKE_DP = 2.5f;
    private static final float DOT_STROKE_DP = 2.5f;
    // round corners of the grey row pills (push, relay), in dp
    private static final float CHIP_RADIUS_DP = 9f;
    // round corners of the unread badge, in dp (the badge is 25dp high)
    private static final float BADGE_RADIUS_DP = 12.5f;
    // the outline of the unread badge on a muted row, in dp
    private static final float BADGE_STROKE_DP = 2.5f;
    // more unread messages than this are shown as "99+"
    static final int BADGE_MAX = 99;
    private static final String BADGE_MORE = "+";

    // the group icon: drawn in a box of this size, with this much space around it (dp)
    private static final int GROUP_ICON_BOX_DP = 44;
    private static final int GROUP_ICON_PAD_DP = 5;

    private MainListRow()
    {
    }

    /** The ring around the avatar (drawn on the frame around it) in a color resource. */
    static void ring(final View avatar, final int color_res)
    {
        try
        {
            final View frame = (View) avatar.getParent();
            final Context c = frame.getContext();
            final GradientDrawable ring = new GradientDrawable();
            ring.setShape(GradientDrawable.OVAL);
            ring.setColor(Color.TRANSPARENT);
            ring.setStroke(dp(c, RING_STROKE_DP), ContextCompat.getColor(c, color_res));
            frame.setBackground(ring);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The dot on the avatar in a color resource, with a line in the list color around it. */
    static void dot(final ImageView dot, final int color_res)
    {
        try
        {
            final Context c = dot.getContext();
            final GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(ContextCompat.getColor(c, color_res));
            d.setStroke(dp(c, DOT_STROKE_DP), ContextCompat.getColor(c, R.color.main_list_canvas));
            dot.setImageDrawable(d);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The crossed out bell on the right: only on muted rows. */
    static void bell(final ImageView bell, final boolean muted)
    {
        try
        {
            if (muted)
            {
                bell.setImageResource(R.drawable.main_ic_row_muted);
                bell.setVisibility(View.VISIBLE);
            }
            else
            {
                bell.setVisibility(View.GONE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The second line of a group or conference, for example "#1 E75EB1 4(3)".
     * Tox gives numbers below 0 as error codes (like -99 when we are logged out). Those are
     * not shown, and also not "0(0)": we are a member too, so then Tox knows nothing about it.
     */
    static CharSequence chat_info(final long chat_number, final String short_id,
                                  final long online_members, final long offline_members)
    {
        final SpannableStringBuilder text = new SpannableStringBuilder();
        if (chat_number >= 0)
        {
            text.append("#").append(String.valueOf(chat_number)).append(" ");
        }
        text.append(short_id);

        final boolean both_are_real = (online_members >= 0) && (offline_members >= 0);
        if ((both_are_real) && ((online_members + offline_members) > 0))
        {
            text.append(" ");
            final int start = text.length();
            text.append(online_members + "(" + offline_members + ")");
            text.setSpan(new StyleSpan(Typeface.BOLD), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return text;
    }

    /** The unread badge: hidden for 0, "99+" for more than 99, only an outline on muted rows. */
    static void badge(final TextView badge, final int count, final boolean muted)
    {
        try
        {
            if (count <= 0)
            {
                badge.setText("");
                badge.setVisibility(View.GONE);
                return;
            }
            if (count > BADGE_MAX)
            {
                badge.setText(BADGE_MAX + BADGE_MORE);
            }
            else
            {
                badge.setText(String.valueOf(count));
            }

            final Context c = badge.getContext();
            final GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(dp(c, BADGE_RADIUS_DP));
            if (muted)
            {
                // the outline and the number have the same color
                final int muted_color = ContextCompat.getColor(c, R.color.main_list_badge_muted);
                background.setColor(Color.TRANSPARENT);
                background.setStroke(dp(c, BADGE_STROKE_DP), muted_color);
                badge.setTextColor(muted_color);
            }
            else
            {
                background.setColor(ContextCompat.getColor(c, R.color.main_list_unread_count));
                badge.setTextColor(ContextCompat.getColor(c, R.color.main_list_unread_count_text));
            }
            badge.setBackground(background);
            badge.setVisibility(View.VISIBLE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The "relay" pill of a friend in the colors of the relay connection:
     * green = online via UDP, yellow = online via TCP, grey = offline.
     */
    static void relay_chip(final TextView chip, final int connection)
    {
        try
        {
            final Context c = chip.getContext();
            int bg_res = R.color.main_list_chip_bg;
            int fg_res = R.color.main_list_chip_text;
            if (connection == ToxVars.TOX_CONNECTION.TOX_CONNECTION_UDP.value)
            {
                bg_res = R.color.main_pill_good_bg;
                fg_res = R.color.main_pill_good_fg;
            }
            else if (connection == ToxVars.TOX_CONNECTION.TOX_CONNECTION_TCP.value)
            {
                bg_res = R.color.main_pill_fair_bg;
                fg_res = R.color.main_pill_fair_fg;
            }
            final int fg = ContextCompat.getColor(c, fg_res);
            final GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(dp(c, CHIP_RADIUS_DP));
            background.setColor(ContextCompat.getColor(c, bg_res));
            chip.setBackground(background);
            chip.setTextColor(fg);
            // the relay icon in the same color as the text
            final android.graphics.drawable.Drawable[] icons = chip.getCompoundDrawables();
            if (icons[0] != null)
            {
                final android.graphics.drawable.Drawable icon = androidx.core.graphics.drawable.DrawableCompat.wrap(
                        icons[0].mutate());
                androidx.core.graphics.drawable.DrawableCompat.setTint(icon, fg);
                chip.setCompoundDrawablesWithIntrinsicBounds(icon, icons[1], icons[2], icons[3]);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Shows or hides a view (a pill, the "New" tag). Null is allowed. */
    static void show(final View v, final boolean visible)
    {
        try
        {
            if (v == null)
            {
                return;
            }
            if (visible)
            {
                v.setVisibility(View.VISIBLE);
            }
            else
            {
                v.setVisibility(View.GONE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The round avatar of a group or conference: light circle, icon in the middle. */
    static void group_avatar(final de.hdodenhof.circleimageview.CircleImageView avatar,
                             final com.mikepenz.iconics.typeface.IIcon icon, final boolean active)
    {
        try
        {
            final Context c = avatar.getContext();
            int bg_res = R.color.main_list_group_avatar_off_bg;
            int fg_res = R.color.main_list_group_avatar_off_fg;
            if (active)
            {
                bg_res = R.color.main_list_group_avatar_bg;
                fg_res = R.color.main_list_group_avatar_fg;
            }
            avatar.setCircleBackgroundColor(ContextCompat.getColor(c, bg_res));
            avatar.setImageDrawable(new com.mikepenz.iconics.IconicsDrawable(c).icon(icon).color(
                    ContextCompat.getColor(c, fg_res)).sizeDp(GROUP_ICON_BOX_DP).paddingDp(GROUP_ICON_PAD_DP));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private static int dp(final Context c, final float value)
    {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                                                    c.getResources().getDisplayMetrics()));
    }
}
