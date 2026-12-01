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
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.Locale;

import androidx.core.content.ContextCompat;

/**
 * Design A inline voice player: circular play/pause button, waveform strip,
 * elapsed / total time and a 1x / 1.5x / 2x speed chip, all inside the normal
 * chat bubble.
 *
 * Data sources are auto-detected from the path:
 *   - "content://..."  -> Storage Framework (outgoing SAF)
 *   - existing real file -> plain path (outgoing non-SAF)
 *   - existing iocipher file -> encrypted VFS (incoming), no temp files
 *
 * The MediaPlayer is created lazily on the first play press, never during
 * list binding. Only one player in the whole app plays at a time. Progress
 * ticks run only while this view is actually playing, and the player is
 * released when the row is recycled or detached, so long lists of audio
 * messages stay cheap.
 *
 * The public method names match the old library player so the existing
 * ViewHolder binding code keeps working with only a type change.
 */
public class ChatVoicePlayerView extends LinearLayout
{
    private static final String TAG = "trifa.ChatVoicePlayer";
    private static final String LP = "AUDIOBUBBLE: ";
    private static final float[] SPEEDS = {1f, 1.5f, 2f};
    private static final long TICK_MS = 200;

    private static ChatVoicePlayerView active_player = null;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable()
    {
        @Override
        public void run()
        {
            if ((media_player != null) && playing && (!scrubbing))
            {
                try
                {
                    position_ms = media_player.getCurrentPosition();
                    update_progress_ui();
                }
                catch (Exception ignored)
                {
                }
                handler.postDelayed(this, TICK_MS);
            }
        }
    };

    private ChatVoiceWaveformView waveform;
    private ImageButton play_button;
    private ProgressBar loading;
    private TextView time_view;
    private TextView speed_view;

    private String path = null;
    private MediaPlayer media_player = null;
    private info.guardianproject.iocipher.RandomAccessFile vfs_file = null;

    private boolean prepared = false;
    private boolean preparing = false;
    private boolean playing = false;
    private boolean scrubbing = false;
    private boolean start_after_prepare = false;
    private boolean unsupported_source = false;

    private long duration_ms = 0;
    private long position_ms = 0;
    private float pending_seek_fraction = -1f;
    private int speed_index = 0;

    public ChatVoicePlayerView(Context context)
    {
        super(context);
        init(context);
    }

    public ChatVoicePlayerView(Context context, AttributeSet attrs)
    {
        super(context, attrs);
        init(context);
    }

    public ChatVoicePlayerView(Context context, AttributeSet attrs, int defStyleAttr)
    {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context)
    {
        setOrientation(VERTICAL);
        LayoutInflater.from(context).inflate(R.layout.chat_voice_player, this, true);

        waveform = findViewById(R.id.chat_voice_waveform);
        play_button = findViewById(R.id.chat_voice_play);
        loading = findViewById(R.id.chat_voice_loading);
        time_view = findViewById(R.id.chat_voice_time);
        speed_view = findViewById(R.id.chat_voice_speed);

        final int meta = ChatUI.metadataColor(context);
        time_view.setTextColor(meta);
        speed_view.setTextColor(meta);
        play_button.setColorFilter(ContextCompat.getColor(context, R.color.chat_ft_send_text));
        waveform.setColors(ContextCompat.getColor(context, R.color.chat_ft_fill),
                           ContextCompat.getColor(context, R.color.chat_ft_track),
                           ChatUI.textColor(context));

        play_button.setOnClickListener(v -> on_play_pressed());
        speed_view.setOnClickListener(v -> on_speed_pressed());
        waveform.setOnScrubListener((fraction, commit) -> on_scrub(fraction, commit));

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
        {
            // PlaybackParams needs API 23; hide the dead control on older devices.
            speed_view.setVisibility(GONE);
        }

        update_speed_ui();
        update_time_ui();
        update_play_icon();
    }

    // ------------------------------------------------------------------
    // Compatibility surface used by the message ViewHolders.
    // ------------------------------------------------------------------

