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

import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static com.zoffcc.applications.trifa.HelperToxNotification.tox_notification_change_wrapper;
import static com.zoffcc.applications.trifa.MainActivity.tox_self_get_connection_status;
import static com.zoffcc.applications.trifa.TRIFAGlobals.CONNECTION_STATUS_MANUAL_LOGOUT;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE;
import static com.zoffcc.applications.trifa.TrifaToxService.is_tox_started;
import static com.zoffcc.applications.trifa.TrifaToxService.manually_logged_out;

/**
 * The button in the sidebar to go offline or online.
 * <p>
 * Tox needs some seconds to stop. If the user wants to go online again in that time, we must
 * wait until Tox has stopped, and only then start it.
 * <p>
 * So a tap only remembers what the user wants (in manually_logged_out). One worker thread then
 * stops or starts Tox, one after the other. It always does what the user wanted last.
 */
final class ManualOnlineSwitch
{
    private static final String TAG = "trifa.ManOnlineSwitch";

    // wait this long until Tox has stopped or started, then give up
    private static final long WAIT_MAX_MS = 60 * 1000;
    private static final long WAIT_STEP_MS = 50;

    // only one thread, so Tox can never be stopped and started at the same time
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    // taps that the worker has not finished yet
    private static final AtomicInteger open_taps = new AtomicInteger(0);

    private ManualOnlineSwitch()
    {
    }

    /** The user has tapped the button. Only call this on the UI thread. */
    static void tapped(final MainActivity activity)
    {
        try
        {
            final boolean tox_is_off = (!is_tox_started) && (open_taps.get() == 0);
            final boolean go_online = (manually_logged_out) || (tox_is_off);
            manually_logged_out = !go_online;

            // show it right away. the real connection state comes later
            if (go_online)
            {
                tox_notification_change_wrapper(TOX_CONNECTION_NONE.value, "");
            }
            else
            {
                tox_notification_change_wrapper(CONNECTION_STATUS_MANUAL_LOGOUT, "");
            }

            open_taps.incrementAndGet();
            worker.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        do_what_the_user_wants(activity);
                    }
                    finally
                    {
                        open_taps.decrementAndGet();
                    }
                }
            });
        }
        catch (Exception e)
        {
            Log.i(TAG, "tapped:EE:" + e.getMessage());
        }
    }

    /** Runs on the worker thread. */
    private static void do_what_the_user_wants(final MainActivity activity)
    {
        try
        {
            // the user can tap again at any time: from here on use only this value
            final boolean want_online = !manually_logged_out;
            if (want_online == is_tox_started)
            {
                // nothing to do, but the notification must show the real state again
                if (want_online)
                {
                    tox_notification_change_wrapper(tox_self_get_connection_status(), "");
                }
                return;
            }

            if (want_online)
            {
                activity.global_start_tox();
            }
            else
            {
                MainActivity.global_stop_tox();
            }
            wait_until_tox_is(want_online);
        }
        catch (Exception e)
        {
            Log.i(TAG, "do_what_the_user_wants:EE:" + e.getMessage());
        }
    }

    private static void wait_until_tox_is(final boolean started) throws InterruptedException
    {
        long waited_ms = 0;
        while (is_tox_started != started)
        {
            if (waited_ms >= WAIT_MAX_MS)
            {
                Log.i(TAG, "wait_until_tox_is:gave up, started=" + is_tox_started);
                return;
            }
            Thread.sleep(WAIT_STEP_MS);
            waited_ms = waited_ms + WAIT_STEP_MS;
        }
    }
}
