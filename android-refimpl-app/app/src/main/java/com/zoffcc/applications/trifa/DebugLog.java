package com.zoffcc.applications.trifa;

import android.util.Log;

/**
 * Debug and performance logging helpers.
 * <p>
 * Moved out of HelperGeneric to keep that class smaller.
 */
public class DebugLog
{
    private static final String TAG = "trifa.DebugLog";

    private static final int CALLER_FRAME = 4;
    private static final int FIRST_FRAME = 3;

    static void print_stack_trace()
    {
        try
        {
            StackTraceElement[] elements = Thread.currentThread().getStackTrace();
            for (int i = FIRST_FRAME; i < elements.length; i++)
            {
                StackTraceElement s = elements[i];
                Log.i("STACK_TRACE:",
                      "STACK_TRACE:\tat " + s.getClassName() + "." + s.getMethodName() + "(" + s.getFileName() + ":" +
                      s.getLineNumber() + ")");
            }
        }
        catch (Exception e)
        {
        }
    }

    /*
     *
     * print the caller method and filename and linenumer
     *
     */
    static void get_caller_method()
    {
        try
        {
            Log.i(TAG, "CALLED_BY:" + Thread.currentThread().getStackTrace()[CALLER_FRAME].getMethodName() + " " +
                       Thread.currentThread().getStackTrace()[CALLER_FRAME].getFileName() + ":" + Thread.currentThread().getStackTrace()[CALLER_FRAME].getLineNumber());
        }
        catch(Exception ignored)
        {
        }
    }

    /*
     * log the source line where this function is called from.
     * good for trace logging.
     */
    // --------- message list performance logging ---------
    // single on/off switch: MainActivity.DEBUG_MESSAGE_LIST_PERF_LOGGING (global config block).
    // every line is prefixed with "PERF:" -> filter with: adb logcat | grep PERF
    static void perf_log(String tag, String msg)
    {
        if (MainActivity.DEBUG_MESSAGE_LIST_PERF_LOGGING)
        {
            Log.i(tag, "PERF: " + msg);
        }
    }

    // --------- incoming message flow / messagelist update logging ---------
    // single on/off switch: MainActivity.DEBUG_INCOMING_MSG_FLOW_LOGGING (global config block).
    // every line is prefixed with "INCMSGFLOW:" -> filter with: adb logcat | grep INCMSGFLOW
    // privacy-safe: log only row ids, counts, timestamps, booleans and decisions -- never
    //               peer pubkeys, nicknames, message text or raw chat ids.
    static void incmsgflow_log(String tag, String msg)
    {
        if (MainActivity.DEBUG_INCOMING_MSG_FLOW_LOGGING)
        {
            Log.i(tag, "INCMSGFLOW: " + msg);
        }
    }

    // one-shot: log when the message list has laid out its rows (the "fully shown" moment)
    static void perf_log_first_layout(final String tag, final String label,
                                      final androidx.recyclerview.widget.RecyclerView rv, final long t_start)
    {
        if (!MainActivity.DEBUG_MESSAGE_LIST_PERF_LOGGING)
        {
            return;
        }
        try
        {
            rv.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener()
            {
                @Override
                public void onGlobalLayout()
                {
                    rv.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    perf_log(tag, label + ":first-layout children=" + rv.getChildCount() +
                                  " +" + (android.os.SystemClock.elapsedRealtime() - t_start) + "ms");
                }
            });
        }
        catch (Exception ignored)
        {
        }
    }
}
