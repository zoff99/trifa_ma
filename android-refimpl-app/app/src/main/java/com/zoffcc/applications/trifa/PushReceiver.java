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

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import static com.zoffcc.applications.trifa.HelperGeneric.get_g_opts;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MAX_PUSH_URL_LENGTH;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_NTFY_PUSH_URL_PREFIX;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_TOKEN_DB_KEY;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_TOKEN_DB_KEY_NEED_ACK;

/**
 * Receives the broadcasts of the push app (for example ntfy).
 * <p>
 * This is the only push receiver that other apps can reach. So the first thing
 * it does is check the secret (see PushDistributor). Everything without the
 * correct secret is dropped. Only after that check it tells the two receivers
 * inside TRIfA, which no other app can reach:
 * <pre>
 *     new push address  ->  MyTokenReceiver
 *     push message      ->  MyExternReceiver (wakes up TRIfA)
 * </pre>
 */
public class PushReceiver extends BroadcastReceiver
{
    private static final String TAG = "trifa.PushReceiver";

    // the broadcasts of the push app, the same list is in AndroidManifest.xml
    private static final String ACTION_NEW_ENDPOINT = "org.unifiedpush.android.connector.NEW_ENDPOINT";
    private static final String ACTION_MESSAGE = "org.unifiedpush.android.connector.MESSAGE";
    private static final String ACTION_UNREGISTERED = "org.unifiedpush.android.connector.UNREGISTERED";
    private static final String ACTION_FAILED = "org.unifiedpush.android.connector.REGISTRATION_FAILED";
    // older push apps send this one instead of REGISTRATION_FAILED
    private static final String ACTION_REFUSED = "org.unifiedpush.android.connector.REGISTRATION_REFUSED";

    private static final String EXTRA_ENDPOINT = "endpoint";
    private static final String ADDRESS_START = "https://";
    private static final String NTFY_ADDRESS_END = "?up=1";

    // the values that MyTokenReceiver and MyExternReceiver expect
    private static final String EXTRA_TOKEN = "token";
    private static final String EXTRA_TASK = "task";
    private static final String TASK_WAKEUP = "wakeup";

    // FLOW push | in | proc | broadcast from the push app -> check the secret, then handle it
    @Override
    public void onReceive(final Context context, final Intent intent)
    {
        try
        {
            if ((intent == null) || (intent.getAction() == null))
            {
                return;
            }

            // ---- the security check: only the chosen push app knows the secret ----
            final String secret = intent.getStringExtra(PushDistributor.EXTRA_SECRET);
            if (!PushDistributor.is_correct_secret(context, secret))
            {
                Log.i(TAG, "wrong secret, dropped");
                return;
            }
            // -----------------------------------------------------------------------

            final String action = intent.getAction();
            if (ACTION_NEW_ENDPOINT.equals(action))
            {
                on_new_address(context, intent.getStringExtra(EXTRA_ENDPOINT));
                PushDistributor.send_received(context, intent.getStringExtra(PushDistributor.EXTRA_MESSAGE_ID));
            }
            else if (ACTION_MESSAGE.equals(action))
            {
                on_push(context);
                PushDistributor.send_received(context, intent.getStringExtra(PushDistributor.EXTRA_MESSAGE_ID));
            }
            else if (ACTION_UNREGISTERED.equals(action))
            {
                // the push app has removed TRIfA. the main list then shows the tip to set up push again
                Log.i(TAG, "unregistered by the push app");
                PushDistributor.forget(context);
            }
            else if ((ACTION_FAILED.equals(action)) || (ACTION_REFUSED.equals(action)))
            {
                Log.i(TAG, "registration failed");
                if (!PushDistributor.has_answered(context))
                {
                    PushDistributor.set_failed(context);
                }
            }
        }
        catch (Exception e)
        {
            // a broken broadcast from another app must never crash TRIfA
            Log.i(TAG, "onReceive:EE:" + e.getMessage());
        }
    }

    /** The push app has sent a push address: hand it to MyTokenReceiver, when it is really a new one. */
    // FLOW push | in | proc | new push address from the push app -> MyTokenReceiver
    private static void on_new_address(final Context context, final String address)
    {
        if ((address == null) || (!address.startsWith(ADDRESS_START)) || (address.length() >= MAX_PUSH_URL_LENGTH))
        {
            Log.i(TAG, "not a valid push address, dropped");
            return;
        }

        if (TrifaToxService.orma == null)
        {
            // TRIfA is still locked, so the address can not be saved now.
            // after the unlock PushDistributor.ask_again() makes the push app send it again
            Log.i(TAG, "locked, will ask again after unlock");
            return;
        }

        PushDistributor.set_answered(context);

        // the push app also sends an address that TRIfA already has: do not ask the user again
        final String clean_address = clean(address);
        if ((clean_address.equals(get_g_opts(NOTIFICATION_TOKEN_DB_KEY))) ||
            (clean_address.equals(get_g_opts(NOTIFICATION_TOKEN_DB_KEY_NEED_ACK))))
        {
            Log.i(TAG, "push address did not change");
            return;
        }

        final Intent intent = new Intent(context, MyTokenReceiver.class);
        intent.putExtra(EXTRA_TOKEN, address);
        context.sendBroadcast(intent);
    }

    /** A push has arrived: MyExternReceiver wakes up TRIfA. The content of the push is not used. */
    // FLOW push | in | proc | push message from the push app -> MyExternReceiver
    private static void on_push(final Context context)
    {
        final Intent intent = new Intent(context, MyExternReceiver.class);
        intent.putExtra(EXTRA_TASK, TASK_WAKEUP);
        context.sendBroadcast(intent);
    }

    /** The push address like MyTokenReceiver saves it: without the "?up=1" of ntfy.sh. */
    private static String clean(final String address)
    {
        if ((address.startsWith(NOTIFICATION_NTFY_PUSH_URL_PREFIX)) && (address.endsWith(NTFY_ADDRESS_END)))
        {
            return address.substring(0, address.length() - NTFY_ADDRESS_END.length());
        }
        return address;
    }
}
