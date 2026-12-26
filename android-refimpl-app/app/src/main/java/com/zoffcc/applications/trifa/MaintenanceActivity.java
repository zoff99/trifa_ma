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
import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.view.View;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.gson.Gson;
import com.yariksoffice.lingver.Lingver;
import com.zoffcc.applications.sorm.FriendList;
import com.zoffcc.applications.sorm.Message;
import com.zoffcc.applications.sorm.OrmaDatabase;


import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import info.guardianproject.netcipher.client.StrongBuilder;
import info.guardianproject.netcipher.client.StrongOkHttpClientBuilder2;
import okhttp3.Interceptor;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import static com.zoffcc.applications.trifa.BootstrapNodeEntryDB.insert_default_tcprelay_nodes_into_db;
import static com.zoffcc.applications.trifa.BootstrapNodeEntryDB.insert_default_udp_nodes_into_db;
import static com.zoffcc.applications.trifa.VfsFiles.delete_vfs_file;
import static com.zoffcc.applications.trifa.HelperGeneric.display_toast;
import static com.zoffcc.applications.trifa.HelperGeneric.dp2px;
import static com.zoffcc.applications.trifa.HelperGeneric.import_toxsave_file_unsecure;
import static com.zoffcc.applications.trifa.MainActivity.MAIN_DB_NAME;
import static com.zoffcc.applications.trifa.MainActivity.MAIN_VFS_NAME;
import static com.zoffcc.applications.trifa.MainActivity.PREF__orbot_enabled;
import static com.zoffcc.applications.trifa.MainActivity.PREF__trust_all_webcerts;
import static com.zoffcc.applications.trifa.MainActivity.SD_CARD_FILES_EXPORT_DIR;
import static com.zoffcc.applications.trifa.MainActivity.SelectLanguageActivity_ID;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_frame_played;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_pkt_incoming;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf01;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf02;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf03;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf04;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf05;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf06;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_buf_count_max;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_factor;
import static com.zoffcc.applications.trifa.MainActivity.debug__audio_play_iter;
import static com.zoffcc.applications.trifa.MainActivity.export_savedata_file_unsecure;
import static com.zoffcc.applications.trifa.MainActivity.libavutil_version;
import static com.zoffcc.applications.trifa.MainActivity.libopus_version;
import static com.zoffcc.applications.trifa.MainActivity.libsodium_version;
import static com.zoffcc.applications.trifa.MainActivity.libvpx_version;
import static com.zoffcc.applications.trifa.TRIFAGlobals.GENERIC_TOR_USERAGENT;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOX_NODELIST_URL;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;
import static com.zoffcc.applications.trifa.TrifaToxService.vfs;

public class MaintenanceActivity extends AppCompatActivity implements StrongBuilder.Callback<OkHttpClient>
{
    /**
     * Languages that are switched on by their language tag.
     * "ar" and "fa" are not in this list on purpose: right-to-left languages
     * corrupt the layout for now.
     */
    private static final String[] LANGUAGES_SET_BY_TAG = {"es", "fr", "hi", "hu", "it", "kn", "tr", "sv", "ru"};


    // ---- named constants (extracted from inline magic numbers) ----
    // shown when a value could not be read
    private static final String STATS_ERROR_TEXT = "*ERROR*";
    private static final int TIMEOUT_S = 20;
    private static final int TOAST_DELAY_MS = 800;
    private static final int TOAST_NOW_MS = 0;
    // the database has no unused space left after a clean up
    private static final String NO_FREE_PAGES = "0";
    private static final int SIG_KILL = 9;
    private static final int SIG_SEGV = 11;
    private static final int EXIT_REASONS_MAX = 10;
    private static final int TRACE_READ_BUF_BYTES = 4096;
    private static final int FILE_COPY_BUF_BYTES = 8192;

    private static final String TAG = "trifa.MaintActy";

    View button_clear_glide_cache;
    View button_set_app_language;
    View button_sql_vacuum;
    View button_sql_analyze;
    View button_convert_outgoing_paths;
    View button_fav_emoji_reset;
    View button_avatar_icons_delete;
    View button_update_nodelist;
    View button_reset_nodelist;
    View button_test_notification;
    View button_test_ringtone;
    View button_iobrowser_start;
    View button_netprofiler_start;
    View button_audio_roundtrip_test_start;
    View button_export_savedata;
    View button_import_savedata;
    View button_full_export;
    View button_full_import;
    View button_report_issue;
    View reveal_passwords;
    View share_crash_report;

    Boolean button_test_ringtone_start = true;
    MediaPlayer mMediaPlayer = null;

    TextView debug_output = null;

    Handler maint_handler_s = null;

    // only one database function can run at the same time
    private static final AtomicBoolean database_is_busy = new AtomicBoolean(false);

    // ----------------------------------------------------
    // TODO: this is copied over from:
    //       https://github.com/vanniktech/Emoji/blob/master/emoji/src/main/java/com/vanniktech/emoji/RecentEmojiManager.java
    //
    private static final String PREFERENCE_NAME = "emoji-recent-manager";
    // private static final String TIME_DELIMITER = ";";
    // private static final String EMOJI_DELIMITER = "~";
    private static final String RECENT_EMOJIS = "recent-emojis";
    //
    // ----------------------------------------------------

    private static final int REQUEST_CODE_SAVEDATA_EXPORT = 4501;
    private static final int REQUEST_CODE_SAVEDATA_IMPORT = 4572;
    private static final int REQUEST_CODE_FULL_EXPORT = 4503;
    private static final int REQUEST_CODE_FULL_IMPORT = 4573;
    private static final String PREFS_KEY_SAVEDATA_EXPORT = "savedata_export_dir";
    private static final String PREFS_KEY_FULL_EXPORT = "full_export_dir";

    // Hold the active exporter instance so onActivityResult can forward the result to it
    @SuppressLint("StaticFieldLeak")
    private static DocumentExporter exporter = null;

    @SuppressLint("StaticFieldLeak")
    private static DocumentImporter importer = null;

    // exporter instance for the "full export" button, so onActivityResult
    // can forward the folder picker result to it
    @SuppressLint("StaticFieldLeak")
    private static DocumentExporter full_export_exporter = null;

    // importer instance for the "full import" button, so onActivityResult
    // can forward the file picker result to it
    @SuppressLint("StaticFieldLeak")
    private static DocumentImporter full_import_importer = null;

    @SuppressLint("SetTextI18n")
    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        on_create_setup_views(savedInstanceState);

        if (PasswordChangeRestart.continue_restart_now(this))
        {
            // shown again by Android after a restart: the start screen is opened now
            return;
        }

        setup_maintenance_buttons();

        show_debug_versions();
        show_last_exit_reason();

