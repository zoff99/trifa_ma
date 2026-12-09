/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * <p>
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License
 * version 2 as published by the Free Software Foundation.
 */

package com.zoffcc.applications.trifa;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.zoffcc.applications.sorm.FriendList;

import java.util.List;

import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * The "Add to call" sheet. It slides up on the call screen and lets the
 * user pick the friend for a second call.
 *
 * This is a dialog and not an activity on purpose: a dialog does not pause
 * the call screen, so camera and audio of the running call stay untouched.
 *
 * How to read this class: start at show(), it calls the other methods in
 * the order in which they appear below.
 */
class AddCallDialog
{
    private static final String TAG = "trifa.AddCallDialog";

    /** The sheet that is open right now, or null if none is open. */
    private static Dialog open_dialog = null;

    /** Open the sheet. Does nothing if no call can be added. */
    static void show(final Activity activity)
    {
        try
        {
            if (!HelperCall.can_add_call())
            {
                return;
            }

            if (open_dialog != null)
            {
                return;
            }

            final Dialog dialog = new Dialog(activity);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setContentView(R.layout.dialog_add_call);

            limit_list_height(activity, dialog);
            fill_friend_list(activity, dialog);
            setup_cancel_button(dialog);
            setup_window(activity, dialog);

            // forget the dialog when the user closes it with "back" or by tapping outside
            dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener()
            {
                @Override
                public void onDismiss(android.content.DialogInterface closed_dialog)
                {
                    if (open_dialog == closed_dialog)
                    {
                        open_dialog = null;
                    }
                }
            });

            open_dialog = dialog;
            dialog.show();
            stretch_to_screen_width(dialog);
        }
        catch (Exception e)
        {
            Log.i(TAG, "show:EE:" + e.getMessage());
            e.printStackTrace();
        }
    }

    /** With many friends the list scrolls, it never grows past half the screen. */
    private static void limit_list_height(final Activity activity, final Dialog dialog)
    {
        final MaxHeightScrollView scroll = dialog.findViewById(R.id.add_call_scroll);
        final int screen_height = activity.getResources().getDisplayMetrics().heightPixels;
        scroll.setMaxHeight(screen_height / 2);
    }

    /** Add one row for every friend that can be called. */
    private static void fill_friend_list(final Activity activity, final Dialog dialog)
    {
        final LinearLayout list = dialog.findViewById(R.id.add_call_list);

        try
        {
            // online friends only, relays are not people
            final List<FriendList> friends = orma.selectFromFriendList().
                    is_relayNotEq(true).
                    TOX_CONNECTION_realNotEq(0).
                    orderByPinnedDesc().
                    orderByLast_online_timestampDesc().
                    toList();

            for (final FriendList friend : friends)
            {
                final long friend_number = tox_friend_by_public_key__wrapper(friend.tox_public_key_string);

                if (friend_number < 0)
                {
                    continue;
                }

                // skip the friend we are already talking to
                if (Callstate.get_by_friend_number(friend_number) != null)
                {
                    continue;
                }

                add_friend_row(activity, dialog, list, get_display_name(friend), friend_number);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "fill_friend_list:EE:" + e.getMessage());
            e.printStackTrace();
        }

        if (list.getChildCount() == 0)
        {
            dialog.findViewById(R.id.add_call_empty).setVisibility(View.VISIBLE);
        }
    }

    /** The alias that the user gave this friend wins over the friend's own name. */
    private static String get_display_name(final FriendList friend)
    {
        if ((friend.alias_name != null) && (friend.alias_name.length() > 0))
        {
            return friend.alias_name;
        }
        return friend.name;










    }

    private static void add_friend_row(final Activity activity, final Dialog dialog, final LinearLayout list,
                                       final String name, final long friend_number)
    {
        final LayoutInflater inflater = LayoutInflater.from(dialog.getContext());
        final TextView row = (TextView) inflater.inflate(R.layout.item_add_call, list, false);
        row.setText(name);
        row.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                dismiss();
                start_call(activity, friend_number);
            }
        });
        list.addView(row);
    }

    // FLOW call | out | ui | start call -> HelperCall.place_call -> native toxav_call
    private static void start_call(final Activity activity, final long friend_number)
    {
        try
        {
            // check again, things may have changed while the sheet was open
            if (!HelperCall.can_add_call())
            {
                return;
            }

            final boolean started = HelperCall.start_second_outgoing_call(friend_number, false);

            if (!started)
            {
                Toast.makeText(activity, R.string.call_add_failed, Toast.LENGTH_LONG).show();
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "start_call:EE:" + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void setup_cancel_button(final Dialog dialog)
    {
        dialog.findViewById(R.id.add_call_cancel).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                dismiss();
            }
        });
    }

    /** Put the sheet at the bottom of the screen. */
    private static void setup_window(final Activity activity, final Dialog dialog)
    {
        final Window window = dialog.getWindow();

        if (window == null)
        {
            return;
        }

        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);

        // if the call screen blocks screenshots, the sheet must block them too
        final int activity_flags = activity.getWindow().getAttributes().flags;
        window.addFlags(activity_flags & WindowManager.LayoutParams.FLAG_SECURE);
    }

    /** This only works after the dialog is shown. */
    private static void stretch_to_screen_width(final Dialog dialog)
    {
        final Window window = dialog.getWindow();

        if (window != null)
        {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /** Close the sheet if it is open. Safe to call from any thread. */
    static void dismiss()
    {
        try
        {
            // views may only be touched on the main (UI) thread
            if (Looper.myLooper() == Looper.getMainLooper())
            {
                dismiss_on_main_thread();
                return;
            }

            new Handler(Looper.getMainLooper()).post(new Runnable()
            {
                @Override
                public void run()
                {
                    dismiss_on_main_thread();
                }
            });
        }
        catch (Exception e)
        {
            Log.i(TAG, "dismiss:EE:" + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void dismiss_on_main_thread()
    {
        try
        {
            if (open_dialog != null)
            {
                final Dialog dialog = open_dialog;
                open_dialog = null;
                dialog.dismiss();
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "dismiss_on_main_thread:EE:" + e.getMessage());
            e.printStackTrace();
        }
    }
}
