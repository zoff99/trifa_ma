/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2019 Zoff <zoff@zoff.cc>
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
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;
import android.util.Log;
import android.widget.Toast;

import java.util.Locale;

import static com.zoffcc.applications.trifa.HelperGeneric.append_logger_msg;
import static com.zoffcc.applications.trifa.HelperGeneric.trigger_proper_wakeup_outside_tox_service_thread;
import static com.zoffcc.applications.trifa.TrifaToxService.trifa_service_thread;

public class WakeupAlarmReceiver extends BroadcastReceiver
{
    private static final String TAG = "trifa.WakeupAlrmRcvr";
    private static PowerManager.WakeLock wakeup_wakelock;

    // ---------- wakeup alarm test (maintenance screen) ----------
    private static final String TEST_EXTRA = "trifa_wakeup_alarm_test";
    private static final String TEST_EXTRA_PLANNED_AT = "trifa_wakeup_alarm_test_planned_at";
    private static final String TEST_EXTRA_EXACT = "trifa_wakeup_alarm_test_exact";
    // own request code, so the real battery saving alarm (1001) is never replaced
    private static final int TEST_REQUEST_CODE = 9901;
    private static final long TEST_DELAY_MS = 10 * 1000;
    private static final double MILLIS_PER_SECOND = 1000d;

    /**
     * Sets a test alarm the same way TrifaToxService sets the real wakeup alarm:
     * an intent that names this receiver by its class, a PendingIntent and the AlarmManager.
     * want_exact = true  : setExactAndAllowWhileIdle(), needs the "Alarms and reminders" permission
     * want_exact = false : setAndAllowWhileIdle(), the fallback when exact alarms are not allowed
     * When the alarm arrives, onReceive() shows how late it was.
     */
    static void start_test_alarm(final Context context, final boolean want_exact)
    {
        try
        {
            final Context app_context = context.getApplicationContext();
            final AlarmManager am = (AlarmManager) app_context.getSystemService(Context.ALARM_SERVICE);
            if (am == null)
            {
                Log.i(TAG, "start_test_alarm:no AlarmManager");
                return;
            }

            if ((want_exact) && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S))
            {
                if (!am.canScheduleExactAlarms())
                {
                    Toast.makeText(app_context, R.string.maint_alarm_exact_not_allowed, Toast.LENGTH_LONG).show();
                    return;
                }
            }

            final long planned_at = System.currentTimeMillis() + TEST_DELAY_MS;
            final Intent intent_test = new Intent(app_context, WakeupAlarmReceiver.class);
            intent_test.putExtra(TEST_EXTRA, true);
            intent_test.putExtra(TEST_EXTRA_PLANNED_AT, planned_at);
            intent_test.putExtra(TEST_EXTRA_EXACT, want_exact);
            final PendingIntent pending = PendingIntent.getBroadcast(app_context, TEST_REQUEST_CODE, intent_test,
                                                                     PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            {
                if (want_exact)
                {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, planned_at, pending);
                }
                else
                {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, planned_at, pending);
                }
            }
            else
            {
                am.set(AlarmManager.RTC_WAKEUP, planned_at, pending);
            }

            if (want_exact)
            {
                Toast.makeText(app_context, R.string.maint_alarm_set_exact, Toast.LENGTH_LONG).show();
            }
            else
            {
                Toast.makeText(app_context, R.string.maint_alarm_set_inexact, Toast.LENGTH_LONG).show();
            }
            Log.i(TAG, "start_test_alarm:set exact=" + want_exact);
        }
        catch (Exception e)
        {
            Log.i(TAG, "start_test_alarm:EE:" + e.getMessage());
        }
    }

    /**
     * Shows the result of a test alarm.
     * Returns true if the intent was a test alarm (then nothing else must happen).
     */
    private static boolean handle_test_alarm(final Context context, final Intent intent)
    {
        try
        {
            if ((intent == null) || (!intent.getBooleanExtra(TEST_EXTRA, false)))
            {
                return false;
            }

            final long planned_at = intent.getLongExtra(TEST_EXTRA_PLANNED_AT, System.currentTimeMillis());
            final boolean exact = intent.getBooleanExtra(TEST_EXTRA_EXACT, false);
            final double late_seconds = (System.currentTimeMillis() - planned_at) / MILLIS_PER_SECOND;
            final String late_text = String.format(Locale.US, "%.1f", late_seconds);

            int text_id = R.string.maint_alarm_received_inexact;
            if (exact)
            {
                text_id = R.string.maint_alarm_received_exact;
            }
            Log.i(TAG, "test alarm received exact=" + exact + " late_s=" + late_text);
            Toast.makeText(context.getApplicationContext(), context.getString(text_id, late_text), Toast.LENGTH_LONG).show();
            return true;
        }
        catch (Exception e)
        {
            Log.i(TAG, "handle_test_alarm:EE:" + e.getMessage());
            // never swallow a real alarm because of an error here
            return false;
        }
    }
    // ---------- wakeup alarm test end ----------

    @Override
    public void onReceive(Context context, Intent intent2)
    {
        // a test alarm from the maintenance screen only shows its result
        if (handle_test_alarm(context, intent2))
        {
            return;
        }

        if (wakeup_wakelock == null)
        {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            wakeup_wakelock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "trifa:trifa_wakeup_lock");
        }

        final Thread t = new Thread()
        {
            @Override
            public void run()
            {
                if (!wakeup_wakelock.isHeld())
                {
                    wakeup_wakelock.acquire();
                    Log.i(TAG, "acquiring wakelock");
                    TrifaToxService.write_debug_file("AlarmReceiver_aq_wakelock");
                }

                try
                {
                    Log.i(TAG, "AlarmReceiver:" + "onReceive");
                    TrifaToxService.write_debug_file("AlarmReceiver_onReceive");

                    if (trifa_service_thread != null)
                    {
                        append_logger_msg(TAG + "::" + "need_wakeup_now trigger 004");
                        // Pass the exact reason to the trigger method
                        trigger_proper_wakeup_outside_tox_service_thread("SCHED_FULL");
                        TrifaToxService.write_debug_file("AlarmReceiver_interrupt");
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                try
                {
                    Thread.sleep(20 * 1000); // keep wakelock for 20 seconds
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                if (wakeup_wakelock.isHeld())
                {
                    Log.i(TAG, "releasing wakelock");
                    TrifaToxService.write_debug_file("AlarmReceiver_rl_wakelock");
                    wakeup_wakelock.release();
                }
                wakeup_wakelock = null;
            }
        };
        t.start();

    }
}
