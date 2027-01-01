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

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.zoffcc.applications.sorm.FriendList;
import com.zoffcc.applications.sorm.Message;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import static com.zoffcc.applications.trifa.MainActivity.PREF__notification;
import static com.zoffcc.applications.trifa.MainActivity.PREF__notification_show_content;
import static com.zoffcc.applications.trifa.MainActivity.context_s;

/**
 * The notification when a friend reacts to one of our messages.
 * <p>
 * It is not the same one as for new messages: a reaction does not make a message unread, and a
 * new message that comes after a reaction must still make a sound.
 */
final class ReactionNotification
{
    private static final String TAG = "trifa.ReactNoti";

    private static final int REACTION_NOTIFICATION_ID = 10024;
    private static final int MESSAGE_TEXT_MAX = 100;

    private ReactionNotification()
    {
    }

    // FLOW msg-in | in | ui | notification for a reaction of a friend
    static void show(final Message message, final String emoji)
    {
        try
        {
            final MessageListActivity open_chat = MainActivity.message_list_activity;
            final long friend_number = HelperFriend.tox_friend_by_public_key__wrapper(message.tox_friendpubkey);
            if ((open_chat != null) && (open_chat.get_current_friendnum() == friend_number))
            {
                // the user sees it already
                return;
            }

            final FriendList friend = HelperFriend.main_get_friend(message.tox_friendpubkey);
            if ((!PREF__notification) || (friend == null) || (friend.notification_silent))
            {
                return;
            }

            String title = context_s.getString(R.string.app_name);
            String text = context_s.getString(R.string.chat_reaction_new);
            if (PREF__notification_show_content)
            {
                title = HelperFriend.get_friend_name_from_pubkey(message.tox_friendpubkey);
                text = context_s.getString(R.string.chat_reaction_to_message, emoji, start_of_text(message.text));
            }
            post(title, text);
        }
        catch (Exception e)
        {
            Log.i(TAG, "show:EE:" + e.getMessage());
        }
    }

    private static String start_of_text(final String text)
    {
        if (text == null)
        {
            return "";
        }
        if (text.length() <= MESSAGE_TEXT_MAX)
        {
            return text;
        }

        int end = MESSAGE_TEXT_MAX;
        if (Character.isHighSurrogate(text.charAt(end - 1)))
        {
            // do not cut an emoji in half
            end--;
        }
        return text.substring(0, end) + "\u2026";
    }

    private static void post(final String title, final String text)
    {
        // HINT: a tap does the same as on the notification for a new message
        final Intent intent = new Intent(context_s, StartMainActivityWrapper.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra("CLEAR_NEW_MESSAGE_NOTIFICATION", "1");
        final PendingIntent pending_intent = PendingIntent.getActivity(
                context_s, REACTION_NOTIFICATION_ID, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        final NotificationCompat.Builder builder = new NotificationCompat.Builder(
                context_s, HelperMsgNotification.alert_channel_id());
        HelperMsgNotification.set_alert_before_android_8(builder);
        builder.setSmallIcon(R.drawable.circle_orange)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                // many reactions one after the other make only one sound
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(pending_intent);
        NotificationManagerCompat.from(context_s).notify(REACTION_NOTIFICATION_ID, builder.build());
    }

    static void remove(final Context context)
    {
        NotificationManagerCompat.from(context).cancel(REACTION_NOTIFICATION_ID);
    }
}