        String num_msgs = STATS_ERROR_TEXT;
        try
        {
            num_msgs = "" + orma.selectFromMessage().count();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        String num_confmsgs = STATS_ERROR_TEXT;
        try
        {
            num_confmsgs = "" + orma.selectFromConferenceMessage().count();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        show_storage_sizes(num_msgs, num_confmsgs);
    }

    /** Part of onCreate(): finds the views and sets up the first buttons. */
    private void on_create_setup_views(final Bundle savedInstanceState)
    {
        try
        {
            super.onCreate(savedInstanceState);
            setContentView(R.layout.activity_maintenance);
            // same color as the header of this screen
            HelperStatusBar.set_status_bar_color(this, R.color.info_header);

            log_full_import_state("MaintenanceActivity.onCreate", this,
                                  " saved_instance_state_present=" + (savedInstanceState != null));

            button_clear_glide_cache = findViewById(R.id.button_clear_glide_cache);
            button_set_app_language = findViewById(R.id.button_set_app_language);
            button_sql_vacuum = findViewById(R.id.button_sql_vacuum);
            button_sql_analyze = findViewById(R.id.button_sql_analyze);
            button_convert_outgoing_paths = findViewById(R.id.button_convert_outgoing_paths);
            button_fav_emoji_reset = findViewById(R.id.button_fav_emoji_reset);
            button_avatar_icons_delete = findViewById(R.id.button_avatar_icons_delete);
            button_update_nodelist = findViewById(R.id.button_update_nodelist);
            button_reset_nodelist = findViewById(R.id.button_reset_nodelist);
            button_test_notification = findViewById(R.id.button_test_notification);
            button_test_ringtone = findViewById(R.id.button_test_ringtone);
            button_netprofiler_start = findViewById(R.id.button_netprofiler_start);
            button_iobrowser_start = findViewById(R.id.button_iobrowser_start);
            button_audio_roundtrip_test_start = findViewById(R.id.button_audio_roundtrip_test_start);
            button_export_savedata = findViewById(R.id.button_export_savedata);
            button_import_savedata = findViewById(R.id.button_import_savedata);
            button_full_export = findViewById(R.id.button_full_export);
            button_full_import = findViewById(R.id.button_full_import);
            button_report_issue = findViewById(R.id.button_report_issue);
            reveal_passwords = findViewById(R.id.reveal_passwords);
            share_crash_report = findViewById(R.id.share_crash_report);
            debug_output = (TextView) findViewById(R.id.debug_output);

            Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
            setSupportActionBar(toolbar);
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);

            MaintenanceRows.fill_all(this);

            setupIobrowserStartClickListener();

            setupNetprofilerStartClickListener();

            setupAudioRoundtripTestStartClickListener();

            setupSetAppLanguageClickListener();

            setupClearGlideCacheClickListener();

            setupSqlVacuumClickListener();

            setupSqlAnalyzeClickListener();

            setupConvertOutgoingPathsClickListener();

            setupFavEmojiResetClickListener();


            setupAvatarIconsDeleteClickListener();

            setupUpdateNodelistClickListener();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): sets up the export, import and report buttons. */
    private void setup_maintenance_buttons()
    {
        try
        {
            final Context this_context = this;
            final Activity this_activity = this;

            setupExportSavedataClickListener(this_activity);

            setupReportIssueClickListener(this_context);

            setupFullImportClickListener(this_context, this_activity);

            setupFullExportClickListener(this_context, this_activity);

            setupImportSavedataClickListener(this_context);

            setupShareCrashReportClickListener();

            setupWakeupAlarmTestClickListeners();

            setupRevealPasswordsClickListener(this_context);

            setupResetNodelistClickListener();


            setupTestNotificationClickListener();

            setupTestRingtoneClickListener();

            String debug__sqlite_user_version = "unknown";
            try
            {
                debug__sqlite_user_version = orma.run_query_for_single_result("PRAGMA user_version");
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            Log.i(TAG, "DB:user_version=" + debug__sqlite_user_version);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): shows the database and library versions. */
    private void show_debug_versions()
    {
        try
        {
            String debug__sqlite_version = "unknown";
            try
            {
                debug__sqlite_version = orma.run_query_for_single_result("SELECT sqlite_version()");
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            String debug__cipher_version = "unknown";
            try
            {
                debug__cipher_version = orma.run_query_for_single_result("PRAGMA cipher_version");
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            String debug__cipher_provider = "unknown";
            try
            {
                debug__cipher_provider = orma.run_query_for_single_result("PRAGMA cipher_provider");
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            String debug__cipher_provider_version = "unknown";
            try
            {
                debug__cipher_provider_version = orma.run_query_for_single_result("PRAGMA cipher_provider_version");
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            show_iocipher_versions();

            add_version(R.id.maint_card_sorma, "sorma_version", OrmaDatabase.getVersion());
            add_version(R.id.maint_card_sorma, "cipher_version", debug__cipher_version);
            add_version(R.id.maint_card_sorma, "sqlite_version", debug__sqlite_version);
            add_version(R.id.maint_card_sorma, "cipher_provider", debug__cipher_provider);
            add_version(R.id.maint_card_sorma, "cipher_provider_version", debug__cipher_provider_version);

            add_version(R.id.maint_card_toxav, "libavutil_version", libavutil_version());
            add_version(R.id.maint_card_toxav, "libopus_version", libopus_version());
            add_version(R.id.maint_card_toxav, "libvpx_version", libvpx_version());

            add_version(R.id.maint_card_tox, "libsodium_version", libsodium_version());
            add_version(R.id.maint_card_tox, "JNI_commit", MainActivity.getNativeLibGITHASH());
            add_version(R.id.maint_card_tox, "c-toxcore_commit", MainActivity.getNativeLibTOXGITHASH());
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of show_debug_versions(): the storage for encrypted files may not be ready. */
    private void show_iocipher_versions()
    {
        try
        {
            add_version(R.id.maint_card_iocipher, "iocipherjni_version", vfs.iocipherJNIVersion());
            add_version(R.id.maint_card_iocipher, "iocipher_version", vfs.iocipherVersion());
            add_version(R.id.maint_card_iocipher, "sqlfs_version", vfs.sqlfsVersion());
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void add_version(final int card_id, final String name, final String value)
    {
        MaintenanceInfo.add_version(this, card_id, name, value);
    }

    private void add_value(final int card_id, final String name, final String value)
    {
        MaintenanceInfo.add_value(this, card_id, name, value);
    }

    /** Part of onCreate(): shows why the app ended last time. */
    private void show_last_exit_reason()
    {
        try
        {
            try
            {
                debug_output.setText(getLastExitReasonMessage().trim());
            }
            catch(Exception e)
            {
                debug_output.setText("error getting info");
            }

            add_value(R.id.maint_card_other, "audio_pkt_incoming", "" + debug__audio_pkt_incoming);
            add_value(R.id.maint_card_other, "audio_frame_played", "" + debug__audio_frame_played);
            add_value(R.id.maint_card_other, "audio_play_buf_count_max", "" + debug__audio_play_buf_count_max);
            add_value(R.id.maint_card_other, "audio_play_buf01", "" + debug__audio_play_buf01);
            add_value(R.id.maint_card_other, "audio_play_buf02", "" + debug__audio_play_buf02);
            add_value(R.id.maint_card_other, "audio_play_buf03", "" + debug__audio_play_buf03);
            add_value(R.id.maint_card_other, "audio_play_buf04", "" + debug__audio_play_buf04);
            add_value(R.id.maint_card_other, "audio_play_buf05", "" + debug__audio_play_buf05);
            add_value(R.id.maint_card_other, "audio_play_buf06", "" + debug__audio_play_buf06);
            add_value(R.id.maint_card_other, "audio_play_factor", "" + debug__audio_play_factor);
            add_value(R.id.maint_card_other, "audio_play_iter", "" + debug__audio_play_iter);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): shows message counts and file sizes. */
    private void show_storage_sizes(final String num_msgs, final String num_confmsgs)
    {
        try
        {
            String num_groupmsgs = STATS_ERROR_TEXT;
            try
            {
                num_groupmsgs = "" + orma.selectFromGroupMessage().count();
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            String num_dbfriends = STATS_ERROR_TEXT;
            try
            {
                num_dbfriends = "" + orma.selectFromFriendList().count();
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            String num_dbconfs = STATS_ERROR_TEXT;
            try
            {
                num_dbconfs = "" + orma.selectFromConferenceDB().count();
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            String num_dbgroups = STATS_ERROR_TEXT;
            try
            {
                num_dbgroups = "" + orma.selectFromGroupDB().count();
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            MaintenanceInfo.add_count(this, R.id.maint_card_counts, R.string.pw_change_step_messages, num_msgs);
            MaintenanceInfo.add_count(this, R.id.maint_card_counts, R.string.maint_db_conf_messages, num_confmsgs);
            MaintenanceInfo.add_count(this, R.id.maint_card_counts, R.string.maint_db_group_messages, num_groupmsgs);
            MaintenanceInfo.add_count(this, R.id.maint_card_counts, R.string.maint_db_friends, num_dbfriends);
            MaintenanceInfo.add_count(this, R.id.maint_card_counts, R.string.maint_db_conferences, num_dbconfs);
            MaintenanceInfo.add_count(this, R.id.maint_card_counts, R.string.maint_db_groups, num_dbgroups);

            show_file_sizes();

            maint_handler_s = maint_handler;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Shows the files of the database and of the encrypted storage, with their sizes. */
    private void show_file_sizes()
    {
        MaintenanceInfo.show_files(this, R.id.maint_card_database, folder_of("dbs", MAIN_DB_NAME));
        MaintenanceInfo.show_files(this, R.id.maint_card_vfs, folder_of("vfs", MAIN_VFS_NAME));
    }

    /** The same from another thread, after the sizes have changed. */
    private void show_file_sizes_again()
    {
        runOnUiThread(new Runnable()
        {
            @Override
            public void run()
            {
                show_file_sizes();
            }
        });
    }

    /** The folder that holds the given file of a private app folder. */
    private File folder_of(final String app_dir_name, final String file_name)
    {
        return new File(getDir(app_dir_name, MODE_PRIVATE), file_name).getParentFile();
    }

    private void setupTestRingtoneClickListener()
    {
        button_test_ringtone.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if (button_test_ringtone_start == true)
                {
                    button_test_ringtone_start = false;
                    MaintenanceRows.set_title(button_test_ringtone, R.string.info_stop);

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
                            try
                            {
                                mMediaPlayer.prepare();
                            }
                            catch (Exception e1)
                            {
                                e1.printStackTrace();
                            }
                            mMediaPlayer.start();
                        }
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
                else
                {
                    button_test_ringtone_start = true;
                    MaintenanceRows.set_title(button_test_ringtone, R.string.pref_title_ringtone);
                    try
                    {
                        mMediaPlayer.stop();
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }

                    try
                    {
                        mMediaPlayer.release();
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void setupTestNotificationClickListener()
    {
        button_test_notification.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    //play notification sound
                    Uri ringtone_uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                    Ringtone ringtone = RingtoneManager.getRingtone(getApplicationContext(), ringtone_uri);
                    ringtone.play();

                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

            }
        });
    }

    private void setupResetNodelistClickListener()
    {
        button_reset_nodelist.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    orma.deleteFromBootstrapNodeEntryDB().execute();
                    insert_default_udp_nodes_into_db();
                    insert_default_tcprelay_nodes_into_db();
                    show_result(true);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    show_result(false);
                }
            }
        });
    }

    private void setupRevealPasswordsClickListener(Context this_context)
    {
        reveal_passwords.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    AlertDialog.Builder builder = new AlertDialog.Builder(this_context);
                    builder.setTitle(R.string.maint_show_pw_title);
                    builder.setMessage(R.string.maint_show_pw_message);

                    builder.setPositiveButton(R.string.maint_show_pw_yes,
                                              new DialogInterface.OnClickListener()
                                              {
                                                  public void onClick(DialogInterface dialog, int id)
                                                  {
                                                      Intent intent = new Intent(v.getContext(), ExportActivity.class);
                                                      intent.putExtra("act", "MaintenanceActivity");
                                                      startActivity(intent);
                                                  }
                                              });
                    builder.setNegativeButton(R.string.cancel, null);

                    // create and show the alert dialog
                    AlertDialog dialog = builder.create();
                    dialog.show();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    /**
     * Two debug buttons: set a test wakeup alarm, once exact and once inexact
     * (the inexact one is the fallback when exact alarms are not allowed).
     * A popup shows when the alarm arrives and how late it was.
     */
    private void setupWakeupAlarmTestClickListeners()
    {
        try
        {
            final View button_exact = findViewById(R.id.button_test_exact_alarm);
            final View button_inexact = findViewById(R.id.button_test_inexact_alarm);

            button_exact.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    WakeupAlarmReceiver.start_test_alarm(v.getContext(), true);
                }
            });

            button_inexact.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    WakeupAlarmReceiver.start_test_alarm(v.getContext(), false);
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void setupShareCrashReportClickListener()
    {
        share_crash_report.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    shareFirstTombstoneData(v.getContext());
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setupImportSavedataClickListener(Context this_context)
    {
        button_import_savedata.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    AlertDialog.Builder builder = new AlertDialog.Builder(this_context);
                    builder.setTitle(R.string.maint_import_title);
                    builder.setMessage(R.string.maint_import_message);

                    builder.setPositiveButton(R.string.maint_import_select,
                                              new DialogInterface.OnClickListener()
                                              {
                                                  public void onClick(DialogInterface dialog, int id)
                                                  {
                                                      if (importer == null)
                                                      {
                                                          importer = new DocumentImporter(MaintenanceActivity.this, REQUEST_CODE_SAVEDATA_IMPORT);
                                                      }

                                                      final String destDir = MainActivity.SD_CARD_FILES_EXPORT_DIR;
                                                      final String destFileName = "I_WANT_TO_IMPORT_savedata.tox";

                                                      importer.importFile(destDir, destFileName, "application/octet-stream",
                                                                          new DocumentImporter.ImportCallback()
                                                                          {
                                                                              @Override
                                                                              public void onSuccess()
                                                                              {
                                                                                  // File has been copied to destDir/destFileName via SAF
                                                                                  // Now run the actual import on a background thread
                                                                                  final Thread import_thread = new Thread()
                                                                                  {
                                                                                      @Override
                                                                                      public void run()
                                                                                      {
                                                                                          try
                                                                                          {
                                                                                              import_toxsave_file_unsecure(this_context);
                                                                                          }
                                                                                          catch (Exception ignored)
                                                                                          {
                                                                                          }
                                                                                      }
                                                                                  };
                                                                                  import_thread.start();
                                                                              }

                                                                              @Override
                                                                              public void onError(String message)
                                                                              {
                                                                                  display_toast(UiFormat.text(R.string.maint_import_failed) + " " + message, false, TOAST_DELAY_MS);
                                                                              }
                                                                          });
                                                  }
                                              });
                    builder.setNegativeButton(R.string.cancel, null);

                    // create and show the alert dialog
                    AlertDialog dialog = builder.create();
                    dialog.show();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setupFullExportClickListener(Context this_context, Activity this_activity)
    {
        button_full_export.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    AlertDialog.Builder builder = new AlertDialog.Builder(this_context);
                    builder.setTitle(R.string.full_export_confirm_title);
                    builder.setMessage(R.string.full_export_confirm_message);

                    builder.setPositiveButton(R.string.full_export_password_ok, new DialogInterface.OnClickListener()
                    {
                        public void onClick(DialogInterface dialog, int id)
                        {
                            ask_full_export_password(this_activity);
                        }
                    });
                    builder.setNegativeButton(R.string.cancel, null);

                    AlertDialog dialog = builder.create();
                    dialog.show();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setupFullImportClickListener(Context this_context, Activity this_activity)
    {
        button_full_import.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                FullImportLog.info("button_full_import clicked: activity=" +
                                   FullImportLog.describe_activity(this_activity));

                try
                {
                    AlertDialog.Builder builder = new AlertDialog.Builder(this_context);
                    builder.setIcon(R.drawable.ic_full_import_warning);
                    builder.setTitle(R.string.full_import_confirm_title);
                    builder.setMessage(R.string.full_import_confirm_message);

                    builder.setPositiveButton(R.string.full_import_confirm_ok, new DialogInterface.OnClickListener()
                    {
                        public void onClick(DialogInterface dialog, int id)
                        {
                            FullImportLog.info("first import warning accepted");
                            confirm_full_import_again(this_activity);
                        }
                    });
                    builder.setNegativeButton(R.string.cancel, new DialogInterface.OnClickListener()
                    {
                        public void onClick(DialogInterface dialog, int id)
                        {
                            FullImportLog.info("first import warning cancelled");
                        }
                    });

                    AlertDialog dialog = builder.create();
                    dialog.setOnCancelListener(new DialogInterface.OnCancelListener()
                    {
                        @Override
                        public void onCancel(DialogInterface dialog)
                        {
                            FullImportLog.info("first import warning dialog cancelled");
                        }
                    });
                    dialog.setOnDismissListener(new DialogInterface.OnDismissListener()
                    {
                        @Override
                        public void onDismiss(DialogInterface dialog)
                        {
                            FullImportLog.info("first import warning dialog dismissed");
                        }
                    });
                    dialog.show();
                    FullImportLog.info("first import warning dialog shown");
                }
                catch (Exception e)
                {
                    FullImportLog.error("first import warning dialog failed", e);
                }
            }
        });
    }

    private void setupReportIssueClickListener(Context this_context)
    {
        button_report_issue.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    AlertDialog.Builder builder = new AlertDialog.Builder(this_context);
                    builder.setTitle(R.string.maint_bug_title);
                    builder.setMessage(R.string.maint_bug_message);

                    builder.setPositiveButton(R.string.maint_bug_yes, new DialogInterface.OnClickListener()
                    {
                        public void onClick(DialogInterface dialog, int id)
                        {
                            final String url = GithubIssueLink.new_bug_url();
                            // Log.i(TAG, "GITHUB_NEW_ISSUE_URL:" + url);
                            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                            v.getContext().startActivity(intent);
                        }
                    });
                    builder.setNegativeButton(R.string.cancel, null);

                    AlertDialog dialog = builder.create();
                    dialog.show();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setupExportSavedataClickListener(Activity this_activity)
    {
        button_export_savedata.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    export_savedata_unsecure(this_activity);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setupUpdateNodelistClickListener()
    {
        button_update_nodelist.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                Log.i(TAG, "StrongOkHttpClientBuilder:001");
                show_please_wait();
                try
                {
                    if (PREF__orbot_enabled)
                    {
                        Log.i(TAG, "StrongOkHttpClientBuilder:002T");
                        StrongOkHttpClientBuilder2 bb = StrongOkHttpClientBuilder2.
                                forMaxSecurity(MaintenanceActivity.this).
                                withTorValidation();
                        bb.build(MaintenanceActivity.this);
                        Log.i(TAG, "StrongOkHttpClientBuilder:003T");
                    }
                    else
                    {
                        /*
                         *
                         * this will trust all CERTS
                         * !!DANGER!! !!DANGER!!
                         */
                        TrustManager[] trustAllCerts = new TrustManager[]{
                                new X509TrustManager()
                                {
                                    @Override
                                    public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType)
                                    {
                                    }

                                    @Override
                                    public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType)
                                    {
                                    }

                                    @Override
                                    public java.security.cert.X509Certificate[] getAcceptedIssuers()
                                    {
                                        return new java.security.cert.X509Certificate[]{};
                                    }
                                }
                        };
                        SSLContext sslContext = SSLContext.getInstance("SSL");
                        sslContext.init(null, trustAllCerts, new java.security.SecureRandom());
                        /*
                         *
                         * this will trust all CERTS
                         * !!DANGER!! !!DANGER!!
                         */

                        // this is correct call in all cases -------------
                        // this is correct call in all cases -------------
                        OkHttpClient.Builder newBuilder = new OkHttpClient.Builder();
                        // this is correct call in all cases -------------
                        // this is correct call in all cases -------------

                        /*
                         *
                         * this will trust all CERTS
                         * !!DANGER!! !!DANGER!!
                         * to avoid this: java.security.cert.CertPathValidatorException: Trust anchor for certification path not found.
                         * when your android is just too old
                         */
                        if (PREF__trust_all_webcerts)
                        {
                            newBuilder.sslSocketFactory(sslContext.getSocketFactory(), (X509TrustManager) trustAllCerts[0]);
                            newBuilder.hostnameVerifier((hostname, session) -> true);
                        }
                        /*
                         *
                         * this will trust all CERTS
                         * !!DANGER!! !!DANGER!!
                         */

                        Log.i(TAG, "StrongOkHttpClientBuilder:002");
                        onConnected(newBuilder.
                                addNetworkInterceptor(new Interceptor()
                                {
                                    @NonNull
                                    @Override
                                    public Response intercept(@NonNull Chain chain) throws IOException
                                    {
                                        Request request = chain.request();
                                        Request new_request = request.newBuilder().removeHeader("User-Agent").addHeader(
                                                "User-Agent", GENERIC_TOR_USERAGENT).
                                                build();
                                        return chain.proceed(new_request);
                                    }
                                }).
                                connectTimeout(TIMEOUT_S, TimeUnit.SECONDS).
                                writeTimeout(TIMEOUT_S, TimeUnit.SECONDS).
                                connectTimeout(TIMEOUT_S, TimeUnit.SECONDS).
                                build());
                        Log.i(TAG, "StrongOkHttpClientBuilder:003");
                    }
                }
                catch (Exception e)
                {
                    Log.i(TAG, "StrongOkHttpClientBuilder:EE:" + e.getMessage());
                    show_result(false);
                }
            }
        });
    }

    private void setupAvatarIconsDeleteClickListener()
    {
        button_avatar_icons_delete.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    confirm_delete_avatars();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    /** Asks first, then deletes the avatars of all friends. */
    private void confirm_delete_avatars()
    {
        final AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.maint_avatars_title);
        builder.setMessage(R.string.maint_avatars_ask);
        builder.setPositiveButton(R.string.main_select_delete, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int id)
            {
                try
                {
                    Iterator it = orma.selectFromFriendList().toList().iterator();
                    while (it.hasNext())
                    {
                        FriendList f = (FriendList) it.next();
                        if (!((f.avatar_pathname != null) && (f.avatar_filename != null)))
                        {
                            continue;
                        }
                        delete_vfs_file(f.avatar_pathname, f.avatar_filename);

                    }
                    show_result(true);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    show_result(false);
                }
            }
        });
        builder.setNegativeButton(R.string.cancel, null);
        builder.show();
    }

    /** Tells the user how a function ended. Can be used from any thread. */
    private void show_result(final boolean it_worked)
    {
        if (it_worked)
        {
            display_toast(getString(R.string.maint_done), false, TOAST_NOW_MS);
        }
        else
        {
            display_toast(getString(R.string.maint_failed), false, TOAST_NOW_MS);
        }
    }

    /** For functions that can take some time. */
    private void show_please_wait()
    {
        display_toast(getString(R.string.maint_working), false, TOAST_NOW_MS);
    }

    private void setupFavEmojiResetClickListener()
    {
        button_fav_emoji_reset.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    getSharedPreferences(PREFERENCE_NAME, Context.MODE_PRIVATE).
                            edit().putString(RECENT_EMOJIS, "").commit();
                    show_result(true);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    show_result(false);
                }
            }
        });
    }

    private void setupConvertOutgoingPathsClickListener()
    {
        button_convert_outgoing_paths.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    confirm_convert_outgoing_paths();
                }
                catch (Exception e)
                {
                    Log.e(TAG, "convert outgoing paths button failed", e);
                }
            }
        });
    }

    private void setupSqlAnalyzeClickListener()
    {
        button_sql_analyze.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                show_please_wait();
                if (!database_is_busy.compareAndSet(false, true))
                {
                    // a database function is running already
                    return;
                }
                try
                {
                    final Thread t2 = new Thread()
                    {
                        @Override
                        public void run()
                        {
                            try
                            {
                                Log.i(TAG, "ANALYZE:start");
                                orma.run_multi_sql("ANALYZE");
                                Log.i(TAG, "ANALYZE:ready");
                                // this table is made by ANALYZE
                                show_result(orma.run_query_for_single_result("SELECT count(*) FROM sqlite_stat1") != null);
                            }
                            catch (Exception e2)
                            {
                                e2.printStackTrace();
                                Log.i(TAG, "ANALYZE:EE:" + e2.getMessage());
                                show_result(false);
                            }
                            database_is_busy.set(false);
                        }
                    };
                    t2.start();

                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setupSqlVacuumClickListener()
    {
        button_sql_vacuum.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                show_please_wait();
                if (!database_is_busy.compareAndSet(false, true))
                {
                    // a database function is running already
                    return;
                }
                try
                {
                    final Thread t2 = new Thread()
                    {
                        @Override
                        public void run()
                        {
                            try
                            {
                                Log.i(TAG, "VACUUM:start");
                                orma.run_multi_sql("VACUUM");
                                Log.i(TAG, "VACUUM:ready");
                                show_result(NO_FREE_PAGES.equals(orma.run_query_for_single_result("PRAGMA freelist_count")));
                                show_file_sizes_again();
                            }
                            catch (Exception e2)
                            {
                                e2.printStackTrace();
                                Log.i(TAG, "VACUUM:EE:" + e2.getMessage());
                                show_result(false);
                            }
                            database_is_busy.set(false);
                        }
                    };
                    t2.start();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setupClearGlideCacheClickListener()
    {
        button_clear_glide_cache.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    HelperGeneric.clearCache_s();
                    show_result(true);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    show_result(false);
                }
            }
        });
    }

    private void setupSetAppLanguageClickListener()
    {
        button_set_app_language.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    Intent intent = new Intent(getBaseContext(), SelectLanguageActivity.class);
                    startActivityForResult(intent, SelectLanguageActivity_ID);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setupAudioRoundtripTestStartClickListener()
    {
        button_audio_roundtrip_test_start.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    Intent intent = new Intent(getBaseContext(), AudioRoundtripActivity.class);
                    startActivity(intent);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setupNetprofilerStartClickListener()
    {
        button_netprofiler_start.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    Intent intent = new Intent(v.getContext(), NetProfiler.class);
                    startActivity(intent);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void setupIobrowserStartClickListener()
    {
        button_iobrowser_start.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    Intent intent = new Intent(getBaseContext(), VfsBrowserActivity.class);
                    startActivity(intent);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    Handler maint_handler = new Handler()
    {
        @Override
        public void handleMessage(android.os.Message msg)
        {
            super.handleMessage(msg);
        }
    };

    private String getLastExitReasonMessage()
    {
        // This API requires Android 11 (API 30) or higher
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R)
        {
            return "Exit diagnosis requires Android 11 or higher.";
        }

        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null)
        {
            return "System service unavailable.";
        }

        // Retrieve only the single most recent exit reason
        List<ApplicationExitInfo> exitList = am.getHistoricalProcessExitReasons(null, 0, 1);

        if (exitList == null || exitList.isEmpty())
        {
            return "No previous exit history found.";
        }

        ApplicationExitInfo lastExit = exitList.get(0);
        int reason = lastExit.getReason();
        int status = lastExit.getStatus();
        int importance = lastExit.getImportance();
        String systemDescription = lastExit.getDescription();

        StringBuilder message = new StringBuilder();

        add_exit_reason_text(message, reason, status);

        add_process_state(importance, systemDescription, message);


        return message.toString();
    }

    /** Part of getLastExitReasonMessage(): adds the text for the reason the app ended last time. */
    private void add_exit_reason_text(final StringBuilder message, final int reason, final int status)
    {
        try
        {
            // 1. Map all official Main Reason Codes
            switch (reason)
            {
                case ApplicationExitInfo.REASON_UNKNOWN:
                    message.append("Status: Unknown Reason\n");
                    message.append("The process died or was killed for an unmapped or unknown reason.\n");
                    break;
                case ApplicationExitInfo.REASON_EXIT_SELF:
                    message.append("Status: Intentional Shutdown\n");
                    message.append("The app code explicitly requested to close itself (e.g., System.exit()).\n");
                    break;
                case ApplicationExitInfo.REASON_CRASH:
                    message.append("Status: Application Crash (Java/Kotlin)\n");
                    message.append("An unhandled exception in the runtime environment caused the app to close.\n");
                    break;
                case ApplicationExitInfo.REASON_CRASH_NATIVE:
                    message.append("Status: Native Code Crash\n");
                    message.append("The process died because of a crash within native C/C++ libraries.\n");
                    break;
                case ApplicationExitInfo.REASON_ANR:
                    message.append("Status: Application Not Responding (ANR)\n");
                    message.append("The system terminated the app because the main UI thread froze for too long.\n");
                    break;
                case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:
                    message.append("Status: Initialization Failure\n");
                    message.append("The process failed to initialize properly or timed out while attaching to the system.\n");
                    break;
                case ApplicationExitInfo.REASON_LOW_MEMORY:
                    message.append("Status: Killed by System (Low Memory)\n");
                    message.append("The LMKD (Low Memory Killer Daemon) reclaimed the app to free up device RAM.\n");
                    break;
                case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:
                    message.append("Status: Excessive Resource Usage\n");
                    message.append("The system terminated the app for consuming too much CPU, battery, or memory background resources.\n");
                    break;
                case ApplicationExitInfo.REASON_USER_REQUESTED:
                    message.append("Status: Closed by User\n");
                    message.append("The app was closed because you swiped it away from recents or forced it to stop.\n");
                    break;
                case ApplicationExitInfo.REASON_USER_STOPPED:
                    message.append("Status: User Stopped\n");
                    message.append("The process was terminated because the user was switched or stopped via system management.\n");
                    break;
                case ApplicationExitInfo.REASON_SIGNALED:
                    message.append("Status: Terminated by System Signal\n");
                    message.append("The process was forcefully terminated via a low-level OS command.\n");
                    // Decode specific common Linux signals
                    if (status == SIG_KILL)
                    {
                        message.append("Detail: Process was forced killed via SIGKILL (Signal 9).\n");
                    }
                    else if (status == SIG_SEGV)
                    {
                        message.append("Detail: Native Segmentation Fault (SIGSEGV - Signal 11).\n");
                    }
                    else
                    {
                        message.append("Detail: Linux OS Signal Code: ").append(status).append("\n");
                    }
                    break;
                case ApplicationExitInfo.REASON_DEPENDENCY_DIED:
                    message.append("Status: Dependency Died\n");
                    message.append("The process was killed because an external subsystem or ContentProvider it relied on died.\n");
                    break;
                case ApplicationExitInfo.REASON_OTHER:
                    message.append("Status: Other Reason\n");
                    message.append("The process was killed by the system for specific internal runtime or maintenance optimization rules.\n");
                    break;
                case ApplicationExitInfo.REASON_FREEZER:
                    message.append("Status: Killed by App Freezer\n");
                    message.append("The app received unexpected sync binder transactions or ran amok while in a frozen state.\n");
                    break;
                case ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE:
                    message.append("Status: Package State Changed\n");
                    message.append("The app process was cleared because the application component was updated, disabled, or changed.\n");
                    break;
                case ApplicationExitInfo.REASON_PACKAGE_UPDATED:
                    message.append("Status: Package Updated\n");
                    message.append("The application process was stopped because a new version of the APK was being installed.\n");
                    break;
                default:
                    message.append("Status: Unrecognized System Code (").append(reason).append(")\n");
                    message.append("Detail: Process ended with status ").append(status).append(".\n");
                    break;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of getLastExitReasonMessage(): adds the process state and system description. */
    private void add_process_state(final int importance, final String systemDescription, final StringBuilder message)
    {
        try
        {
            // 2. Add App Process State at time of death
            message.append("\nApp Visibility State: ");
            if (importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND)
            {
                message.append("Foreground (Active on screen)\n");
            }
            else if (importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_BACKGROUND)
            {
                message.append("Background (Running hidden)\n");
            }
            else if (importance >= ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED)
            {
                message.append("Cached (Suspended memory state)\n");
            }
            else
            {
                message.append("Code ").append(importance).append("\n");
            }

            // 3. Append raw truncated System Description if it exists
            if (systemDescription != null && !systemDescription.isEmpty())
            {
                message.append("\nSystem Note: ").append(systemDescription).append("\n");
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static int getTombstoneCount(Context c)
    {
        // This API requires Android 11 (API Level 30) or higher
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
        {
            ActivityManager activityManager = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);

            if (activityManager != null)
            {
                List<ApplicationExitInfo> exitReasons = activityManager.getHistoricalProcessExitReasons(
                        null, 0, EXIT_REASONS_MAX // Pull up to 10 entries to scan for tombstones
                );

                int count = 0;
                for (ApplicationExitInfo info : exitReasons)
                {
                    Log.i(TAG, "" + info.getReason());
                    if (!(info.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE))
                    {
                        continue;
                    }
                    count++;

                }
                return count;
            }
            else
            {
                return -2;
            }
        }
        else
        {
            return -1;
        }
    }

    public static String getTombstoneTextData(Context c, int targetTombstoneNumber)
    {
        // Tombstone stream extraction requires Android 12 (API Level 31) or higher
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        {
            ActivityManager activityManager = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);

            if (activityManager != null)
            {
                List<ApplicationExitInfo> exitReasons = activityManager.getHistoricalProcessExitReasons(
                        null, 0, EXIT_REASONS_MAX
                );

                int currentTombstoneIndex = 0;
                for (ApplicationExitInfo info : exitReasons)
                {
                    if (!(info.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE))
                    {
                        continue;
                    }
                    currentTombstoneIndex++;

                    // Match the 1-based index requested by the user
                    if (!(currentTombstoneIndex == targetTombstoneNumber))
                    {
                        continue;
                    }
                    try (InputStream traceStream = info.getTraceInputStream())
                    {
                        if (traceStream != null)
                        {
                            // 1. Drain the stream fully into memory once
                            ByteArrayOutputStream baos = new ByteArrayOutputStream();
                            byte[] buf = new byte[TRACE_READ_BUF_BYTES];
                            int len;
                            while ((len = traceStream.read(buf)) != -1)
                            {
                                baos.write(buf, 0, len);
                            }
                            byte[] rawTombstoneBytes = baos.toByteArray();

                            // 2. Decode the crash reason using the new independent helper
                            String crashReason = TombstoneSignalDecoder.parseCrashReason(new ByteArrayInputStream(rawTombstoneBytes));

                            // 3. Decode the raw backtrace frames using your current working decoder
                            String stacktrace = TombstoneDecoder.parseNativeStacktrace(new ByteArrayInputStream(rawTombstoneBytes));

                            // 4. Combine them cleanly into the final output text block
                            return "=== NATIVE CRASH DETAILS ===\n" +
                                   crashReason + "\n\n" +
                                   "=== BACKTRACE ===\n" +
                                   stacktrace;
                        }
                    }
                    catch (Exception e)
                    {
                        return "Error reading tombstone stream: " + e.getMessage();
                    }
                    return "Tombstone found, but trace stream data is empty.";


                }
                return "Tombstone #" + targetTombstoneNumber + " not found in exit history.";
            }
        }
        return "Tombstone text extraction is only supported on Android 12 (API 31) or higher.";
    }

    public static void shareFirstTombstoneData(Context c)
    {
        int totalTombstones = getTombstoneCount(c);

        if (totalTombstones > 0)
        {
            String tombstoneText = getTombstoneTextData(c, 1);

            if (tombstoneText != null)
            {
                // 1. Truncate the text to a maximum of 150,000 bytes safely
                byte[] rawBytes = tombstoneText.getBytes(StandardCharsets.UTF_8);
                final int MAX_BYTES = 150000;

                if (rawBytes.length > MAX_BYTES)
                {
                    // Construct a new string using only the first 150,000 bytes
                    tombstoneText = new String(rawBytes, 0, MAX_BYTES, StandardCharsets.UTF_8)
                                    + "\n\n[... TRUNCATED TO 150KB TO PREVENT TRANSACTION CRASHES ...]";
                }
            }

            // 2. Build the standard text share intent
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, "TRIfA Native Crash Log");
            shareIntent.putExtra(Intent.EXTRA_TEXT, tombstoneText);

            Intent chooserIntent = Intent.createChooser(shareIntent, "Share Tombstone Log Via:");

            // Ensure flag compatibility if called outside an Activity
            if (!(c instanceof android.app.Activity))
            {
                chooserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }

            // 3. Execute safely inside a try-catch block
            try
            {
                c.startActivity(chooserIntent);
            }
            catch (android.content.ActivityNotFoundException e)
            {
                Toast.makeText(c, R.string.maint_no_share_app, Toast.LENGTH_SHORT).show();
            }

        }
        else
        {
            Toast.makeText(c, R.string.maint_no_tombstones, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onConnected(final OkHttpClient okHttpClient)
    {
        Log.i(TAG, "onConnected:001");

        new Thread()
        {
            @Override
            public void run()
            {
                Response response = null;
                try
                {
                    Log.i(TAG, "onConnected:002");
                    Request request = new Request.
                            Builder().
                            url(TOX_NODELIST_URL).
                            header("User-Agent", GENERIC_TOR_USERAGENT).
                            build();

                    response = okHttpClient.
                            newCall(request).
                            execute();
                    Log.i(TAG, "onConnected:003");

                    // Type type = new TypeToken<List<NodeListJS>>()
                    // {
                    // }.getType();
                    // List<NodeListJS> fromJson = new Gson().fromJson(response.body().charStream(), type);

                    NodeListJS fromJson = new Gson().fromJson(response.body().charStream(), NodeListJS.class);
                    Log.i(TAG, "getLastRefresh=" + fromJson.getLastRefresh().longValue());
                    Log.i(TAG, "getLastScan=" + fromJson.getLastScan().longValue());
                    Log.i(TAG, "getNodes=" + fromJson.getNodes().size());

                    List<NodeJS> bootstrap_nodes_list_from_internet = fromJson.getNodes();

                    List<com.zoffcc.applications.sorm.BootstrapNodeEntryDB> BootstrapNodeEntryDB_ids_full = orma.selectFromBootstrapNodeEntryDB().orderByIdAsc().toList();
                    List<Long> BootstrapNodeEntryDB_ids = new ArrayList<Long>();
                    for (com.zoffcc.applications.sorm.BootstrapNodeEntryDB bn1 : BootstrapNodeEntryDB_ids_full)
                    {
                        BootstrapNodeEntryDB_ids.add(bn1.id);
                    }
                    // HINT: set null to GC it soon
                    BootstrapNodeEntryDB_ids_full = null;

                    int num_udp = 0;
                    int num_tcp = 0;
                    for (NodeJS nl_entry : bootstrap_nodes_list_from_internet)
                    {
                        try
                        {
                            num_udp = add_udp_node(num_udp, nl_entry);

                            num_tcp = add_tcp_node(num_tcp, nl_entry);
                        }
                        catch (Exception e)
                        {
                            Log.i(TAG, "onConnected:EE3:" + e.getMessage());
                            e.printStackTrace();
                        }
                    }

                    replace_bootstrap_nodes(BootstrapNodeEntryDB_ids, num_udp, num_tcp);
                }
                catch (IOException e)
                {
                    Log.i(TAG, "onConnected:EE1:" + e.getMessage());
                    onConnectionException(e);
                }
                catch (Exception e)
                {
                    Log.i(TAG, "onConnected:EE2:" + e.getMessage());
                    show_result(false);
                }
                try
                {
                    response.body().close();
                }
                catch(Exception e2)
                {
                }
            }

            /** Part of run(): adds the UDP bootstrap node and counts it. */
            private int add_udp_node(int num_udp, final NodeJS nl_entry) throws Exception
            {
                if (nl_entry.getStatusUdp())
                {
                    try
                    {
                        com.zoffcc.applications.sorm.BootstrapNodeEntryDB bn2 = new com.zoffcc.applications.sorm.BootstrapNodeEntryDB();
                        bn2.ip = nl_entry.getIpv4();
                        bn2.port = nl_entry.getPort();
                        bn2.key_hex = nl_entry.getPublicKey().toUpperCase();
                        bn2.udp_node = true;
                        bn2.num = num_udp;
                        if ((bn2.ip != null) && (!bn2.ip.equalsIgnoreCase("none")) && (bn2.port > 0) && (bn2.key_hex != null))
                        {
                            orma.insertIntoBootstrapNodeEntryDB(bn2);
                            Log.i(TAG, "add UDP node:" + bn2);
                            num_udp++;
                        }

                        com.zoffcc.applications.sorm.BootstrapNodeEntryDB bn2_ip6 = new com.zoffcc.applications.sorm.BootstrapNodeEntryDB();
                        bn2_ip6.ip = nl_entry.getIpv6();
                        bn2_ip6.port = nl_entry.getPort();
                        bn2_ip6.key_hex = nl_entry.getPublicKey().toUpperCase();
                        bn2_ip6.udp_node = true;
                        bn2_ip6.num = num_udp;
                        if ((!bn2_ip6.ip.equalsIgnoreCase("-")) && (bn2_ip6.port > 0) && (bn2_ip6.key_hex != null))
                        {
                            orma.insertIntoBootstrapNodeEntryDB(bn2_ip6);
                            Log.i(TAG, "add UDP ipv6 node:" + bn2_ip6);
                            num_udp++;
                        }
                    }
                    catch (Exception e)
                    {
                        Log.i(TAG, "add UDP node:EE4:" + e.getMessage());
                        e.printStackTrace();
                    }
                }
                return num_udp;
            }

            /** Part of run(): adds the TCP relay node and counts it. */
            private int add_tcp_node(int num_tcp, final NodeJS nl_entry) throws Exception
            {
                if (nl_entry.getStatusTcp())
                {
                    int k = 0;
                    //for (k = 0; k < nl_entry.getTcpPorts().size(); k++)
                    // HINT: use only the first port for now!
                    {
                        try
                        {
                            com.zoffcc.applications.sorm.BootstrapNodeEntryDB bn2 = new com.zoffcc.applications.sorm.BootstrapNodeEntryDB();
                            bn2.ip = nl_entry.getIpv4();
                            int tcp_ports_count = nl_entry.getTcpPorts().size();
                            bn2.port = nl_entry.getTcpPorts().get(k);
                            bn2.key_hex = nl_entry.getPublicKey().toUpperCase();
                            bn2.udp_node = false;
                            if ((bn2.ip != null) && (!bn2.ip.equalsIgnoreCase("none")) && (bn2.port > 0) && (bn2.key_hex != null))
                            {
                                for (int p=0;p<tcp_ports_count;p++)
                                {
                                    bn2.num = num_tcp;
                                    bn2.port = nl_entry.getTcpPorts().get(p);
                                    orma.insertIntoBootstrapNodeEntryDB(bn2);
                                    Log.i(TAG, "add tcp node:" + bn2);
                                    num_tcp++;
                                }
                            }

                            com.zoffcc.applications.sorm.BootstrapNodeEntryDB bn2_ip6 = new com.zoffcc.applications.sorm.BootstrapNodeEntryDB();
                            bn2_ip6.ip = nl_entry.getIpv6();
                            int tcp_ports_count_ip6 = nl_entry.getTcpPorts().size();
                            bn2_ip6.key_hex = nl_entry.getPublicKey().toUpperCase();
                            bn2_ip6.udp_node = false;
                            bn2_ip6.num = num_tcp;
                            if ((!bn2_ip6.ip.equalsIgnoreCase("-")) && (tcp_ports_count_ip6 > 0) && (bn2_ip6.key_hex != null))
                            {
                                for (int p=0;p<tcp_ports_count_ip6;p++)
                                {
                                    com.zoffcc.applications.sorm.BootstrapNodeEntryDB bn2_ip6_ = new com.zoffcc.applications.sorm.BootstrapNodeEntryDB();
                                    bn2_ip6_.ip = nl_entry.getIpv6();
                                    bn2_ip6_.port = nl_entry.getTcpPorts().get(p);
                                    bn2_ip6_.key_hex = nl_entry.getPublicKey().toUpperCase();
                                    bn2_ip6_.udp_node = false;
                                    bn2_ip6_.num = num_tcp;

                                    orma.insertIntoBootstrapNodeEntryDB(bn2_ip6_);
                                    Log.i(TAG, "add tcp ipv6 node:" + bn2_ip6_);
                                    num_tcp++;
                                }
                            }
                        }
                        catch (Exception e)
                        {
                            Log.i(TAG, "add tcp node:EE5:" + e.getMessage());
                            e.printStackTrace();
                        }
                    }
                }
                return num_tcp;
            }

            /** Part of run(): deletes the old nodes after new ones were added. */
            private void replace_bootstrap_nodes(final List<Long> BootstrapNodeEntryDB_ids, final int num_udp, final int num_tcp) throws Exception
            {
                try
                {
                    if ((num_tcp > 1) && (num_udp > 1))
                    {
                        // HINT: we added at least 2 UDP and 2 TCP nodes
                        // delete previous nodes from DB
                        for (Long bn_old__id : BootstrapNodeEntryDB_ids)
                        {
                            orma.deleteFromBootstrapNodeEntryDB().idEq((long) bn_old__id).execute();
                        }
                        show_result(true);
                    }
                    else
                    {
                        show_result(false);
                    }
                }
                catch (Exception e)
                {
                    Log.i(TAG, "onConnected:EE6:" + e.getMessage());
                    e.printStackTrace();
                    show_result(false);
                }
            }
        }.start();
    }

    @Override
    public void onConnectionException(Exception e)
    {
        show_result(false);
    }

    @Override
    public void onTimeout()
    {
        show_result(false);
    }

    @Override
    public void onInvalid()
    {
        show_result(false);
    }

    @Override
    public void onPause()
    {
        log_full_import_state("MaintenanceActivity.onPause", this,
                              " changing_configurations=" + isChangingConfigurations());

        button_test_ringtone_start = true;
        try
        {
            MaintenanceRows.set_title(button_test_ringtone, R.string.pref_title_ringtone);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            mMediaPlayer.stop();
        }
        catch (Exception e)
        {
            // e.printStackTrace();
        }

        try
        {
            mMediaPlayer.release();
        }
        catch (Exception e)
        {
            // e.printStackTrace();
        }

        super.onPause();
    }

    /** The back arrow in the header. */
    @Override
    public boolean onSupportNavigateUp()
    {
        finish();
        return true;
    }

    @Override
    public void onResume()
    {
        super.onResume();
        log_full_import_state("MaintenanceActivity.onResume", this, "");
    }

    @Override
    public void onDestroy()
    {
        log_full_import_state("MaintenanceActivity.onDestroy", this, "");
        super.onDestroy();
    }

    /**
     * Logs the activity instance and the static full-import picker instance.
     * This makes it visible when the picker result comes back to a different
     * activity instance than the one that started the picker.
     * Only while the file picker of a full import is open: opening or
     * leaving this screen alone must not write FULL_IMPORT lines.
     */
    private static void log_full_import_state(String where, Activity activity, String extra)
    {
        if ((full_import_importer == null) || (!full_import_importer.is_waiting_for_pick()))
        {
            return;
        }
        FullImportLog.info(where + ": activity=" + FullImportLog.describe_activity(activity) +
                           " full_import_importer=" + FullImportLog.object_id(full_import_importer) + extra);
    }

    /**
     * Asks the user before converting outgoing file-transfer paths.
     * The conversion only changes database path strings, not the files.
     */
    private void confirm_convert_outgoing_paths()
    {
        try
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(MaintenanceActivity.this);
            builder.setTitle(R.string.outgoing_path_migration_confirm_title);
            builder.setMessage(R.string.outgoing_path_migration_confirm_message);

            builder.setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    try
                    {
                        new convert_outgoing_paths_async_task(MaintenanceActivity.this).execute();
                    }
                    catch (Exception e)
                    {
                        Log.e(TAG, "could not start outgoing path conversion", e);
                    }
                }
            });
            builder.setNegativeButton(R.string.cancel, null);

            AlertDialog dialog = builder.create();
            dialog.show();
        }
        catch (Exception e)
        {
            Log.e(TAG, "outgoing path conversion confirmation failed", e);
        }
    }

    /**
     * Second confirmation for the full import, with the big red warning
     * icon again. Only after this dialog the file picker is opened.
     */
    private static void confirm_full_import_again(final Activity activity)
    {
        FullImportLog.info("second import warning begin: activity=" + FullImportLog.describe_activity(activity));

        try
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(activity);
            builder.setIcon(R.drawable.ic_full_import_warning);
            builder.setTitle(R.string.full_import_confirm2_title);
            builder.setMessage(R.string.full_import_confirm2_message);

            builder.setPositiveButton(R.string.full_import_confirm2_ok, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    FullImportLog.info("second import warning accepted");
                    pick_full_import_file(activity);
                }
            });
            builder.setNegativeButton(R.string.cancel, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    FullImportLog.info("second import warning cancelled");
                }
            });

            AlertDialog dialog = builder.create();
            dialog.setOnCancelListener(new DialogInterface.OnCancelListener()
            {
                @Override
                public void onCancel(DialogInterface dialog)
                {
                    FullImportLog.info("second import warning dialog cancelled");
                }
            });
            dialog.setOnDismissListener(new DialogInterface.OnDismissListener()
            {
                @Override
                public void onDismiss(DialogInterface dialog)
                {
                    FullImportLog.info("second import warning dialog dismissed");
                }
            });
            dialog.show();
            FullImportLog.info("second import warning dialog shown");
        }
        catch (Exception e)
        {
            FullImportLog.error("second import warning dialog failed", e);
        }
    }

