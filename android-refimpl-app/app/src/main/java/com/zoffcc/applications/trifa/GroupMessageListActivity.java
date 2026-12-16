/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2022 Zoff <zoff@zoff.cc>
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

import android.os.SystemClock;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.drawable.Drawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Process;
import android.provider.DocumentsContract;
import android.util.Log;
import android.util.Size;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.github.piasy.rxandroidaudio.AudioRecorder;
import com.google.speech.levelmeter.BarLevelDrawable;
import com.mikepenz.fontawesome_typeface_library.FontAwesome;
import com.mikepenz.google_material_typeface_library.GoogleMaterial;
import com.mikepenz.iconics.IconicsDrawable;
import com.mikepenz.materialdrawer.AccountHeader;
import com.mikepenz.materialdrawer.AccountHeaderBuilder;
import com.mikepenz.materialdrawer.Drawer;
import com.mikepenz.materialdrawer.DrawerBuilder;
import com.mikepenz.materialdrawer.holder.BadgeStyle;
import com.mikepenz.materialdrawer.model.ProfileDrawerItem;
import com.mikepenz.materialdrawer.model.interfaces.IDrawerItem;
import com.mikepenz.materialdrawer.model.interfaces.IProfile;
import com.vanniktech.emoji.EmojiPopup;
import com.vanniktech.emoji.listeners.OnEmojiBackspaceClickListener;
import com.vanniktech.emoji.listeners.OnEmojiPopupDismissListener;
import com.vanniktech.emoji.listeners.OnEmojiPopupShownListener;
import com.vanniktech.emoji.listeners.OnSoftKeyboardCloseListener;
import com.vanniktech.emoji.listeners.OnSoftKeyboardOpenListener;
import com.zoffcc.applications.nativeaudio.NativeAudio;
import com.zoffcc.applications.sorm.GroupMessage;
import com.zoffcc.applications.sorm.GroupPeerDB;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import androidx.annotation.Px;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ActionMode;
import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.documentfile.provider.DocumentFile;

import static com.zoffcc.applications.nativeaudio.NativeAudio.get_vu_in;
import static com.zoffcc.applications.nativeaudio.NativeAudio.get_vu_out;
import static com.zoffcc.applications.nativeaudio.NativeAudio.na_set_audio_play_volume_percent;
import static com.zoffcc.applications.trifa.AudioReceiver.channels_;
import static com.zoffcc.applications.trifa.AudioReceiver.sampling_rate_;
import static com.zoffcc.applications.trifa.CallingActivity.audio_thread;
import static com.zoffcc.applications.trifa.CallingActivity.initializeScreenshotSecurity;
import static com.zoffcc.applications.trifa.CameraWrapper.YUV420rotate90;
import static com.zoffcc.applications.trifa.GroupMessageListFragment.group_search_messages_text;
import static com.zoffcc.applications.trifa.HelperFiletransfer.copy_outgoing_file_to_sdcard_dir;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperGeneric.bytebuffer_to_hexstring;
import static com.zoffcc.applications.trifa.HelperGeneric.display_toast;
import static com.zoffcc.applications.trifa.HelperGeneric.do_fade_anim_on_fab;
import static com.zoffcc.applications.trifa.HelperGeneric.fourbytes_of_long_to_hex;
import static com.zoffcc.applications.trifa.HelperGeneric.get_uniq_tmp_filename;
import static com.zoffcc.applications.trifa.HelperGeneric.seconds_time_format_or_empty;
import static com.zoffcc.applications.trifa.HelperGeneric.set_calling_audio_mode;
import static com.zoffcc.applications.trifa.HelperGeneric.update_savedata_file_wrapper;
import static com.zoffcc.applications.trifa.HelperGroup.get_group_peernum_from_peer_pubkey;
import static com.zoffcc.applications.trifa.HelperGroup.insert_into_group_message_db;
import static com.zoffcc.applications.trifa.HelperGroup.is_group_active;
import static com.zoffcc.applications.trifa.HelperGroup.is_group_we_left;
import static com.zoffcc.applications.trifa.HelperGroup.ngc_get_index_video_incoming_peer_list;
import static com.zoffcc.applications.trifa.HelperGroup.ngc_purge_video_incoming_peer_list;
import static com.zoffcc.applications.trifa.HelperGroup.ngc_set_video_call_icon;
import static com.zoffcc.applications.trifa.HelperGroup.ngc_set_video_info_text;
import static com.zoffcc.applications.trifa.HelperGroup.ngc_update_video_incoming_peer_list;
import static com.zoffcc.applications.trifa.HelperGroup.ngc_update_video_incoming_peer_list_ts;
import static com.zoffcc.applications.trifa.HelperGroup.send_group_image;
import static com.zoffcc.applications.trifa.HelperGroup.shrink_image_file;
import static com.zoffcc.applications.trifa.HelperGroup.tox_group_by_groupid__wrapper;
import static com.zoffcc.applications.trifa.HelperGroup.tox_group_peer_get_name__wrapper;
import static com.zoffcc.applications.trifa.HelperGroup.tox_group_peer_get_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperMsgNotification.change_msg_notification;
import static com.zoffcc.applications.trifa.MainActivity.PREF__X_battery_saving_mode;
import static com.zoffcc.applications.trifa.MainActivity.PREF__X_persistent_peerlist;
import static com.zoffcc.applications.trifa.MainActivity.PREF__audio_play_volume_percent;
import static com.zoffcc.applications.trifa.MainActivity.PREF__messageview_paging;
import static com.zoffcc.applications.trifa.MainActivity.PREF__ngc_video_bitrate;
import static com.zoffcc.applications.trifa.MainActivity.PREF__ngc_video_frame_delta_ms;
import static com.zoffcc.applications.trifa.MainActivity.PREF__ngc_video_max_quantizer;
import static com.zoffcc.applications.trifa.MainActivity.PREF__use_incognito_keyboard;
import static com.zoffcc.applications.trifa.MainActivity.PREF__window_security;
import static com.zoffcc.applications.trifa.MainActivity.SD_CARD_TMP_DIR;
import static com.zoffcc.applications.trifa.MainActivity.SelectFriendSingleActivity_ID;
import static com.zoffcc.applications.trifa.MainActivity.android_tox_callback_group_mid_peer_list_changed_cb;
import static com.zoffcc.applications.trifa.MainActivity.audio_out_buffer_mult;
import static com.zoffcc.applications.trifa.MainActivity.context_s;
import static com.zoffcc.applications.trifa.MainActivity.convertYUVtoRGB_native;
import static com.zoffcc.applications.trifa.MainActivity.lookup_peer_listnum_pubkey;
import static com.zoffcc.applications.trifa.MainActivity.main_handler_s;
import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages;
import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages_incoming_file;
import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages_text_only;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_get_name;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_get_peerlist;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_invite_friend;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_is_connected;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_mid_offline_count;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_mid_online_count;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_offline_peer_count;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_count;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_connection_status;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_name;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_public_key;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_role;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_savedpeer_get_public_key;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_self_get_peer_id;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_self_get_public_key;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_self_get_role;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_send_custom_packet;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_send_message;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_send_private_message_by_peerpubkey;
import static com.zoffcc.applications.trifa.MainActivity.tox_max_message_length;
import static com.zoffcc.applications.trifa.MainActivity.toxav_ngc_audio_decode;
import static com.zoffcc.applications.trifa.MainActivity.toxav_ngc_audio_encode;
import static com.zoffcc.applications.trifa.MainActivity.toxav_ngc_video_decode;
import static com.zoffcc.applications.trifa.MainActivity.toxav_ngc_video_encode;
import static com.zoffcc.applications.trifa.TRIFAGlobals.FT_OUTGOING_FILESIZE_BYTE_USE_STORAGE_FRAMEWORK;
import static com.zoffcc.applications.trifa.TRIFAGlobals.FT_OUTGOING_FILESIZE_NGC_MAX_TOTAL;
import static com.zoffcc.applications.trifa.TRIFAGlobals.HIGHER_NGC_VIDEO_BITRATE;
import static com.zoffcc.applications.trifa.TRIFAGlobals.HIGHER_NGC_VIDEO_QUANTIZER;
import static com.zoffcc.applications.trifa.TRIFAGlobals.INTERVAL_UPDATE_NGC_GROUP_ALL_USERS_MS;
import static com.zoffcc.applications.trifa.TRIFAGlobals.LOWER_NGC_VIDEO_BITRATE;
import static com.zoffcc.applications.trifa.TRIFAGlobals.LOWER_NGC_VIDEO_QUANTIZER;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MAX_NGC_AUDIO_RECORDING_MSG_SECONDS;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NGC_AUDIO_PCM_BUFFER_BYTES;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NGC_AUDIO_PCM_BUFFER_SAMPLES;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NGC_NEW_PEERS_TIMEDELTA_IN_MS;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_EDIT_ACTION.NOTIFICATION_EDIT_ACTION_REMOVE;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TEXT_QUOTE_STRING_1;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TEXT_QUOTE_STRING_2;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_TYPE_TEXT;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_last_activity_for_battery_savings_reason;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_last_activity_for_battery_savings_ts;
import static com.zoffcc.applications.trifa.ToxVars.GC_MAX_SAVED_PEERS;
import static com.zoffcc.applications.trifa.ToxVars.MAX_GC_PACKET_CHUNK_SIZE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_HASH_LENGTH;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MAX_NGC_FILESIZE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MAX_NGC_VIDEO_AND_HEADER_SIZE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_PUBLIC_KEY_SIZE;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;
import static com.zoffcc.applications.trifa.TrifaToxService.wakeup_tox_thread;

