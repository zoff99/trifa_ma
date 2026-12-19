/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2026 Zoff <zoff@zoff.cc>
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

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import com.zoffcc.applications.sorm.OrmaDatabase;

import info.guardianproject.iocipher.VirtualFileSystem;

/**
 * Restarts the app for a change of the password protection.
 * <p>
 * The change itself must run in a fresh process, before anything is opened
 * (see PasswordChangeWorker). So the settings only remember the request,
 * close everything cleanly (tox saves its profile one last time when it
 * stops), and start the app again. The same way as the full import does.
 */
final class PasswordChangeRestart
{
    private static final String TAG = "trifa.PwChangeRestart";

    /** Wait this long for tox to stop, then restart anyway (nothing was changed yet). */
    private static final long TOX_STOP_TIMEOUT_MS = 20000;
    private static final long TOX_STOP_WAIT_STEP_MS = 100;
    /** The new start comes this long after the exit. */
    private static final long RESTART_DELAY_MS = 500;
    /** Request code of the restart alarm (the full import uses 4574). */
    private static final int RESTART_REQUEST_CODE = 4575;
    private static final String THREAD_NAME = "trifa_pw_restart";

    private PasswordChangeRestart()
    {
    }

    /**
     * Remembers that the user wants to change the password protection, then
     * closes everything and restarts. Throws (and changes nothing) if the
     * request could not be stored.
     */
    static void request_change_and_restart(Context context) throws Exception
    {
        PasswordChangeState.set_request(context.getApplicationContext());
        close_and_restart(context);
    }

    /**
     * Closes everything (tox, database, files) on a background thread and
     * starts the app again. Used for the password change and for the
     * compact of the storage: both must run in a fresh process.
     */
    static void close_and_restart(Context context)
    {
        final Context app_context = context.getApplicationContext();
        final Thread t = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                close_everything();
                restart(app_context);
            }
        }, THREAD_NAME);
        t.start();
    }

    /** Stops tox, closes the database and unmounts the files. Never throws. */
    private static void close_everything()
    {
        try
        {
            MainActivity.global_stop_tox();
            final long start_ms = System.currentTimeMillis();
            while (TrifaToxService.is_tox_started)
            {
                if ((System.currentTimeMillis() - start_ms) > TOX_STOP_TIMEOUT_MS)
                {
                    Log.i(TAG, "close_everything:tox did not stop in time, restarting anyway");
                    break;
                }
                Thread.sleep(TOX_STOP_WAIT_STEP_MS);
            }
        }
        catch (Throwable t)
        {
            t.printStackTrace();
        }
        try
        {
            OrmaDatabase.shutdown();
        }
        catch (Throwable t)
        {
            t.printStackTrace();
        }
        try
        {
            HelperGeneric.vfs__unmount();
        }
        catch (Throwable t)
        {
            t.printStackTrace();
        }
    }

    /** The start screen in a new, empty task: what the restart opens. */
    private static Intent make_restart_intent(Context app_context)
    {
        final Intent restart_intent = new Intent(app_context, StartMainActivityWrapper.class);
        restart_intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return restart_intent;
    }

    /**
     * Cancels the restart alarm, if it is still waiting. Called when the app is
     * already started again some other way (for example Android shows the old
     * main screen again, and that opens the start screen): then the alarm must
     * not open the start screen a second time. Never throws.
     */
    static void cancel_restart_alarm(Context app_context)
    {
        try
        {
            int flags = PendingIntent.FLAG_NO_CREATE;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            {
                flags = flags | PendingIntent.FLAG_IMMUTABLE;
            }
            final PendingIntent pending = PendingIntent.getActivity(app_context, RESTART_REQUEST_CODE,
                                                                    make_restart_intent(app_context), flags);
            if (pending == null)
            {
                // no alarm waiting (normal when the alarm itself started the app)
                return;
            }
            Log.i(TAG, "cancel_restart_alarm:alarm cancelled");
            final AlarmManager alarm_manager = (AlarmManager) app_context.getSystemService(Context.ALARM_SERVICE);
            if (alarm_manager != null)
            {
                alarm_manager.cancel(pending);
            }
            pending.cancel();
        }
        catch (Throwable t)
        {
            t.printStackTrace();
        }
    }

    /** True only if the encrypted files are open in this process. Never throws. */
    private static boolean is_vfs_mounted()
    {
        try
        {
            return VirtualFileSystem.get().isMounted();
        }
        catch (Throwable t)
        {
            t.printStackTrace();
            return false;
        }
    }

    /**
     * After the restart, Android shows the old screens again (for example
     * the maintenance screen) until the restart alarm comes, and that alarm
     * can be late by many seconds. Call this at the start of onCreate() of
     * such a screen: if a restart is waiting (compact or password change)
     * and the files are not open, it opens the start screen right now,
     * cancels the alarm and closes this screen. Returns true then.
     * Never throws.
     */
    static boolean continue_restart_now(Activity activity)
    {
        try
        {
            if (is_vfs_mounted())
            {
                return false;
            }
            final Context app_context = activity.getApplicationContext();
            final boolean restart_waiting = VfsCompactor.is_request_pending(app_context) ||
                                            PasswordChangeState.is_request_pending(app_context) ||
                                            PasswordChangeState.has_change_in_progress_file(app_context);
            if (!restart_waiting)
            {
                return false;
            }
            Log.i(TAG, "continue_restart_now:old screen shown again, open the start screen now");
            cancel_restart_alarm(app_context);
            activity.startActivity(make_restart_intent(app_context));
            activity.finish();
            return true;
        }
        catch (Throwable t)
        {
            t.printStackTrace();
            return false;
        }
    }

    /** Schedules a new start of the app and ends this process. Never returns. */
    static void restart(Context app_context)
    {
        try
        {
            int flags = PendingIntent.FLAG_CANCEL_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            {
                flags = flags | PendingIntent.FLAG_IMMUTABLE;
            }
            final PendingIntent pending = PendingIntent.getActivity(app_context, RESTART_REQUEST_CODE,
                                                                    make_restart_intent(app_context), flags);
            final AlarmManager alarm_manager = (AlarmManager) app_context.getSystemService(Context.ALARM_SERVICE);
            if (alarm_manager != null)
            {
                // inexact set(): needs no exact-alarm permission, the app is in the foreground
                alarm_manager.set(AlarmManager.RTC, System.currentTimeMillis() + RESTART_DELAY_MS, pending);
            }
        }
        catch (Throwable t)
        {
            // without the alarm the user starts the app by hand: the request is still remembered
            t.printStackTrace();
        }
        Log.i(TAG, "restart:exit");
        System.exit(0);
    }
}
