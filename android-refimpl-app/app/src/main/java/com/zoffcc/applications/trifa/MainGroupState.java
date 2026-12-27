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

import android.util.Log;

import com.zoffcc.applications.sorm.GroupDB;

import static com.zoffcc.applications.trifa.HelperGroup.is_group_we_left;
import static com.zoffcc.applications.trifa.HelperToxNotification.ConnectionState;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_is_connected;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_connection_status;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_self_get_peer_id;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOX_GROUP_CONNECTION_STATUS.TOX_GROUP_CONNECTION_STATUS_CONNECTED;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOX_GROUP_CONNECTION_STATUS.TOX_GROUP_CONNECTION_STATUS_CONNECTING;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_self_connection_status;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CONNECTION.TOX_CONNECTION_UDP;

/**
 * The connection state of a group, as the main list shows it.
 */
enum MainGroupState
{
    // we left the group
    LEFT,
    // no connection, and we are not trying: we are offline, sleeping or logged out,
    // or the group is not active
    OFFLINE,
    // we are online, but the group is not connected yet
    CONNECTING,
    CONNECTED_TCP,
    CONNECTED_UDP;

    private static final String TAG = "trifa.MainGroupState";

    /** Asks Tox for the state of the group now. OFFLINE if anything goes wrong. */
    static MainGroupState of(final GroupDB group, final long group_number)
    {
        try
        {
            return ask_tox(group, group_number);
        }
        catch (Exception e)
        {
            Log.i(TAG, "of:EE:" + e.getMessage());
            return OFFLINE;
        }
    }

    private static MainGroupState ask_tox(final GroupDB group, final long group_number)
    {
        if (is_group_we_left(group.group_identifier))
        {
            return LEFT;
        }
        // group_number < 0: Tox does not know this group
        if ((!group.group_active) || (group_number < 0) || (we_have_no_network()))
        {
            return OFFLINE;
        }

        final int status = tox_group_is_connected(group_number);
        if (status == TOX_GROUP_CONNECTION_STATUS_CONNECTED.value)
        {
            // like a friend, a group can be connected before we are online
            return connected_state(group_number);
        }
        if ((status == TOX_GROUP_CONNECTION_STATUS_CONNECTING.value) &&
            (global_self_connection_status != TOX_CONNECTION_NONE.value))
        {
            return CONNECTING;
        }
        // we are not online yet, or Tox gave an error
        return OFFLINE;
    }

    /** The status pill on the top says offline, sleeping or logged out. */
    private static boolean we_have_no_network()
    {
        final ConnectionState own_state = HelperToxNotification.current_state;
        return ((own_state == ConnectionState.OFFLINE) || (own_state == ConnectionState.SLEEPING) ||
                (own_state == ConnectionState.LOGGED_OUT));
    }

    /** UDP or TCP: this is the connection of our own peer in the group. */
    private static MainGroupState connected_state(final long group_number)
    {
        // our own peer id is different in every group
        final long own_peer_id = tox_group_self_get_peer_id(group_number);
        if ((own_peer_id >= 0) &&
            (tox_group_peer_get_connection_status(group_number, own_peer_id) == TOX_CONNECTION_UDP.value))
        {
            return CONNECTED_UDP;
        }
        // TCP, or we do not know it yet
        return CONNECTED_TCP;
    }
}
