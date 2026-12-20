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

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int PERCENT_MAX = 100;
    private static final int LOG_FIRST_N = 20;
    private static final int LOG_EVERY_N = 250;

    private static final String TAG = "trifa.HelperCall";

    /** Hard upper limit of simultaneous one-on-one calls. */
    static final int MAX_CALLS = 2;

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

            if (percent > PERCENT_MAX)
            {
                percent = PERCENT_MAX;
            }

            call.play_gain_percent = percent;
            Log.i(TAG, "AUDIO_DBG:set_call_play_gain slot=" + call.slot_index + " friend=" + call.friend_number +
                       " percent=" + percent);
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
     * Does ANY running call want our camera right now?
     *
     * The camera is shared, so the capture callback must not ask only
     * slot 0. While the first call was still ringing (tox_call_state NONE)
     * it blocked the camera for a second call that was already running,
     * and after a promotion a stale slot 0 state could block it too.
     */
    static boolean outgoing_video_wanted()
    {
        try
        {
            for (final Callstate call : Callstate.SLOT)
            {
                if (!((call.state != 0) && (call.friend_number >= 0) && (call.accepted_call == 1) &&
                    (call.my_video_enabled == 1)))
                {
                    continue;
                }
                return true;

            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        return false;
    }

    /** Same, but the call must also be past the "not started yet" state. */
    static boolean outgoing_video_active()
    {
        try
        {
            for (final Callstate call : Callstate.SLOT)
            {
                if ((call.state == 0) || (call.friend_number < 0) || (call.accepted_call != 1) ||
                    (call.my_video_enabled != 1))
                {
                    continue;
                }

                if ((call.tox_call_state == ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_NONE.value) ||
                    (call.tox_call_state == ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_ERROR.value) ||
                    (call.tox_call_state == ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_FINISHED.value))
                {
                    continue;
                }

                return true;
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        return false;
    }

    /**
     * Does the outgoing video of the running calls use H264?
     *
     * There is only ONE camera and ONE hardware encoder, shared by both
     * calls, so "which format do we feed the encoder with?" is a property
     * of the encoder and not of a single call. Asking only slot 0 broke
     * whenever slot 0 had not received its ENCODER_IN_USE message yet, or
     * right after a promotion: the encoder stopped being fed and the
     * remaining call sent no video.
     *
     * If any running call reports H264 we use the H264 path.
     */
    static boolean outgoing_uses_h264()
    {
        try
        {
            for (final Callstate call : Callstate.SLOT)
            {
                if (!((call.state != 0) && (call.video_out_codec == TRIFAGlobals.VIDEO_CODEC_H264)))
                {
                    continue;
                }
                return true;

            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        return false;
    }

    /**
     * Names of all running calls for the ongoing call notification,
     * for example "Anna" or "Anna + Ben".
     */
    static String active_call_names()
    {
        String names = "";

        try
        {
            for (final Callstate call : Callstate.SLOT)
            {
                if (call.state == 0)
                {
                    continue;
                }

                if (names.length() > 0)
                {
                    names = names + " + ";
                }

                names = names + call.friend_alias_name;
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        return names;
    }

    /**
     * Can we reach this friend right now? This asks toxcore itself. The
     * online flags in the database can be old, and they also count friends
     * who can only get messages through a relay.
     */
    static boolean is_friend_connected(final long friend_number)
    {
        try
        {
            return MainActivity.tox_friend_get_connection_status(friend_number) !=
                   ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE.value;
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        return false;
    }

    private static int audio_log_counter = 0;

    /**
     * Debug log for the incoming (mixed) audio. Logs the first 20 frames,
     * then every 250th frame, so logcat does not overflow. Search logcat
     * for "AUDIO_DBG".
     *
     * @param where short name of the place that calls this
     */
    static void log_incoming_audio(final String where, final long friend_number, final long sample_count,
                                   final int channels, final long sampling_rate)
    {
        try
        {
            audio_log_counter++;

            if ((audio_log_counter > LOG_FIRST_N) && ((audio_log_counter % LOG_EVERY_N) != 0))
            {
                return;
            }

            final Callstate[] slots = Callstate.SLOT;
            final StringBuilder text = new StringBuilder();
            text.append("AUDIO_DBG:").append(where);
            text.append(" n=").append(audio_log_counter);
            text.append(" friend=").append(friend_number);
            text.append(" samples=").append(sample_count);
            text.append(" ch=").append(channels);
            text.append(" rate=").append(sampling_rate);
            text.append(" active=").append(Callstate.count_active());
            text.append(" any_audio=").append(any_call_sends_audio());
            text.append(" friend_has_call=").append(Callstate.get_by_friend_number(friend_number) != null);

            for (int i = 0; i < slots.length; i++)
            {
                final Callstate call = slots[i];
                text.append(" | slot").append(i);
                text.append(" idx=").append(call.slot_index);
                text.append(" state=").append(call.state);
                text.append(" friend=").append(call.friend_number);
                text.append(" accepted=").append(call.accepted_call);
                text.append(" tox_state=").append(call.tox_call_state);
                text.append(" other_audio=").append(call.other_audio_enabled);
                text.append(" gain=").append(call.play_gain_percent);
                text.append(" first_audio=").append(call.call_first_audio_frame_received);
            }

            Log.i(TAG, text.toString());
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Does ANY running call send us audio? The native code mixes the audio
     * of both calls into one playback stream, so the playback must not
     * depend on the call in slot 0 alone.
     */
    static boolean any_call_sends_audio()
    {
        for (final Callstate call : Callstate.SLOT)
        {
            if (!((call.state != 0) && (call.other_audio_enabled != 0)))
            {
                continue;
            }
            return true;

        }

        return false;
    }

    /**
     * Both sides are talking now. The call duration counts from the first
     * time this happens, later camera on/off news must not restart it.
     */
    static void mark_answered(final Callstate call)
    {
        if (!call.answered)
        {
            call.answered = true;
            call.call_start_timestamp = System.currentTimeMillis();
        }
    }

    // FLOW call | out | proc | accept -> native toxav_answer + Callstate + UI
    /**
     * Tell toxav that we take the call of this slot. The screen is not
     * touched here.
     *
     * @return true if toxav accepted our answer
     */
    static boolean accept_call(final Callstate call)
    {
        try
        {
            long video_bit_rate = TRIFAGlobals.GLOBAL_VIDEO_BITRATE;

            if (call.audio_call)
            {
                video_bit_rate = 0;
            }

            // FLOW call | out | nat | toxav_answer
            final int res = MainActivity.toxav_answer(call.friend_number, TRIFAGlobals.GLOBAL_AUDIO_BITRATE,
                                                      video_bit_rate);
            Log.i(TAG, "accept_call:friend=" + call.friend_number + " res=" + res);

            if (res != 1)
            {
                return false;
            }

            // The call counts as active right away, before the toxcore state
            // callback arrives. Otherwise the shared camera gate can still
            // see NONE and skip outgoing video.
            call.tox_call_state = ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_SENDING_V.value;
            call.accepted_call = 1;
            mark_answered(call);
            return true;
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        return false;
    }

    // FLOW call | out | proc | place outgoing call -> native toxav_call
    /**
     * Call the friend of a slot that was just set up for an outgoing call.
     * This happens at once, on the main thread, so a hang up can never come
     * before the call request.
     *
     * @return false if there is no call now, the caller must free the slot
     */
    static boolean place_call(final Callstate call)
    {
        try
        {
            if (send_call_request(call))
            {
                return true;
            }

            // toxav refused. Most likely it already has a call with this
            // friend that we did not know about.

            // 1. the friend is calling us at this very moment: answer him
            if (accept_call(call))
            {
                return true;
            }

            // 2. an old call is left over: remove it and call again
            send_call_cancel(call.friend_number);
            return send_call_request(call);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        return false;
    }

    private static boolean send_call_request(final Callstate call)
    {
        long video_bit_rate = TRIFAGlobals.GLOBAL_VIDEO_BITRATE;

        if (call.audio_call)
        {
            video_bit_rate = 0;
        }

        // taken before toxav_call(), so its answer counts as newer and an
        // invite that is still waiting to be handled counts as older
        call.first_event_number = CallEvents.next_number();

        // FLOW call | out | nat | toxav_call
        final int res = MainActivity.toxav_call(call.friend_number, TRIFAGlobals.GLOBAL_AUDIO_BITRATE,
                                                video_bit_rate);
        Log.i(TAG, "send_call_request:friend=" + call.friend_number + " res=" + res);

        return res == 1;
    }

    // FLOW call | out | proc | accept + switch CallingActivity UI
    /** Accept a call and let the screen show that it is running. */
    static boolean accept_call_and_update_screen(final Callstate call)
    {
        if (!accept_call(call))
        {
            return false;
        }

        try
        {
            if (call.slot_index == 0)
            {
                CallingActivity.on_call_started_actions();
            }
        }
        catch (Throwable e)
        {
            // the call screen may still be opening, it reads the state itself
            e.printStackTrace();
        }

        CallingActivity.update_second_call_tile();
        return true;
    }

    /**
     * A friend calls us although we already have a call with him in one of
     * our slots. toxav only reports an incoming call when it has no call
     * with that friend. So our slot is out of date: for example we called
     * him while he was not really reachable, and now he calls us.
     */
    private static void on_invite_from_friend_in_call(final Callstate call, final int audio_enabled,
                                                      final int video_enabled, final long event_number)
    {
        if (event_number <= call.first_event_number)
        {
            // an old invite, our call to him is newer
            return;
        }

        Log.i(TAG, "on_invite_from_friend_in_call:friend=" + call.friend_number +
                   " accepted=" + call.accepted_call);

        call.first_event_number = event_number;
        call.tox_call_state = ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_NONE.value;
        call.other_audio_enabled = audio_enabled;
        call.other_video_enabled = video_enabled;

        if (call.accepted_call != 1)
        {
            // it was ringing already, he just calls again: keep ringing
            call.audio_call = (video_enabled == 0);
            call.call_init_timestamp = System.currentTimeMillis();
            CallingActivity.update_second_call_tile();
            return;
        }

        // We called him, or we were talking with him: we want this call.
        if (!accept_call_and_update_screen(call))
        {
            end_call_slot(call.slot_index, true);
        }
    }

    /**
     * Group audio keeps some of its flags in the first call slot. When it
     * stops it may clear that slot, but never while a one on one call is in
     * it: that call would vanish here and keep running at the friend.
     */
    static void reset_call_slot_after_group_audio()
    {
        try
        {
            if (Callstate.get().state == 0)
            {
                Callstate.get().reset_values();
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /** How often send_call_cancel() asks toxav before it gives up. */
    private static final int CANCEL_MAX_TRIES = 3;

    /**
     * Tell toxav and the friend that the call is over.
     *
     * toxav refuses this while it is busy for a moment, so we ask again
     * right away. If it still refuses, the left over call is cleaned up
     * later: by its next state change, or by our next call to the friend.
     */
    static void send_call_cancel(final long friend_number)
    {
        try
        {
            if (friend_number < 0)
            {
                return;
            }

            for (int i = 0; i < CANCEL_MAX_TRIES; i++)
            {
                final int res = MainActivity.toxav_call_control(friend_number,
                                                                ToxVars.TOXAV_CALL_CONTROL.TOXAV_CALL_CONTROL_CANCEL.value);

                if (res == 1)
                {
                    return;
                }

                Thread.yield();
            }

            // "false" also means that there was nothing to cancel
            Log.i(TAG, "send_call_cancel:nothing cancelled for friend " + friend_number);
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
        // A call in this slot is ending (peer hung up, friend went offline,
        // or we cancel it). Remove a possibly still ringing "Incoming call"
        // notification, its full screen intent must not survive the call.
        HelperIncomingCallNotification.cancel(MainActivity.context_s);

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

            release_call_slot(slot, send_cancel, call);

            if (Callstate.count_active() == 0)
            {
                // Last call is gone. Stopping the service also removes the
                // notification, and then does the full teardown.
                CallAudioService.stop_me(false);
            }
            else if (slot == 0)
            {
                // The first call ended but the second one is still running.
                // Move it into slot 0 so the normal call screen, the normal
                // video pipeline and the notification keep working for it.
                final Callstate remaining = Callstate.get_slot(1);

                if ((remaining != null) && (remaining.state != 0))
                {
                    final long remaining_friend = remaining.friend_number;
                    Callstate.promote_to_primary(1);
                    native_set_call_slot(remaining_friend, 0);
                    SecondCallVideo.release();
                    MainActivity.forget_main_video_picture();

                    // The main video pipeline still holds the buffer and
                    // the resolution of the call that just ended. Forget
                    // them, so the next frame of the promoted call goes
                    // through allocate_video_buffer_1() again. Without
                    // this the main view kept the old buffer and stayed
                    // black (or showed a wrongly sized frame).
                    Callstate.get().call_first_video_frame_received = -1;
                    Callstate.get().frame_width_px = -1;
                    Callstate.get().frame_height_px = -1;
                    Callstate.get().ystride = -1;
                    Callstate.get().ustride = -1;
                    Callstate.get().vstride = -1;
                    set_call_play_gain(Callstate.get(), Callstate.get().play_gain_percent);
                    CallingActivity.refresh_after_call_promotion();
                    CallingActivity.update_second_call_tile();
                    Log.i(TAG, "end_call_slot:promoted friend " + remaining_friend + " to slot 0" +
                          " accepted=" + Callstate.get().accepted_call +
                          " my_video=" + Callstate.get().my_video_enabled +
                          " out_codec=" + Callstate.get().video_out_codec +
                          " tox_state=" + Callstate.get().tox_call_state +
                          " h264=" + outgoing_uses_h264() +
                          " cam=" + outgoing_video_active());
                }
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /** Part of end_call_slot(): clears the call state and the native slot. */
    private static void release_call_slot(final int slot, final boolean send_cancel, final Callstate call) throws Throwable
    {
        final long fn = call.friend_number;
        Log.i(TAG, "end_call_slot:slot=" + slot + " friend=" + fn + " cancel=" + send_cancel);

        if (send_cancel)
        {
            send_call_cancel(fn);
        }

        // clears the state and the native slot mapping
        call.reset_values();
        update_av_active_flag();

        // only now, so that a frame in flight cannot create it again
        if (slot != 0)
        {
            SecondCallVideo.release();
        }

        if (slot == 0)
        {
            MainActivity.forget_main_video_picture();
        }

        // The notification must not keep showing the ended call.
        CallAudioService.update_call_names();

        // The second call tile and the ringing banner must always be
        // refreshed, no matter which slot ended and who ended it.
        // Without this the tile stayed on screen when the peer hung
        // up the second call.
        CallingActivity.update_second_call_tile();
    }

    /** Only "finished" and "error" mean that a call does not exist anymore. */
    static boolean is_call_over(final int tox_state)
    {
        final int over = ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_FINISHED.value |
                         ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_ERROR.value;

        return (tox_state & over) != 0;
    }

    // FLOW call | in | proc | call state change without active call -> cleanup
    /**
     * toxav reports news about a call that we do not have. Unless that news
     * says the call is over, the friend still thinks that he is in a call
     * with us, for example because an earlier hang up was refused. Hang up.
     */
    static void on_state_without_call(final long friend_number, final int tox_state)
    {
        if (is_call_over(tox_state))
        {
            return;
        }

        Log.i(TAG, "on_state_without_call:hanging up on friend " + friend_number + " state=" + tox_state);
        send_call_cancel(friend_number);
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

            if (is_call_over(new_state))
            {
                Log.i(TAG, "on_second_call_state:ending slot=" + call.slot_index + " state=" + new_state);
                end_call_slot(call.slot_index, false);
                return;
            }

            // a state of "none" means paused, the call is not over
            call.tox_call_state = new_state;

            // The peer answered our second call, or turned his camera on
            // or off. Keep the call type and the tile in sync with that.
            final boolean sending_audio =
                (new_state & ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_SENDING_A.value) > 0;
            final boolean sending_video =
                (new_state & ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_SENDING_V.value) > 0;
            final boolean accepting =
                (new_state & (ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_ACCEPTING_A.value +
                              ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_ACCEPTING_V.value)) > 0;

            if (sending_audio || sending_video || accepting)
            {
                call.other_audio_enabled = sending_audio ? 1 : 0;
                call.other_video_enabled = sending_video ? 1 : 0;
                call.audio_call = !sending_video;

                call.accepted_call = 1;
                mark_answered(call);
                CallingActivity.update_second_call_tile();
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
    static void on_second_incoming_call(final long friend_number, final int audio_enabled, final int video_enabled,
                                        final long event_number)
    {
        Log.i(TAG, "second incoming call from friend " + friend_number + " MAX_CALLS=" + MAX_CALLS);

        if (MAX_CALLS < 2)
        {
            // still disabled, exactly the old behavior
            return;
        }

        try
        {
            final Callstate existing = Callstate.get_by_friend_number(friend_number);

            if (existing != null)
            {
                // one friend must never use both call slots
                on_invite_from_friend_in_call(existing, audio_enabled, video_enabled, event_number);
                return;
            }

            final int slot = Callstate.first_free_slot();

            if (slot < 0)
            {
                // Both slots are busy. Tell the caller instead of letting
                // him ring forever against a phone that never answers.
                Log.i(TAG, "second incoming call: no free slot, rejecting friend " + friend_number);

                send_call_cancel(friend_number);
                return;
            }

            final Callstate call = Callstate.get_slot(slot);

            if (call == null)
            {
                return;
            }

            call.reset_values();
            call.begin_new_call(event_number);
            call.incoming_one_on_one_call = true;
            call.accepted_call = 0;
            call.audio_call = (video_enabled == 0);
            call.friend_number = friend_number;
            call.friend_pubkey = HelperFriend.tox_friend_get_public_key__wrapper(friend_number);
            call.friend_alias_name = HelperFriend.get_friend_name_from_pubkey(call.friend_pubkey);
            call.other_audio_enabled = audio_enabled;
            call.other_video_enabled = video_enabled;
            call.my_audio_enabled = 1;
            call.my_video_enabled = 1;
            call.audio_speaker = true;
            call.call_init_timestamp = System.currentTimeMillis();

            native_set_call_slot(friend_number, slot);
            set_call_play_gain(call, PERCENT_MAX);
            update_av_active_flag();

            Log.i(TAG, "second incoming call: ringing in slot " + slot + " name=" + call.friend_alias_name);
            CallAudioService.update_call_names();
            CallingActivity.show_second_call_banner();
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * May the user add another call from the call screen right now?
     *
     * Yes, only if all of these are true:
     *   1. exactly one call is running (the maximum is MAX_CALLS = 2)
     *   2. that call was accepted
     *   3. the friend has really picked up, so the call is connected
     */
    static boolean can_add_call()
    {
        try
        {
            if (MAX_CALLS < 2)
            {
                return false;
            }

            if (Callstate.count_active() != 1)
            {
                return false;
            }

            // a single running call is always in slot 0
            final Callstate call = Callstate.get();

            if ((call.state == 0) || (call.accepted_call != 1))
            {
                return false;
            }

            return is_call_connected(call);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return false;
    }

    /** A call is connected when tox reports a state other than these three. */
    private static boolean is_call_connected(final Callstate call)
    {
        final int state = call.tox_call_state;

        if (state == ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_NONE.value)
        {
            // still ringing
            return false;
        }

        if (state == ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_ERROR.value)
        {
            return false;
        }

        if (state == ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_FINISHED.value)
        {
            return false;
        }
        return true;










    }

    /**
     * Start an outgoing call while another call is already running.
     * The running call is not touched, the new call uses the free slot.
     *
     * @return true if the new call was started, false if it was not
     */
    static boolean start_second_outgoing_call(final long friend_number, final boolean audio_only)
    {
        try
        {
            if (MAX_CALLS < 2)
            {
                return false;
            }

            // One friend must never use both call slots. The second
            // toxav_call would fail, and cleaning up after that failure
            // would also remove the slot mapping of the running call.
            if (Callstate.get_by_friend_number(friend_number) != null)
            {
                Log.i(TAG, "start_second_outgoing_call:already in a call with friend " + friend_number);
                return false;
            }

            if (!is_friend_connected(friend_number))
            {
                Log.i(TAG, "start_second_outgoing_call:friend is offline " + friend_number);
                return false;
            }

            final int slot = Callstate.first_free_slot();

            if (slot < 0)
            {
                Log.i(TAG, "start_second_outgoing_call:no free slot");
                return false;
            }

            final Callstate call = Callstate.get_slot(slot);

            if (call == null)
            {
                return false;
            }

            call.reset_values();
            // taken before toxav_call(), so its answer counts as newer
            call.begin_new_call(CallEvents.next_number());
            call.accepted_call = 1;
            call.incoming_one_on_one_call = false;
            call.audio_call = audio_only;
            call.friend_number = friend_number;
            call.friend_pubkey = HelperFriend.tox_friend_get_public_key__wrapper(friend_number);
            call.friend_alias_name = HelperFriend.get_friend_name_from_pubkey(call.friend_pubkey);
            call.other_audio_enabled = 1;
            call.other_video_enabled = 1;
            call.my_audio_enabled = 1;
            call.my_video_enabled = 1;
            call.audio_speaker = true;
            call.call_init_timestamp = System.currentTimeMillis();

            native_set_call_slot(friend_number, slot);
            set_call_play_gain(call, PERCENT_MAX);
            update_av_active_flag();

            if (!place_call(call))
            {
                call.reset_values();
                update_av_active_flag();
                return false;
            }

            CallAudioService.update_call_names();
            CallingActivity.update_second_call_tile();
            return true;
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        return false;
    }

    /** Accept the ringing second call. */
    static void answer_second_call(int slot)
    {
        try
        {
            final Callstate call = Callstate.get_slot(slot);

            if ((call == null) || (call.state == 0) || (call.accepted_call == 1))
            {
                return;
            }

            accept_call_and_update_screen(call);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Swap the two running calls: the bottom call becomes the top/main
     * call (slot 0), the old top call becomes the bottom call (slot 1).
     * This reuses the promotion idea, but no call is ended and the shared
     * camera/encoder is not restarted.
     */
    static void swap_call_slots()
    {
        try
        {
            if (Callstate.count_active() < 2)
            {
                return;
            }

            final Callstate top = Callstate.get_slot(0);
            final Callstate bottom = Callstate.get_slot(1);

            if ((top == null) || (bottom == null) || (top.state == 0) || (bottom.state == 0))
            {
                return;
            }

            if ((top.accepted_call != 1) || (bottom.accepted_call != 1))
            {
                return;
            }

            final long top_friend = top.friend_number;
            final long bottom_friend = bottom.friend_number;
            final int top_gain = top.play_gain_percent;
            final int bottom_gain = bottom.play_gain_percent;
            // loudspeaker or earpiece is a setting of the phone, not of one
            // call, so both calls must keep the value that is used now
            final boolean speaker_is_on = top.audio_speaker;

            Callstate.promote_to_primary(1);
            top.audio_speaker = speaker_is_on;
            bottom.audio_speaker = speaker_is_on;
            native_set_call_slot(bottom_friend, 0);
            native_set_call_slot(top_friend, 1);

            // The tile renderer shows a different call now.
            SecondCallVideo.release();
            MainActivity.forget_main_video_picture();

            // Playback gain is per native slot, so re-apply it after the
            // swap or the two calls would inherit each other's volume.
            set_call_play_gain(Callstate.get_slot(0), bottom_gain);
            set_call_play_gain(Callstate.get_slot(1), top_gain);

            // The main video pipeline still holds the old top call's
            // buffer/resolution. Forget it so the next frame of the new
            // top call allocates cleanly.
            final Callstate new_top = Callstate.get();
            new_top.call_first_video_frame_received = -1;
            new_top.frame_width_px = -1;
            new_top.frame_height_px = -1;
            new_top.ystride = -1;
            new_top.ustride = -1;
            new_top.vstride = -1;

            CallAudioService.update_call_names();
            CallingActivity.refresh_after_call_promotion();
            CallingActivity.update_second_call_tile();

            Log.i(TAG, "swap_call_slots:top friend=" + bottom_friend + " bottom friend=" + top_friend);
            Log.i(TAG, "AUDIO_DBG:swap slot0 friend=" + Callstate.get_slot(0).friend_number +
                       " slot0 other_audio=" + Callstate.get_slot(0).other_audio_enabled +
                       " slot0 gain=" + Callstate.get_slot(0).play_gain_percent +
                       " slot1 friend=" + Callstate.get_slot(1).friend_number +
                       " slot1 other_audio=" + Callstate.get_slot(1).other_audio_enabled +
                       " slot1 gain=" + Callstate.get_slot(1).play_gain_percent);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /** Decline the ringing second call, the first call is not affected. */
    static void decline_second_call(int slot)
    {
        end_call_slot(slot, true);
        CallingActivity.update_second_call_tile();
    }
}