    /** Bind a new audio path. Safe to call from a background thread. */
    public void refreshPlayer(final String new_path)
    {
        Log.i(TAG, LP + "refreshPlayer path=" + new_path);
        post(() -> bind_path(new_path));
    }

    /** Kept for the old binding flow; waveform loading is already async. */
    public void refreshVisualizer()
    {
        post(() -> {
            if (path != null)
            {
                load_waveform();
            }
        });
    }

    /** Kept for the old binding flow; no synchronous work is needed. */
    public void onDataReady()
    {
        // Waveform results arrive through ChatVoiceWaveformExtractor.
    }

    /** Instant, I/O-free reset used while a ViewHolder is being bound. */
    public void resetToIdleState()
    {
        release_player();
        prepared = false;
        preparing = false;
        playing = false;
        scrubbing = false;
        start_after_prepare = false;
        duration_ms = 0;
        position_ms = 0;
        pending_seek_fraction = -1f;
        speed_index = 0;
        waveform.setPeaks(null);
        waveform.setPlayed(0f);
        update_speed_ui();
        update_time_ui();
        update_play_icon();
    }

    /** Pause without releasing, e.g. when the row leaves the screen. */
    public void onPause()
    {
        pause_playback();
    }

    /** Stop and release all native resources. */
    public void onStop()
    {
        release_player();
        playing = false;
        prepared = false;
        preparing = false;
        update_play_icon();
    }

