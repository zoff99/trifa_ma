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

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;

import static com.zoffcc.applications.trifa.HelperMsgNotification.change_msg_notification;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_EDIT_ACTION.NOTIFICATION_EDIT_ACTION_EMPTY_THE_LIST;
import static com.zoffcc.applications.trifa.TrifaToxService.vfs;


public class StartMainActivityWrapper extends AppCompatActivity
{
    private static final String TAG = "trifa.MainActivityWrpr";
    boolean set_pattern = true;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        on_create_handle_extras(savedInstanceState);

        boolean already_mounted = false;

        Log.i(TAG, "0001");
        /* if the database is already mounted, then it means its already unlocked */
        try
        {
            Log.i(TAG, "0002");
            if (vfs.isMounted())
            {
                Log.i(TAG, "0003");
                already_mounted = true;
                Log.i(TAG, "0004");
            }
            Log.i(TAG, "0005");
        }
        catch (Exception e)
        {
            Log.i(TAG, "0006");
            e.printStackTrace();
        }

        Log.i(TAG, "0007");

        if (route_to_password_change(already_mounted))
        {
            return;
        }

        if (route_to_vfs_compact(already_mounted))
        {
            return;
        }

        if (already_mounted)
        {
            Log.i(TAG, "0008");
            /* skip the password enter screen
             * jump directly to MainActivity and try to mount/use the Database
             */
            Intent pattern = new Intent(this, MainActivity.class);
            startActivity(pattern);

            Log.i(TAG, "0009");

            finish();
        }
        else
        {
            Log.i(TAG, "0010");

            /* now we need to figure out if this is the first time the user starts this app
             */
            SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(this);
            boolean pw_set_screen_done = settings.getBoolean("PW_SET_SCREEN_DONE", false);
            set_pattern = !pw_set_screen_done;

            Log.i(TAG, "0011");

            if (set_pattern)
            {
                /* this is the first time the user starts this app
                 * ask the user to enter a password or skip
                 */
                Intent pattern = new Intent(this, SetPasswordActivity.class);
                startActivity(pattern);
                finish();
            }
            else
            {
                Log.i(TAG, "0012");

                /* the user has already started the app and set a password
                 * now prompt to enter the password
                 */
                Intent pattern = new Intent(this, CheckPasswordActivity.class);
                startActivity(pattern);
                finish();
            }
        }
    }

    /**
     * A change of the password protection was asked for, or has not finished:
     * then the change screen comes first, before anything is opened.
     * If this process has the data open already, it restarts first (the
     * change must run in a fresh process). Returns true if it took over.
     */
    private boolean route_to_password_change(boolean already_mounted)
    {
        try
        {
            if (!PasswordChangeState.must_block_main_activity(this))
            {
                return false;
            }
            if (already_mounted || (TrifaToxService.orma != null))
            {
                Log.i(TAG, "route_to_password_change:data is open, restart first");
                PasswordChangeRestart.restart(getApplicationContext());
                return true;
            }
            Log.i(TAG, "route_to_password_change:open the change screen");
            // the app is started now: the restart alarm must not open this screen a second time
            PasswordChangeRestart.cancel_restart_alarm(getApplicationContext());
            final Intent intent = new Intent(this, PasswordChangeActivity.class);
            startActivity(intent);
            finish();
            return true;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return false;
    }

    /**
     * A compact of the storage was asked for: then the compact screen comes
     * first, before anything opens the storage (it must be the only user).
     * If this process has the data open already, it restarts first.
     * Returns true if it took over.
     */
    private boolean route_to_vfs_compact(boolean already_mounted)
    {
        try
        {
            if (!VfsCompactor.is_request_pending(this))
            {
                return false;
            }
            if (already_mounted || (TrifaToxService.orma != null))
            {
                Log.i(TAG, "route_to_vfs_compact:data is open, restart first");
                PasswordChangeRestart.restart(getApplicationContext());
                return true;
            }
            Log.i(TAG, "route_to_vfs_compact:open the compact screen");
            // the app is started now: the restart alarm must not open this screen a second time
            PasswordChangeRestart.cancel_restart_alarm(getApplicationContext());
            final Intent intent = new Intent(this, VfsCompactActivity.class);
            intent.putExtra(VfsCompactActivity.EXTRA_AT_START, true);
            startActivity(intent);
            finish();
            return true;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return false;
    }

    /** Part of onCreate(): handles the extras the app was started with. */
    private void on_create_handle_extras(final Bundle savedInstanceState)
    {
        try
        {
            super.onCreate(savedInstanceState);

            Log.i(TAG, "onCreate");

            // need this for "dp2px" to work !! -------
            // need this for "dp2px" to work !! -------
            MainActivity.resources = this.getResources();
            MainActivity.metrics = MainActivity.resources.getDisplayMetrics();
            // need this for "dp2px" to work !! -------
            // need this for "dp2px" to work !! -------

            try
            {
                getIntent().getExtras();  // kept for side effects (was assigned to unused variable "extras")
                // Log.i(TAG, "change_msg_notification:extras=" + extras + " i=" + getIntent());
                String should_clear_notification_list = getIntent().getStringExtra("CLEAR_NEW_MESSAGE_NOTIFICATION");
                Log.i(TAG, "change_msg_notification:extra:" + should_clear_notification_list);
                if (should_clear_notification_list != null)
                {
                    if (should_clear_notification_list.equalsIgnoreCase("1"))
                    {
                        change_msg_notification(NOTIFICATION_EDIT_ACTION_EMPTY_THE_LIST.value, "", null, null);
                    }
                }
            }
            catch (Exception e)
            {
                Log.i(TAG, "change_msg_notification:EE01:" + e.getMessage());
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}

