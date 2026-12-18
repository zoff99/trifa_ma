package com.zoffcc.applications.trifa;

import android.app.Activity;
import android.graphics.SurfaceTexture;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Plays the video of one page in the image and video viewer.
 * <p>
 * The viewer shows images and videos in one swipe row. Only the page that is
 * on screen can play, so there is never more than one player. The viewer
 * calls show() when a video page has become the page on screen, and hide()
 * when it is no longer.
 * <p>
 * Two groups of views are used:
 * the page (the picture and the play button, they slide with the page) and
 * the controls (seek bar, times and sound button, they belong to the viewer
 * screen and are only visible on a video page).
 * <p>
 * Rules: a video never starts by itself and it starts without sound.
 * Encrypted (VFS) videos are read piece by piece, never as a decrypted copy.
 */
final class ChatVideoPlayback implements TextureView.SurfaceTextureListener
{
    private static final String TAG = "trifa.ChatVideoPlayback";

    /** How often the seek bar and the time are updated while playing, in ms. */
    private static final long PROGRESS_TICK_MS = 200L;
    /** The seek bar goes from 0 to this value. */
    private static final int SEEK_BAR_MAX = 1000;
    /** Player volume while the sound is off, and while it is on. */
    private static final float VOLUME_SILENT = 0.0f;
    private static final float VOLUME_FULL = 1.0f;

    /** The views of one video page (one item of the viewer's swipe row). */
    static final class Page
    {
        final View root;
        final TextureView texture;
        final ImageView poster;
        final View tap_zone;
        final View center_play;

        Page(final View item_view)
        {
            root = item_view.findViewById(R.id.video_page_root);
            texture = item_view.findViewById(R.id.video_page_texture);
            poster = item_view.findViewById(R.id.video_page_poster);
            tap_zone = item_view.findViewById(R.id.video_page_tap_zone);
            center_play = item_view.findViewById(R.id.video_page_center_play);
        }

