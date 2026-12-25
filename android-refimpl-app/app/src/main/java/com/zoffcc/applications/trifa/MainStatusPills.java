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
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageView;

import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

/**
 * The status pills at the top of the main list: Toxproxy, internet,
 * Tox network, group chats and the NoSpam warning.
 * <p>
 * Every pill is only one icon on a round background. The color of the pill
 * shows the state (green good, yellow fair, orange poor, red bad or
 * off, grey unknown or not set up). A tap on a pill opens
 * MainStatusPillSheet, which explains the pill and all its states in words.
 * <p>
 * The code that knows the states (TrifaToxService, ConnectionManager,
 * HelperGeneric, MainActivity) calls the show_...() methods here. They only
 * change the look of the views, so they can never break that code.
 */
final class MainStatusPills
{
    // ---- the five pills ----
    static final int KIND_PROXY = 0;
    static final int KIND_INTERNET = 1;
    static final int KIND_TOX = 2;
    static final int KIND_GROUPS = 3;
    static final int KIND_NOSPAM = 4;
    private static final int KIND_COUNT = 5;

    // ---- the colors of a pill ----
    static final int LEVEL_GOOD = 0;
    static final int LEVEL_FAIR = 1;
    static final int LEVEL_POOR = 2;
    static final int LEVEL_BAD = 3;
    static final int LEVEL_NONE = 4;

    // the icon colors the old Toxproxy code passes to show_proxy()
    private static final int OLD_PROXY_COLOR_UDP = 0xFF04B431;
    private static final int OLD_PROXY_COLOR_TCP = 0xFFFFCE00;
    private static final int OLD_PROXY_COLOR_OFFLINE = 0xFFFF0000;

    // corner radius of a pill, in dp (the pills are 29dp high)
    private static final float PILL_RADIUS_DP = 15f;

    /** One state of a pill: its color, icon, name and a short text (0 = no text). */
    static final class Entry
    {
        final int level;
        final int icon_res;
        final int name_res;
        final int text_res;

        Entry(int level, int icon_res, int name_res, int text_res)
        {
            this.level = level;
            this.icon_res = icon_res;
            this.name_res = name_res;
            this.text_res = text_res;
        }
    }

    // ---- all states of every pill, in the order the info sheet lists them ----
    // Toxproxy: the connection of your own Toxproxy friend
    static final int PROXY_DIRECT = 0;
    static final int PROXY_TCP = 1;
    static final int PROXY_OFFLINE = 2;
    static final int PROXY_NONE = 3;
    static final Entry[] PROXY_STATES = {
            new Entry(LEVEL_GOOD, R.drawable.main_ic_pill_proxy, R.string.main_level_proxy_direct, 0),
            new Entry(LEVEL_GOOD, R.drawable.main_ic_pill_proxy, R.string.main_level_proxy_tcp, 0),
            new Entry(LEVEL_BAD, R.drawable.main_ic_pill_proxy, R.string.chat_offline, 0),
            new Entry(LEVEL_NONE, R.drawable.main_ic_pill_proxy, R.string.main_level_proxy_none, 0)};

    // internet: what Android says about the internet connection
    static final int INTERNET_ONLINE = 0;
    static final int INTERNET_LIMITED = 1;
    static final int INTERNET_NONE = 2;
    static final int INTERNET_CHECKING = 3;
    static final int INTERNET_ASSUMED = 4;
    static final int INTERNET_NOT_CHECKED = 5;
    static final Entry[] INTERNET_STATES = {
            new Entry(LEVEL_GOOD, R.drawable.main_ic_pill_internet, R.string.chat_online, 0),
            new Entry(LEVEL_FAIR, R.drawable.main_ic_pill_internet, R.string.conn_state_limited, 0),
            new Entry(LEVEL_BAD, R.drawable.main_ic_pill_no_internet, R.string.main_level_no_internet, 0),
            new Entry(LEVEL_NONE, R.drawable.main_ic_pill_internet, R.string.conn_state_checking, 0),
            new Entry(LEVEL_NONE, R.drawable.main_ic_pill_internet, R.string.conn_state_assumed, 0),
            new Entry(LEVEL_NONE, R.drawable.main_ic_pill_internet, R.string.main_level_not_checked, 0)};

