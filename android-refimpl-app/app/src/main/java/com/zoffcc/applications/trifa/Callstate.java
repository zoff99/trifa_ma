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


import android.telecom.Call;
import android.util.Log;

import static com.zoffcc.applications.trifa.CallingActivity.set_debug_text;
import static com.zoffcc.applications.trifa.TRIFAGlobals.GLOBAL_AUDIO_BITRATE;
import static com.zoffcc.applications.trifa.TRIFAGlobals.GLOBAL_VIDEO_BITRATE;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_CODEC_H265;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_CODEC_VP8;

public class Callstate
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_100 = 100;

    private static final String TAG = "trifa.Callstate";

    /**
     * One Callstate object per call slot. Slot 0 is the call that the app
     * has always had, slot 1 is the optional second call.
     *
     * All code that used to write "Callstate.<field>" now writes
     * "Callstate.get().<field>", which is exactly slot 0. Nothing else
     * changed, so a single call behaves exactly as before.
     */
    // Only the main thread changes calls, but the video, audio and camera
    // threads read them. The array is therefore never changed in place: a
    // swap puts a whole new array here, so a reader always sees both calls
    // exactly once.
    static volatile Callstate[] SLOT = new Callstate[] { new Callstate(), new Callstate() };

    /** The call the UI is currently showing: always slot 0 for now. */
    static Callstate get()
    {
        return SLOT[0];
    }

    /** Which entry of SLOT this object is. */
    volatile int slot_index = 0;

    static
    {
        SLOT[0].slot_index = 0;
        SLOT[1].slot_index = 1;
    }

    /** The call of one slot, or null when the index is out of range. */
    static Callstate get_slot(int slot)
    {
        if ((slot < 0) || (slot >= SLOT.length))
        {
            return null;
        }
        return SLOT[slot];










    }

    /**
     * The call that belongs to this tox friend number, or null when we are
     * not in a call with that friend. This is what the AV callbacks use to
     * find out which call an incoming frame belongs to.
     */
    static Callstate get_by_friend_number(long friend_number)
    {
        if (friend_number < 0)
        {
            return null;
        }

        for (final Callstate call : SLOT)
        {
            if (!((call.state != 0) && (call.friend_number == friend_number)))
            {
                continue;
            }
            return call;

        }

        return null;
    }

    /** How many calls are running right now (0, 1 or 2). */
    static int count_active()
    {
        int n = 0;

        for (final Callstate call : SLOT)
        {
            if (!(call.state != 0))
            {
                continue;
            }
            n++;

        }

        return n;
    }

    /**
     * Make the call in "slot" the primary call (slot 0). Used when the
     * first call ends but the second one continues: the remaining call
     * simply moves into slot 0, so the whole existing single call UI and
     * pipeline keep working for it.
     *
     * Only the two calls change places, no field is copied.
     */
    static void promote_to_primary(int slot)
    {
        if ((slot <= 0) || (slot >= SLOT.length))
        {
            return;
        }

        final Callstate[] swapped = SLOT.clone();
        swapped[0] = SLOT[slot];
        swapped[slot] = SLOT[0];
        swapped[0].slot_index = 0;
        swapped[slot].slot_index = slot;
        SLOT = swapped;
    }

    /** First slot without a call, or -1 when all slots are busy. */
    static int first_free_slot()
    {
        final Callstate[] slots = SLOT;

        for (int i = 0; i < slots.length; i++)
        {
            if (!(slots[i].state == 0))
            {
                continue;
            }
            return i;

        }

        return -1;
    }

    volatile int state = 0; // 0 -> not in a call, 1 -> ringing/calling
    volatile int tox_call_state = ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_NONE.value;
    volatile boolean audio_call = false;
    volatile String friend_pubkey = "-1";
    // Tox friend number of this call. -1 when no call is active.
    // Kept next to friend_pubkey so the AV callbacks do not have to do a
    // pubkey -> number lookup on every frame.
    volatile long friend_number = -1;
    // Playback volume of THIS call, 0..100 percent. Applied in native code
    // before the two calls are mixed, so muting one call keeps the other.
    int play_gain_percent = VALUE_100;
    boolean incoming_one_on_one_call = false;
    String friend_alias_name = "";
    volatile int other_audio_enabled = 1;
    volatile int other_video_enabled = 1;
    volatile int my_audio_enabled = 1;
    volatile int my_video_enabled = 1;
    // Incoming video resolution. Written by the toxav callback thread and
    // read by the UI thread for the call-stats popup, so keep it volatile.
    volatile long frame_width_px = -1;
    volatile long frame_height_px = -1;
    volatile long ystride = -1;
    volatile long ustride = -1;
    volatile long vstride = -1;
    long audio_bitrate = GLOBAL_AUDIO_BITRATE;
    long video_bitrate = GLOBAL_VIDEO_BITRATE;
    long video_in_bitrate = 0;
    volatile long video_out_codec = VIDEO_CODEC_VP8;
    volatile long video_in_codec = VIDEO_CODEC_VP8;
    volatile int accepted_call = 0;
    // A different number for every new call. 0 means "no call". Code that
    // runs later uses it to check that its call is still the same one.
    long call_id = 0;
    // Call news with this number or a smaller one belong to an older call,
    // see CallEvents.
    volatile long first_event_number = 0;
    // true from the moment on when both sides are talking
    volatile boolean answered = false;
    long call_init_timestamp = -1L; // when it starts ringing (someone calls us)
    volatile long call_start_timestamp = -1L; // when we actually start the call (someone calls us)
    volatile long call_first_video_frame_received = -1L; // when we receive the first video frame (someone calls us)
    volatile long call_first_audio_frame_received = -1L; // when we receive the first audio frame (someone calls us)
    volatile boolean camera_opened = false;
    boolean audio_speaker = true; // true -> loudspeaker, false -> for your ear-speaker
    int audio_device = 0; // 0 -> phone, 1 -> headset, 2 -> bluetoothdevice
    long play_delay = 0;
    long java_video_play_delay = 0;
    long java_video_encoder_delay = 0;
    int java_video_encoder_first_frame_in = 1;
    long java_video_encoder_delay_start_ts = 0;
    int java_video_encoder_delay_set = 0;
    int delay_add = 0;
    long round_trip_time = 0;
    int play_buffer_entries = 0;
    boolean audio_group_active = false;
    boolean audio_ngc_group_active = false;

    /**
     * Mark this slot as used by a new call. The slot must be free, which
     * means that reset_values() ran when its last call ended.
     */
    void begin_new_call(long event_number)
    {
        // a video thread may have written into the free slot after its reset
        call_first_video_frame_received = -1;
        frame_width_px = -1;
        frame_height_px = -1;
        ystride = -1;
        ustride = -1;
        vstride = -1;

        state = 1;
        call_id = CallEvents.next_number();
        first_event_number = event_number;
    }

    void reset_values()
    {
        state = 0;
        tox_call_state = ToxVars.TOXAV_FRIEND_CALL_STATE.TOXAV_FRIEND_CALL_STATE_NONE.value;
        audio_call = false;
        set_debug_text("VIDEO");
        call_first_video_frame_received = -1;
        call_first_audio_frame_received = -1;
        call_start_timestamp = -1;
        call_init_timestamp = -1;
        Log.i(TAG, "friend_pubkey:set:001");
        friend_pubkey = "-1";
        HelperCall.native_clear_call_slot(friend_number);
        friend_number = -1;
        play_gain_percent = VALUE_100;
        incoming_one_on_one_call = false;
        friend_alias_name = "";
        other_audio_enabled = 1;
        other_video_enabled = 1;
        my_audio_enabled = 1;
        my_video_enabled = 1;
        audio_bitrate = GLOBAL_AUDIO_BITRATE;
        video_bitrate = GLOBAL_VIDEO_BITRATE;
        video_in_bitrate = 0;
        // Forget the previous call's incoming resolution, otherwise the
        // stats popup would show it before the first frame arrives.
        frame_width_px = -1;
        frame_height_px = -1;
        video_out_codec = VIDEO_CODEC_VP8;
        video_in_codec = VIDEO_CODEC_VP8;
        accepted_call = 0;
        call_id = 0;
        first_event_number = 0;
        answered = false;
        audio_speaker = true;
        audio_device = 0;
        play_delay = 0;
        java_video_play_delay = 0;
        java_video_encoder_delay = 0;
        java_video_encoder_first_frame_in = 1;
        java_video_encoder_delay_set = 0;
        java_video_encoder_delay_start_ts = 0;
        delay_add = 0;
        round_trip_time = 0;
        play_buffer_entries = 0;
        audio_group_active = false;
        audio_ngc_group_active = false;
        HelperCall.update_av_active_flag();
    }

    public static String codec_to_str(long v)
    {
        if (v == VIDEO_CODEC_VP8)
        {
            return "VP8";
        }
        else if (v == VIDEO_CODEC_H265)
        {
            return "HEVC";
        }
        else
        {
            return "H264";
        }
    }
}
