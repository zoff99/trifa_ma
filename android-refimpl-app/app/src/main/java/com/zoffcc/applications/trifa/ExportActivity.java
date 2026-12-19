/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2024 Zoff <zoff@zoff.cc>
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

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;

import static com.zoffcc.applications.trifa.CallingActivity.initializeScreenshotSecurity;
import static com.zoffcc.applications.trifa.HelperGeneric.display_toast;
import static com.zoffcc.applications.trifa.VfsFiles.io_file_copy;
import static com.zoffcc.applications.trifa.MainActivity.DB_SHM_EXT;
import static com.zoffcc.applications.trifa.MainActivity.DB_WAL_EXT;
import static com.zoffcc.applications.trifa.MainActivity.MAIN_DB_NAME;
import static com.zoffcc.applications.trifa.MainActivity.MAIN_VFS_NAME;
import static com.zoffcc.applications.trifa.MainActivity.PREF__DB_secrect_key;
import static com.zoffcc.applications.trifa.MainActivity.SD_CARD_FILES_EXPORT_DIR;
import static com.zoffcc.applications.trifa.MainActivity.SD_CARD_FULL_FILES_EXPORT_DIR;
import static com.zoffcc.applications.trifa.MainActivity.clear_group_peers;
import static com.zoffcc.applications.trifa.MainActivity.export_savedata_file_unsecure;
import static com.zoffcc.applications.trifa.MainActivity.manually_log_out;

public class ExportActivity extends AppCompatActivity
{
    /** Request code of the phone's screen lock check. */
    private static final int REQUEST_CODE_DEVICE_LOCK = 4577;
    /** Keys of the saved state, if Android recreates this screen while the lock check is open. */
    private static final String STATE_LOCK_CONFIRMED = "export_lock_confirmed";
    private static final String STATE_LOCK_CHECK_OPEN = "export_lock_check_open";