    // Tox network and group chats: the health values of toxcore
    static final int HEALTH_EXCELLENT = 0;
    static final int HEALTH_GOOD = 1;
    static final int HEALTH_FAIR = 2;
    static final int HEALTH_POOR = 3;
    static final int HEALTH_BAD = 4;
    static final int HEALTH_UNKNOWN = 5;
    static final Entry[] TOX_STATES = health_states(R.drawable.main_ic_pill_tox);
    static final Entry[] GROUPS_STATES = health_states(R.drawable.main_ic_pill_groups);

    // NoSpam: the pill is only there when "Keep NoSpam" is on
    static final Entry[] NOSPAM_STATES = {
            new Entry(LEVEL_BAD, R.drawable.main_ic_pill_nospam, R.string.main_level_nospam_on, 0)};

    // the state each pill shows right now (index into its ..._STATES)
    private static final int[] current_state = {PROXY_NONE, INTERNET_CHECKING, HEALTH_UNKNOWN, HEALTH_UNKNOWN, 0};

    private MainStatusPills()
    {
    }

    private static Entry[] health_states(int icon_res)
    {
        // only the names of the levels, toxcore does not say more about them
        return new Entry[]{
                new Entry(LEVEL_GOOD, icon_res, R.string.main_level_excellent, 0),
                new Entry(LEVEL_GOOD, icon_res, R.string.main_level_good, 0),
                new Entry(LEVEL_FAIR, icon_res, R.string.main_level_fair, 0),
                new Entry(LEVEL_POOR, icon_res, R.string.main_level_poor, 0),
                new Entry(LEVEL_BAD, icon_res, R.string.main_level_bad, 0),
                new Entry(LEVEL_NONE, icon_res, R.string.main_level_unknown, 0)};
    }

    /** All states of a pill. */
    static Entry[] states(int kind)
    {
        if (kind == KIND_PROXY)
        {
            return PROXY_STATES;
        }
        if (kind == KIND_INTERNET)
        {
            return INTERNET_STATES;
        }
        if (kind == KIND_TOX)
        {
            return TOX_STATES;
        }
        if (kind == KIND_GROUPS)
        {
            return GROUPS_STATES;
        }
        return NOSPAM_STATES;
    }

    /** The state a pill shows right now (index into states(kind)). */
    static int current(int kind)
    {
        if ((kind < 0) || (kind >= KIND_COUNT))
        {
            return 0;
        }
        return current_state[kind];
    }

    /** The name of a pill, for the info sheet and for screen readers. */
    static int title_res(int kind)
    {
        if (kind == KIND_PROXY)
        {
            return R.string.info_proxy_title;
        }
        if (kind == KIND_INTERNET)
        {
            return R.string.main_pill_internet_title;
        }
        if (kind == KIND_TOX)
        {
            return R.string.main_pill_tox_title;
        }
        if (kind == KIND_GROUPS)
        {
            return R.string.main_pill_groups_title;
        }
        return R.string.main_pill_nospam_title;
    }