    /**
     * Opens the file picker and hands the Uri of the selected zip to the
     * password dialog. The zip is NOT copied anywhere and nothing is
     * imported yet at this point.
     */
    private static void pick_full_import_file(final Activity activity)
    {
        FullImportLog.info("pick_full_import_file begin: activity=" + FullImportLog.describe_activity(activity) +
                           " request_code=" + REQUEST_CODE_FULL_IMPORT +
                           " mime_type=" + TRIFAGlobals.FULL_EXPORT_ZIP_MIME_TYPE +
                           " existing_importer=" + FullImportLog.object_id(full_import_importer));

        try
        {
            if (full_import_importer == null)
            {
                full_import_importer = new DocumentImporter(activity, REQUEST_CODE_FULL_IMPORT);
                FullImportLog.info("pick_full_import_file created importer=" +
                                   FullImportLog.object_id(full_import_importer));
            }
            else
            {
                FullImportLog.info("pick_full_import_file reusing importer=" +
                                   FullImportLog.object_id(full_import_importer));
            }

            // pick the zip and get its Uri directly. The file is NOT copied
            // anywhere; the import streams straight from this Uri.
            full_import_importer.pickFileUri(TRIFAGlobals.FULL_EXPORT_ZIP_MIME_TYPE,
                                             new DocumentImporter.UriPickCallback()
                                             {
                                                 @Override
                                                 public void onUriPicked(Uri uri)
                                                 {
                                                     FullImportLog.info("picker callback onUriPicked: activity=" +
                                                                        FullImportLog.describe_activity(activity) +
                                                                        " zip_uri=" + FullImportLog.describe_uri(uri));
                                                     ask_full_import_password(activity, uri);
                                                 }

                                                 @Override
                                                 public void onError(String message)
                                                 {
                                                     FullImportLog.warn("picker callback onError: activity=" +
                                                                        FullImportLog.describe_activity(activity) +
                                                                        " message=" + message);
                                                     display_toast(activity.getString(R.string.full_import_error_generic,
                                                                                      message), false, TOAST_DELAY_MS);
                                                 }
                                             });

            FullImportLog.info("pick_full_import_file picker launch returned");
        }
        catch (Exception e)
        {
            FullImportLog.error("pick_full_import_file failed", e);
        }
    }

