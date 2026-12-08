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

import android.app.AlarmManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.util.Log;

import androidx.appcompat.app.AlertDialog;

/**
 * The "startup permissions" flow. It runs once when the app starts and
 * asks for the two things TRIfA needs to work reliably in the background:
 *
 *   step 1: exemption from battery optimization (Android 6+)
 *           Without it, Android may stop the app in the background and
 *           messages are not received until the user opens the app again.
 *
 *   step 2: "Alarms and reminders" / exact alarms (Android 12+)
 *           Battery saving mode uses an alarm to wake up and check for
 *           messages. Without this permission only inexact alarms are
 *           possible, so wakeups can be delayed a lot by the system.
 *
 * HOW THE FLOW WORKS (for reviewers):
 *   - MainActivity.onResume() calls on_activity_resumed().
 *   - Step 1 shows a dialog. "OK, take me there" opens the system screen
 *     with startActivityForResult(). "no" remembers the answer and
 *     continues with step 2 right away.
 *   - When the user comes back from the system screen, Android calls
 *     MainActivity.onActivityResult(), which calls on_activity_result()
 *     here, and the flow continues with the next step.
 *   - Step 2 works the same way, and then the flow is finished.
 *
 * IMPORTANT ANDROID LIMITS (why we cannot "just set it directly"):
 *   - Battery optimization: the system shows its own "allow?" dialog
 *     (ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS). The user must tap
 *     "Allow" there. No app can whitelist itself silently.
 *   - Exact alarms: there is NO API to grant this to yourself at all.
 *     The best any app can do is open the app's own "Alarms and
 *     reminders" screen (ACTION_REQUEST_SCHEDULE_EXACT_ALARM) where the
 *     user flips one switch. That is what step 2 does.
 *
 * NOT NAGGING THE USER:
 *   - If the user taps "no", that is remembered in SharedPreferences and
 *     the question is not asked again on later starts.
 *   - If something is already allowed, nothing is asked.
 *   - The flow runs at most once per app process start.
 */
public class HelperStartupPermissions
{
    private static final String TAG = "trifa.Hlp.StartupPerm";

    // SharedPreferences keys: set to true when the user explicitly taps "no".
    private static final String PREF_BATTERY_OPT_DECLINED = "startup_battery_optimization_declined";
    private static final String PREF_EXACT_ALARM_DECLINED = "startup_exact_alarm_declined";

    // True once the whole flow has finished in this app process.
    // A fresh app start (new process) resets this automatically.
    private static boolean flow_done_this_session = false;

    /**
     * Called from MainActivity.onResume(). Starts the flow if it is not
     * already running and has not already finished in this app process.
     */
    static void on_activity_resumed(MainActivity activity)
    {
        try
        {
            if (activity == null)
            {
                return;
            }

            if (flow_done_this_session)
            {
                // already asked everything in this app process
                return;
            }

            if (activity.startup_permissions_flow_running)
            {
                // a dialog is already showing, or the user is currently
                // in a system settings screen -> do not start again
                return;
            }

            activity.startup_permissions_flow_running = true;
            ask_battery_optimization(activity);
        }
        catch (Exception e)
        {
            Log.i(TAG, "on_activity_resumed:EE:" + e.getMessage());
            if (activity != null)
            {
                activity.startup_permissions_flow_running = false;
            }
        }
    }

    /**
     * Called from MainActivity.onActivityResult() when the user comes back
     * from one of the system settings screens we opened. Continues the flow.
     */
    static void on_activity_result(MainActivity activity, int requestCode)
    {
        try
        {
            if (activity == null)
            {
                return;
            }

            if (requestCode == MainActivity.WhiteListFromDozeActivity_ID)
            {
                // back from the battery optimization screen -> step 2
                ask_battery_optimization_done(activity);
            }
            else if (requestCode == MainActivity.ExactAlarmSettingsActivity_ID)
            {
                // back from the "Alarms and reminders" screen -> finished
                finish_flow(activity);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "on_activity_result:EE:" + e.getMessage());
            if (activity != null)
            {
                finish_flow(activity);
            }
        }
    }

