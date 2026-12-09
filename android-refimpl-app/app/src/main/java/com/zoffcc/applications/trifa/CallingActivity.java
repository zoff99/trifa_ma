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

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioManager;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.preference.PreferenceManager;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.speech.levelmeter.BarLevelDrawable;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import static android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM;
import static com.zoffcc.applications.nativeaudio.NativeAudio.get_aec_active;
import static com.zoffcc.applications.nativeaudio.NativeAudio.get_vu_in;
import static com.zoffcc.applications.nativeaudio.NativeAudio.get_vu_out;
import static com.zoffcc.applications.nativeaudio.NativeAudio.set_aec_active;
import static com.zoffcc.applications.nativeaudio.NativeAudio.set_rnnoise_active;
import static com.zoffcc.applications.nativeaudio.NativeAudio.set_rec_preset;
import static com.zoffcc.applications.trifa.CameraWrapper.camera_preview_call_back_ts_first_frame;
import static com.zoffcc.applications.trifa.CameraWrapper.getRotation;
import static com.zoffcc.applications.trifa.CustomVideoImageView.video_output_orentation_update;
import static com.zoffcc.applications.trifa.HeadsetStateReceiver.isBluetoothConnected;
import static com.zoffcc.applications.trifa.HelperFriend.main_get_friend;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperGeneric.format_timeduration_from_seconds;
import static com.zoffcc.applications.trifa.HelperGeneric.reset_audio_mode;
import static com.zoffcc.applications.trifa.HelperGeneric.set_audio_to_ear;
import static com.zoffcc.applications.trifa.HelperGeneric.set_audio_to_headset;
import static com.zoffcc.applications.trifa.HelperGeneric.set_audio_to_loudspeaker;
import static com.zoffcc.applications.trifa.HelperGeneric.set_calling_audio_mode;
import static com.zoffcc.applications.trifa.HelperGeneric.update_bitrates;
import static com.zoffcc.applications.trifa.HelperGeneric.update_fps;
import static com.zoffcc.applications.trifa.MainActivity.GLOBAL_AV_BUFFER_MS;
import static com.zoffcc.applications.trifa.MainActivity.PREF__X_misc_button_enabled;
import static com.zoffcc.applications.trifa.MainActivity.PREF__allow_screen_off_in_audio_call;
import static com.zoffcc.applications.trifa.MainActivity.PREF__audio_play_volume_percent;
import static com.zoffcc.applications.trifa.MainActivity.PREF__h264_encoder_use_intra_refresh;
import static com.zoffcc.applications.trifa.MainActivity.PREF__use_H264_hw_encoding;
import static com.zoffcc.applications.trifa.MainActivity.PREF__use_software_aec;
import static com.zoffcc.applications.trifa.MainActivity.PREF__video_call_quality;
import static com.zoffcc.applications.trifa.MainActivity.PREF__video_cam_resolution;
import static com.zoffcc.applications.trifa.MainActivity.PREF__video_play_delay_ms;
import static com.zoffcc.applications.trifa.MainActivity.PREF__window_security;
import static com.zoffcc.applications.trifa.MainActivity.audio_manager_s;
import static com.zoffcc.applications.trifa.MainActivity.context_s;
import static com.zoffcc.applications.trifa.MainActivity.set_audio_play_volume_percent;
import static com.zoffcc.applications.trifa.MainActivity.tox_friend_get_connection_status;
import static com.zoffcc.applications.trifa.MainActivity.tox_set_onion_active;
import static com.zoffcc.applications.trifa.MainActivity.toxav_option_set;
import static com.zoffcc.applications.trifa.TRIFAGlobals.DEBUG_VIDEO_CAPTURE_TAG;
import static com.zoffcc.applications.trifa.TRIFAGlobals.GLOBAL_INIT_PLAY_DELAY;
import static com.zoffcc.applications.trifa.TRIFAGlobals.GLOBAL_PLAY_DELAY_SETTING_NAME;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_ENCODER_MAX_BITRATE_HIGH;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_ENCODER_MAX_BITRATE_LOW;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_ENCODER_MAX_BITRATE_MED;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_ENCODER_MAX_QUANTIZER_HIGH;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_ENCODER_MAX_QUANTIZER_LOW;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_ENCODER_MAX_QUANTIZER_MED;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_ENCODER_MIN_BITRATE_HIGH;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_ENCODER_MIN_BITRATE_LOW;
import static com.zoffcc.applications.trifa.TRIFAGlobals.VIDEO_ENCODER_MIN_BITRATE_MED;

public class CallingActivity extends AppCompatActivity implements CameraWrapper.CamOpenOverCallback, SensorEventListener
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_640 = 640;
    private static final int VALUE_480 = 480;
    private static final int VALUE_20 = 20;
    private static final int VALUE_1000 = 1000;
    private static final int VALUE_100 = 100;
    private static final float VALUE_0_3F = 0.3f;
    private static final int VALUE_27 = 27;
    private static final int VALUE_3 = 3;
    private static final int VALUE_28 = 28;
    private static final int VALUE_30 = 30;
    private static final float VALUE_90_0F = 90.0f;
    private static final float VALUE_140_0F = 140.0f;
    private static final double VALUE_1_5 = 1.5;
    private static final int VALUE_180 = 180;
    private static final float VALUE_0_7F = 0.7f;
    private static final int VALUE_150 = 150;
    private static final int VALUE_4 = 4;
    private static final float VALUE_0_4F = 0.4f;
    private static final int VALUE_64 = 64;
    private static final int VALUE_90 = 90;
    private static final int VALUE_12 = 12;
    private static final int VALUE_168 = 168;
    private static final int VALUE_224 = 224;
    private static final int VALUE_8 = 8;
    private static final int VALUE_96 = 96;
    private static final int VALUE_16 = 16;
    private static final int VALUE_10 = 10;
    private static final int VALUE_44 = 44;
    private static final int VALUE_70 = 70;
    private static final int VALUE_6 = 6;
    private static final int VALUE_300 = 300;
    private static final int VALUE_160 = 160;
    private static final int VALUE_120 = 120;
    private static final int VALUE_270 = 270;
    private static final int VALUE_5 = 5;
    private static final float VALUE_100F = 100f;
    private static final int VALUE_24 = 24;
    private static final int VALUE_140 = 140;
    private static final float VALUE_0_9F = 0.9f;
    private static final int DELAY_MS_50 = 50;

    // private static final boolean AUTO_HIDE = true;
    // private static final int AUTO_HIDE_DELAY_MILLIS = 1000;
    // private static final int UI_ANIMATION_DELAY = 300;
    static final int FRONT_CAMERA_USED = 1;
    static final int BACK_CAMERA_USED = 2;
    static int active_camera_type = FRONT_CAMERA_USED;
    static CustomVideoImageView mContentView;
    // (5) optional SurfaceView for native incoming-video rendering
    static SurfaceView incoming_video_surface_view = null;

    // second call (slot 1) UI
    static View second_call_tile = null;
    static ImageView second_call_video_view = null;
    static TextView second_call_name = null;
    static ImageView second_call_avatar = null;
    static ImageButton second_call_mute_button = null;
    static ImageButton second_call_end_button = null;
    static View second_call_banner = null;
    static TextView second_call_banner_text = null;
    static TextView second_call_banner_name = null;
    static ImageView second_call_banner_avatar = null;
    static View call_split_swap_button = null;
    static View call_split_divider = null;
    // "Add call" button inside the name pill, and the box around it
    static View add_call_section = null;
    static ImageButton add_call_button = null;
    // widest the friend name may get, without and with the "Add call" button
    private static final int CALL_NAME_MAX_WIDTH_DP = 180;
    private static final int CALL_NAME_MAX_WIDTH_WITH_ADD_DP = 120;
    // "current" mode must keep at least this fraction of the incoming frame
    // area visible. 0.5f = 50%. If filling the whole box would crop away more
    // than that, the video box stops growing and the leftover space is bars.
    private static final float CURRENT_MODE_MIN_VISIBLE_AREA = 0.5f;
    static View call_contact_pill = null;
    // True while the accepted second call makes the screen a 50/50 split.
    // Main-bottom variant: slot 0 (main) owns the BOTTOM half, slot 1 owns
    // the TOP half. The normal bottom buttons belong to the bottom call.
    static boolean two_call_split_active = false;
    static boolean incoming_surface_active = false;
    // (6) opt-in correct-aspect layout. Default "current" mode must not
    // change the existing full-screen rendering path at all.
    static boolean incoming_aspect_layout_applied = false;
    static Drawable incoming_video_original_background = null;
    static ViewGroup calling_activity_top_viewgroup_vg;
    static ImageView caller_avatar_view;
    static ImageView call_contact_avatar;
    static ImageButton accept_button = null;
    // the bottom button bar and the two audio level bars, only needed to
    // change the look of the incoming call answer screen
    static View bottom_bar_view = null;
    static View audio_meters_view = null;
    static View answer_target_static = null;
    static View decline_target_static = null;
    static View decline_rail_static = null;
    static View decline_hint_static = null;
    // distance of the bottom button bar from the bottom screen edge, in dp
    // (must match android:layout_marginBottom of @id/bottom in the layout)
    private static final int BOTTOM_BAR_MARGIN_DP_RUNNING_CALL = 24;
    // on the incoming call answer screen the buttons sit higher
    private static final int BOTTOM_BAR_MARGIN_DP_INCOMING_ANSWER = 72;
    // size of the round accept and decline buttons, in dp
    // (the running call values must match the layout: 56dp buttons, 16dp padding)
    private static final int ANSWER_BUTTON_SIZE_DP_RUNNING_CALL = 56;
    private static final int ANSWER_BUTTON_PADDING_DP_RUNNING_CALL = 16;
    // on the incoming call answer screen they are larger, like in other call apps
    private static final int ANSWER_BUTTON_SIZE_DP_INCOMING_ANSWER = 80;
    private static final int ANSWER_BUTTON_PADDING_DP_INCOMING_ANSWER = 22;
    // the 'drag up to answer' text sits this far above the target ring, in dp
    private static final int ANSWER_HINT_GAP_DP = 14;
    // about half the height of the hint text line (12sp), in dp
    private static final int ANSWER_HINT_HALF_HEIGHT_DP = 8;
    ImageButton decline_button = null;
    // Drag-to-answer (Design C): lift the green button up to the target ring.
    ImageView answer_target = null;
    View answer_rail = null;
    TextView answer_hint = null;
    int answer_drag_distance_px = 0;
    int answer_drag_threshold_px = 0;
    float answer_drag_start_raw_y = 0f;
    boolean answer_dragging = false;
    // Drag-to-decline: same gesture as drag-to-answer, for the red button
    // (only while a call waits for an answer)
    boolean decline_dragging = false;
    float decline_drag_start_raw_y = 0f;
    static ImageButton camera_toggle_button = null;
    static ImageButton mute_button = null;
    static ImageButton quality_toggle_button = null;
    // Incoming video aspect ratio toggle, bottom bar between quality and mute.
    static ImageButton aspect_toggle_button = null;
    static Button video_box_aec_button = null;
    static View video_box_aec = null;
    ImageButton misc_button = null;
    TextView misc_button_pad = null;
    static View calling_friend_online_status = null;
    static ImageView audio_device_icon = null;
    static TextView top_text_line = null;
    static TextView call_subtitle = null;
    static TextView call_status_time = null;
    static TextView call_status_battery = null;
    static CallingActivity ca = null;
    static String top_text_line_str1 = "";
    static String top_text_line_str2 = "";
    static String top_text_line_str3 = "";
    static String top_text_line_str4 = "";
    Handler callactivity_handler = null;
    static Handler callactivity_handler_s = null;
    static boolean trifa_is_MicrophoneMute = false;
    private static final String TAG = "trifa.CallingActivity";
    static CameraSurfacePreview cameraSurfacePreview = null;
    static CameraDrawingOverlay drawingOverlay = null;
    static float mPreviewRate = -1f;
    static AudioRecording audio_thread = null;
    static AudioReceiver audio_receiver_thread = null;
    private SensorManager sensor_manager = null;
    private Sensor proximity_sensor = null;
    private Sensor accelerometer_sensor = null;
    static int device_orientation = 0;
    public static String channelId = "";
    static NotificationChannel notification_channel_call_audio_play_service = null;
    static NotificationManager nmn3 = null;
    PowerManager pm = null;
    PowerManager.WakeLock wl1 = null;
    PowerManager.WakeLock wl2 = null;
    static TextView right_top_text_1 = null;
    static TextView right_top_text_1b = null;
    static TextView right_top_text_2 = null;
    static TextView right_top_text_3 = null;
    static TextView right_top_text_4 = null;
    static TextView call_debug_extra = null;
    static View call_debug_panel = null;
    static TextView right_left_text_1 = null;
    static TextView debug001_text = null;
    static View box_right_volumeslider_01 = null;
    static SeekBar volume_slider_seekbar_01 = null;
    static View call_volume_handle = null;
    static TextView call_volume_percent = null;
    static View call_volume_rail = null;
    // AEC / NS toggles shown to the LEFT of the volume rail (Design A1).
    static View call_toggle_aec_button = null;
    static View call_toggle_ns_button = null;
    static ImageView call_toggle_aec_icon = null;
    static ImageView call_toggle_ns_icon = null;
    static View call_toggle_aec_dot = null;
    static View call_toggle_ns_dot = null;
    static TextView call_toggle_aec_label = null;
    static TextView call_toggle_ns_label = null;
    static boolean volume_rail_open = false;
    static Runnable volume_rail_hide_runnable = null;
    private static final long VOLUME_RAIL_TIMEOUT_MS = 4000;
    View box_right_video_add_delay_slider_01 = null;
    // static SeekBar video_add_delay_slider_seekbar_01 = null;
    // static TextView video_add_delay_slider_infotext_01 = null;
    BarLevelDrawable audio_bar_in_v = null;
    BarLevelDrawable audio_bar_out_v = null;
    static int activity_state = 0;
    static View video_box_self_preview_01 = null;
    static View self_preview_content = null;
    static boolean self_preview_hidden_by_user = false;
    static View video_box_left_top_01 = null;
    static View video_box_right_top_01 = null;
    final static String MIME_TYPE = "video/avc";   // H.264 Advanced Video Coding
    final static int FRAME_RATE = 20;              // ~ estimated fps
    final static int IFRAME_INTERVAL = 1;          // n seconds between I-frames
    final static int IFRAME_INTERVAL_START = 1;          // n seconds between I-frames
    private static MediaCodec.BufferInfo mBufferInfo;
    private static MediaCodec mEncoder;
    private static MediaPlayer mMediaPlayer = null;
    private static MediaFormat video_encoder_format = null;
    private static int video_encoder_width = VALUE_640; // start a dummy start value, DO NOT CHANGE
    private static int video_encoder_height = VALUE_480; // start a dummy start value, DO NOT CHANGE
    private static int v_bitrate_bits_per_second = VALUE_20 * VALUE_1000; // video bitrate <n> bps, in bits per second
    private static long encode_last_v_bitrate_change = -1;
    public static byte[] global_sps_pps_nal_unit_bytes = null;
    public static int send_sps_pps_every_x_frames_current = 0;
    public static int send_sps_pps_every_x_frames = 2;
    public static int set_vdelay_every_x_frames_current = 0;
    public static int set_vdelay_every_x_frames = VALUE_100;
    private static float slider_alpha = VALUE_0_3F;
    static boolean camera_toggle_button_pressed = false;
    static byte[] arr_h264_enc = null;
    private static int volume_bubble_retries = 0;

    private static DetectHeadset dh = null;
    public static long calling_activity_start_ms = 0;
    private static int BUFFER_DEQUEUE_TIMEOUT_US = 0; // "us" fetch encoded data from encoder
    private static int BUFFER_DEQUEUE_FEEDER_TIMEOUT_US = 0; // "us" feed raw data to encoder

    static Object VIDEO_ROTATION_LOCK = new Object();

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        // startActivity called from non-Activity context
        Log.i(TAG, "onCreate:01");

        stopConfGroupAudioService();

        setupShowWhenLockedFlags();

        // The accept screen is now visible (either started directly, or by
        // the system through the full screen intent). Remove the ringing
        // "Incoming call" notification, it has done its job.
        HelperIncomingCallNotification.cancel(this);

        super.onCreate(savedInstanceState);

        incoming_aspect_layout_applied = false;
        incoming_video_original_background = null;

        calling_activity_start_ms = System.currentTimeMillis();

        Log.i(TAG, "onCreate:02");

        dh = new DetectHeadset(this);

        // Read the renderer choices before inflating the call layout, so
        // every new call uses the current settings even when it is started
        // directly from the background service.
        MainActivity.reload_incoming_video_preferences(
                PreferenceManager.getDefaultSharedPreferences(getApplicationContext()));

        setContentView(R.layout.activity_calling);
        apply_fullscreen();

        SharedPreferences settings_cs1 = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
        PREF__video_play_delay_ms = settings_cs1.getInt(GLOBAL_PLAY_DELAY_SETTING_NAME, GLOBAL_INIT_PLAY_DELAY);
        Log.i(TAG, "pref:get:PREF__video_play_delay_ms=" + PREF__video_play_delay_ms);
        PREF__audio_play_volume_percent = settings_cs1.getInt("audio_play_volume_percent", VALUE_100);
        Log.i(TAG, "pref:get:PREF__audio_play_volume_percent=" + PREF__audio_play_volume_percent);

        top_text_line = (TextView) findViewById(R.id.top_text_line);
        call_subtitle = (TextView) findViewById(R.id.call_subtitle);
        call_status_time = (TextView) findViewById(R.id.call_status_time);
        call_status_battery = (TextView) findViewById(R.id.call_status_battery);
        update_custom_status();
        accept_button = (ImageButton) findViewById(R.id.accept_button);
        bottom_bar_view = findViewById(R.id.bottom);
        answer_target_static = findViewById(R.id.call_answer_target);
        decline_target_static = findViewById(R.id.call_decline_target);
        decline_rail_static = findViewById(R.id.call_decline_rail);
        decline_hint_static = findViewById(R.id.call_decline_hint);
        audio_meters_view = findViewById(R.id.call_audio_meters);
        decline_button = (ImageButton) findViewById(R.id.decline_button);
        answer_target = (ImageView) findViewById(R.id.call_answer_target);
        answer_rail = findViewById(R.id.call_answer_rail);
        answer_hint = (TextView) findViewById(R.id.call_answer_hint);
        setup_answer_drag();
        camera_toggle_button = (ImageButton) findViewById(R.id.camera_toggle_button);
        mute_button = (ImageButton) findViewById(R.id.mute_button);
        video_box_aec_button = findViewById(R.id.video_box_aec_button);
        quality_toggle_button = findViewById(R.id.quality_toggle_button);
        aspect_toggle_button = (ImageButton) findViewById(R.id.aspect_toggle_button);
        video_box_aec = findViewById(R.id.video_box_aec);
        audio_device_icon = (ImageView) findViewById(R.id.audio_device_icon);
        misc_button = (ImageButton) findViewById(R.id.misc_button);
        misc_button_pad = (TextView) findViewById(R.id.misc_button_pad);
        calling_friend_online_status = (View) findViewById(R.id.calling_friend_online_status);

        int conn_status = tox_friend_get_connection_status(tox_friend_by_public_key__wrapper(Callstate.get().friend_pubkey));
        updateFriendOnlineStatusColor(conn_status);

        audio_bar_in_v = (BarLevelDrawable) findViewById(R.id.audio_bar_in_v);
        audio_bar_out_v = (BarLevelDrawable) findViewById(R.id.audio_bar_out_v);
        audio_bar_in_v.setModernStyle(true);
        audio_bar_out_v.setModernStyle(true);

        if (PREF__window_security)
        {
            // prevent screenshots and also dont show the window content in recent activity screen
            initializeScreenshotSecurity(this);
        }

        trifa_is_MicrophoneMute = false;
        self_preview_hidden_by_user = false;
        ca = this;

        sensor_manager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        proximity_sensor = sensor_manager.getDefaultSensor(Sensor.TYPE_PROXIMITY);
        accelerometer_sensor = sensor_manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        pm = (PowerManager) getSystemService(Context.POWER_SERVICE);

        callactivity_handler = new Handler(getMainLooper());
        callactivity_handler_s = callactivity_handler;

        // set volume control -------------
        System.out.println("AVCS:MUSIC:0");
        setupVolumeControlStream();

        // set volume control -------------

        mContentView = (CustomVideoImageView) findViewById(R.id.video_view);

        // (5) optional SurfaceView for native incoming-video rendering (default on)
        incoming_video_surface_view = (SurfaceView) findViewById(R.id.incoming_video_surface);
        setupIncomingVideoSurfaceView();
        update_incoming_video_surface_visibility();

        calling_activity_top_viewgroup_vg = (ViewGroup) findViewById(R.id.calling_activity_top_viewgroup);
        update_incoming_video_aspect_layout();

        caller_avatar_view = (ImageView) findViewById(R.id.caller_avatar_view);
        call_contact_avatar = (ImageView) findViewById(R.id.call_contact_avatar);
        call_contact_pill = findViewById(R.id.call_contact_pill);

        video_box_self_preview_01 = findViewById(R.id.video_box_self_preview_01);
        self_preview_content = findViewById(R.id.call_self_preview_content);
        video_box_left_top_01 = findViewById(R.id.video_box_left_top_01);
        video_box_right_top_01 = findViewById(R.id.video_box_right_top_01);

        video_box_self_preview_01.setVisibility(View.INVISIBLE);
        setupVideoBoxSelfPreview01ClickListener();
        video_box_left_top_01.setVisibility(View.INVISIBLE);
        video_box_right_top_01.setVisibility(View.INVISIBLE);

        volume_slider_seekbar_01 = (SeekBar) findViewById(R.id.volume_slider_seekbar);
        box_right_volumeslider_01 = (View) findViewById(R.id.video_box_right_volumeslider_01);
        call_volume_handle = findViewById(R.id.call_volume_handle);
        call_volume_percent = (TextView) findViewById(R.id.call_volume_percent);
        call_volume_rail = findViewById(R.id.call_volume_rail);
        call_toggle_aec_button = findViewById(R.id.call_toggle_aec_button);
        call_toggle_ns_button = findViewById(R.id.call_toggle_ns_button);
        call_toggle_aec_icon = (ImageView) findViewById(R.id.call_toggle_aec_icon);
        call_toggle_ns_icon = (ImageView) findViewById(R.id.call_toggle_ns_icon);
        call_toggle_aec_dot = findViewById(R.id.call_toggle_aec_dot);
        call_toggle_ns_dot = findViewById(R.id.call_toggle_ns_dot);
        call_toggle_aec_label = (TextView) findViewById(R.id.call_toggle_aec_label);
        call_toggle_ns_label = (TextView) findViewById(R.id.call_toggle_ns_label);

        // Design C volume rail: closed by default, opened only by the edge handle.
        box_right_volumeslider_01.setVisibility(View.GONE);
        box_right_volumeslider_01.setAlpha(1.0f);
        init_add_call_ui();
        init_second_call_ui();

        setup_volume_rail();
        update_volume_percent_ui(PREF__audio_play_volume_percent);

        setupVolumeSliderSeekbar01SeekBarChangeListener();


        box_right_video_add_delay_slider_01 = (View) findViewById(R.id.video_box_right_video_add_delay_slider_01);
        box_right_video_add_delay_slider_01.setVisibility(View.VISIBLE);
        box_right_video_add_delay_slider_01.setAlpha(slider_alpha);


