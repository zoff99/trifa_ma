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

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.support.v4.media.session.MediaSessionCompat;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.widget.RemoteViews;

import com.mikepenz.google_material_typeface_library.GoogleMaterial;
import com.mikepenz.iconics.IconicsDrawable;
import com.zoffcc.applications.nativeaudio.NativeAudio;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import static com.zoffcc.applications.trifa.CallingActivity.callactivity_handler_s;
import static com.zoffcc.applications.trifa.CallingActivity.mute_button;
import static com.zoffcc.applications.trifa.CallingActivity.stop_active_call;
import static com.zoffcc.applications.trifa.CallingActivity.trifa_is_MicrophoneMute;
import static com.zoffcc.applications.trifa.HelperFriend.main_get_friend;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.BitmapHelper.drawableToBitmap;
import static com.zoffcc.applications.trifa.AudioRouting.set_audio_to_ear;
import static com.zoffcc.applications.trifa.AudioRouting.set_audio_to_loudspeaker;
import static com.zoffcc.applications.trifa.MainActivity.audio_manager_s;
import static com.zoffcc.applications.trifa.TrifaToxService.wakeup_tox_thread;

public class CallAudioService extends Service
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int ICON_DP = 24;

    // where the sound of the call is played (see get_audio_route())
    static final int AUDIO_ROUTE_EARPIECE = 0;
    static final int AUDIO_ROUTE_SPEAKER = 1;
    static final int AUDIO_ROUTE_HEADSET = 2;
    static final int AUDIO_ROUTE_BLUETOOTH = 3;
    private static final float RING_WIDTH_FRAC = 0.05f;
    private static final int AVATAR_MAX_PX = 256;
    private static final float AVATAR_MAX_PX_F = 256f;
    private static final int FILE_READ_BUF_BYTES = 8192;
    private static final int MIC_ICON_DP = 50;

    static final String TAG = "trifa.AudioService";
    static int ONGOING_CALL_AUDIO_NOTIFICATION_ID = 886614;
    public static final String ACTION_MUTE = "com.zoffcc.applications.trifa.ACTION_MUTE";
    public static final String ACTION_STOP = "com.zoffcc.applications.trifa.ACTION_STOP";
    public static final String ACTION_SPEAKER = "com.zoffcc.applications.trifa.ACTION_SPEAKER";
    public static final int ACTION_MUTE_ID = 112128;
    public static final int ACTION_STOP_ID = 112129;
    public static final int ACTION_SPEAKER_ID = 112130;
    static boolean running = false;
    static Thread AudioCallThread = null;
    static NotificationManager nm3 = null;
    static MediaSessionCompat mediaSession;
    static CallAudioService ga_service = null;
    static int activity_state = 0;
    static notification_and_builder noti_and_builder = null;
    static Context context_gas_static = null;
    // elapsedRealtime() moment when the call notification was first created.
    // the notification shows a live timer counting up from this moment.
    static long call_start_elapsed_ms = 0;

    static final int GAS_PAUSED = 0;
    static final int GAS_PLAYING = 1;
    static int global_gas_status = 0;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId)
    {
        Log.i(TAG, "onStartCommand");

        // Update the notification with the latest caller names.
        // With two calls the notification shows both names.
        rebuild_and_post_notification();

        return START_NOT_STICKY;
    }

    @Override
    public void onCreate()
    {
        Log.i(TAG, "onCreate");
        // serivce is created ---
        super.onCreate();

        ga_service = this;

        global_gas_status = GAS_PLAYING;

        context_gas_static = this;

        // 1. Request Audio Focus ONCE and hold it
        AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        {
            AudioAttributes audioAttributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build();
            AudioFocusRequest focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(audioAttributes)
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener(new AudioManager.OnAudioFocusChangeListener()
                    {
                        @Override
                        public void onAudioFocusChange(int focusChange)
                        {
                            Log.i(TAG, "AUDIO_FOCUS: focusChange=" + focusChange);
                        }
                    })
                    .build();
            int result = audioManager.requestAudioFocus(focusRequest);
            Log.i(TAG, "AUDIO_FOCUS: Service requestAudioFocus result=" + result);
        }
        else
        {
            int result = audioManager.requestAudioFocus(focusChangeListener, AudioManager.STREAM_VOICE_CALL,
                                                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
            Log.i(TAG, "AUDIO_FOCUS: Service requestAudioFocus (legacy) result=" + result);
        }

        // 2. Setup MediaSession for hardware volume buttons
        mediaSession = new MediaSessionCompat(this, "ToxCallSession");
        mediaSession.setCallback(new MediaSessionCompat.Callback()
        {
            @Override
            public boolean onMediaButtonEvent(Intent mediaButtonIntent)
            {
                Log.i(TAG, "MEDIA_SESSION: onMediaButtonEvent received");
                if (Intent.ACTION_MEDIA_BUTTON.equals(mediaButtonIntent.getAction()))
                {
                    KeyEvent event = mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                    if (event != null && event.getAction() == KeyEvent.ACTION_DOWN)
                    {
                        Log.i(TAG, "MEDIA_SESSION: KeyEvent keyCode=" + event.getKeyCode());
                        AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                        if (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP)
                        {
                            audioManager.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL,
                                                            AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI);
                            return true;
                        }
                        else if (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN)
                        {
                            audioManager.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL,
                                                            AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
                            return true;
                        }
                    }
                }
                return super.onMediaButtonEvent(mediaButtonIntent);
            }
        });
        mediaSession.setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS |
                              MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS);
        mediaSession.setActive(true);

        nm3 = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        call_start_elapsed_ms = SystemClock.elapsedRealtime();
        noti_and_builder = buildNotification(global_gas_status);
        int type = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        {
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL;
        }
        ServiceCompat.startForeground(this,
                                      ONGOING_CALL_AUDIO_NOTIFICATION_ID,
                                      noti_and_builder.n,
                                      type);

        Log.i(TAG, "onCreate:thread:1");

        running = true;
        AudioCallThread = new Thread()
        {
            @Override
            public void run()
            {
                raise_audio_thread_priority();

                try
                {
                    Log.i(TAG, "Videocall_audio_play_thread_service:starting ...");
                    final int sleep_millis = NativeAudio.n_buf_iterate_ms; // "x" ms is what native audio wants
                    running = true;
                    int res = 0;
                    long nextWakeTime = SystemClock.uptimeMillis();

                    while (running)
                    {
                        // Sleep FIRST to establish even cadence, then produce
                        long now = SystemClock.uptimeMillis();
                        long sleepTime = nextWakeTime - now;
                        if (sleepTime > 0)
                        {
                            Thread.sleep(sleepTime);
                        }
                        else
                        {
                            // Behind schedule - skip sleep but don't accumulate debt
                            nextWakeTime = now;
                        }

                        // Produce AFTER waking (latency variance doesn't affect next wake time)
                        res = MainActivity.jni_iterate_videocall_audio(0, sleep_millis, NativeAudio.channel_count,
                                                                       NativeAudio.sampling_rate, 0);
                        if (res == -1)
                        {
                            // Send silence instead of sleeping again
                            res = MainActivity.jni_iterate_videocall_audio(0, sleep_millis, NativeAudio.channel_count,
                                                                           NativeAudio.sampling_rate, 1);
                        }

                        // Advance wake time by FIXED interval regardless of how long production took
                        nextWakeTime += sleep_millis;

                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                Log.i(TAG, "GAThread:finished");
                activity_state = 0;
            }

            /** Part of run(): gives the call audio thread the highest possible priority. */
            private void raise_audio_thread_priority()
            {
                try
                {
                    Log.i(TAG, "GAThread:starting");
                    activity_state = 1;
                    wakeup_tox_thread("CALL_ACTIVE");

                    try
                    {
                        this.setName("t_va_call_play");
                        try
                        {
                            // 1. Attempt to set to the absolute highest audio priority (-19)
                            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);

                            // 2. Immediately read it back to verify if the OS allowed it
                            int currentPriority = android.os.Process.getThreadPriority(android.os.Process.myTid());
                            Log.d("AudioDiagnostics", "Verified Thread Priority is now: " + currentPriority);

                            if (currentPriority != android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
                            {
                                Log.w("AudioDiagnostics", "OS downgraded priority! Lowering fallback to standard AUDIO (-16).");
                                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
                            }
                        }
                        catch (Exception e)
                        {
                            Log.e("AudioDiagnostics", "Failed to set thread priority", e);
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
        };

        Log.i(TAG, "onCreate:thread:2");
        AudioCallThread.start();
        Log.i(TAG, "onCreate:thread:3");
    }

    private AudioManager.OnAudioFocusChangeListener focusChangeListener = new AudioManager.OnAudioFocusChangeListener()
    {
        @Override
        public void onAudioFocusChange(int focusChange)
        {
            Log.i(TAG, "AUDIO_FOCUS: focusChange=" + focusChange);
        }
    };

    @Override
    public boolean onUnbind(Intent intent)
    {
        Log.i(TAG, "onUnbind");
        noti_and_builder.n.flags = Notification.FLAG_ONGOING_EVENT;

        return super.onUnbind(intent);
    }

    @Override
    public void unbindService(ServiceConnection conn)
    {
        Log.i(TAG, "unbindService");
        super.unbindService(conn);
    }

    @Override
    public void onDestroy()
    {
        Log.i(TAG, "onDestroy");
        Log.i(TAG, "SERVICE: onDestroy called");
        if (mediaSession != null)
        {
            mediaSession.setActive(false);
            mediaSession.release();
            Log.i(TAG, "MEDIA_SESSION: Released");
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent)
    {
        Log.i(TAG, "onBind");
        return null;
    }

    static class notification_and_builder
    {
        Notification n;
        NotificationCompat.Builder b;
    }

    /**
     * Build the ongoing call notification with our own custom card:
     *
     *   - the caller's name is the big headline, with a round avatar at the right
     *   - a green dot and a grey "Ongoing call" line with a live call timer
     *   - three round buttons: a red hang-up, mute and speaker
     *
     * We draw the card ourselves (instead of letting the system draw it)
     * so the look is exactly what we designed, on every Android version.
     *
     * @param playbackStatus kept for compatibility with the old music-player
     *                       style notification; it is not used anymore.
     */
    private static notification_and_builder buildNotification(int playbackStatus)
    {
        notification_and_builder nb = new notification_and_builder();

        NotificationCompat.Builder b = create_call_builder();
        nb.b = b;
        nb.n = b.build();

        return nb;
    }

    /**
     * Build the two custom views (collapsed and expanded) plus the
     * notification builder from the current call state. This runs again
     * whenever something visible changes (caller names, mute state,
     * speaker state), so the notification always stays current.
     */
    private static NotificationCompat.Builder create_call_builder()
    {
        // ---- who are we talking to? ----
        String call_names = HelperCall.active_call_names();
        if ((call_names == null) || (call_names.length() == 0))
        {
            call_names = context_gas_static.getString(R.string.app_name);
        }

        // ---- round avatar with a green ring ----
        // It is drawn by an ImageView inside our own layouts. We do not use
        // setLargeIcon(): Android 12+ puts that one at the top right and it
        // takes width away from our card.
        Bitmap avatar = get_circular_avatar(get_call_avatar_bitmap());

        // ---- are we in dark mode? pick readable colors accordingly ----
        boolean night_mode = (context_gas_static.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;

        // ---- our two custom layouts ----
        RemoteViews views = new RemoteViews(context_gas_static.getPackageName(),
                R.layout.call_notification_collapsed);
        RemoteViews big_views = new RemoteViews(context_gas_static.getPackageName(),
                R.layout.call_notification_expanded);

        fill_call_notification_texts(call_names, avatar, night_mode, views, big_views);

        fill_call_notification_buttons(night_mode, views, big_views);

        // ---- the notification itself ----
        NotificationCompat.Builder b = new NotificationCompat.Builder(context_gas_static, CallingActivity.channelId);
        b.setSmallIcon(R.drawable.chat_ic_phone);
        b.setStyle(new NotificationCompat.DecoratedCustomViewStyle());
        b.setCustomContentView(views);
        b.setCustomBigContentView(big_views);
        b.setContentTitle(call_names);
        b.setContentText(context_gas_static.getString(R.string.call_notification_ongoing));
        // Mark this notification as a call, so the system and other apps
        // (for example Always-On-Display notification listeners) can
        // recognize it as an ongoing call and treat it accordingly.
        b.setCategory(NotificationCompat.CATEGORY_CALL);
        b.setOngoing(true);
        b.setOnlyAlertOnce(true);
        b.setAutoCancel(false);
        b.setLocalOnly(true);
        b.setVisibility(NotificationCompat.VISIBILITY_PUBLIC);
        b.setColor(context_gas_static.getResources().getColor(R.color.call_notification_green));
        b.setShowWhen(false);

        // ---- tapping the card itself opens the call screen ----
        Intent notification_intent = new Intent(context_gas_static, CallingActivity.class);
        notification_intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent content_pending_intent = PendingIntent.getActivity(context_gas_static, 0, notification_intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.setContentIntent(content_pending_intent);

        return b;
    }

    /** Part of create_call_builder(): sets caller name, avatar and timer in the call notification. */
    private static void fill_call_notification_texts(final String call_names, final Bitmap avatar, final boolean night_mode, final RemoteViews views, final RemoteViews big_views)
    {
        try
        {
            if (avatar != null)
            {
                views.setImageViewBitmap(R.id.call_avatar_collapsed, avatar);
                big_views.setImageViewBitmap(R.id.call_avatar_expanded, avatar);
            }
            else
            {
                views.setViewVisibility(R.id.call_avatar_collapsed, View.GONE);
                big_views.setViewVisibility(R.id.call_avatar_expanded, View.GONE);
            }

            views.setTextViewText(R.id.call_name_collapsed, call_names);
            big_views.setTextViewText(R.id.call_name_expanded, call_names);

            // The caller name must match the notification background: near-white
            // text in dark mode, near-black text in light mode. A theme attribute
            // like ?android:attr/textColorPrimary resolves against the APP theme,
            // not the notification shade, so it can end up dark-on-dark.
            int name_color = Color.parseColor("#DE000000");
            if (night_mode)
            {
                name_color = Color.WHITE;
            }
            views.setTextColor(R.id.call_name_collapsed, name_color);
            big_views.setTextColor(R.id.call_name_expanded, name_color);

            // The grey "Ongoing call" line and the timer follow the same rule:
            // a softer grey, light on a dark card and dark on a light card.
            int status_color = Color.parseColor("#99000000");
            if (night_mode)
            {
                status_color = Color.parseColor("#B3FFFFFF");
            }
            views.setTextColor(R.id.call_status_collapsed, status_color);
            views.setTextColor(R.id.call_chrono_collapsed, status_color);
            big_views.setTextColor(R.id.call_status_expanded, status_color);
            big_views.setTextColor(R.id.call_chrono_expanded, status_color);

            // ---- live call timer ("Ongoing call  02:34") ----
            views.setChronometer(R.id.call_chrono_collapsed, call_start_elapsed_ms, null, true);
            big_views.setChronometer(R.id.call_chrono_expanded, call_start_elapsed_ms, null, true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of create_call_builder(): sets the button icons and actions of the call notification. */
    private static void fill_call_notification_buttons(final boolean night_mode, final RemoteViews views, final RemoteViews big_views)
    {
        try
        {
            // ---- button icons ----
            // pick an icon color that stays readable in light and dark mode
            int icon_color = Color.DKGRAY;
            if (night_mode)
            {
                icon_color = Color.LTGRAY;
            }

            GoogleMaterial.Icon mute_icon = GoogleMaterial.Icon.gmd_mic;
            String mute_title = context_gas_static.getString(R.string.call_action_mute);
            if (trifa_is_MicrophoneMute)
            {
                mute_icon = GoogleMaterial.Icon.gmd_mic_off;
                mute_title = context_gas_static.getString(R.string.call_action_unmute);
            }

            final int audio_route = get_audio_route();

            Bitmap mute_bitmap = drawableToBitmap(
                    new IconicsDrawable(context_gas_static).icon(mute_icon).color(icon_color).sizeDp(ICON_DP));
            Bitmap speaker_bitmap = make_speaker_bitmap(audio_route, icon_color);
            Bitmap hangup_bitmap = drawableToBitmap(
                    new IconicsDrawable(context_gas_static).icon(GoogleMaterial.Icon.gmd_call_end).color(
                            Color.WHITE).sizeDp(ICON_DP));

            views.setImageViewBitmap(R.id.call_btn_mute_collapsed, mute_bitmap);
            views.setImageViewBitmap(R.id.call_btn_speaker_collapsed, speaker_bitmap);
            views.setImageViewBitmap(R.id.call_btn_hangup_collapsed, hangup_bitmap);
            big_views.setImageViewBitmap(R.id.call_btn_mute_expanded, mute_bitmap);
            big_views.setImageViewBitmap(R.id.call_btn_speaker_expanded, speaker_bitmap);
            big_views.setImageViewBitmap(R.id.call_btn_hangup_expanded, hangup_bitmap);

            // ---- what happens when a button is tapped ----
            PendingIntent mute_pending_intent = make_button_pending_intent(ACTION_MUTE, ACTION_MUTE_ID);
            PendingIntent speaker_pending_intent = make_button_pending_intent(ACTION_SPEAKER, ACTION_SPEAKER_ID);
            PendingIntent hangup_pending_intent = make_button_pending_intent(ACTION_STOP, ACTION_STOP_ID);

            views.setOnClickPendingIntent(R.id.call_btn_mute_collapsed, mute_pending_intent);
            views.setOnClickPendingIntent(R.id.call_btn_speaker_collapsed, speaker_pending_intent);
            views.setOnClickPendingIntent(R.id.call_btn_hangup_collapsed, hangup_pending_intent);
            big_views.setOnClickPendingIntent(R.id.call_btn_mute_expanded, mute_pending_intent);
            big_views.setOnClickPendingIntent(R.id.call_btn_speaker_expanded, speaker_pending_intent);
            big_views.setOnClickPendingIntent(R.id.call_btn_hangup_expanded, hangup_pending_intent);

            // ---- accessibility: describe the buttons for screen readers ----
            String speaker_title = context_gas_static.getString(R.string.call_action_speaker);
            String hangup_title = context_gas_static.getString(R.string.call_action_hangup);
            views.setContentDescription(R.id.call_btn_mute_collapsed, mute_title);
            views.setContentDescription(R.id.call_btn_speaker_collapsed, speaker_title);
            views.setContentDescription(R.id.call_btn_hangup_collapsed, hangup_title);
            big_views.setContentDescription(R.id.call_btn_mute_expanded, mute_title);
            big_views.setContentDescription(R.id.call_btn_speaker_expanded, speaker_title);
            big_views.setContentDescription(R.id.call_btn_hangup_expanded, hangup_title);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Small helper: a PendingIntent that sends one of our button broadcasts
     * (mute / speaker / hang-up) to ButtonReceiver when the button is tapped.
     */
    private static PendingIntent make_button_pending_intent(String action, int request_code)
    {
        Intent intent = new Intent(context_gas_static, ButtonReceiver.class);
        intent.setAction(action);
        return PendingIntent.getBroadcast(context_gas_static, request_code, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * Crop a bitmap into a circle and draw a thin green ring around it,
     * so the avatar looks round in the notification. If anything goes
     * wrong, the original bitmap is returned unchanged.
     */
    private static Bitmap get_circular_avatar(Bitmap source)
    {
        if (source == null)
        {
            return null;
        }

        try
        {
            int size = Math.min(source.getWidth(), source.getHeight());
            Bitmap output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(output);

            // draw the bitmap through a circular "window" (center-cropped)
            BitmapShader shader = new BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix matrix = new Matrix();
            matrix.postTranslate((size - source.getWidth()) / 2f, (size - source.getHeight()) / 2f);
            shader.setLocalMatrix(matrix);

            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setShader(shader);
            float radius = size / 2f;
            canvas.drawCircle(radius, radius, radius, paint);

            // thin green ring around the avatar
            Paint ring_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            ring_paint.setStyle(Paint.Style.STROKE);
            ring_paint.setStrokeWidth(size * RING_WIDTH_FRAC);
            ring_paint.setColor(context_gas_static.getResources().getColor(R.color.call_notification_green));
            float ring_radius = radius - (ring_paint.getStrokeWidth() / 2f);
            canvas.drawCircle(radius, radius, ring_radius, ring_paint);

            return output;
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        return source;
    }

    /**
     * Load the caller's avatar as a bitmap for the notification.
     * Falls back to the round placeholder avatar when the friend has no
     * picture (or anything goes wrong while loading it).
     */
    private static Bitmap get_call_avatar_bitmap()
    {
        try
        {
            // Find the friend we are currently talking to (same lookup the
            // call screen uses).
            long friendnum = Callstate.get().friend_number;
            if ((friendnum < 0) && (Callstate.get().friend_pubkey != null))
            {
                friendnum = tox_friend_by_public_key__wrapper(Callstate.get().friend_pubkey);
            }

            if (friendnum >= 0)
            {
                com.zoffcc.applications.sorm.FriendList fl = main_get_friend(friendnum);
                if ((fl != null) && (fl.avatar_pathname != null) && (fl.avatar_filename != null))
                {
                    String fname = fl.avatar_pathname + "/" + fl.avatar_filename;

                    // The avatar lives inside the encrypted virtual file
                    // system, so we must read its DECRYPTED bytes. A plain
                    // BitmapFactory.decodeFile() would only see encrypted
                    // garbage and always fall back to the placeholder.
                    byte[] avatar_bytes = read_vfs_file_bytes(fname);
                    if (avatar_bytes != null)
                    {
                        Bitmap decoded = BitmapFactory.decodeByteArray(avatar_bytes, 0, avatar_bytes.length);
                        if (decoded != null)
                        {
                            // keep the bitmap small: notifications have a strict
                            // memory limit, and the avatar is only shown tiny
                            int max_side = Math.max(decoded.getWidth(), decoded.getHeight());
                            if (max_side > AVATAR_MAX_PX)
                            {
                                float scale = AVATAR_MAX_PX_F / max_side;
                                Bitmap scaled = Bitmap.createScaledBitmap(decoded,
                                        Math.round(decoded.getWidth() * scale),
                                        Math.round(decoded.getHeight() * scale), true);
                                decoded.recycle();
                                return scaled;
                            }

                            return decoded;
                        }
                    }
                }
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        // Fallback: the round placeholder avatar.
        try
        {
            Drawable placeholder = ContextCompat.getDrawable(context_gas_static, R.drawable.call_avatar_placeholder);
            if (placeholder != null)
            {
                return drawableToBitmap(placeholder);
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        return null;
    }

    /**
     * Read a file out of the (encrypted) virtual file system and return its
     * decrypted bytes. Returns null if the file does not exist or cannot be
     * read. When the VFS is not encrypted, a normal file read is used.
     */
    private static byte[] read_vfs_file_bytes(String fname)
    {
        java.io.InputStream is = null;
        try
        {
            if (MainActivity.VFS_ENCRYPT)
            {
                info.guardianproject.iocipher.File f = new info.guardianproject.iocipher.File(fname);
                if (!f.exists())
                {
                    return null;
                }
                is = new info.guardianproject.iocipher.FileInputStream(f);
            }
            else
            {
                java.io.File f = new java.io.File(fname);
                if (!f.exists())
                {
                    return null;
                }
                is = new java.io.FileInputStream(f);
            }

            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[FILE_READ_BUF_BYTES];
            int length;
            while ((length = is.read(chunk)) > 0)
            {
                buffer.write(chunk, 0, length);
            }

            return buffer.toByteArray();
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
        finally
        {
            try
            {
                if (is != null)
                {
                    is.close();
                }
            }
            catch (Throwable e)
            {
                e.printStackTrace();
            }
        }

        return null;
    }

    /**
     * Rebuild the notification from the current call state and post it.
     * Called whenever the caller names, the mute state or the speaker
     * state change.
     */
    static void rebuild_and_post_notification()
    {
        try
        {
            if ((!running) || (nm3 == null) || (context_gas_static == null))
            {
                return;
            }

            noti_and_builder = buildNotification(global_gas_status);
            nm3.notify(ONGOING_CALL_AUDIO_NOTIFICATION_ID, noti_and_builder.n);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    private static void removeNotification()
    {
        try
        {
            nm3.cancel(ONGOING_CALL_AUDIO_NOTIFICATION_ID);
        }
        catch (Exception e)
        {
            // e.printStackTrace();
        }
    }

    public static void stop_me(boolean cancel_toxav_call)
    {
        stop_call_audio_service_cleanup();

        if (cancel_toxav_call)
        {
            try
            {
                // the notification stop button ends ALL running calls
                for (final Callstate call : Callstate.SLOT)
                {
                    if ((call.state == 0) || (call.friend_number < 0))
                    {
                        continue;
                    }

                    HelperCall.send_call_cancel(call.friend_number);
                }
            }
            catch (Exception e2)
            {
                e2.printStackTrace();
            }
        }

        try
        {
            stop_active_call();
        }
        catch (Exception e2)
        {
            e2.printStackTrace();
        }
    }

    /** Part of stop_me(): releases media session, threads and the notification. */
    private static void stop_call_audio_service_cleanup()
    {
        try
        {
            running = false;

            try
            {
                if (mediaSession != null)
                {
                    mediaSession.setActive(false);
                    mediaSession.release();
                    mediaSession = null;
                    Log.i(TAG, "MEDIA_SESSION: Released in stop_me()");
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            try
            {
                if (AudioCallThread != null)
                {
                    AudioCallThread.join();
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            try
            {
                ga_service.stopForeground(true);
            }
            catch (Exception e)
            {
                // e.printStackTrace();
            }

            try
            {
                ga_service.stopSelf();
            }
            catch (Exception e)
            {
                // e.printStackTrace();
            }

            ga_service = null;

            removeNotification();

            // Also remove a possibly still ringing "Incoming call" notification
            // (belt and braces: the call-end paths already cancel it, but the
            // full screen intent must never survive a stopped call service).
            HelperIncomingCallNotification.cancel(context_gas_static);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Refresh the names in the ongoing call notification. Called whenever
     * a call starts, ends or is promoted, so the notification never shows
     * a friend we are no longer talking to.
     */
    static void update_call_names()
    {
        rebuild_and_post_notification();
    }

    static void do_mute()
    {
        try
        {
            try
            {
                if (trifa_is_MicrophoneMute)
                {
                    audio_manager_s.setMicrophoneMute(false);
                    trifa_is_MicrophoneMute = false;
                }
                else
                {
                    audio_manager_s.setMicrophoneMute(true);
                    trifa_is_MicrophoneMute = true;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
                Log.i(TAG, "setMicrophoneMute:002:EE:" + e.getMessage());
            }

            try
            {
                if (trifa_is_MicrophoneMute)
                {
                    Runnable myRunnable = new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            try
                            {
                                Drawable d2a = new IconicsDrawable(context_gas_static).icon(
                                        GoogleMaterial.Icon.gmd_mic_off).backgroundColor(Color.TRANSPARENT).color(
                                        context_gas_static.getResources().getColor(R.color.colorPrimaryDark)).sizeDp(
                                        MIC_ICON_DP);
                                mute_button.setImageDrawable(d2a);
                            }
                            catch (Exception ignored)
                            {
                            }
                        }
                    };
                    callactivity_handler_s.post(myRunnable);
                }
                else
                {
                    Runnable myRunnable = new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            try
                            {
                                Drawable d2a = new IconicsDrawable(context_gas_static).icon(
                                        GoogleMaterial.Icon.gmd_mic).backgroundColor(Color.TRANSPARENT).color(
                                        context_gas_static.getResources().getColor(R.color.colorPrimaryDark)).sizeDp(
                                        MIC_ICON_DP);
                                mute_button.setImageDrawable(d2a);
                            }
                            catch (Exception ignored)
                            {
                            }
                        }
                    };
                    callactivity_handler_s.post(myRunnable);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
                Log.i(TAG, "setMicrophoneMute:003:EE:" + e.getMessage());
            }

            // rebuild the notification so the mute button shows the new state
            rebuild_and_post_notification();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Where the sound of the call is played right now. The answer comes from
     * Android itself, not from a saved flag, so it is also right after the
     * user plugs in a headset, after a Bluetooth device connects, or when
     * the phone refused to switch.
     */
    static int get_audio_route()
    {
        try
        {
            AudioManager manager = (AudioManager) context_gas_static.getSystemService(Context.AUDIO_SERVICE);

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S)
            {
                AudioDeviceInfo device = manager.getCommunicationDevice();
                if (device != null)
                {
                    return audio_route_of_device_type(device.getType());
                }
            }
            else
            {
                // old Android: only speakerphone on or off can be asked
                if (manager.isSpeakerphoneOn())
                {
                    return AUDIO_ROUTE_SPEAKER;
                }
                return AUDIO_ROUTE_EARPIECE;
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        // Android did not tell us: use the flag that we saved ourselves
        if (Callstate.get().audio_speaker)
        {
            return AUDIO_ROUTE_SPEAKER;
        }
        return AUDIO_ROUTE_EARPIECE;
    }

    /** Sorts the many Android audio device types into our four routes. */
    private static int audio_route_of_device_type(int device_type)
    {
        switch (device_type)
        {
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:
                return AUDIO_ROUTE_SPEAKER;
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_USB_HEADSET:
                return AUDIO_ROUTE_HEADSET;
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case AudioDeviceInfo.TYPE_BLE_HEADSET:
            case AudioDeviceInfo.TYPE_HEARING_AID:
                return AUDIO_ROUTE_BLUETOOTH;
            default:
                // the earpiece and anything we do not know
                return AUDIO_ROUTE_EARPIECE;
        }
    }

    /**
     * Icon of the speaker button in the notification. It shows what is
     * selected right now:
     *   loudspeaker -> speaker with sound waves
     *   earpiece    -> phone handset
     *   headset     -> headset
     *   bluetooth   -> bluetooth audio
     */
    private static Bitmap make_speaker_bitmap(int audio_route, int icon_color)
    {
        try
        {
            if (audio_route == AUDIO_ROUTE_EARPIECE)
            {
                Drawable handset = ContextCompat.getDrawable(context_gas_static, R.drawable.call_ic_earpiece);
                handset = handset.mutate();
                handset.setTint(icon_color);
                return drawableToBitmap(handset);
            }

            GoogleMaterial.Icon icon = GoogleMaterial.Icon.gmd_volume_up;
            if (audio_route == AUDIO_ROUTE_HEADSET)
            {
                icon = GoogleMaterial.Icon.gmd_headset;
            }
            else if (audio_route == AUDIO_ROUTE_BLUETOOTH)
            {
                icon = GoogleMaterial.Icon.gmd_bluetooth_audio;
            }
            return drawableToBitmap(new IconicsDrawable(context_gas_static).icon(icon).color(icon_color).sizeDp(ICON_DP));
        }
        catch (Throwable e)
        {
            e.printStackTrace();
            return drawableToBitmap(new IconicsDrawable(context_gas_static).icon(
                    GoogleMaterial.Icon.gmd_volume_up).color(icon_color).sizeDp(ICON_DP));
        }
    }

    /**
     * Toggle between loudspeaker and earpiece, using the same audio routing
     * helpers the call screen and the proximity sensor use.
     * Sound on the loudspeaker goes to the earpiece. Sound anywhere else
     * (earpiece, headset, bluetooth) goes to the loudspeaker.
     */
    static void do_speaker()
    {
        try
        {
            AudioManager manager = (AudioManager) context_gas_static.getSystemService(Context.AUDIO_SERVICE);

            // decide from where the sound really goes, not from a saved flag
            if (get_audio_route() == AUDIO_ROUTE_SPEAKER)
            {
                set_audio_to_ear(manager);
            }
            else
            {
                set_audio_to_loudspeaker(manager);
            }

            // rebuild the notification so it stays in sync
            rebuild_and_post_notification();
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    public static class ButtonReceiver extends BroadcastReceiver
    {
        @Override
        public void onReceive(Context context, Intent intent)
        {
            try
            {
                System.out.println("ButtonReceiver:" + intent.getAction());

                if (intent.getAction().equals(ACTION_STOP))
                {
                    stop_me(true);
                }
                else if (intent.getAction().equals(ACTION_MUTE))
                {
                    do_mute();
                }
                else if (intent.getAction().equals(ACTION_SPEAKER))
                {
                    do_speaker();
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }
}
