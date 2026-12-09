package com.zoffcc.applications.trifa;

import android.util.Log;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Call news from toxav arrive on the tox thread. The buttons on the call
 * screen run on the main (UI) thread. When both threads changed the call
 * state, news got lost and the two phones disagreed about the call.
 *
 * So all call news are handed over to the main thread here. They are then
 * handled one after the other, in the order in which they arrived.
 *
 * Every piece of news also gets a number. A call remembers the number it
 * started with, so late news about an OLDER call with the same friend can
 * be recognised and ignored.
 */
class CallEvents
{
    private static final String TAG = "trifa.CallEvents";

    private static final AtomicLong last_number = new AtomicLong(0);

    /** A new number, larger than all numbers handed out before. */
    static long next_number()
    {
        return last_number.incrementAndGet();
    }

    /** A friend is calling us. */
    static void incoming_call(final long friend_number, final int audio_enabled, final int video_enabled)
    {
        final long number = next_number();

        run_on_main_thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    MainActivity.handle_incoming_call(friend_number, audio_enabled, video_enabled, number);
                }
                catch (Throwable e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    /** The state of a call changed: answered, ended, camera on or off, ... */
    static void call_state_changed(final long friend_number, final int new_state)
    {
        final long number = next_number();

        run_on_main_thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    MainActivity.handle_call_state(friend_number, new_state, number);
                }
                catch (Throwable e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    /** A friend went offline, a call with him cannot continue. */
    static void friend_went_offline(final long friend_number)
    {
        final long number = next_number();

        run_on_main_thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    final Callstate call = Callstate.get_by_friend_number(friend_number);

                    if ((call != null) && (number > call.first_event_number))
                    {
                        Log.i(TAG, "friend_went_offline:ending call with friend " + friend_number);
                        HelperCall.end_call_slot(call.slot_index, false);
                    }
                }
                catch (Throwable e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    /**
     * We lost our own connection. Calls with friends who are not connected
     * anymore are over. A call with a friend who is still connected (for
     * example in the same network) keeps running.
     */
    static void self_went_offline()
    {
        final long number = next_number();

        run_on_main_thread(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    // go backwards: ending slot 0 moves slot 1 into slot 0
                    for (int slot = Callstate.SLOT.length - 1; slot >= 0; slot--)
                    {
                        final Callstate call = Callstate.get_slot(slot);

                        if ((call.state == 0) || (number <= call.first_event_number))
                        {
                            continue;
                        }

                        if (HelperCall.is_friend_connected(call.friend_number))
                        {
                            continue;
                        }
                        Log.i(TAG, "self_went_offline:ending call with friend " + call.friend_number);
                        HelperCall.end_call_slot(slot, true);

                    }
                }
                catch (Throwable e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private static void run_on_main_thread(final Runnable runnable)
    {
        try
        {
            // always post, even when we already are on the main thread,
            // so that the order of the news is never changed
            if (MainActivity.main_handler_s != null)
            {
                MainActivity.main_handler_s.post(runnable);
            }
            else
            {
                runnable.run();
            }
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }
}