    // ------------------------------------------------------------------
    // step 1: battery optimization exemption
    // ------------------------------------------------------------------

    private static void ask_battery_optimization(MainActivity activity)
    {
        // Below Android 6 (M) there is no battery optimization -> step 2.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
        {
            ask_exact_alarm(activity);
            return;
        }

        // PowerSaverHelper returns the direct "allow?" system intent, or
        // null when the app is already exempt (or the state is unknown).
        Intent request_intent = null;
        try
        {
            request_intent = PowerSaverHelper.prepareIntentForWhiteListingOfBatteryOptimization(
                    activity, activity.getPackageName(), false);
        }
        catch (Exception e)
        {
            Log.i(TAG, "ask_battery_optimization:EE01:" + e.getMessage());
        }

        if (request_intent == null)
        {
            // already exempt, or we cannot find out -> nothing to ask
            ask_exact_alarm(activity);
            return;
        }

        if (was_declined(activity, PREF_BATTERY_OPT_DECLINED))
        {
            // the user said "no" on an earlier start -> do not nag
            ask_exact_alarm(activity);
            return;
        }

        // Fallback for devices where the direct "allow?" dialog does not
        // exist: the general battery optimization list in the settings.
        Intent fallback_intent = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);

        show_ask_dialog(activity,
                        activity.getString(R.string.MainActivity_battery_optimization_title),
                        activity.getString(R.string.MainActivity_add_to_batt_opt),
                        request_intent,
                        fallback_intent,
                        MainActivity.WhiteListFromDozeActivity_ID,
                        PREF_BATTERY_OPT_DECLINED);
    }

    private static void ask_battery_optimization_done(MainActivity activity)
    {
        // Whether the user allowed it or not, continue with step 2.
        // The actual state is checked again on the next app start.
        ask_exact_alarm(activity);
    }

    // ------------------------------------------------------------------
    // step 2: "Alarms and reminders" (exact alarms)
    // ------------------------------------------------------------------

    private static void ask_exact_alarm(MainActivity activity)
    {
        // Below Android 12 (S) this permission does not exist -> finished.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
        {
            finish_flow(activity);
            return;
        }

        boolean can_schedule_exact = true;
        try
        {
            AlarmManager alarmManager = (AlarmManager) activity.getSystemService(Context.ALARM_SERVICE);
            if (alarmManager != null)
            {
                can_schedule_exact = alarmManager.canScheduleExactAlarms();
            }
        }
        catch (Exception e)
        {
            // if we cannot check, assume "allowed" and do not bother the user
            Log.i(TAG, "ask_exact_alarm:EE01:" + e.getMessage());
            can_schedule_exact = true;
        }

        if (can_schedule_exact)
        {
            // already allowed -> nothing to ask
            finish_flow(activity);
            return;
        }

        if (was_declined(activity, PREF_EXACT_ALARM_DECLINED))
        {
            // the user said "no" on an earlier start -> do not nag
            finish_flow(activity);
            return;
        }

        // Direct deep link into THIS app's "Alarms and reminders" screen.
        // Android does not allow any app to grant this permission to
        // itself, the user must flip the switch there.
        Intent request_intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
        request_intent.setData(Uri.parse("package:" + activity.getPackageName()));

        // Fallback: the app info page, from which the user can reach
        // "Alarms and reminders" manually.
        Intent fallback_intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        fallback_intent.setData(Uri.parse("package:" + activity.getPackageName()));

        show_ask_dialog(activity,
                        activity.getString(R.string.MainActivity_exact_alarm_title),
                        activity.getString(R.string.MainActivity_exact_alarm_message),
                        request_intent,
                        fallback_intent,
                        MainActivity.ExactAlarmSettingsActivity_ID,
                        PREF_EXACT_ALARM_DECLINED);
    }

    // ------------------------------------------------------------------
    // shared helpers
    // ------------------------------------------------------------------

    /**
     * Shows one "please allow X" dialog with two buttons:
     *   "OK, take me there" -> opens the system settings screen
     *   "no"                -> remembers the answer, continues the flow
     */
    private static void show_ask_dialog(final MainActivity activity, String title, String message,
                                        final Intent settings_intent, final Intent fallback_intent,
                                        final int request_code, final String declined_pref_key)
    {
        try
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(activity);
            builder.setTitle(title);
            builder.setMessage(message);
            builder.setCancelable(false);

            builder.setPositiveButton(R.string.MainActivity_ok_take_me_there_button,
                                      new DialogInterface.OnClickListener()
                                      {
                                          @Override
                                          public void onClick(DialogInterface dialog, int which)
                                          {
                                              open_settings_screen(activity, settings_intent, fallback_intent,
                                                                   request_code);
                                          }
                                      });

            builder.setNegativeButton(R.string.MainActivity_no_button,
                                      new DialogInterface.OnClickListener()
                                      {
                                          @Override
                                          public void onClick(DialogInterface dialog, int which)
                                          {
                                              remember_declined(activity, declined_pref_key);
                                              continue_after_step(activity, request_code);
                                          }
                                      });

            AlertDialog ad = builder.create();
            ad.setCanceledOnTouchOutside(false);
            ad.show();
        }
        catch (Exception e)
        {
            // showing a dialog can fail (for example when the activity is
            // already going away). never crash, just continue the flow.
            Log.i(TAG, "show_ask_dialog:EE:" + e.getMessage());
            continue_after_step(activity, request_code);
        }
    }

    /**
     * Opens a system settings screen with startActivityForResult(), so we
     * get called again when the user comes back. Tries the direct intent
     * first, then the fallback intent, then gives up without crashing.
     */
    private static void open_settings_screen(MainActivity activity, Intent settings_intent, Intent fallback_intent,
                                             int request_code)
    {
        // ------ pick the intent: direct screen if the device has it ------
        Intent intent_to_open = settings_intent;
        try
        {
            if (activity.getPackageManager().resolveActivity(settings_intent, 0) == null)
            {
                intent_to_open = fallback_intent;
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "open_settings_screen:EE01:" + e.getMessage());
            intent_to_open = fallback_intent;
        }

        // ------ open it, with the fallback as a safety net ------
        try
        {
            activity.startActivityForResult(intent_to_open, request_code);
        }
        catch (Exception e)
        {
            Log.i(TAG, "open_settings_screen:EE02:" + e.getMessage());
            try
            {
                activity.startActivityForResult(fallback_intent, request_code);
            }
            catch (Exception e2)
            {
                // neither screen could be opened -> continue the flow,
                // the questions will be asked again on the next app start
                Log.i(TAG, "open_settings_screen:EE03:" + e2.getMessage());
                continue_after_step(activity, request_code);
            }
        }
    }

    /**
     * After a step is answered (or could not be shown), move on:
     * step 1 -> step 2, step 2 -> finished.
     */
    private static void continue_after_step(MainActivity activity, int request_code)
    {
        if (request_code == MainActivity.WhiteListFromDozeActivity_ID)
        {
            ask_exact_alarm(activity);
        }
        else
        {
            finish_flow(activity);
        }
    }

    private static void finish_flow(MainActivity activity)
    {
        activity.startup_permissions_flow_running = false;
        flow_done_this_session = true;
        Log.i(TAG, "startup permissions flow finished");
    }

    private static boolean was_declined(Context context, String pref_key)
    {
        try
        {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            return prefs.getBoolean(pref_key, false);
        }
        catch (Exception e)
        {
            Log.i(TAG, "was_declined:EE:" + e.getMessage());
            return false;
        }
    }

    private static void remember_declined(Context context, String pref_key)
    {
        try
        {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            prefs.edit().putBoolean(pref_key, true).apply();
        }
        catch (Exception e)
        {
            Log.i(TAG, "remember_declined:EE:" + e.getMessage());
        }
    }
}
