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

import android.os.SystemClock;
import android.util.Log;

import com.zoffcc.applications.sorm.GroupDB;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.zoffcc.applications.trifa.HelperGroup.tox_group_by_groupid__wrapper;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_is_connected;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_reconnect;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOX_GROUP_CONNECTION_STATUS.TOX_GROUP_CONNECTION_STATUS_CONNECTING;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_self_connection_status;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE;

/**
 * Workaround: NGC groups sometimes hang in "connecting" and do not connect by themselves.
 * <p>
 * While we are online, every group gets its own waiting time. If a group is "connecting"
 * for RECONNECT_AFTER_MS without a break, we call reconnect for it and wait again.
 * We do that at most MAX_TRIES times for each group.
 * <p>
 * When we go offline, sleep to save battery or log out, everything is forgotten.
 * So the next time we are online, all groups start again with a new waiting time and new tries.
 * <p>
 * Everything here runs only on the tox thread, so no locks are needed.
 */
final class HelperGroupReconnect
{
    private static final String TAG = "trifa.HlpGrpReconnect";

    // a group must be "connecting" for this long, before we call reconnect
    private static final long RECONNECT_AFTER_MS = 20 * 1000;
    // call reconnect only this many times for each group, until we were offline again
    private static final int MAX_TRIES = 3;
    // look at the groups only this often
    private static final long CHECK_INTERVAL_MS = 5 * 1000;
    // the tox thread was not running for this long: we were sleeping, or it was stopped
    private static final long TOX_THREAD_PAUSE_MS = 10 * 1000;
    // the group is not "connecting" now
    private static final long NOT_CONNECTING = -1;

    /** What we remember about one group. */
    private static final class GroupState
    {
        long connecting_since_ms = NOT_CONNECTING;
        int tries = 0;
    }

    // key: group id
    private static final Map<String, GroupState> group_states = new HashMap<>();
    // these times also count while the phone sleeps, and do not jump when the clock is changed
    private static long last_call_ms = 0;
    private static long last_check_ms = 0;

    private HelperGroupReconnect()
    {
    }

    /** Call this in every round of the tox main loop, also when we are offline. */
    static void check_groups()
    {
        try
        {
            final long now_ms = SystemClock.elapsedRealtime();
            final boolean was_paused = (now_ms - last_call_ms) > TOX_THREAD_PAUSE_MS;
            final boolean is_offline = (global_self_connection_status == TOX_CONNECTION_NONE.value);
            last_call_ms = now_ms;

            if ((is_offline) || (was_paused))
            {
                group_states.clear();
                last_check_ms = 0;
                return;
            }

            if ((now_ms - last_check_ms) < CHECK_INTERVAL_MS)
            {
                return;
            }
            last_check_ms = now_ms;

            final List<GroupDB> groups = DBHelperGroup.__db__list_groups_sorted_silent();
            for (GroupDB group : groups)
            {
                check_one_group(group, now_ms);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "check_groups:EE:" + e.getMessage());
        }
    }

    private static void check_one_group(final GroupDB group, final long now_ms)
    {
        // a problem with one group must not stop the check of the other groups
        try
        {
            GroupState state = group_states.get(group.group_identifier);
            if (state == null)
            {
                state = new GroupState();
                group_states.put(group.group_identifier, state);
            }

            final long group_number = tox_group_by_groupid__wrapper(group.group_identifier);
            if (!is_connecting(group, group_number))
            {
                // connected, or we left the group. the tries are kept, so that
                // a group that goes up and down does not get endless reconnects
                state.connecting_since_ms = NOT_CONNECTING;
                return;
            }

            if (state.connecting_since_ms == NOT_CONNECTING)
            {
                // start to wait
                state.connecting_since_ms = now_ms;
                return;
            }

            final boolean waited_long_enough = (now_ms - state.connecting_since_ms) >= RECONNECT_AFTER_MS;
            if ((waited_long_enough) && (state.tries < MAX_TRIES))
            {
                state.tries++;
                // wait again from now on
                state.connecting_since_ms = now_ms;
                final int result = tox_group_reconnect(group_number);
                Log.i(TAG, "reconnect:group_number=" + group_number + " try=" + state.tries + " result=" + result);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "check_one_group:EE:" + e.getMessage());
        }
    }

    /** False when we left the group, when it is connected, and when toxcore does not know it. */
    private static boolean is_connecting(final GroupDB group, final long group_number)
    {
        if ((group.group_we_left) || (group_number < 0))
        {
            return false;
        }
        return (tox_group_is_connected(group_number) == TOX_GROUP_CONNECTION_STATUS_CONNECTING.value);
    }
}
