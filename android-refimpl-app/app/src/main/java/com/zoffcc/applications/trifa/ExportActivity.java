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

import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;


import static com.zoffcc.applications.trifa.CallingActivity.initializeScreenshotSecurity;
import static com.zoffcc.applications.trifa.MainActivity.PREF__DB_secrect_key;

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
        // this screen has no header, so use the green of the other screens
        HelperStatusBar.set_status_bar_color(this, R.color.info_header);

        // prevent screenshots and also dont show the window content in recent activity screen
        initializeScreenshotSecurity(this);

        // this screen shows the database key and the tox key:
        // nothing of that before the phone's screen lock is confirmed
        hide_secrets();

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

    /** Before the screen lock is confirmed: no keys on the screen. */
    private void hide_secrets()
    {
        try
        {
            final TextView text_toxpass = findViewById(R.id.text_toxpass);
            final TextView text_dbpass = findViewById(R.id.text_dbpass);
            text_toxpass.setText("");
            text_dbpass.setText("");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** After the screen lock is confirmed: the keys (only when opened from the maintenance screen). */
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
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
