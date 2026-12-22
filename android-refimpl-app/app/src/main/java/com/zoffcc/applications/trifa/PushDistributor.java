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

import android.app.BroadcastOptions;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.util.Log;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import static com.zoffcc.applications.trifa.HelperGeneric.del_g_opts;
import static com.zoffcc.applications.trifa.HelperRelay.remove_own_pushurl_in_db;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_TOKEN_DB_KEY_NEED_ACK;

/**
 * The push app (UnifiedPush calls it "distributor", for example ntfy or Sunup)
 * that wakes TRIfA when a message arrives. This class finds the installed push
 * apps, and it asks the one the user has chosen for a push address.
 * <p>
 * How it works (see https://unifiedpush.org/developers/spec/android/):
 * <pre>
 *     1. TRIfA makes a random secret and sends it to the chosen push app: REGISTER
 *     2. the push app answers with a push address and this secret:        NEW_ENDPOINT
 *     3. for every push the push app sends a broadcast with this secret:  MESSAGE
 * </pre>
 * The answers arrive in PushReceiver. Only the chosen push app knows the secret,
 * so no other app can give TRIfA a wrong push address or wake it up.
 * <p>
 * The secret must be readable while TRIfA is still locked (a push has to wake it
 * up), so it is in a private settings file and not in the encrypted database.
 * The push address itself is only in the encrypted database.
 */
final class PushDistributor
{
    private static final String TAG = "trifa.PushDistributor";

    // broadcasts that TRIfA sends to the push app
    private static final String ACTION_REGISTER = "org.unifiedpush.android.distributor.REGISTER";
    private static final String ACTION_UNREGISTER = "org.unifiedpush.android.distributor.UNREGISTER";
    private static final String ACTION_MESSAGE_ACK = "org.unifiedpush.android.distributor.MESSAGE_ACK";

    // the values in these broadcasts
    static final String EXTRA_SECRET = "token";
    static final String EXTRA_MESSAGE_ID = "id";
    private static final String EXTRA_APPLICATION = "application";
    private static final String EXTRA_PENDING_INTENT = "pi";
    private static final String EXTRA_FEATURES = "features";
    private static final String EXTRA_DESCRIPTION = "message";
    private static final String FEATURE_BYTES = "org.unifiedpush.android.distributor.feature.BYTES_MESSAGE";
    private static final String DUMMY_ACTION = "org.unifiedpush.dummy_app";
    // only a text for the user, so it is not mixed up with the original TRIfA app
    private static final String OWN_DESCRIPTION = "TRIfAma";

    // the private settings file
    private static final String SETTINGS_FILE = "push_distributor";
    private static final String KEY_CHOSEN_APP = "chosen_app";
    private static final String KEY_SECRET = "secret";
    private static final String KEY_ANSWERED = "answered";
    private static final String KEY_FAILED = "failed";
    private static final String KEY_USED_BEFORE = "used_before";

    private PushDistributor()
    {
    }

