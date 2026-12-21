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
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

/**
 * The group role badge, the same everywhere: in the peer list of a group,
 * in the group info ("My role") and in the peer info.
 * <p>
 * Founder and Moderator are filled badges with an icon, Observer has a dashed
 * outline, User is plain grey text. The colors are the chat_role_* colors
 * (day and night). SMALL is the size of the peer list, LARGE the size for
 * the info screens.
 * <p>
 * The badge is a normal TextView with a background and an icon on the left
 * (no text spans), so it is always measured correctly.
 */
final class RoleBadge
{
    /** The two sizes. The text size of SMALL comes from the layout of the peer list. */
    enum Size
    {
        SMALL(13, 6, 8, 2, 3, 0f),
        LARGE(17, 9, 12, 5, 5, 14f);

        final int icon_dp;
        final int pad_start_dp;
        final int pad_end_dp;
        final int pad_vertical_dp;
        final int icon_gap_dp;
        // 0 = keep the text size of the layout
        final float text_sp;

        Size(int icon_dp, int pad_start_dp, int pad_end_dp, int pad_vertical_dp, int icon_gap_dp, float text_sp)
        {
            this.icon_dp = icon_dp;
            this.pad_start_dp = pad_start_dp;
            this.pad_end_dp = pad_end_dp;
            this.pad_vertical_dp = pad_vertical_dp;
            this.icon_gap_dp = icon_gap_dp;
            this.text_sp = text_sp;
        }
    }

    /** Role characters, the same as ToxVars.Tox_Group_Role.value_char(). */
    static final String ROLE_FOUNDER = "F";
    static final String ROLE_MODERATOR = "M";
    static final String ROLE_USER = "u";
    static final String ROLE_OBSERVER = "_";

    // the same for both sizes
    private static final int BADGE_RADIUS_DP = 20;
    private static final int BADGE_DASH_DP = 3;
    private static final int BADGE_DASH_GAP_DP = 2;
    private static final int BADGE_STROKE_DP = 1;

    // a role number that is no known role
    private static final int ROLE_UNKNOWN = -1;

    private RoleBadge()
    {
    }

    /**
     * Shows the role from its character ("F", "M", "u" or "_", see the ROLE_ constants).
     * Anything else means the role is not known.
     */
    static void show_role_char(final TextView view, final String role_char, final Size size)
    {
        int role = ROLE_UNKNOWN;
        if (ROLE_FOUNDER.equals(role_char))
        {
            role = ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_FOUNDER.value;
        }
        else if (ROLE_MODERATOR.equals(role_char))
        {
            role = ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_MODERATOR.value;
        }
        else if (ROLE_USER.equals(role_char))
        {
            role = ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_USER.value;
        }
        else if (ROLE_OBSERVER.equals(role_char))
        {
            role = ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_OBSERVER.value;
        }
        show_role(view, role, size);
    }

    /**
     * Shows the role from its tox value (ToxVars.Tox_Group_Role).
     * An unknown role: SMALL hides the view (the peer list shows nothing then),
     * LARGE shows "Unknown role" as grey text (the info screens have a label for it).
     */
    static void show_role(final TextView view, final int role, final Size size)
    {
        try
        {
            final Context c = view.getContext();
            final int grey = ContextCompat.getColor(c, R.color.chat_metadata);

            if (role == ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_FOUNDER.value)
            {
                show_badge(view, R.string.chat_role_founder, R.drawable.chat_ic_role_founder,
                           ContextCompat.getColor(c, R.color.chat_role_founder_bg),
                           ContextCompat.getColor(c, R.color.chat_role_founder_fg), false, size);
            }
            else if (role == ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_MODERATOR.value)
            {
                show_badge(view, R.string.chat_role_moderator, R.drawable.chat_ic_role_moderator,
                           ContextCompat.getColor(c, R.color.chat_role_moderator_bg),
                           ContextCompat.getColor(c, R.color.chat_role_moderator_fg), false, size);
            }
            else if (role == ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_OBSERVER.value)
            {
                show_badge(view, R.string.chat_role_observer, R.drawable.chat_ic_role_observer,
                           Color.TRANSPARENT, grey, true, size);
            }
            else if (role == ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_USER.value)
            {
                show_plain(view, R.string.chat_role_user, grey, size);
            }
            else if (size == Size.LARGE)
            {
                show_plain(view, R.string.info_role_unknown, grey, size);
            }
            else
            {
                // role not known: show nothing instead of guessing
                view.setVisibility(View.GONE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Plain text without a badge (the User role, and an unknown role on the info screens). */
    private static void show_plain(final TextView view, final int text_res, final int color, final Size size)
    {
        view.setVisibility(View.VISIBLE);
        view.setText(text_res);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT);
        view.setBackground(null);
        view.setPadding(0, 0, 0, 0);
        view.setCompoundDrawablesRelative(null, null, null, null);
        apply_text_size(view, size);
    }

    /**
     * A badge: round background (or dashed outline), an icon on the left, the text.
     * Also used for other badges in the same style (for example "New" in the peer list).
     */
    static void show_badge(final TextView view, final int text_res, final int icon_res, final int fill_color,
                           final int text_color, final boolean dashed_outline, final Size size)
    {
        final Context c = view.getContext();

        final GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(c, BADGE_RADIUS_DP));
        background.setColor(fill_color);
        if (dashed_outline)
        {
            background.setStroke(dp(c, BADGE_STROKE_DP), text_color, dp(c, BADGE_DASH_DP),
                                 dp(c, BADGE_DASH_GAP_DP));
        }

        Drawable icon = null;
        try
        {
            icon = ContextCompat.getDrawable(c, icon_res).mutate();
            icon.setTint(text_color);
            icon.setBounds(0, 0, dp(c, size.icon_dp), dp(c, size.icon_dp));
        }
        catch (Exception e)
        {
            // no icon is not a problem, the badge still shows the text
            e.printStackTrace();
        }

        view.setVisibility(View.VISIBLE);
        view.setText(text_res);
        view.setTextColor(text_color);
        if (dashed_outline)
        {
            view.setTypeface(Typeface.DEFAULT);
        }
        else
        {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        view.setBackground(background);
        view.setPadding(dp(c, size.pad_start_dp), dp(c, size.pad_vertical_dp), dp(c, size.pad_end_dp),
                        dp(c, size.pad_vertical_dp));
        view.setCompoundDrawablePadding(dp(c, size.icon_gap_dp));
        view.setCompoundDrawablesRelative(icon, null, null, null);
        apply_text_size(view, size);
    }

    private static void apply_text_size(final TextView view, final Size size)
    {
        if (size.text_sp > 0)
        {
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size.text_sp);
        }
    }

    private static int dp(final Context c, final int value)
    {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }
}
