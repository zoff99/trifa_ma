package com.zoffcc.applications.trifa;

import android.content.Context;
import android.content.Intent;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Plays a video inside TRIfA.
 * <p>
 * Videos in the encrypted VFS are read piece by piece through
 * VFileMediaDataSource, like the voice player does: no decrypted copy and
 * no temp file. Videos from the storage framework and normal files are
 * played from where they are. Needs Android 6 (API 23) for VFS videos;
 * ChatTabPanel opens VFS videos in another app on older Android versions.
 * <p>
 * Tap the video to play or pause. "Show in chat" (top right) closes the
 * player and shows the message in the chat.
 */
public class ChatVideoPlayerActivity extends AppCompatActivity implements TextureView.SurfaceTextureListener
{
    private static final String TAG = "trifa.VideoPlayer";

    static final String EXTRA_PATH = "video_path";
    static final String EXTRA_TITLE = "video_title";
    static final String EXTRA_MESSAGE_ID = "message_id";

    /** How often the seek bar and the time are updated while playing, in ms. */
    private static final long PROGRESS_TICK_MS = 200L;
    /** The seek bar goes from 0 to this value. */
    private static final int SEEK_BAR_MAX = 1000;
    /** No message id given: "Show in chat" is hidden. */
    private static final long NO_MESSAGE_ID = -1L;
    /** Player volume while the sound is off, and while it is on. */
    private static final float VOLUME_SILENT = 0.0f;
    private static final float VOLUME_FULL = 1.0f;

    private TextureView texture_view;
    private ImageView center_play;
    private android.widget.ImageButton mute_button;
    private ChatVideoAudioFocus audio_focus = null;
    private SeekBar seek_bar;
    private TextView position_view;
    private TextView duration_view;
    private View root_view;

    private String path = null;
    private long message_id = NO_MESSAGE_ID;

    private MediaPlayer media_player = null;
    private info.guardianproject.iocipher.RandomAccessFile vfs_file = null;
    private Surface surface = null;
    private boolean prepared = false;
    private boolean user_is_seeking = false;
    /**
     * Every video starts without sound: nobody knows where the user is, and a
     * video must never be loud by surprise. Only a tap on the button turns
     * the sound on. This is not remembered, the next video is silent again.
     */
    private boolean muted = true;
    private int video_width = 0;
    private int video_height = 0;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable progress_tick = new Runnable()
    {
        @Override
        public void run()
        {
            update_progress();
            if ((media_player != null) && prepared && is_playing())
            {
                handler.postDelayed(this, PROGRESS_TICK_MS);
            }
        }
    };

