/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2017 Zoff <zoff@zoff.cc>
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

/**
 * Small helpers around call handling. Everything that has to do with
 * "how many calls are running" lives here, so the rest of the code has
 * exactly one place to look at.
 *
 * This is the starting point for two simultaneous video calls. For now
 * MAX_CALLS is 1 and every helper reproduces today's single call
 * behavior exactly.
 */
public class HelperCall
{
    private static final String TAG = "trifa.HelperCall";

    /** Hard upper limit of simultaneous one-on-one calls. */
    static final int MAX_CALLS = 1;

    /**
     * Tell the native layer whether a call is running. It only uses this
     * to decide how fast the toxav iterate threads should run.
     */
    static void update_av_active_flag()
    {
        try
        {
            int active = 0;

            if (Callstate.count_active() > 0)
            {
                active = 1;
            }

            MainActivity.set_av_call_status(active);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Tell the native layer which call slot this friend belongs to, so
     * incoming audio and video land in the right buffers.
     * Needs the jni-c-toxcore patches 0002 and 0003.
     */
    static void native_set_call_slot(long friend_number, int slot)
    {
        try
        {
            if (friend_number < 0)
            {
                return;
            }

            Log.i(TAG, "native_set_call_slot:friend=" + friend_number + " slot=" + slot);
            MainActivity.set_call_slot(friend_number, slot);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Set the playback volume of one call. 100 is normal, 0 is muted.
     * The master volume rail is separate and still affects both calls.
     * Needs the jni-c-toxcore patch 0007.
     */
    static void set_call_play_gain(Callstate call, int percent)
    {
        try
        {
            if (call == null)
            {
                return;
            }

            if (percent < 0)
            {
                percent = 0;
            }

            if (percent > 100)
            {
                percent = 100;
            }

            call.play_gain_percent = percent;
            MainActivity.set_call_audio_play_gain(call.slot_index, percent);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /** Remove a friend from the native call slot table (call ended). */
    static void native_clear_call_slot(long friend_number)
    {
        try
        {
            if (friend_number < 0)
            {
                return;
            }

            Log.i(TAG, "native_clear_call_slot:friend=" + friend_number);
            MainActivity.set_call_slot(friend_number, -1);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * End ONE call. The other call keeps running: the audio system, the
     * camera and the encoder are only torn down when the last call ends.
     *
     * @param slot        which call slot to end
     * @param send_cancel true when we hang up, false when the peer already
     *                    ended the call
     */
    static void end_call_slot(int slot, boolean send_cancel)
    {
        try
        {
            final Callstate call = Callstate.get_slot(slot);

            if (call == null)
            {
                return;
            }

            if (call.state == 0)
            {
                return;
            }

            final long fn = call.friend_number;
            Log.i(TAG, "end_call_slot:slot=" + slot + " friend=" + fn + " cancel=" + send_cancel);

            if ((send_cancel) && (fn >= 0))
            {
                try
                {
                    MainActivity.toxav_call_control(fn, ToxVars.TOXAV_CALL_CONTROL.TOXAV_CALL_CONTROL_CANCEL.value);
                }
                catch (Throwable e)
                {
                    e.printStackTrace();
                }
            }

            if (slot != 0)
            {
                SecondCallVideo.release();
            }

            // clears the state and the native slot mapping
            call.reset_values();
            update_av_active_flag();

            if (Callstate.count_active() == 0)
            {
                // last call is gone, do the full teardown as before
                CallingActivity.stop_active_call();
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Call state changes of the second call. Only that call is affected,
     * the first call and the shared audio system are left alone.
     */
    static void on_second_call_state(long friend_number, int new_state)
    {
        try
        {
            final Callstate call = Callstate.get_by_friend_number(friend_number);

            if (call == null)
            {
                return;
            }

            final int old_state = call.tox_call_state;
            call.tox_call_state = new_state;

            final boolean finished =
                (new_state & ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_FINISHED.value) > 0;
            final boolean error =
                (new_state & ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_ERROR.value) > 0;
            final boolean gone = (old_state > ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_NONE.value) &&
                                 (new_state == ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_NONE.value);

            if ((finished) || (error) || (gone))
            {
                Log.i(TAG, "on_second_call_state:ending slot=" + call.slot_index + " state=" + new_state);
                end_call_slot(call.slot_index, false);
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * A call arrived while we are already in a call. Today we ignore it,
     * but we log it so the situation is visible in logcat. Later patches
     * put the second call into a free call slot here.
     */
    static void on_second_incoming_call(long friend_number)
    {
        Log.i(TAG, "second incoming call from friend " + friend_number + " ignored, MAX_CALLS=" + MAX_CALLS);
    }
}