    /** The user has confirmed the phone's screen lock (or the phone has none). */
    private boolean lock_confirmed = false;
    /** The phone's screen lock check is open right now: wait for its answer. */
    private boolean lock_check_open = false;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_export);

        // prevent screenshots and also dont show the window content in recent activity screen
        initializeScreenshotSecurity(this);

        // this screen shows the database key and exports the tox profile without encryption:
        // nothing of that before the phone's screen lock is confirmed
        hide_secrets();

        Button export_full_as_zip = findViewById(R.id.export_full_as_zip);

        export_full_as_zip.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    AlertDialog.Builder builder = new AlertDialog.Builder(v.getContext());
                    builder.setTitle(R.string.export_all_title);
                    builder.setMessage(
                            getString(R.string.export_all_message) + "\n\n" +
                            MainActivity.SD_CARD_FILES_EXPORT_DIR + SD_CARD_FULL_FILES_EXPORT_DIR);

                    builder.setPositiveButton(R.string.export_yes, new DialogInterface.OnClickListener()
                    {
                        public void onClick(DialogInterface dialog, int id)
                        {
                            export_all_files(v.getContext());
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

        if (savedInstanceState != null)
        {
            lock_confirmed = savedInstanceState.getBoolean(STATE_LOCK_CONFIRMED, false);
            lock_check_open = savedInstanceState.getBoolean(STATE_LOCK_CHECK_OPEN, false);
        }
        if (lock_confirmed)
        {
            show_secrets();
        }
        else if (!lock_check_open)
        {
            ask_for_device_lock();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out_state)
    {
        super.onSaveInstanceState(out_state);
        out_state.putBoolean(STATE_LOCK_CONFIRMED, lock_confirmed);
        out_state.putBoolean(STATE_LOCK_CHECK_OPEN, lock_check_open);
    }

    /** Asks for the phone's screen lock. Without a lock there is nothing to check. */
    private void ask_for_device_lock()
    {
        final int result = DeviceLockCheck.open(this, REQUEST_CODE_DEVICE_LOCK, String.valueOf(getTitle()),
                                                getString(R.string.export_confirm_lock));
        if (result == DeviceLockCheck.RESULT_NO_LOCK)
        {
            lock_confirmed = true;
            show_secrets();
        }
        else if (result == DeviceLockCheck.RESULT_CHECK_OPENED)
        {
            lock_check_open = true;
        }
        else
        {
            // a lock is set but could not be checked: never show the secrets then
            Toast.makeText(this, R.string.lock_check_failed, Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onActivityResult(int request_code, int result_code, Intent data)
    {
        super.onActivityResult(request_code, result_code, data);
        if (request_code != REQUEST_CODE_DEVICE_LOCK)
        {
            return;
        }
        lock_check_open = false;
        if (result_code == RESULT_OK)
        {
            lock_confirmed = true;
            show_secrets();
        }
        else
        {
            // not confirmed (or cancelled): close, nothing was shown
            finish();
        }
    }

    /** Before the screen lock is confirmed: no keys on the screen, no export button. */
    private void hide_secrets()
    {
        try
        {
            final TextView text_toxpass = findViewById(R.id.text_toxpass);
            final TextView text_dbpass = findViewById(R.id.text_dbpass);
            text_toxpass.setText("");
            text_dbpass.setText("");
            findViewById(R.id.export_full_as_zip).setVisibility(View.GONE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** After the screen lock is confirmed: the keys (only when opened from the maintenance screen) and the export button. */
    private void show_secrets()
    {
        try
        {
            final TextView text_toxpass = findViewById(R.id.text_toxpass);
            final TextView text_dbpass = findViewById(R.id.text_dbpass);
            final String act = getIntent().getStringExtra("act");
            if ("MaintenanceActivity".equals(act))
            {
                text_toxpass.setText(TrifaSetPatternActivity.bytesToString(TrifaSetPatternActivity.sha256(TrifaSetPatternActivity.StringToBytes2(PREF__DB_secrect_key))));
                text_dbpass.setText(PREF__DB_secrect_key);
            }
            else
            {
                text_toxpass.setText("");
                text_dbpass.setText("");
            }
            findViewById(R.id.export_full_as_zip).setVisibility(View.VISIBLE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void export_all_files(final Context context)
    {
        try
        {
            new export_all_files_async_task(context).execute();
        }
        catch (Exception e)
        {
        }
    }

    private static class export_all_files_async_task extends AsyncTask<Void, Void, Boolean>
    {
        private ProgressDialog dialog;
        private final Context c;

        public export_all_files_async_task(Context c)
        {
            this.c = c;
            dialog = new ProgressDialog(c);
        }

        @Override
        protected void onPreExecute()
        {
            manually_log_out();

            clear_group_peers();

            dialog.setMessage(UiFormat.text(R.string.export_running));
            dialog.setCancelable(false);
            dialog.show();
        }

        @Override
        protected Boolean doInBackground(Void... args)
        {
            try
            {
                String export_dir_string = c.getExternalFilesDir(null).getAbsolutePath() + SD_CARD_FULL_FILES_EXPORT_DIR;

                // make directory
                File export_dir = new File(export_dir_string);
                export_dir.mkdirs();

                // first export the tox save file unencrypted
                final String export_tox_file = export_dir_string + "/" + "unsecure_export_savedata.tox";
                System.out.println("XXXXXXXXX:" + export_tox_file);
                export_savedata_file_unsecure("_", export_tox_file);

                // now export all other files
                final ArrayList<String> files_to_export = new ArrayList<>();
                final ArrayList<String> files_to_export_optional = new ArrayList<>();
                files_to_export.add(c.getDir("dbs", MODE_PRIVATE).getAbsolutePath() + "/" + MAIN_DB_NAME);
                files_to_export_optional.add(c.getDir("dbs", MODE_PRIVATE).getAbsolutePath() + "/" + MAIN_DB_NAME + DB_SHM_EXT);
                files_to_export_optional.add(c.getDir("dbs", MODE_PRIVATE).getAbsolutePath() + "/" + MAIN_DB_NAME + DB_WAL_EXT);
                //
                files_to_export.add(c.getDir("vfs", MODE_PRIVATE).getAbsolutePath() + "/" + MAIN_VFS_NAME);
                files_to_export_optional.add(c.getDir("vfs", MODE_PRIVATE).getAbsolutePath() + "/" + MAIN_VFS_NAME + DB_SHM_EXT);
                files_to_export_optional.add(c.getDir("vfs", MODE_PRIVATE).getAbsolutePath() + "/" + MAIN_VFS_NAME + DB_WAL_EXT);

                for (String export_file : files_to_export)
                {
                    System.out.println("XXXXXXXXX:" + export_file + " -> " + export_dir_string + "/" + new File(export_file).getName());
                    final String dst_file = export_dir_string + "/" + new File(export_file).getName();
                    io_file_copy(new File(export_file), new File(dst_file));
                }

                for (String export_file : files_to_export_optional)
                {
                    try
                    {
                        System.out.println("XXXXXXXXX:optinal:" + export_file + " -> " + export_dir_string + "/" + new File(export_file).getName());
                        final String dst_file = export_dir_string + "/" + new File(export_file).getName();
                        io_file_copy(new File(export_file), new File(dst_file));
                    }
                    catch(Exception e)
                    {
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
                display_toast(UiFormat.text(R.string.export_error), true, 0);
                return false;
            }

            return true;
        }

        @Override
        protected void onPostExecute(Boolean result)
        {
            if (dialog.isShowing())
            {
                dialog.dismiss();
            }

            if (result)
            {
                display_toast(UiFormat.text(R.string.export_ready), true, 0);
            }
        }
    }
}