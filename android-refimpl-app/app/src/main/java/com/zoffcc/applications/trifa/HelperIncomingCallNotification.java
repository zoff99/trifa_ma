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

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import static android.content.Context.NOTIFICATION_SERVICE;

/**
 * The "Incoming call" notification with a FULL SCREEN INTENT.
 *
 * WHY THIS EXISTS (for reviewers):
 * Since Android 10, an app in the background is NOT allowed to simply
 * start an activity ("background activity launch" restriction). A
 * foreground service alone does NOT give that permission. So when a
 * call arrives while the screen is off / the phone is on the lock
 * screen or an Always-On-Display, directly starting CallingActivity
 * can be silently blocked by the system, and the user never sees the
 * accept screen.
 *
 * The official way around this is a notification with a full screen
 * intent: the SYSTEM then starts our accept screen on top of the lock
 * screen / AOD, and turns the screen on for it. That is what this
 * notification does:
 *
 *   - setFullScreenIntent(pendingIntentToCallingActivity, true)
 *   - category CALL (so the system and other apps recognize it as a call)
 *   - ongoing (it stays until the call is answered, declined or ends)
 *   - a notification channel with IMPORTANCE_HIGH (required for full
 *     screen intents to be launched by the system)
 *
 * CallingActivity itself already has showWhenLocked + turnScreenOn
 * (manifest and code), so it can appear over the lock screen.
 *
 * LIFECYCLE:
 *   - posted in MainActivity.handle_incoming_call(), BEFORE the direct
 *     activity start is attempted (the direct start still works and is
 *     faster when the app is visible in the foreground)
 *   - cancelled when the accept screen opens (CallingActivity.onCreate),
 *     and on every call-end path (end_primary_call_or_stop_all,
 *     end_call_slot, CallAudioService.stop_me). It must ALWAYS be
 *     cancelled when the call is over, otherwise the full screen overlay
 *     could stay around forever.
 *
 * ANDROID 14+ NOTE:
 * The USE_FULL_SCREEN_INTENT permission (declared in the manifest) is
 * auto-granted to all apps that target SDK 33 or lower, which this app
 * currently does. If the targetSdk is ever raised to 34+, Android only
 * auto-grants it to calling/alarm apps; a VoIP app would then need
 * Notification.CallStyle + Telecom ConnectionService integration, or the
 * user must grant "full screen notifications" access manually in the
 * system settings, otherwise the system strips the full screen intent
 * and only shows a normal heads-up notification.
 */
public class HelperIncomingCallNotification
{
    private static final String TAG = "trifa.Hlp.InCallNoti";

    // Notification id for the ringing "Incoming call" notification.
    // (886614 is the ongoing audio call notification, do not reuse it.)
    static final int INCOMING_CALL_NOTIFICATION_ID = 886615;

    // Own channel for incoming calls. IMPORTANCE_HIGH is required so the
    // system launches the full screen intent when the screen is off.
    // The channel is silent on purpose: the ringtone is played by the
    // call screen itself, a channel sound would ring twice.
    private static final String CHANNEL_ID = "trifa_incoming_call";

    /**
     * Post the "Incoming call" notification with the full screen intent.
     * Safe to call from any thread; never throws.
     */
    static void show(Context context, String caller_name, boolean video_call)
    {
        try
        {
            if (context == null)
            {
                return;
            }

            NotificationManager nm = (NotificationManager) context.getSystemService(NOTIFICATION_SERVICE);
            if (nm == null)
            {
                return;
            }

            // ------ channel (Android 8+), silent + high importance ------
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            {
                try
                {
                    NotificationChannel channel = new NotificationChannel(
                            CHANNEL_ID, "Incoming call", NotificationManager.IMPORTANCE_HIGH);
                    channel.setDescription("Incoming Tox calls");
                    channel.setSound(null, null);
                    channel.enableVibration(false);
                    channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
                    nm.createNotificationChannel(channel);
                }
                catch (Exception e)
                {
                    Log.i(TAG, "show:EE01:" + e.getMessage());
                }
            }

            // ------ the accept screen, started by the SYSTEM ------
            Intent full_screen_intent = new Intent(context, CallingActivity.class);
            full_screen_intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent full_screen_pending_intent = PendingIntent.getActivity(
                    context, INCOMING_CALL_NOTIFICATION_ID, full_screen_intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            // ------ build the notification ------
            String title = caller_name;
            if ((title == null) || (title.length() == 0))
            {
                title = context.getString(R.string.incoming_call_notification_title_default);
            }

            String text;
            if (video_call)
            {
                text = context.getString(R.string.incoming_call_notification_text_video);
            }
            else
            {
                text = context.getString(R.string.incoming_call_notification_text_audio);
            }

            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.chat_ic_phone)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setCategory(NotificationCompat.CATEGORY_CALL)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(false)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setContentIntent(full_screen_pending_intent)
                    .setFullScreenIntent(full_screen_pending_intent, true);

            nm.notify(INCOMING_CALL_NOTIFICATION_ID, builder.build());
            Log.i(TAG, "show:posted incoming call notification");
        }
        catch (Exception e)
        {
            // a missing notification must never break the call itself
            Log.i(TAG, "show:EE02:" + e.getMessage());
        }
    }

    /**
     * Remove the "Incoming call" notification. Called when the accept
     * screen opens and on every call-end path. Safe to call always,
     * even when no notification was posted; never throws.
     */
    static void cancel(Context context)
    {
        try
        {
            if (context == null)
            {
                return;
            }

            NotificationManager nm = (NotificationManager) context.getSystemService(NOTIFICATION_SERVICE);
            if (nm != null)
            {
                nm.cancel(INCOMING_CALL_NOTIFICATION_ID);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "cancel:EE:" + e.getMessage());
        }
    }
}