    @Override
    protected void onDetachedFromWindow()
    {
        release_player();
        playing = false;
        prepared = false;
        preparing = false;
        handler.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    // ------------------------------------------------------------------
    // Binding and waveform.
    // ------------------------------------------------------------------

    private void bind_path(String new_path)
    {
        Log.i(TAG, LP + "bind_path path=" + new_path);
        release_player();
        path = new_path;
        setTag(new_path);

        prepared = false;
        preparing = false;
        playing = false;
        scrubbing = false;
        start_after_prepare = false;
        duration_ms = 0;
        position_ms = 0;
        pending_seek_fraction = -1f;
        speed_index = 0;
        unsupported_source = false;

        waveform.setPeaks(null);
        waveform.setPlayed(0f);
        update_speed_ui();
        update_time_ui();

        if (path != null)
        {
            final int source = ChatVoiceWaveformExtractor.sourceOf(path);
            Log.i(TAG, LP + "bind_path source=" + ChatVoiceWaveformExtractor.sourceName(source)
                    + " api=" + Build.VERSION.SDK_INT);
            if ((source == ChatVoiceWaveformExtractor.SOURCE_VFS)
                    && (Build.VERSION.SDK_INT < Build.VERSION_CODES.M))
            {
                // MediaDataSource needs API 23; older devices cannot play
                // encrypted VFS audio, same limitation as before.
                unsupported_source = true;
            }
        }

        play_button.setEnabled(!unsupported_source);
        play_button.setAlpha(unsupported_source ? 0.4f : 1f);
        update_play_icon();

        if ((path != null) && (!unsupported_source))
        {
            load_waveform();
        }
    }

    private void load_waveform()
    {
        final String load_path = path;
        if (load_path == null)
        {
            return;
        }
        Log.i(TAG, LP + "load_waveform request path=" + load_path);
        ChatVoiceWaveformExtractor.loadAsync(getContext(), load_path, data -> {
            if (data == null)
            {
                Log.i(TAG, LP + "load_waveform callback data=null path=" + load_path);
                return;
            }
            if (!load_path.equals(path))
            {
                Log.i(TAG, LP + "load_waveform callback stale path=" + load_path + " current=" + path);
                return;
            }
            Log.i(TAG, LP + "load_waveform callback path=" + load_path + " duration_ms=" + data.duration_ms
                    + " " + ChatVoiceWaveformExtractor.peaksStats(data.peaks));
            waveform.setPeaks(data.peaks);
            if (data.duration_ms > 0)
            {
                duration_ms = data.duration_ms;
            }
            update_time_ui();
        });
    }

    // ------------------------------------------------------------------
    // Playback.
    // ------------------------------------------------------------------

    private void on_play_pressed()
    {
        if ((path == null) || unsupported_source)
        {
            return;
        }

        if (media_player == null)
        {
            start_after_prepare = true;
            prepare_player();
            return;
        }

        if (preparing)
        {
            start_after_prepare = true;
            return;
        }

        if (!prepared)
        {
            return;
        }

        if (playing)
        {
            pause_playback();
        }
        else
        {
            start_playback();
        }
    }

    private void prepare_player()
    {
        preparing = true;
        update_play_icon();

        try
        {
            media_player = new MediaPlayer();
            media_player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());

            final int source = ChatVoiceWaveformExtractor.sourceOf(path);
            Log.i(TAG, LP + "prepare_player source=" + ChatVoiceWaveformExtractor.sourceName(source)
                    + " path=" + path);
            if (source == ChatVoiceWaveformExtractor.SOURCE_SAF)
            {
                media_player.setDataSource(getContext(), Uri.parse(path));
            }
            else if (source == ChatVoiceWaveformExtractor.SOURCE_VFS)
            {
                vfs_file = new info.guardianproject.iocipher.RandomAccessFile(path, "r");
                media_player.setDataSource(new VFileMediaDataSource(vfs_file));
            }
            else
            {
                media_player.setDataSource(path);
            }

            media_player.setOnPreparedListener(mp -> {
                if (mp != media_player)
                {
                    return;
                }
                preparing = false;
                prepared = true;
                try
                {
                    duration_ms = mp.getDuration();
                }
                catch (Exception ignored)
                {
                }
                Log.i(TAG, LP + "prepare_player onPrepared duration_ms=" + duration_ms);
                apply_speed();
                if (pending_seek_fraction >= 0f)
                {
                    seek_to_fraction(pending_seek_fraction);
                    pending_seek_fraction = -1f;
                }
                update_time_ui();
                if (start_after_prepare)
                {
                    start_after_prepare = false;
                    start_playback();
                }
                else
                {
                    update_play_icon();
                }
            });

            media_player.setOnCompletionListener(mp -> {
                if (mp != media_player)
                {
                    return;
                }
                playing = false;
                position_ms = duration_ms;
                handler.removeCallbacks(tick);
                waveform.setPlayed(1f);
                update_time_ui();
                update_play_icon();
                if (active_player == this)
                {
                    active_player = null;
                }
            });

            media_player.setOnErrorListener((mp, what, extra) -> {
                if (mp != media_player)
                {
                    return true;
                }
                Log.e(TAG, LP + "prepare_player onError what=" + what + " extra=" + extra);
                release_player();
                prepared = false;
                preparing = false;
                playing = false;
                update_play_icon();
                update_time_ui();
                return true;
            });

            media_player.prepareAsync();
        }
        catch (Exception e)
        {
            Log.e(TAG, LP + "prepare_player failed path=" + path, e);
            release_player();
            preparing = false;
            prepared = false;
            playing = false;
            update_play_icon();
        }
    }