//        video_add_delay_slider_seekbar_01.setOnTouchListener(new View.OnTouchListener()
//        {
//            @Override
//            public boolean onTouch(View v, MotionEvent event)
//            {
//                // Log.i(TAG, "volume_slider_seekbar_01.setOnTouchListener:touch:action:" + event.getAction());
//
//                if (event.getAction() == MotionEvent.ACTION_UP)
//                {
//                    try
//                    {
//                        box_right_video_add_delay_slider_01.setAlpha(slider_alpha);
//                    }
//                    catch (Exception e)
//                    {
//                        e.printStackTrace();
//                        Log.i(TAG, "volume_slider_seekbar_01.setOnTouchListener:touch:001:EE:" + e.getMessage());
//                    }
//                }
//                else if ((event.getAction() == MotionEvent.ACTION_DOWN) ||
//                         (event.getAction() == MotionEvent.ACTION_CANCEL))
//                {
//                    try
//                    {
//                        box_right_video_add_delay_slider_01.setAlpha(1.0f);
//                    }
//                    catch (Exception e)
//                    {
//                        e.printStackTrace();
//                        Log.i(TAG, "volume_slider_seekbar_01.setOnTouchListener:touch:001:EE:" + e.getMessage());
//                    }
//                }
//                return false;
//            }
//        });
//
//
//        video_add_delay_slider_seekbar_01.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
//        {
//            @Override
//            public void onProgressChanged(SeekBar s, int progress_value, boolean from_user)
//            {
////                if ((progress_value >= 0) && (progress_value <= 100))
////                {
////                    try
////                    {
////                        // PREF__video_play_delay_ms = progress_value * 5;
////                        try
////                        {
////                            int res = toxav_option_set(tox_friend_by_public_key__wrapper(Callstate.friend_pubkey),
////                                                       ToxVars.TOXAV_OPTIONS_OPTION.TOXAV_DECODER_VIDEO_ADD_DELAY_MS.value,
////                                                       -PREF__video_play_delay_ms);
////                            Log.i(TAG, "play_delay_ms=" + -PREF__video_play_delay_ms + ":res=" + res);
////                        }
////                        catch (Exception e)
////                        {
////                            e.printStackTrace();
////                            Log.i(TAG, "TOXAV_DECODER_VIDEO_ADD_DELAY_MS:EE:" + e.getMessage());
////                        }
////
////                        try
////                        {
////                            int res = toxav_option_set(tox_friend_by_public_key__wrapper(Callstate.friend_pubkey),
////                                                       ToxVars.TOXAV_OPTIONS_OPTION.TOXAV_DECODER_VIDEO_BUFFER_MS.value,
////                                                       GLOBAL_AV_BUFFER_MS);
////                            Log.i(TAG,
////                                  "TOXAV_DECODER_VIDEO_BUFFER_MS:001 set to ms=" + GLOBAL_AV_BUFFER_MS + ":res=" + res);
////                        }
////                        catch (Exception e)
////                        {
////                            e.printStackTrace();
////                            Log.i(TAG, "TOXAV_DECODER_VIDEO_BUFFER_MS:EE:" + e.getMessage());
////                        }
////
////                        video_add_delay_slider_infotext_01.setText(
////                                getString(R.string.CallingActivity_23) + " " + PREF__video_play_delay_ms + " ms");
////
////                        SharedPreferences settings_cs1 = PreferenceManager.getDefaultSharedPreferences(
////                                getApplicationContext());
////
////                        settings_cs1.edit().putInt(GLOBAL_PLAY_DELAY_SETTING_NAME, PREF__video_play_delay_ms).apply();
////                        Log.i(TAG, "pref:set:PREF__video_play_delay_ms=" + PREF__video_play_delay_ms);
////
////                        if (PREF__video_play_delay_ms > 490)
////                        {
////                        }
////                        else if (PREF__video_play_delay_ms < 0)
////                        {
////                        }
////                        else
////                        {
////                        }
////                    }
////                    catch (Exception ee)
////                    {
////                        ee.printStackTrace();
////                        Log.i(TAG, "pref:set:PREF__video_play_delay_ms:EE:" + ee.getMessage());
////                    }
////                }
//            }
//
//            @Override
//            public void onStartTrackingTouch(SeekBar seekBar)
//            {
//            }
//
//            @Override
//            public void onStopTrackingTouch(SeekBar seekBar)
//            {
//            }
//        });


        refresh_call_avatars();

        right_top_text_1 = (TextView) findViewById(R.id.right_top_text_1);
        right_top_text_1b = (TextView) findViewById(R.id.right_top_text_1b);
        right_top_text_2 = (TextView) findViewById(R.id.right_top_text_2);
        right_top_text_3 = (TextView) findViewById(R.id.right_top_text_3);
        right_top_text_4 = (TextView) findViewById(R.id.right_top_text_4);
        call_debug_extra = (TextView) findViewById(R.id.call_debug_extra);
        call_debug_panel = findViewById(R.id.call_debug_panel);
        call_debug_panel.setVisibility(View.GONE);
        setupCallDebugToggleClickListener();
        right_left_text_1 = (TextView) findViewById(R.id.right_left_text_1);

        debug001_text = (TextView) findViewById(R.id.debug001_text);
        debug001_text.setText("VIDEO");
        if (Callstate.get().audio_call)
        {
            debug001_text.setText("*AUDIO*");
        }

        // ------ only for debugging ------
        debug001_text.setVisibility(View.INVISIBLE);
        // ------ only for debugging ------

        update_bitrates();
        update_fps();
        update_call_time();
        set_video_delay_ms();
        set_audio_play_volume();

        update_quality_button();

        setupLoudspeakerIfNoHeadset();
        update_quality_button();

        setupQualityToggleButtonClickListener();

        setupAspectToggleButtonClickListener();
        update_aspect_toggle_button();

        try
        {
            video_box_aec_button.setText("AEC: " + get_aec_active());
        }
        catch (Exception e)
        {
        }
        setupVideoBoxAecButtonTouchListener();


        setupMiscActionButton();

        update_mute_button();
        setupMuteButtonTouchListener();

        // on startup always use front camera
        active_camera_type = FRONT_CAMERA_USED;

        decline_button.setImageResource(R.drawable.call_ic_end);
        decline_button.setBackgroundResource(R.drawable.call_btn_end);
        decline_button.setColorFilter(Color.WHITE);
        accept_button.setImageResource(R.drawable.call_ic_accept);
        accept_button.setBackgroundResource(R.drawable.call_btn_accept);
        accept_button.setColorFilter(Color.WHITE);

        setupInitialCallButtonState();

        updateInitialCameraButton();

        setupCameraToggleButtonTouchListener();

        Log.i(TAG, "start:0001");
        initUI();
        Log.i(TAG, "start:0002");
        initViewParams();
        Log.i(TAG, "start:0003");

        top_text_line_str1 = Callstate.get().friend_alias_name;
        top_text_line_str2 = "";
        top_text_line_str3 = "";
        top_text_line_str4 = "";
        update_top_text_line();

        setupDeclineButtonTouchListener();

        Log.i(TAG, "onCreate:99");
    }

    // ---- extracted from onCreate ----
    private void updateInitialCameraButton()
    {
        if (active_camera_type == FRONT_CAMERA_USED)
        {
            update_camera_button();
            Log.i(TAG, "active_camera_type(5)=" + active_camera_type);
        }
        else
        {
            update_camera_button();
            Log.i(TAG, "active_camera_type(6)=" + active_camera_type);
        }
    }

    // ---- extracted from onCreate ----
    private void setupInitialCallButtonState()
    {
        if (Callstate.get().accepted_call == 1)
        {
            // HINT: also when starting a call ourselves!!
            caller_avatar_view.setVisibility(Callstate.get().audio_call ? View.VISIBLE : View.GONE);
            set_call_action_visible(accept_button, false);
            set_call_action_visible(camera_toggle_button, !Callstate.get().audio_call);
            set_call_action_visible(mute_button, true);
            update_quality_button_visibility();
            update_quality_button();
            update_aspect_toggle_visibility();
            update_aspect_toggle_button();
            update_mute_button();
            update_camera_button();
            set_volume_handle_visible(true);

            stop_ringtone();
            set_calling_audio_mode();
        }
        else
        {
            caller_avatar_view.setVisibility(View.VISIBLE);
            set_call_action_visible(accept_button, true);
            reset_answer_drag();
            set_call_action_visible(camera_toggle_button, false);
            set_call_action_visible(mute_button, false);
            set_call_action_visible(quality_toggle_button, false);
            set_call_action_visible(aspect_toggle_button, false);
            update_mute_button();
            update_camera_button();
            set_volume_handle_visible(false);

            // the call may be gone already, then nothing may ring
            if (Callstate.get().state != 0)
            {
                start_ringtone();
            }
        }
    }

    // ---- extracted from onCreate ----
    private void setupLoudspeakerIfNoHeadset()
    {
        try
        {
            if (!dh._Detect())
            {
                AudioManager manager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                set_audio_to_loudspeaker(manager);
            }
        }
        catch (Exception ignored)
        {
        }
    }

    // ---- extracted from onCreate ----
    private void setupCallDebugToggleClickListener()
    {
        findViewById(R.id.call_debug_toggle).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                boolean show = call_debug_panel.getVisibility() != View.VISIBLE;
                call_debug_panel.setVisibility(show ? View.VISIBLE : View.GONE);
                if (show)
                {
                    HelperGeneric.update_bitrates();
                    HelperGeneric.update_fps();
                }
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupVolumeControlStream()
    {
        try
        {
            setVolumeControlStream(AudioManager.STREAM_VOICE_CALL);
        }
        catch (Exception e2)
        {
            e2.printStackTrace();
        }
    }

    // ---- extracted from onCreate ----
    private void updateFriendOnlineStatusColor(int conn_status)
    {
        if (conn_status == ToxVars.TOX_CONNECTION.TOX_CONNECTION_UDP.value)
        {
            calling_friend_online_status.setBackgroundColor(Color.parseColor("#04b431"));
        }
        else if (conn_status == ToxVars.TOX_CONNECTION.TOX_CONNECTION_TCP.value)
        {
            calling_friend_online_status.setBackgroundColor(Color.parseColor("#ffce00"));
        }
        else
        {
            calling_friend_online_status.setBackgroundColor(Color.parseColor("#ff0000"));
        }
    }

    // ---- extracted from onCreate ----
    private void stopConfGroupAudioService()
    {
        try
        {
            ConfGroupAudioService.stop_me(false);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- extracted from onCreate ----
    private void setupMiscActionButton()
    {
        if (PREF__X_misc_button_enabled)
        {
            set_call_action_visible(misc_button, true);
            misc_button_pad.setVisibility(View.GONE);

            misc_button.setImageResource(R.drawable.chat_ic_more);
            misc_button.setBackgroundResource(R.drawable.call_btn_neutral);
            misc_button.setColorFilter(call_color(R.color.call_btn_neutral_icon));

            misc_button.setOnTouchListener(new View.OnTouchListener()
            {
                @Override
                public boolean onTouch(View v, MotionEvent event)
                {
                    if (event.getAction() != MotionEvent.ACTION_UP)
                    {
                        try
                        {
                            misc_button.setBackgroundResource(R.drawable.call_btn_active);
                            misc_button.setColorFilter(call_color(R.color.call_btn_active_icon));
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }
                    else
                    {
                        try
                        {
                            misc_button.setBackgroundResource(R.drawable.call_btn_neutral);
                            misc_button.setColorFilter(call_color(R.color.call_btn_neutral_icon));

                            // send misc. message to friend, and do NOT save to DB
                            // TODO: use new functions to send the message
                            //
                            //MainActivity.send_message_result result = tox_friend_send_message_wrapper(
                            //        tox_friend_by_public_key__wrapper(Callstate.friend_pubkey), 0,
                            //        PREF__X_misc_button_msg);
                            //long res = result.msg_num;
                            //Log.i(TAG, "tox_friend_send_message_wrapper:result=" + res);
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }
                    return true;
                }
            });


        }
        else
        {
            set_call_action_visible(misc_button, false);
            misc_button_pad.setVisibility(View.GONE);
        }
    }

    // ---- extracted from onCreate ----
    private void setupIncomingVideoSurfaceView()
    {
        if (incoming_video_surface_view != null)
        {
            incoming_video_surface_view.getHolder().addCallback(new SurfaceHolder.Callback()
            {
                @Override
                public void surfaceCreated(SurfaceHolder holder)
                {
                    MainActivity.video_in_surface = holder.getSurface();
                    Log.i(TAG, "incoming video surface created");
                    update_incoming_video_surface_rotation();
                    update_incoming_video_surface_visibility();
                    update_incoming_video_aspect_layout();
                }

                @Override
                public void surfaceChanged(SurfaceHolder holder, int format, int width, int height)
                {
                    update_incoming_video_surface_rotation();
                    update_incoming_video_aspect_layout();
                }

                @Override
                public void surfaceDestroyed(SurfaceHolder holder)
                {
                    MainActivity.video_in_surface = null;
                    incoming_surface_active = false;
                    Log.i(TAG, "incoming video surface destroyed");
                    try
                    {
                        MainActivity.releaseYUVSurfaceCache_native();
                    }
                    catch (Throwable t)
                    {
                        t.printStackTrace();
                    }
                    update_incoming_video_surface_visibility();
                }
            });
        }
    }

    // ---- extracted from onCreate ----
    private void setupShowWhenLockedFlags()
    {
        if (Build.VERSION.SDK_INT >= VALUE_27)
        {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            // Keep the screen on while the call screen is visible (ringing
            // or in a call). setShowWhenLocked/setTurnScreenOn do NOT
            // include this, the legacy branch below already had it.
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        else
        {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
    }

    // ---- extracted from onCreate ----
    private void setupDeclineButtonTouchListener()
    {
        decline_button.setOnTouchListener(new View.OnTouchListener()
        {
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                try
                {
                    if (is_incoming_answer_screen())
                    {
                        // a call waits for an answer: a touch alone must not
                        // decline it, the button has to be dragged up
                        return handle_decline_drag(event);
                    }

                    // call is running: the red button hangs up on touch
                    if (event.getAction() == MotionEvent.ACTION_DOWN)
                    {
                        Log.i(TAG, "decline_button_pressed:DOWN");
                        do_decline_or_hang_up();
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                return true;
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupCameraToggleButtonTouchListener()
    {
        camera_toggle_button.setOnTouchListener(new View.OnTouchListener()
        {
            @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                if (event.getAction() != MotionEvent.ACTION_UP)
                {
                    Log.i(TAG, "active_camera_type(7)=" + active_camera_type);

                    if (active_camera_type == FRONT_CAMERA_USED)
                    {
                        update_camera_button();
                    }
                    else
                    {
                        update_camera_button();
                    }
                }
                else
                {
                    Log.i(TAG, "active_camera_type(8)=" + active_camera_type);

                    update_camera_button();
                    camera_toggle_button_pressed = true;
                    Log.i(TAG, "camera_toggle_button_pressed[press start]=" + camera_toggle_button_pressed);
                    final Thread toggle_thread = new Thread()
                    {
                        @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
                        @Override
                        public void run()
                        {
                            try
                            {
                                Thread.sleep(30);
                            }
                            catch (Exception e)
                            {
                                // e.printStackTrace();
                            }
                            toggle_camera();
                            camera_toggle_button_pressed = false;
                            Log.i(TAG, "camera_toggle_button_pressed[press end]=" + camera_toggle_button_pressed);
                        }
                    };
                    toggle_thread.start();
                }

                return true;
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupMuteButtonTouchListener()
    {
        mute_button.setOnTouchListener(new View.OnTouchListener()
        {
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                if (event.getAction() != MotionEvent.ACTION_UP)
                {
                    try
                    {
                        // if (audio_manager_s.isMicrophoneMute())
                        if (trifa_is_MicrophoneMute)
                        {
                            update_mute_button();
                        }
                        else
                        {
                            update_mute_button();
                        }
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
                else if (event.getAction() == MotionEvent.ACTION_UP)
                {
                    try
                    {
                        // if (audio_manager_s.isMicrophoneMute())
                        if (trifa_is_MicrophoneMute)
                        {
                            audio_manager_s.setMicrophoneMute(false);
                            trifa_is_MicrophoneMute = false;
        self_preview_hidden_by_user = false;
                            update_mute_button();
                        }
                        else
                        {
                            audio_manager_s.setMicrophoneMute(true);
                            trifa_is_MicrophoneMute = true;
                            update_mute_button();
                            audio_bar_in_v.setLevel(0);
                        }

                        // the notification has its own mute button, show the
                        // new state there too
                        CallAudioService.rebuild_and_post_notification();
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                        Log.i(TAG, "setMicrophoneMute:001:EE:" + e.getMessage());
                    }
                }
                return true;
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupVideoBoxAecButtonTouchListener()
    {
        video_box_aec_button.setOnTouchListener(new View.OnTouchListener()
        {
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                if (event.getAction() != MotionEvent.ACTION_UP)
                {
                    try
                    {
                        video_box_aec_button.setText("AEC: " + get_aec_active());
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
                else if (event.getAction() == MotionEvent.ACTION_UP)
                {
                    try
                    {
                        set_aec_active(1 - get_aec_active());
                        video_box_aec_button.setText("AEC: " + get_aec_active());
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
                else
                {
                }
                return true;
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupAspectToggleButtonClickListener()
    {
        aspect_toggle_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                toggle_incoming_video_aspect_mode();
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupQualityToggleButtonClickListener()
    {
        quality_toggle_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    // Cycle low -> medium -> high -> low.
                    int next_quality = (PREF__video_call_quality + 1) % VALUE_3;
                    change_video_quality(next_quality);
                }
                catch (Exception e)
                {
                    Log.e(TAG, "quality toggle click failed", e);
                }
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupVolumeSliderSeekbar01SeekBarChangeListener()
    {
        volume_slider_seekbar_01.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
        {
            @Override
            public void onProgressChanged(SeekBar s, int progress_value, boolean from_user)
            {
                if ((progress_value >= 0) && (progress_value <= VALUE_100))
                {
                    PREF__audio_play_volume_percent = progress_value;
                    try
                    {
                        set_audio_play_volume_percent(PREF__audio_play_volume_percent);
                    }
                    catch (Exception ee)
                    {
                        ee.printStackTrace();
                    }
                    try
                    {
                        SharedPreferences settings_cs2 = PreferenceManager.getDefaultSharedPreferences(
                                getApplicationContext());
                        settings_cs2.edit().putInt("audio_play_volume_percent",
                                                   PREF__audio_play_volume_percent).apply();
                        Log.i(TAG, "pref:set:PREF__audio_play_volume_percent=" + PREF__audio_play_volume_percent);
                    }
                    catch (Exception ee)
                    {
                        ee.printStackTrace();
                        Log.i(TAG, "pref:set:PREF__audio_play_volume_percent:EE:" + ee.getMessage());
                    }
                    update_volume_percent_ui(progress_value);
                    schedule_volume_rail_hide();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar)
            {
                schedule_volume_rail_hide();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar)
            {
                schedule_volume_rail_hide();
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupVideoBoxSelfPreview01ClickListener()
    {
        video_box_self_preview_01.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                self_preview_hidden_by_user = !self_preview_hidden_by_user;
                apply_self_preview_visibility();
            }
        });
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus)
    {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus)
        {
            apply_fullscreen();
        }
    }

    /**
     * Makes the call activity totally fullscreen: content draws under the
     * (hidden) system bars and into the display cutout, so there is no black
     * OS status bar band above the call surface.
     */
    private void apply_fullscreen()
    {
        try
        {
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                                 WindowManager.LayoutParams.FLAG_FULLSCREEN);
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= VALUE_28)
            {
                WindowManager.LayoutParams lp = getWindow().getAttributes();
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                getWindow().setAttributes(lp);
            }
            if (Build.VERSION.SDK_INT >= VALUE_30)
            {
                getWindow().setDecorFitsSystemWindows(false);
                WindowInsetsController controller = getWindow().getInsetsController();
                if (controller != null)
                {
                    controller.hide(WindowInsets.Type.systemBars());
                    controller.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            }
            else
            {
                hideSystemUI();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void hideSystemUI()
    {
        // Enables regular immersive mode.
        // For "lean back" mode, remove SYSTEM_UI_FLAG_IMMERSIVE.
        // Or for "sticky immersive," replace it with SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        View decorView = getWindow().getDecorView();
        decorView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                        // Set the content to appear under the system bars so that the
                                        // content doesn't resize when the system bars hide and show.
                                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                        // Hide the nav bar and status bar
                                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }


    void update_call_audio_bars()
    {
        try
        {
            if (trifa_is_MicrophoneMute == false)
            {
                audio_bar_in_v.setLevel(get_vu_in() / VALUE_90_0F);
            }
            audio_bar_out_v.setLevel(get_vu_out() / VALUE_140_0F);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void set_min_and_max_video_bitrate()
    {
        try
        {
            int value1 = VIDEO_ENCODER_MAX_BITRATE_LOW;
            int value2 = VIDEO_ENCODER_MIN_BITRATE_LOW;

            if (PREF__video_call_quality == 1)
            {
                value1 = VIDEO_ENCODER_MAX_BITRATE_MED;
                value2 = VIDEO_ENCODER_MIN_BITRATE_MED;
            }
            else if (PREF__video_call_quality == 2)
            {
                value1 = VIDEO_ENCODER_MAX_BITRATE_HIGH;
                value2 = VIDEO_ENCODER_MIN_BITRATE_HIGH;
            }

            if (PREF__video_cam_resolution == 2)
            {
                value1 = value1 * 2;
            }
            else if (PREF__video_cam_resolution == 1)
            {
                value1 = (int) (value1 * VALUE_1_5);
            }

            int res = toxav_option_set(tox_friend_by_public_key__wrapper(Callstate.get().friend_pubkey),
                                       ToxVars.TOXAV_OPTIONS_OPTION.TOXAV_ENCODER_VIDEO_MAX_BITRATE.value, value1);
            Log.i(TAG, "max_v_birate_set:res=" + res);

            int res2 = toxav_option_set(tox_friend_by_public_key__wrapper(Callstate.get().friend_pubkey),
                                        ToxVars.TOXAV_OPTIONS_OPTION.TOXAV_ENCODER_VIDEO_MIN_BITRATE.value, value2);
            Log.i(TAG, "min_v_birate_set:res=" + res2);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "min_and_max_v_birate_set:EE:" + e.getMessage());
        }
    }

    public static void close_calling_activity()
    {
        Log.i(TAG, "reset_values:001");

        // The call screen is going away, so no call may keep a state.
        // Resetting only slot 0 left a "running" second call behind that
        // blocked the next incoming call from getting a free slot.
        for (final Callstate call : Callstate.SLOT)
        {
            if (!((call != null) && (call.state != 0)))
            {
                continue;
            }
            call.reset_values();

        }

        HelperCall.update_av_active_flag();
        SecondCallVideo.release();
        MainActivity.forget_main_video_picture();
        AddCallDialog.dismiss();
        // close calling activity --------
        try
        {
            ca.finish();
        }
        catch(Exception ignored)
        {
        }
        // close calling activity --------
    }

    static void set_call_action_visible(View button, boolean visible)
    {
        if (button == null)
        {
            return;
        }
        int v = visible ? View.VISIBLE : View.GONE;
        button.setVisibility(v);
        if (button.getParent() instanceof View)
        {
            ((View) button.getParent()).setVisibility(v);
        }

        if (button == accept_button)
        {
            // the accept button is only shown while an incoming call waits
            // for an answer, so it also tells us which screen state we are in
            update_incoming_answer_layout(visible);
        }
    }

    /**
     * Give a round button and the box around it a new size (in dp).
     * The box only gets the new height, its width is shared by the bar.
     */
    static void set_answer_button_size(View button, View box, int size_dp, int padding_dp)
    {
        if (button != null)
        {
            set_view_size_dp(button, size_dp);
            button.setPadding(dp(padding_dp), dp(padding_dp), dp(padding_dp), dp(padding_dp));
        }

        if (box != null)
        {
            ViewGroup.LayoutParams box_params = box.getLayoutParams();
            if (box_params != null)
            {
                box_params.height = dp(size_dp);
                box.setLayoutParams(box_params);
            }
        }
    }

    static void set_view_size_dp(View view, int size_dp)
    {
        ViewGroup.LayoutParams view_params = view.getLayoutParams();
        if (view_params != null)
        {
            view_params.width = dp(size_dp);
            view_params.height = dp(size_dp);
            view.setLayoutParams(view_params);
        }
    }

    /**
     * The incoming call answer screen (accept and decline button waiting)
     * looks a bit different from the screen of a running call:
     *   - the buttons sit higher, away from the bottom edge of the screen
     *   - the accept and decline buttons are larger
     *   - the decline button must be dragged up, like the accept button
     *   - the audio level bars are hidden, there is no audio to show yet
     * When the call is answered the normal look comes back.
     */
    static void update_incoming_answer_layout(boolean incoming_answer_screen)
    {
        try
        {
            if (bottom_bar_view != null)
            {
                ViewGroup.LayoutParams params = bottom_bar_view.getLayoutParams();
                if (params instanceof ViewGroup.MarginLayoutParams)
                {
                    ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;
                    int wanted_bottom_margin = dp(BOTTOM_BAR_MARGIN_DP_RUNNING_CALL);
                    if (incoming_answer_screen)
                    {
                        wanted_bottom_margin = dp(BOTTOM_BAR_MARGIN_DP_INCOMING_ANSWER);
                    }
                    if (margins.bottomMargin != wanted_bottom_margin)
                    {
                        margins.bottomMargin = wanted_bottom_margin;
                        bottom_bar_view.setLayoutParams(margins);
                    }
                }
            }

            if (audio_meters_view != null)
            {
                audio_meters_view.setVisibility(incoming_answer_screen ? View.GONE : View.VISIBLE);
            }

            int button_size_dp = ANSWER_BUTTON_SIZE_DP_RUNNING_CALL;
            int button_padding_dp = ANSWER_BUTTON_PADDING_DP_RUNNING_CALL;
            if (incoming_answer_screen)
            {
                button_size_dp = ANSWER_BUTTON_SIZE_DP_INCOMING_ANSWER;
                button_padding_dp = ANSWER_BUTTON_PADDING_DP_INCOMING_ANSWER;
            }

            if (bottom_bar_view != null)
            {
                // the button and the box around it (the box must grow too)
                set_answer_button_size(bottom_bar_view.findViewById(R.id.decline_button),
                        bottom_bar_view.findViewById(R.id.call_action_end), button_size_dp, button_padding_dp);
                set_answer_button_size(accept_button,
                        bottom_bar_view.findViewById(R.id.call_action_accept), button_size_dp, button_padding_dp);
            }

            // the ring at the end of the drag has the size of the button
            if (answer_target_static != null)
            {
                set_view_size_dp(answer_target_static, button_size_dp);
            }

            // the red button has its own ring, rail and hint, but only
            // while a call waits for an answer
            int decline_affordance_visibility = View.GONE;
            if (incoming_answer_screen)
            {
                decline_affordance_visibility = View.VISIBLE;
            }
            if (decline_target_static != null)
            {
                set_view_size_dp(decline_target_static, button_size_dp);
                decline_target_static.setVisibility(decline_affordance_visibility);
            }
            if (decline_rail_static != null)
            {
                decline_rail_static.setVisibility(decline_affordance_visibility);
            }
            if (decline_hint_static != null)
            {
                decline_hint_static.setVisibility(decline_affordance_visibility);
            }
            if (!incoming_answer_screen && (bottom_bar_view != null))
            {
                // the red button must sit at its normal place in a running call
                View red_button = bottom_bar_view.findViewById(R.id.decline_button);
                if (red_button != null)
                {
                    red_button.animate().cancel();
                    red_button.setTranslationY(0f);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * True while an incoming call waits for an answer. The accept button is
     * only visible in this state.
     */
    static boolean is_incoming_answer_screen()
    {
        return (accept_button != null) && (accept_button.getVisibility() == View.VISIBLE);
    }

    /**
     * Ends the call that is shown (decline of an incoming call or hang up of
     * a running one). This is the work the red button always did on touch.
     */
    private void do_decline_or_hang_up()
    {
        if (Callstate.count_active() > 1)
        {
            // Another call is still running. The big red
            // button ends only the call we are looking at,
            // the survivor is promoted to the main view by
            // end_call_slot(). Tearing down the whole audio
            // system here would kill the other call too.
            Log.i(TAG, "decline_button_pressed:end primary call only");
            HelperCall.end_call_slot(0, true);
        }
        else
        {
            Log.i(TAG, "decline_button_pressed:on_call_ended_actions");
            CallAudioService.stop_me(true);
        }
    }

    /**
     * Handles the lift gesture on the red button of the incoming call answer
     * screen. Only an upward drag that reaches the threshold declines the
     * call; a tap or a short drag springs back without declining.
     * Always consumes the touch (returns true).
     */
    private boolean handle_decline_drag(MotionEvent event)
    {
        try
        {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN)
            {
                decline_dragging = true;
                decline_drag_start_raw_y = event.getRawY();
                decline_button.animate().cancel();
                decline_button.setTranslationY(0f);
                return true;
            }
            else if (action == MotionEvent.ACTION_MOVE)
            {
                if (decline_dragging)
                {
                    float dy = decline_drag_start_raw_y - event.getRawY();
                    if (dy < 0f)
                    {
                        dy = 0f;
                    }
                    if (dy > answer_drag_distance_px)
                    {
                        dy = answer_drag_distance_px;
                    }
                    decline_button.setTranslationY(-dy);
                    update_decline_drag_feedback(dy);
                }
                return true;
            }
            else if ((action == MotionEvent.ACTION_UP) || (action == MotionEvent.ACTION_CANCEL))
            {
                if (decline_dragging)
                {
                    decline_dragging = false;
                    float dy = decline_drag_start_raw_y - event.getRawY();
                    if ((action == MotionEvent.ACTION_UP) && (dy >= answer_drag_threshold_px))
                    {
                        decline_button.setTranslationY(-answer_drag_distance_px);
                        do_decline_or_hang_up();
                    }
                    else
                    {
                        // A tap or a short drag must NOT decline: spring back.
                        decline_button.animate().translationY(0f).setDuration(VALUE_180).start();
                        update_decline_drag_feedback(0f);
                    }
                }
                return true;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "handle_decline_drag:EE01:" + e.getMessage());
        }
        return true;
    }

    /** Brightens the red target ring as the button approaches it. */
    private void update_decline_drag_feedback(float dy)
    {
        if (decline_target_static == null)
        {
            return;
        }
        float progress = 0f;
        if (answer_drag_distance_px > 0)
        {
            progress = dy / answer_drag_distance_px;
        }
        if (progress < 0f)
        {
            progress = 0f;
        }
        if (progress > 1f)
        {
            progress = 1f;
        }
        decline_target_static.setAlpha(VALUE_0_7F + (VALUE_0_3F * progress));
    }

    /** Returns the red button and its affordance to the resting state. */
    private void reset_decline_drag()
    {
        decline_dragging = false;
        if (decline_button != null)
        {
            decline_button.animate().cancel();
            decline_button.setTranslationY(0f);
        }
        update_decline_drag_feedback(0f);
    }

    /**
     * Drag-to-answer (Design C). The green button must be lifted up to the
     * target ring to answer; a plain tap does NOT answer. The hint, target
     * ring and rail sit in the same box as the button, so they appear and
     * disappear together with the incoming-call state.
     */
    private void setup_answer_drag()
    {
        try
        {
            answer_drag_distance_px = dp(VALUE_150);
            answer_drag_threshold_px = answer_drag_distance_px * VALUE_3 / VALUE_4;

            if (answer_target != null)
            {
                answer_target.setTranslationY(-answer_drag_distance_px);
                answer_target.setAlpha(VALUE_0_7F);
            }
            if (answer_rail != null)
            {
                ViewGroup.LayoutParams lp = answer_rail.getLayoutParams();
                if (lp != null)
                {
                    lp.height = answer_drag_distance_px;
                    answer_rail.setLayoutParams(lp);
                }
                answer_rail.setTranslationY(-answer_drag_distance_px / 2f);
            }
            if (answer_hint != null)
            {
                // above the top edge of the target ring: half of the ring,
                // a gap, and half of the hint text itself
                answer_hint.setTranslationY(-answer_drag_distance_px
                        - dp((ANSWER_BUTTON_SIZE_DP_INCOMING_ANSWER / 2)
                        + ANSWER_HINT_GAP_DP + ANSWER_HINT_HALF_HEIGHT_DP));
            }

            // the red button has the same drag distance as the green one
            if (decline_target_static != null)
            {
                decline_target_static.setTranslationY(-answer_drag_distance_px);
                decline_target_static.setAlpha(VALUE_0_7F);
            }
            if (decline_rail_static != null)
            {
                ViewGroup.LayoutParams lp = decline_rail_static.getLayoutParams();
                if (lp != null)
                {
                    lp.height = answer_drag_distance_px;
                    decline_rail_static.setLayoutParams(lp);
                }
                decline_rail_static.setTranslationY(-answer_drag_distance_px / 2f);
            }
            if (decline_hint_static != null)
            {
                decline_hint_static.setTranslationY(-answer_drag_distance_px
                        - dp((ANSWER_BUTTON_SIZE_DP_INCOMING_ANSWER / 2)
                        + ANSWER_HINT_GAP_DP + ANSWER_HINT_HALF_HEIGHT_DP));
            }

            accept_button.setOnTouchListener(new View.OnTouchListener()
            {
                @Override
                public boolean onTouch(View v, MotionEvent event)
                {
                    return handle_answer_drag(event);
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "setup_answer_drag:EE01:" + e.getMessage());
        }
    }

    /**
     * Handles the lift gesture on the accept button. Only an upward drag that
     * reaches the threshold answers the call; a tap or short drag springs back
     * without answering. Always consumes the touch (returns true).
     */
    private boolean handle_answer_drag(MotionEvent event)
    {
        try
        {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN)
            {
                answer_dragging = true;
                answer_drag_start_raw_y = event.getRawY();
                accept_button.animate().cancel();
                accept_button.setTranslationY(0f);
                return true;
            }
            else if (action == MotionEvent.ACTION_MOVE)
            {
                if (answer_dragging)
                {
                    float dy = answer_drag_start_raw_y - event.getRawY();
                    if (dy < 0f)
                    {
                        dy = 0f;
                    }
                    if (dy > answer_drag_distance_px)
                    {
                        dy = answer_drag_distance_px;
                    }
                    accept_button.setTranslationY(-dy);
                    update_answer_drag_feedback(dy);
                }
                return true;
            }
            else if ((action == MotionEvent.ACTION_UP) || (action == MotionEvent.ACTION_CANCEL))
            {
                if (answer_dragging)
                {
                    answer_dragging = false;
                    float dy = answer_drag_start_raw_y - event.getRawY();
                    if ((action == MotionEvent.ACTION_UP) && (dy >= answer_drag_threshold_px))
                    {
                        accept_button.setTranslationY(-answer_drag_distance_px);
                        do_accept_incoming_call();
                    }
                    else
                    {
                        // A tap or a short drag must NOT answer: spring back.
                        accept_button.animate().translationY(0f).setDuration(VALUE_180).start();
                        update_answer_drag_feedback(0f);
                    }
                }
                return true;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "handle_answer_drag:EE01:" + e.getMessage());
        }
        return true;
    }

    /** Brightens the target ring as the button approaches it. */
    private void update_answer_drag_feedback(float dy)
    {
        if (answer_target == null)
        {
            return;
        }
        float progress = 0f;
        if (answer_drag_distance_px > 0)
        {
            progress = dy / answer_drag_distance_px;
        }
        if (progress < 0f)
        {
            progress = 0f;
        }
        if (progress > 1f)
        {
            progress = 1f;
        }
        answer_target.setAlpha(VALUE_0_7F + (VALUE_0_3F * progress));
    }

    /** Returns the accept button and its affordance to the resting state. */
    private void reset_answer_drag()
    {
        answer_dragging = false;
        if (accept_button != null)
        {
            accept_button.animate().cancel();
            accept_button.setTranslationY(0f);
        }
        update_answer_drag_feedback(0f);
        reset_decline_drag();
    }

    /**
     * Answers the incoming call. This is the same work the old tap handler did;
     * it now runs only after the button has been dragged up to the target ring.
     */
    private void do_accept_incoming_call()
    {
        try
        {
            Log.i(TAG, "accept_drag:answer " + Callstate.get().accepted_call + " " + Callstate.get().friend_pubkey);
            if ((Callstate.get().state != 0) && (Callstate.get().accepted_call != 1))
            {
                Log.i(TAG, "accept_drag:answer button pressed");
                if (!HelperCall.accept_call(Callstate.get()))
                {
                    Toast.makeText(context_s, "Could not answer, please try again", Toast.LENGTH_SHORT).show();
                    reset_answer_drag();
                    return;
                }

                caller_avatar_view.setVisibility(Callstate.get().audio_call ? View.VISIBLE : View.GONE);
                set_call_action_visible(accept_button, false);
                set_call_action_visible(camera_toggle_button, !Callstate.get().audio_call);
                set_call_action_visible(mute_button, true);
                update_quality_button_visibility();
                update_quality_button();
                update_aspect_toggle_visibility();
                update_aspect_toggle_button();
                update_mute_button();
                update_camera_button();

                String a = "" +
                           (int) ((Callstate.get().call_start_timestamp - Callstate.get().call_init_timestamp) / VALUE_1000) +
                           "s";
                top_text_line_str2 = a;
                update_top_text_line();

                on_call_started_actions();

                if (Callstate.get().audio_call)
                {
                    toggle_osd_view_including_cam_preview(!Callstate.get().audio_call);
                }
            }
            else
            {
                reset_answer_drag();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "do_accept_incoming_call:EE01:" + e.getMessage());
            reset_answer_drag();
        }
    }

    /**
     * Shows the quality button only for an accepted video call.
     * Audio-only calls do not need a video quality setting.
     */
    static void update_quality_button_visibility()
    {
        boolean visible = Callstate.get().accepted_call == 1 && !Callstate.get().audio_call;
        set_call_action_visible(quality_toggle_button, visible);
    }

    /**
     * Updates the quality button icon, color and accessibility text.
     * Low = amber, medium = blue, high = green. The button background
     * stays neutral so it does not dominate the call controls.
     */
    static void update_quality_button()
    {
        if (quality_toggle_button == null)
        {
            return;
        }

        int icon = R.drawable.call_ic_quality_low;
        int color = Color.parseColor("#FFB300");
        int description = R.string.call_quality_low;

        if (PREF__video_call_quality == 1)
        {
            icon = R.drawable.call_ic_quality_med;
            color = Color.parseColor("#4FC3F7");
            description = R.string.call_quality_medium;
        }
        else if (PREF__video_call_quality == 2)
        {
            icon = R.drawable.call_ic_quality_high;
            color = Color.parseColor("#2FBF71");
            description = R.string.call_quality_high;
        }

        quality_toggle_button.setImageResource(icon);
        quality_toggle_button.setBackgroundResource(R.drawable.call_btn_neutral);
        quality_toggle_button.setColorFilter(color);
        if (ca != null)
        {
            quality_toggle_button.setContentDescription(ca.getString(description));
        }
    }

    /**
     * Shows the aspect ratio toggle only for an accepted video call.
     * Audio-only calls have no incoming picture to fit or fill, and a
     * ringing call has no picture yet either. Same rule as the quality
     * button, so the two always appear and disappear together.
     */
    static void update_aspect_toggle_visibility()
    {
        boolean visible = Callstate.get().accepted_call == 1 && !Callstate.get().audio_call;
        set_call_action_visible(aspect_toggle_button, visible);
    }

    /**
     * Updates the aspect toggle icon, tint and accessibility text.
     * The icon always shows the CURRENT mode (like the mute button):
     *  - "current": fullscreen arrows, neutral tint. Video fills the screen.
     *  - "correct": fit-screen icon, blue tint. Whole picture fits, bars show.
     * The round background stays neutral so the bar keeps its calm look.
     */
    static void update_aspect_toggle_button()
    {
        try
        {
            if (aspect_toggle_button == null)
            {
                return;
            }

            boolean correct = "correct".equals(MainActivity.PREF__incoming_video_aspect_mode);

            int icon = R.drawable.call_ic_aspect_fill;
            int tint = call_color(R.color.call_btn_neutral_icon);
            int description = R.string.call_aspect_fill;
            if (correct)
            {
                icon = R.drawable.call_ic_aspect_fit;
                tint = call_color(R.color.call_aspect_active);
                description = R.string.call_aspect_fit;
            }

            aspect_toggle_button.setImageResource(icon);
            aspect_toggle_button.setBackgroundResource(R.drawable.call_btn_neutral);
            aspect_toggle_button.setColorFilter(tint);
            if (ca != null)
            {
                aspect_toggle_button.setContentDescription(ca.getString(description));
            }
        }
        catch (Exception e)
        {
            // A broken icon must never take the call down.
            e.printStackTrace();
        }
    }

    /**
     * Switches the incoming video between "fill the screen" (current) and
     * "fit the whole picture" (correct). The choice is saved to the same
     * preference the settings screen uses, so both always agree. The
     * running call is re-laid out immediately, no restart needed.
     */
    static void toggle_incoming_video_aspect_mode()
    {
        try
        {
            // Step 1: work out the new mode from the current one.
            String new_mode = "correct";
            if ("correct".equals(MainActivity.PREF__incoming_video_aspect_mode))
            {
                new_mode = "current";
            }

            // Step 2: save it. apply() writes in the background, so the
            // call is never blocked by slow storage.
            SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context_s);
            settings.edit().putString("incoming_video_aspect_mode", new_mode).apply();

            // Step 3: reload the in-memory value through the same safe
            // loader the settings screen uses.
            MainActivity.reload_incoming_video_preferences(settings);

            // Step 4: apply the new mode to the running call right away.
            update_incoming_video_aspect_layout();

            // Step 5: refresh the button and tell the user what happened.
            update_aspect_toggle_button();
            show_aspect_mode_toast();
        }
        catch (Exception e)
        {
            // A failed toggle must never end or crash the call.
            e.printStackTrace();
        }
    }

    /**
     * Short confirmation after the aspect mode changed. When the
     * experimental pinch-zoom is enabled it draws the video itself, so
     * the aspect setting only takes effect once pinch-zoom is off.
     */
    static void show_aspect_mode_toast()
    {
        try
        {
            if (ca == null)
            {
                return;
            }

            int text = R.string.call_aspect_fill_toast;
            if ("correct".equals(MainActivity.PREF__incoming_video_aspect_mode))
            {
                text = R.string.call_aspect_fit_toast;
            }

            if (MainActivity.PREF__X_zoom_incoming_video)
            {
                text = R.string.call_aspect_zoom_hint;
            }

            Toast.makeText(ca, ca.getString(text), Toast.LENGTH_SHORT).show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Tries to switch the video encoder to the requested quality.
     * On success the preference is saved and the button is updated.
     * On failure the old quality is kept and a short toast is shown.
     */
    static void change_video_quality(int new_quality)
    {
        try
        {
            if (new_quality < 0 || new_quality > 2)
            {
                return;
            }

            boolean ok = apply_video_quality_to_call(new_quality);
            if (ok)
            {
                PREF__video_call_quality = new_quality;

                SharedPreferences settings_cs1 = PreferenceManager.getDefaultSharedPreferences(
                        context_s);
                settings_cs1.edit().putString("video_call_quality", "" + PREF__video_call_quality).apply();

                update_quality_button();

                if (ca != null)
                {
                    int text = R.string.call_quality_low;
                    if (new_quality == 1)
                    {
                        text = R.string.call_quality_medium;
                    }
                    else if (new_quality == 2)
                    {
                        text = R.string.call_quality_high;
                    }
                    Toast.makeText(ca, ca.getString(text), Toast.LENGTH_SHORT).show();
                }
            }
            else
            {
                update_quality_button();
                if (ca != null)
                {
                    Toast.makeText(ca, R.string.call_quality_change_failed, Toast.LENGTH_SHORT).show();
                }
            }
        }
        catch (Exception e)
        {
            Log.e(TAG, "change_video_quality failed", e);
            update_quality_button();
        }
    }

    /**
     * Sends the encoder settings for low (0), medium (1) or high (2).
     * This is the same logic the old quality slider used.
     */
    static boolean apply_video_quality_to_call(int quality)
    {
        try
        {
            int max_quantizer = VIDEO_ENCODER_MAX_QUANTIZER_LOW;
            int max_bitrate = VIDEO_ENCODER_MAX_BITRATE_LOW;
            int min_bitrate = VIDEO_ENCODER_MIN_BITRATE_LOW;

            if (quality == 1)
            {
                max_quantizer = VIDEO_ENCODER_MAX_QUANTIZER_MED;
                max_bitrate = VIDEO_ENCODER_MAX_BITRATE_MED;
                min_bitrate = VIDEO_ENCODER_MIN_BITRATE_MED;
            }
            else if (quality == 2)
            {
                max_quantizer = VIDEO_ENCODER_MAX_QUANTIZER_HIGH;
                max_bitrate = VIDEO_ENCODER_MAX_BITRATE_HIGH;
                min_bitrate = VIDEO_ENCODER_MIN_BITRATE_HIGH;
            }

            if (PREF__video_cam_resolution == 2)
            {
                max_bitrate = max_bitrate * 2;
            }
            else if (PREF__video_cam_resolution == 1)
            {
                max_bitrate = (int) (max_bitrate * VALUE_1_5);
            }

            long friendnum = tox_friend_by_public_key__wrapper(Callstate.get().friend_pubkey);

            int res1 = toxav_option_set(friendnum,
                                        ToxVars.TOXAV_OPTIONS_OPTION.TOXAV_ENCODER_VIDEO_MAX_BITRATE.value,
                                        max_bitrate);
            int res2 = toxav_option_set(friendnum,
                                        ToxVars.TOXAV_OPTIONS_OPTION.TOXAV_ENCODER_VIDEO_MIN_BITRATE.value,
                                        min_bitrate);
            int res = toxav_option_set(friendnum,
                                       ToxVars.TOXAV_OPTIONS_OPTION.TOXAV_ENCODER_RC_MAX_QUANTIZER.value,
                                       max_quantizer);

            Log.i(TAG, "apply_video_quality_to_call:quality=" + quality +
                       " res1=" + res1 + " res2=" + res2 + " res=" + res);

            // The old slider treated a non-zero quantizer result as success.
            return res != 0;
        }
        catch (Exception e)
        {
            Log.e(TAG, "apply_video_quality_to_call failed", e);
            return false;
        }
    }

    /**
     * Reads a call-screen color from the current light/dark resources.
     * Falls back to white if the activity is not available yet.
     */
    static int call_color(int color_res)
    {
        try
        {
            if (ca != null)
            {
                return ca.getResources().getColor(color_res);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return Color.WHITE;
    }

    static void update_mute_button()
    {
        if (mute_button == null)
        {
            return;
        }
        boolean muted = trifa_is_MicrophoneMute;
        mute_button.setImageResource(muted ? R.drawable.call_ic_mic_off : R.drawable.call_ic_mic);
        mute_button.setBackgroundResource(muted ? R.drawable.call_btn_active : R.drawable.call_btn_neutral);
        mute_button.setColorFilter(call_color(muted ? R.color.call_btn_active_icon : R.color.call_btn_neutral_icon));
        if (ca != null)
        {
            mute_button.setContentDescription(ca.getString(muted ? R.string.call_unmute : R.string.call_mute));
        }
    }

    static String get_video_encoder_size()
    {
        return video_encoder_width + "\u00D7" + video_encoder_height;
    }

    /**
     * Incoming video resolution for the call-stats popup, for example
     * "1280x720". The size comes from the decoded incoming frames, not from
     * the call-comm callback. Returns null while no frame has arrived yet
     * (audio call, or video not started), so the caller can leave it out.
     */
    static String get_incoming_video_size()
    {
        try
        {
            final long width = Callstate.get().frame_width_px;
            final long height = Callstate.get().frame_height_px;
            if ((width > 0) && (height > 0))
            {
                return width + "\u00D7" + height;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return null;
    }

    static void update_camera_button()
    {
        if (camera_toggle_button == null)
        {
            return;
        }
        boolean front = active_camera_type == FRONT_CAMERA_USED;
        camera_toggle_button.setImageResource(front ? R.drawable.call_ic_camera_front : R.drawable.call_ic_camera_rear);
        camera_toggle_button.setBackgroundResource(R.drawable.call_btn_neutral);
        camera_toggle_button.clearColorFilter();
        if (ca != null)
        {
            camera_toggle_button.setContentDescription(
                    ca.getString(front ? R.string.call_camera_front : R.string.call_camera_rear));
        }
    }

    static void update_call_subtitle()
    {
        if (call_subtitle == null || ca == null)
        {
            return;
        }
        if (top_text_line_str2 != null && top_text_line_str2.length() > 0)
        {
            call_subtitle.setText(top_text_line_str2);
        }
        else
        {
            call_subtitle.setText(ca.getString(Callstate.get().audio_call ? R.string.call_audio : R.string.call_video));
        }
    }

    synchronized public static void update_top_text_line()
    {
        // Log.i(TAG, "update_top_text_line(1):top_text_line_str3=" + top_text_line_str3);
        update_top_text_line(top_text_line_str3, VALUE_3);
    }

    synchronized public static void update_calling_friend_connection_status(final int conn_status)
    {
        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    if (conn_status == ToxVars.TOX_CONNECTION.TOX_CONNECTION_UDP.value)
                    {
                        calling_friend_online_status.setBackgroundColor(Color.parseColor("#04b431"));
                    }
                    else if (conn_status == ToxVars.TOX_CONNECTION.TOX_CONNECTION_TCP.value)
                    {
                        calling_friend_online_status.setBackgroundColor(Color.parseColor("#ffce00"));
                    }
                    else
                    {
                        calling_friend_online_status.setBackgroundColor(Color.parseColor("#ff0000"));
                    }
                }
                catch (Exception e)
                {
                }
            }
        };
        callactivity_handler_s.post(myRunnable);
    }

    synchronized public static void update_top_text_line(String text2, int linenum)
    {
        // Log.i(TAG, "update_top_text_line(2):str=" + text2);
        // Log.i(TAG, "update_top_text_line(2):top_text_line_str1=" + top_text_line_str1);
        // Log.i(TAG, "update_top_text_line(2):top_text_line_str2=" + top_text_line_str2);
        // Log.i(TAG, "update_top_text_line(2):top_text_line_str3=" + top_text_line_str3);
        // Log.i(TAG, "update_top_text_line(2):top_text_line_str4=" + top_text_line_str4);

        if (linenum == VALUE_3)
        {
            top_text_line_str3 = text2;
        }
        else if (linenum == VALUE_4)
        {
            top_text_line_str4 = text2;
        }

        // Log.i(TAG, "update_top_text_line(2b):top_text_line_str3=" + top_text_line_str3);

        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    // Log.i(TAG, "update_top_text_line(2c):top_text_line_str3=" + top_text_line_str3);

                    top_text_line.setText(top_text_line_str1);
                    update_call_subtitle();
                    set_volume_handle_visible(true);
                }
                catch (Exception e)
                {
                }
            }
        };
        callactivity_handler_s.post(myRunnable);
    }

    public static void set_debug_text(final String text)
    {
        try
        {
            Runnable myRunnable = new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        debug001_text.setText(text);
                    }
                    catch (Exception e)
                    {
                        Log.i(TAG, "set_debug_text:EE01:" + e.getMessage());
                    }
                }
            };
            callactivity_handler_s.post(myRunnable);
        }
        catch (Exception e2)
        {
            Log.i(TAG, "set_debug_text:EE02:" + e2.getMessage());
        }
    }

    public static void initializeScreenshotSecurity(Activity a)
    {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.ICE_CREAM_SANDWICH)
        {
            a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
        else
        {
            a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    @SuppressLint("MissingSuperCall")
    @Override
    public void onBackPressed()
    {
        // dont let the user use the back button to close the activity
    }

    @Override
    protected void onPostCreate(Bundle savedInstanceState)
    {
        super.onPostCreate(savedInstanceState);
    }

    @Override
    protected void onResume()
    {
        Log.i(TAG, "onResume:01");
        update_second_call_tile();

        super.onResume();

        // The call may have ended while this screen was still opening. Then
        // close it again, it must not show a call that does not exist.
        if (Callstate.count_active() == 0)
        {
            Log.i(TAG, "onResume:no call, closing the call screen");
            stop_ringtone();
            finish();
            return;
        }

        tox_set_onion_active(0);
        Callstate.get().incoming_one_on_one_call = false;

        try
        {
            SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(this);
            MainActivity.PREF__camera_get_preview_format = settings.getString("camera_get_preview_format", "YV12");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2)
        {
            if (PREF__use_H264_hw_encoding)
            {
                prepareEncoder();
                // prepareDecoder();
            }
        }
        activity_state = 1;
        MainActivity.video_render_visible = true;
        update_incoming_video_aspect_layout();

        // ------ set audio device ------
        // ------ set audio device ------
        // ------ set audio device ------
        AudioManager manager = (AudioManager) this.getSystemService(Context.AUDIO_SERVICE);
        audio_device_icon.setVisibility(View.VISIBLE);
        try
        {
            // AAAAAAAAAAAAUDIO:1111111
            if (dh._Detect())
            {
                if (isBluetoothConnected())
                {
                    Log.i(TAG, "AUDIOROUTE:startBluetoothSco");
                    manager.startBluetoothSco();
                    // manager.setBluetoothScoOn(true);
                    Callstate.get().audio_device = 2;
                    update_audio_device_icon();
                }
                else
                {
                    // headset plugged in
                    Log.i(TAG, "AUDIOROUTE:onReceive:headset:plugged in");
                    Callstate.get().audio_device = 1;
                    set_audio_to_headset(manager);
                    update_audio_device_icon();
                    // manager.setBluetoothScoOn(false);
                }
            }
            else
            {
                audio_device_icon.setImageDrawable(null);
                Log.i(TAG, "onReceive:headset:setImageDrawable:null1");
            }
        }
        catch (Exception ee)
        {
            ee.printStackTrace();
            audio_device_icon.setImageDrawable(null);
            Log.i(TAG, "onReceive:headset:setImageDrawable:null2");
        }
        // ------ set audio device ------
        // ------ set audio device ------
        // ------ set audio device ------

        sensor_manager.registerListener(this, proximity_sensor, SensorManager.SENSOR_DELAY_NORMAL);
        sensor_manager.registerListener(this, accelerometer_sensor, SensorManager.SENSOR_DELAY_NORMAL);

        Log.i(TAG, "restart_audio_system__normal_call:101");
        HelperGeneric.restart_audio_system();

        // update call time every second -----------
        final Handler ha = new Handler();
        ha.postDelayed(new Runnable()
        {

            @Override
            public void run()
            {
                // Log.i(TAG, "update_call_time -> call");
                update_call_time();
                if (activity_state != 0)
                {
                    ha.postDelayed(this, VALUE_1000);
                }
            }
        }, VALUE_1000);
        // update call time every second -----------

        // update every x times per second -----------
        final int update_per_sec = 8;
        final Handler ha2 = new Handler();
        ha2.postDelayed(new Runnable()
        {

            @Override
            public void run()
            {
                // Log.i(TAG, "update_call_time -> call");
                update_call_audio_bars();
                if (activity_state != 0)
                {
                    ha2.postDelayed(this, VALUE_1000 / update_per_sec);
                }
            }
        }, VALUE_1000 / update_per_sec);
        // update every x times per second -----------

        if (Callstate.get().audio_call)
        {
            toggle_osd_view_including_cam_preview(!Callstate.get().audio_call);
        }

        // ------- start audio calling service and notification -------
        Log.i(TAG, "call_audio_service:start");
        NotificationManager nmn3 = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
        {
            String channelName = "Tox Call";
            // HIGH importance: this is a call channel. Note that Android
            // does not allow changing the importance of an already
            // existing channel, so installs that created it with DEFAULT
            // keep that until the user changes it in the system settings.
            int importance = NotificationManager.IMPORTANCE_HIGH;
            channelId = "trifa_call_audio_play";
            notification_channel_call_audio_play_service = new NotificationChannel(channelId, channelName, importance);
            notification_channel_call_audio_play_service.setDescription(channelId);

            android.media.AudioAttributes audioAttributes = new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build();

            notification_channel_call_audio_play_service.setSound(null, audioAttributes);
            notification_channel_call_audio_play_service.enableVibration(false);
            nmn3.createNotificationChannel(notification_channel_call_audio_play_service);
        }
        try
        {
            Intent i = new Intent(this, CallAudioService.class);
            startService(i);
        }
        catch (Exception e)
        {
            Log.i(TAG, "call_audio_service:EE01:" + e.getMessage());
            e.printStackTrace();
        }
        // ------- start audio calling service and notification -------

        Log.i(TAG, "onResume:99");
    }

    @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
    void toggle_camera()
    {
        Thread openThread = new Thread()
        {
            @Override
            public void run()
            {
                try
                {
                    CameraWrapper.getInstance().doStopCamera();

                    if (active_camera_type == FRONT_CAMERA_USED)
                    {
                        CameraWrapper.camera_preview_size2 = null;
                        active_camera_type = BACK_CAMERA_USED;
                        Log.i(TAG, "active_camera_type(8a)=" + active_camera_type);
                        CameraWrapper.getInstance().doOpenCamera(CallingActivity.this, false);
                    }
                    else
                    {
                        CameraWrapper.camera_preview_size2 = null;
                        active_camera_type = FRONT_CAMERA_USED;
                        Log.i(TAG, "active_camera_type(8b)=" + active_camera_type);
                        CameraWrapper.getInstance().doOpenCamera(CallingActivity.this, true);
                    }

                    if (callactivity_handler_s != null)
                    {
                        callactivity_handler_s.post(new Runnable()
                        {
                            @Override
                            public void run()
                            {
                                update_camera_button();
                            }
                        });
                    }
                }
                catch (Exception e)
                {
                    // e.printStackTrace();
                }
            }
        };
        openThread.start();
    }

    // -------------------------------------------------------
    // TODO
    // this is a bad workaround to really show the cam preview
    // -------------------------------------------------------
    static void reinit_camera(CallingActivity c)
    {
        try
        {
            Log.i(TAG, "active_camera_type(1)=" + active_camera_type);
            CameraWrapper.getInstance().doStopCamera();
            Log.i(TAG, "active_camera_type(2)=" + active_camera_type);
            CameraWrapper.camera_preview_size2 = null;
            Log.i(TAG, "active_camera_type(3)=" + active_camera_type);
            CameraWrapper.getInstance().doOpenCamera(c, true);
            Log.i(TAG, "active_camera_type(4)=" + active_camera_type);
        }
        catch (Exception e)
        {
            Log.i(TAG, "reinit_camera:EE01:" + e.getMessage());
        }
    }

    @Override
    protected void onPause()
    {
        super.onPause();
        MainActivity.video_render_visible = false;
        SecondCallVideo.set_render_visible(false);

        try
        {
            set_rec_preset(true);
        }
        catch (Exception ignored)
        {
        }

        if ((Callstate.get().state != 0) || (Callstate.get().audio_group_active) || (Callstate.get().audio_ngc_group_active))
        {
            if (Callstate.get().audio_group_active)
            {

            }
            else if (Callstate.get().audio_ngc_group_active)
            {

            }
            else
            {
                // If the CallAudioService is running, it is handling the audio in the background.
                // Restarting the audio system here will kill the AudioRecording thread,
                // release the microphone (making the green dot disappear), and break outgoing audio.
                if (!CallAudioService.running)
                {
                    Log.i(TAG, "restart_audio_system__normal_call:005:preset_TRUE");
                    HelperGeneric.restart_audio_system();
                }
                else
                {
                    Log.i(TAG, "restart_audio_system__normal_call: SKIPPED (CallAudioService is running)");
                }
                // --------------------
            }
        }

        sensor_manager.unregisterListener(this);

        try
        {
            if (wl1 != null)
            {
                if (wl1.isHeld())
                {
                    wl1.release();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            if (wl2 != null)
            {
                if (wl2.isHeld())
                {
                    wl2.release();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Second call UI. The tile and the banner are added by the next patch,
     * these two methods are the only entry points the call logic uses, so
     * the logic and the UI stay separated.
     */
    static void show_second_call_banner()
    {
        if (callactivity_handler_s == null)
        {
            return;
        }

        callactivity_handler_s.post(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    final Callstate call = Callstate.get_slot(1);

                    if ((call == null) || (call.state == 0) || (call.accepted_call == 1))
                    {
                        return;
                    }

                    if ((second_call_banner == null) || (second_call_banner_text == null))
                    {
                        return;
                    }

                    // Design C: the name goes on its own line, the line
                    // below says which kind of call is ringing. Both are
                    // single line and ellipsize, so a long name can never
                    // push the buttons out of the banner.
                    if (second_call_banner_name != null)
                    {
                        second_call_banner_name.setText(call.friend_alias_name);
                    }

                    load_call_avatar(call, second_call_banner_avatar);
                    // an incoming second call has taken the free slot
                    update_add_call_button();

                    second_call_banner_text.setText(context_s.getString(
                        call.audio_call ? R.string.call_second_incoming_audio : R.string.call_second_incoming_video));
                    second_call_banner.setVisibility(View.VISIBLE);
                }
                catch (Throwable e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    static void update_second_call_tile()
    {
        if (callactivity_handler_s == null)
        {
            return;
        }

        callactivity_handler_s.post(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    // a second call started or ended
                    update_add_call_button();

                    final Callstate call = Callstate.get_slot(1);
                    final boolean active = (call != null) && (call.state != 0);
                    // A ringing call is not a running call: it gets the
                    // banner, not the video tile. Showing both at the same
                    // time was the "empty black tile while ringing" glitch.
                    final boolean running = active && (call.accepted_call == 1);

                    if (second_call_banner != null)
                    {
                        if ((!active) || (call.accepted_call == 1))
                        {
                            second_call_banner.setVisibility(View.GONE);
                        }
                    }

                    if (second_call_tile == null)
                    {
                        return;
                    }

                    if (!running)
                    {
                        if (active)
                        {
                            // The call may have arrived before this screen
                            // was ready, then nobody showed its banner yet.
                            show_second_call_banner();
                        }

                        second_call_tile.setVisibility(View.GONE);
                        SecondCallVideo.set_render_visible(false);
                        SecondCallVideo.set_target_view(null);
                        apply_two_call_split_layout(false);
                        return;
                    }

                    second_call_tile.setVisibility(View.VISIBLE);
                    update_second_call_video_rotation();
                    SecondCallVideo.set_target_view(second_call_video_view);
                    SecondCallVideo.set_render_visible(true);
                    apply_two_call_split_layout(true);

                    refresh_call_avatars();

                    if (second_call_name != null)
                    {
                        String label = call.friend_alias_name;

                        if (call.play_gain_percent == 0)
                        {
                            label = label + " (" + context_s.getString(R.string.call_second_muted) + ")";
                        }

                        second_call_name.setText(label);
                    }

                    if (second_call_mute_button != null)
                    {
                        final boolean muted = (call.play_gain_percent == 0);
                        second_call_mute_button.setAlpha(muted ? VALUE_0_4F : 1.0f);
                        second_call_mute_button.setContentDescription(
                            context_s.getString(muted ? R.string.call_second_unmute : R.string.call_second_mute));
                    }
                }
                catch (Throwable e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    /**
     * Two-call Design C (main-bottom variant): vertical 50/50 split. The
     * main video becomes the BOTTOM half so the normal bottom buttons sit
     * with the call they control. The second call tile becomes the TOP
     * half and carries its own slim control strip just above the divider.
     * A small swap pill sits on the divider. With one call everything is
     * restored to the old full-screen layout.
     */
    static void apply_two_call_split_layout(final boolean enable)
    {
        try
        {
            if (calling_activity_top_viewgroup_vg == null)
            {
                return;
            }

            final int root_h = calling_activity_top_viewgroup_vg.getHeight();
            if (root_h <= 0)
            {
                calling_activity_top_viewgroup_vg.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        apply_two_call_split_layout(enable);
                    }
                });
                return;
            }

            two_call_split_active = enable;
            final int half_h = root_h / 2;

            if (enable)
            {
                set_main_video_bounds(half_h, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);

                if (second_call_tile != null)
                {
                    final FrameLayout.LayoutParams lp =
                            new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, half_h, Gravity.TOP);
                    second_call_tile.setLayoutParams(lp);
                }

                if (call_split_divider != null)
                {
                    call_split_divider.setVisibility(View.VISIBLE);
                }

                if (call_split_swap_button != null)
                {
                    call_split_swap_button.setVisibility(View.VISIBLE);
                }

                set_self_preview_split(true);
                set_main_contact_pill_split(true, half_h);
                set_volume_handle_split(true, half_h);
                set_volume_rail_split(true, half_h);
            }
            else
            {
                set_main_video_bounds(FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER);

                if (call_split_divider != null)
                {
                    call_split_divider.setVisibility(View.GONE);
                }

                if (call_split_swap_button != null)
                {
                    call_split_swap_button.setVisibility(View.GONE);
                }

                set_self_preview_split(false);
                set_main_contact_pill_split(false, half_h);
                set_volume_handle_split(false, half_h);
                set_volume_rail_split(false, half_h);
            }

            update_incoming_video_aspect_layout();
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    private static void set_main_video_bounds(int height, int gravity)
    {
        try
        {
            if (mContentView != null)
            {
                final FrameLayout.LayoutParams lp =
                        new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height, gravity);
                mContentView.setLayoutParams(lp);
            }

            if (incoming_video_surface_view != null)
            {
                final FrameLayout.LayoutParams lp =
                        new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height, gravity);
                incoming_video_surface_view.setLayoutParams(lp);
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    private static void set_self_preview_split(boolean split)
    {
        try
        {
            if (video_box_self_preview_01 == null)
            {
                return;
            }

            final FrameLayout.LayoutParams lp;
            if (split)
            {
                // Main-bottom split: the self preview belongs to the bottom
                // (main) half. Keep a clear gap above the bottom end-call
                // button so the two never touch or overlap.
                lp = new FrameLayout.LayoutParams(dp(VALUE_64), dp(VALUE_90), Gravity.BOTTOM | Gravity.END);
                lp.topMargin = 0;
                lp.rightMargin = dp(VALUE_12);
                lp.bottomMargin = dp(VALUE_150);
            }
            else
            {
                // Single call: bottom-right corner, close to the screen edge
                // and just above the bottom action buttons. Keep in sync with
                // activity_calling.xml (video_box_self_preview_01).
                lp = new FrameLayout.LayoutParams(dp(VALUE_168), dp(VALUE_224), Gravity.BOTTOM | Gravity.END);
                lp.topMargin = 0;
                lp.rightMargin = dp(VALUE_8);
                lp.bottomMargin = dp(VALUE_96);
            }

            video_box_self_preview_01.setLayoutParams(lp);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * In the main-bottom split the main contact pill moves from the top of
     * the screen to the top-left of the bottom (main) half, so each name
     * pill sits inside its own video box.
     */
    private static void set_main_contact_pill_split(boolean split, int half_h)
    {
        try
        {
            if (call_contact_pill == null)
            {
                return;
            }

            final FrameLayout.LayoutParams lp =
                    new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                                                 FrameLayout.LayoutParams.WRAP_CONTENT,
                                                 Gravity.TOP | Gravity.START);
            lp.leftMargin = dp(VALUE_16);
            lp.topMargin = split ? (half_h + dp(VALUE_10)) : dp(VALUE_44);
            call_contact_pill.setLayoutParams(lp);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The volume edge handle belongs to the main (bottom) call in split
     * mode, so it moves into the bottom half instead of staying near the
     * top of the screen where the second call now lives.
     */
    private static void set_volume_handle_split(boolean split, int half_h)
    {
        try
        {
            if (call_volume_handle == null)
            {
                return;
            }

            final ViewGroup.LayoutParams vlp = call_volume_handle.getLayoutParams();
            if (vlp instanceof ViewGroup.MarginLayoutParams)
            {
                final ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) vlp;
                lp.topMargin = split ? (half_h + dp(VALUE_70)) : dp(VALUE_180);
                call_volume_handle.setLayoutParams(lp);
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The opened volume rail also belongs to the main (bottom) call in
     * split mode. Place it between the second call's end button (just
     * above the divider) and the main end-call button at the bottom, so
     * it never overlaps either one.
     */
    private static void set_volume_rail_split(boolean split, int half_h)
    {
        try
        {
            if (box_right_volumeslider_01 == null)
            {
                return;
            }

            final ViewGroup.LayoutParams vlp = box_right_volumeslider_01.getLayoutParams();
            if (vlp instanceof ViewGroup.MarginLayoutParams)
            {
                final ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) vlp;
                if (split)
                {
                    int root_h = half_h * 2;
                    if ((calling_activity_top_viewgroup_vg != null)
                            && (calling_activity_top_viewgroup_vg.getHeight() > 0))
                    {
                        root_h = calling_activity_top_viewgroup_vg.getHeight();
                    }

                    // Top limit: just below the divider / second-call strip.
                    // Bottom limit: just above the normal bottom button bar.
                    final int top = half_h + dp(6);
                    final int bottom_limit = root_h - dp(112);
                    int rail_h = bottom_limit - top - dp(VALUE_6);
                    rail_h = Math.min(dp(VALUE_300), Math.max(dp(VALUE_160), rail_h));
                    lp.height = rail_h;
                    lp.topMargin = top;
                }
                else
                {
                    lp.height = dp(VALUE_300);
                    lp.topMargin = dp(VALUE_120);
                }
                box_right_volumeslider_01.setLayoutParams(lp);
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Load the avatars for the calls that are currently in slot 0 and
     * slot 1. This must run after a swap or promotion, otherwise the
     * name pills can keep showing the previous friend's picture.
     */
    static void refresh_call_avatars()
    {
        try
        {
            load_call_avatar(Callstate.get_slot(0), caller_avatar_view);
            load_call_avatar(Callstate.get_slot(0), call_contact_avatar);
            load_call_avatar(Callstate.get_slot(1), second_call_avatar);
            load_call_avatar(Callstate.get_slot(1), second_call_banner_avatar);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    private static void load_call_avatar(Callstate call, ImageView target)
    {
        try
        {
            if ((target == null) || (context_s == null))
            {
                return;
            }

            // Always start from the neutral placeholder. If the new call
            // has no avatar, an old Glide image must not remain visible.
            // The accept-screen avatar uses a round filled-circle placeholder
            // (no ring, no padding); the small pills keep the plain icon.
            final int placeholder_res = (target == caller_avatar_view)
                                        ? R.drawable.call_avatar_placeholder
                                        : R.drawable.chat_ic_person;
            target.setImageResource(placeholder_res);

            if ((call == null) || (call.state == 0))
            {
                return;
            }

            long friendnum = call.friend_number;
            if ((friendnum < 0) && (call.friend_pubkey != null))
            {
                friendnum = tox_friend_by_public_key__wrapper(call.friend_pubkey);
            }

            if (friendnum < 0)
            {
                return;
            }

            final com.zoffcc.applications.sorm.FriendList fl = main_get_friend(friendnum);
            if ((fl == null) || (fl.avatar_pathname == null) || (fl.avatar_filename == null))
            {
                return;
            }

            final String fname = fl.avatar_pathname + "/" + fl.avatar_filename;
            final Drawable placeholder = target.getDrawable();
            final Object source;
            if (MainActivity.VFS_ENCRYPT)
            {
                source = new info.guardianproject.iocipher.File(fname);
            }
            else
            {
                source = new java.io.File(fname);
            }

            // The call pills use small round avatars. Load the avatar of
            // the friend that is actually in this slot, and circle-crop it
            // so a square source image cannot leak outside the pill.
            GlideApp.with(context_s)
                    .load(source)
                    .placeholder(placeholder)
                    .apply(new com.bumptech.glide.request.RequestOptions().circleCrop())
                    .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.RESOURCE)
                    .signature(new com.bumptech.glide.signature.StringSignatureZ(
                        "_call_avatar_" + friendnum + "_" + fname + "_" + fl.avatar_update_timestamp))
                    .skipMemoryCache(true)
                    .into(target);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * The first call ended and the second one was moved into slot 0.
     * Refresh the parts of the screen that show who we are talking to.
     */
    static void refresh_after_call_promotion()
    {
        if (callactivity_handler_s == null)
        {
            return;
        }

        callactivity_handler_s.post(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    top_text_line_str1 = Callstate.get().friend_alias_name;
                    top_text_line_str2 = "";
                    top_text_line_str3 = "";
                    top_text_line_str4 = "";
                    update_top_text_line();
                    update_call_subtitle();
                    HelperGeneric.update_bitrates();

                    // The promoted call may be an audio call while the one
                    // that ended was a video call (or the other way round).
                    // Refresh everything that depends on the call type, so
                    // no button or avatar of the old call is left behind.
                    video_box_self_preview_01.setVisibility(
                        Callstate.get().audio_call ? View.GONE : View.VISIBLE);
                    apply_self_preview_visibility();
                    caller_avatar_view.setVisibility(
                        Callstate.get().audio_call ? View.VISIBLE : View.GONE);
                    set_call_action_visible(accept_button, false);
                    set_call_action_visible(camera_toggle_button, !Callstate.get().audio_call);
                    set_call_action_visible(mute_button, true);
                    update_quality_button_visibility();
                    update_quality_button();
                    update_aspect_toggle_visibility();
                    update_aspect_toggle_button();
                    update_mute_button();
                    update_camera_button();
                    refresh_call_avatars();

                    // The promoted call may still be ringing. Without this
                    // there was no button to answer it.
                    show_ringing_state_of_main_call();

                    // The main view now shows the promoted call, the tile
                    // and the banner must be gone.
                    update_second_call_tile();
                }
                catch (Throwable e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    /**
     * Set the accept button and the ringtone to fit the main call, after
     * another call has moved into its place. Must run on the UI thread.
     */
    private static void show_ringing_state_of_main_call()
    {
        try
        {
            // the ringtone may belong to the call that just ended
            stop_ringtone();

            if ((Callstate.get().state == 0) || (Callstate.get().accepted_call == 1))
            {
                return;
            }

            caller_avatar_view.setVisibility(View.VISIBLE);
            set_call_action_visible(accept_button, true);
            // This method is static, so use the activity instance "ca"
            // (same pattern as ca.start_ringtone() below) to reset the
            // drag-to-answer button to its rest position.
            if (ca != null)
            {
                ca.reset_answer_drag();
            }
            set_call_action_visible(camera_toggle_button, false);
            set_call_action_visible(mute_button, false);
            set_call_action_visible(quality_toggle_button, false);
            set_call_action_visible(aspect_toggle_button, false);

            if (ca != null)
            {
                ca.start_ringtone();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Find the "Add call" button in the name pill and react to taps on it. */
    private void init_add_call_ui()
    {
        try
        {
            add_call_section = findViewById(R.id.add_call_section);
            add_call_button = (ImageButton) findViewById(R.id.add_call_button);

            if (add_call_button == null)
            {
                return;
            }

            add_call_button.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    AddCallDialog.show(CallingActivity.this);
                }
            });
        }
        catch (Exception e)
        {
            Log.i(TAG, "init_add_call_ui:EE:" + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Show the "Add call" button only while another call can be added.
     * If that is no longer true, an open friend sheet is closed too.
     * Must run on the main (UI) thread.
     */
    static void update_add_call_button()
    {
        try
        {
            final boolean possible = HelperCall.can_add_call();

            if (!possible)
            {
                AddCallDialog.dismiss();
            }

            if (add_call_section == null)
            {
                return;
            }

            if (possible)
            {
                add_call_section.setVisibility(View.VISIBLE);
                set_call_name_max_width(CALL_NAME_MAX_WIDTH_WITH_ADD_DP);
            }
            else
            {
                add_call_section.setVisibility(View.GONE);
                set_call_name_max_width(CALL_NAME_MAX_WIDTH_DP);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "update_add_call_button:EE:" + e.getMessage());
            e.printStackTrace();
        }
    }

    /** A shorter name keeps the wider pill away from the icons at the top right. */
    private static void set_call_name_max_width(final int width_dp)
    {
        if (top_text_line != null)
        {
            top_text_line.setMaxWidth(dp(width_dp));
        }
    }

    /** Find the second call views and wire their buttons. */
    private void init_second_call_ui()
    {
        try
        {
            second_call_tile = findViewById(R.id.second_call_tile);
            second_call_video_view = (ImageView) findViewById(R.id.second_call_video_view);
            second_call_name = (TextView) findViewById(R.id.second_call_name);
            second_call_avatar = (ImageView) findViewById(R.id.second_call_avatar);
            second_call_mute_button = (ImageButton) findViewById(R.id.second_call_mute_button);
            second_call_end_button = (ImageButton) findViewById(R.id.second_call_end_button);
            second_call_banner = findViewById(R.id.second_call_banner);
            second_call_banner_text = (TextView) findViewById(R.id.second_call_banner_text);
            second_call_banner_name = (TextView) findViewById(R.id.second_call_banner_name);
            second_call_banner_avatar = (ImageView) findViewById(R.id.second_call_banner_avatar);
            call_split_swap_button = findViewById(R.id.call_split_swap_button);
            call_split_divider = findViewById(R.id.call_split_divider);

            if (call_split_swap_button != null)
            {
                call_split_swap_button.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        HelperCall.swap_call_slots();
                        update_second_call_tile();
                    }
                });
            }

            if (second_call_end_button != null)
            {
                second_call_end_button.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        HelperCall.end_call_slot(1, true);
                        update_second_call_tile();
                    }
                });
            }

            if (second_call_mute_button != null)
            {
                second_call_mute_button.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        final Callstate call = Callstate.get_slot(1);

                        if (call == null)
                        {
                            return;
                        }

                        HelperCall.set_call_play_gain(call, (call.play_gain_percent == 0) ? VALUE_100 : 0);
                        update_second_call_tile();
                    }
                });
            }

            View accept = findViewById(R.id.second_call_accept_button);
            View decline = findViewById(R.id.second_call_decline_button);

            if (accept != null)
            {
                accept.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        HelperCall.answer_second_call(1);
                    }
                });
            }

            if (decline != null)
            {
                decline.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        HelperCall.decline_second_call(1);
                    }
                });
            }

            update_second_call_tile();
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    static void stop_active_call()
    {
        activity_state = 0;
        SecondCallVideo.release();
        AddCallDialog.dismiss();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2)
        {
            if (PREF__use_H264_hw_encoding)
            {
                releaseEncoder();
                // releaseDecoder_h264();
            }
        }

        stop_ringtone();
        HelperGeneric.stop_audio_system();

        // ------ shutdown audio device ------
        // ------ shutdown audio device ------
        // ------ shutdown audio device ------
        AudioManager manager = (AudioManager) context_s.getSystemService(Context.AUDIO_SERVICE);
        try
        {
            if (dh._Detect())
            {
                if (isBluetoothConnected())
                {
                    Log.i(TAG, "AUDIOROUTE:stopBluetoothSco:2");
                    Callstate.get().audio_device = 0;
                    manager.stopBluetoothSco();
                    set_audio_to_loudspeaker(manager);
                }
            }
        }
        catch (Exception ee)
        {
            // ee.printStackTrace();
        }
        // ------ shutdown audio device ------
        // ------ shutdown audio device ------
        // ------ shutdown audio device ------

        reset_audio_mode();

        tox_set_onion_active(1);

        Log.i(TAG, "onPause:on_call_ended_actions");
        on_call_ended_actions();
    }

    // ---------------
    @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
    @Override
    protected void onStart()
    {
        Log.i(TAG, "onStart:01");
        super.onStart();
        final CallingActivity c_this = this;

        Thread openThread = new Thread()
        {
            @Override
            public void run()
            {
                active_camera_type = FRONT_CAMERA_USED;
                Log.i(TAG, "active_camera_type(01)=" + active_camera_type);
                CameraWrapper.camera_preview_size2 = null;

                try
                {
                    CameraWrapper.getInstance().doOpenCamera(CallingActivity.this, true);

                    // wait for 1 seconds to actually get a camera preview. if not, restart camera
                    int WAIT_SECONDS = 2;
                    long startup_ts = System.currentTimeMillis();
                    for (int j = 0; j < VALUE_100 * WAIT_SECONDS; j++)
                    {
                        // Log.i(TAG, "onStart:01:ts=" + camera_preview_call_back_ts_first_frame + " " +
                        //            camera_preview_call_back_start_ts);

                        if (camera_toggle_button_pressed == true)
                        {
                            break;
                        }

                        if (camera_preview_call_back_ts_first_frame > startup_ts)
                        {
                            Log.i(TAG, "onStart:01:ts:got a frame");
                            // ok we got a video frame from the camera
                            break;
                        }

                        try
                        {
                            Thread.sleep(VALUE_10);
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }

                    try
                    {
                        if (camera_toggle_button_pressed != true)
                        {
                            Log.i(TAG, "onStart:01:ts:NO FRAME from camera, restarting ...");
                            reinit_camera(c_this);
                        }
                        else
                        {
                            Log.i(TAG, "onStart:01:ts:camera toggle button pressed");
                        }
                    }
                    catch (Exception e)
                    {
                        Log.i(TAG, "onStart:01:ts:NO FRAME from camera, restart:EE:" + e.getMessage());
                        e.printStackTrace();
                    }
                }
                catch (Exception e33)
                {
                    Log.i(TAG, "onStart:EE33:" + e33.getMessage());
                }
            }
        };
        openThread.start();

        Log.i(TAG, "onStart:99");
    }

    private void initUI()
    {
        drawingOverlay = findViewById(R.id.camera_drawing_overlay);
        cameraSurfacePreview = (CameraSurfacePreview) findViewById(R.id.camera_surfaceview);

        drawingOverlay.setVisibility(View.INVISIBLE);
    }

    private void initViewParams()
    {
        /*
        ViewGroup.LayoutParams params = cameraSurfacePreview.getLayoutParams();
        DisplayMetrics displayMetrics = this.getResources().getDisplayMetrics();
        int screenWidth = displayMetrics.widthPixels;
        int screenHeight = displayMetrics.heightPixels;
        params.width = MATCH_PARENT; // screenWidth;
        params.height = MATCH_PARENT; // screenHeight;
        mPreviewRate = (float) screenHeight / (float) screenWidth;
        cameraSurfacePreview.setLayoutParams(params);
        */
    }

    @Override
    public void cameraHasOpened()
    {
        Log.i(TAG, "cameraHasOpened:**************** CAMERA OPEN ****************");
        Log.i(TAG, "cameraHasOpened:**************** CAMERA OPEN ****************");
        Log.i(TAG, "cameraHasOpened:**************** CAMERA OPEN ****************");
        Callstate.get().camera_opened = true;
        try
        {
            SurfaceHolder holder = cameraSurfacePreview.getSurfaceHolder();
            Log.i(TAG, "cameraHasOpened:holder=" + holder);
            Log.i(TAG, "cameraHasOpened:CameraWrapper.getInstance()=" + CameraWrapper.getInstance());
            CameraWrapper.getInstance().doStartPreview(holder, mPreviewRate);
        }
        catch (Exception e)
        {
            Log.i(TAG, "cameraHasOpened:EE01:" + e.getMessage());
        }
    }

    // (5) Show the SurfaceView when the native path is enabled and zoom
    // mode is off. The SurfaceView must be visible BEFORE its surface can
    // be created; waiting for video_in_surface != null here kept it GONE
    // forever, so the direct renderer always fell back to "no surface".
    //
    // The ImageView stays visible until the surface actually exists, then
    // it is hidden so the direct SurfaceView path owns the picture.
    static void update_incoming_video_surface_visibility()
    {
        try
        {
            boolean want_surface = MainActivity.DIRECT_SURFACE_INCOMING_ENABLED
                                   && MainActivity.PREF__use_surface_incoming_video
                                   && !MainActivity.PREF__X_zoom_incoming_video;
            boolean surface_ready = want_surface && (MainActivity.video_in_surface != null);
            incoming_surface_active = surface_ready;

            if (incoming_video_surface_view != null)
            {
                incoming_video_surface_view.setVisibility(want_surface ? View.VISIBLE : View.GONE);
            }
            if (mContentView != null)
            {
                mContentView.setVisibility(surface_ready ? View.INVISIBLE : View.VISIBLE);
            }
            update_incoming_video_aspect_layout();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Turn the picture of the second call like the main video, when the
     * phone is rotated. A picture turned by 90 degrees is scaled down, so
     * it still fits into the tile. Runs on the UI thread.
     */
    static void update_second_call_video_rotation()
    {
        try
        {
            if (second_call_video_view == null)
            {
                return;
            }

            float rot_needed = 0;

            if (device_orientation == VALUE_90)
            {
                rot_needed = VALUE_270;
            }
            else if (device_orientation == VALUE_270)
            {
                rot_needed = VALUE_90;
            }
            else if (device_orientation == VALUE_180)
            {
                rot_needed = VALUE_180;
            }

            float scale = 1.0f;
            final int view_w = second_call_video_view.getWidth();
            final int view_h = second_call_video_view.getHeight();

            if (((rot_needed == VALUE_90) || (rot_needed == VALUE_270)) && (view_w > 0) && (view_h > 0))
            {
                scale = Math.min((float) view_w / (float) view_h, (float) view_h / (float) view_w);
            }

            second_call_video_view.setRotation(rot_needed);
            second_call_video_view.setScaleX(scale);
            second_call_video_view.setScaleY(scale);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // (5) Mirror the ImageView rotation logic onto the SurfaceView.
    static void update_incoming_video_surface_rotation()
    {
        update_second_call_video_rotation();

        try
        {
            if (incoming_video_surface_view == null)
            {
                return;
            }
            int rot_needed = 0;
            if (device_orientation == VALUE_90)
            {
                rot_needed = VALUE_270;
            }
            else if (device_orientation == VALUE_270)
            {
                rot_needed = VALUE_90;
            }
            else if (device_orientation == VALUE_180)
            {
                rot_needed = VALUE_180;
            }
            incoming_video_surface_view.setRotation(rot_needed);
            update_incoming_video_aspect_layout();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // (6) Incoming video layout for both aspect modes.
    //
    // "current" (adaptive fill): CENTER_CROP fills the video box, but the box
    // is never allowed to crop away more than half of the incoming frame area
    // (CURRENT_MODE_MIN_VISIBLE_AREA). If the screen is much taller/wider than
    // the video, the box stops growing and black bars appear. The box is sized
    // for the real screen orientation before CENTER_CROP runs, so there is no
    // extra rotation scale-up.
    //
    // "correct" (fit): the whole frame is visible, with black bars as needed.
    static void update_incoming_video_aspect_layout()
    {
        try
        {
            if ((calling_activity_top_viewgroup_vg == null) || (mContentView == null))
            {
                return;
            }

            int screen_w = calling_activity_top_viewgroup_vg.getWidth();
            int screen_h = calling_activity_top_viewgroup_vg.getHeight();
            if ((screen_w <= 0) || (screen_h <= 0))
            {
                // Not laid out yet; try again after the next layout pass.
                calling_activity_top_viewgroup_vg.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        update_incoming_video_aspect_layout();
                    }
                });
                return;
            }

            // In split mode the main video only owns the bottom half.
            final int box_h = two_call_split_active ? (screen_h / 2) : screen_h;
            if (box_h <= 0)
            {
                return;
            }

            // Pinch-zoom draws with its own matrix. Give it the plain box.
            if (MainActivity.PREF__X_zoom_incoming_video)
            {
                restore_incoming_video_fullscreen(screen_h);
                return;
            }

            int rot_needed = 0;
            if (device_orientation == VALUE_90)
            {
                rot_needed = VALUE_270;
            }
            else if (device_orientation == VALUE_270)
            {
                rot_needed = VALUE_90;
            }
            else if (device_orientation == VALUE_180)
            {
                rot_needed = VALUE_180;
            }
            final boolean rotated_90_or_270 = (rot_needed == 90) || (rot_needed == 270);

            int video_w = MainActivity.current_logical_width;
            int video_h = MainActivity.current_logical_height;
            if ((video_w <= 0) || (video_h <= 0))
            {
                // No incoming frame size known yet. Wait for the first frame.
                return;
            }

            // Available box in the video's own (unrotated) coordinates.
            final int avail_w = rotated_90_or_270 ? box_h : screen_w;
            final int avail_h = rotated_90_or_270 ? screen_w : box_h;

            // Scale that shows the whole frame inside the available box.
            double fit_scale = Math.min((double) avail_w / (double) video_w,
                                        (double) avail_h / (double) video_h);
            int fit_w = Math.max(1, (int) Math.round(fit_scale * video_w));
            int fit_h = Math.max(1, (int) Math.round(fit_scale * video_h));

            int layout_w;
            int layout_h;
            int gravity;
            int bottom_margin = 0;
            ImageView.ScaleType scale_type;

            if (MainActivity.incoming_video_correct_aspect())
            {
                // Fit mode: show 100% of the frame.
                layout_w = fit_w;
                layout_h = fit_h;
                gravity = two_call_split_active ? (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL) : Gravity.CENTER;
                scale_type = ImageView.ScaleType.FIT_CENTER;
            }
            else
            {
                // Adaptive fill: a box twice as large as the fit box shows 50%
                // of the frame area. Grow toward the screen box, but stop at
                // that limit so the visible area never drops below the minimum.
                int limit_w = (int) Math.floor(fit_scale * video_w / CURRENT_MODE_MIN_VISIBLE_AREA);
                int limit_h = (int) Math.floor(fit_scale * video_h / CURRENT_MODE_MIN_VISIBLE_AREA);
                layout_w = Math.min(avail_w, Math.max(1, limit_w));
                layout_h = Math.min(avail_h, Math.max(1, limit_h));
                gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                // Center the (possibly rotated) view inside the box it owns.
                bottom_margin = Math.max(0, (box_h - layout_h) / 2);
                scale_type = ImageView.ScaleType.CENTER_CROP;
            }

            if (incoming_video_original_background == null)
            {
                incoming_video_original_background = calling_activity_top_viewgroup_vg.getBackground();
                calling_activity_top_viewgroup_vg.setBackgroundColor(Color.BLACK);
            }

            FrameLayout.LayoutParams image_lp = new FrameLayout.LayoutParams(layout_w, layout_h, gravity);
            image_lp.bottomMargin = bottom_margin;
            mContentView.setLayoutParams(image_lp);
            mContentView.setScaleType(scale_type);
            mContentView.setScaleX(1.0f);
            mContentView.setScaleY(1.0f);
            mContentView.setRotation(rot_needed);

            if (incoming_video_surface_view != null)
            {
                FrameLayout.LayoutParams surface_lp = new FrameLayout.LayoutParams(layout_w, layout_h, gravity);
                surface_lp.bottomMargin = bottom_margin;
                incoming_video_surface_view.setLayoutParams(surface_lp);
                incoming_video_surface_view.setRotation(rot_needed);
            }

            incoming_aspect_layout_applied = true;
            CustomVideoImageView.video_output_orentation_update();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // Put the video view back to the plain full-screen (or split half) box.
    // Used by pinch-zoom, which handles scaling itself.
    private static void restore_incoming_video_fullscreen(int screen_h)
    {
        try
        {
            int restore_h = FrameLayout.LayoutParams.MATCH_PARENT;
            int restore_gravity = Gravity.CENTER;
            if (two_call_split_active)
            {
                restore_h = screen_h / 2;
                restore_gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            }

            FrameLayout.LayoutParams image_lp =
                    new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, restore_h, restore_gravity);
            mContentView.setLayoutParams(image_lp);
            mContentView.setScaleX(1.0f);
            mContentView.setScaleY(1.0f);
            mContentView.setRotation(0.0f);

            if (incoming_video_surface_view != null)
            {
                FrameLayout.LayoutParams surface_lp =
                        new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, restore_h, restore_gravity);
                incoming_video_surface_view.setLayoutParams(surface_lp);
                incoming_video_surface_view.setRotation(0.0f);
            }

            if (incoming_video_original_background != null)
            {
                calling_activity_top_viewgroup_vg.setBackground(incoming_video_original_background);
                incoming_video_original_background = null;
            }
            incoming_aspect_layout_applied = false;
            CustomVideoImageView.video_output_orentation_update();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public void turnOnScreen()
    {
        if (PREF__allow_screen_off_in_audio_call)
        {
            turnOnScreen__old();
        }
        else
        {
            turnOnScreen__new();
        }
    }

    public void turnOffScreen()
    {
        if (PREF__allow_screen_off_in_audio_call)
        {
            turnOffScreen__old();
        }
        else
        {
            turnOffScreen__new();
        }
    }

    public void turnOnScreen__new()
    {
        try
        {
            mContentView.setVisibility(View.VISIBLE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        Log.i(TAG, "turn*ON*Screen");
        Callstate.get().other_video_enabled = 1;
        Callstate.get().my_video_enabled = 1;
        MainActivity.video_render_visible = true;
    }

    public void turnOffScreen__new()
    {
        try
        {
            // in case the phone does not really turn the screen off
            mContentView.setVisibility(View.INVISIBLE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        Log.i(TAG, "turnOffScreen");
        Callstate.get().other_video_enabled = 0;
        Callstate.get().my_video_enabled = 0;
        MainActivity.video_render_visible = false;
    }

    public void turnOnScreen__old()
    {
        mContentView.setVisibility(View.VISIBLE);

        // turn on screen
        try
        {
            if (wl2 != null)
            {
                if (wl2.isHeld())
                {
                    wl2.release();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        Log.i(TAG, "turn*ON*Screen");
        Callstate.get().other_video_enabled = 1;
        Callstate.get().my_video_enabled = 1;
        MainActivity.video_render_visible = true;

        if (wl1 == null)
        {
            wl1 = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                                 "trifa:trifa_screen_on");
        }

        try
        {
            if (wl1 != null)
            {
                if (!wl1.isHeld())
                {
                    wl1.acquire();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @TargetApi(21)
    public void turnOffScreen__old()
    {
        try
        {
            if (wl1 != null)
            {
                if (wl1.isHeld())
                {
                    wl1.release();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }


        Log.i(TAG, "turnOffScreen");
        Callstate.get().other_video_enabled = 0;
        Callstate.get().my_video_enabled = 0;
        MainActivity.video_render_visible = false;

        // turn off screen
        if (wl2 == null)
        {
            wl2 = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "trifa:trifa_screen_OFF");
        }


        try
        {
            if (wl2 != null)
            {
                if (!wl2.isHeld())
                {
                    wl2.acquire();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }


        // in case the phone does not really turn the screen off
        mContentView.setVisibility(View.INVISIBLE);
    }

    /*
    private void requestAudioFocus()
    {
        //        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
        //        {
        //            AudioAttributes playbackAttributes = new AudioAttributes.Builder().setUsage(
        //                    AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(
        //                    AudioAttributes.CONTENT_TYPE_SPEECH).build();
        //            AudioFocusRequest focusRequest = new AudioFocusRequest.Builder(
        //                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(
        //                    playbackAttributes).setAcceptsDelayedFocusGain(true).setOnAudioFocusChangeListener(
        //                    new AudioManager.OnAudioFocusChangeListener()
        //                    {
        //                        @Override
        //                        public void onAudioFocusChange(int i)
        //                        {
        //                        }
        //                    }).build();
        //            audio_manager_s.requestAudioFocus(focusRequest);
        //        }
        //        else
        //        {
        //            audio_manager_s.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL,
        //                                              AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
        //        }
    }
    */

    @Override
    public void onSensorChanged(SensorEvent event)
    {
        if (event.sensor.getType() == Sensor.TYPE_PROXIMITY)
        {
            // Log.i(TAG, "onSensorChanged:value=" + event.values[0] + " max=" + proximity_sensor.getMaximumRange());
            if (event.values[0] < proximity_sensor.getMaximumRange())
            {
                // close to ear
                if (Callstate.get().audio_speaker == true)
                {
                    Log.i(TAG, "AUDIOROUTE:onSensorChanged:--> EAR");

                    try
                    {
                        if (!dh._Detect())
                        {
                            set_aec_active(0);
                            AudioManager manager = (AudioManager) context_s.getSystemService(Context.AUDIO_SERVICE);
                            set_audio_to_ear(manager);
                            Log.i(TAG, "AUDIOROUTE:onSensorChanged:--> EAR:set_audio_to_ear()");
                            turnOffScreen();
                            Log.i(TAG, "AUDIOROUTE:onSensorChanged:--> EAR:turnOffScreen()");
                        }
                    }
                    catch (Exception e)
                    {
                    }
                }
            }
            else
            {
                // away from ear
                if (Callstate.get().audio_speaker == false)
                {
                    Log.i(TAG, "AUDIOROUTE:onSensorChanged:--> speaker");

                    try
                    {
                        if (!dh._Detect())
                        {
                            if (PREF__use_software_aec)
                            {
                                set_aec_active(0); // --ACTIVE--
                            }
                            else
                            {
                                set_aec_active(0);
                            }
                            AudioManager manager = (AudioManager) context_s.getSystemService(Context.AUDIO_SERVICE);
                            set_audio_to_loudspeaker(manager);
                            turnOnScreen();
                            Log.i(TAG, "AUDIOROUTE:onSensorChanged:--> speaker:turnOnScreen()");
                        }
                    }
                    catch (Exception e)
                    {
                    }
                }
            }
        }
        else if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER)
        {
            try
            {
                if (event.values.length > 2)
                {
                    //Log.d(TAG, "onSensorChanged: x=" + event.values[0] + "  y=" + event.values[1] + "  z=" +
                    //           event.values[2]);

                    synchronized(VIDEO_ROTATION_LOCK)
                    {
                        float x = event.values[0];
                        float y = event.values[1];

                        if (x < VALUE_5 && x > -VALUE_5 && y > VALUE_5)
                        {
                            if (device_orientation != 0)
                            {
                                device_orientation = 0;
                                //Log.d(TAG, "onSensorChanged:device_orientation=" + device_orientation);
                                CameraWrapper.camera_video_rotate_angle = getRotation();
                                video_output_orentation_update();
                                update_incoming_video_surface_rotation();
                            }
                        }
                        else if (x < -VALUE_5 && y < VALUE_5 && y > -VALUE_5)
                        {
                            if (device_orientation != VALUE_90)
                            {
                                device_orientation = VALUE_90;
                                //Log.d(TAG, "onSensorChanged:device_orientation=" + device_orientation);
                                CameraWrapper.camera_video_rotate_angle = getRotation();
                                video_output_orentation_update();
                                update_incoming_video_surface_rotation();
                            }
                        }
                        else if (x < VALUE_5 && x > -VALUE_5 && y < -VALUE_5)
                        {
                            if (device_orientation != VALUE_180)
                            {
                                device_orientation = VALUE_180;
                                //Log.d(TAG, "onSensorChanged:device_orientation=" + device_orientation);
                                CameraWrapper.camera_video_rotate_angle = getRotation();
                                video_output_orentation_update();
                                update_incoming_video_surface_rotation();
                            }
                        }
                        else if (x > VALUE_5 && y < VALUE_5 && y > -VALUE_5)
                        {
                            if (device_orientation != VALUE_270)
                            {
                                device_orientation = VALUE_270;
                                //Log.d(TAG, "onSensorChanged:device_orientation=" + device_orientation);
                                CameraWrapper.camera_video_rotate_angle = getRotation();
                                video_output_orentation_update();
                                update_incoming_video_surface_rotation();
                            }
                        }
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy)
    {

    }

    static void apply_self_preview_visibility()
    {
        if (cameraSurfacePreview == null)
        {
            return;
        }
        int visibility = self_preview_hidden_by_user ? View.INVISIBLE : View.VISIBLE;
        // Hide the whole inner container (video + background + mask + border)
        // so toggling the preview away leaves nothing on screen.
        if (self_preview_content != null)
        {
            self_preview_content.setVisibility(visibility);
        }
        cameraSurfacePreview.setVisibility(visibility);
        if (drawingOverlay != null)
        {
            drawingOverlay.setVisibility(visibility);
        }
        position_volume_rail_for_preview();
    }

    static void toggle_cam_preview(boolean visible, boolean alpha_only)
    {
        if (alpha_only)
        {
            if (visible)
            {
                Runnable myRunnable = new Runnable()
                {
                    @Override
                    public void run()
                    {
                        try
                        {
                            if (self_preview_content != null)
                            {
                                self_preview_content.setAlpha(1.0f);
                            }
                            cameraSurfacePreview.setAlpha(1.0f);
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }

                    }
                };
                CallingActivity.callactivity_handler_s.post(myRunnable);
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
                            if (self_preview_content != null)
                            {
                                self_preview_content.setAlpha(0.0f);
                            }
                            cameraSurfacePreview.setAlpha(0.0f);
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }

                    }
                };
                CallingActivity.callactivity_handler_s.post(myRunnable);
            }
        }
        else
        {
            if (visible)
            {
                Runnable myRunnable = new Runnable()
                {
                    @Override
                    public void run()
                    {
                        try
                        {
                            if (self_preview_content != null)
                            {
                                self_preview_content.setVisibility(
                                        self_preview_hidden_by_user ? View.INVISIBLE : View.VISIBLE);
                            }
                            cameraSurfacePreview.setVisibility(
                                    self_preview_hidden_by_user ? View.INVISIBLE : View.VISIBLE);
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }

                    }
                };
                CallingActivity.callactivity_handler_s.post(myRunnable);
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
                            if (self_preview_content != null)
                            {
                                self_preview_content.setVisibility(View.INVISIBLE);
                            }
                            cameraSurfacePreview.setVisibility(View.INVISIBLE);
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }

                    }
                };
                CallingActivity.callactivity_handler_s.post(myRunnable);
            }
        }
    }

    static void toggle_osd_view_including_cam_preview(boolean visible)
    {
        toggle_cam_preview(visible, false);
        toggle_osd_views(visible, true);
    }

    static void toggle_osd_views(boolean visible, boolean for_audio_call)
    {
        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    // Keep the call surface clean; legacy OSD/debug widgets stay hidden.
                    CallingActivity.video_box_left_top_01.setVisibility(View.GONE);
                    CallingActivity.video_box_right_top_01.setVisibility(View.GONE);
                    CallingActivity.box_right_volumeslider_01.setVisibility(View.GONE);
                    CallingActivity.volume_rail_open = false;
                    CallingActivity.set_volume_handle_visible(Callstate.get().accepted_call == 1);
                    CallingActivity.video_box_aec.setVisibility(View.GONE);
                    CallingActivity.update_quality_button_visibility();
                    CallingActivity.update_aspect_toggle_visibility();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        };
        CallingActivity.callactivity_handler_s.post(myRunnable);
    }

    /**
     * Minimal custom status row: 24h clock on the left, battery percent on the
     * right. The OS status bar is hidden, so only these two values are shown.
     */
    static void update_custom_status()
    {
        try
        {
            if (call_status_time != null)
            {
                SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
                call_status_time.setText(fmt.format(new Date()));
            }
            if (call_status_battery != null && ca != null)
            {
                Intent battery = ca.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (battery != null)
                {
                    int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, VALUE_100);
                    if (level >= 0 && scale > 0)
                    {
                        int pct = Math.round(level * VALUE_100F / scale);
                        call_status_battery.setText(pct + "%");
                    }
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    void update_call_time()
    {
        // runs every second, so the button appears soon after the friend picks up
        update_add_call_button();
        update_custom_status();
        if (Callstate.get().accepted_call == 1)
        {
            if (Callstate.get().call_start_timestamp != -1)
            {

                String duration = format_timeduration_from_seconds(
                        (System.currentTimeMillis() - Callstate.get().call_start_timestamp) / VALUE_1000);
                right_left_text_1.setText(duration);
                if (call_subtitle != null)
                {
                    call_subtitle.setText(duration);
                }
            }
            else
            {
                right_left_text_1.setText("...");
            }
        }
        else
        {
            right_left_text_1.setText("...");
        }
    }

    static void update_audio_device_icon()
    {
        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    Log.i(TAG, "update_audio_device_icon:enter");

                    if (Callstate.get().audio_device == 0)
                    {
                        Log.i(TAG, "update_audio_device_icon:clear");
                        audio_device_icon.setImageDrawable(null);
                    }
                    else if (Callstate.get().audio_device == 1)
                    {
                        Log.i(TAG, "update_audio_device_icon:headset");
                        audio_device_icon.setImageResource(R.drawable.call_ic_headset);
                        audio_device_icon.setColorFilter(call_color(R.color.call_text_primary));
                    }
                    else if (Callstate.get().audio_device == 2)
                    {
                        Log.i(TAG, "update_audio_device_icon:bluetooth");
                        audio_device_icon.setImageResource(R.drawable.call_ic_bluetooth);
                        audio_device_icon.setColorFilter(call_color(R.color.call_text_primary));
                    }
                    else // audio_device == ??
                    {
                        Log.i(TAG, "update_audio_device_icon:null");
                        audio_device_icon.setImageDrawable(null);
                    }
                }
                catch (Exception e)
                {
                    Log.i(TAG, "update_audio_device_icon:EE:" + e.getMessage());
                }
            }
        };
        callactivity_handler_s.post(myRunnable);
    }

    static void set_video_delay_ms()
    {
        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    try
                    {
                        toxav_option_set(tox_friend_by_public_key__wrapper(Callstate.get().friend_pubkey),
                                         ToxVars.TOXAV_OPTIONS_OPTION.TOXAV_DECODER_VIDEO_ADD_DELAY_MS.value,
                                         -PREF__video_play_delay_ms);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                        Log.i(TAG, "TOXAV_DECODER_VIDEO_ADD_DELAY_MS:EE:" + e.getMessage());
                    }

                    try
                    {
                        int res = toxav_option_set(tox_friend_by_public_key__wrapper(Callstate.get().friend_pubkey),
                                                   ToxVars.TOXAV_OPTIONS_OPTION.TOXAV_DECODER_VIDEO_BUFFER_MS.value,
                                                   GLOBAL_AV_BUFFER_MS);
                        Log.i(TAG,
                              "TOXAV_DECODER_VIDEO_BUFFER_MS:002 set to ms=" + GLOBAL_AV_BUFFER_MS + ":res=" + res);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                        Log.i(TAG, "TOXAV_DECODER_VIDEO_BUFFER_MS:EE:" + e.getMessage());
                    }

//                    video_add_delay_slider_infotext_01.setText(
//                            context_s.getString(R.string.CallingActivity_0) + " " + PREF__video_play_delay_ms + " ms");
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                try
                {
//                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
//                    {
//                        video_add_delay_slider_seekbar_01.setProgress((PREF__video_play_delay_ms / 5), true);
//                    }
//                    else
//                    {
//                        video_add_delay_slider_seekbar_01.setProgress((PREF__video_play_delay_ms / 5));
//                    }
                }
                catch (Exception ee)
                {
                    ee.printStackTrace();
                }

            }
        };
        CallingActivity.callactivity_handler_s.post(myRunnable);
    }

    // ------------------------------------------------------------------
    // Design C incoming-audio volume rail (edge handle, no bar button).
    // ------------------------------------------------------------------

    private void setup_volume_rail()
    {
        try
        {
            if (call_volume_handle != null)
            {
                call_volume_handle.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        if (volume_rail_open)
                        {
                            close_volume_rail();
                        }
                        else
                        {
                            open_volume_rail();
                        }
                    }
                });
            }

            if (volume_slider_seekbar_01 != null)
            {
                volume_slider_seekbar_01.setOnTouchListener(new View.OnTouchListener()
                {
                    @Override
                    public boolean onTouch(View v, MotionEvent event)
                    {
                        schedule_volume_rail_hide();
                        return false;
                    }
                });
            }

            // Tapping outside the rail closes it without stealing touches from
            // the normal call controls.
            if (calling_activity_top_viewgroup_vg != null)
            {
                calling_activity_top_viewgroup_vg.setOnTouchListener(new View.OnTouchListener()
                {
                    @Override
                    public boolean onTouch(View v, MotionEvent event)
                    {
                        if (volume_rail_open && (event.getActionMasked() == MotionEvent.ACTION_DOWN))
                        {
                            if ((!is_touch_inside_view(box_right_volumeslider_01, event))
                                    && (!is_touch_inside_view(call_volume_handle, event)))
                            {
                                close_volume_rail();
                            }
                        }
                        return false;
                    }
                });
            }

            // AEC / NS toggles beside the rail. Tapping one changes the
            // audio setting and keeps the rail open (the auto-hide timer
            // is restarted, exactly like dragging the slider does).
            if (call_toggle_aec_button != null)
            {
                call_toggle_aec_button.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        toggle_aec_from_rail();
                    }
                });
            }
            if (call_toggle_aec_label != null)
            {
                call_toggle_aec_label.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        toggle_aec_from_rail();
                    }
                });
            }
            if (call_toggle_ns_button != null)
            {
                call_toggle_ns_button.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        toggle_ns_from_rail();
                    }
                });
            }
            if (call_toggle_ns_label != null)
            {
                call_toggle_ns_label.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        toggle_ns_from_rail();
                    }
                });
            }

            update_audio_toggle_ui();

            volume_rail_hide_runnable = new Runnable()
            {
                @Override
                public void run()
                {
                    close_volume_rail();
                }
            };
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static void open_volume_rail()
    {
        try
        {
            volume_bubble_retries = 0;

            if ((box_right_volumeslider_01 == null) || (callactivity_handler_s == null))
            {
                return;
            }
            volume_rail_open = true;
            position_volume_rail_for_preview();
            update_volume_percent_ui(PREF__audio_play_volume_percent);
            update_audio_toggle_ui();
            box_right_volumeslider_01.setVisibility(View.VISIBLE);
            box_right_volumeslider_01.setAlpha(0f);
            box_right_volumeslider_01.setTranslationX(dp(VALUE_24));
            box_right_volumeslider_01.animate().alpha(1f).translationX(0f).setDuration(VALUE_160).start();

            if (call_volume_handle != null)
            {
                call_volume_handle.animate().alpha(0f).setDuration(VALUE_120).withEndAction(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        if (volume_rail_open && (call_volume_handle != null))
                        {
                            call_volume_handle.setVisibility(View.GONE);
                        }
                    }
                }).start();
            }
            schedule_volume_rail_hide();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static void close_volume_rail()
    {
        try
        {
            volume_rail_open = false;
            if ((callactivity_handler_s != null) && (volume_rail_hide_runnable != null))
            {
                callactivity_handler_s.removeCallbacks(volume_rail_hide_runnable);
            }
            if (box_right_volumeslider_01 != null)
            {
                box_right_volumeslider_01.animate().alpha(0f).translationX(dp(VALUE_24)).setDuration(VALUE_140)
                        .withEndAction(new Runnable()
                        {
                            @Override
                            public void run()
                            {
                                if ((!volume_rail_open) && (box_right_volumeslider_01 != null))
                                {
                                    box_right_volumeslider_01.setVisibility(View.GONE);
                                }
                            }
                        }).start();
            }
            if (call_volume_handle != null)
            {
                call_volume_handle.setVisibility(View.VISIBLE);
                call_volume_handle.setAlpha(0f);
                call_volume_handle.animate().alpha(VALUE_0_9F).setDuration(VALUE_140).start();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Refresh the AEC / NS toggle buttons next to the volume rail.
     *
     * AEC state comes from the native audio layer, NS state comes from the
     * same rnnoise preference the settings screen uses, so both places
     * always agree.
     */
    static void update_audio_toggle_ui()
    {
        try
        {
            boolean aec_on = false;
            try
            {
                aec_on = (get_aec_active() == 1);
            }
            catch (Throwable t)
            {
                // Native audio may not be ready yet; show OFF instead of crashing.
                aec_on = false;
            }

            boolean ns_on = MainActivity.PREF__rnnoise_active;

            apply_audio_toggle_state(call_toggle_aec_button, call_toggle_aec_icon, call_toggle_aec_dot,
                                     call_toggle_aec_label, aec_on);
            apply_audio_toggle_state(call_toggle_ns_button, call_toggle_ns_icon, call_toggle_ns_dot,
                                     call_toggle_ns_label, ns_on);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Paint one toggle: green dot + green tint + bright icon when ON,
     * gray dot + neutral tile + dimmed icon when OFF. State is never
     * shown by color alone.
     */
    static void apply_audio_toggle_state(View button, ImageView icon, View dot, TextView label, boolean on)
    {
        try
        {
            if (button != null)
            {
                button.setBackgroundResource(on ? R.drawable.call_audio_toggle_bg_on : R.drawable.call_audio_toggle_bg);
            }
            if (dot != null)
            {
                dot.setBackgroundResource(on ? R.drawable.call_audio_dot_on : R.drawable.call_audio_dot_off);
            }
            if (icon != null)
            {
                int icon_color = ContextCompat.getColor(icon.getContext(),
                                                        on ? R.color.call_text_primary : R.color.call_text_meta);
                icon.setColorFilter(icon_color);
            }
            if (label != null)
            {
                int label_color = ContextCompat.getColor(label.getContext(),
                                                         on ? R.color.call_text_primary : R.color.call_text_meta);
                label.setTextColor(label_color);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * AEC toggle: flips the native echo canceller, same hook the old
     * hidden AEC button used. It is a runtime audio setting, so it is not
     * written to the preferences.
     */
    static void toggle_aec_from_rail()
    {
        try
        {
            int current = get_aec_active();
            set_aec_active(1 - current);
        }
        catch (Throwable t)
        {
            t.printStackTrace();
        }
        update_audio_toggle_ui();
        schedule_volume_rail_hide();
    }

    /**
     * NS toggle: flips rnnoise and stores it in the same preference the
     * settings screen uses, so the choice survives restarts and is already
     * part of the full settings backup/restore.
     */
    static void toggle_ns_from_rail()
    {
        try
        {
            boolean ns_on = !MainActivity.PREF__rnnoise_active;
            MainActivity.PREF__rnnoise_active = ns_on;

            try
            {
                set_rnnoise_active(ns_on ? 1 : 0);
            }
            catch (Throwable t)
            {
                t.printStackTrace();
            }

            try
            {
                SharedPreferences audio_settings = PreferenceManager.getDefaultSharedPreferences(context_s);
                audio_settings.edit().putBoolean("rnnoise_active", ns_on).apply();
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
        update_audio_toggle_ui();
        schedule_volume_rail_hide();
    }

    static void schedule_volume_rail_hide()
    {
        try
        {
            if ((callactivity_handler_s == null) || (volume_rail_hide_runnable == null) || (!volume_rail_open))
            {
                return;
            }
            callactivity_handler_s.removeCallbacks(volume_rail_hide_runnable);
            callactivity_handler_s.postDelayed(volume_rail_hide_runnable, VOLUME_RAIL_TIMEOUT_MS);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static void set_volume_handle_visible(boolean visible)
    {
        try
        {
            if (call_volume_handle == null)
            {
                return;
            }
            if (visible)
            {
                position_volume_rail_for_preview();
                call_volume_handle.setVisibility(View.VISIBLE);
                call_volume_handle.setAlpha(VALUE_0_9F);
            }
            else
            {
                close_volume_rail();
                call_volume_handle.setVisibility(View.GONE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static void update_volume_percent_ui(int percent)
    {
        try
        {
            if (call_volume_percent == null)
            {
                return;
            }
            if (percent < 0)
            {
                percent = 0;
            }
            if (percent > VALUE_100)
            {
                percent = VALUE_100;
            }
            call_volume_percent.setText("" + percent + "%");

            // Only position the bubble while the rail is actually open.
            if (volume_rail_open)
            {
                position_volume_percent_bubble();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static void position_volume_percent_bubble()
    {
        try
        {
            if ((call_volume_percent == null) || (volume_slider_seekbar_01 == null))
            {
                return;
            }

            // Rail closed -> the bubble is invisible; nothing to position.
            // This is the guard that stops the busy-loop.
            if ((!volume_rail_open) || (box_right_volumeslider_01 == null) ||
                (box_right_volumeslider_01.getVisibility() != View.VISIBLE))
            {
                volume_bubble_retries = 0;
                return;
            }

            if ((volume_slider_seekbar_01.getHeight() <= 0) || (call_volume_percent.getHeight() <= 0) ||
                (call_volume_rail == null) || (call_volume_rail.getWidth() <= 0))
            {
                // Not laid out yet. Retry a bounded number of times with a REAL
                // delay; never re-post with 0 delay (that pegs the main thread).
                if (volume_bubble_retries < VALUE_20)
                {
                    volume_bubble_retries++;
                    call_volume_percent.postDelayed(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            position_volume_percent_bubble();
                        }
                    }, DELAY_MS_50);
                }
                return;
            }

            volume_bubble_retries = 0;
            final float center_x = (call_volume_rail.getWidth() - call_volume_percent.getWidth()) / 2f;
            call_volume_percent.setTranslationX(center_x);
            call_volume_percent.setTranslationY(-(call_volume_percent.getHeight() + dp(VALUE_6)));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static void position_volume_rail_for_preview()
    {
        try
        {
            if (box_right_volumeslider_01 == null)
            {
                return;
            }
            boolean preview_visible = false;
            if ((video_box_self_preview_01 != null) && (!Callstate.get().audio_call)
                    && (!self_preview_hidden_by_user)
                    && (video_box_self_preview_01.getVisibility() == View.VISIBLE))
            {
                preview_visible = true;
            }
            // The opened rail stays fairly close to the right edge and is
            // vertically centered; it must not be pushed into the horizontal
            // middle of the screen. The closed handle stays on the right edge.
            final int margin = dp(12);
            final ViewGroup.LayoutParams lp = box_right_volumeslider_01.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams)
            {
                ((ViewGroup.MarginLayoutParams) lp).rightMargin = margin;
                box_right_volumeslider_01.setLayoutParams(lp);
            }
            if (call_volume_handle != null)
            {
                final ViewGroup.LayoutParams hlp = call_volume_handle.getLayoutParams();
                if (hlp instanceof ViewGroup.MarginLayoutParams)
                {
                    ((ViewGroup.MarginLayoutParams) hlp).rightMargin = 0;
                    call_volume_handle.setLayoutParams(hlp);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    static boolean is_touch_inside_view(View view, MotionEvent event)
    {
        try
        {
            if ((view == null) || (view.getVisibility() != View.VISIBLE))
            {
                return false;
            }
            final int[] loc = new int[2];
            view.getLocationOnScreen(loc);
            final Rect rect = new Rect(loc[0], loc[1], loc[0] + view.getWidth(), loc[1] + view.getHeight());
            return rect.contains((int) event.getRawX(), (int) event.getRawY());
        }
        catch (Exception e)
        {
            return false;
        }
    }

    static int dp(float value)
    {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                                               Resources.getSystem().getDisplayMetrics());
    }

    static void set_audio_play_volume()
    {
        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
                    {
                        volume_slider_seekbar_01.setProgress(PREF__audio_play_volume_percent, true);
                    }
                    else
                    {
                        volume_slider_seekbar_01.setProgress(PREF__audio_play_volume_percent);
                    }
                }
                catch (Exception ee)
                {
                    ee.printStackTrace();
                }

                try
                {
                    set_audio_play_volume_percent(PREF__audio_play_volume_percent);
                }
                catch (Exception ee)
                {
                    ee.printStackTrace();
                }
                update_volume_percent_ui(PREF__audio_play_volume_percent);
            }
        };
        CallingActivity.callactivity_handler_s.post(myRunnable);
    }

    // actions to take when a call starts by:
    // a) accepting an incoming call
    // b) the other party accepting our call invitation
    static void on_call_started_actions()
    {
        set_min_and_max_video_bitrate();
        set_video_delay_ms();
        set_audio_play_volume();
        stop_ringtone();
        set_calling_audio_mode();

        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    CallingActivity.video_box_self_preview_01.setVisibility(
                            Callstate.get().audio_call ? View.GONE : View.VISIBLE);
                    apply_self_preview_visibility();
                    CallingActivity.update_quality_button_visibility();
                    CallingActivity.update_aspect_toggle_visibility();
                    CallingActivity.caller_avatar_view.setVisibility(
                            Callstate.get().audio_call ? View.VISIBLE : View.GONE);
                    set_call_action_visible(accept_button, false);
                    set_call_action_visible(camera_toggle_button, !Callstate.get().audio_call);
                    set_call_action_visible(mute_button, true);
                    update_quality_button();
                    update_mute_button();
                    update_camera_button();
                    update_call_subtitle();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

            }
        };
        CallingActivity.callactivity_handler_s.post(myRunnable);
    }

    // actions to take when a call ends by:
    // a) us ending the call
    // b) the other party ending the call
    static void on_call_ended_actions()
    {
        try
        {
            close_calling_activity();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // VIDEO SENDING - ENCODING -------------------------------------------------------
    // VIDEO SENDING - ENCODING -------------------------------------------------------
    // VIDEO SENDING - ENCODING -------------------------------------------------------
    // ------------ H264 EN-coder ------------
    // ------------ H264 EN-coder ------------
    // ------------ H264 EN-coder ------------

    /* Use this method to provide YUV420 buffers for encoding */
    static class h264_encoder_output_data
    {
        byte[] data;
        int data_len;
        byte[] sps_pps;
        long pts;
    }

    public static synchronized void feed_h264_encoder(final byte[] buf, int frame_width_px, int frame_height_px, long pts)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "feed_h264_encoder:buf.length=" + (buf != null ? buf.length : 0) + " frame_width_px=" + frame_width_px + " frame_height_px=" + frame_height_px + " pts=" + pts);
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP)
        {
/*
            int v_bitrate_bps = VIDEO_ENCODER_MAX_BITRATE_LOW * 1000;

            if (quality_slider_position == 2)
            {
                v_bitrate_bps = VIDEO_ENCODER_MAX_BITRATE_HIGH * 1000;
            }
            else if (quality_slider_position == 1)
            {
                v_bitrate_bps = VIDEO_ENCODER_MAX_BITRATE_MED * 1000;
            }

*/
            final int v_bitrate_bps = (int) Callstate.get().video_bitrate * 1000;

            reconfigure_h264_encoder(v_bitrate_bps, frame_width_px, frame_height_px);

            /* Find an unallocated input buffer to store food */
            try
            {
                final int inputBufferIndex = mEncoder.dequeueInputBuffer(
                        BUFFER_DEQUEUE_FEEDER_TIMEOUT_US); // This method will return immediately if timeoutUs == 0
                if (inputBufferIndex >= 0)
                {
                    int validLength = frame_width_px * frame_height_px * VALUE_3 / 2;
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "feed_h264_encoder:inputBufferIndex=" + inputBufferIndex + " queuing validLength=" + validLength + " buf.length=" + buf.length + " ptsUsec=" + computePresentationTime(pts));
                    }
                    /* Get input buffer and fill it with our input */
                    ByteBuffer inputBuffer = mEncoder.getInputBuffer(inputBufferIndex);
                    inputBuffer.clear();
                    inputBuffer.put(buf, 0, validLength);
                    /* Enqueue buffer */
                    // Log.d(TAG, "feed_h264_encoder:Enqueued input index: " + inputBufferIndex);

                    final long ptsUsec = computePresentationTime(pts);
                    mEncoder.queueInputBuffer(inputBufferIndex, 0, validLength, ptsUsec, 0);
                }
                else
                {
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "feed_h264_encoder:inputBufferIndex < 0 (no free buffer)");
                    }
                }
            }
            catch (Exception e)
            {
                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "feed_h264_encoder:Get free buffer failed exception=" + e.getMessage());
                }
                Log.d(TAG, "feed_h264_encoder:Get free buffer failed");
            }
        }
        else
        {
            // TODO: do something here?
        }
    }

    public static synchronized h264_encoder_output_data fetch_from_h264_encoder()
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "fetch_from_h264_encoder:start mEncoder=" + (mEncoder != null));
        }
        h264_encoder_output_data ret = new h264_encoder_output_data();
        ret.data = null;
        ret.data_len = 0;
        ret.sps_pps = null;

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP)
        {
            final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int encoderStatus = MediaCodec.INFO_TRY_AGAIN_LATER;

            try
            {
                if (mEncoder == null)
                {
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "fetch_from_h264_encoder:mEncoder is null, returning empty");
                    }
                    return ret;
                }
                encoderStatus = mEncoder.dequeueOutputBuffer(info,
                                                             BUFFER_DEQUEUE_TIMEOUT_US); // Dequeue an output buffer, block at most "timeoutUs" microseconds.
            }
            catch (Exception e)
            {
                // e.printStackTrace();
                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "fetch_from_h264_encoder:exception=" + e.getMessage());
                }
                return ret;
            }

            if (encoderStatus == MediaCodec.INFO_TRY_AGAIN_LATER)
            {
                // no output available yet
                // Log.d(TAG, "fetch_from_h264_encoder:no output from encoder available");
                return ret;
            }
            else if (encoderStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)
            {
                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "fetch_from_h264_encoder:INFO_OUTPUT_FORMAT_CHANGED");
                }
                // not expected for an encoder
                // Log.d(TAG, "fetch_from_h264_encoder:old_format: " + video_encoder_format);
                final MediaFormat newFormat = mEncoder.getOutputFormat();
                // Log.d(TAG, "fetch_from_h264_encoder:new_format: " + newFormat);
                //**//ByteBuffer csd0 = newFormat.getByteBuffer("csd-0");
                //**//ByteBuffer csd1 = newFormat.getByteBuffer("csd-1");
                // System.out.println("fetch_from_h264_encoder:csd-0:len=" + csd0.limit());
                // System.out.println("fetch_from_h264_encoder:csd-1:len=" + csd1.limit());

                video_encoder_format = newFormat;

                return ret;
            }
            else if (encoderStatus < 0)
            {
                // Log.d(TAG,
                //      "fetch_from_h264_encoder:unexpected result from encoder.dequeueOutputBuffer: " + encoderStatus);
                return ret;
            }
            else // encoderStatus >= 0
            {
                /* Compressed frame is ready! */
                final ByteBuffer compressed = mEncoder.getOutputBuffer(encoderStatus);
                if (compressed == null)
                {
                    // Log.d(TAG, "fetch_from_h264_encoder:encoderOutputBuffer " + encoderStatus + " was null");
                    return ret;
                }
                else
                {
                    // Log.d(TAG, "fetch_from_h264_encoder:Dequeue output index: " + encoderStatus);
                    // It's usually necessary to adjust the ByteBuffer values to match BufferInfo.
                    compressed.position(info.offset);
                    compressed.limit(info.offset + info.size);
                    /* Copy to byte array for further processing */
                    ret.data_len = compressed.remaining();

                    if (arr_h264_enc == null)
                    {
                        arr_h264_enc = new byte[ret.data_len];
                    }
                    else if (arr_h264_enc.length < ret.data_len)
                    {
                        arr_h264_enc = new byte[ret.data_len];
                    }
                    compressed.get(arr_h264_enc, 0, ret.data_len);
                    compressed.position(info.offset);

                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0)
                    {
                        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                        {
                            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "fetch_from_h264_encoder:got BUFFER_FLAG_CODEC_CONFIG (SPS/PPS) len=" + ret.data_len);
                        }
                        // Codec config info.  Only expected on first packet.  One way to
                        // handle this is to manually stuff the data into the MediaFormat
                        // and pass that to configure().  We do that here to exercise the API.
                        //**// MediaFormat video_encoder_format = MediaFormat.createVideoFormat(MIME_TYPE, mWidth, mHeight);
                        //**// video_encoder_format.setByteBuffer("csd-0", compressed);
                        //
                        // --> "csd-0" or SPS/PPS data
                        //
                        ret.sps_pps = arr_h264_enc;
                        //System.out.println(
                        //        "fetch_from_h264_encoder:SPS_PPS:len=" + arr.length + " data=" + arr.toString());
                    }
                    else
                    {
                        // Get a decoder input buffer, blocking until it's available.
                    }

                    /* Release MediaCodec buffer */
                    mEncoder.releaseOutputBuffer(encoderStatus, false);
                    ret.data = arr_h264_enc;
                    ret.pts = (info.presentationTimeUs / VALUE_1000);
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "fetch_from_h264_encoder:returning data_len=" + ret.data_len + " has_sps_pps=" + (ret.sps_pps != null) + " pts=" + ret.pts + " flags=" + info.flags);
                    }
                    return ret;
                }
            }
        }
        else
        {
            // TODO: do something here?
        }

        return ret;
    }

    /**
     * Generates the presentation time for frame N, in microseconds.
     */
    private static long computePresentationTime(long ts)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "computePresentationTime:ts=" + ts + " returning=" + ((System.currentTimeMillis() * VALUE_1000) + VALUE_10));
        }
        return (System.currentTimeMillis() * VALUE_1000) + VALUE_10;
    }

    static void reconfigure_h264_encoder(int bitrate_bits_per_second, int width, int height)
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "reconfigure_h264_encoder:bitrate=" + bitrate_bits_per_second + " width=" + width + " height=" + height + " video_encoder_width=" + video_encoder_width + " video_encoder_height=" + video_encoder_height + " v_bitrate_bits_per_second=" + v_bitrate_bits_per_second);
        }
        if ((video_encoder_width == width) && (video_encoder_height == height) &&
            (v_bitrate_bits_per_second != bitrate_bits_per_second))
        {
            try
            {
                // change encoder bitrate only every x seconds max.
                if ((encode_last_v_bitrate_change + VALUE_1000) < System.currentTimeMillis())
                {
                    encode_last_v_bitrate_change = System.currentTimeMillis();
                    v_bitrate_bits_per_second = bitrate_bits_per_second;
                    if (bitrate_bits_per_second >= VALUE_150)
                    {
                        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                        {
                            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "reconfigure_h264_encoder:changing bitrate only to " + v_bitrate_bits_per_second);
                        }
                        Bundle bitrate_new = new Bundle();
                        video_encoder_format.setInteger(MediaFormat.KEY_BIT_RATE, v_bitrate_bits_per_second);
                        bitrate_new.putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, v_bitrate_bits_per_second);
                        mEncoder.setParameters(bitrate_new);
                    }
                }
                else
                {
                    if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                    {
                        Log.i(DEBUG_VIDEO_CAPTURE_TAG, "reconfigure_h264_encoder:skipping bitrate change (too soon)");
                    }
                }
            }
            catch (Exception e)
            {
                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "reconfigure_h264_encoder:exception changing bitrate=" + e.getMessage());
                }
            }
        }
        else
        {
            if ((video_encoder_width != width) || (video_encoder_height != height) ||
                (v_bitrate_bits_per_second != bitrate_bits_per_second))
            {
                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "reconfigure_h264_encoder:recreating encoder with w=" + width + " h=" + height + " bitrate=" + bitrate_bits_per_second);
                }
                releaseEncoder();
                video_encoder_width = width;
                video_encoder_height = height;
                v_bitrate_bits_per_second = bitrate_bits_per_second;
                // Log.d(TAG, "reconfigure_h264_encoder:vbrate: " + v_bitrate_bits_per_second);
                prepareEncoder();
            }
            else
            {
                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "reconfigure_h264_encoder:no change needed");
                }
            }
        }
    }

    /**
     * Configures the H264 encoder
     */
    static synchronized void prepareEncoder()
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "prepareEncoder:video_encoder_width=" + video_encoder_width + " video_encoder_height=" + video_encoder_height + " v_bitrate_bits_per_second=" + v_bitrate_bits_per_second);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2)
        {

            /**
             {
             mime=video/avc,
             width=480,
             height=640,
             bitrate=120000,
             max-bitrate=120000,
             frame-rate=25,
             opaque_handle=0,
             csd-0=java.nio.HeapByteBuffer[pos=0 lim=13 cap=13]
             csd-1=java.nio.HeapByteBuffer[pos=0 lim=8 cap=8],
             vendor.rtc-ext-enc-base-layer-pid=0,
             vendor.rtc-ext-enc-bitrate-mode=120000,
             vendor.rtc-ext-enc-caps-ltr.max-count=4,
             vendor.rtc-ext-enc-caps-preprocess.max-downscale-factor=0,
             vendor.rtc-ext-enc-caps-preprocess.rotation=0,
             vendor.rtc-ext-enc-caps-temporal-layers.max-b-count=6,
             vendor.rtc-ext-enc-caps-temporal-layers.max-p-count=7,
             vendor.rtc-ext-enc-caps-vt-driver-version.number=180315
             vendor.rtc-ext-enc-custom-profile-level.level=1,
             vendor.rtc-ext-enc-custom-profile-level.profile=1,
             vendor.rtc-ext-enc-low-latency.enable=0,
             vendor.rtc-ext-enc-ltr-count.num-ltr-frames=0,
             vendor.rtc-ext-enc-sar.height=0,
             vendor.rtc-ext-enc-sar.width=0,
             vendor.rtc-ext-enc-slice.spacing=0,
             vendor.sec-ext-enc-qp-range.B-maxQP=50,
             vendor.sec-ext-enc-qp-range.B-minQP=5,
             vendor.sec-ext-enc-qp-range.I-maxQP=50,
             vendor.sec-ext-enc-qp-range.I-minQP=5,
             vendor.sec-ext-enc-qp-range.P-maxQP=50,
             vendor.sec-ext-enc-qp-range.P-minQP=5,
             }
             *
             */

            mBufferInfo = new MediaCodec.BufferInfo();
            Log.d(TAG, "prepareEncoder:before:w,h:" + video_encoder_width + "," + video_encoder_height);
            video_encoder_format = MediaFormat.createVideoFormat(MIME_TYPE, video_encoder_width, video_encoder_height);
            Log.d(TAG, "prepareEncoder:after:w,h:" + video_encoder_width + "," + video_encoder_height);

            try
            {
                mEncoder = MediaCodec.createEncoderByType(MIME_TYPE);
                Log.d(TAG, "prepareEncoder:SUCCESS: " + mEncoder.getCodecInfo());
            }
            catch (IOException e)
            {
                e.printStackTrace();
                Log.d(TAG, "prepareEncoder:EE1: " + e.getMessage());
            }

            // video_encoder_format.setInteger(MediaFormat.KEY_COLOR_STANDARD, COLOR_STANDARD_BT601_PAL);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            {
                video_encoder_format.setInteger(MediaFormat.KEY_PRIORITY, 0); // 0: realtime priority
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            {
                //++//video_encoder_format.setInteger(MediaFormat.KEY_OPERATING_RATE, 25);
            }
            // -----------------------------------------------------------------------------
            // HINT: https://stackoverflow.com/questions/21284874/illegal-state-exception-when-calling-mediacodec-configure
            video_encoder_format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 0);
            //
            // -----------------------------------------------------------------------------

            // -- vendor extensions --
            // video_encoder_format.setInteger("vendor.rtc-ext-enc-low-latency.enable",1);
            // video_encoder_format.setInteger("vendor.rtc-ext-enc-caps-temporal-layers.max-b-count",1);
            // video_encoder_format.setInteger("vendor.rtc-ext-enc-caps-temporal-layers.max-p-count",1);
            // -- vendor extensions --

            video_encoder_format.setInteger(MediaFormat.KEY_BIT_RATE, v_bitrate_bits_per_second);

            //            video_encoder_format.setInteger(MediaFormat.KEY_BITRATE_MODE,
            //                                            MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR);

            video_encoder_format.setInteger(MediaFormat.KEY_FRAME_RATE, FRAME_RATE);
            video_encoder_format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, IFRAME_INTERVAL_START);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
            {
                if (PREF__h264_encoder_use_intra_refresh)
                {
                    video_encoder_format.setInteger(MediaFormat.KEY_INTRA_REFRESH_PERIOD, VALUE_5);
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            {
                video_encoder_format.setInteger(MediaFormat.KEY_LATENCY, 1);
            }

            Log.d(TAG, "prepareEncoder:video_encoder_format: " + video_encoder_format);


            MediaCodecInfo.CodecCapabilities capabilities = mEncoder.getCodecInfo().getCapabilitiesForType(MIME_TYPE);
            int selectedColorFormat = 0;

            for (int i = 0; i < capabilities.colorFormats.length && selectedColorFormat == 0; i++)
            {
                int format = capabilities.colorFormats[i];
                switch (format)
                {
                    case MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar:
                        selectedColorFormat = format;
                        Log.i(TAG, "prepareEncoder:1a:using format [" + i + "] " + format);
                        break;
                    default:
                        Log.i(TAG, "prepareEncoder:1a:Unsupported color format [" + i + "] " + format);
                        break;
                }
            }

            for (int i = 0; i < capabilities.colorFormats.length && selectedColorFormat == 0; i++)
            {
                int format = capabilities.colorFormats[i];
                switch (format)
                {
                    case MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible:
                        selectedColorFormat = format;
                        Log.i(TAG, "prepareEncoder:1b:using format [" + i + "] " + format);
                        break;
                    default:
                        Log.i(TAG, "prepareEncoder:1b:Unsupported color format [" + i + "] " + format);
                        break;
                }
            }

            for (int i = 0; i < capabilities.colorFormats.length && selectedColorFormat == 0; i++)
            {
                int format = capabilities.colorFormats[i];
                switch (format)
                {
                    case MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar:
                    case MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420PackedPlanar:
                    case MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420PackedSemiPlanar:
                    case MediaCodecInfo.CodecCapabilities.COLOR_TI_FormatYUV420PackedSemiPlanar:
                    case MediaCodecInfo.CodecCapabilities.COLOR_QCOM_FormatYUV420SemiPlanar:
                        selectedColorFormat = format;
                        Log.i(TAG, "prepareEncoder:2:using format [" + i + "] " + format);
                        break;
                    default:
                        Log.i(TAG, "prepareEncoder:2:Unsupported color format [" + i + "] " + format);
                        break;
                }
            }

            if (selectedColorFormat != 0)
            {
                video_encoder_format.setInteger(MediaFormat.KEY_COLOR_FORMAT, selectedColorFormat);

            }
            else
            {
                video_encoder_format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                                                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            }

            // *************** //
            // *************** //
            // *************** //
            // *** // video_encoder_format.setInteger(MediaFormat.KEY_ROTATION, 90);
            // *************** //
            // *************** //
            // *************** //


            Log.i(TAG, "prepareEncoder:mEncoder.getName=" + mEncoder.getName());

            mEncoder.configure(video_encoder_format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            mEncoder.start();
            if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
            {
                Log.i(DEBUG_VIDEO_CAPTURE_TAG, "prepareEncoder:mEncoder.configure and start done selectedColorFormat=" + selectedColorFormat);
            }

        }
    }

    /**
     * Extracts all pending data from the encoder.
     */
    private static void drainEncoder()
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "drainEncoder:start mEncoder=" + (mEncoder != null));
        }
        final int TIMEOUT_USEC = 0;
        Log.d(TAG, "drainEncoder:start");

        ByteBuffer[] encoderOutputBuffers = mEncoder.getOutputBuffers();
        while (true)
        {
            int encoderStatus = MediaCodec.INFO_TRY_AGAIN_LATER;

            try
            {
                encoderStatus = mEncoder.dequeueOutputBuffer(mBufferInfo, TIMEOUT_USEC);
            }
            catch (IllegalStateException e)
            {
                Log.d(TAG, "drainEncoder:dequeueOutputBuffer:EE:" + e.getMessage());
            }

            if (encoderStatus == MediaCodec.INFO_TRY_AGAIN_LATER)
            {
                break;      // out of while
            }
            else if (encoderStatus == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED)
            {
                // not expected for an encoder
                encoderOutputBuffers = mEncoder.getOutputBuffers();
            }
            else if (encoderStatus == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED)
            {
                // should happen before receiving buffers, and should only happen once
                MediaFormat newFormat = mEncoder.getOutputFormat();
                Log.d(TAG, "drainEncoder:encoder output video_encoder_format changed: " + newFormat);
            }
            else if (encoderStatus < 0)
            {
                Log.w(TAG, "drainEncoder:unexpected result from encoder.dequeueOutputBuffer: " + encoderStatus);
                // let's ignore it
            }
            else
            {
                ByteBuffer encodedData = encoderOutputBuffers[encoderStatus];
                if (encodedData == null)
                {
                    throw new RuntimeException("drainEncoder:encoderOutputBuffer " + encoderStatus + " was null");
                }

                if ((mBufferInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0)
                {
                    // The codec config data was pulled out and fed to the muxer when we got
                    // the INFO_OUTPUT_FORMAT_CHANGED status.  Ignore it.
                    Log.d(TAG, "drainEncoder:ignoring BUFFER_FLAG_CODEC_CONFIG");
                    mBufferInfo.size = 0;
                }

                if (mBufferInfo.size != 0)
                {
                    // adjust the ByteBuffer values to match BufferInfo (not needed?)
                    encodedData.position(mBufferInfo.offset);
                    encodedData.limit(mBufferInfo.offset + mBufferInfo.size);
                    Log.d(TAG, "sent " + mBufferInfo.size + " bytes to muxer");
                }

                mEncoder.releaseOutputBuffer(encoderStatus, false);

                if ((mBufferInfo.flags & BUFFER_FLAG_END_OF_STREAM) != 0)
                {
                    Log.w(TAG, "drainEncoder:reached end of stream unexpectedly");
                    break;      // out of while
                }
            }
        }
    }

    /**
     * Releases encoder resources.  May be called after partial / failed initialization.
     */
    private static synchronized void releaseEncoder()
    {
        if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
        {
            Log.i(DEBUG_VIDEO_CAPTURE_TAG, "releaseEncoder:start mEncoder=" + (mEncoder != null));
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2)
        {
            Log.d(TAG, "releaseEncoder:start ...");
            if (mEncoder != null)
            {
                try
                {
                    drainEncoder();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                try
                {
                    mEncoder.stop();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                try
                {
                    mEncoder.release();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                mEncoder = null;
                Log.d(TAG, "releaseEncoder:SUCCESS");
                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "releaseEncoder:SUCCESS");
                }
            }
            else
            {
                Log.d(TAG, "releaseEncoder:already released");
                if (MainActivity.DEBUG_VIDEO_CAPTURE_SEND)
                {
                    Log.i(DEBUG_VIDEO_CAPTURE_TAG, "releaseEncoder:already released");
                }
            }
        }
    }

    // ------------ H264 EN-coder ------------
    // ------------ H264 EN-coder ------------
    // ------------ H264 EN-coder ------------
    // VIDEO SENDING - ENCODING -------------------------------------------------------
    // VIDEO SENDING - ENCODING -------------------------------------------------------
    // VIDEO SENDING - ENCODING -------------------------------------------------------

    static void stop_ringtone()
    {
        try
        {
            if (mMediaPlayer != null)
            {
                mMediaPlayer.stop();
            }
        }
        catch (Exception e)
        {
            // e.printStackTrace();
        }

        try
        {
            if (mMediaPlayer != null)
            {
                mMediaPlayer.release();
            }
        }
        catch (Exception e)
        {
            // e.printStackTrace();
        }
        mMediaPlayer = null;
    }

    void start_ringtone()
    {
        try
        {
            Uri ringtone_uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            mMediaPlayer = new MediaPlayer();
            mMediaPlayer.setDataSource(getApplicationContext(), ringtone_uri);
            final AudioManager audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (audioManager.getStreamVolume(AudioManager.STREAM_RING) != 0)
            {
                mMediaPlayer.setAudioStreamType(AudioManager.STREAM_RING);
                mMediaPlayer.setLooping(true);

                // prepareAsync() loads the ringtone on a background thread so
                // the main (UI) thread is not blocked. When it is ready, the
                // listener below starts playback.
                final MediaPlayer player = mMediaPlayer;
                player.setOnPreparedListener(new MediaPlayer.OnPreparedListener()
                {
                    @Override
                    public void onPrepared(MediaPlayer mp)
                    {
                        try
                        {
                            // Only start if this is still the active ringtone
                            // player. The call may have been answered or
                            // declined while we were preparing.
                            if (mMediaPlayer == mp)
                            {
                                mp.start();
                            }
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }
                });

                try
                {
                    player.prepareAsync();
                }
                catch (Exception e1)
                {
                    e1.printStackTrace();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