    /**
     * Asks for the zip password before the full import.
     * "Import" uses the entered password (empty means no password),
     * "Import without password" tries to import without a password.
     */
    private static void ask_full_import_password(final Activity activity, final Uri zip_uri)
    {
        FullImportLog.info("ask_full_import_password begin: activity=" + FullImportLog.describe_activity(activity) +
                           " zip_uri=" + FullImportLog.describe_uri(zip_uri));

        try
        {
            final EditText password_input = new EditText(activity);
            password_input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            password_input.setHint(R.string.full_export_password_hint);

            // wrap the input field so it has some padding inside the dialog
            LinearLayout wrapper = new LinearLayout(activity);
            wrapper.setOrientation(LinearLayout.VERTICAL);
            int padding = (int) dp2px(TRIFAGlobals.FULL_EXPORT_PASSWORD_DIALOG_PADDING_DP);
            wrapper.setPadding(padding, padding, padding, padding);
            wrapper.addView(password_input);

            AlertDialog.Builder builder = new AlertDialog.Builder(activity);
            builder.setTitle(R.string.full_import_password_title);
            builder.setMessage(R.string.full_import_password_message);
            builder.setView(wrapper);

            builder.setPositiveButton(R.string.full_import_password_ok, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    String password = password_input.getText().toString();
                    if (password.isEmpty())
                    {
                        password = null;
                    }

                    FullImportLog.info("password dialog import clicked: password_provided=" + (password != null));
                    HelperFullImport.start_full_import(activity, zip_uri, password);
                }
            });
            builder.setNeutralButton(R.string.full_import_password_skip, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    FullImportLog.info("password dialog skip clicked: password_provided=false");
                    HelperFullImport.start_full_import(activity, zip_uri, null);
                }
            });
            builder.setNegativeButton(R.string.cancel, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    FullImportLog.info("password dialog cancelled");
                }
            });

            AlertDialog dialog = builder.create();
            dialog.setOnCancelListener(new DialogInterface.OnCancelListener()
            {
                @Override
                public void onCancel(DialogInterface dialog)
                {
                    FullImportLog.info("password dialog cancelled");
                }
            });
            dialog.setOnDismissListener(new DialogInterface.OnDismissListener()
            {
                @Override
                public void onDismiss(DialogInterface dialog)
                {
                    FullImportLog.info("password dialog dismissed");
                }
            });
            dialog.show();
            FullImportLog.info("password dialog shown");
        }
        catch (Exception e)
        {
            FullImportLog.error("ask_full_import_password failed", e);
        }
    }

    /**
     * Asks for an optional zip password before the full export.
     * "Export" uses the entered password (empty means no password),
     * "Skip password" always exports without a password.
     */
    private static void ask_full_export_password(final Activity activity)
    {
        try
        {
            final EditText password_input = new EditText(activity);
            password_input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            password_input.setHint(R.string.full_export_password_hint);

            // wrap the input field so it has some padding inside the dialog
            LinearLayout wrapper = new LinearLayout(activity);
            wrapper.setOrientation(LinearLayout.VERTICAL);
            int padding = (int) dp2px(TRIFAGlobals.FULL_EXPORT_PASSWORD_DIALOG_PADDING_DP);
            wrapper.setPadding(padding, padding, padding, padding);
            wrapper.addView(password_input);

            AlertDialog.Builder builder = new AlertDialog.Builder(activity);
            builder.setTitle(R.string.full_export_password_title);
            builder.setMessage(R.string.full_export_password_message);
            builder.setView(wrapper);

            builder.setPositiveButton(R.string.full_export_password_ok, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    String password = password_input.getText().toString();
                    if (password.isEmpty())
                    {
                        password = null;
                    }
                    begin_full_export(activity, password);
                }
            });
            builder.setNeutralButton(R.string.full_export_password_skip, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    begin_full_export(activity, null);
                }
            });
            builder.setNegativeButton(R.string.cancel, null);

            AlertDialog dialog = builder.create();
            dialog.show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Creates the DocumentExporter for the full export (once) and starts it.
     */
    private static void begin_full_export(Activity activity, String password)
    {
        try
        {
            if (full_export_exporter == null)
            {
                full_export_exporter = new DocumentExporter(activity, PREFS_KEY_FULL_EXPORT, REQUEST_CODE_FULL_EXPORT);
            }
            HelperFullExport.start_full_export(activity, full_export_exporter, password);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void export_savedata_unsecure(final Activity activity)
    {
        final String fileName = "unsecure_export_savedata.tox";
        final String tempFilePath = SD_CARD_FILES_EXPORT_DIR + "/" + fileName;

        try
        {
            if (exporter == null)
            {
                exporter = new DocumentExporter(activity, PREFS_KEY_SAVEDATA_EXPORT, REQUEST_CODE_SAVEDATA_EXPORT);
            }

            // Check if a valid directory is already saved and has permissions
            final boolean hasDir = exporter.hasDirectorySelected();

            // a bottom sheet: the title, the warning that the file is NOT encrypted, and the choices
            final TrifaSheet sheet = TrifaSheet.create(activity, activity.getString(R.string.maint_export_save_title),
                                                       activity.getString(hasDir ?
                                                                          R.string.maint_export_save_prev_folder :
                                                                          R.string.maint_export_save_select_msg));
            if (hasDir)
            {
                sheet.action(R.drawable.chat_ic_export, R.string.layout___export, new Runnable()
                {
                    @Override
                    public void run()
                    {
                        // Just export using the existing directory
                        runExport(activity, exporter, tempFilePath, fileName, false);
                    }
                });
                sheet.action(R.drawable.ic_vfs_folder, R.string.maint_export_save_change_dir, new Runnable()
                {
                    @Override
                    public void run()
                    {
                        // Force the folder picker to open, then export
                        runExport(activity, exporter, tempFilePath, fileName, true);
                    }
                });
            }
            else
            {
                sheet.action(R.drawable.ic_vfs_folder, R.string.maint_export_save_select, new Runnable()
                {
                    @Override
                    public void run()
                    {
                        // Open folder picker, then export
                        runExport(activity, exporter, tempFilePath, fileName, false);
                    }
                });
            }
            sheet.show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Deletes the unencrypted temp file of the profile export, if it is there. Never throws. */
    private static void delete_unencrypted_export_temp_file(final String path)
    {
        try
        {
            final File f = new File(path);
            if (f.exists() && (!f.delete()))
            {
                Log.i(TAG, "delete_unencrypted_export_temp_file:could not delete");
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Helper method to handle the actual export logic, preventing code duplication.
     */
    private static void runExport(final Activity activity, final DocumentExporter exporter, final String tempFilePath, final String fileName, final boolean forceChange)
    {
        Runnable onSuccess = new Runnable()
        {
            @Override
            public void run()
            {
                new Thread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        try
                        {
                            // === Ensure the directory exists before native fopen ===
                            File exportDir = new File(SD_CARD_FILES_EXPORT_DIR);
                            if (!exportDir.exists())
                            {
                                boolean created = exportDir.mkdirs();
                                if (!created && !exportDir.exists())
                                {
                                    showError(activity, activity.getString(R.string.maint_export_dir_failed));
                                    return;
                                }
                            }
                            // ==========================================================

                            // Step A: Let the native code write to the hardcoded location
                            export_savedata_file_unsecure("_", tempFilePath);

                            // Step B: Verify the file was actually created
                            File tempFile = new File(tempFilePath);
                            if (!tempFile.exists() || tempFile.length() == 0)
                            {
                                showError(activity, activity.getString(R.string.maint_export_savedata_failed));
                                return;
                            }

                            // Step C: Create the destination file in the user-selected SAF directory
                            Uri destUri = exporter.createFileUri(fileName, "application/octet-stream");
                            if (destUri == null)
                            {
                                showError(activity, activity.getString(R.string.maint_export_dest_failed));
                                return;
                            }

                            copy_export_to_uri(tempFile, destUri);
                        }
                        catch (final Exception e)
                        {
                            e.printStackTrace();
                            showError(activity, activity.getString(R.string.export_failed) + " " + e.getMessage());
                        }
                        finally
                        {
                            // the temp file holds the profile WITHOUT encryption: it must never stay,
                            // also not when the export failed
                            delete_unencrypted_export_temp_file(tempFilePath);
                        }
                    }

                    /** Part of run(): copies the export file to the place the user picked. */
                    private void copy_export_to_uri(final File tempFile, final Uri destUri) throws Exception
                    {
                        // Step D: Copy the file contents from the hardcoded path to the SAF Uri
                        InputStream in = null;
                        OutputStream out = null;
                        try
                        {
                            in = new FileInputStream(tempFile);
                            out = activity.getContentResolver().openOutputStream(destUri);

                            byte[] buffer = new byte[FILE_COPY_BUF_BYTES];
                            int bytesRead;
                            while ((bytesRead = in.read(buffer)) != -1)
                            {
                                out.write(buffer, 0, bytesRead);
                            }
                            out.flush();

                            // Step E: SUCCESS! Clean up the temporary unencrypted file immediately
                            tempFile.delete();

                            showSuccess(activity, activity.getString(R.string.maint_export_savedata_ok));
                        }
                        finally
                        {
                            // Ensure streams are closed even if an exception occurs
                            if (in != null)
                            {
                                try
                                {
                                    in.close();
                                }
                                catch (Exception ignored)
                                {
                                }
                            }
                            if (out != null)
                            {
                                try
                                {
                                    out.close();
                                }
                                catch (Exception ignored)
                                {
                                }
                            }
                        }
                    }
                }).start();
            }
        };

        DocumentExporter.ErrorCallback onError = new DocumentExporter.ErrorCallback()
        {
            @Override
            public void onError(String message)
            {
                showError(activity, activity.getString(R.string.export_cancelled_or_failed) + " " + message);
            }
        };

        // If forceChange is true, we bypass the saved directory check and force the picker
        if (forceChange)
        {
            exporter.changeDirectory(onSuccess, onError);
        }
        else
        {
            exporter.ensureDirectory(onSuccess, onError);
        }
    }

    // --- Helper methods to safely show Toasts from background threads ---

    private static void showError(final Activity activity, final String message)
    {
        display_toast(message, false, TOAST_DELAY_MS);
    }

    private static void showSuccess(final Activity activity, final String message)
    {
        display_toast(message, false, TOAST_DELAY_MS);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_CODE_FULL_IMPORT)
        {
            FullImportLog.info("MaintenanceActivity.onActivityResult full import: activity=" +
                               FullImportLog.describe_activity(this) +
                               " request_code=" + requestCode +
                               " result_code=" + resultCode +
                               " data_present=" + (data != null) +
                               " full_import_importer=" + FullImportLog.object_id(full_import_importer));
        }

        if (requestCode == SelectLanguageActivity_ID)
        {
            handleSelectLanguageResult(resultCode, data);
        }
        else if (requestCode == REQUEST_CODE_SAVEDATA_EXPORT)
        {
            handleSavedataExportResult(requestCode, resultCode, data);
        }
        else if (requestCode == REQUEST_CODE_SAVEDATA_IMPORT)
        {
            handleSavedataImportResult(requestCode, resultCode, data);
        }
        else if (requestCode == REQUEST_CODE_FULL_EXPORT)
        {
            handleFullExportResult(requestCode, resultCode, data);
        }
        else if (requestCode == REQUEST_CODE_FULL_IMPORT)
        {
            handleFullImportResult(requestCode, resultCode, data);
        }
    }

    // ---- extracted from onActivityResult: REQUEST_CODE_FULL_IMPORT branch ----
    private void handleFullImportResult(int requestCode, int resultCode, Intent data)
    {
        if (full_import_importer != null)
        {
            try
            {
                boolean handled = full_import_importer.handleActivityResult(requestCode, resultCode, data);
                FullImportLog.info("MaintenanceActivity.onActivityResult full import handled=" + handled +
                                   " importer=" + FullImportLog.object_id(full_import_importer));
            }
            catch (Exception e)
            {
                FullImportLog.error("MaintenanceActivity.onActivityResult full import failed", e);
            }
        }
        else
        {
            FullImportLog.warn("MaintenanceActivity.onActivityResult full import: importer is null");
        }

    }

    // ---- extracted from onActivityResult: REQUEST_CODE_FULL_EXPORT branch ----
    private void handleFullExportResult(int requestCode, int resultCode, Intent data)
    {
        if (full_export_exporter != null)
        {
            try
            {
                full_export_exporter.handleActivityResult(requestCode, resultCode, data);
            }
            catch (Exception ignored)
            {
            }
        }

    }

    // ---- extracted from onActivityResult: REQUEST_CODE_SAVEDATA_IMPORT branch ----
    private void handleSavedataImportResult(int requestCode, int resultCode, Intent data)
    {
        if (importer != null)
        {
            try
            {
                importer.handleActivityResult(requestCode, resultCode, data);
            }
            catch(Exception ignored)
            {
            }
        }

    }

    // ---- extracted from onActivityResult: REQUEST_CODE_SAVEDATA_EXPORT branch ----
    private void handleSavedataExportResult(int requestCode, int resultCode, Intent data)
    {
        if (exporter != null)
        {
            try
            {
                exporter.handleActivityResult(requestCode, resultCode, data);
            }
            catch(Exception ignored)
            {
            }
        }

    }

    // ---- extracted from onActivityResult: SelectLanguageActivity_ID branch ----
    private void handleSelectLanguageResult(int resultCode, Intent data)
    {
        if (resultCode == RESULT_OK)
        {
            try
            {
                String result_lang = data.getData().toString();
                if (result_lang != null)
                {
                    if (result_lang.length() > 0)
                    {
                        Log.i(TAG, "onActivityResult:result_lang:" + result_lang);

                        if (result_lang.compareTo("_default_") == 0)
                        {
                            Lingver.getInstance().setFollowSystemLocale(this);
                        }
                        else if (result_lang.compareTo("en") == 0)
                        {
                            Lingver.getInstance().setLocale(this, Locale.ENGLISH);
                        }
                        else if (result_lang.compareTo("de") == 0)
                        {
                            Lingver.getInstance().setLocale(this, Locale.GERMAN);
                        }
                        else if (result_lang.compareTo("zh-rCN") == 0)
                        {
                            Lingver.getInstance().setLocale(this, Locale.SIMPLIFIED_CHINESE);
                        }
                        else if (Arrays.asList(LANGUAGES_SET_BY_TAG).contains(result_lang))
                        {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP)
                            {
                                Lingver.getInstance().setLocale(this, Locale.forLanguageTag(result_lang));
                            }
                        }

                        // show this page in the new language
                        recreate();
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

    }

    /**
     * Runs the outgoing path conversion in the background and shows a
     * simple result dialog when it is done.
     */
    private static class convert_outgoing_paths_async_task
        extends AsyncTask<Void, Void, HelperOutgoingPathMigration.Result>
    {
        private final Activity activity;
        private final ProgressDialog dialog;
        private Exception error = null;

        convert_outgoing_paths_async_task(Activity activity)
        {
            this.activity = activity;
            this.dialog = new ProgressDialog(activity);
        }

        @Override
        protected void onPreExecute()
        {
            try
            {
                dialog.setMessage(activity.getString(R.string.outgoing_path_migration_running));
                dialog.setCancelable(false);
                dialog.show();
            }
            catch (Exception e)
            {
                Log.e(TAG, "could not show outgoing path conversion progress", e);
            }
        }

        @Override
        protected HelperOutgoingPathMigration.Result doInBackground(Void... args)
        {
            try
            {
                return HelperOutgoingPathMigration.convert_all_outgoing_paths();
            }
            catch (Exception e)
            {
                error = e;
                return null;
            }
        }

        @Override
        protected void onPostExecute(HelperOutgoingPathMigration.Result result)
        {
            try
            {
                dialog.dismiss();
            }
            catch (Exception e)
            {
                Log.e(TAG, "could not dismiss outgoing path conversion progress", e);
            }

            if (activity == null || activity.isFinishing() || activity.isDestroyed())
            {
                return;
            }

            try
            {
                AlertDialog.Builder builder = new AlertDialog.Builder(activity);
                builder.setPositiveButton(android.R.string.ok, null);

                if (error != null)
                {
                    String error_message = error.getMessage();
                    if (error_message == null)
                    {
                        error_message = error.toString();
                    }

                    builder.setTitle(R.string.outgoing_path_migration_error_title);
                    builder.setMessage(activity.getString(R.string.outgoing_path_migration_error_message,
                                                        error_message));
                }
                else if (result == null)
                {
                    builder.setTitle(R.string.outgoing_path_migration_error_title);
                    builder.setMessage(activity.getString(R.string.outgoing_path_migration_error_message,
                                                        activity.getString(R.string.maint_unknown_error)));
                }
                else if (result.total_rows() == 0)
                {
                    builder.setTitle(R.string.outgoing_path_migration_result_title);
                    builder.setMessage(R.string.outgoing_path_migration_nothing);
                }
                else
                {
                    builder.setTitle(R.string.outgoing_path_migration_result_title);
                    builder.setMessage(activity.getString(R.string.outgoing_path_migration_result_message,
                                                        result.friend_filetransfer_rows,
                                                        result.friend_message_rows,
                                                        result.group_message_rows,
                                                        result.total_rows()));
                }

                AlertDialog dialog = builder.create();
                dialog.show();
            }
            catch (Exception e)
            {
                Log.e(TAG, "could not show outgoing path conversion result", e);
            }
        }
    }
}