    private void start_playback()
    {
        if ((media_player == null) || (!prepared))
        {
            return;
        }
        try
        {
            if ((active_player != null) && (active_player != this))
            {
                active_player.pause_playback();
            }
            active_player = this;

            if ((duration_ms > 0) && (position_ms >= duration_ms))
            {
                position_ms = 0;
                media_player.seekTo(0);
            }
            apply_speed();
            media_player.start();
            playing = true;
            update_play_icon();
            update_progress_ui();
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, TICK_MS);
        }
        catch (Exception e)
        {
            playing = false;
            update_play_icon();
        }
    }

    private void pause_playback()
    {
        handler.removeCallbacks(tick);
        if ((media_player != null) && prepared)
        {
            try
            {
                if (media_player.isPlaying())
                {
                    position_ms = media_player.getCurrentPosition();
                    media_player.pause();
                }
            }
            catch (Exception ignored)
            {
            }
        }
        playing = false;
        update_play_icon();
        update_progress_ui();
    }

    private void release_player()
    {
        handler.removeCallbacks(tick);
        if (active_player == this)
        {
            active_player = null;
        }
        if (media_player != null)
        {
            try
            {
                media_player.setOnPreparedListener(null);
                media_player.setOnCompletionListener(null);
                media_player.setOnErrorListener(null);
            }
            catch (Exception ignored)
            {
            }
            try
            {
                media_player.reset();
            }
            catch (Exception ignored)
            {
            }
            try
            {
                media_player.release();
            }
            catch (Exception ignored)
            {
            }
            media_player = null;
        }
        if (vfs_file != null)
        {
            try
            {
                vfs_file.close();
            }
            catch (Exception ignored)
            {
            }
            vfs_file = null;
        }
        preparing = false;
        prepared = false;
        playing = false;
    }

    // ------------------------------------------------------------------
    // Scrubbing and speed.
    // ------------------------------------------------------------------

    private void on_scrub(float fraction, boolean commit)
    {
        scrubbing = !commit;
        if (duration_ms > 0)
        {
            position_ms = (long) (fraction * duration_ms);
        }
        waveform.setPlayed(fraction);
        update_time_ui();

        if (commit)
        {
            if (prepared && (media_player != null))
            {
                seek_to_fraction(fraction);
            }
            else
            {
                pending_seek_fraction = fraction;
            }
            if (playing)
            {
                handler.removeCallbacks(tick);
                handler.postDelayed(tick, TICK_MS);
            }
        }
    }

    private void seek_to_fraction(float fraction)
    {
        if ((media_player == null) || (duration_ms <= 0))
        {
            return;
        }
        try
        {
            position_ms = (long) (fraction * duration_ms);
            media_player.seekTo((int) position_ms);
            update_progress_ui();
        }
        catch (Exception ignored)
        {
        }
    }

    private void on_speed_pressed()
    {
        speed_index = (speed_index + 1) % SPEEDS.length;
        update_speed_ui();
        apply_speed();
    }

    private void apply_speed()
    {
        if ((media_player == null) || (!prepared))
        {
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
        {
            return;
        }
        try
        {
            final boolean was_playing = playing;
            media_player.setPlaybackParams(new PlaybackParams().setSpeed(SPEEDS[speed_index]));
            if (!was_playing)
            {
                media_player.pause();
            }
        }
        catch (Exception ignored)
        {
        }
    }

    // ------------------------------------------------------------------
    // Small UI helpers.
    // ------------------------------------------------------------------

    private void update_play_icon()
    {
        if (preparing)
        {
            play_button.setVisibility(INVISIBLE);
            loading.setVisibility(VISIBLE);
            return;
        }
        loading.setVisibility(GONE);
        play_button.setVisibility(VISIBLE);
        if (playing)
        {
            play_button.setImageResource(R.drawable.ic_pause_white_24dp);
            play_button.setContentDescription(getContext().getString(R.string.chat_voice_pause));
        }
        else
        {
            play_button.setImageResource(R.drawable.ic_play_arrow_white_24dp);
            play_button.setContentDescription(getContext().getString(R.string.chat_voice_play));
        }
    }

    private void update_speed_ui()
    {
        final String label;
        if (speed_index == 1)
        {
            label = "1.5";
        }
        else if (speed_index == 2)
        {
            label = "2";
        }
        else
        {
            label = "1";
        }
        speed_view.setText(getContext().getString(R.string.chat_voice_speed_format, label));
    }

    private void update_progress_ui()
    {
        if (duration_ms > 0)
        {
            waveform.setPlayed(position_ms / (float) duration_ms);
        }
        update_time_ui();
    }

    private void update_time_ui()
    {
        if (duration_ms <= 0)
        {
            time_view.setText(R.string.chat_voice_time_unknown);
            return;
        }
        time_view.setText(format_time(position_ms) + " / " + format_time(duration_ms));
    }

    private static String format_time(long ms)
    {
        long total_seconds = ms / 1000;
        final long hours = total_seconds / 3600;
        final long minutes = (total_seconds % 3600) / 60;
        final long seconds = total_seconds % 60;
        if (hours > 0)
        {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }
}