    private static SharedPreferences settings(final Context c)
    {
        return c.getApplicationContext().getSharedPreferences(SETTINGS_FILE, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------
    // the push apps on this phone
    // ------------------------------------------------------------------

    /** The package names of all installed push apps. Empty when there is none. */
    static List<String> installed_apps(final Context c)
    {
        // a set: an app could be found more than once
        final LinkedHashSet<String> found = new LinkedHashSet<>();
        try
        {
            final PackageManager pm = c.getPackageManager();
            final List<ResolveInfo> receivers = pm.queryBroadcastReceivers(new Intent(ACTION_REGISTER), 0);
            for (ResolveInfo receiver : receivers)
            {
                if ((receiver.activityInfo != null) && (receiver.activityInfo.exported))
                {
                    found.add(receiver.activityInfo.packageName);
                }
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "installed_apps:EE:" + e.getMessage());
        }
        return new ArrayList<>(found);
    }

    /** The package name of the push app in use. null: none was chosen, or it is not installed any more. */
    static String app_in_use(final Context c)
    {
        try
        {
            final String chosen = settings(c).getString(KEY_CHOSEN_APP, null);
            if ((chosen != null) && (installed_apps(c).contains(chosen)))
            {
                return chosen;
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "app_in_use:EE:" + e.getMessage());
        }
        return null;
    }

    // ------------------------------------------------------------------
    // choose, ask again, turn off
    // ------------------------------------------------------------------

    /** The user has chosen this push app: ask it for a push address. */
    // FLOW push | out | proc | user chose a push app -> new secret, ask it for a push address
    static void choose(final Context c, final String package_name)
    {
        try
        {
            // the old push address ends here, also when it is from the same push app
            turn_off(c);

            // a random UUID comes from SecureRandom, nobody can guess it.
            // commit(): it must be saved before the push app can answer
            settings(c).edit().
                    putString(KEY_CHOSEN_APP, package_name).
                    putString(KEY_SECRET, UUID.randomUUID().toString()).
                    putBoolean(KEY_ANSWERED, false).
                    putBoolean(KEY_FAILED, false).
                    putBoolean(KEY_USED_BEFORE, true).
                    commit();

            send_register(c);
        }
        catch (Exception e)
        {
            Log.i(TAG, "choose:EE:" + e.getMessage());
        }
    }

    /**
     * Asks the push app again for the push address, with the same secret.
     * Call this when TRIfA was unlocked: an address that came while TRIfA was
     * locked could not be saved. The push app then sends the address again.
     */
    // FLOW push | out | proc | after unlock -> ask the push app for the push address again
    static void ask_again(final Context c)
    {
        try
        {
            if (app_in_use(c) != null)
            {
                send_register(c);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "ask_again:EE:" + e.getMessage());
        }
    }

    /** Turns push off: tells the push app, and removes the own push address. */
    // FLOW push | out | proc | turn push off -> unregister at the push app, remove own push address
    static void turn_off(final Context c)
    {
        unregister(c);
        try
        {
            remove_own_pushurl_in_db();
            del_g_opts(NOTIFICATION_TOKEN_DB_KEY_NEED_ACK);
        }
        catch (Exception e)
        {
            Log.i(TAG, "turn_off:EE:" + e.getMessage());
        }
    }

    /** Tells the push app that TRIfA does not want pushes any more, and forgets the secret. */
    static void unregister(final Context c)
    {
        try
        {
            final String chosen = settings(c).getString(KEY_CHOSEN_APP, null);
            final String secret = settings(c).getString(KEY_SECRET, null);
            // forget the secret first: from now on nothing from this push app is accepted
            forget(c);
            if ((chosen != null) && (secret != null))
            {
                final Intent intent = new Intent(ACTION_UNREGISTER);
                intent.setPackage(chosen);
                intent.putExtra(EXTRA_SECRET, secret);
                intent.putExtra(EXTRA_PENDING_INTENT, own_app_proof(c));
                send(c, intent);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "unregister:EE:" + e.getMessage());
        }
    }

    /** Forgets the push app and the secret, without telling the push app. */
    static void forget(final Context c)
    {
        settings(c).edit().
                remove(KEY_CHOSEN_APP).
                remove(KEY_SECRET).
                remove(KEY_ANSWERED).
                remove(KEY_FAILED).
                commit();
    }

    // ------------------------------------------------------------------
    // the state, used by PushReceiver and PushSetupSheet
    // ------------------------------------------------------------------

    /** true: this is the secret that only the chosen push app knows. */
    static boolean is_correct_secret(final Context c, final String secret)
    {
        try
        {
            final String own_secret = settings(c).getString(KEY_SECRET, null);
            if ((own_secret == null) || (own_secret.isEmpty()) || (secret == null))
            {
                return false;
            }
            return own_secret.equals(secret);
        }
        catch (Exception e)
        {
            // when in doubt: not correct
            return false;
        }
    }

    /** The push app has sent a push address. */
    static void set_answered(final Context c)
    {
        settings(c).edit().putBoolean(KEY_ANSWERED, true).putBoolean(KEY_FAILED, false).commit();
    }

    static boolean has_answered(final Context c)
    {
        return settings(c).getBoolean(KEY_ANSWERED, false);
    }

    /** The push app could not make a push address, or it did not answer. */
    static void set_failed(final Context c)
    {
        settings(c).edit().putBoolean(KEY_FAILED, true).commit();
    }

    static boolean has_failed(final Context c)
    {
        return settings(c).getBoolean(KEY_FAILED, false);
    }

    /** true: push was set up inside TRIfA before (and not with the old "Tox ma Notify" app). */
    static boolean was_used_before(final Context c)
    {
        return settings(c).getBoolean(KEY_USED_BEFORE, false);
    }

    /**
     * Call this after a full import. The imported push address can be from another
     * phone, it does not have to be from the old "Tox ma Notify" app. So the push
     * setup sheet must not show the text about that app.
     */
    static void after_import(final Context c)
    {
        try
        {
            // commit(): TRIfA restarts right after the import
            settings(c).edit().putBoolean(KEY_USED_BEFORE, true).commit();
        }
        catch (Exception e)
        {
            Log.i(TAG, "after_import:EE:" + e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // the broadcasts to the push app
    // ------------------------------------------------------------------

    private static void send_register(final Context c)
    {
        final String chosen = settings(c).getString(KEY_CHOSEN_APP, null);
        final String secret = settings(c).getString(KEY_SECRET, null);
        if ((chosen == null) || (secret == null))
        {
            return;
        }

        final Intent intent = new Intent(ACTION_REGISTER);
        // only the chosen push app gets this broadcast, so only it learns the secret
        intent.setPackage(chosen);
        intent.putExtra(EXTRA_SECRET, secret);
        intent.putExtra(EXTRA_FEATURES, new String[]{FEATURE_BYTES});
        intent.putExtra(EXTRA_APPLICATION, c.getPackageName());
        intent.putExtra(EXTRA_PENDING_INTENT, own_app_proof(c));
        intent.putExtra(EXTRA_DESCRIPTION, OWN_DESCRIPTION);
        send(c, intent);
    }

    /** Tells the push app that this message was received. */
    static void send_received(final Context c, final String message_id)
    {
        try
        {
            final String chosen = settings(c).getString(KEY_CHOSEN_APP, null);
            final String secret = settings(c).getString(KEY_SECRET, null);
            if ((chosen == null) || (secret == null) || (message_id == null))
            {
                return;
            }
            final Intent intent = new Intent(ACTION_MESSAGE_ACK);
            intent.setPackage(chosen);
            intent.putExtra(EXTRA_SECRET, secret);
            intent.putExtra(EXTRA_MESSAGE_ID, message_id);
            c.sendBroadcast(intent);
        }
        catch (Exception e)
        {
            Log.i(TAG, "send_received:EE:" + e.getMessage());
        }
    }

    /** The push app reads from this PendingIntent which app has sent the broadcast. It does nothing else. */
    private static PendingIntent own_app_proof(final Context c)
    {
        return PendingIntent.getBroadcast(c, 0, new Intent(DUMMY_ACTION), PendingIntent.FLAG_IMMUTABLE);
    }

    private static void send(final Context c, final Intent intent)
    {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        {
            // Android 14 and newer: Android itself tells the push app who has sent it
            final BroadcastOptions options = BroadcastOptions.makeBasic();
            options.setShareIdentityEnabled(true);
            c.sendBroadcast(intent, null, options.toBundle());
        }
        else
        {
            c.sendBroadcast(intent);
        }
    }
}
