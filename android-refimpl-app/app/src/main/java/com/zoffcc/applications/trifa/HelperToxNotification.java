/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2020 Zoff <zoff@zoff.cc>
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
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import java.util.concurrent.atomic.AtomicLong;

import static android.content.Context.NOTIFICATION_SERVICE;
import static com.zoffcc.applications.trifa.MainActivity.PREF__orbot_enabled;
import static com.zoffcc.applications.trifa.MainActivity.context_s;
import static com.zoffcc.applications.trifa.MainActivity.nmn3;
import static com.zoffcc.applications.trifa.TRIFAGlobals.CONNECTION_STATUS_MANUAL_LOGOUT;
import static com.zoffcc.applications.trifa.TRIFAGlobals.bootstrapping;
import static com.zoffcc.applications.trifa.TrifaToxService.manually_logged_out;

public class HelperToxNotification
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int RETRY_MAX = 10;
    private static final int RETRY_SLEEP_MS = 100;

    private static final String TAG = "trifa.Hlp.ToxNoti";
    static int ONGOING_NOTIFICATION_ID = 1030;

    // Android 17 and newer show the app icon in the notification, and not the small icon.
    // This asks Android to show the small icon, because our circles show the connection state.
    // It is Notification.EXTRA_PREFER_SMALL_ICON (API 37). Older Android versions ignore it.
    private static final String EXTRA_PREFER_SMALL_ICON = "android.app.preferSmallIcon";

    // ------ de-duplication of notification updates ------
    // "last_posted_signature" remembers what the notification looked like
    // when we posted it the last time (connection state + title text).
    // If a new update would show exactly the same thing, we skip the
    // notify() call. Without this, a caller that runs in a fast loop
    // (for example the tox main loop error handler) makes Android re-post
    // the identical notification several times per second, which wakes
    // up every NotificationListenerService on the device each time.
    private static String last_posted_signature = null;

    // Notification updates can arrive from different threads at the same
    // time (each update runs in its own short-lived thread). All reads and
    // writes of "last_posted_signature" therefore happen inside
    // synchronized (NOTIFICATION_LOCK) blocks.
    private static final Object NOTIFICATION_LOCK = new Object();

    // Each change can run in its own thread, so an old one can come after a new one.
    // Then we would still show "sleeping" after we woke up. Every change gets a number,
    // and only the newest one counts.
    private static final AtomicLong newest_change = new AtomicLong(0);
    private static final Object CHANGE_LOCK = new Object();

    /** What the notification shows about the connection to the Tox network. */
    enum ConnectionState
    {
        ONLINE(R.drawable.circle_green_notification),
        ONLINE_TOR(R.drawable.circle_torproxy_notification),
        CONNECTING(R.drawable.circle_orange_notification),
        OFFLINE(R.drawable.circle_red_notification),
        // no connection, because we sleep to save battery. The notification has the same icon as for OFFLINE
        SLEEPING(R.drawable.circle_red_notification),
        LOGGED_OUT(R.drawable.circle_manuallyoffline_notification);

        final int notification_icon;

        ConnectionState(final int notification_icon)
        {
            this.notification_icon = notification_icon;
        }
    }

    // the state of the last notification, the header of the main screen shows it too
    static volatile ConnectionState current_state = ConnectionState.OFFLINE;

    /** Then nobody can be online for us, whatever the database still says. */
    static boolean is_sleeping_or_logged_out()
    {
        return ((current_state == ConnectionState.SLEEPING) || (current_state == ConnectionState.LOGGED_OUT));
    }

    private static void set_current_state(final ConnectionState state)
    {
        current_state = state;
        MainConnectionPill.update();
        MainListRedraw.own_connection_changed();
    }

    static Notification tox_notification_setup(Context c, NotificationManager nmn2)
    {
        Log.i(TAG, "tox_notification_setup:start");

        Intent notificationIntent = new Intent(c, MainActivity.class);
        notificationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(c, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);

        String title;
        if (PREF__orbot_enabled)
        {
            title = service_text(c, R.string.tox_service_offline) + "  [Tor Proxy]";
        }
        else
        {
            title = service_text(c, R.string.tox_service_offline);
        }

        final ConnectionState state = connection_state(0, false);
        set_current_state(state);
        Notification notification2 = build_notification(c, pendingIntent, state, title);

        Log.i(TAG, "tox_notification_setup:end");
        return notification2;
    }

    static void tox_notification_cancel(Context c)
    {
        Log.i(TAG, "tox_notification_cancel:start");

        try
        {
            // remove the notification
            NotificationManager nmn2 = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
            nmn2.cancel(ONGOING_NOTIFICATION_ID);

            // the notification is gone now. forget the signature so the
            // next update posts a fresh notification, even if its content
            // is the same as before the cancel.
            synchronized (NOTIFICATION_LOCK)
            {
                last_posted_signature = null;
            }

            Log.i(TAG, "tox_notification_cancel:OK");
        }
        catch (Exception e3)
        {
            e3.printStackTrace();
        }

        Log.i(TAG, "tox_notification_cancel:end");
    }

    static void tox_notification_change(Context c, NotificationManager nmn2, int a_TOXCONNECTION, String message, final boolean battery_saving_mode_active)
    {
        change_in_order(newest_change.incrementAndGet(), c, nmn2, a_TOXCONNECTION, message, battery_saving_mode_active);
    }

    /** Skips a change that comes too late, because a newer one has already started. */
    private static void change_in_order(final long change_number, final Context c, final NotificationManager nmn2,
                                        final int a_TOXCONNECTION, final String message,
                                        final boolean battery_saving_mode_active)
    {
        synchronized (CHANGE_LOCK)
        {
            if (change_number < newest_change.get())
            {
                Log.i(TAG, "change_in_order:too late, skip");
                return;
            }
            do_change(c, nmn2, a_TOXCONNECTION, message, battery_saving_mode_active);
        }
    }

    private static void do_change(Context c, NotificationManager nmn2, int a_TOXCONNECTION, String message, final boolean battery_saving_mode_active)
    {
        Log.i(TAG, "tox_notification_change:start");

        Intent notificationIntent = new Intent(c, MainActivity.class);
        notificationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(c, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);

        String title = connection_state_title(c, a_TOXCONNECTION, message, battery_saving_mode_active);
        final ConnectionState state = connection_state(a_TOXCONNECTION, battery_saving_mode_active);
        set_current_state(state);

        // ------ post the notification, but only if something changed ------
        // The "signature" contains everything the user can see:
        // - the connection state (it selects the small icon)
        // - the title text (it already contains online/offline,
        //   bootstrapping, Tor proxy, battery saving and manual logout)
        // If both are identical to the last posted notification, there is
        // nothing to update, so we do not call notify() at all.
        final String signature = state + "|" + a_TOXCONNECTION + "|" + title;

        synchronized (NOTIFICATION_LOCK)
        {
            if (signature.equals(last_posted_signature))
            {
                // same content as last time -> do not re-post
                Log.i(TAG, "tox_notification_change:unchanged, skip notify");
                return;
            }

            try
            {
                nmn2.notify(ONGOING_NOTIFICATION_ID, build_notification(c, pendingIntent, state, title));

                // remember the new content only AFTER notify() succeeded.
                // if notify() throws, the next update will try again.
                last_posted_signature = signature;
            }
            catch (Exception e)
            {
                // posting can fail, for example when the app is not allowed
                // to post notifications. do not crash, just log it.
                Log.i(TAG, "tox_notification_change:notify failed:" + e.getMessage());
            }
        }

        Log.i(TAG, "tox_notification_change:end");
    }

    /** Part of tox_notification_change(): returns the notification title for the connection state. */
    private static String connection_state_title(final Context c, final int a_TOXCONNECTION, final String message, final boolean battery_saving_mode_active)
    {
        String title;
        if ((manually_logged_out) || (a_TOXCONNECTION == CONNECTION_STATUS_MANUAL_LOGOUT))
        {
            title = service_text(c, R.string.tox_service_offline_manually);
        }
        else if (bootstrapping)
        {
            Log.i(TrifaToxService.TAG, "change_notification_fg:bootstrapping=true");
            if (PREF__orbot_enabled)
            {
                title = service_text(c, R.string.tox_service_bootstrapping) + " [Tor Proxy] " + message;
            }
            else
            {
                title = service_text(c, R.string.tox_service_bootstrapping) + " " + message;
            }
        }
        else if (a_TOXCONNECTION == 0)
        {
            int offline_text_id = R.string.tox_service_offline;
            if (battery_saving_mode_active)
            {
                offline_text_id = R.string.tox_service_battery_saving;
            }
            if (PREF__orbot_enabled)
            {
                title = service_text(c, offline_text_id) + " [Tor Proxy] " + message;
            }
            else
            {
                title = service_text(c, offline_text_id) + " " + message;
            }
        }
        else if (PREF__orbot_enabled)
        {
            title = service_text(c, R.string.tox_service_online) + " [Tor Proxy] " + message;
        }
        else if (a_TOXCONNECTION == 1)
        {
            title = service_text(c, R.string.tox_service_online) + " [TCP] " + message;
        }
        else
        {
            title = service_text(c, R.string.tox_service_online) + " [UDP] " + message;
        }
        return title;
    }

    private static Notification build_notification(Context c, PendingIntent pendingIntent, ConnectionState state, String title)
    {
        // Use the standard system notification template instead of a custom
        // RemoteViews layout. The OS supplies the correct background and text
        // colors for light/dark mode and for vendor notification styles.
        final Bundle extras = new Bundle();
        extras.putBoolean(EXTRA_PREFER_SMALL_ICON, true);

        return new NotificationCompat.Builder(c, MainActivity.channelId_toxservice)
                .setSmallIcon(state.notification_icon)
                .addExtras(extras)
                .setContentTitle(title)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(pendingIntent)
                .build();
    }

    private static ConnectionState connection_state(final int a_TOXCONNECTION, final boolean battery_saving_mode_active)
    {
        if (manually_logged_out || a_TOXCONNECTION == CONNECTION_STATUS_MANUAL_LOGOUT)
        {
            return ConnectionState.LOGGED_OUT;
        }
        if (bootstrapping)
        {
            return ConnectionState.CONNECTING;
        }
        if (a_TOXCONNECTION == 0)
        {
            return battery_saving_mode_active ? ConnectionState.SLEEPING : ConnectionState.OFFLINE;
        }
        if (PREF__orbot_enabled)
        {
            return ConnectionState.ONLINE_TOR;
        }
        // TCP or UDP
        return ConnectionState.ONLINE;
    }

    static void tox_notification_change_wrapper(int a_TOXCONNECTION, final String message)
    {
        tox_notification_change_wrapper(a_TOXCONNECTION, message, false);
    }

    static void tox_notification_change_wrapper(int a_TOXCONNECTION, final String message, final boolean battery_saving_mode_active)
    {
        Log.i(TAG, "tox_notification_change_wrapper:start");
        final int a_TOXCONNECTION_f = a_TOXCONNECTION;
        final Context static_context = context_s;
        final long change_number = newest_change.incrementAndGet();

        try
        {
            Thread t = new Thread()
            {
                @Override
                public void run()
                {
                    long counter = 0;
                    while (MainActivity.tox_service_fg == null)
                    {
                        counter++;
                        if (counter > RETRY_MAX)
                        {
                            break;
                        }
                        try
                        {
                            Thread.sleep(RETRY_SLEEP_MS);
                        }
                        catch (Exception ignored)
                        {
                        }
                    }

                    try
                    {
                        change_in_order(change_number, static_context, nmn3, a_TOXCONNECTION_f, message, battery_saving_mode_active);
                        Log.i(TAG, "tox_notification_change_wrapper:DONE");
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
            };
            t.start();
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "tox_notification_change_wrapper:EE01:" + e.getMessage());
        }

        Log.i(TAG, "tox_notification_change_wrapper:end");
    }

    /**
     * Builds the start of the service notification title, like "Tox Service: ONLINE".
     * state_text_id is the string resource of the state word.
     */
    private static String service_text(final Context c, final int state_text_id)
    {
        return UiFormat.text(c, R.string.tox_service_prefix) + " " + UiFormat.text(c, state_text_id);
    }
}