    /**
     * Lets a tap on every pill open its info sheet right from the start, also
     * while a pill is still grey because its first state did not arrive yet.
     */
    static void setup_taps(final android.app.Activity a)
    {
        final int[] ids = {R.id.main_maintopimage, R.id.internet_conn_container, R.id.tox_health_container,
                           R.id.tox_gc_health_container, R.id.main_maintopimage2};
        final int[] kinds = {KIND_PROXY, KIND_INTERNET, KIND_TOX, KIND_GROUPS, KIND_NOSPAM};
        for (int i = 0; i < ids.length; i++)
        {
            try
            {
                final View pill = a.findViewById(ids[i]);
                if (pill == null)
                {
                    continue;
                }
                final int kind = kinds[i];
                pill.setContentDescription(a.getString(title_res(kind)));
                pill.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        MainStatusPillSheet.show(v.getContext(), kind);
                    }
                });
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }

    // ------------------------------------------------------------------
    // called by the code that knows the states
    // ------------------------------------------------------------------

    /**
     * Toxproxy pill. The old code passes the color it used for the icon:
     * green = online (UDP), yellow = online (TCP), red = offline, grey = no
     * Toxproxy set up. These old colors only tell the state. How the pill looks
     * is in PROXY_STATES: there UDP and TCP are both green.
     */
    static void show_proxy(final ImageView pill, final int old_color)
    {
        int state = PROXY_NONE;
        if (old_color == OLD_PROXY_COLOR_UDP)
        {
            state = PROXY_DIRECT;
        }
        else if (old_color == OLD_PROXY_COLOR_TCP)
        {
            state = PROXY_TCP;
        }
        else if (old_color == OLD_PROXY_COLOR_OFFLINE)
        {
            state = PROXY_OFFLINE;
        }
        show(KIND_PROXY, state, pill, pill);
    }

    /** Internet pill, from the state of ConnectionManager. */
    static void show_internet(final ImageView icon, final ConnectionManager.InternetConnectivityState s)
    {
        int state = INTERNET_NOT_CHECKED;
        if (s == ConnectionManager.InternetConnectivityState.VALIDATED)
        {
            state = INTERNET_ONLINE;
        }
        else if (s == ConnectionManager.InternetConnectivityState.OLD_FALLBACK_COMBINED_CONNECTED)
        {
            state = INTERNET_ONLINE;
        }
        else if (s == ConnectionManager.InternetConnectivityState.UNVALIDATED)
        {
            state = INTERNET_LIMITED;
        }
        else if (s == ConnectionManager.InternetConnectivityState.LOST)
        {
            state = INTERNET_NONE;
        }
        else if (s == ConnectionManager.InternetConnectivityState.OLD_FALLBACK_COMBINED_DISCONNECTED)
        {
            state = INTERNET_NONE;
        }
        else if (s == ConnectionManager.InternetConnectivityState.REGISTERED)
        {
            state = INTERNET_CHECKING;
        }
        else if (s == ConnectionManager.InternetConnectivityState.ERROR_FALLBACK_ASSUME_CONNECTED)
        {
            state = INTERNET_ASSUMED;
        }
        show(KIND_INTERNET, state, pill_of(icon), icon);
    }

    /** Tox network pill, from a ToxVars.TOX_NETWORK_HEALTH value. */
    static void show_tox(final ImageView icon, final int health)
    {
        int state = HEALTH_UNKNOWN;
        if (health == ToxVars.TOX_NETWORK_HEALTH.TOX_NETWORK_HEALTH_EXCELLENT.value)
        {
            state = HEALTH_EXCELLENT;
        }
        else if (health == ToxVars.TOX_NETWORK_HEALTH.TOX_NETWORK_HEALTH_GOOD.value)
        {
            state = HEALTH_GOOD;
        }
        else if (health == ToxVars.TOX_NETWORK_HEALTH.TOX_NETWORK_HEALTH_FAIR.value)
        {
            state = HEALTH_FAIR;
        }
        else if (health == ToxVars.TOX_NETWORK_HEALTH.TOX_NETWORK_HEALTH_POOR.value)
        {
            state = HEALTH_POOR;
        }
        else if (health == ToxVars.TOX_NETWORK_HEALTH.TOX_NETWORK_HEALTH_BAD.value)
        {
            state = HEALTH_BAD;
        }
        show(KIND_TOX, state, pill_of(icon), icon);
    }

    /** Group chats pill, from a ToxVars.TOX_GROUP_HEALTH value. */
    static void show_groups(final ImageView icon, final int health)
    {
        int state = HEALTH_UNKNOWN;
        if (health == ToxVars.TOX_GROUP_HEALTH.TOX_GROUP_HEALTH_EXCELLENT.value)
        {
            state = HEALTH_EXCELLENT;
        }
        else if (health == ToxVars.TOX_GROUP_HEALTH.TOX_GROUP_HEALTH_GOOD.value)
        {
            state = HEALTH_GOOD;
        }
        else if (health == ToxVars.TOX_GROUP_HEALTH.TOX_GROUP_HEALTH_FAIR.value)
        {
            state = HEALTH_FAIR;
        }
        else if (health == ToxVars.TOX_GROUP_HEALTH.TOX_GROUP_HEALTH_POOR.value)
        {
            state = HEALTH_POOR;
        }
        else if (health == ToxVars.TOX_GROUP_HEALTH.TOX_GROUP_HEALTH_BAD.value)
        {
            state = HEALTH_BAD;
        }
        show(KIND_GROUPS, state, pill_of(icon), icon);
    }

    /** NoSpam pill: only visible when "Keep NoSpam" is on. */
    static void show_nospam(final ImageView pill, final boolean keep_nospam_on)
    {
        try
        {
            if (pill == null)
            {
                return;
            }
            if (!keep_nospam_on)
            {
                pill.setVisibility(View.GONE);
                return;
            }
            show(KIND_NOSPAM, 0, pill, pill);
            pill.setVisibility(View.VISIBLE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // drawing
    // ------------------------------------------------------------------

    /** The pill around an icon: its parent (the icon itself if it has no parent). */
    private static View pill_of(final ImageView icon)
    {
        if ((icon != null) && (icon.getParent() instanceof View))
        {
            return (View) icon.getParent();
        }
        return icon;
    }

    /** Remembers the state, draws the pill and lets a tap open the info sheet. */
    private static void show(final int kind, final int state, final View pill, final ImageView icon)
    {
        try
        {
            if ((pill == null) || (icon == null))
            {
                return;
            }
            final Entry[] all = states(kind);
            if ((state < 0) || (state >= all.length))
            {
                return;
            }
            current_state[kind] = state;
            final Entry entry = all[state];
            final Context c = pill.getContext();
            draw(pill, icon, entry.icon_res, entry.level);
            pill.setContentDescription(c.getString(title_res(kind)) + ": " + c.getString(entry.name_res));
            pill.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    MainStatusPillSheet.show(v.getContext(), kind);
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Draws one pill: round background and the icon in the colors of the level. */
    static void draw(final View pill, final ImageView icon, final int icon_res, final int level)
    {
        try
        {
            final Context c = pill.getContext();
            final GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, PILL_RADIUS_DP,
                                                                 c.getResources().getDisplayMetrics()));
            background.setColor(ContextCompat.getColor(c, background_color(level)));
            pill.setBackground(background);
            final int fg = ContextCompat.getColor(c, icon_color(level));
            icon.setImageResource(icon_res);
            // the icon color twice (tint and color filter): it must stay right
            // even when other code sets another picture into the same view
            ImageViewCompat.setImageTintList(icon, ColorStateList.valueOf(fg));
            icon.setColorFilter(fg, android.graphics.PorterDuff.Mode.SRC_IN);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static int background_color(final int level)
    {
        if (level == LEVEL_GOOD)
        {
            return R.color.main_pill_good_bg;
        }
        if (level == LEVEL_FAIR)
        {
            return R.color.main_pill_fair_bg;
        }
        if (level == LEVEL_POOR)
        {
            return R.color.main_pill_poor_bg;
        }
        if (level == LEVEL_BAD)
        {
            return R.color.main_pill_bad_bg;
        }
        return R.color.main_pill_none_bg;
    }

    static int icon_color(final int level)
    {
        if (level == LEVEL_GOOD)
        {
            return R.color.main_pill_good_fg;
        }
        if (level == LEVEL_FAIR)
        {
            return R.color.main_pill_fair_fg;
        }
        if (level == LEVEL_POOR)
        {
            return R.color.main_pill_poor_fg;
        }
        if (level == LEVEL_BAD)
        {
            return R.color.main_pill_bad_fg;
        }
        return R.color.main_pill_none_fg;
    }
}
