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

import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import androidx.preference.PreferenceManager;

/**
 * Decides what TRIfA does with the call ringing while the phone is in
 * Do Not Disturb (DnD), following the setting "Follow Do Not Disturb"
 * (key follow_dnd, default on).
 * <p>
 * Why this is needed: TRIfA plays the ringtone itself. Android mutes such a
 * ringtone in DnD only while DnD blocks ALL calls. With the common DnD rule
 * "calls from starred contacts only", Android lets every TRIfA ring through,
 * because it can not know who calls over Tox.
 * <p>
 * Setting on (default): while DnD is on, a call only rings if DnD lets calls
 * from anyone through. Otherwise the call is silent (the call screen still
 * shows, if Android allows it).
 * Setting off: a call always rings, also in DnD (on the alarm sound stream,
 * which DnD only mutes in "total silence").
 * <p>
 * Message notifications always follow the DnD rules of Android.
 * The DnD state can only be read from Android 6 (API 23) on: on older
 * phones nothing changes. Nothing here throws.
 */
final class DndHelper
{
    private static final String TAG = "trifa.DndHelper";
    /** The key of the setting (pref_settings.xml and HelperSettingsBackup). */
    static final String PREF_FOLLOW_DND = "follow_dnd";
    private static final boolean PREF_FOLLOW_DND_DEFAULT = true;

    private DndHelper()
    {
    }

    /** The value of the setting "Follow Do Not Disturb". */
    static boolean follow_dnd(Context c)
    {
        try
        {
            final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(c);
            return settings.getBoolean(PREF_FOLLOW_DND, PREF_FOLLOW_DND_DEFAULT);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return PREF_FOLLOW_DND_DEFAULT;
        }
    }

    /** True if Do Not Disturb is on right now (any mode). False if it can not be read. */
    static boolean is_dnd_active(Context c)
    {
        try
        {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
            {
                return false;
            }
            final NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null)
            {
                return false;
            }
            final int filter = nm.getCurrentInterruptionFilter();
            return (filter != NotificationManager.INTERRUPTION_FILTER_ALL) &&
                   (filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * True if DnD is in "priority only" mode and lets calls from ANYONE
     * through. Calls from starred contacts or from contacts only do not
     * count: TRIfA can not check who calls.
     */
    private static boolean dnd_lets_calls_from_anyone_through(Context c)
    {
        try
        {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
            {
                return true;
            }
            final NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null)
            {
                return false;
            }
            if (nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            {
                // "alarms only" or "total silence": no calls at all
                return false;
            }
            final NotificationManager.Policy policy = nm.getNotificationPolicy();
            if (policy == null)
            {
                return false;
            }
            final boolean calls_allowed =
                    (policy.priorityCategories & NotificationManager.Policy.PRIORITY_CATEGORY_CALLS) != 0;
            final boolean from_anyone =
                    (policy.priorityCallSenders == NotificationManager.Policy.PRIORITY_SENDERS_ANY);
            return calls_allowed && from_anyone;
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return false;
        }
    }

    /** True if an incoming call may ring now. */
    static boolean should_ring(Context c)
    {
        if (!is_dnd_active(c))
        {
            return true;
        }
        if (!follow_dnd(c))
        {
            Log.i(TAG, "should_ring:dnd on, setting off: ring anyway");
            return true;
        }
        final boolean ring = dnd_lets_calls_from_anyone_through(c);
        Log.i(TAG, "should_ring:dnd on, setting on: ring=" + ring);
        return ring;
    }

    /**
     * True if the ringtone must break through DnD (DnD on and the setting
     * off): then it is played on the alarm sound stream.
     */
    static boolean ring_through_dnd(Context c)
    {
        return is_dnd_active(c) && (!follow_dnd(c));
    }
}
