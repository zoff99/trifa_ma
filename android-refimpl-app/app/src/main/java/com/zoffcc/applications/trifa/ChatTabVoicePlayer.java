package com.zoffcc.applications.trifa;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

/**
 * Plays one voice message of the Voice tab at a time.
 *
 * Tapping a row starts it, tapping the same row again pauses or resumes.
 * Encrypted (VFS) files are read the same way as in the chat player.
 * The listener is told when the row must be redrawn (icon and progress).
 */
public class ChatTabVoicePlayer
{
    /** How often the progress is updated while playing, in ms. */
    private static final long TICK_MS = 200;

    public interface Listener
    {
        void on_player_changed();
    }

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer media_player = null;
    private info.guardianproject.iocipher.RandomAccessFile vfs_file = null;
    private String current_path = null;
    private boolean playing = false;
    /** True from the tap until the file is ready to play (prepareAsync). */
    private boolean preparing = false;

    private final Runnable tick = new Runnable()
    {
        @Override
        public void run()
        {
            listener.on_player_changed();
            if (playing)
            {
                handler.postDelayed(this, TICK_MS);
            }
        }
    };

    ChatTabVoicePlayer(Context context, Listener listener)
    {
        this.context = context;
        this.listener = listener;
    }

    /** Path of the file in the player (playing, paused or loading), or null. */
    String current_path()
    {
        return current_path;
    }

    /** True while the file of this row is still loading (before it can play). */
    boolean is_preparing(String path)
    {
        return preparing && (path != null) && path.equals(current_path);
    }

    boolean is_playing(String path)
    {
        return playing && (path != null) && path.equals(current_path);
    }

    /** Played part of the file, 0.0 to 1.0, or 0 for another file. */
    float played_fraction(String path)
    {
        try
        {
            if ((media_player != null) && (path != null) && path.equals(current_path))
            {
                final int duration = media_player.getDuration();
                if (duration > 0)
                {
                    return media_player.getCurrentPosition() / (float) duration;
                }
            }
        }
        catch (Exception ignored)
        {
        }
        return 0f;
    }

    /** Starts, pauses or resumes the voice message of this row. */
    void toggle(String path)
    {
        try
        {
            if ((path != null) && path.equals(current_path) && (media_player != null))
            {
                if (preparing)
                {
                    // still loading: a second tap must not call start() too early,
                    // that throws an error and stops the player
                    return;
                }
                if (playing)
                {
                    media_player.pause();
                    playing = false;
                }
                else
                {
                    media_player.start();
                    playing = true;
                    handler.post(tick);
                }
                listener.on_player_changed();
                return;
            }
            start(path);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            stop();
        }
    }

    private void start(final String path) throws Exception
    {
        stop();
        current_path = path;
        media_player = new MediaPlayer();
        media_player.setAudioAttributes(new AudioAttributes.Builder().
                setUsage(AudioAttributes.USAGE_MEDIA).
                setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).
                build());
        final int source = ChatVoiceWaveformExtractor.sourceOf(path);
        if (source == ChatVoiceWaveformExtractor.SOURCE_SAF)
        {
            media_player.setDataSource(context, Uri.parse(path));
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
        final MediaPlayer this_player = media_player;
        media_player.setOnPreparedListener(new MediaPlayer.OnPreparedListener()
        {
            @Override
            public void onPrepared(MediaPlayer mp)
            {
                if (mp != this_player)
                {
                    return;
                }
                preparing = false;
                mp.start();
                playing = true;
                handler.post(tick);
            }
        });
        media_player.setOnCompletionListener(new MediaPlayer.OnCompletionListener()
        {
            @Override
            public void onCompletion(MediaPlayer mp)
            {
                if (mp == this_player)
                {
                    stop();
                }
            }
        });
        media_player.setOnErrorListener(new MediaPlayer.OnErrorListener()
        {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra)
            {
                if (mp == this_player)
                {
                    stop();
                }
                return true;
            }
        });
        preparing = true;
        media_player.prepareAsync();
        listener.on_player_changed();
    }

    /** Stops playing and frees the player. Safe to call at any time. */
    void stop()
    {
        handler.removeCallbacks(tick);
        playing = false;
        preparing = false;
        current_path = null;
        if (media_player != null)
        {
            try
            {
                media_player.reset();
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
        listener.on_player_changed();
    }
}
