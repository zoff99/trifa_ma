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

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.util.Log;

import com.zoffcc.applications.nativeaudio.NativeAudio;

import java.nio.ByteBuffer;

import static com.zoffcc.applications.trifa.MainActivity.PREF__X_eac_delay_ms;
import static com.zoffcc.applications.trifa.MainActivity.PREF__X_audio_play_buffer_custom;
import static com.zoffcc.applications.trifa.MainActivity.PREF__use_native_audio_play;
import static com.zoffcc.applications.trifa.MainActivity.audio_manager_s;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf01;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf02;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf03;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf04;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf05;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf06;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf_count_max;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_factor;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_iter;

public class AudioReceiver extends Thread
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int SLEEP_MS_DEF = 50;
    private static final int SAMPLE_RATE = 48000;
    private static final int IDLE_SLEEP_MS = 300;
    private static final int BUF_SIZE_MIN = 20;
    private static final int ITER_MS_LOW = 20;
    private static final int FACTOR_SLOW = 20;
    private static final int BUF_SIZE_MAX = 10000;
    private static final int FACTOR_DEF = 10;
    private static final int BUFS_PER_SEC = 10;
    private static final float MS_PER_SEC_F = 1000.0f;
    private static final int ITER_MS_HIGH = 60;
    private static final int FACTOR_FAST = 5;
    private static final int BUF_BYTES_MIN = 3840;
    private static final int CUSTOM_BUF_MAX = 500000;

    static final String TAG = "trifa.AudioReceiver";
    static boolean stopped = true;
    static boolean finished = true;

    static final int FORMAT = AudioFormat.ENCODING_PCM_16BIT;
    static final long SMAPLINGRATE_TOX = 48000; // 16000;
    static long sampling_rate_ = SMAPLINGRATE_TOX;
    static int channels_ = 1;

    static boolean native_audio_engine_running = false;

    static int sleep_millis = SLEEP_MS_DEF; // TODO: hardcoded is bad!!!!
    final static int buffer_multiplier = 4;
    static int buffer_size = SAMPLE_RATE * 2 * 2 * buffer_multiplier; // TODO: hardcoded is bad!!!!
    AudioTrack track = null;

    public AudioReceiver()
    {
        stopped = false;
        finished = false;
        start();
    }

    // FLOW av-audio | in | proc | audio playback thread writes PCM to AudioTrack
    @Override
    public void run()
    {
        Log.i(TAG, "Running Audio Thread [IN]");
        track = null;

        try
        {
            this.setName("AudioReceiver");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        start_native_audio_player();


        if (PREF__use_native_audio_play)
        {
            while (!stopped)
            {
                try
                {
                    Thread.sleep(IDLE_SLEEP_MS);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    Log.i(TAG, "audio_play:recthr:EE2:" + e.getMessage());
                }
            }
        }

        finished = true;
        Log.i(TAG, "Audio Thread [IN]:finished");
    }

    /** Part of run(): sets up the native audio engine and the play buffers. */
    private void start_native_audio_player()
    {
        try
        {
            try
            {
                if (PREF__use_native_audio_play)
                {
                    // NativeAudio.sampling_rate = 48000;
                    // NativeAudio.channel_count = 2;

                    NativeAudio.createEngine(NativeAudio.n_audio_in_buffer_max_count);

                    native_audio_engine_running = true;

                    int sampleRate = NativeAudio.sampling_rate;
                    int channels = NativeAudio.channel_count;

                    System.out.println("NativeAudio:[2]sampleRate=" + sampleRate + " channels=" + channels);

                    reinit_audio_play_buffers(sampleRate, channels);

                    debug__audio_play_buf_count_max = NativeAudio.n_audio_in_buffer_max_count;

                    NativeAudio.createBufferQueueAudioPlayer(sampleRate, channels, NativeAudio.n_audio_in_buffer_max_count,
                                                             PREF__X_eac_delay_ms);

                    // The playback rnnoise state is created together with the
                    // audio player above, so apply the noise suppression
                    // preference here too. If it is not applied now, the flag
                    // stays 0 and incoming audio is played back unfiltered.
                    try
                    {
                        if (MainActivity.PREF__rnnoise_active)
                        {
                            NativeAudio.set_rnnoise_playback_active(1);
                        }
                        else
                        {
                            NativeAudio.set_rnnoise_playback_active(0);
                        }
                    }
                    catch (Throwable t)
                    {
                        // native audio may not be ready; OFF is the safe default
                        t.printStackTrace();
                    }

                    // Select the noise suppression engine for the incoming
                    // audio (0 = RNNoise, 1 = WebRTC NSx). The choice lives
                    // in NativeAudio.playback_ns_engine, so switching engines
                    // is a one line change there. If this call fails, the
                    // native default (RNNoise) stays active.
                    try
                    {
                        NativeAudio.set_playback_ns_engine(NativeAudio.playback_ns_engine);
                    }
                    catch (Throwable t)
                    {
                        // native audio may not be ready; keep the native default
                        t.printStackTrace();
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void close()
    {
        stopped = true;

        native_audio_engine_running = false;
        NativeAudio.StopPCM16();
        NativeAudio.StopREC();
        NativeAudio.shutdownEngine();

        System.out.println("NativeAudio:shutdown");
    }

    public static void reinit_audio_play_buffers(int sampleRate, int channels)
    {
        int channel_config = AudioFormat.CHANNEL_OUT_MONO;
        if (channels == 2)
        {
            channel_config = AudioFormat.CHANNEL_OUT_STEREO;

        }
        calc_play_buffer_sizes(sampleRate, channels, channel_config);

        if (NativeAudio.n_buf_size_in_bytes< BUF_BYTES_MIN)
        {
            NativeAudio.n_buf_size_in_bytes = BUF_BYTES_MIN;
        }

        if (PREF__X_audio_play_buffer_custom > 0)
        {
            if (PREF__X_audio_play_buffer_custom < CUSTOM_BUF_MAX)
            {
                NativeAudio.n_buf_size_in_bytes = PREF__X_audio_play_buffer_custom;
            }
        }

        float interate_ms =
                MS_PER_SEC_F / ((float) sampleRate / (((float) NativeAudio.n_buf_size_in_bytes / 2.0f) / (float) channels));
        NativeAudio.n_buf_iterate_ms = (int) interate_ms;
        Log.i(TAG, "audio_play:read:init:interate_ms=" + interate_ms);

        debug__audio_play_iter = NativeAudio.n_buf_iterate_ms;
        debug__audio_play_buf06 = NativeAudio.n_buf_size_in_bytes;

        for (int i = 0; i < NativeAudio.n_audio_in_buffer_max_count; i++)
        {
            NativeAudio.n_audio_buffer[i] = ByteBuffer.allocateDirect(NativeAudio.n_buf_size_in_bytes);
            NativeAudio.n_bytes_in_buffer[i] = 0;
            Log.i(TAG, "audio_play:read:init:n_audio_buffer:bufnum=" + i + " size in bytes=" +
                       NativeAudio.n_buf_size_in_bytes);
            NativeAudio.set_JNI_audio_buffer(NativeAudio.n_audio_buffer[i], NativeAudio.n_buf_size_in_bytes, i);
        }

        NativeAudio.n_cur_buf = 0;
        for (int i = 0; i < NativeAudio.n_audio_in_buffer_max_count; i++)
        {
            NativeAudio.n_bytes_in_buffer[i] = 0;
        }

    }

    /** Part of reinit_audio_play_buffers(): works out the audio play buffer sizes for this device. */
    private static void calc_play_buffer_sizes(final int sampleRate, final int channels, final int channel_config)
    {
        try
        {
            int buffer_size22 = AudioTrack.getMinBufferSize(sampleRate, channel_config, FORMAT);
            Log.i(TAG, "audio_play:read:init min buffer size(x)=" + buffer_size);
            Log.i(TAG, "audio_play:read:init min buffer size(2)=" + buffer_size22);
            int buffer_size33 = -1;

            debug__audio_play_buf01 = buffer_size;
            debug__audio_play_buf02 = buffer_size22;

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.JELLY_BEAN_MR1)
            {
                String sampleRateStr = null;

                try
                {
                    sampleRateStr = audio_manager_s.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE); // in decimal Hz
                    int sampleRate__ = Integer.parseInt(sampleRateStr);
                    Log.i(TAG, "audio_play:PROPERTY_OUTPUT_SAMPLE_RATE=" + sampleRate__);

                    String framesPerBuffer = audio_manager_s.getProperty(
                            AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER); // in decimal PCM frames
                    int framesPerBufferInt = Integer.parseInt(framesPerBuffer);
                    Log.i(TAG, "audio_play:PROPERTY_OUTPUT_FRAMES_PER_BUFFER=" + framesPerBufferInt);

                    int buffer_size33_b = (channels * 2) * framesPerBufferInt;
                    if ((buffer_size33_b > BUF_SIZE_MIN) && (buffer_size33_b < BUF_SIZE_MAX))
                    {
                        buffer_size33 = buffer_size33_b;
                        debug__audio_play_buf03 = buffer_size33;
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }

            // use best buffer size for low latency audio play
            if (buffer_size33 > 0)
            {
                int factor = FACTOR_DEF;

                float got_ms_iteration =
                        MS_PER_SEC_F / ((float) sampleRate / (((float) (buffer_size33 * BUFS_PER_SEC) / 2.0f) / (float) channels));

                if (got_ms_iteration > ITER_MS_HIGH)
                {
                    factor = FACTOR_FAST;
                }
                else if (got_ms_iteration < ITER_MS_LOW)
                {
                    factor = FACTOR_SLOW;
                }

                debug__audio_play_factor = factor;

                NativeAudio.n_buf_size_in_bytes = buffer_size33 * factor;
                Log.i(TAG, "audio_play:read:init min buffer size(4)=" + NativeAudio.n_buf_size_in_bytes);

                debug__audio_play_buf04 = NativeAudio.n_buf_size_in_bytes;
            }
            else
            {
                // NativeAudio.n_buf_size_in_bytes = buffer_size22;
                NativeAudio.n_buf_size_in_bytes = (sampleRate * channels * 2) / BUFS_PER_SEC; // = 100ms // (48000*1*2) = 96000;
                Log.i(TAG, "audio_play:read:init min buffer size(5)=" + NativeAudio.n_buf_size_in_bytes);

                debug__audio_play_buf05 = NativeAudio.n_buf_size_in_bytes;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

}