    /** Opens the player for one video. message_id < 0 hides "Show in chat". */
    static void open(Context context, String video_path, String title, long msg_id)
    {
        try
        {
            final Intent intent = new Intent(context, ChatVideoPlayerActivity.class);
            intent.putExtra(EXTRA_PATH, video_path);
            intent.putExtra(EXTRA_TITLE, title);
            intent.putExtra(EXTRA_MESSAGE_ID, msg_id);
            context.startActivity(intent);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** True if this video can be played here (VFS videos need Android 6). */
    static boolean can_play(String video_path)
    {
        try
        {
            if (video_path == null)
            {
                return false;
            }
            final int source = ChatVoiceWaveformExtractor.sourceOf(video_path);
            if (source == ChatVoiceWaveformExtractor.SOURCE_VFS)
            {
                return Build.VERSION.SDK_INT >= Build.VERSION_CODES.M;
            }
            return true;
        }
        catch (Exception e)
        {
            return false;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        if (MainActivity.PREF__window_security)
        {
            // no screenshots, and no picture of the video in the recent apps list
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        setContentView(R.layout.activity_chat_video_player);
        // the volume keys change the media volume on this screen, also before the video plays
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);

        try
        {
            path = getIntent().getStringExtra(EXTRA_PATH);
            message_id = getIntent().getLongExtra(EXTRA_MESSAGE_ID, NO_MESSAGE_ID);
            final String title = getIntent().getStringExtra(EXTRA_TITLE);
            ((TextView) findViewById(R.id.chat_video_title)).setText((title != null) ? title : "");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        if ((path == null) || (!can_play(path)))
        {
            finish();
            return;
        }

        root_view = findViewById(R.id.chat_video_root);
        texture_view = findViewById(R.id.chat_video_texture);
        center_play = findViewById(R.id.chat_video_center_play);
        mute_button = findViewById(R.id.chat_video_mute);
        seek_bar = findViewById(R.id.chat_video_seek);
        position_view = findViewById(R.id.chat_video_position);
        duration_view = findViewById(R.id.chat_video_duration);
        seek_bar.setMax(SEEK_BAR_MAX);

        // green "VFS" badge before the file name: the video is in the encrypted VFS
        try
        {
            final boolean in_vfs = (ChatVoiceWaveformExtractor.sourceOf(path) == ChatVoiceWaveformExtractor.SOURCE_VFS);
            findViewById(R.id.chat_video_vfs_badge).setVisibility(in_vfs ? View.VISIBLE : View.GONE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        final View show_in_chat = findViewById(R.id.chat_video_show_in_chat);
        if (message_id >= 0)
        {
            show_in_chat.setVisibility(View.VISIBLE);
            show_in_chat.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    ChatTabPanel.show_in_open_chat(message_id);
                    finish();
                }
            });
        }

        // Only a tap in the middle of the screen (the play button and the area around
        // it) plays or pauses. The rest of the screen does nothing, so a finger that
        // misses the seek bar does not start or stop the video by accident.
        findViewById(R.id.chat_video_tap_zone).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                toggle_play();
            }
        });

        // another app took the sound (for example a phone call): pause the video
        audio_focus = new ChatVideoAudioFocus(this, new ChatVideoAudioFocus.Listener()
        {
            @Override
            public void on_audio_focus_lost()
            {
                handler.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        pause_playing();
                    }
                });
            }
        });

        mute_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                muted = !muted;
                apply_sound_state();
            }
        });
        apply_sound_state();

        seek_bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
        {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean from_user)
            {
                if (from_user)
                {
                    seek_to_fraction(progress / (float) SEEK_BAR_MAX);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar)
            {
                user_is_seeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar)
            {
                user_is_seeking = false;
            }
        });

        bind_seek_touch_zone();

        // the player starts when the surface for the picture is ready
        texture_view.setSurfaceTextureListener(this);
        if (texture_view.isAvailable())
        {
            onSurfaceTextureAvailable(texture_view.getSurfaceTexture(), texture_view.getWidth(),
                                      texture_view.getHeight());
        }
    }

    /**
     * Makes the seek bar easier to hit. The zone is the bottom bar plus a strip
     * above it. A touch there that hits no control (the seek bar and the sound
     * button handle their own touches) is passed on to the seek bar, as if the
     * finger were on the bar at the same left-right position.
     * <p>
     * A touch that starts right of the seek bar (next to the sound button) is
     * ignored, so it can not jump the video to its end by accident.
     */
    private void bind_seek_touch_zone()
    {
        try
        {
            final View zone = findViewById(R.id.chat_video_seek_touch_zone);
            zone.setOnTouchListener(new View.OnTouchListener()
            {
                /** True from finger down until finger up, when the touch started beside the bar. */
                private boolean passing_on = false;

                @Override
                public boolean onTouch(final View v, final android.view.MotionEvent event)
                {
                    android.view.MotionEvent for_seek_bar = null;
                    try
                    {
                        // where the finger is, measured from the left edge of the seek bar
                        final int[] zone_on_screen = new int[2];
                        final int[] bar_on_screen = new int[2];
                        v.getLocationOnScreen(zone_on_screen);
                        seek_bar.getLocationOnScreen(bar_on_screen);
                        final float x_in_bar = event.getX() + zone_on_screen[0] - bar_on_screen[0];

                        final int action = event.getActionMasked();
                        if (action == android.view.MotionEvent.ACTION_DOWN)
                        {
                            passing_on = (x_in_bar <= seek_bar.getWidth());
                        }
                        if (!passing_on)
                        {
                            return false;
                        }

                        // up and down do not matter: always the middle of the bar
                        final float y_in_bar = seek_bar.getHeight() / 2.0f;
                        for_seek_bar = android.view.MotionEvent.obtain(event);
                        for_seek_bar.setLocation(x_in_bar, y_in_bar);
                        seek_bar.dispatchTouchEvent(for_seek_bar);

                        if ((action == android.view.MotionEvent.ACTION_UP) ||
                            (action == android.view.MotionEvent.ACTION_CANCEL))
                        {
                            passing_on = false;
                        }
                        return true;
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                    finally
                    {
                        if (for_seek_bar != null)
                        {
                            for_seek_bar.recycle();
                        }
                    }
                    return false;
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Creates the player. When it is ready it shows the first picture and waits for play. */
    private void prepare_player()
    {
        try
        {
            release_player();
            media_player = new MediaPlayer();
            media_player.setAudioAttributes(new AudioAttributes.Builder().
                    setUsage(AudioAttributes.USAGE_MEDIA).
                    setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).
                    build());
            final int source = ChatVoiceWaveformExtractor.sourceOf(path);
            if (source == ChatVoiceWaveformExtractor.SOURCE_SAF)
            {
                media_player.setDataSource(this, Uri.parse(path));
            }
            else if ((source == ChatVoiceWaveformExtractor.SOURCE_VFS) && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M))
            {
                // encrypted: read piece by piece, never a decrypted copy on disk
                vfs_file = new info.guardianproject.iocipher.RandomAccessFile(path, "r");
                media_player.setDataSource(new VFileMediaDataSource(vfs_file));
            }
            else
            {
                media_player.setDataSource(path);
            }
            media_player.setSurface(surface);
            // a new player is loud by default: make it follow the sound button at once
            apply_sound_state();
            final MediaPlayer this_player = media_player;
            media_player.setOnVideoSizeChangedListener(new MediaPlayer.OnVideoSizeChangedListener()
            {
                @Override
                public void onVideoSizeChanged(MediaPlayer mp, int width, int height)
                {
                    video_width = width;
                    video_height = height;
                    fit_video();
                }
            });
            media_player.setOnPreparedListener(new MediaPlayer.OnPreparedListener()
            {
                @Override
                public void onPrepared(MediaPlayer mp)
                {
                    if (mp != this_player)
                    {
                        return;
                    }
                    prepared = true;
                    duration_view.setText(ChatVoicePlayerView.format_time(mp.getDuration()));
                    show_paused_at_start();
                }
            });
            media_player.setOnCompletionListener(new MediaPlayer.OnCompletionListener()
            {
                @Override
                public void onCompletion(MediaPlayer mp)
                {
                    handler.removeCallbacks(progress_tick);
                    update_progress();
                    apply_sound_state();
                    keep_screen_on(false);
                    center_play.setVisibility(View.VISIBLE);
                }
            });
            media_player.setOnErrorListener(new MediaPlayer.OnErrorListener()
            {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra)
                {
                    Log.i(TAG, "onError:what=" + what + " extra=" + extra);
                    prepared = false;
                    keep_screen_on(false);
                    if (audio_focus != null)
                    {
                        audio_focus.abandon();
                    }
                    center_play.setVisibility(View.VISIBLE);
                    return true;
                }
            });
            media_player.prepareAsync();
        }
        catch (Exception e)
        {
            Log.i(TAG, "prepare_player:EE:" + e.getMessage());
            release_player();
        }
    }

    private boolean is_playing()
    {
        try
        {
            return (media_player != null) && media_player.isPlaying();
        }
        catch (Exception e)
        {
            return false;
        }
    }

    /**
     * The video does not start by itself: the first picture is shown with the
     * play button in the middle, and the user starts it with a tap.
     */
    private void show_paused_at_start()
    {
        try
        {
            if ((media_player == null) || (!prepared))
            {
                return;
            }
            // a seek while the player is only prepared makes it draw one picture
            media_player.seekTo(0);
            handler.removeCallbacks(progress_tick);
            center_play.setVisibility(View.VISIBLE);
            update_progress();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Makes the player and the sound button follow the "muted" flag:
     * audio focus, player volume, button icon and the text for screen readers.
     */
    private void apply_sound_state()
    {
        // The audio focus is only held while the video really makes sound:
        // playing and not muted. A silent video does not stop other apps' music.
        try
        {
            if (audio_focus != null)
            {
                final boolean wants_sound = (!muted) && is_playing();
                if (wants_sound)
                {
                    if (!audio_focus.request())
                    {
                        // another app keeps the sound (for example a phone call): stay silent
                        muted = true;
                    }
                }
                else
                {
                    audio_focus.abandon();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            if (media_player != null)
            {
                final float volume = muted ? VOLUME_SILENT : VOLUME_FULL;
                media_player.setVolume(volume, volume);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            if (mute_button != null)
            {
                mute_button.setImageResource(muted ? R.drawable.chat_ic_volume_off : R.drawable.chat_ic_volume_up);
                // the text says what a tap will do
                mute_button.setContentDescription(getString(muted ? R.string.info_unmute : R.string.info_mute));
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void start_playing()
    {
        try
        {
            if ((media_player == null) || (!prepared))
            {
                return;
            }
            media_player.start();
            apply_sound_state();
            keep_screen_on(true);
            center_play.setVisibility(View.GONE);
            handler.removeCallbacks(progress_tick);
            handler.post(progress_tick);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The screen must not switch off in the middle of a video. While nothing
     * plays, the normal screen timeout of the phone applies again.
     */
    private void keep_screen_on(final boolean on)
    {
        try
        {
            if (root_view != null)
            {
                root_view.setKeepScreenOn(on);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void pause_playing()
    {
        try
        {
            if ((media_player != null) && prepared && media_player.isPlaying())
            {
                media_player.pause();
            }
            apply_sound_state();
            keep_screen_on(false);
            handler.removeCallbacks(progress_tick);
            center_play.setVisibility(View.VISIBLE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void toggle_play()
    {
        if (is_playing())
        {
            pause_playing();
        }
        else
        {
            start_playing();
        }
    }

    private void seek_to_fraction(float fraction)
    {
        try
        {
            if ((media_player != null) && prepared)
            {
                media_player.seekTo((int) (media_player.getDuration() * fraction));
                update_progress();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Seek bar and time follow the player. */
    private void update_progress()
    {
        try
        {
            if ((media_player == null) || (!prepared))
            {
                return;
            }
            final int position = media_player.getCurrentPosition();
            final int duration = media_player.getDuration();
            position_view.setText(ChatVoicePlayerView.format_time(position));
            if ((duration > 0) && (!user_is_seeking))
            {
                seek_bar.setProgress((int) ((position * (long) SEEK_BAR_MAX) / duration));
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Makes the picture as big as possible without changing its aspect ratio. */
    private void fit_video()
    {
        try
        {
            final int view_width = root_view.getWidth();
            final int view_height = root_view.getHeight();
            if ((video_width <= 0) || (video_height <= 0) || (view_width <= 0) || (view_height <= 0))
            {
                return;
            }
            int width = view_width;
            int height = (int) ((long) view_width * video_height / video_width);
            if (height > view_height)
            {
                height = view_height;
                width = (int) ((long) view_height * video_width / video_height);
            }
            final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) texture_view.getLayoutParams();
            params.width = width;
            params.height = height;
            texture_view.setLayoutParams(params);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void release_player()
    {
        handler.removeCallbacks(progress_tick);
        prepared = false;
        keep_screen_on(false);
        if (audio_focus != null)
        {
            audio_focus.abandon();
        }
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
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture surface_texture, int width, int height)
    {
        if (surface == null)
        {
            surface = new Surface(surface_texture);
            prepare_player();
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture surface_texture, int width, int height)
    {
        fit_video();
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture surface_texture)
    {
        release_player();
        if (surface != null)
        {
            surface.release();
            surface = null;
        }
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture surface_texture)
    {
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration new_config)
    {
        super.onConfigurationChanged(new_config);
        // turned the phone: fit the picture again once the new size is known
        root_view.post(new Runnable()
        {
            @Override
            public void run()
            {
                fit_video();
            }
        });
    }

    @Override
    protected void onPause()
    {
        super.onPause();
        pause_playing();
    }

    @Override
    protected void onDestroy()
    {
        release_player();
        if (surface != null)
        {
            surface.release();
            surface = null;
        }
        super.onDestroy();
    }
}