        /** False when the layout of the page is not the expected one. */
        boolean is_complete()
        {
            return (root != null) && (texture != null) && (poster != null) && (tap_zone != null) &&
                   (center_play != null);
        }
    }

    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());

    // the controls of the viewer screen
    private final View controls;
    private final SeekBar seek_bar;
    private final TextView position_view;
    private final TextView duration_view;
    private final ImageButton mute_button;
    private final ChatVideoAudioFocus audio_focus;

    // the page that is shown now, null when no video page is on screen
    private Page page = null;
    private String path = null;

    private MediaPlayer media_player = null;
    private info.guardianproject.iocipher.RandomAccessFile vfs_file = null;
    private Surface surface = null;
    private boolean prepared = false;
    private boolean user_is_seeking = false;
    private int video_width = 0;
    private int video_height = 0;
    /**
     * Every video starts without sound: nobody knows where the user is, and a
     * video must never be loud by surprise. Only a tap on the button turns
     * the sound on. This is not remembered, the next video is silent again.
     */
    private boolean muted = true;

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

    /** The page changes its size (the phone was turned): fit the picture again. */
    private final View.OnLayoutChangeListener page_layout_listener = new View.OnLayoutChangeListener()
    {
        @Override
        public void onLayoutChange(View v, int left, int top, int right, int bottom, int old_left, int old_top,
                                   int old_right, int old_bottom)
        {
            final boolean size_changed = ((right - left) != (old_right - old_left)) ||
                                         ((bottom - top) != (old_bottom - old_top));
            if (size_changed)
            {
                fit_video();
            }
        }
    };

    /**
     * @param activity the viewer screen, its layout must contain the video controls
     *                 (viewer_video_controls and the views in it)
     */
    ChatVideoPlayback(final Activity activity)
    {
        this.activity = activity;
        controls = activity.findViewById(R.id.viewer_video_controls);
        seek_bar = activity.findViewById(R.id.viewer_video_seek);
        position_view = activity.findViewById(R.id.viewer_video_position);
        duration_view = activity.findViewById(R.id.viewer_video_duration);
        mute_button = activity.findViewById(R.id.viewer_video_mute);

        // another app took the sound (for example a phone call): pause the video
        audio_focus = new ChatVideoAudioFocus(activity, new ChatVideoAudioFocus.Listener()
        {
            @Override
            public void on_audio_focus_lost()
            {
                handler.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        pause();
                    }
                });
            }
        });

        try
        {
            seek_bar.setMax(SEEK_BAR_MAX);
            bind_sound_button();
            bind_seek_bar();
            bind_seek_touch_zone();
            apply_sound_state();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** True if this video can be played here (VFS videos need Android 6). */
    static boolean can_play(final String video_path)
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

    /** True while this page is the one that is shown (and maybe playing). */
    boolean is_showing(final Page some_page)
    {
        return (some_page != null) && (some_page == page);
    }

    /**
     * A video page has become the page on screen: show the controls and get
     * the video ready. The video does not start, it waits for a tap on play.
     * Calling this again for the same page and video changes nothing.
     */
    void show(final Page new_page, final String video_path)
    {
        try
        {
            if ((new_page == null) || (!new_page.is_complete()) || (video_path == null))
            {
                hide();
                return;
            }
            if ((new_page == page) && video_path.equals(path))
            {
                return;
            }

            hide();

            page = new_page;
            path = video_path;
            // a new video is silent again, see "muted"
            muted = true;
            apply_sound_state();

            seek_bar.setProgress(0);
            position_view.setText(ChatVoicePlayerView.format_time(0));
            duration_view.setText("");
            controls.setVisibility(View.VISIBLE);

            page.center_play.setVisibility(View.VISIBLE);
            // Only a tap in the middle of the page (the play button and the area
            // around it) plays or pauses, so a finger that misses the seek bar
            // does not start or stop the video by accident.
            page.tap_zone.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    toggle_play();
                }
            });
            page.root.addOnLayoutChangeListener(page_layout_listener);

            // the player is created when the surface for the picture is ready
            page.texture.setSurfaceTextureListener(this);
            if (page.texture.isAvailable())
            {
                surface = new Surface(page.texture.getSurfaceTexture());
                prepare_player();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * No video page is on screen anymore: stop and free the player, hide the
     * controls and put the page back into its start look.
     */
    void hide()
    {
        try
        {
            release_player();
            if (surface != null)
            {
                surface.release();
                surface = null;
            }

            if (page != null)
            {
                page.texture.setSurfaceTextureListener(null);
                page.root.removeOnLayoutChangeListener(page_layout_listener);
                page.tap_zone.setOnClickListener(null);
                page.center_play.setVisibility(View.VISIBLE);
                show_poster(true);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        page = null;
        path = null;
        video_width = 0;
        video_height = 0;

        try
        {
            controls.setVisibility(View.GONE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Pauses a playing video (the screen is left, or another app took the sound). */
    void pause()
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
            if (page != null)
            {
                page.center_play.setVisibility(View.VISIBLE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The viewer screen is closed: free everything. */
    void release()
    {
        hide();
    }

    private void bind_sound_button()
    {
        mute_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                muted = !muted;
                apply_sound_state();
            }
        });
    }

    private void bind_seek_bar()
    {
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
    }

    /**
     * Makes the seek bar easier to hit. The zone is the controls bar plus a
     * strip above it. A touch there that hits no control (the seek bar and the
     * sound button handle their own touches) is passed on to the seek bar, as
     * if the finger were on the bar at the same left-right position.
     * <p>
     * A touch that starts right of the seek bar (next to the sound button) is
     * ignored, so it can not jump the video to its end by accident.
     */
    private void bind_seek_touch_zone()
    {
        controls.setOnTouchListener(new View.OnTouchListener()
        {
            /** True from finger down until finger up, when the touch started beside the bar. */
            private boolean passing_on = false;

            @Override
            public boolean onTouch(final View v, final MotionEvent event)
            {
                MotionEvent for_seek_bar = null;
                try
                {
                    // where the finger is, measured from the left edge of the seek bar
                    final int[] zone_on_screen = new int[2];
                    final int[] bar_on_screen = new int[2];
                    v.getLocationOnScreen(zone_on_screen);
                    seek_bar.getLocationOnScreen(bar_on_screen);
                    final float x_in_bar = event.getX() + zone_on_screen[0] - bar_on_screen[0];

                    final int action = event.getActionMasked();
                    if (action == MotionEvent.ACTION_DOWN)
                    {
                        passing_on = (x_in_bar <= seek_bar.getWidth());
                    }
                    if (!passing_on)
                    {
                        return false;
                    }

                    // up and down do not matter: always the middle of the bar
                    final float y_in_bar = seek_bar.getHeight() / 2.0f;
                    for_seek_bar = MotionEvent.obtain(event);
                    for_seek_bar.setLocation(x_in_bar, y_in_bar);
                    seek_bar.dispatchTouchEvent(for_seek_bar);

                    if ((action == MotionEvent.ACTION_UP) || (action == MotionEvent.ACTION_CANCEL))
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

    /** Creates the player. When it is ready it shows the first picture and waits for play. */
    private void prepare_player()
    {
        try
        {
            release_player();
            if ((page == null) || (path == null) || (surface == null))
            {
                return;
            }

            media_player = new MediaPlayer();
            media_player.setAudioAttributes(new AudioAttributes.Builder().
                    setUsage(AudioAttributes.USAGE_MEDIA).
                    setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).
                    build());
            final int source = ChatVoiceWaveformExtractor.sourceOf(path);
            if (source == ChatVoiceWaveformExtractor.SOURCE_SAF)
            {
                media_player.setDataSource(activity, Uri.parse(path));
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
                    if (mp != this_player)
                    {
                        return;
                    }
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
                    if (mp != this_player)
                    {
                        return;
                    }
                    handler.removeCallbacks(progress_tick);
                    update_progress();
                    apply_sound_state();
                    keep_screen_on(false);
                    if (page != null)
                    {
                        page.center_play.setVisibility(View.VISIBLE);
                    }
                }
            });
            media_player.setOnErrorListener(new MediaPlayer.OnErrorListener()
            {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra)
                {
                    Log.i(TAG, "onError:what=" + what + " extra=" + extra);
                    if (mp != this_player)
                    {
                        return true;
                    }
                    prepared = false;
                    keep_screen_on(false);
                    audio_focus.abandon();
                    if (page != null)
                    {
                        page.center_play.setVisibility(View.VISIBLE);
                    }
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
            if (page != null)
            {
                page.center_play.setVisibility(View.VISIBLE);
            }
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
            mute_button.setImageResource(muted ? R.drawable.chat_ic_volume_off : R.drawable.chat_ic_volume_up);
            // the text says what a tap will do
            mute_button.setContentDescription(activity.getString(muted ? R.string.info_unmute : R.string.info_mute));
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
            if ((media_player == null) || (!prepared) || (page == null))
            {
                return;
            }
            media_player.start();
            apply_sound_state();
            keep_screen_on(true);
            page.center_play.setVisibility(View.GONE);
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
            controls.setKeepScreenOn(on);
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
            pause();
        }
        else
        {
            start_playing();
        }
    }

    private void seek_to_fraction(final float fraction)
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

    /** Makes the picture as big as the page allows without changing its aspect ratio. */
    private void fit_video()
    {
        try
        {
            if (page == null)
            {
                return;
            }
            final int view_width = page.root.getWidth();
            final int view_height = page.root.getHeight();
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
            final FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) page.texture.getLayoutParams();
            if ((params.width != width) || (params.height != height))
            {
                params.width = width;
                params.height = height;
                page.texture.setLayoutParams(params);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Shows or hides the small preview picture of the page (if the page has one). */
    private void show_poster(final boolean show)
    {
        try
        {
            if (page == null)
            {
                return;
            }
            final boolean has_picture = (page.poster.getDrawable() != null);
            page.poster.setVisibility((show && has_picture) ? View.VISIBLE : View.GONE);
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
        audio_focus.abandon();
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

    /** True if this callback comes from the page that is shown now. */
    private boolean is_texture_of_page(final SurfaceTexture surface_texture)
    {
        try
        {
            return (page != null) && (surface_texture != null) &&
                   (page.texture.getSurfaceTexture() == surface_texture);
        }
        catch (Exception e)
        {
            return false;
        }
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture surface_texture, int width, int height)
    {
        if ((page != null) && (surface == null))
        {
            surface = new Surface(surface_texture);
            prepare_player();
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture surface_texture, int width, int height)
    {
        if (is_texture_of_page(surface_texture))
        {
            fit_video();
        }
    }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture surface_texture)
    {
        // the page went off screen (or the screen was closed): free the player
        release_player();
        if (surface != null)
        {
            surface.release();
            surface = null;
        }
        if (page != null)
        {
            page.center_play.setVisibility(View.VISIBLE);
            show_poster(true);
        }
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture surface_texture)
    {
        // the player has drawn a picture: the small preview is not needed anymore
        if (prepared)
        {
            show_poster(false);
        }
    }
}