public class GroupMessageListActivity extends AppCompatActivity
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_3 = 3;
    private static final int VALUE_5 = 5;
    private static final int VALUE_480 = 480;
    private static final int VALUE_640 = 640;
    private static final int VALUE_7 = 7;
    private static final int VALUE_1000 = 1000;
    private static final int VALUE_80 = 80;
    private static final float VALUE_19F = 19f;
    private static final int VALUE_4 = 4;
    private static final int VALUE_6 = 6;
    private static final int VALUE_100 = 100;
    private static final int SLEEP_MS_2000 = 2000;
    private static final int VALUE_10 = 10;
    private static final int VALUE_40000 = 40000;
    private static final int VALUE_32 = 32;
    private static final int VALUE_11 = 11;
    private static final int VALUE_14 = 14;
    private static final int VALUE_12 = 12;
    private static final int VALUE_13 = 13;
    private static final int VALUE_8 = 8;
    private static final int VALUE_50 = 50;
    private static final int VALUE_0X66 = 0x66;
    private static final int VALUE_0X77 = 0x77;
    private static final int VALUE_0X88 = 0x88;
    private static final int VALUE_0X11 = 0x11;
    private static final int VALUE_0X34 = 0x34;
    private static final int VALUE_0X35 = 0x35;
    private static final int VALUE_0X21 = 0x21;
    private static final int SLEEP_MS_120 = 120;
    private static final int VALUE_0X31 = 0x31;
    private static final int VALUE_48 = 48;
    private static final int SLEEP_MS_60 = 60;
    private static final int VALUE_48000 = 48000;
    private static final float VALUE_1000_0F = 1000.0f;
    private static final float VALUE_0_9F = 0.9f;
    private static final float VALUE_90_0F = 90.0f;
    private static final float VALUE_140_0F = 140.0f;

    // C: debounce search input so we don't run a full query + rebuild on every keystroke
    private static final long SEARCH_DEBOUNCE_MS = 250;
    private final android.os.Handler search_debounce_handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable search_debounce_runnable = null;

    private static final String TAG = "trifa.GrpMsgLstActivity";
    static String group_id = "-1";

    // ---- chat tabs (All / Media / Files / Voice), like in the friend chat ----
    ChatTabs chat_tabs = null;
    ChatTabPanel chat_tab_panel = null;
    Runnable list_loaded_hook = null;
    /** Online and offline peer counts, for the heading of the participants list. */
    long participants_online = 0;
    long participants_offline = 0;
    View chat_search_counter = null;
    TextView chat_search_counter_text = null;
    /** Number of search hits and the hit the user is looking at (1 based). */
    int search_hit_count = 0;
    int search_hit_index = 0;
    /** Offset from the top of the list when a search hit is scrolled into view, in dp. */
    private static final int SEARCH_HIT_OFFSET_DP = 80;
    final java.util.concurrent.atomic.AtomicInteger tab_counts_generation =
            new java.util.concurrent.atomic.AtomicInteger(0);
    String group_id_prev = "-1";

    // Concept A: recipient for a private message sent from the NGC composer.
    // null = normal group send. Set by the private peer picker and kept
    // across sends (private conversation); cleared by the banner X or when
    // leaving the chat.
    String private_target_pubkey = null;
    String private_target_name = null;
    // refresh hook for the composer styling (set by ChatUI.setupComposer)
    Runnable composer_update = null;
    //
    static com.vanniktech.emoji.EmojiEditText ml_new_group_message = null;
    EmojiPopup emojiPopup = null;
    ImageView insert_emoji = null;
    TextView ml_maintext = null;
    ViewGroup rootView = null;
    //
    private static Thread NGC_Group_video_check_incoming_thread = null;
    private static boolean NGC_Group_video_check_incoming_thread_running = false;
    static Thread NGC_Group_video_play_thread = null;
    static Thread NGC_Group_audio_record_thread = null;
    private static boolean NGC_Group_video_play_thread_running = false;
    private static boolean NGC_Group_audio_record_thread_running = false;
    static Map<String, Long> lookup_ngc_incoming_video_peer_list = new HashMap<String, Long>();
    static int ngc_incoming_video_peer_toggle_current_index = 0;
    static int flush_decoder = 0;
    static long last_video_seq_num = -1;
    static BarLevelDrawable ngc_audio_bar_in_v = null;
    static BarLevelDrawable ngc_audio_bar_out_v = null;
    //
    static GroupGroupAudioService ngc_group_audio_service = null;
    public static String ngc_channelId = "";
    static NotificationChannel ngc_notification_channel_group_audio_play_service = null;
    static NotificationManager ngc_nmn3 = null;
    static BlockingQueue<byte[]> ngc_audio_in_queue = new LinkedBlockingQueue<byte[]>(VALUE_3 * VALUE_5);
    static BlockingQueue<byte[]> ngc_audio_out_queue = new LinkedBlockingQueue<byte[]>(VALUE_3 * VALUE_5);
    //
    ImageView ml_icon = null;
    ImageView ml_status_icon = null;
    static View ngc_video_view_container = null;
    static CustomVideoImageView ngc_video_view = null;
    static CustomVideoImageView ngc_video_own_view = null;
    ImageButton ngc_camera_toggle_button = null;
    ImageButton ngc_camera_next_button = null;
    ImageButton ngc_video_quality_toggle_button = null;
    ImageButton ngc_mute_button = null;
    ImageButton ngc_video_off_button = null;
    static TextView ngc_camera_info_text = null;
    static final int NGC_FRONT_CAMERA_USED = 1;
    static final int NGC_BACK_CAMERA_USED = 2;
    static int ngc_active_camera_type = NGC_BACK_CAMERA_USED;
    static boolean ngc_audio_mute = true;
    static boolean ngc_video_off = true;
    static final int NGC_VIDEO_ICON_STATE_INACTIVE = 0;
    static final int NGC_VIDEO_ICON_STATE_INCOMING = 1;
    static final int NGC_VIDEO_ICON_STATE_ACTIVE = 2;
    ImageButton ml_phone_icon = null;
    ImageButton ml_button_01 = null;
    ImageButton ml_button_recaudio = null;
    ImageButton audio_rec_popup_button = null;
    ImageButton group_gallery_btn = null;
    static TextView audio_rec_popup_time = null;
    static ViewGroup audio_rec_popup_container = null;
    static boolean ml_is_recording = false;
    static boolean ml_is_rec_ok = false;
    static ImageButton ml_video_icon = null;
    static boolean sending_video_to_group = false;
    static String ngc_video_showing_video_from_peer_pubkey = "-1";
    static long ngc_video_frame_last_incoming_ts = -1L;
    static long ngc_video_packet_last_incoming_ts = -1L;
    static long ngc_audio_packet_last_incoming_ts = -1L;
    static Bitmap ngc_video_frame_image = null;
    static Bitmap ngc_own_video_frame_image = null;
    static boolean attachemnt_instead_of_send = true;
    // folder picker for the file export (diskette icon in the selection toolbar)
    static final int FILE_EXPORT_REQUEST_CODE = 8011;
    static final String FILE_EXPORT_PREFS_KEY = "chat_file_export_dir";
    static DocumentExporter file_exporter = null;
    static ActionMode amode = null;
    /** The callback of the select bar, so the message sheet can run its buttons. */
    static ToolbarActionMode amode_callback = null;

    /** Runs one button of the select action bar (used by the message sheet). */
    static void run_action_mode_item(int item_id)
    {
        try
        {
            if ((amode != null) && (amode_callback != null))
            {
                amode_callback.onActionItemClicked(amode, amode.getMenu().findItem(item_id));
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
    static MenuItem amode_save_menu_item = null;
    static MenuItem amode_info_menu_item = null;
    static boolean oncreate_finished = false;
    SearchView messageSearchView = null;
    static long update_group_all_users_last_trigger_ts = 0;
    //
    static long last_processed_camera_frame = -1;

    // Add these for the native conversion
    static int[] ngc_rgbPixels = null;
    static int[] ngc_own_rgbPixels = null;

    private CameraDevice mCameraDevice;
    private CameraCaptureSession mCaptureSession;
    private ImageReader mImageReader;
    private Handler mBackgroundHandler;

    // static byte[] y_buf__ = new byte[240 * 320];
    static byte[] y_buf__ = new byte[VALUE_480 * VALUE_640];
    static byte[] u_buf__ = new byte[(VALUE_480 / 2) * (VALUE_640 / 2)];
    static byte[] v_buf__ = new byte[(VALUE_480 / 2) * (VALUE_640 / 2)];

    private static final int CAMERAX_NGC_IMAGE_WIDTH = 640;
    private static final int CAMERAX_NGC_IMAGE_HEIGHT = 480;
    private static final int CAMERAX_NGC_CAPTURE_MAX_IMAGES = 2;
    //


    // main drawer ----------
    Drawer group_message_drawer = null;
    AccountHeader group_message_drawer_header = null;
    ProfileDrawerItem group_message_profile_item = null;
    // long peers_in_list_next_num = 0;
    // main drawer ----------

    Handler group_handler = null;
    static Handler group_handler_s = null;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        oncreate_finished = false;
        final long perf_t0 = SystemClock.elapsedRealtime();
        long perf_t = perf_t0;
        Log.i(TAG, "onCreate");
        super.onCreate(savedInstanceState);
        Log.i(TAG, "onCreate:002");

        // ---------- video stuff ----------
        final int ngc_frame_width_px = 480; // + 32; // 240 + 16;
        final int ngc_frame_height_px = 640; // 320;
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        ngc_video_frame_image = Bitmap.createBitmap(ngc_frame_width_px, ngc_frame_height_px, Bitmap.Config.ARGB_8888);
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        //
        final int ngc_own_frame_width_px = 480;
        final int ngc_own_frame_height_px = 640;
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        ngc_own_video_frame_image = Bitmap.createBitmap(ngc_own_frame_width_px, ngc_own_frame_height_px,
                                                        Bitmap.Config.ARGB_8888);
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        //
        // Pre-allocate reusable RGB pixel arrays for native conversion
        ngc_rgbPixels = new int[VALUE_480 * VALUE_640];
        ngc_own_rgbPixels = new int[VALUE_480 * VALUE_640];
        //
        //
        sending_video_to_group = false;
        // ---------- video stuff ----------
        HelperGeneric.perf_log(TAG, "group/act:onCreate:video-alloc +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();

        amode = null;
        amode_save_menu_item = null;
        amode_info_menu_item = null;
        selected_group_messages.clear();
        selected_group_messages_text_only.clear();
        selected_group_messages_incoming_file.clear();

        try
        {
            // reset search and filter flags, sooner
            group_search_messages_text = null;
        }
        catch (Exception e)
        {
        }

        group_handler = new Handler(getMainLooper());
        group_handler_s = group_handler;

        Intent intent = getIntent();
        group_id = intent.getStringExtra("group_id");
        // Log.i(TAG, "onCreate:003:conf_id=" + conf_id + " conf_id_prev=" + conf_id_prev);
        group_id_prev = group_id;

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        list_loaded_hook = new Runnable()
        {
            @Override
            public void run()
            {
                runOnUiThread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        on_group_list_loaded();
                    }
                });
            }
        };
        GroupMessageListFragment.on_list_loaded = list_loaded_hook;

        setContentView(R.layout.activity_group_message_list);

        chat_tabs = new ChatTabs(findViewById(R.id.chat_tabs), new ChatTabs.Listener()
        {
            @Override
            public void on_tab_selected(int tab)
            {
                select_group_tab(tab);
            }
        });
        chat_tab_panel = new ChatTabPanel(this, new ChatTabPanel.Listener()
        {
            @Override
            public void on_jump_to_message(long message_id)
            {
                try
                {
                    reset_group_tabs_to_all();
                    MainActivity.group_message_list_fragment.scroll_to_message(message_id);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
        chat_tab_panel.set_group(group_id);
        bind_group_search_counter();
        HelperGeneric.perf_log(TAG, "group/act:onCreate:setContentView(incl-fragment) +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        MainActivity.group_message_list_activity = this;

        Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        final Drawable drawer_header_icon = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_group).color(
                getResources().getColor(R.color.md_dark_primary_text)).sizeDp(100);

        group_message_profile_item = new ProfileDrawerItem().withName("Userlist").withIcon(drawer_header_icon);

        // Create the AccountHeader
        buildGroupDrawerHeader();

        //        PrimaryDrawerItem item1 = new PrimaryDrawerItem().withIdentifier(1).
        //                withIdentifier(1L).
        //                withName("User1").
        //                withIcon(GoogleMaterial.Icon.gmd_face);


        // create the drawer and remember the `Drawer` result object
        buildGroupDrawer(toolbar);


        HelperGeneric.perf_log(TAG, "group/act:onCreate:drawer+header +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        rootView = (ViewGroup) findViewById(R.id.emoji_bar);
        ml_new_group_message = (com.vanniktech.emoji.EmojiEditText) findViewById(R.id.ml_new_message);

        messageSearchView = (SearchView) findViewById(R.id.group_search_view_messages);
        messageSearchView.setQueryHint(getString(R.string.messages_search_default_text));
        messageSearchView.setIconifiedByDefault(true);

        try
        {
            // reset search and filter flags
            messageSearchView.setQuery("", false);
            messageSearchView.setIconified(true);
            group_search_messages_text = null;
        }
        catch (Exception e)
        {
        }

        // give focus to text input
        ml_new_group_message.requestFocus();
        try
        {
            // hide softkeyboard initially
            // since it takes a lot of screen space
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        }
        catch (Exception e)
        {
        }

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        insert_emoji = (ImageView) findViewById(R.id.insert_emoji);
        ml_maintext = (TextView) findViewById(R.id.ml_maintext);
        adjust_header_font_size();
        ml_icon = (ImageView) findViewById(R.id.ml_icon);
        ml_status_icon = (ImageView) findViewById(R.id.ml_status_icon);
        ml_phone_icon = (ImageButton) findViewById(R.id.ml_phone_icon);
        ml_video_icon = (ImageButton) findViewById(R.id.ml_video_icon);
        ngc_video_view_container = findViewById(R.id.ngc_video_view_container);
        ngc_video_view = findViewById(R.id.ngc_video_view);
        ngc_video_own_view = findViewById(R.id.ngc_video_own_view);
        ngc_camera_toggle_button = (ImageButton) findViewById(R.id.ngc_camera_toggle_button);
        ngc_camera_next_button = (ImageButton) findViewById(R.id.ngc_camera_next_button);
        ngc_video_quality_toggle_button = (ImageButton) findViewById(R.id.ngc_video_quality_toggle_button);
        ngc_mute_button = (ImageButton) findViewById(R.id.ngc_mute_button);
        ngc_video_off_button = (ImageButton) findViewById(R.id.ngc_video_off_button);
        ngc_camera_info_text = findViewById(R.id.ngc_camera_info_text);
        ml_button_01 = (ImageButton) findViewById(R.id.ml_button_01);
        ml_button_recaudio = (ImageButton) findViewById(R.id.ml_button_recaudio);
        ngc_audio_bar_in_v = (BarLevelDrawable) findViewById(R.id.ngc_audio_bar_in_v);
        ngc_audio_bar_out_v = (BarLevelDrawable) findViewById(R.id.ngc_audio_bar_out_v);
        ml_button_recaudio.setBackgroundResource(R.drawable.chat_send_bg);
        ml_button_recaudio.setColorFilter(Color.WHITE);
        audio_rec_popup_button = findViewById(R.id.audio_rec_popup_button);
        audio_rec_popup_time = findViewById(R.id.audio_rec_popup_time);
        audio_rec_popup_container = findViewById(R.id.audio_rec_popup_container);
        HelperGeneric.perf_log(TAG, "group/act:onCreate:views-lookup +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();

        group_gallery_btn = findViewById(R.id.group_gallery_btn);
        setupGroupGalleryButtonListener();

        // Concept A: X on the private banner returns to normal group sending
        setupGroupPrivateBarExitListener();

        audio_rec_popup_container.setVisibility(View.GONE);
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        ml_is_recording = false;
        ml_is_rec_ok = false;

        ngc_camera_info_text.setText("");

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        ngc_nmn3 = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        setupNotificationChannel();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        HelperGeneric.perf_log(TAG, "group/act:onCreate:gallery+notif-channel +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        final Drawable d9 = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_rotate_right).backgroundColor(
                Color.TRANSPARENT).color(getResources().getColor(R.color.colorPrimaryDark)).sizeDp(50);
        ngc_camera_next_button.setImageDrawable(d9);
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        // on startup always use back camera
        ngc_active_camera_type = NGC_BACK_CAMERA_USED;

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        applyFrontCameraSetting();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        PREF__ngc_video_bitrate = LOWER_NGC_VIDEO_BITRATE;
        applyLowerVideoBitrate();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        setupCameraToggleButtonListener();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        setupCameraNextButtonListener();

        // on startup always mute mic
        HelperGeneric.perf_log(TAG, "group/act:onCreate:camera-buttons +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        ngc_audio_mute = true;
        ngc_audio_bar_in_v.setLevel(0);

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        applyAudioMuteState();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        setupMuteButtonListener();

        HelperGeneric.perf_log(TAG, "group/act:onCreate:mic-buttons +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        ngc_video_off = true;
        applyVideoOffState();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        setupVideoOffButtonListener();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        setupVideoQualityButtonListener();

        ml_phone_icon.setVisibility(View.GONE);
        // The video button is hidden for now, it may be needed again later.
        // To bring it back, delete the next line.
        ml_video_icon.setVisibility(View.GONE);
        ml_status_icon.setVisibility(View.INVISIBLE);

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        final Drawable d3 = new IconicsDrawable(this).icon(FontAwesome.Icon.faw_video).color(
                getResources().getColor(R.color.icon_colors)).sizeDp(80);
        ml_video_icon.setImageDrawable(d3);
        ngc_video_view_container.setVisibility(View.GONE);

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        HelperGeneric.perf_log(TAG, "group/act:onCreate:video-off-buttons +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        ml_icon.setImageResource(R.drawable.circle_red);
        set_group_connection_status_icon();
        HelperGeneric.perf_log(TAG, "group/act:onCreate:connection-status-icon +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        setupMessageSearchListener();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        HelperGeneric.perf_log(TAG, "group/act:onCreate:search-listeners +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        setUpEmojiPopup();
        HelperGeneric.perf_log(TAG, "group/act:onCreate:emoji-popup-setup +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        new IconicsDrawable(getBaseContext()).icon(
                GoogleMaterial.Icon.gmd_sentiment_satisfied).color(getResources().getColor(R.color.icon_colors)).sizeDp(
                VALUE_80);  // kept for side effects (was assigned to unused variable "d1")

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        ChatUI.updateEmojiButtonIcon(insert_emoji);

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        setupInsertEmojiListener();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        // final Drawable add_attachement_icon = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_attachment).color(getResources().getColor(R.color.colorPrimaryDark)).sizeDp(80);
        final Drawable send_message_icon = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_send).color(
                getResources().getColor(R.color.icon_colors)).sizeDp(80);

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        attachemnt_instead_of_send = true;
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        ml_button_01.setImageDrawable(send_message_icon);
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        final Drawable d2 = new IconicsDrawable(this).icon(FontAwesome.Icon.faw_phone).color(
                getResources().getColor(R.color.icon_colors)).sizeDp(80);
        ml_phone_icon.setImageDrawable(d2);
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        if (PREF__use_incognito_keyboard)
        {
            ml_new_group_message.setImeOptions(
                    EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        }
        else
        {
            ml_new_group_message.setImeOptions(EditorInfo.IME_ACTION_SEND);
        }

        if (PREF__window_security)
        {
            // prevent screenshots and also dont show the window content in recent activity screen
            initializeScreenshotSecurity(this);
        }
        HelperGeneric.perf_log(TAG, "group/act:onCreate:send-icons+keyboard +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        set_peer_count_header();
        HelperGeneric.perf_log(TAG, "group/act:onCreate:peer-count-header +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        set_peer_names_and_avatars();
        HelperGeneric.perf_log(TAG, "group/act:onCreate:peer-names+avatars +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        setupRecordAudioLongClickListener();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        setupAudioRecPopupButtonListener();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        setupAudioRecPopupTimeListener();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        setupAudioRecPopupContainerListener();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        setupRecordAudioClickListener();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        HelperGeneric.perf_log(TAG, "group/act:onCreate:audio-rec-listeners +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        HelperGeneric.perf_log(TAG, "group/act:onCreate:TOTAL +" + (SystemClock.elapsedRealtime() - perf_t0) + "ms");
        Log.i(TAG, "onCreate:099");
        ChatUI.setup(this, ChatUI.GROUP, messageSearchView);
        oncreate_finished = true;
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    // ---- extracted from onCreate ----
    private void applyVideoOffState()
    {
        if (ngc_video_off == true)
        {
            final Drawable d5 = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_videocam_off).backgroundColor(
                    Color.TRANSPARENT).color(getResources().getColor(R.color.colorPrimaryDark)).sizeDp(50);
            ngc_video_off_button.setImageDrawable(d5);
        }
        else
        {
            final Drawable d6 = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_videocam).backgroundColor(
                    Color.TRANSPARENT).color(getResources().getColor(R.color.colorPrimaryDark)).sizeDp(50);
            ngc_video_off_button.setImageDrawable(d6);
        }
    }

    // ---- extracted from onCreate ----
    private void applyAudioMuteState()
    {
        if (ngc_audio_mute == true)
        {
            final Drawable d5 = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_mic_off).backgroundColor(
                    Color.TRANSPARENT).color(getResources().getColor(R.color.colorPrimaryDark)).sizeDp(50);
            ngc_mute_button.setImageDrawable(d5);
        }
        else
        {
            final Drawable d6 = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_mic).backgroundColor(
                    Color.TRANSPARENT).color(getResources().getColor(R.color.colorPrimaryDark)).sizeDp(50);
            ngc_mute_button.setImageDrawable(d6);
        }
    }

    // ---- extracted from onCreate ----
    private void applyLowerVideoBitrate()
    {
        if (PREF__ngc_video_bitrate == LOWER_NGC_VIDEO_BITRATE)
        {
            Drawable d2a = new IconicsDrawable(this).icon(
                    GoogleMaterial.Icon.gmd_photo_size_select_small).backgroundColor(Color.TRANSPARENT).color(
                    getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
            ngc_video_quality_toggle_button.setImageDrawable(d2a);
        }
        else
        {
            Drawable d2a = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_hd).backgroundColor(
                    Color.TRANSPARENT).color(getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
            ngc_video_quality_toggle_button.setImageDrawable(d2a);
        }
    }

    // ---- extracted from onCreate ----
    private void applyFrontCameraSetting()
    {
        if (ngc_active_camera_type == NGC_FRONT_CAMERA_USED)
        {
            final Drawable d5 = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_camera_front).backgroundColor(
                    Color.TRANSPARENT).color(getResources().getColor(R.color.colorPrimaryDark)).sizeDp(50);
            ngc_camera_toggle_button.setImageDrawable(d5);
            Log.i(TAG, "ngc_active_camera_type(5)=" + ngc_active_camera_type);
        }
        else
        {
            final Drawable d6 = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_camera_rear).backgroundColor(
                    Color.TRANSPARENT).color(getResources().getColor(R.color.colorPrimaryDark)).sizeDp(50);
            ngc_camera_toggle_button.setImageDrawable(d6);
            Log.i(TAG, "ngc_active_camera_type(6)=" + ngc_active_camera_type);
        }
    }

    // ---- extracted from onCreate ----
    private void setupNotificationChannel()
    {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O)
        {
            String channelName = "Tox NGC Group Audio Play";
            int importance = NotificationManager.IMPORTANCE_DEFAULT;
            ngc_channelId = "trifa_ngc_audio_play";
            ngc_notification_channel_group_audio_play_service = new NotificationChannel(ngc_channelId, channelName,
                                                                                        importance);
            ngc_notification_channel_group_audio_play_service.setDescription(ngc_channelId);
            ngc_notification_channel_group_audio_play_service.setSound(null, null);
            ngc_notification_channel_group_audio_play_service.enableVibration(false);
            ngc_nmn3.createNotificationChannel(ngc_notification_channel_group_audio_play_service);
        }
    }

    // ---- extracted from onCreate ----
    private void buildGroupDrawer(Toolbar toolbar)
    {
        // the app theme paints every drawer white with black text, also in dark mode. the
        // participants panel uses the chat surface color (white / dark green) instead
        // no account header: the design starts directly with the "Participants" heading
        group_message_drawer = new DrawerBuilder().withActivity(this).withSliderBackgroundColor(
                ChatUI.color(this, R.color.chat_surface)).withInnerShadow(false).withRootView(
                R.id.drawer_container).withShowDrawerOnFirstLaunch(false).withActionBarDrawerToggleAnimated(
                true).withActionBarDrawerToggle(true).withToolbar(toolbar).withTranslucentStatusBar(
                false).withOnDrawerItemClickListener(new Drawer.OnDrawerItemClickListener()
        {
            @Override
            public boolean onItemClick(View view, int position, IDrawerItem drawerItem)
            {
                Log.i(TAG, "drawer:item=" + position);
                if (position == 1)
                {
                    // profile
                    try
                    {
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
                return true;
            }
        }).build();
    }

    // ---- extracted from onCreate ----
    private void buildGroupDrawerHeader()
    {
        group_message_drawer_header = new AccountHeaderBuilder().withActivity(
                this).withSelectionListEnabledForSingleProfile(false).withTextColor(
                getResources().getColor(R.color.md_dark_primary_text)).withHeaderBackground(
                R.color.colorHeader).withCompactStyle(true).addProfiles(
                group_message_profile_item).withOnAccountHeaderListener(new AccountHeader.OnAccountHeaderListener()
        {
            @Override
            public boolean onProfileChanged(View view, IProfile profile, boolean currentProfile)
            {
                return false;
            }
        }).build();
    }

    // ---- extracted from onCreate ----
    private void setupRecordAudioClickListener()
    {
        ml_button_recaudio.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(final View v)
            {
                if (ml_is_rec_ok)
                {
                    return;
                }

                if (ml_is_recording)
                {
                    ml_is_rec_ok = true;
                    ml_is_recording = false;
                    return;
                }

                display_toast(v.getContext().getString(R.string.MessageListActivity_longpress_to_record_audiomsg),
                              false, 0);
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupAudioRecPopupContainerListener()
    {
        audio_rec_popup_container.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(final View v)
            {
                if (ml_is_rec_ok)
                {
                    return;
                }

                if (ml_is_recording)
                {
                    ml_is_rec_ok = true;
                    ml_is_recording = false;
                    return;
                }
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupAudioRecPopupTimeListener()
    {
        audio_rec_popup_time.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(final View v)
            {
                if (ml_is_rec_ok)
                {
                    return;
                }

                if (ml_is_recording)
                {
                    ml_is_rec_ok = true;
                    ml_is_recording = false;
                    return;
                }
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupAudioRecPopupButtonListener()
    {
        audio_rec_popup_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(final View v)
            {
                if (ml_is_rec_ok)
                {
                    return;
                }

                if (ml_is_recording)
                {
                    ml_is_rec_ok = true;
                    ml_is_recording = false;
                    return;
                }
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupRecordAudioLongClickListener()
    {
        bindRecordAudioLongClick();
    }

    // ---- extracted from setupRecordAudioLongClickListener ----
    private void bindRecordAudioLongClick()
    {
        ml_button_recaudio.setOnLongClickListener(new View.OnLongClickListener()
        {
            @Override
            public boolean onLongClick(View v)
            {

                if (ml_is_rec_ok)
                {
                    return false;
                }

                if (ml_is_recording)
                {
                    return false;
                }

                if (!ChatUI.prepareAudioRecording(GroupMessageListActivity.this))
                {
                    return true;
                }

                // display_toast("LONG", false, 0);
                final Thread ml_rec_audio_thread = new Thread()
                {
                    @Override
                    public void run()
                    {
                        String audio_rec_filename_final = null;
                        ml_is_recording = true;
                        ml_is_rec_ok = false;
                        ChatUI.recordButtonState(v, R.drawable.baseline_stop_circle_24, true);

                        set_recording_pop_text_s("0:00");
                        set_recording_pop_visibilty_s(true);

                        try
                        {
                            Log.i(TAG, "onCreate:record_audio:start");
                            AudioRecorder mAudioRecorder = AudioRecorder.getInstance();
                            String audio_rec_filename = SD_CARD_TMP_DIR + "/" + group_id + "_" + System.nanoTime();
                            String audio_rec_filename_uniq_part = get_uniq_tmp_filename(audio_rec_filename, 1000);
                            audio_rec_filename_final =
                                    audio_rec_filename + "_" + audio_rec_filename_uniq_part + ".file.m4a";
                            File f = new File(audio_rec_filename_final);
                            boolean file_exists = true;
                            try
                            {
                                file_exists = f.exists();
                            }
                            catch (Exception e)
                            {
                                ChatUI.recordButtonState(v, R.drawable.chat_ic_mic, false);
                                set_recording_pop_visibilty_s(false);
                                ml_is_recording = false;
                                ml_is_rec_ok = false;
                                return;
                            }

                            long count = 0;
                            while (file_exists)
                            {
                                audio_rec_filename = SD_CARD_TMP_DIR + "/" + group_id + "_" + System.nanoTime();
                                audio_rec_filename_uniq_part = get_uniq_tmp_filename(audio_rec_filename, 1000);
                                audio_rec_filename_final =
                                        audio_rec_filename + "_" + audio_rec_filename_uniq_part + ".file.m4a";
                                f = new File(audio_rec_filename_final);
                                try
                                {
                                    file_exists = f.exists();
                                }
                                catch (Exception e)
                                {
                                    ChatUI.recordButtonState(v, R.drawable.chat_ic_mic, false);
                                    set_recording_pop_visibilty_s(false);
                                    ml_is_recording = false;
                                    ml_is_rec_ok = false;
                                    return;
                                }

                                try
                                {
                                    Thread.sleep(50);
                                }
                                catch (Exception e)
                                {
                                }
                                count++;

                                if (!(count > 50))
                                {
                                    continue;
                                }
                                // HINT: just in case of an endless loop, we return here
                                ChatUI.recordButtonState(v, R.drawable.chat_ic_mic, false);
                                set_recording_pop_visibilty_s(false);
                                ml_is_recording = false;
                                ml_is_rec_ok = false;
                                return;

                            }

                            File mAudioFile = new File(audio_rec_filename_final);
                            // Log.i(TAG, "onCreate:record_audio:file=" + audio_rec_filename_final);
                            boolean rec_prepare_result = mAudioRecorder.prepareRecord(MediaRecorder.AudioSource.MIC,
                                                                                       MediaRecorder.OutputFormat.MPEG_4,
                                                                                       MediaRecorder.AudioEncoder.AAC, 44100, 20000,
                                                                                       // HINT: do NOT use higher bitrate. or the file will be too large for NGC FT
                                                                                       mAudioFile);
                            if (!rec_prepare_result)
                            {
                                Log.i(TAG, "onCreate:record_audio:prepare failed");
                                ChatUI.audioToast(GroupMessageListActivity.this,
                                                  GroupMessageListActivity.this.getString(R.string.chat_audio_start_failed));
                                ChatUI.recordButtonState(v, R.drawable.chat_ic_mic, false);
                                set_recording_pop_visibilty_s(false);
                                ml_is_recording = false;
                                ml_is_rec_ok = false;
                                return;
                            }

                            boolean rec_start_result = mAudioRecorder.startRecord();
                            if (!rec_start_result)
                            {
                                // HINT: some problem on starting the recording
                                Log.i(TAG, "onCreate:record_audio:start failed");
                                ChatUI.audioToast(GroupMessageListActivity.this,
                                                  GroupMessageListActivity.this.getString(R.string.chat_audio_start_failed));
                                ChatUI.recordButtonState(v, R.drawable.chat_ic_mic, false);
                                set_recording_pop_visibilty_s(false);
                                ml_is_recording = false;
                                ml_is_rec_ok = false;
                                return;
                            }

                            while (ml_is_recording)
                            {
                                try
                                {
                                    Thread.sleep(200);
                                }
                                catch (Exception ignored)
                                {
                                }

                                set_recording_pop_text_s(seconds_time_format_or_empty(mAudioRecorder.progress()));

                                if (!(mAudioRecorder.progress() > MAX_NGC_AUDIO_RECORDING_MSG_SECONDS))
                                {
                                    continue;
                                }
                                // HINT: stop after x seconds of recording so it does not record endless
                                Log.i(TAG, "onCreate:record_audio:auto_stop");
                                ml_is_rec_ok = true;
                                ml_is_recording = false;

                            }
                            ChatUI.recordButtonState(v, R.drawable.chat_ic_pending, false);
                            set_recording_pop_visibilty_s(false);
                            int rec_result = mAudioRecorder.stopRecord();
                            Log.i(TAG, "onCreate:record_audio:finished:res=" + rec_result);
                            if (rec_result == -1)
                            {
                                ml_is_rec_ok = false;
                            }
                        }
                        catch (Exception e)
                        {
                            Log.i(TAG, "onCreate:record_audio:EE:" + e.getMessage());
                            e.printStackTrace();
                        }
                        ChatUI.recordButtonState(v, R.drawable.chat_ic_mic, false);
                        set_recording_pop_visibilty_s(false);

                        if (ml_is_rec_ok)
                        {
                            Log.i(TAG, "onCreate:record_audio:------ OK ------");
                            Log.i(TAG, "onCreate:record_audio:------ OK ------");
                            Log.i(TAG, "onCreate:record_audio:------ OK ------");

                            String audio_rec_filename_final_s = audio_rec_filename_final;
                            try
                            {
                                ((Activity) v.getContext()).runOnUiThread(new Runnable()
                                {
                                    @Override
                                    public void run()
                                    {
                                        try
                                        {
                                            final AlertDialog.Builder builder = new AlertDialog.Builder(v.getContext());
                                            builder.setMessage(
                                                    "Do you want to send this Audio Message to the Group?").setTitle(
                                                    "Send Audio?").setCancelable(false).setPositiveButton("OK",
                                                                                                          new DialogInterface.OnClickListener()
                                                                                                          {
                                                                                                              public void onClick(DialogInterface dialog, int id)
                                                                                                              {
                                                                                                                  try
                                                                                                                  {
                                                                                                                      if (audio_rec_filename_final_s !=
                                                                                                                          null)
                                                                                                                      {
                                                                                                                          Log.i(TAG,
                                                                                                                                "onCreate:record_audio:add to FT queue ...");
                                                                                                                          File f2 = new File(
                                                                                                                                  audio_rec_filename_final_s);
                                                                                                                          Log.i(TAG,
                                                                                                                                "onCreate:record_audio:file_size_in_bytes=" +
                                                                                                                                f2.length());
                                                                                                                          add_outgoing_file(
                                                                                                                                  v.getContext(),
                                                                                                                                  MainActivity.group_message_list_activity.get_current_group_id(),
                                                                                                                                  f2.getParent(),
                                                                                                                                  f2.getName(),
                                                                                                                                  null,
                                                                                                                                  f2.length(),
                                                                                                                                  false,
                                                                                                                                  true,
                                                                                                                                  true);

                                                                                                                          try
                                                                                                                          {
                                                                                                                              new File(
                                                                                                                                      audio_rec_filename_final_s).delete();
                                                                                                                          }
                                                                                                                          catch (Exception ignored)
                                                                                                                          {
                                                                                                                          }
                                                                                                                          ml_is_rec_ok = false;
                                                                                                                          ml_is_recording = false;
                                                                                                                      }
                                                                                                                  }
                                                                                                                  catch (Exception e)
                                                                                                                  {
                                                                                                                      e.printStackTrace();
                                                                                                                  }
                                                                                                                  dialog.dismiss();
                                                                                                              }
                                                                                                          }).setNegativeButton(
                                                    "Cancel", new DialogInterface.OnClickListener()
                                                    {
                                                        public void onClick(DialogInterface dialog, int id)
                                                        {
                                                            try
                                                            {
                                                                new File(audio_rec_filename_final_s).delete();
                                                            }
                                                            catch (Exception ignored)
                                                            {
                                                            }
                                                            ml_is_rec_ok = false;
                                                            ml_is_recording = false;
                                                        }
                                                    });

                                            final AlertDialog alert = builder.create();
                                            alert.show();
                                        }
                                        catch (Exception ee2)
                                        {

                                        }
                                    }
                                });
                            }
                            catch (Exception ee1)
                            {
                            }
                        }
                    }
                };
                ml_rec_audio_thread.start();

                return true;
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupInsertEmojiListener()
    {
        insert_emoji.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(final View v)
            {
                emojiPopup.toggle();
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupMessageSearchListener()
    {
        messageSearchView.setOnQueryTextListener(new SearchView.OnQueryTextListener()
        {

            @Override
            public boolean onQueryTextSubmit(String query)
            {
                // Log.i(TAG, "search:1:" + query);
                if (search_debounce_runnable != null)
                {
                    search_debounce_handler.removeCallbacks(search_debounce_runnable);
                    search_debounce_runnable = null;
                }

                if ((query == null) || (query.length() == 0))
                {
                    try
                    {
                        // all messages
                        group_search_messages_text = null;
                        MainActivity.group_message_list_fragment.update_all_messages(true, PREF__messageview_paging);
                    }
                    catch (Exception e2)
                    {
                        e2.printStackTrace();
                    }
                }
                else
                {
                    try
                    {
                        // all messages and search string
                        group_search_messages_text = query;
                        MainActivity.group_message_list_fragment.update_all_messages(true, PREF__messageview_paging);
                    }
                    catch (Exception e2)
                    {
                        e2.printStackTrace();
                    }
                }

                return false;
            }

            @Override
            public boolean onQueryTextChange(String query)
            {
                // Log.i(TAG, "search:2:" + query);
                if (search_debounce_runnable != null)
                {
                    search_debounce_handler.removeCallbacks(search_debounce_runnable);
                    search_debounce_runnable = null;
                }

                if ((query == null) || (query.length() == 0))
                {
                    try
                    {
                        // all messages
                        group_search_messages_text = null;
                        MainActivity.group_message_list_fragment.update_all_messages(true, PREF__messageview_paging);
                    }
                    catch (Exception e2)
                    {
                        e2.printStackTrace();
                    }
                }
                else
                {
                    // C: debounce keystrokes; run the search once typing pauses
                    reset_group_tabs_to_all();
                    show_group_search_searching();
                    final String debounce_query = query;
                    search_debounce_runnable = new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            try
                            {
                                // all messages and search string
                                group_search_messages_text = debounce_query;
                                MainActivity.group_message_list_fragment.update_all_messages(true, PREF__messageview_paging);
                            }
                            catch (Exception e2)
                            {
                                e2.printStackTrace();
                            }
                        }
                    };
                    search_debounce_handler.postDelayed(search_debounce_runnable, SEARCH_DEBOUNCE_MS);
                }

                return true;
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupVideoQualityButtonListener()
    {
        ngc_video_quality_toggle_button.setOnTouchListener(new View.OnTouchListener()
        {
            @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                if (event.getAction() != MotionEvent.ACTION_UP)
                {
                    if (PREF__ngc_video_bitrate == LOWER_NGC_VIDEO_BITRATE)
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_photo_size_select_small).backgroundColor(
                                Color.TRANSPARENT).color(getResources().getColor(R.color.md_green_600)).sizeDp(VALUE_7);
                        ngc_video_quality_toggle_button.setImageDrawable(d2a);
                    }
                    else
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_hd).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.md_green_600)).sizeDp(VALUE_7);
                        ngc_video_quality_toggle_button.setImageDrawable(d2a);
                    }
                }
                else
                {
                    if (PREF__ngc_video_bitrate == LOWER_NGC_VIDEO_BITRATE)
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_hd).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
                        ngc_video_quality_toggle_button.setImageDrawable(d2a);
                    }
                    else
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_photo_size_select_small).backgroundColor(
                                Color.TRANSPARENT).color(getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
                        ngc_video_quality_toggle_button.setImageDrawable(d2a);
                    }

                    try
                    {
                        if (PREF__ngc_video_bitrate == LOWER_NGC_VIDEO_BITRATE)
                        {
                            PREF__ngc_video_bitrate = HIGHER_NGC_VIDEO_BITRATE;
                            PREF__ngc_video_max_quantizer = HIGHER_NGC_VIDEO_QUANTIZER;
                            Log.i(TAG, "PREF__ngc_video_bitrate(8a)=" + PREF__ngc_video_bitrate);
                        }
                        else
                        {
                            PREF__ngc_video_bitrate = LOWER_NGC_VIDEO_BITRATE;
                            PREF__ngc_video_max_quantizer = LOWER_NGC_VIDEO_QUANTIZER;
                            Log.i(TAG, "PREF__ngc_video_bitrate(8b)=" + PREF__ngc_video_bitrate);
                        }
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

    // ---- extracted from onCreate ----
    private void setupVideoOffButtonListener()
    {
        ngc_video_off_button.setOnTouchListener(new View.OnTouchListener()
        {
            @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                if (event.getAction() != MotionEvent.ACTION_UP)
                {
                    if (ngc_video_off == true)
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_videocam_off).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.md_green_600)).sizeDp(VALUE_7);
                        ngc_video_off_button.setImageDrawable(d2a);
                    }
                    else
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_videocam).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.md_green_600)).sizeDp(VALUE_7);
                        ngc_video_off_button.setImageDrawable(d2a);
                    }
                }
                else
                {
                    if (ngc_video_off == true)
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_videocam).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
                        ngc_video_off_button.setImageDrawable(d2a);
                    }
                    else
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_videocam_off).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
                        ngc_video_off_button.setImageDrawable(d2a);
                    }

                    try
                    {
                        if (ngc_video_off == true)
                        {
                            ngc_video_off = false;
                            try
                            {
                                openCamera();
                            }
                            catch (Exception e)
                            {
                            }
                        }
                        else
                        {
                            ngc_video_off = true;
                            try
                            {
                                closeCamera();
                                // clear preview View
                                final Bitmap empty_bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
                                ngc_video_own_view.setBitmap(empty_bitmap);
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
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

    // ---- extracted from onCreate ----
    private void setupMuteButtonListener()
    {
        ngc_mute_button.setOnTouchListener(new View.OnTouchListener()
        {
            @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                if (event.getAction() != MotionEvent.ACTION_UP)
                {
                    if (ngc_audio_mute == true)
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_mic_off).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.md_green_600)).sizeDp(VALUE_7);
                        ngc_mute_button.setImageDrawable(d2a);
                    }
                    else
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_mic).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.md_green_600)).sizeDp(VALUE_7);
                        ngc_mute_button.setImageDrawable(d2a);
                    }
                }
                else
                {
                    if (ngc_audio_mute == true)
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_mic).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
                        ngc_mute_button.setImageDrawable(d2a);
                    }
                    else
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_mic_off).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
                        ngc_mute_button.setImageDrawable(d2a);
                    }

                    try
                    {
                        if (ngc_audio_mute == true)
                        {
                            ngc_audio_mute = false;
                            try
                            {
                                if (AudioRecording.stopped)
                                {
                                    audio_thread = new AudioRecording();
                                }
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
                        else
                        {
                            ngc_audio_mute = true;
                            ngc_audio_bar_in_v.setLevel(0);
                        }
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

    // ---- extracted from onCreate ----
    private void setupCameraNextButtonListener()
    {
        ngc_camera_next_button.setOnTouchListener(new View.OnTouchListener()
        {
            @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                if (event.getAction() != MotionEvent.ACTION_UP)
                {
                    Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                            GoogleMaterial.Icon.gmd_rotate_right).backgroundColor(Color.TRANSPARENT).color(
                            getResources().getColor(R.color.md_green_600)).sizeDp(VALUE_7);
                    ngc_camera_next_button.setImageDrawable(d2a);
                }
                else
                {
                    Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                            GoogleMaterial.Icon.gmd_rotate_right).backgroundColor(Color.TRANSPARENT).color(
                            getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
                    ngc_camera_next_button.setImageDrawable(d2a);

                    try
                    {
                        // toggle to next ngc peer with incoming video
                        if (ngc_incoming_video_peer_toggle_current_index < VALUE_1000)
                        {
                            ngc_incoming_video_peer_toggle_current_index++;
                        }
                        else
                        {
                            ngc_incoming_video_peer_toggle_current_index = 0;
                        }
                        flush_decoder = 1;
                        ngc_video_showing_video_from_peer_pubkey = ngc_get_index_video_incoming_peer_list(
                                ngc_incoming_video_peer_toggle_current_index);
                        ngc_video_frame_last_incoming_ts = System.currentTimeMillis();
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

    // ---- extracted from onCreate ----
    private void setupCameraToggleButtonListener()
    {
        ngc_camera_toggle_button.setOnTouchListener(new View.OnTouchListener()
        {
            @RequiresApi(api = Build.VERSION_CODES.LOLLIPOP)
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                if (event.getAction() != MotionEvent.ACTION_UP)
                {
                    Log.i(TAG, "active_camera_type(7)=" + ngc_active_camera_type);

                    if (ngc_active_camera_type == NGC_FRONT_CAMERA_USED)
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_camera_front).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.md_green_600)).sizeDp(VALUE_7);
                        ngc_camera_toggle_button.setImageDrawable(d2a);
                    }
                    else
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_camera_rear).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.md_green_600)).sizeDp(VALUE_7);
                        ngc_camera_toggle_button.setImageDrawable(d2a);
                    }
                }
                else
                {
                    Log.i(TAG, "ngc_active_camera_type(8)=" + ngc_active_camera_type);

                    if (ngc_active_camera_type == NGC_FRONT_CAMERA_USED)
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_camera_rear).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
                        ngc_camera_toggle_button.setImageDrawable(d2a);
                    }
                    else
                    {
                        Drawable d2a = new IconicsDrawable(v.getContext()).icon(
                                GoogleMaterial.Icon.gmd_camera_front).backgroundColor(Color.TRANSPARENT).color(
                                getResources().getColor(R.color.colorPrimaryDark)).sizeDp(VALUE_7);
                        ngc_camera_toggle_button.setImageDrawable(d2a);
                    }

                    try
                    {
                        if (ngc_active_camera_type == NGC_FRONT_CAMERA_USED)
                        {
                            ngc_active_camera_type = NGC_BACK_CAMERA_USED;
                            Log.i(TAG, "ngc_active_camera_type(8a)=" + ngc_active_camera_type);
                        }
                        else
                        {
                            ngc_active_camera_type = NGC_FRONT_CAMERA_USED;
                            Log.i(TAG, "ngc_active_camera_type(8b)=" + ngc_active_camera_type);
                        }
                        closeCamera();

                        if (ngc_video_off == false)
                        {
                            openCamera();
                        }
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

    // ---- extracted from onCreate ----
    private void setupGroupPrivateBarExitListener()
    {
        findViewById(R.id.group_private_bar_exit).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                exit_private_mode();
            }
        });
    }

    // ---- extracted from onCreate ----
    private void setupGroupGalleryButtonListener()
    {
        group_gallery_btn.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                open_group_media_gallery(v);
            }
        });
    }

    // the header row has a fixed height (60dp). at large OS font scale the
    // second line ("active: .. offline: ..") would be clipped, so shrink the
    // sp size proportionally to keep the header at its default physical size.
    void adjust_header_font_size()
    {
        try
        {
            if (ml_maintext == null)
            {
                return;
            }

            final float font_scale = getResources().getConfiguration().fontScale;
            if (font_scale > 1.0f)
            {
                ml_maintext.setTextSize(TypedValue.COMPLEX_UNIT_SP, VALUE_19F / font_scale);
            }
            else
            {
                ml_maintext.setTextSize(TypedValue.COMPLEX_UNIT_SP, VALUE_19F);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig)
    {
        super.onConfigurationChanged(newConfig);
        // fontScale is in the manifest configChanges list, so the activity
        // is NOT recreated on OS font size changes -> re-apply here
        adjust_header_font_size();
    }

    void set_peer_count_header()
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        Thread t = new Thread()
        {
            @Override
            public void run()
            {
                if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
                {
                    com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
                }
                final long conference_num = tox_group_by_groupid__wrapper(group_id);
                String group_topic = tox_group_get_name(conference_num);
                if (group_topic == null)
                {
                    group_topic = "";
                }
                final String f_name = group_topic;

                Runnable myRunnable = new Runnable()
                {
                    @Override
                    public void run()
                    {
                        try
                        {
                            long peer_count = 0;
                            long frozen_peer_count = 0;
                            if (PREF__X_persistent_peerlist)
                            {
                                peer_count = tox_group_mid_online_count(group_id);
                                frozen_peer_count = tox_group_mid_offline_count(group_id);
                            }
                            else
                            {
                                peer_count = tox_group_peer_count(conference_num);
                                frozen_peer_count = tox_group_offline_peer_count(conference_num);
                            }

                            if (peer_count > -1)
                            {
                                // kept for the heading of the participants list
                                participants_online = peer_count;
                                participants_offline = frozen_peer_count;
                                ChatUI.setHeader(GroupMessageListActivity.this, f_name, getString(R.string.GroupActivityActive) + " " + peer_count +
                                        " \u00B7 " + getString(R.string.GroupActivityOffline) + " " + frozen_peer_count);
                            }
                            else
                            {
                                ChatUI.setHeader(GroupMessageListActivity.this, f_name, "");
                                // ml_maintext.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
                            }
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }
                };

                if (main_handler_s != null)
                {
                    main_handler_s.post(myRunnable);
                }
                if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
                {
                    com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
                }
            }
        };
        t.start();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    static class group_list_peer
    {
        String peer_name;
        long peer_num;
        String peer_pubkey;
        int peer_connection_status;
        boolean notification_silent;
        boolean self;
    }

    // skip-if-unchanged state for the persistent peer list (guarded by this activity's monitor)
    private String last_peer_list_fingerprint = null;
    private List<String> last_peer_list_tuples = null;
    private long last_peer_list_db_version = -1;
    private long next_new_tag_expiry = 0;

    // per-peer tuple of everything from the snapshot that affects the drawer output.
    // deliberately excludes last_seen/signing keys: those change without any UI effect.
    // sorted -> order-independent: the drawer order is defined by the activity comparator,
    // not by the (possibly unstable) JNI enumeration order of equal-ranked peers.
    private List<String> peer_list_tuples(List<MainActivity.MidPeerEntry> peers)
    {
        List<String> tuples = new ArrayList<>(peers.size());
        for (MainActivity.MidPeerEntry e : peers)
        {
            tuples.add(e.identity_key_hex + "\u0001" + e.status + "\u0001" + e.connection_status +
                       "\u0001" + e.role + "\u0001" + (e.nickname == null ? "" : e.nickname));
        }
        Collections.sort(tuples);
        return tuples;
    }

    private String peer_list_fingerprint(List<String> sorted_tuples, String self_pubkey)
    {
        StringBuilder sb = new StringBuilder();
        sb.append(self_pubkey == null ? "" : self_pubkey).append('\u0000');
        for (String t : sorted_tuples)
        {
            sb.append(t).append('\u0002');
        }
        return sb.toString();
    }

    // gated diagnostic: why does an unchanged-looking refresh still need a rebuild?
    // privacy-safe: logs only the changed FIELD and numeric values, never pubkeys or nicknames.
    private String peer_tuples_diff_summary(List<String> current)
    {
        if (last_peer_list_tuples == null)
        {
            return "no-previous";
        }
        if (current.size() != last_peer_list_tuples.size())
        {
            return "count " + last_peer_list_tuples.size() + "->" + current.size();
        }
        final String[] field_names = {"pubkey", "status", "conn", "role", "nick"};
        for (int k = 0; k < current.size(); k++)
        {
            if (!(!current.get(k).equals(last_peer_list_tuples.get(k))))
            {
                continue;
            }
            String[] old_f = last_peer_list_tuples.get(k).split("\u0001", VALUE_5);
            String[] new_f = current.get(k).split("\u0001", VALUE_5);
            for (int f = 0; f < VALUE_5; f++)
            {
                if (!(!old_f[f].equals(new_f[f])))
                {
                    continue;
                }
                if (f == 0)
                {
                    return "peer[" + k + "] field=pubkey changed (roster membership)";
                }
                if (f == VALUE_4)
                {
                    return "peer[" + k + "] field=nick changed (len " + old_f[f].length() + "->" +
                           new_f[f].length() + ")";
                }
                return "peer[" + k + "] field=" + field_names[f] + " " + old_f[f] + "->" + new_f[f];

            }
            return "peer[" + k + "] changed (field parse mismatch)";

        }
        return "none";
    }

    synchronized void set_peer_names_and_avatars()
    {
        final long perf_t0 = SystemClock.elapsedRealtime();
        long perf_t = perf_t0;
        HelperGeneric.perf_log(TAG, "peers:enter t=" + perf_t0);

        // skip the full rebuild when nothing that affects the drawer has changed:
        // same snapshot (UI-relevant fields), same GroupPeerDB write version, and no
        // "_NEW_" tag expiry due. avoids ~50ms of per-peer DB queries every second.
        if (PREF__X_persistent_peerlist)
        {
            try
            {
                List<MainActivity.MidPeerEntry> snap = MainActivity.get_mid_peer_list_snapshot();
                if ((snap != null) && (!snap.isEmpty()) && (last_peer_list_fingerprint != null))
                {
                    long conference_num_fp = tox_group_by_groupid__wrapper(group_id);
                    String self_pubkey_fp = "";
                    try
                    {
                        self_pubkey_fp = tox_group_self_get_public_key(conference_num_fp);
                        if (self_pubkey_fp == null)
                        {
                            self_pubkey_fp = "";
                        }
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                    List<String> tuples = peer_list_tuples(snap);
                    String fp = peer_list_fingerprint(tuples, self_pubkey_fp);
                    long dbv = MainActivity.group_peer_db_write_version.get();
                    long now = System.currentTimeMillis();
                    if (fp.equals(last_peer_list_fingerprint) &&
                        (dbv == last_peer_list_db_version) &&
                        (now < next_new_tag_expiry))
                    {
                        HelperGeneric.perf_log(TAG, "peers:skip-unchanged n=" + snap.size() + " +" + (SystemClock.elapsedRealtime() - perf_t0) + "ms");
                        return;
                    }
                    if (!fp.equals(last_peer_list_fingerprint))
                    {
                        HelperGeneric.perf_log(TAG, "peers:rebuild-reason=fp-diff " + peer_tuples_diff_summary(tuples));
                    }
                    else if (dbv != last_peer_list_db_version)
                    {
                        HelperGeneric.perf_log(TAG, "peers:rebuild-reason=dbv old=" + last_peer_list_db_version + " new=" + dbv);
                    }
                    else
                    {
                        HelperGeneric.perf_log(TAG, "peers:rebuild-reason=new-tag-expiry now=" + now + " expiry=" + next_new_tag_expiry);
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        try
        {
            remove_group_all_users();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        HelperGeneric.perf_log(TAG, "peers:remove-all-users +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();

        bindPersistentPeerList(perf_t0, perf_t);
    }

    // ---- extracted from set_peer_names_and_avatars ----
    private void bindPersistentPeerList(long perf_t0, long perf_t)
    {
        if (PREF__X_persistent_peerlist)
        {
            bindPeerListPersistentMode(perf_t0, perf_t);
        }
        else
        {
            bindPeerListLegacyMode(perf_t0, perf_t);
        }
    }

    // ---- extracted from bindPersistentPeerList (else branch) ----
    private void bindPeerListLegacyMode(long perf_t0, long perf_t)
    {
        HelperGeneric.perf_log(TAG, "peers:branch=legacy-tox-peerlist");
        final long conference_num = tox_group_by_groupid__wrapper(group_id);
        long num_peers = tox_group_peer_count(conference_num);
        final long self_peer_id = tox_group_self_get_peer_id(conference_num);

        bindOnlineGroupPeers(conference_num, num_peers, self_peer_id);

        HelperGeneric.perf_log(TAG, "peers:legacy-online n=" + num_peers + " +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
    perf_t = SystemClock.elapsedRealtime();
        long offline_num_peers = tox_group_offline_peer_count(conference_num);

        bindOfflineGroupPeers(perf_t, conference_num, offline_num_peers);
        HelperGeneric.perf_log(TAG, "peers:legacy-branch:TOTAL +" + (SystemClock.elapsedRealtime() - perf_t0) + "ms");
    }

    // ---- extracted from bindPeerListLegacyMode ----
    private void bindOfflineGroupPeers(long perf_t, long conference_num, long offline_num_peers)
    {
        if (offline_num_peers > 0)
        {
            List<group_list_peer> group_peers_offline = new ArrayList<group_list_peer>();
            long i = 0;
            for (i = 0; i < GC_MAX_SAVED_PEERS; i++)
            {
                try
                {
                    String peer_pubkey_temp = tox_group_savedpeer_get_public_key(conference_num, i);
                    String peer_name = "zzzzzoffline " + i;
                    GroupPeerDB peer_from_db = null;
                    try
                    {
                        peer_from_db = (GroupPeerDB) orma.selectFromGroupPeerDB().group_identifierEq(group_id).tox_group_peer_pubkeyEq(peer_pubkey_temp).toList().get(0);
                    }
                    catch (Exception e)
                    {
                    }

                    String peerrole = "";
                    if (peer_from_db != null)
                    {
                        peer_name = peer_from_db.peer_name;
                        if ((peer_from_db.first_join_timestamp + NGC_NEW_PEERS_TIMEDELTA_IN_MS) > System.currentTimeMillis())
                        {
                            peer_name = "_NEW_ " + peer_name;
                        }
                        peerrole = ToxVars.Tox_Group_Role.value_char(peer_from_db.Tox_Group_Role) + " ";
                    }

                    String peer_name_temp = peerrole + peer_name + " :" + i + ": " + peer_pubkey_temp.substring(0, VALUE_6);

                    group_list_peer glp3 = new group_list_peer();
                    glp3.notification_silent = (peer_from_db != null) ? peer_from_db.notification_silent : false;
                    glp3.peer_pubkey = peer_pubkey_temp;
                    glp3.peer_num = i;
                    glp3.peer_name = peer_name_temp;
                    glp3.peer_connection_status = ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE.value;
                    group_peers_offline.add(glp3);
                }
                catch (Exception ignored)
                {
                }
            }

            try
            {
                Collections.sort(group_peers_offline, new Comparator<group_list_peer>()
                {
                    @Override
                    public int compare(group_list_peer p1, group_list_peer p2)
                    {
                        return p1.peer_name.compareToIgnoreCase(p2.peer_name);
                    }
                });
            }
            catch (Exception ignored)
            {
            }

            for (group_list_peer peerloffline : group_peers_offline)
            {
                add_group_user(peerloffline.peer_pubkey, peerloffline.peer_num, peerloffline.peer_name, peerloffline.peer_connection_status, false, peerloffline.notification_silent);
            }
            HelperGeneric.perf_log(TAG, "peers:legacy-offline n=" + offline_num_peers + " +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
    perf_t = SystemClock.elapsedRealtime();
        }
    }

    // ---- extracted from bindPeerListLegacyMode ----
    private void bindOnlineGroupPeers(long conference_num, long num_peers, long self_peer_id)
    {
        if (num_peers > 0)
        {
            long[] peers = tox_group_get_peerlist(conference_num);
            if (peers != null)
            {
                List<group_list_peer> group_peers1 = new ArrayList<>();
                long i = 0;
                for (i = 0; i < num_peers; i++)
                {
                    try
                    {
                        String peer_pubkey_temp = tox_group_peer_get_public_key(conference_num, peers[(int) i]);
                        String peer_name = tox_group_peer_get_name(conference_num, peers[(int) i]);

                        int peerrole = ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_OBSERVER.value;
                        try
                        {
                            peerrole = tox_group_peer_get_role(conference_num, get_group_peernum_from_peer_pubkey(group_id, peer_pubkey_temp));
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }

                        GroupPeerDB peer_from_db = null;
                        try
                        {
                            peer_from_db = (GroupPeerDB) orma.selectFromGroupPeerDB().group_identifierEq(group_id).tox_group_peer_pubkeyEq(peer_pubkey_temp).toList().get(0);
                        }
                        catch (Exception e)
                        {
                        }

                        if (peer_from_db != null)
                        {
                            if ((peer_from_db.first_join_timestamp + NGC_NEW_PEERS_TIMEDELTA_IN_MS) > System.currentTimeMillis())
                            {
                                peer_name = "_NEW_ " + peer_name;
                            }
                        }

                        String peer_name_temp = ToxVars.Tox_Group_Role.value_char(peerrole) + " " + peer_name + " :" + peers[(int) i] + ": " + peer_pubkey_temp.substring(0, VALUE_6);

                        group_list_peer glp = new group_list_peer();
                        glp.self = (peers[(int) i] == self_peer_id);
                        glp.notification_silent = (peer_from_db != null) ? peer_from_db.notification_silent : false;
                        glp.peer_pubkey = peer_pubkey_temp;
                        glp.peer_num = i;
                        glp.peer_name = peer_name_temp;
                        glp.peer_connection_status = tox_group_peer_get_connection_status(conference_num, peers[(int) i]);
                        group_peers1.add(glp);
                    }
                    catch (Exception ignored)
                    {
                    }
                }

                try
                {
                    Collections.sort(group_peers1, new Comparator<group_list_peer>()
                    {
                        @Override
                        public int compare(group_list_peer p1, group_list_peer p2)
                        {
                            return p1.peer_name.compareToIgnoreCase(p2.peer_name);
                        }
                    });
                }
                catch (Exception ignored)
                {
                }

                for (group_list_peer peerl : group_peers1)
                {
                    add_group_user(peerl.peer_pubkey, peerl.peer_num, peerl.peer_name, peerl.peer_connection_status, peerl.self, peerl.notification_silent);
                }
            }
        }
    }

    // ---- extracted from bindPersistentPeerList (then branch) ----
    private void bindPeerListPersistentMode(long perf_t0, long perf_t)
    {
        HelperGeneric.perf_log(TAG, "peers:branch=persistent");
        // 1. Get the atomic, thread-safe snapshot from the middleware
        List<MainActivity.MidPeerEntry> mid_peers = MainActivity.get_mid_peer_list_snapshot();
        if (mid_peers == null || mid_peers.isEmpty())
        {
            HelperGeneric.perf_log(TAG, "peers:snapshot-empty:exit");
            return;
        }
        HelperGeneric.perf_log(TAG, "peers:snapshot n=" + mid_peers.size() + " +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();

        final long conference_num = tox_group_by_groupid__wrapper(group_id);

        // Get our own pubkey to flag the "self" peer
        String self_pubkey = "";
        try
        {
            self_pubkey = tox_group_self_get_public_key(conference_num);
            if (self_pubkey == null)
            {
                    self_pubkey = "";
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        // 2. Sort the MidPeerEntry snapshot directly before building the UI list
        List<MainActivity.MidPeerEntry> sorted_mid_peers = new ArrayList<>(mid_peers);
        sortPeerListEntries(self_pubkey, sorted_mid_peers);

        HelperGeneric.perf_log(TAG, "peers:sort +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
    perf_t = SystemClock.elapsedRealtime();
        List<group_list_peer> group_peers_combined = new ArrayList<>();
        int i = 0;
        // capture BEFORE enriching: a DB write during the build must force a rebuild next cycle
        final long db_version_at_build_start = MainActivity.group_peer_db_write_version.get();
        long new_tag_expiry = Long.MAX_VALUE;
        final long now_ms = System.currentTimeMillis();

        // 3. Iterate the sorted snapshot to build the UI list
        for (MainActivity.MidPeerEntry entry : sorted_mid_peers)
        {
            // --- HIDE PERMANENTLY LEFT PEERS FROM THE UI ---
            // The middleware keeps them for security (tombstones),
            // but we don't need to show them in the sidebar.
            if (entry.is_left())
            {
                continue;
            }
            // -----------------------------------------------

            try
            {
                String peer_pubkey_temp = entry.identity_key_hex;
                String peer_name = entry.nickname != null ? entry.nickname : "";
                int peerrole = entry.role;
                int connection_status = entry.connection_status;

                // Enrich with local DB data (e.g. notification settings, "_NEW_" tag)
                GroupPeerDB peer_from_db = null;
                try
                {
                    peer_from_db = (GroupPeerDB) orma.selectFromGroupPeerDB().group_identifierEq(
                            group_id).tox_group_peer_pubkeyEq(peer_pubkey_temp).toList().get(0);
                }
                catch (Exception e)
                {
                    // DB miss, ignore
                }

                if (peer_from_db != null)
                {
                    long tag_expiry = peer_from_db.first_join_timestamp + NGC_NEW_PEERS_TIMEDELTA_IN_MS;
                    if (tag_expiry > now_ms)
                    {
                        peer_name = "_NEW_ " + peer_name;
                        if (tag_expiry < new_tag_expiry)
                        {
                            new_tag_expiry = tag_expiry;
                        }
                    }
                }

                String role_char = ToxVars.Tox_Group_Role.value_char(peerrole);
                String pubkey_prefix = (peer_pubkey_temp != null &&
                                        peer_pubkey_temp.length() >= VALUE_6) ? peer_pubkey_temp.substring(0, VALUE_6) : (
                        peer_pubkey_temp != null ? peer_pubkey_temp : "");

                String peer_name_temp = role_char + " " + peer_name + " :" + i + ": " + pubkey_prefix;

                group_list_peer glp = new group_list_peer();
                glp.self = peer_pubkey_temp != null && peer_pubkey_temp.equalsIgnoreCase(self_pubkey);
                glp.notification_silent = (peer_from_db != null) ? peer_from_db.notification_silent : false;
                glp.peer_pubkey = peer_pubkey_temp;
                glp.peer_num = i;
                glp.peer_name = peer_name_temp;
                glp.peer_connection_status = connection_status;

                group_peers_combined.add(glp);
                i++;
            }
            catch (Exception ignored)
            {
            }
        }

        HelperGeneric.perf_log(TAG, "peers:db-enrich n=" + group_peers_combined.size() + " +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        // 4. Push to UI (already perfectly sorted by the Comparator above!)
        for (group_list_peer peerl : group_peers_combined)
        {
            add_group_user(peerl.peer_pubkey, peerl.peer_num, peerl.peer_name, peerl.peer_connection_status,
                           peerl.self, peerl.notification_silent);
        }
        HelperGeneric.perf_log(TAG, "peers:add-group-users +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
    perf_t = SystemClock.elapsedRealtime();
        // remember what we built so unchanged refreshes can be skipped
        List<String> built_tuples = peer_list_tuples(mid_peers);
        last_peer_list_tuples = built_tuples;
        last_peer_list_fingerprint = peer_list_fingerprint(built_tuples, self_pubkey);
        last_peer_list_db_version = db_version_at_build_start;
        next_new_tag_expiry = new_tag_expiry;
        HelperGeneric.perf_log(TAG, "peers:persistent-branch:TOTAL +" + (SystemClock.elapsedRealtime() - perf_t0) + "ms");
    }

    // ---- extracted from bindPeerListPersistentMode ----
    private void sortPeerListEntries(String self_pubkey, List<MainActivity.MidPeerEntry> sorted_mid_peers)
    {
        try
        {
            String finalSelf_pubkey = self_pubkey;
            Collections.sort(sorted_mid_peers, new Comparator<MainActivity.MidPeerEntry>()
            {
                @Override
                public int compare(MainActivity.MidPeerEntry p1, MainActivity.MidPeerEntry p2)
                {
                    // --- TIER 1: Myself always first ---
                    boolean p1_self =
                            p1.identity_key_hex != null && p1.identity_key_hex.equalsIgnoreCase(finalSelf_pubkey);
                    boolean p2_self =
                            p2.identity_key_hex != null && p2.identity_key_hex.equalsIgnoreCase(finalSelf_pubkey);
                    if (p1_self && !p2_self)
                    {
                            return -1;
                    }
                    if (!p1_self && p2_self)
                    {
                            return 1;
                    }
                    if (p1_self && p2_self)
                    {
                            return 0;
                    }

                    // --- TIER 2: Online before Offline (0=NONE, 1=TCP, 2=UDP) ---
                    boolean p1_online = (p1.connection_status != 0);
                    boolean p2_online = (p2.connection_status != 0);
                    if (p1_online && !p2_online)
                    {
                            return -1;
                    }
                    if (!p1_online && p2_online)
                    {
                            return 1;
                    }

                    // --- TIER 3: Role order (FOUNDER=0, MOD=1, USER=2, OBSERVER=3) ---
                    if (p1.role != p2.role)
                    {
                        return Integer.compare(p1.role, p2.role);
                    }

                    // --- TIER 4: Alphabetical by nickname ---
                    String name1 = p1.nickname != null ? p1.nickname : "";
                    String name2 = p2.nickname != null ? p2.nickname : "";
                    return name1.compareToIgnoreCase(name2);
                }
            });
        }
        catch (Exception ignored)
        {
        }
    }

    /** Shows one tab: All shows the chat, the other tabs show their own list. */
    private void select_group_tab(int tab)
    {
        try
        {
            // a selection belongs to the view it was made in
            if (amode != null)
            {
                amode.finish();
            }
            if (tab == MessageListFragment.TAB_ALL)
            {
                reset_group_tabs_to_all();
                return;
            }
            chat_tabs.select(tab);
            chat_tab_panel.set_group(group_id);
            chat_tab_panel.show_tab(tab, -1);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Goes back to the normal chat view (All tab). */
    private void reset_group_tabs_to_all()
    {
        try
        {
            if (chat_tabs != null)
            {
                chat_tabs.select(MessageListFragment.TAB_ALL);
            }
            if ((chat_tab_panel != null) && chat_tab_panel.is_showing_tab())
            {
                chat_tab_panel.hide();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // search counter, "no result" state and empty chat card
    // ------------------------------------------------------------------

    private void bind_group_search_counter()
    {
        chat_search_counter = findViewById(R.id.chat_search_counter);
        chat_search_counter_text = (TextView) findViewById(R.id.chat_search_counter_text);
        findViewById(R.id.chat_search_prev).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                go_to_group_search_hit(search_hit_index - 1);
            }
        });
        findViewById(R.id.chat_search_next).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                go_to_group_search_hit(search_hit_index + 1);
            }
        });
    }

    /** Position of the first real message in the list (the paging row is skipped). */
    private int first_group_message_position()
    {
        final GroupMessagelistAdapter adapter = MainActivity.group_message_list_fragment.adapter;
        for (int i = 0; i < adapter.getItemCount(); i++)
        {
            final int type = adapter.getItemViewType(i);
            if ((type != Message_model.PAGING_OLDER) && (type != Message_model.PAGING_NEWER))
            {
                return i;
            }
        }
        return 0;
    }

    /** Moves to another search hit (1 based) and scrolls to it. */
    private void go_to_group_search_hit(int hit)
    {
        try
        {
            if ((hit < 1) || (hit > search_hit_count))
            {
                return;
            }
            search_hit_index = hit;
            show_group_search_counter();
            final int position = first_group_message_position() + hit - 1;
            GroupMessageListFragment.is_at_bottom = false;
            ((androidx.recyclerview.widget.LinearLayoutManager) MainActivity.group_message_list_fragment.
                    listingsView.getLayoutManager()).scrollToPositionWithOffset(position,
                                                                                ChatUI.dp(this, SEARCH_HIT_OFFSET_DP));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void show_group_search_counter()
    {
        chat_search_counter_text.setText(getString(R.string.chat_search_counter, search_hit_index, search_hit_count)
                                         + " " + getString(R.string.chat_search_counter_suffix));
        chat_search_counter.setVisibility(View.VISIBLE);
    }

    /** Shows "Searching ..." until the list of hits is loaded. */
    private void show_group_search_searching()
    {
        if (chat_search_counter != null)
        {
            chat_search_counter_text.setText(R.string.chat_search_searching);
            chat_search_counter.setVisibility(View.VISIBLE);
        }
    }

    /**
     * Called every time the message list was filled. Shows the search
     * counter, the "no messages found" state or the empty chat card.
     */
    private void update_group_list_overlays()
    {
        try
        {
            if ((chat_tab_panel == null) || (chat_search_counter == null))
            {
                return;
            }
            final GroupMessagelistAdapter adapter = MainActivity.group_message_list_fragment.adapter;
            int count = adapter.getItemCount() - first_group_message_position();
            if (count < 0)
            {
                count = 0;
            }
            final boolean searching = (group_search_messages_text != null) && (group_search_messages_text.length() > 0);
            if (searching)
            {
                if (count == 0)
                {
                    chat_search_counter.setVisibility(View.GONE);
                    chat_tab_panel.show_message_over_list(R.drawable.chat_ic_empty_search,
                                                          getString(R.string.chat_search_none_title),
                                                          getString(R.string.chat_search_none_text,
                                                                    group_search_messages_text), false);
                    return;
                }
                search_hit_count = count;
                search_hit_index = count;
                show_group_search_counter();
                chat_tab_panel.hide();
                return;
            }
            chat_search_counter.setVisibility(View.GONE);
            if (count == 0)
            {
                chat_tab_panel.show_message_over_list(R.drawable.chat_ic_empty_chat,
                                                      getString(R.string.chat_empty_title),
                                                      getString(R.string.chat_group_empty_text), true);
            }
            else
            {
                chat_tab_panel.hide();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The group message list was filled: update the counts and the shown tab list. */
    private void on_group_list_loaded()
    {
        try
        {
            load_group_tab_counts();
            if ((chat_tab_panel != null) && chat_tab_panel.is_showing_tab())
            {
                chat_tab_panel.reload_quietly(-1);
                return;
            }
            update_group_list_overlays();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Redraws the shown tab list after the selection changed. With reload
     * (after a delete) the list and the tab counts are loaded again.
     */
    static void refresh_group_tab_panel(boolean reload)
    {
        try
        {
            final GroupMessageListActivity a = MainActivity.group_message_list_activity;
            if ((a != null) && (a.chat_tab_panel != null))
            {
                a.chat_tab_panel.refresh_selection();
                // only files can be selected in the tabs: "Copy" (text) makes no sense there
                if (amode != null)
                {
                    final android.view.MenuItem copy = amode.getMenu().findItem(R.id.action_copy);
                    if (copy != null)
                    {
                        copy.setVisible(!a.chat_tab_panel.is_showing_tab());
                    }
                }
                if (reload)
                {
                    if (a.chat_tab_panel.is_showing_tab())
                    {
                        a.chat_tab_panel.reload_quietly(-1);
                    }
                    a.load_group_tab_counts();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Counts the Media, Files and Voice messages of this group in the
     * background and puts the numbers on the tabs.
     */
    private void load_group_tab_counts()
    {
        final String gid = group_id;
        if ((gid == null) || gid.equals("-1"))
        {
            // group not known yet: keep the grey pills, do not show 0
            return;
        }
        final int generation = tab_counts_generation.incrementAndGet();
        final Context app_context = getApplicationContext();
        new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    final int[] counts = new int[4];
                    for (GroupMessage gm : ChatTabPanel.query_group_files(gid))
                    {
                        counts[MessageListFragment.tab_of_file_message(app_context,
                                                                       ChatTabPanel.message_from_group(gm))]++;
                    }
                    runOnUiThread(new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            // only the newest count may be shown, an older one may be stale
                            if ((chat_tabs != null) && (generation == tab_counts_generation.get()))
                            {
                                chat_tabs.set_counts(counts[MessageListFragment.TAB_MEDIA],
                                                     counts[MessageListFragment.TAB_FILES],
                                                     counts[MessageListFragment.TAB_VOICE]);
                            }
                        }
                    });
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        }, "group_tab_counts").start();
    }

    @Override
    protected void onDestroy()
    {
        // only remove our own hook, a newer group chat screen may have set its own already
        if (GroupMessageListFragment.on_list_loaded == list_loaded_hook)
        {
            GroupMessageListFragment.on_list_loaded = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onPause()
    {
        Log.i(TAG, "onPause");
        super.onPause();
        if (chat_tab_panel != null)
        {
            chat_tab_panel.stop_playing();
        }

        ml_button_recaudio.setImageResource(R.drawable.chat_ic_mic);
        ml_button_recaudio.setBackgroundResource(R.drawable.chat_send_bg);
        ml_button_recaudio.setColorFilter(Color.WHITE);
        set_recording_pop_visibilty_s(false);
        ml_is_recording = false;
        ml_is_rec_ok = false;

        // Concept A: private mode is per visit. group_id is reset below,
        // so never carry a private recipient (and its composer styling)
        // over into the next chat shown by this activity instance.
        exit_private_mode();

        // HINT: here we leave the GroupMessageListActivity
        //       but it could be that we are starting the CallingActivity because there is an icoming call
        //       then this would reset the values for the incoming call :-(
        stop_group_video(this, !Callstate.get().incoming_one_on_one_call);
        closeCamera();
        MainActivity.group_message_list_fragment = null;
        MainActivity.group_message_list_activity = null;
        ngc_video_packet_last_incoming_ts = -1;
        NGC_Group_video_check_incoming_thread_running = false;
        try
        {
            NGC_Group_video_check_incoming_thread.interrupt();
        }
        catch (Exception e)
        {
        }
        ngc_purge_video_incoming_peer_list();
        ngc_incoming_video_peer_toggle_current_index = 0;
        flush_decoder = 1;
        // Log.i(TAG, "onPause:001:conf_id=" + conf_id);
        group_id = "-1";
        // Log.i(TAG, "onPause:002:conf_id=" + conf_id);
    }

    @Override
    protected void onStop()
    {
        try
        {
            na_set_audio_play_volume_percent(VALUE_100);
        }
        catch (Exception ee)
        {
            ee.printStackTrace();
        }

        if (emojiPopup != null)
        {
            emojiPopup.dismiss();
        }
        super.onStop();
        ml_button_recaudio.setImageResource(R.drawable.chat_ic_mic);
        ml_button_recaudio.setBackgroundResource(R.drawable.chat_send_bg);
        ml_button_recaudio.setColorFilter(Color.WHITE);
        ml_is_recording = false;
        ml_is_rec_ok = false;
    }

    @Override
    protected void onResume()
    {
        Log.i(TAG, "onResume");
        super.onResume();
        // the font size setting may have changed while we were away
        ChatUI.applyComposerFontSize(this);
        final long perf_t0 = SystemClock.elapsedRealtime();
        long perf_t = perf_t0;

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        // reset update trigger timestamp
        update_group_all_users_last_trigger_ts = 0;

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        stop_group_video(this, true);
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        closeCamera();
        HelperGeneric.perf_log(TAG, "group/act:onResume:video-stop+camera +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        ngc_video_packet_last_incoming_ts = -1;
        ngc_incoming_video_peer_toggle_current_index = 0;
        flush_decoder = 1;
        ngc_purge_video_incoming_peer_list();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        try
        {
            na_set_audio_play_volume_percent(PREF__audio_play_volume_percent);
            Log.i(TAG, "NGC:PREF__audio_play_volume_percent=" + PREF__audio_play_volume_percent);
        }
        catch (Exception ee)
        {
            ee.printStackTrace();
        }
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        // Log.i(TAG, "onResume:001:conf_id=" + conf_id);

        if (group_id.equals("-1"))
        {
            group_id = group_id_prev;
            // Log.i(TAG, "onResume:001:conf_id=" + conf_id);
        }

        // the group id is known only now: tell the tab panel and load the tab counts
        if (chat_tab_panel != null)
        {
            chat_tab_panel.set_group(group_id);
        }
        load_group_tab_counts();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        change_msg_notification(NOTIFICATION_EDIT_ACTION_REMOVE.value, group_id, null, null);
        HelperGeneric.perf_log(TAG, "group/act:onResume:notification-remove +" + (SystemClock.elapsedRealtime() - perf_t) + "ms");
        perf_t = SystemClock.elapsedRealtime();
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        MainActivity.group_message_list_activity = this;
        wakeup_tox_thread("UI_GROUPVIEW");
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        NGC_Group_video_check_incoming_thread = new Thread()
        {
            @Override
            public void run()
            {
                Log.i(TAG, "NGC_Group_video_check_incoming_thread:starting ...");
                Log.i(TAG, "NGC_Group_video_check_incoming_thread_running:true:003");
                while (NGC_Group_video_check_incoming_thread_running)
                {
                    try
                    {
                        // Log.i(TAG, "NGC_Group_video_check_incoming_thread:running --=> " + (ngc_video_packet_last_incoming_ts + (2 * 1000)) + " " + System.currentTimeMillis());
                        ngc_update_video_incoming_peer_list_ts();
                        if ((ngc_video_packet_last_incoming_ts + (2 * VALUE_1000)) < System.currentTimeMillis())
                        {
                            if (sending_video_to_group)
                            {
                            }
                            else
                            {
                                ngc_set_video_call_icon(NGC_VIDEO_ICON_STATE_INACTIVE);
                            }
                        }
                        else
                        {
                            if (sending_video_to_group)
                            {
                            }
                            else
                            {
                                ngc_set_video_call_icon(NGC_VIDEO_ICON_STATE_INCOMING);
                            }
                        }

                        if (sending_video_to_group)
                        {
                            String peer_name_txt = "";
                            if (!lookup_ngc_incoming_video_peer_list.isEmpty())
                            {
                                peer_name_txt = tox_group_peer_get_name__wrapper(group_id,
                                                                                 ngc_video_showing_video_from_peer_pubkey);
                                if ((peer_name_txt == null) || (peer_name_txt.equals("")) ||
                                    (peer_name_txt.equals("-1")))
                                {
                                    peer_name_txt = "Unknown";
                                }
                            }
                            if (lookup_ngc_incoming_video_peer_list.isEmpty())
                            {
                                ngc_set_video_info_text("streams:0");
                            }
                            else
                            {
                                ngc_set_video_info_text(
                                        "streams:" + lookup_ngc_incoming_video_peer_list.size() + "\n" + peer_name_txt);
                            }
                        }

                        try
                        {
                            Thread.sleep(SLEEP_MS_2000);
                        }
                        catch (Exception e)
                        {
                            // e.printStackTrace();
                        }
                    }
                    catch (Exception e)
                    {
                        // e.printStackTrace();
                    }
                }
                Log.i(TAG, "NGC_Group_video_check_incoming_thread:finished");
            }
        };
        NGC_Group_video_check_incoming_thread_running = true;
        NGC_Group_video_check_incoming_thread.start();

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }


        if (PREF__X_persistent_peerlist)
        {
            // load the peerlist from middle ware initially
            android_tox_callback_group_mid_peer_list_changed_cb(group_id);
        }
        else
        {
            try
            {
                update_group_all_users();
            }
            catch (Exception e)
            {
            }

        }
        HelperGeneric.perf_log(TAG, "group/act:onResume:TOTAL +" + (SystemClock.elapsedRealtime() - perf_t0) + "ms");
    }

    static void set_recording_pop_text_s(final String t)
    {
        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    if (audio_rec_popup_time != null)
                    {
                        audio_rec_popup_time.setText(t);
                    }
                }
                catch (Exception e)
                {
                }
            }
        };

        if (group_handler_s != null)
        {
            group_handler_s.post(myRunnable);
        }
    }

    static void set_recording_pop_visibilty_s(final boolean visible)
    {
        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    if (audio_rec_popup_container != null)
                    {
                        if (visible)
                        {
                            audio_rec_popup_container.setVisibility(View.VISIBLE);
                        }
                        else
                        {
                            audio_rec_popup_container.setVisibility(View.GONE);
                        }
                    }
                }
                catch (Exception e)
                {
                }
            }
        };

        if (group_handler_s != null)
        {
            group_handler_s.post(myRunnable);
        }
    }

    private void setUpEmojiPopup()
    {
        emojiPopup = EmojiPopup.Builder.fromRootView(rootView).setOnEmojiBackspaceClickListener(
                new OnEmojiBackspaceClickListener()
                {
                    @Override
                    public void onEmojiBackspaceClick(View v)
                    {

                    }

                }).setOnEmojiPopupShownListener(new OnEmojiPopupShownListener()
        {
            @Override
            public void onEmojiPopupShown()
            {
                // emoji picker is open -> the button now opens the text keyboard
                ChatUI.setEmojiPickerOpen(insert_emoji, true);
            }
        }).setOnSoftKeyboardOpenListener(new OnSoftKeyboardOpenListener()
        {
            @Override
            public void onKeyboardOpen(@Px final int keyBoardHeight)
            {
                // text keyboard is back -> show the smiley again
                ChatUI.setEmojiPickerOpen(insert_emoji, false);
            }
        }).setOnEmojiPopupDismissListener(new OnEmojiPopupDismissListener()
        {
            @Override
            public void onEmojiPopupDismiss()
            {
                // back to the text keyboard -> the button opens the emoji picker
                ChatUI.setEmojiPickerOpen(insert_emoji, false);
            }
        }).setOnSoftKeyboardCloseListener(new OnSoftKeyboardCloseListener()
        {
            @Override
            public void onKeyboardClose()
            {
                // Log.d(TAG, "Closed soft keyboard");
            }
        }).build(ml_new_group_message);
    }

    String get_current_group_id()
    {
        return group_id;
    }

    public void set_group_connection_status_icon()
    {
        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    if (is_group_we_left(group_id_prev))
                    {
                        ml_icon.setImageResource(R.drawable.circle_pink);
                    }
                    else
                    {
                        if (is_group_active(group_id_prev))
                        {
                            if (tox_group_is_connected(tox_group_by_groupid__wrapper(group_id_prev)) ==
                                TRIFAGlobals.TOX_GROUP_CONNECTION_STATUS.TOX_GROUP_CONNECTION_STATUS_CONNECTED.value)
                            {
                                ml_icon.setImageResource(R.drawable.circle_green);
                            }
                            else
                            {
                                ml_icon.setImageResource(R.drawable.circle_orange);
                            }
                        }
                        else
                        {
                            ml_icon.setImageResource(R.drawable.circle_red);
                        }
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        };

        if (main_handler_s != null)
        {
            main_handler_s.post(myRunnable);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event)
    {
        if (event.getAction() == KeyEvent.ACTION_DOWN)
        {
            switch (event.getKeyCode())
            {
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    if (!event.isShiftPressed())
                    {
                        // Log.i(TAG, "dispatchKeyEvent:KEYCODE_ENTER");
                        send_message_onclick(null);
                        return true;
                    }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    public static void add_quote_group_message_text(final String quote_text)
    {
        Runnable myRunnable = new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    if ((ml_new_group_message.getText().toString() == null) ||
                        (ml_new_group_message.getText().toString().length() == 0))
                    {
                        ml_new_group_message.append(TEXT_QUOTE_STRING_1 + quote_text + TEXT_QUOTE_STRING_2 + "\n");
                    }
                    else
                    {
                        String old_text = ml_new_group_message.getText().toString();
                        ml_new_group_message.setText("");
                        // need to do it this way, or else the text input cursor will not be in the correct place
                        ml_new_group_message.append(
                                old_text + "\n" + TEXT_QUOTE_STRING_1 + quote_text + TEXT_QUOTE_STRING_2 + "\n");
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    Log.i(TAG, "add_quote_message_text:EE01:" + e.getMessage());
                }
            }
        };

        if (group_handler_s != null)
        {
            group_handler_s.post(myRunnable);
        }
    }

    // Concept A: enter private composer mode for the picked peer. The
    // composer styling (banner, border, hint, send button) is applied by
    // ChatUI.applyGroupPrivateComposer via the composer update hook.
    void enter_private_mode(String peer_pubkey, String peer_name)
    {
        if ((peer_pubkey == null) || (peer_pubkey.length() < VALUE_10))
        {
            return;
        }
        if ("-1".equals(group_id))
        {
            // chat already left (onPause): no private recipient without a group
            return;
        }
        // safety: a draft written for one peer must never be sent to a
        // different peer, so clear the input only when the recipient really
        // changes. Picking the same peer again keeps the draft.
        if ((private_target_pubkey != null) && (!private_target_pubkey.equals(peer_pubkey)))
        {
            ml_new_group_message.setText("");
        }

        private_target_pubkey = peer_pubkey;
        private_target_name = peer_name;
        if (composer_update != null)
        {
            composer_update.run();
        }
        try
        {
            ml_new_group_message.requestFocus();
        }
        catch (Exception ignored)
        {
        }
    }

    /**
     * Back to normal group sending.
     *
     * This is called from exactly two places:
     *   1. the X on the "Private to ..." banner
     *   2. onPause(), when the user leaves this chat
     * In particular it is NOT called when the recipient goes offline: the
     * selection stays locked so the user can keep writing and retry.
     */
    void exit_private_mode()
    {
        private_target_pubkey = null;
        private_target_name = null;
        if (composer_update != null)
        {
            composer_update.run();
        }
    }

    // FLOW msg-group | out | ui | send button -> tox_group_send_message + DB GroupMessage
    synchronized public void send_message_onclick(View view)
    {
        // Log.i(TAG,"send_message_onclick:---start");

        // Empty composer + attach icon: open the image picker. The picked
        // images are confirmed in GroupImageSendConfirm before any send.
        if ((attachemnt_instead_of_send) && (private_target_pubkey == null) && (view != null))
        {
            send_attatchment(view);
            return;
        }

        String msg = "";
        try
        {
            // send typed message to friend
            msg = ml_new_group_message.getText().toString().substring(0, (int) Math.min(tox_max_message_length(),
                                                                                        ml_new_group_message.getText().toString().length()));

            try
            {
                GroupMessage m = new GroupMessage();
                m.is_new = false; // own messages are always "not new"
                m.tox_group_peer_pubkey = tox_group_self_get_public_key(
                        tox_group_by_groupid__wrapper(group_id)).toUpperCase();
                m.direction = 1; // msg sent
                m.TOX_MESSAGE_TYPE = 0;
                m.read = true; // !!!! there is not "read status" with conferences in Tox !!!!
                m.tox_group_peername = null;
                // Concept A: with a private recipient selected the note goes
                // only to that peer, never to the whole group.
                final boolean private_send = (private_target_pubkey != null);
                m.private_message = private_send ? 1 : 0;
                m.sent_privately_to_tox_group_peer_pubkey = private_send ? private_target_pubkey : null;
                m.group_identifier = group_id;
                m.TRIFA_MESSAGE_TYPE = TRIFA_MSG_TYPE_TEXT.value;
                m.sent_timestamp = System.currentTimeMillis();
                m.rcvd_timestamp = System.currentTimeMillis(); // since we do not have anything better assume "now"
                m.text = msg;
                m.was_synced = false;
                m.TRIFA_SYNC_TYPE = TRIFAGlobals.TRIFA_SYNC_TYPE.TRIFA_SYNC_TYPE_NONE.value;

                m.tox_group_peer_role = -1;
                try
                {
                    int peer_role_get = tox_group_self_get_role(tox_group_by_groupid__wrapper(group_id));
                    if (peer_role_get >= 0)
                    {
                        m.tox_group_peer_role = peer_role_get;
                    }

                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                if ((msg != null) && (!msg.equalsIgnoreCase("")))
                {
                    // -1 means "not sent". The tox call can also throw (for
                    // example when the recipient disappeared between the
                    // check and the send), so both cases end up here as -1
                    // and are reported to the user below.
                    long message_id = -1;
                    try
                    {
                        if (private_send)
                        {
                            message_id = tox_group_send_private_message_by_peerpubkey(
                                    tox_group_by_groupid__wrapper(group_id), private_target_pubkey, 0, msg);
                        }
                        else
                        {
                            // FLOW msg-group | out | nat | tox_group_send_message
                            message_id = tox_group_send_message(tox_group_by_groupid__wrapper(group_id), 0, msg);
                        }
                    }
                    catch (Exception send_error)
                    {
                        send_error.printStackTrace();
                        message_id = -1;
                    }
                    // Log.i(TAG, "tox_group_send_message:result=" + message_id + " m=" + m);
                    if (PREF__X_battery_saving_mode)
                    {
                        Log.i(TAG, "global_last_activity_for_battery_savings_ts:001:*PING*");
                    }
                    global_last_activity_for_battery_savings_ts = System.currentTimeMillis();
                    global_last_activity_for_battery_savings_reason = "SEND_NGC_MSG";


                    if (message_id > -1)
                    {
                        // message was sent OK
                        m.message_id_tox = fourbytes_of_long_to_hex(message_id);
                        // Log.i(TAG, "message_id_tox=" + m.message_id_tox + " message_id=" + message_id);
                        // TODO: m.msg_id_hash = hex(peerpubkey + message_id)
                        insert_into_group_message_db(m, true);
                        ml_new_group_message.setText("");
                        // keep the private recipient selected after sending,
                        // so several private notes can be sent back and forth
                        // without re-picking the peer; the banner X exits
                    }
                    else if (private_send)
                    {
                        // Most likely the recipient went offline. Keep the
                        // text and the locked recipient so the user can
                        // retry, and say clearly that it did not work.
                        display_toast(getString(R.string.chat_private_send_failed), false, 0);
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

    /**
     * Single-image entry point: ask before sending. Batch callers (ShareActivity
     * and the in-group picker) show one GroupImageSendConfirm sheet for the whole
     * selection and then call add_attachment_ngc_unchecked directly.
     */
    static void add_attachment_ngc(Context c, Intent data, Intent orig_intent, String groupid_local, boolean activity_group_num)
    {
        if ((c instanceof AppCompatActivity) && (data != null) && (data.getData() != null))
        {
            final List<Uri> uris = Collections.singletonList(data.getData());
            GroupImageSendConfirm.show((AppCompatActivity) c, groupid_local, uris,
                                       () -> add_attachment_ngc_unchecked(c, data, orig_intent, groupid_local,
                                               activity_group_num),
                                       null);
            return;
        }

        add_attachment_ngc_unchecked(c, data, orig_intent, groupid_local, activity_group_num);
    }

    static void add_attachment_ngc_unchecked(Context c, Intent data, Intent orig_intent, String groupid_local, boolean activity_group_num)
    {
        Log.i(TAG, "add_attachment:001");

        try
        {
            String fileName = null;

            try
            {
                DocumentFile documentFile = DocumentFile.fromSingleUri(c, data.getData());

                fileName = documentFile.getName();
                // Log.i(TAG, "file_attach_for_send:documentFile:fileName=" + fileName);
                // Log.i(TAG, "file_attach_for_send:documentFile:fileLength=" + documentFile.length());

                ContentResolver cr = c.getApplicationContext().getContentResolver();
                Cursor metaCursor = cr.query(data.getData(), null, null, null, null);
                if (metaCursor != null)
                {
                    try
                    {
                        if (metaCursor.moveToFirst())
                        {
                            metaCursor.getString(0);  // kept for side effects (was assigned to unused variable "file_path")
                            // Log.i(TAG, "file_attach_for_send:metaCursor_path:fp=" + file_path);
                            // Log.i(TAG, "file_attach_for_send:metaCursor_path:column names=" +
                            //            metaCursor.getColumnNames().length);
                            int j;
                            for (j = 0; j < metaCursor.getColumnNames().length; j++)
                            {
                                // Log.i(TAG, "file_attach_for_send:metaCursor_path:column name=" +
                                //           metaCursor.getColumnName(j));
                                // Log.i(TAG,
                                //       "file_attach_for_send:metaCursor_path:column data=" + metaCursor.getString(j));
                                if (!(metaCursor.getColumnName(j).equals(DocumentsContract.Document.COLUMN_DISPLAY_NAME)))
                                {
                                    continue;
                                }
                                if (!(metaCursor.getString(j) != null))
                                {
                                    continue;
                                }
                                if (!(metaCursor.getString(j).length() > 0))
                                {
                                    continue;
                                }
                                fileName = metaCursor.getString(j);
                                // Log.i(TAG, "file_attach_for_send:filename new=" + fileName);



                            }
                        }
                    }
                    finally
                    {
                        metaCursor.close();
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            final String fileName_ = fileName;

            if (fileName_ != null)
            {
                if (activity_group_num)
                {
                    Log.i(TAG, "add_outgoing_file:activity_group_num:true");
                    final Thread t = new Thread()
                    {
                        @Override
                        public void run()
                        {
                            if (groupid_local.equals("-1"))
                            {
                                // ok, we need to wait for onResume to finish and give us the friendnum
                                Log.i(TAG,
                                      "add_outgoing_file:ok, we need to wait for onResume to finish and give us the friendnum");
                                long loop = 0;
                                while (loop < 100)
                                {
                                    loop++;
                                    try
                                    {
                                        Thread.sleep(20);
                                    }
                                    catch (InterruptedException e)
                                    {
                                        e.printStackTrace();
                                    }

                                    if (!(MainActivity.group_message_list_activity != null))
                                    {
                                        continue;
                                    }
                                    if (!(!MainActivity.group_message_list_activity.get_current_group_id().equals(
                                            "-1")))
                                    {
                                        continue;
                                    }
                                    // got friendnum
                                    Log.i(TAG, "add_outgoing_file:got groupnum");
                                    break;


                                }

                                loop = 0;
                                while (loop < 1000)
                                {
                                    loop++;
                                    try
                                    {
                                        Thread.sleep(20);
                                    }
                                    catch (InterruptedException e)
                                    {
                                        e.printStackTrace();
                                    }

                                    if (!(oncreate_finished))
                                    {
                                        continue;
                                    }
                                    Log.i(TAG, "add_outgoing_file:oncreate_finished");
                                    break;

                                }
                            }

                            try
                            {
                                Thread.sleep(50);
                            }
                            catch (InterruptedException e)
                            {
                                e.printStackTrace();
                            }

                            if (MainActivity.group_message_list_activity != null)
                            {
                                if (!MainActivity.group_message_list_activity.get_current_group_id().equals("-1"))
                                {
                                    // sorry, still no friendnum
                                    Log.i(TAG, "add_outgoing_file:sorry, still no groupnum");
                                    return;
                                }
                            }
                            Log.i(TAG, "add_outgoing_file:add_outgoing_file:thread_01");
                            add_outgoing_file(c, MainActivity.group_message_list_activity.get_current_group_id(),
                                              data.getData().toString(), fileName_, data.getData(), 0, false,
                                              activity_group_num, false);
                        }
                    };
                    t.start();
                }
                else
                {
                    Log.i(TAG, "add_outgoing_file:activity_group_num:FALSE");
                    final Thread t2 = new Thread()
                    {
                        @Override
                        public void run()
                        {
                            Log.i(TAG, "add_outgoing_file:add_outgoing_file:thread_02");

                            long loop = 0;
                            while (loop < 100)
                            {
                                loop++;
                                try
                                {
                                    Thread.sleep(20);
                                }
                                catch (InterruptedException e)
                                {
                                    e.printStackTrace();
                                }

                                if (!(MainActivity.group_message_list_activity != null))
                                {
                                    continue;
                                }
                                if (!(!MainActivity.group_message_list_activity.get_current_group_id().equals("-1")))
                                {
                                    continue;
                                }
                                // got friendnum
                                Log.i(TAG, "add_outgoing_file:got groupnum:02");
                                break;


                            }

                            loop = 0;
                            while (loop < 1000)
                            {
                                loop++;
                                try
                                {
                                    Thread.sleep(20);
                                }
                                catch (InterruptedException e)
                                {
                                    e.printStackTrace();
                                }

                                if (!(oncreate_finished))
                                {
                                    continue;
                                }
                                Log.i(TAG, "add_outgoing_file:oncreate_finished:02");
                                break;

                            }
                            add_outgoing_file(c, groupid_local, data.getData().toString(), fileName_, data.getData(), 0,
                                              false, activity_group_num, false);
                        }
                    };
                    t2.start();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "select_file:22:EE1:" + e.getMessage());
        }
    }

    static boolean onClick_message_helper(final View v, boolean is_selected, final GroupMessage message_)
    {
        try
        {
            if (is_selected)
            {
                ChatUI.select(v, false);
                is_selected = false;
                selected_group_messages.remove(message_.id);
                selected_group_messages_text_only.remove(message_.id);
                selected_group_messages_incoming_file.remove(message_.id);
                // show save when all selected rows are files, incoming or
                // outgoing (same test as the share action)
                if ((!selected_group_messages.isEmpty()) && selected_group_messages_text_only.isEmpty())
                {
                    amode_save_menu_item.setVisible(true);
                }
                else
                {
                    amode_save_menu_item.setVisible(false);
                }

                ToolbarActionMode.update_share_menu_visibility(amode);

                if (selected_group_messages.size() == 1)
                {
                    amode_info_menu_item.setVisible(true);
                    ToolbarActionMode.update_fullscreen_menu_visibility(amode);
                }
                else
                {
                    amode_info_menu_item.setVisible(false);
                    ToolbarActionMode.update_fullscreen_menu_visibility(amode);
                }

                if (selected_group_messages.isEmpty())
                {
                    // last item was de-selected
                    amode.finish();
                }
                else
                {
                    if (amode != null)
                    {
                        amode.setTitle(MainActivity.context_s.getString(R.string.chat_selected, selected_group_messages.size()));
                    }
                }
            }
            else
            {
                if (!selected_group_messages.isEmpty())
                {
                    ChatUI.select(v, true);
                    is_selected = true;
                    selected_group_messages.add(message_.id);

                    if (message_.TRIFA_MESSAGE_TYPE == TRIFA_MSG_TYPE_TEXT.value)
                    {
                        selected_group_messages_text_only.add(message_.id);
                    }
                    else if (message_.TRIFA_MESSAGE_TYPE == TRIFA_MSG_FILE.value)
                    {
                        if (message_.direction == 0)
                        {
                            selected_group_messages_incoming_file.add(message_.id);
                        }
                    }

                    // show save when all selected rows are files, incoming or
                    // outgoing (same test as the share action)
                    if ((!selected_group_messages.isEmpty()) && selected_group_messages_text_only.isEmpty())
                    {
                        amode_save_menu_item.setVisible(true);
                    }
                    else
                    {
                        amode_save_menu_item.setVisible(false);
                    }

                    ToolbarActionMode.update_share_menu_visibility(amode);


                    if (selected_group_messages.size() == 1)
                    {
                        amode_info_menu_item.setVisible(true);
                        ToolbarActionMode.update_fullscreen_menu_visibility(amode);
                    }
                    else
                    {
                        amode_info_menu_item.setVisible(false);
                        ToolbarActionMode.update_fullscreen_menu_visibility(amode);
                    }

                    if (amode != null)
                    {
                        amode.setTitle(MainActivity.context_s.getString(R.string.chat_selected, selected_group_messages.size()));
                    }
                }
                else
                {
                    // nothing is selected: a tap opens the message sheet
                    // (the tab lists call this without a row view)
                    if (v != null)
                    {
                        ChatMessageSheet.show_group(v.getContext(), v, message_);
                    }
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        GroupMessageListFragment.refresh_selection_marks();
        return is_selected;
    }

    static class long_click_message_return
    {
        boolean is_selected;
        boolean ret_value;
    }

    static GroupMessageListActivity.long_click_message_return onLongClick_message_helper(Context context, final View v, boolean is_selected, final GroupMessage message_)
    {
        GroupMessageListActivity.long_click_message_return ret = new GroupMessageListActivity.long_click_message_return();

        try
        {
            if (is_selected)
            {
                ret.is_selected = true;
            }
            else
            {
                if (selected_group_messages.isEmpty())
                {
                    try
                    {
                        final ToolbarActionMode callback = new ToolbarActionMode(context);
                        amode = MainActivity.group_message_list_activity.startSupportActionMode(callback);
                        amode_callback = callback;
                        // same select bar look as in the friend chat (header color, Material close)
                        ChatUI.styleActionMode(MainActivity.group_message_list_activity);
                        ChatUI.dimComposer(MainActivity.group_message_list_activity, true);
                        amode_save_menu_item = amode.getMenu().findItem(R.id.action_save);
                        amode_info_menu_item = amode.getMenu().findItem(R.id.action_info);
                        ChatUI.select(v, true);
                        ret.is_selected = true;
                        selected_group_messages.add(message_.id);

                        if (message_.TRIFA_MESSAGE_TYPE == TRIFA_MSG_TYPE_TEXT.value)
                        {
                            selected_group_messages_text_only.add(message_.id);
                        }
                        else if (message_.TRIFA_MESSAGE_TYPE == TRIFA_MSG_FILE.value)
                        {
                            if (message_.direction == 0)
                            {
                                selected_group_messages_incoming_file.add(message_.id);
                            }
                        }

                        // show save when all selected rows are files, incoming or
                        // outgoing (same test as the share action)
                        if ((!selected_group_messages.isEmpty()) && selected_group_messages_text_only.isEmpty())
                        {
                            amode_save_menu_item.setVisible(true);
                        }
                        else
                        {
                            amode_save_menu_item.setVisible(false);
                        }

                        ToolbarActionMode.update_share_menu_visibility(amode);


                        if (selected_group_messages.size() == 1)
                        {
                            amode_info_menu_item.setVisible(true);
                            ToolbarActionMode.update_fullscreen_menu_visibility(amode);
                        }
                        else
                        {
                            amode_info_menu_item.setVisible(false);
                            ToolbarActionMode.update_fullscreen_menu_visibility(amode);
                        }

                        if (amode != null)
                        {
                            amode.setTitle(MainActivity.context_s.getString(R.string.chat_selected, selected_group_messages.size()));
                        }
                        GroupMessageListFragment.refresh_selection_marks();
                        ret.ret_value = true;
                        return ret;
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        ret.ret_value = true;
        return ret;
    }

    @Override
    public void onBackPressed()
    {
        if (group_message_drawer.isDrawerOpen())
        {
            group_message_drawer.closeDrawer();
        }
        else if (findViewById(R.id.chat_search_bar).getVisibility() == View.VISIBLE)
            {
                findViewById(R.id.chat_search_close).performClick();
            }
        else
        {
            super.onBackPressed();
        }
    }

    synchronized void update_group_all_users()
    {
        // Log.i(TAG, "update_group_all_users:** CALL");
        long currentTime = System.currentTimeMillis();

        if (currentTime - update_group_all_users_last_trigger_ts >= INTERVAL_UPDATE_NGC_GROUP_ALL_USERS_MS)
        {
            update_group_all_users_last_trigger_ts = currentTime;
            // Log.i(TAG, "update_group_all_users:-> REAL");
            update_group_all_users_real();
        }
        else
        {
            long delta_t_ms = currentTime - update_group_all_users_last_trigger_ts;
            // Log.i(TAG, "update_group_all_users:  TRIG delta ms=" + delta_t_ms);
            long trigger_in_ms_again = INTERVAL_UPDATE_NGC_GROUP_ALL_USERS_MS - delta_t_ms;
            if ((trigger_in_ms_again < 1) || (trigger_in_ms_again > (INTERVAL_UPDATE_NGC_GROUP_ALL_USERS_MS + 1)))
            {
                trigger_in_ms_again = INTERVAL_UPDATE_NGC_GROUP_ALL_USERS_MS;
            }
            final long trigger_in_ms_again_ = trigger_in_ms_again + 2;
            final Thread thread = new Thread(() ->
            {
                try
                {
                    Thread.sleep(trigger_in_ms_again_);
                    // Log.i(TAG, "update_group_all_users:__ CALL from Trigger");
                    update_group_all_users();
                }
                catch (InterruptedException e)
                {
                    e.printStackTrace();
                }
            });
            thread.start();
        }
    }

    void update_group_all_users_real()
    {
        try
        {
            set_peer_count_header();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            set_peer_names_and_avatars();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    synchronized void remove_group_all_users()
    {
        // any full clear invalidates the skip-if-unchanged fingerprint
        last_peer_list_fingerprint = null;
        last_peer_list_tuples = null;
        try
        {
            Runnable myRunnable = new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        lookup_peer_listnum_pubkey.clear();
                        group_message_drawer.removeAllItems();
                        // heading: "Participants  5 online · 12 offline"
                        group_message_drawer.addItem(new com.mikepenz.materialdrawer.model.SectionDrawerItem().
                                withName(getString(R.string.chat_participants) + "   " +
                                         getString(R.string.chat_participants_counts, participants_online,
                                                   participants_offline)).
                                withTextColor(ChatUI.textColor(GroupMessageListActivity.this)).
                                withDivider(false));
                    }
                    catch (Exception e2)
                    {
                        e2.printStackTrace();
                    }
                }
            };

            // post the removal directly to the UI queue. additions (add_group_user) are posted
            // to the SAME queue afterwards, so FIFO already guarantees remove-before-add.
            // the old thread + Thread.sleep(120) + t.join() "sync hack" blocked every caller
            // for 120ms (measured via PERF logs) and, on the UI thread, even delayed the
            // removal itself because the looper was blocked in join().
            if (group_handler_s != null)
            {
                group_handler_s.post(myRunnable);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "remove_group_user:EE:" + e.getMessage());
        }
    }

    synchronized void remove_group_user(String peer_pubkey)
    {
        // TODO: write me
    }

    /** Online dot shown on the right of a participant row. */
    private static final String PEER_ONLINE_DOT = "\u25CF";

    /** Role characters used in the participant list names (see ToxVars.Tox_Group_Role.value_char). */
    private static final String PEER_ROLE_CHARS = "FMu_x";

    /**
     * Splits a participant list name like "F Alice :3: abcdef" into
     * { role char, display name }. Names without a role give "" as role.
     */
    static String[] split_peer_list_name(String name)
    {
        String role = "";
        String display = (name == null) ? "" : name;
        try
        {
            if ((display.length() > 2) && (display.charAt(1) == ' ') &&
                (PEER_ROLE_CHARS.indexOf(display.charAt(0)) >= 0))
            {
                role = display.substring(0, 1);
                display = display.substring(2);
            }
            final int number_start = display.lastIndexOf(" :");
            if (number_start > 0)
            {
                display = display.substring(0, number_start);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return new String[]{role, display};
    }

    synchronized void add_group_user(final String peer_pubkey, final long peernum, String name, int connection_status, boolean self, boolean notification_silent)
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
                        ConferenceCustomDrawerPeerItem new_item = null;
                        boolean have_avatar_for_pubkey = false;

                        try
                        {
                            // a dot on the right: teal = online, grey = offline
                            int dot_color = ChatUI.color(GroupMessageListActivity.this, R.color.chat_delivery_direct);
                            if (connection_status == ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE.value)
                            {
                                dot_color = ChatUI.color(GroupMessageListActivity.this, R.color.chat_ft_track);
                            }
                            // the list builds names like "F Alice :3: abcdef" (role, name, peer
                            // number, key); the row shows name, short key and role separately
                            final String[] role_and_name = split_peer_list_name(name);

                            new_item = new ConferenceCustomDrawerPeerItem(have_avatar_for_pubkey,
                                                                          peer_pubkey).withIdentifier(
                                    peernum).withName(name).withBadge(PEER_ONLINE_DOT).withBadgeStyle(
                                    new BadgeStyle().withTextColor(dot_color).withColor(
                                            Color.TRANSPARENT)).withGroupPeer(role_and_name[1], role_and_name[0]).
                                    withGroupDotColor(dot_color).
                                    withOnDrawerItemClickListener(
                                    new Drawer.OnDrawerItemClickListener()
                                    {
                                        @Override
                                        public boolean onItemClick(View view, int position, IDrawerItem drawerItem)
                                        {
                                            Intent intent = new Intent(view.getContext(),
                                                                       GroupPeerInfoActivity.class);
                                            intent.putExtra("peer_pubkey", peer_pubkey);
                                            intent.putExtra("group_id", group_id);
                                            view.getContext().startActivity(intent);
                                            return true;
                                        }
                                    });

                            if (self)
                            {
                                new_item.withTextColor(Color.parseColor("#FF5733"));
                            }
                            else if (notification_silent)
                            {
                                new_item.withTextColor(Color.parseColor("#d7b442"));
                            }
                            else
                            {
                                // the theme text color is black, also in dark mode
                                new_item.withTextColor(ChatUI.textColor(GroupMessageListActivity.this));
                            }
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                            new_item = new ConferenceCustomDrawerPeerItem(false, null).withIdentifier(
                                    peernum).withName(name).withIcon(
                                    GoogleMaterial.Icon.gmd_face).withOnDrawerItemClickListener(
                                    new Drawer.OnDrawerItemClickListener()
                                    {
                                        @Override
                                        public boolean onItemClick(View view, int position, IDrawerItem drawerItem)
                                        {
                                            /*
                                            Intent intent = new Intent(view.getContext(),
                                                                       ConferencePeerInfoActivity.class);
                                            intent.putExtra("peer_pubkey", peer_pubkey);
                                            intent.putExtra("group_id", group_id);
                                            intent.putExtra("offline", offline);
                                            view.getContext().startActivity(intent);
                                            */
                                            return true;
                                        }
                                    });
                        }

                        // Log.i(TAG, "conference_message_drawer.addItem:1:" + name3 + ":" + peernum);
                        group_message_drawer.addItem(new_item);
                    }
                    catch (Exception e2)
                    {
                        e2.printStackTrace();
                        Log.i(TAG, "add_group_user:EE2:" + e2.getMessage());
                    }
                }
            };

            // post the peer add/update directly to the UI queue. the old thread + t.join()
            // per peer only serialized the posts and cost ~0.5-1ms each (PERF logs showed
            // 52-102ms for 121 peers). posting directly keeps the exact same FIFO order.
            if (group_handler_s != null)
            {
                group_handler_s.post(myRunnable);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "add_group_user:EE:" + e.getMessage());
        }
    }

    public void show_add_friend_group(View view)
    {
        Log.i(TAG, "show_add_friend_group");
        Intent intent = new Intent(this, FriendSelectSingleActivity.class);
        intent.putExtra("group_id", group_id);
        startActivityForResult(intent, SelectFriendSingleActivity_ID);
    }

    public void openCamera()
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        CameraManager manager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        try
        {
            if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
            {
                com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
            }
            String cameraId = manager.getCameraIdList()[0];
            try
            {
                if (ngc_active_camera_type == NGC_FRONT_CAMERA_USED)
                {
                    for (String cameraId_iter : manager.getCameraIdList())
                    {
                        CameraCharacteristics characteristics = manager.getCameraCharacteristics(cameraId_iter);
                        if (!(characteristics.get(CameraCharacteristics.LENS_FACING) ==
                            CameraCharacteristics.LENS_FACING_FRONT))
                        {
                            continue;
                        }
                        cameraId = cameraId_iter;

                    }
                }
                else
                {
                    for (String cameraId_iter : manager.getCameraIdList())
                    {
                        CameraCharacteristics characteristics = manager.getCameraCharacteristics(cameraId_iter);
                        if (!(characteristics.get(CameraCharacteristics.LENS_FACING) ==
                            CameraCharacteristics.LENS_FACING_BACK))
                        {
                            continue;
                        }
                        cameraId = cameraId_iter;

                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
            {
                com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
            }
            CameraCharacteristics characteristics = manager.getCameraCharacteristics(cameraId);
            StreamConfigurationMap map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size[] outputSizes = map.getOutputSizes(ImageFormat.YUV_420_888);
            Size selectedSize = chooseOptimalSize(outputSizes, CAMERAX_NGC_IMAGE_WIDTH, CAMERAX_NGC_IMAGE_HEIGHT);
            mImageReader = ImageReader.newInstance(selectedSize.getWidth(), selectedSize.getHeight(),
                                                   ImageFormat.YUV_420_888, CAMERAX_NGC_CAPTURE_MAX_IMAGES);
            mImageReader.setOnImageAvailableListener(mOnImageAvailableListener, mBackgroundHandler);
            manager.openCamera(cameraId, mStateCallback, mBackgroundHandler);
            if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
            {
                com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
            }
        }
        catch (CameraAccessException e)
        {
            e.printStackTrace();
            if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
            {
                com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
            }
        }
        catch (Exception e2)
        {
            e2.printStackTrace();
            if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
            {
                com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
            }
        }
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    private final CameraDevice.StateCallback mStateCallback = new CameraDevice.StateCallback()
    {
        @Override
        public void onOpened(CameraDevice camera)
        {
            mCameraDevice = camera;
            createCaptureSession();
        }

        @Override
        public void onDisconnected(CameraDevice camera)
        {
            camera.close();
            mCameraDevice = null;
        }

        @Override
        public void onError(CameraDevice camera, int error)
        {
            camera.close();
            mCameraDevice = null;
        }
    };

    private void createCaptureSession()
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        try
        {
            Surface surface = mImageReader.getSurface();
            CaptureRequest.Builder captureRequestBuilder = mCameraDevice.createCaptureRequest(
                    CameraDevice.TEMPLATE_PREVIEW);
            captureRequestBuilder.addTarget(surface);
            mCameraDevice.createCaptureSession(Arrays.asList(surface), new CameraCaptureSession.StateCallback()
            {
                @Override
                public void onConfigured(CameraCaptureSession session)
                {
                    mCaptureSession = session;
                    startPreview();
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession session)
                {
                    // Handle configuration failure
                }
            }, mBackgroundHandler);
        }
        catch (CameraAccessException e)
        {
            e.printStackTrace();
        }
        catch (Exception e2)
        {
            e2.printStackTrace();
        }

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    private void startPreview()
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        try
        {
            CaptureRequest.Builder captureRequestBuilder = mCameraDevice.createCaptureRequest(
                    CameraDevice.TEMPLATE_PREVIEW);
            captureRequestBuilder.addTarget(mImageReader.getSurface());
            mCaptureSession.setRepeatingRequest(captureRequestBuilder.build(), null, mBackgroundHandler);
        }
        catch (CameraAccessException e)
        {
            e.printStackTrace();
        }
        catch (Exception e2)
        {
            e2.printStackTrace();
        }

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    private final ImageReader.OnImageAvailableListener mOnImageAvailableListener = new ImageReader.OnImageAvailableListener()
    {
        @Override
        public void onImageAvailable(ImageReader reader)
        {
            try
            {
                if (ngc_video_off)
                {
                    return;
                }

                Image image = reader.acquireLatestImage();
                if (image == null)
                {
                    return;
                }

                if ((last_processed_camera_frame == -1) ||
                    ((last_processed_camera_frame + PREF__ngc_video_frame_delta_ms) < System.currentTimeMillis()))
                {
                    last_processed_camera_frame = System.currentTimeMillis();

                    image.getPlanes()[0].getRowStride();  // kept for side effects (was assigned to unused variable "yRowStride")
                    image.getPlanes()[1].getRowStride();  // kept for side effects (was assigned to unused variable "uRowStride")
                    image.getPlanes()[2].getRowStride();  // kept for side effects (was assigned to unused variable "vRowStride")
                    image.getPlanes()[0].getPixelStride();  // kept for side effects (was assigned to unused variable "ypixelStride")
                    int upixelStride = image.getPlanes()[1].getPixelStride();
                    int vpixelStride = image.getPlanes()[2].getPixelStride();
                    //Log.i(TAG, "yRowStride="+ yRowStride +  " uRowStride=" + uRowStride + " vRowStride=" + vRowStride +
                    //           " ypixelStride=" + ypixelStride + " upixelStride=" + upixelStride + " vpixelStride=" + vpixelStride);

                    ByteBuffer y_buffer = image.getPlanes()[0].getBuffer();
                    final int y_size_in_bytes = y_buffer.remaining();
                    byte[] y_data = new byte[y_size_in_bytes];
                    y_buffer.get(y_data);

                    ByteBuffer u_buffer = image.getPlanes()[1].getBuffer();
                    final int u_size_in_bytes = u_buffer.remaining();
                    byte[] u_data = new byte[u_size_in_bytes];
                    u_buffer.get(u_data);

                    ByteBuffer v_buffer = image.getPlanes()[2].getBuffer();
                    final int v_size_in_bytes = v_buffer.remaining();
                    byte[] v_data = new byte[v_size_in_bytes];
                    v_buffer.get(v_data);

                    if ((upixelStride == 2) && (vpixelStride == upixelStride))
                    {
                        for (int b = 1; b < (u_size_in_bytes / upixelStride); b++)
                        {
                            u_data[b] = u_data[b * upixelStride];
                            v_data[b] = v_data[b * vpixelStride];
                        }
                    }

                    // Process the captured YUV frame data
                    //Log.i(TAG, "IIIIIIIIII:camera_image:bytes=" + y_size_in_bytes + " " + u_size_in_bytes + " " +
                    //           v_size_in_bytes);

                    //ByteBuffer yuv_frame_data_buf = ByteBuffer.allocateDirect(y_size_in_bytes + u_size_in_bytes + v_size_in_bytes);
                    //yuv_frame_data_buf.rewind();
                    //
                    //yuv_frame_data_buf.put(y_data);
                    //yuv_frame_data_buf.put(u_data);
                    //yuv_frame_data_buf.put(v_data);

                    //y_buffer.rewind();
                    //u_buffer.rewind();
                    //v_buffer.rewind();

                    final byte[][] buf3 = {null};
                    byte[] buf2 = new byte[((640 * 480) * 3 / 2)];
                    buf3[0] = new byte[((640 * 480) * 3 / 2)];

                    final int off_u = 640 * 480;
                    final int off_v = (640 * 480) + (640 * 480) / 4;
                    //y_buffer.get(buf2, 0, 640 * 480);
                    //u_buffer.get(buf2, off_u, (640 * 480) / 4);
                    //v_buffer.get(buf2, off_v, (640 * 480) / 4);

                    System.arraycopy(y_data, 0, buf2, 0, off_u);
                    System.arraycopy(u_data, 0, buf2, off_u, (off_u / 4));
                    System.arraycopy(v_data, 0, buf2, off_v, (off_u / 4));

                    byte[] finalBuf = buf2;
                    Runnable myRunnable = new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            try
                            {
                                buf3[0] = YUV420rotate90(finalBuf, buf3[0], 640, 480);
                                if (ngc_active_camera_type == NGC_FRONT_CAMERA_USED)
                                {
                                    // rotate 180 degrees more
                                    byte[] buf4 = new byte[((640 * 480) * 3 / 2)];
                                    buf4 = YUV420rotate90(buf3[0], buf4, 480, 640);
                                    buf3[0] = YUV420rotate90(buf4, buf3[0], 640, 480);
                                }
                                //
                                // Native YUV to RGB conversion for own video.
                                // buf3[0] is tightly packed 480x640 YV12 after the Java rotation.
                                // We pass logical width=480, height=640, and tight strides (480, 240, 240).
                                convertYUVtoRGB_native(buf3[0], ngc_own_rgbPixels, 480, 640, 480, 240, 240);
                                ngc_own_video_frame_image.setPixels(ngc_own_rgbPixels, 0, 480, 0, 0, 480, 640);
                                ngc_video_own_view.setBitmap(ngc_own_video_frame_image);

                                final int y_bytes_ = 640 * 480;
                                final int uv_bytes_ = (640 / 2) * (480 / 2);
                                System.arraycopy(buf3[0], 0, y_buf__, 0, y_bytes_);
                                System.arraycopy(buf3[0], y_bytes_, u_buf__, 0, uv_bytes_);
                                System.arraycopy(buf3[0], y_bytes_ + uv_bytes_, v_buf__, 0, uv_bytes_);
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
                    };

                    if (main_handler_s != null)
                    {
                        main_handler_s.post(myRunnable);
                    }
                }
                else
                {
                    // Log.i(TAG, "IIIIIIIIII:camera_image:skip_frame");
                }
                image.close();
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    };

    public void closeCamera()
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }

        try
        {
            if (mCaptureSession != null)
            {
                mCaptureSession.close();
                mCaptureSession = null;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            if (mCameraDevice != null)
            {
                mCameraDevice.close();
                mCameraDevice = null;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            if (mImageReader != null)
            {
                mImageReader.close();
                mImageReader = null;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            flush_output_image();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    private void flush_output_image()
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        try
        {
            ngc_video_view.setBitmap(null);
        }
        catch (Exception e)
        {
        }
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    @SuppressLint("RestrictedApi")
    private Size chooseOptimalSize(Size[] choices, int width, int height)
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        try
        {
            List<Size> bigEnough = new ArrayList<>();
            for (Size option : choices)
            {
                if (!(option.getWidth() >= width && option.getHeight() >= height))
                {
                    continue;
                }
                bigEnough.add(option);

            }
            if (bigEnough.size() > 0)
            {
                if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
                {
                    com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
                }
                // Find the smallest size that's still >= requested dimensions
                Size smallest = bigEnough.get(0);
                for (Size option : bigEnough)
                {
                    if (!(option.getWidth() * option.getHeight() < smallest.getWidth() * smallest.getHeight()))
                    {
                        continue;
                    }
                    smallest = option;

                }
                return smallest;
            }
            else
            {
                if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
                {
                    com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
                }
                return choices[0];
            }
        }
        catch (Exception e)
        {
            if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
            {
                com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
            }
            return new Size(VALUE_640, VALUE_480);
        }
    }

    synchronized public static void stop_group_video(final Context c, boolean reset_call_values)
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        ngc_video_showing_video_from_peer_pubkey = "-1";
        NGC_Group_video_play_thread_running = false;
        NGC_Group_audio_record_thread_running = false;
        Log.i(TAG, "NGC_Group_video_play_thread_running:false:001");
        ngc_video_view_container.setVisibility(View.GONE);
        sending_video_to_group = false;

        // ---- stop audio stuff
        try
        {
            GroupGroupAudioService.stop_me(true, reset_call_values);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        // ---- stop audio stuff

        ngc_set_video_call_icon(NGC_VIDEO_ICON_STATE_INACTIVE);
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    public static void play_ngc_incoming_audio_frame(final long group_number, final long peer_id, final byte[] encoded_audio_and_header, long length)
    {
        if (MainActivity.group_message_list_activity == null)
        {
            // NGC group activity not open
            return;
        }

        final long conference_num = tox_group_by_groupid__wrapper(group_id);
        if (conference_num != group_number)
        {
            // wrong NGC group
            return;
        }

        // Log.i(TAG, "play_ngc_incoming_audio_frame:delta=" + (System.currentTimeMillis() - ngc_audio_packet_last_incoming_ts));
        ngc_audio_packet_last_incoming_ts = System.currentTimeMillis();
        ngc_video_packet_last_incoming_ts = System.currentTimeMillis();

        if ((ngc_video_frame_image != null) && (!ngc_video_frame_image.isRecycled()))
        {
            if (sending_video_to_group == true)
            {
                final String ngc_incoming_audio_from_peer = tox_group_peer_get_public_key__wrapper(group_number,
                                                                                                   peer_id);
                ngc_update_video_incoming_peer_list(ngc_incoming_audio_from_peer);
                if (ngc_video_showing_video_from_peer_pubkey.equals("-1"))
                {
                    ngc_video_showing_video_from_peer_pubkey = ngc_incoming_audio_from_peer;
                }
                else if (!ngc_video_showing_video_from_peer_pubkey.equalsIgnoreCase(ngc_incoming_audio_from_peer))
                {
                    // we are already playing the video/audio of a different peer in the group
                    return;
                }
                // remove header from data (10 bytes)
                final int pcm_encoded_length = (int) (length - 10);
                final byte[] pcm_encoded_buf = new byte[pcm_encoded_length];
                final byte[] pcm_decoded_buf = new byte[20000];
                final int bytes_in_40ms = 1920;
                final byte[] pcm_decoded_buf_delta_1 = new byte[bytes_in_40ms * 2];
                final byte[] pcm_decoded_buf_delta_2 = new byte[bytes_in_40ms * 2];
                final byte[] pcm_decoded_buf_delta_3 = new byte[bytes_in_40ms * 2];
                try
                {
                    System.arraycopy(encoded_audio_and_header, VALUE_10, pcm_encoded_buf, 0, pcm_encoded_length);
                    //
                    toxav_ngc_audio_decode(pcm_encoded_buf, pcm_encoded_length, pcm_decoded_buf);  // kept for side effects (was assigned to unused variable "decoded_samples")
                    // Log.i(TAG, "play_ngc_incoming_audio_frame:toxav_ngc_audio_decode:decoded_samples=" + decoded_samples);

                    // put pcm data into a FIFO
                    System.arraycopy(pcm_decoded_buf, 0, pcm_decoded_buf_delta_1, 0, (bytes_in_40ms * 2));
                    ngc_audio_in_queue.offer(pcm_decoded_buf_delta_1);
                    System.arraycopy(pcm_decoded_buf, (bytes_in_40ms * 2), pcm_decoded_buf_delta_2, 0,
                                     (bytes_in_40ms * 2));
                    ngc_audio_in_queue.offer(pcm_decoded_buf_delta_2);
                    System.arraycopy(pcm_decoded_buf, ((bytes_in_40ms * 2) * 2), pcm_decoded_buf_delta_3, 0,
                                     (bytes_in_40ms * 2));
                    ngc_audio_in_queue.offer(pcm_decoded_buf_delta_3);
                    ngc_video_frame_last_incoming_ts = System.currentTimeMillis();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        }
    }

    public static void show_ngc_incoming_video_frame_v1(final long group_number, final long peer_id, final byte[] encoded_video_and_header, long length)
    {
        if (MainActivity.group_message_list_activity == null)
        {
            // NGC group activity not open
            return;
        }

        final long conference_num = tox_group_by_groupid__wrapper(group_id);
        if (conference_num != group_number)
        {
            // wrong NGC group
            return;
        }

        ngc_video_packet_last_incoming_ts = System.currentTimeMillis();

        if ((ngc_video_frame_image != null) && (!ngc_video_frame_image.isRecycled()))
        {
            if (sending_video_to_group == true)
            {
                final String ngc_incoming_video_from_peer = tox_group_peer_get_public_key__wrapper(group_number,
                                                                                                   peer_id);
                ngc_update_video_incoming_peer_list(ngc_incoming_video_from_peer);

                if (ngc_video_showing_video_from_peer_pubkey.equals("-1"))
                {
                    ngc_video_showing_video_from_peer_pubkey = ngc_incoming_video_from_peer;
                }
                else if (!ngc_video_showing_video_from_peer_pubkey.equalsIgnoreCase(ngc_incoming_video_from_peer))
                {
                    // we are already showing the video of a different peer in the group
                    return;
                }

                // remove header from data (11 bytes)
                final int yuv_frame_encoded_bytes = (int) (length - 11);
                if ((yuv_frame_encoded_bytes > 0) && (yuv_frame_encoded_bytes < VALUE_40000))
                {
                    // TODO: make faster and better. this is not optimized.
                    final byte[] yuv_frame_encoded_buf = new byte[yuv_frame_encoded_bytes];
                    int w2 = VALUE_480 + VALUE_32; // 240 + 16; // encoder stride added
                    int h2 = VALUE_640; // 320;
                    final int y_bytes2 = w2 * h2;
                    final int u_bytes2 = (w2 * h2) / 4;
                    final int v_bytes2 = (w2 * h2) / 4;
                    final byte[] y_buf2 = new byte[y_bytes2];
                    final byte[] u_buf2 = new byte[u_bytes2];
                    final byte[] v_buf2 = new byte[v_bytes2];
                    int ystride = -1;
                    try
                    {
                        System.arraycopy(encoded_video_and_header, VALUE_11, yuv_frame_encoded_buf, 0,
                                         yuv_frame_encoded_bytes);
                        //
                        ystride = toxav_ngc_video_decode(yuv_frame_encoded_buf, yuv_frame_encoded_bytes, w2, h2, y_buf2,
                                                         u_buf2, v_buf2, flush_decoder);
                        //if (ystride != -1)
                        //{
                        //    Log.i(TAG, "toxav_ngc_video_decode:ystride=" + ystride);
                        //}
                        flush_decoder = 0;
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                        return;
                    }
                    final int ystride_ = ystride;
                    //
                    Runnable myRunnable = new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            try
                            {
                                if (ystride_ == -1)
                                {
                                    ngc_video_view.setImageResource(R.drawable.round_loading_animation);
                                }
                                else
                                {
                                    int w2_decoder = ystride_; // encoder stride
                                    int w2_decoder_uv = ystride_ / 2; // encoder stride
                                    int h2_decoder = VALUE_640; // 320;
                                    int h2_decoder_uv = h2_decoder / 2;
                                    final int y_bytes2_decoder = h2_decoder * w2_decoder;
                                    final int u_bytes2_decoder = (h2_decoder_uv * w2_decoder_uv);
                                    final int v_bytes2_decoder = (h2_decoder_uv * w2_decoder_uv);
                                    /*
                                    ByteBuffer yuv_frame_data_buf = ByteBuffer.allocateDirect(
                                            y_bytes2_decoder + u_bytes2_decoder + v_bytes2_decoder);
                                    yuv_frame_data_buf.rewind();
                                    //
                                    yuv_frame_data_buf.put(y_buf2, 0, y_bytes2_decoder);
                                    yuv_frame_data_buf.put(u_buf2, 0, u_bytes2_decoder);
                                    yuv_frame_data_buf.put(v_buf2, 0, v_bytes2_decoder);
                                    //
                                    yuv_frame_data_buf.rewind();
                                     */
                                    // Native YUV to RGB conversion for incoming video.
                                    // Construct a flat byte array to exactly match the memory layout
                                    // that RenderScript's copyFrom expected.
                                    final int totalBytes = y_bytes2_decoder + u_bytes2_decoder + v_bytes2_decoder;
                                    byte[] yuvData = new byte[totalBytes];
                                    System.arraycopy(y_buf2, 0, yuvData, 0, y_bytes2_decoder);
                                    System.arraycopy(u_buf2, 0, yuvData, y_bytes2_decoder, u_bytes2_decoder);
                                    System.arraycopy(v_buf2, 0, yuvData, y_bytes2_decoder + u_bytes2_decoder, v_bytes2_decoder);

                                    // We pass logical width=480, height=640, but use the ACTUAL decoder strides
                                    // (w2_decoder, w2_decoder_uv) so the native function skips the padding exactly
                                    // as the original data layout intended.
                                    convertYUVtoRGB_native(yuvData, ngc_rgbPixels, VALUE_480, VALUE_640, w2_decoder, w2_decoder_uv, w2_decoder_uv);
                                    ngc_video_frame_image.setPixels(ngc_rgbPixels, 0, VALUE_480, 0, 0, VALUE_480, VALUE_640);
                                    ngc_video_view.setBitmap(ngc_video_frame_image);
                                }
                                ngc_video_frame_last_incoming_ts = System.currentTimeMillis();
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
                    };

                    if (main_handler_s != null)
                    {
                        main_handler_s.post(myRunnable);
                    }
                }
            }
        }
    }

    public static void show_ngc_incoming_video_frame_v2(final long group_number, final long peer_id, final byte[] encoded_video_and_header, long length)
    {
        if (MainActivity.group_message_list_activity == null)
        {
            // NGC group activity not open
            return;
        }

        final long conference_num = tox_group_by_groupid__wrapper(group_id);
        if (conference_num != group_number)
        {
            // wrong NGC group
            return;
        }

        ngc_video_packet_last_incoming_ts = System.currentTimeMillis();

        if ((ngc_video_frame_image != null) && (!ngc_video_frame_image.isRecycled()))
        {
            if (sending_video_to_group == true)
            {
                final String ngc_incoming_video_from_peer = tox_group_peer_get_public_key__wrapper(group_number,
                                                                                                   peer_id);
                ngc_update_video_incoming_peer_list(ngc_incoming_video_from_peer);

                if (ngc_video_showing_video_from_peer_pubkey.equals("-1"))
                {
                    ngc_video_showing_video_from_peer_pubkey = ngc_incoming_video_from_peer;
                }
                else if (!ngc_video_showing_video_from_peer_pubkey.equalsIgnoreCase(ngc_incoming_video_from_peer))
                {
                    // we are already showing the video of a different peer in the group
                    return;
                }

                // remove header from data (14 bytes)
                final int yuv_frame_encoded_bytes = (int) (length - 14);
                if ((yuv_frame_encoded_bytes > 0) && (yuv_frame_encoded_bytes < VALUE_40000))
                {
                    // TODO: make faster and better. this is not optimized.
                    final byte[] yuv_frame_encoded_buf = new byte[yuv_frame_encoded_bytes];
                    int w2 = VALUE_480 + VALUE_32; // 240 + 16; // encoder stride added
                    int h2 = VALUE_640; // 320;
                    final int y_bytes2 = w2 * h2;
                    final int u_bytes2 = (w2 * h2) / 4;
                    final int v_bytes2 = (w2 * h2) / 4;
                    final byte[] y_buf2 = new byte[y_bytes2];
                    final byte[] u_buf2 = new byte[u_bytes2];
                    final byte[] v_buf2 = new byte[v_bytes2];
                    int ystride = -1;
                    final byte[] chkskum = new byte[1];
                    final byte[] low_seqnum = new byte[1];
                    final byte[] high_seqnum = new byte[1];
                    try
                    {
                        System.arraycopy(encoded_video_and_header, VALUE_14, yuv_frame_encoded_buf, 0,
                                         yuv_frame_encoded_bytes);

                        System.arraycopy(encoded_video_and_header, VALUE_11, low_seqnum, 0, 1);
                        System.arraycopy(encoded_video_and_header, VALUE_12, high_seqnum, 0, 1);
                        System.arraycopy(encoded_video_and_header, VALUE_13, chkskum, 0, 1);
                        long seqnum = Byte.toUnsignedInt(low_seqnum[0]) + Integer.toUnsignedLong((high_seqnum[0] << VALUE_8));
                        if (seqnum != (last_video_seq_num + 1))
                        {
                            //Log.i(TAG, "!!!!!!!seqnumber_missing!!!!! " + seqnum + " -> " + (last_video_seq_num + 1));
                        }
                        last_video_seq_num = seqnum;
                        final long crc_8 = Integer.toUnsignedLong(calc_crc_8(yuv_frame_encoded_buf));
                        if (Byte.toUnsignedInt(chkskum[0]) != crc_8)
                        {
                            //Log.i(TAG, "checksum=" + Byte.toUnsignedInt(chkskum[0])
                            //       + " crc8=" + crc_8 + " seqnum=" + seqnum
                            //       + " yuv_frame_encoded_bytes=" + (yuv_frame_encoded_bytes + 14));
                        }
                        //
                        ystride = toxav_ngc_video_decode(yuv_frame_encoded_buf, yuv_frame_encoded_bytes, w2, h2, y_buf2,
                                                         u_buf2, v_buf2, flush_decoder);
                        //if (ystride != -1)
                        //{
                        //    Log.i(TAG, "toxav_ngc_video_decode:ystride=" + ystride);
                        //}
                        flush_decoder = 0;
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                        return;
                    }
                    final int ystride_ = ystride;
                    //
                    Runnable myRunnable = new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            try
                            {
                                if (ystride_ == -1)
                                {
                                    ngc_video_view.setImageResource(R.drawable.round_loading_animation);
                                }
                                else
                                {
                                    int w2_decoder = ystride_; // encoder stride
                                    int w2_decoder_uv = ystride_ / 2; // encoder stride
                                    int h2_decoder = VALUE_640; // 320;
                                    int h2_decoder_uv = h2_decoder / 2;
                                    final int y_bytes2_decoder = h2_decoder * w2_decoder;
                                    final int u_bytes2_decoder = (h2_decoder_uv * w2_decoder_uv);
                                    final int v_bytes2_decoder = (h2_decoder_uv * w2_decoder_uv);
                                    /*
                                    ByteBuffer yuv_frame_data_buf = ByteBuffer.allocateDirect(
                                            y_bytes2_decoder + u_bytes2_decoder + v_bytes2_decoder);
                                    yuv_frame_data_buf.rewind();
                                    //
                                    yuv_frame_data_buf.put(y_buf2, 0, y_bytes2_decoder);
                                    yuv_frame_data_buf.put(u_buf2, 0, u_bytes2_decoder);
                                    yuv_frame_data_buf.put(v_buf2, 0, v_bytes2_decoder);
                                    //
                                    yuv_frame_data_buf.rewind();
                                     */
                                    // Native YUV to RGB conversion for incoming video.
                                    // Construct a flat byte array to exactly match the memory layout
                                    // that RenderScript's copyFrom expected.
                                    final int totalBytes = y_bytes2_decoder + u_bytes2_decoder + v_bytes2_decoder;
                                    byte[] yuvData = new byte[totalBytes];
                                    System.arraycopy(y_buf2, 0, yuvData, 0, y_bytes2_decoder);
                                    System.arraycopy(u_buf2, 0, yuvData, y_bytes2_decoder, u_bytes2_decoder);
                                    System.arraycopy(v_buf2, 0, yuvData, y_bytes2_decoder + u_bytes2_decoder, v_bytes2_decoder);

                                    // We pass logical width=480, height=640, but use the ACTUAL decoder strides
                                    // (w2_decoder, w2_decoder_uv) so the native function skips the padding exactly
                                    // as the original data layout intended.
                                    convertYUVtoRGB_native(yuvData, ngc_rgbPixels, VALUE_480, VALUE_640, w2_decoder, w2_decoder_uv, w2_decoder_uv);
                                    ngc_video_frame_image.setPixels(ngc_rgbPixels, 0, VALUE_480, 0, 0, VALUE_480, VALUE_640);
                                    ngc_video_view.setBitmap(ngc_video_frame_image);
                                }
                                ngc_video_frame_last_incoming_ts = System.currentTimeMillis();
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
                    };

                    if (main_handler_s != null)
                    {
                        main_handler_s.post(myRunnable);
                    }
                }
            }
        }
    }

    private static int calc_crc_8(byte[] yuv_frame_encoded_buf)
    {
        final int CRC_POLYNOM = 0x9c;
        final int CRC_PRESET = 0xFF;
        int crc_U = CRC_PRESET;
        for (int i = 0; i < yuv_frame_encoded_buf.length; i++)
        {
            crc_U ^= Byte.toUnsignedInt(yuv_frame_encoded_buf[i]);
            for (int j = 0; j < VALUE_8; j++)
            {
                if ((crc_U & 0x01) != 0)
                {
                    crc_U = (crc_U >>> 1) ^ CRC_POLYNOM;
                }
                else
                {
                    crc_U = (crc_U >>> 1);
                }
            }
        }
        return crc_U;
    }

    synchronized public static void start_group_video(final Context c)
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        // just in case there is a thread still running
        ngc_video_showing_video_from_peer_pubkey = "-1";
        NGC_Group_video_play_thread_running = false;
        NGC_Group_audio_record_thread_running = false;
        Log.i(TAG, "NGC_Group_video_play_thread_running:false:002");
        ngc_video_view_container.setVisibility(View.VISIBLE);
        sending_video_to_group = true;
        ngc_set_video_call_icon(NGC_VIDEO_ICON_STATE_ACTIVE);

        // init audio stuff ------
        try
        {
            set_calling_audio_mode();
        }
        catch (Exception ee)
        {
            ee.printStackTrace();
        }

        Log.i(TAG, "group_audio_service:start");
        try
        {
            Intent i = new Intent(c, GroupGroupAudioService.class);
            i.putExtra("group_id", group_id);
            c.startService(i);
        }
        catch (Exception e)
        {
            Log.i(TAG, "group_audio_service:EE01:" + e.getMessage());
            e.printStackTrace();
        }
        // init audio stuff ------

        startGroupVideoPlayThread();
        NGC_Group_video_play_thread.start();

        startGroupAudioRecordThread();
        NGC_Group_audio_record_thread.start();

        // update every x times per second -----------
        final int update_per_sec = 8;
        final Handler ha2 = new Handler();
        scheduleGroupVideoStatsUpdate(update_per_sec, ha2);
        // update every x times per second -----------

        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    // ---- extracted from start_group_video ----
    private static void scheduleGroupVideoStatsUpdate(int update_per_sec, Handler ha2)
    {
        ha2.postDelayed(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    // Log.i(TAG, "update_call_time -> call");
                    update_call_ngc_audio_bars();
                    if (NGC_Group_audio_record_thread_running)
                    {
                        ha2.postDelayed(this, VALUE_1000 / update_per_sec);
                    }
                }
                catch (Exception e)
                {
                }
            }
        }, VALUE_1000);
    }

    // ---- extracted from start_group_video ----
    private static void startGroupAudioRecordThread()
    {
        NGC_Group_audio_record_thread = new Thread()
        {
            @Override
            public void run()
            {
                try
                {
                    this.setName("t_ga_rec");
                    android.os.Process.setThreadPriority(Thread.NORM_PRIORITY);
                    android.os.Process.setThreadPriority(Process.THREAD_PRIORITY_LESS_FAVORABLE);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                try
                {
                    Log.i(TAG, "NGC_Group_audio_record_thread:starting ...");
                    NGC_Group_audio_record_thread_running = true;
                    Log.i(TAG, "NGC_Group_audio_record_thread:true:003");
                    while (NGC_Group_audio_record_thread_running)
                    {
                        try
                        {
                            if (ngc_audio_mute == true)
                            {
                                try
                                {
                                    ngc_audio_out_queue.poll(1, TimeUnit.MILLISECONDS);
                                    ngc_audio_out_queue.poll(1, TimeUnit.MILLISECONDS);
                                    ngc_audio_out_queue.poll(1, TimeUnit.MILLISECONDS);
                                }
                                catch (Exception e)
                                {
                                }
                                Thread.sleep(SLEEP_MS_120);
                            }
                            else
                            {
                                final int buffers_in_queue = ngc_audio_out_queue.size();
                                // Log.i(TAG, "NGC_Group_audio_record_thread:buffers_in_queue=" + buffers_in_queue);
                                if (buffers_in_queue > 2)
                                {
                                    final byte[] buf_out_1 = ngc_audio_out_queue.poll(1, TimeUnit.MILLISECONDS);
                                    // Log.i(TAG, "NGC_Group_audio_record_thread:buf1=" + bytes_to_hex(buf_out_1));
                                    final byte[] buf_out_2 = ngc_audio_out_queue.poll(1, TimeUnit.MILLISECONDS);
                                    // Log.i(TAG, "NGC_Group_audio_record_thread:buf2=" + bytes_to_hex(buf_out_2));
                                    final byte[] buf_out_3 = ngc_audio_out_queue.poll(1, TimeUnit.MILLISECONDS);
                                    // Log.i(TAG, "NGC_Group_audio_record_thread:buf3=" + bytes_to_hex(buf_out_3));
                                    if ((buf_out_1 == null) || (buf_out_2 == null) || (buf_out_3 == null))
                                    {
                                        Log.i(TAG, "NGC_Group_audio_record_thread:no data in buffers");
                                    }
                                    else if ((buf_out_1.length != NGC_AUDIO_PCM_BUFFER_BYTES) ||
                                             (buf_out_2.length != NGC_AUDIO_PCM_BUFFER_BYTES) ||
                                             (buf_out_3.length != NGC_AUDIO_PCM_BUFFER_BYTES))
                                    {
                                        Log.i(TAG, "NGC_Group_audio_record_thread:wrong buffer sizes");
                                    }
                                    else
                                    {
                                        // send ngc audio packet
                                        final byte[] pcm_audio_buffer = new byte[3 *
                                                                                 NGC_AUDIO_PCM_BUFFER_BYTES]; // 3 x 3840 bytes pcm data
                                        final int max_encoded_bytes = (MAX_GC_PACKET_CHUNK_SIZE - 10);
                                        final byte[] encoded_aframe = new byte[max_encoded_bytes];
                                        final int samples_per_120ms = NGC_AUDIO_PCM_BUFFER_SAMPLES;
                                        // copy the 3 pcm buffers into new buffer ---------
                                        System.arraycopy(buf_out_1, 0, pcm_audio_buffer, 0 * NGC_AUDIO_PCM_BUFFER_BYTES,
                                                         NGC_AUDIO_PCM_BUFFER_BYTES);
                                        System.arraycopy(buf_out_2, 0, pcm_audio_buffer, 1 * NGC_AUDIO_PCM_BUFFER_BYTES,
                                                         NGC_AUDIO_PCM_BUFFER_BYTES);
                                        System.arraycopy(buf_out_3, 0, pcm_audio_buffer, 2 * NGC_AUDIO_PCM_BUFFER_BYTES,
                                                         NGC_AUDIO_PCM_BUFFER_BYTES);
                                        // copy the 3 pcm buffers into new buffer ---------
                                        int encoded_bytes = toxav_ngc_audio_encode(pcm_audio_buffer, samples_per_120ms,
                                                                                   encoded_aframe);
                                        if ((encoded_bytes < 1) || (encoded_bytes > max_encoded_bytes))
                                        {
                                            // some error with encoding
                                        }
                                        else
                                        {
                                            // Log.i(TAG, "NGC_Group_audio_record_thread:encoded bytes=" + encoded_bytes);
                                            final int header_length = 6 + 1 + 1 + 1 + 1;
                                            long data_length_ = header_length + encoded_bytes;
                                            final int data_length = (int) data_length_;
                                            //
                                            try
                                            {
                                                ByteBuffer data_buf = ByteBuffer.allocateDirect(data_length);
                                                data_buf.rewind();
                                                //
                                                data_buf.put((byte) VALUE_0X66);
                                                data_buf.put((byte) VALUE_0X77);
                                                data_buf.put((byte) VALUE_0X88);
                                                data_buf.put((byte) VALUE_0X11);
                                                data_buf.put((byte) VALUE_0X34);
                                                data_buf.put((byte) VALUE_0X35);
                                                //
                                                data_buf.put((byte) 0x01);
                                                //
                                                data_buf.put((byte) VALUE_0X31);
                                                //
                                                data_buf.put((byte) 1); // always 1 (for MONO)
                                                data_buf.put((byte) VALUE_48); // always 48 (for 48kHz)
                                                //
                                                data_buf.put(encoded_aframe, 0,
                                                             encoded_bytes); // put encoded audio frame into buffer
                                                //
                                                byte[] data = new byte[data_length];
                                                data_buf.rewind();
                                                data_buf.get(data);
                                                if (data_length < MAX_GC_PACKET_CHUNK_SIZE)
                                                {
                                                    tox_group_send_custom_packet(
                                                            tox_group_by_groupid__wrapper(group_id), 0, data,
                                                            data_length);  // kept for side effects (was assigned to unused variable "result")
                                                    // Log.i(TAG, "NGC_Group_audio_record_thread:ls:tox_group_send_custom_packet:result=" + result + " bytes=" + encoded_bytes);
                                                }
                                                else
                                                {
                                                    tox_group_send_custom_packet(
                                                            tox_group_by_groupid__wrapper(group_id), 1, data,
                                                            data_length);  // kept for side effects (was assigned to unused variable "result")
                                                    // Log.i(TAG, "NGC_Group_audio_record_thread:LL:tox_group_send_custom_packet:result=" + result + " bytes=" + encoded_bytes);
                                                }
                                            }
                                            catch (Exception e)
                                            {
                                                e.printStackTrace();
                                            }
                                            //
                                        }

                                    }
                                }
                                else
                                {
                                    Thread.sleep(SLEEP_MS_60);
                                }
                            }
                        }
                        catch (Exception e)
                        {
                        }
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                Log.i(TAG, "NGC_Group_audio_record_thread:finished");
            }
        };
    }

    // ---- extracted from start_group_video ----
    private static void startGroupVideoPlayThread()
    {
        NGC_Group_video_play_thread = new Thread()
        {
            @Override
            public void run()
            {
                final int sleep_millis = PREF__ngc_video_frame_delta_ms;
                try
                {
                    this.setName("t_gv_play");
                    android.os.Process.setThreadPriority(Thread.NORM_PRIORITY);
                    android.os.Process.setThreadPriority(Process.THREAD_PRIORITY_LESS_FAVORABLE);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
                try
                {
                    Thread.sleep(sleep_millis + VALUE_50);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                try
                {
                    Log.i(TAG, "NGC_Group_video_play_thread:starting ...");
                    NGC_Group_video_play_thread_running = true;
                    Log.i(TAG, "NGC_Group_video_play_thread_running:true:003");
                    while (NGC_Group_video_play_thread_running)
                    {
                        // Log.i(TAG, "NGC_Group_video_play_thread:running --=>");
                        final int w = 480; // 240;
                        final int h = 640; // 320;
                        final int video_enc_bitrate = PREF__ngc_video_bitrate;
                        final int y_bytes = w * h;
                        final int u_bytes = (w * h) / 4;
                        final int v_bytes = (w * h) / 4;
                        // byte[] y_buf = new byte[y_bytes];
                        byte[] y_buf = y_buf__;
                        byte[] u_buf = u_buf__;
                        byte[] v_buf = v_buf__;
                        byte[] encoded_vframe = new byte[VALUE_40000];
                        int encoded_bytes = toxav_ngc_video_encode(video_enc_bitrate, PREF__ngc_video_max_quantizer, w,
                                                                   h, y_buf, y_bytes, u_buf, u_bytes, v_buf, v_bytes,
                                                                   encoded_vframe);
                        // Log.i(TAG, "toxav_ngc_video_encode:bytes=" + encoded_bytes + " video_enc_bitrate=" + video_enc_bitrate);

                        if ((encoded_bytes < 1) || (encoded_bytes > TOX_MAX_NGC_VIDEO_AND_HEADER_SIZE))
                        {
                            // some error with encoding
                        }
                        else
                        {
                            final int header_length = 6 + 1 + 1 + 1 + 1 + 1 + 2 + 1;
                            long data_length_ = header_length + encoded_bytes;
                            final int data_length = (int) data_length_;
                            //
                            try
                            {
                                ByteBuffer data_buf = ByteBuffer.allocateDirect(data_length);
                                data_buf.rewind();
                                //
                                data_buf.put((byte) VALUE_0X66);
                                data_buf.put((byte) VALUE_0X77);
                                data_buf.put((byte) VALUE_0X88);
                                data_buf.put((byte) VALUE_0X11);
                                data_buf.put((byte) VALUE_0X34);
                                data_buf.put((byte) VALUE_0X35);
                                //
                                data_buf.put((byte) 0x02);
                                //
                                data_buf.put((byte) VALUE_0X21);
                                //
                                data_buf.put((byte) w); // width: always 480 --> LOL
                                data_buf.put((byte) h); // height: always 640 --> LOL
                                data_buf.put((byte) 1); // codec: always 1  (1 -> H264)
                                //
                                data_buf.put((byte) 1); // seq num low byte
                                data_buf.put((byte) 0); // seq num high byte
                                data_buf.put((byte) 0); // CRC8 checksum
                                //
                                data_buf.put(encoded_vframe, 0, encoded_bytes); // put encoded video frame into buffer
                                //
                                byte[] data = new byte[data_length];
                                data_buf.rewind();
                                data_buf.get(data);
                                if (data_length < MAX_GC_PACKET_CHUNK_SIZE)
                                {
                                    tox_group_send_custom_packet(tox_group_by_groupid__wrapper(group_id),
                                                                              0, data, data_length);  // kept for side effects (was assigned to unused variable "result")
                                    // Log.i(TAG, "toxav_ngc_video_encode:ls:tox_group_send_custom_packet:result=" + result + " bytes=" + encoded_bytes);
                                }
                                else
                                {
                                    tox_group_send_custom_packet(tox_group_by_groupid__wrapper(group_id),
                                                                              1, data, data_length);  // kept for side effects (was assigned to unused variable "result")
                                    // Log.i(TAG, "toxav_ngc_video_encode:LL:tox_group_send_custom_packet:result=" + result + " bytes=" + encoded_bytes);
                                }
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                            //
                            if ((ngc_video_frame_last_incoming_ts + (VALUE_5 * VALUE_1000)) < System.currentTimeMillis())
                            {
                                if (ngc_video_frame_last_incoming_ts != -1)
                                {
                                    Log.i(TAG,
                                          "toxav_ngc_video_encode:no incoming video for 5 seconds. resetting video and peer ...");
                                    Runnable myRunnable = new Runnable()
                                    {
                                        @Override
                                        public void run()
                                        {
                                            try
                                            {
                                                ngc_video_view.setImageResource(R.drawable.round_loading_animation);
                                            }
                                            catch (Exception e)
                                            {
                                                e.printStackTrace();
                                            }
                                        }
                                    };
                                    if (main_handler_s != null)
                                    {
                                        main_handler_s.post(myRunnable);
                                    }
                                }
                                ngc_video_frame_last_incoming_ts = -1;
                                ngc_video_showing_video_from_peer_pubkey = "-1";
                            }
                        }
                        //
                        Thread.sleep(sleep_millis); // sleep
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                Log.i(TAG, "NGC_Group_video_play_thread:finished");
            }
        };
    }

    public void toggle_group_video(final View view)
    {
        if (sending_video_to_group)
        {
            stop_group_video(view.getContext(), true);
            closeCamera();
        }
        else
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(view.getContext());
            builder.setTitle("Join Group Video?");
            builder.setMessage("Do you want really want to send your Video and Audio to everybody in this group?");

            builder.setNegativeButton("NO!", null);
            builder.setPositiveButton("Yes, I want", new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface dialog, int which)
                {
                    ngc_incoming_video_peer_toggle_current_index = 0;
                    flush_decoder = 1;
                    start_group_video(view.getContext());
                }
            });

            AlertDialog dialog = builder.create();
            dialog.show();
        }
    }

    public void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);

        Log.i(TAG, "onActivityResult:tox_group_invite_friend:start");
        if (requestCode == FILE_EXPORT_REQUEST_CODE)
        {
            // folder picker result for the file export (diskette icon)
            if (file_exporter != null)
            {
                file_exporter.handleActivityResult(requestCode, resultCode, data);
            }
        }
        if ((requestCode == MessageListActivity.MEDIAPICK_ID_001) && (resultCode == RESULT_OK) && (data != null))
        {
            try
            {
                final List<Uri> uris = new ArrayList<>();
                if (data.getClipData() != null)
                {
                    for (int i = 0; i < data.getClipData().getItemCount(); i++)
                    {
                        final Uri uri = data.getClipData().getItemAt(i).getUri();
                        if (!(uri != null))
                        {
                            continue;
                        }
                        uris.add(uri);

                    }
                }
                else if (data.getData() != null)
                {
                    uris.add(data.getData());
                }

                if (!uris.isEmpty())
                {
                    GroupImageSendConfirm.show(this, group_id, uris,
                                               () ->
                                               {
                                                   for (Uri uri : uris)
                                                   {
                                                       final Intent fixup = new Intent();
                                                       fixup.setData(uri);
                                                       add_attachment_ngc_unchecked(this, fixup, data, group_id, false);
                                                   }
                                               },
                                               null);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            return;
        }

        if (requestCode == SelectFriendSingleActivity_ID)
        {
            Log.i(TAG, "onActivityResult:tox_group_invite_friend:001");
            if (resultCode == RESULT_OK)
            {
                Log.i(TAG, "onActivityResult:tox_group_invite_friend:002");
                try
                {
                    Integer.parseInt(data.getData().toString().substring(0, 1));  // kept for side effects (was assigned to unused variable "item_type")
                    String result_friend_pubkey = data.getData().toString().substring(2);
                    Log.i(TAG, "onActivityResult:tox_group_invite_friend:003:");
                    if (result_friend_pubkey != null)
                    {
                        Log.i(TAG, "onActivityResult:tox_group_invite_friend:004:");
                        if (result_friend_pubkey.length() == TOX_PUBLIC_KEY_SIZE * 2)
                        {
                            Log.i(TAG, "onActivityResult:tox_group_invite_friend:result_friend_pubkey:ok");
                            long friend_num_temp_safety2 = tox_friend_by_public_key__wrapper(result_friend_pubkey);
                            if (friend_num_temp_safety2 > 0)
                            {
                                if (group_id.equals("-1"))
                                {
                                    group_id = group_id_prev;
                                    // Log.i(TAG, "onActivityResult:001:conf_id=" + conf_id);
                                }

                                final long group_num = tox_group_by_groupid__wrapper(group_id);

                                Log.d(TAG, "onActivityResult:info:tox_group_invite_friend:group_num=" + group_num);

                                if (group_num > -1)
                                {
                                    int res_conf_invite = tox_group_invite_friend(group_num, friend_num_temp_safety2);
                                    Log.d(TAG, "onActivityResult:info:tox_group_invite_friend:res_conf_invite=" +
                                               res_conf_invite);
                                    if (res_conf_invite != 1)
                                    {
                                        Log.d(TAG,
                                              "onActivityResult:info:tox_group_invite_friend:ERR:" + res_conf_invite);
                                    }
                                    update_savedata_file_wrapper();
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
    }

    // FLOW group-file | out | ui | attach/send file -> DB GroupMessage + sync to peers
    static void add_outgoing_file(Context c, String groupid, String filepath, String filename, Uri uri, long file_size_manual, boolean real_file_path, boolean update_message_view, boolean use_file_size_manual)
    {
        long file_size = -1;
        try
        {
            if (use_file_size_manual)
            {
                file_size = file_size_manual;
                // Log.i(TAG, "add_outgoing_file:documentFile:file_size=" + file_size);
            }
            else
            {
                DocumentFile documentFile = DocumentFile.fromSingleUri(c, uri);
                documentFile.getName();  // kept for side effects (was assigned to unused variable "fileName")
                // Log.i(TAG, "add_outgoing_file:documentFile:fileName=" + fileName);
                // Log.i(TAG, "add_outgoing_file:documentFile:fileLength=" + documentFile.length());
                file_size = documentFile.length();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "add_outgoing_file:documentFile:EE003:" + e.getMessage());
            // file length unknown?
            return;
        }

        if (file_size < 1)
        {
            Log.i(TAG, "file length 0 ?");
            // file length "zero"?
            return;
        }

        if (file_size > FT_OUTGOING_FILESIZE_NGC_MAX_TOTAL)
        {
            display_toast("File too large", true, VALUE_100);
            Log.i(TAG, "add_outgoing_file:documentFile:file_size=File too large");
            return;
        }

        if (file_size < FT_OUTGOING_FILESIZE_BYTE_USE_STORAGE_FRAMEWORK) // less than xxx Bytes filesize
        {
            MessageListActivity.outgoing_file_wrapped ofw = copy_outgoing_file_to_sdcard_dir(filepath, filename,
                                                                                             file_size);

            if (ofw == null)
            {
                return;
            }

            if (file_size > TOX_MAX_NGC_FILESIZE)
            {
                // reducing the file size down to hopefully 37kbytes -------------------
                Log.i(TAG, "add_outgoing_file:shrink:start");
                shrink_image_file(c, ofw);
                Log.i(TAG, "add_outgoing_file:shrink:done");
                // reducing the file size down to hopefully 37kbytes -------------------
            }
            else
            {
                Log.i(TAG, "add_outgoing_file:no_need_to_shrink_file");
            }

            Log.i(TAG, "add_outgoing_file:001");

            // add FT message to UI
            GroupMessage m = new GroupMessage();
            m.is_new = false; // own messages are always "not new"
            m.tox_group_peer_pubkey = tox_group_self_get_public_key(
                    tox_group_by_groupid__wrapper(groupid)).toUpperCase();
            m.direction = 1; // msg sent
            m.TOX_MESSAGE_TYPE = 0;
            m.read = true; // !!!! there is not "read status" with conferences in Tox !!!!
            m.tox_group_peername = null;
            m.private_message = 0;
            m.group_identifier = groupid.toLowerCase();
            m.TRIFA_MESSAGE_TYPE = TRIFA_MSG_FILE.value;
            m.sent_timestamp = System.currentTimeMillis();
            m.rcvd_timestamp = System.currentTimeMillis(); // since we do not have anything better assume "now"
            m.text = ofw.filename_wrapped + "\n" + ofw.file_size_wrapped + " bytes";
            m.was_synced = false;
            m.TRIFA_SYNC_TYPE = TRIFAGlobals.TRIFA_SYNC_TYPE.TRIFA_SYNC_TYPE_NONE.value;
            m.path_name = ofw.filepath_wrapped;
            m.file_name = ofw.filename_wrapped;
            m.filename_fullpath = new java.io.File(ofw.filepath_wrapped + "/" + ofw.filename_wrapped).getAbsolutePath();
            m.storage_frame_work = false;
            try
            {
                m.filesize = new java.io.File(ofw.filepath_wrapped + "/" + ofw.filename_wrapped).length();
            }
            catch (Exception ee)
            {
                m.filesize = 0;
            }

            ByteBuffer hash_bytes = ByteBuffer.allocateDirect(TOX_HASH_LENGTH);
            MainActivity.tox_messagev3_get_new_message_id(hash_bytes);
            m.msg_id_hash = bytebuffer_to_hexstring(hash_bytes, true);
            m.message_id_tox = "";
            insert_into_group_message_db(m, true);
            Log.i(TAG, "add_outgoing_file:090");

            // now send the file to the group as custom package ----------
            Log.i(TAG, "add_outgoing_file:091:send_group_image:start");
            send_group_image(m);
            Log.i(TAG, "add_outgoing_file:092:send_group_image:done");
            // now send the file to the group as custom package ----------
        }
        else
        {
            // HINT: should never get here, since ngc has max filesize of about 37kbytes only
        }
    }

    static void show_messagelist_for_id(Context c, String id, String fill_out_text)
    {
        Intent intent = new Intent(c, GroupMessageListActivity.class);
        if (fill_out_text != null)
        {
            intent.putExtra("fillouttext", fill_out_text);
        }
        intent.putExtra("group_id", id);
        c.startActivity(intent);
    }

    public void scroll_to_bottom(View v)
    {
        try
        {
            MainActivity.group_message_list_fragment.listingsView.scrollToPosition(
                    MainActivity.group_message_list_fragment.adapter.getItemCount() - 1);
        }
        catch (Exception ignored)
        {
        }

        GroupMessageListFragment.is_at_bottom = true;

        try
        {
            do_fade_anim_on_fab(MainActivity.group_message_list_fragment.unread_messages_notice_button, false,
                                this.getClass().getName());
            MainActivity.group_message_list_fragment.unread_messages_notice_button.setSupportBackgroundTintList(
                    (ContextCompat.getColorStateList(context_s, R.color.message_list_scroll_to_bottom_fab_bg_normal)));
        }
        catch (Exception ignored)
        {
        }
    }

    static void init_native_audio_stuff()
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        final int sampling_rate = 48000;
        final int channels = 1;
        final int sample_count = NGC_AUDIO_PCM_BUFFER_SAMPLES; // bytes = sample_count * 2

        if (Callstate.get().call_first_audio_frame_received == -1)
        {
            Callstate.get().call_first_audio_frame_received = System.currentTimeMillis();
            // HINT: PCM_16 needs 2 bytes per sample per channel
            AudioReceiver.buffer_size = ((int) ((VALUE_48000 * 2) * 2)) * audio_out_buffer_mult; // TODO: this is really bad
            AudioReceiver.sleep_millis = (int) (((float) sample_count / (float) sampling_rate) * VALUE_1000_0F *
                                                VALUE_0_9F); // TODO: this is bad also
            Log.i(TAG, "init_native_audio_stuff:read:init buffer_size=" + AudioReceiver.buffer_size);
            Log.i(TAG, "init_native_audio_stuff:read:init sleep_millis=" + AudioReceiver.sleep_millis);
        }

        if (sampling_rate_ != sampling_rate)
        {
            sampling_rate_ = sampling_rate;
        }

        if (channels_ != channels)
        {
            channels_ = channels;
        }

        if ((NativeAudio.sampling_rate != (int) sampling_rate_) || (NativeAudio.channel_count != channels_))
        {
            Log.i(TAG, "init_native_audio_stuff:values_changed");
            NativeAudio.sampling_rate = (int) sampling_rate_;
            NativeAudio.channel_count = channels_;
            Log.i(TAG, "init_native_audio_stuff:NativeAudio restart Engine");
            // TODO: locking? or something like that
            NativeAudio.restartNativeAudioPlayEngine((int) sampling_rate_, channels_);
        }
        NativeAudio.n_cur_buf = 0;
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    static void update_call_ngc_audio_bars()
    {
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
        try
        {
            Runnable myRunnable = new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        if (ngc_audio_mute == false)
                        {
                            ngc_audio_bar_in_v.setLevel(get_vu_in() / VALUE_90_0F);
                        }
                        ngc_audio_bar_out_v.setLevel(get_vu_out() / VALUE_140_0F);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
            };
            if (main_handler_s != null)
            {
                main_handler_s.post(myRunnable);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        if (com.zoffcc.applications.trifa.MainActivity.INSANE_TRACE_LOGGING)
        {
            com.zoffcc.applications.trifa.HelperGeneric.log_source_line();
        }
    }

    public void send_attatchment(View view)
    {
        Log.i(TAG, "send_attatchment:---start");
        try
        {
            final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "image/*" });
            intent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, MessageListActivity.MEDIAPICK_ID_001);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public void open_group_media_gallery(View v)
    {
        if ((group_id == null) || (group_id.equals("-1")))
        {
            return;
        }

        Intent intent = new Intent(this, MediaGalleryActivity.class);
        intent.putExtra("group_identifier", group_id);
        startActivity(intent);
    }
}
