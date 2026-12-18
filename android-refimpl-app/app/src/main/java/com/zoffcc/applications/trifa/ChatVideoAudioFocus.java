package com.zoffcc.applications.trifa;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;

/**
 * Audio focus for videos that play in the image and video viewer.
 * <p>
 * Audio focus is how Android apps take turns with sound. While the video
 * plays with sound, the player holds the focus, so music from another app
 * pauses. When another app takes the focus (for example a phone call), the
 * player is told through the Listener and pauses the video.
 * <p>
 * The focus is asked for as "transient": the other app may continue when
 * the video gives the focus back.
 */
final class ChatVideoAudioFocus
{
    /** Told when another app has taken the sound away. Called on the main thread. */
    interface Listener
    {
        void on_audio_focus_lost();
    }

    private final AudioManager audio_manager;
    private final AudioManager.OnAudioFocusChangeListener change_listener;
    /** Android 8 and newer describe the wish in a request object. Older versions have none. */
    private AudioFocusRequest focus_request = null;
    private boolean has_focus = false;

    ChatVideoAudioFocus(final Context context, final Listener listener)
    {
        audio_manager = (AudioManager) context.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);

        change_listener = new AudioManager.OnAudioFocusChangeListener()
        {
            @Override
            public void onAudioFocusChange(final int focus_change)
            {
                final boolean lost = (focus_change == AudioManager.AUDIOFOCUS_LOSS) ||
                                     (focus_change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);
                if (!lost)
                {
                    return;
                }

                has_focus = false;
                try
                {
                    if (listener != null)
                    {
                        listener.on_audio_focus_lost();
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        };

        try
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            {
                final AudioAttributes attributes = new AudioAttributes.Builder().
                        setUsage(AudioAttributes.USAGE_MEDIA).
                        setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).
                        build();
                focus_request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).
                        setAudioAttributes(attributes).
                        setOnAudioFocusChangeListener(change_listener).
                        build();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Asks for the audio focus. Does nothing when the focus is already held.
     *
     * @return true when the player may make sound now
     */
    boolean request()
    {
        try
        {
            if (has_focus)
            {
                return true;
            }
            if (audio_manager == null)
            {
                return false;
            }

            final int result;
            if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) && (focus_request != null))
            {
                result = audio_manager.requestAudioFocus(focus_request);
            }
            else
            {
                result = audio_manager.requestAudioFocus(change_listener, AudioManager.STREAM_MUSIC,
                                                         AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            }
            has_focus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            has_focus = false;
        }
        return has_focus;
    }

    /** Gives the audio focus back. Does nothing when the focus is not held. */
    void abandon()
    {
        try
        {
            if ((!has_focus) || (audio_manager == null))
            {
                return;
            }

            if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) && (focus_request != null))
            {
                audio_manager.abandonAudioFocusRequest(focus_request);
            }
            else
            {
                audio_manager.abandonAudioFocus(change_listener);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        has_focus = false;
    }
}
