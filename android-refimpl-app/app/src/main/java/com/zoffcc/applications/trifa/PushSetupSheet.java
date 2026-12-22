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

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.List;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import static com.zoffcc.applications.trifa.HelperGeneric.get_g_opts;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_FCM_PUSH_URL_PREFIX;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_FCM_PUSH_URL_PREFIX_OLD;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_NTFY_PUSH_URL_PREFIX;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_SUNUP_PUSH_URL_PREFIX;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_TOKEN_DB_KEY;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_TOKEN_DB_KEY_NEED_ACK;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_UP_PUSH_URL_PREFIX;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOX_PUSH_SETUP_HOWTO_URL;

/**
 * The bottom sheet to set up push: choose, change or turn off the push app.
 * <p>
 * The sheet always shows one State. While it is open it looks once per second
 * if the state has changed (for example the push app has answered), and then
 * draws itself again. PushDistributor does the real work.
 */
final class PushSetupSheet
{
    private static final String TAG = "trifa.PushSetupSheet";

    // look for a new state this often
    private static final int CHECK_INTERVAL_MS = 1000;
    // the push app must answer in this time
    private static final int ANSWER_TIMEOUT_MS = 40 * 1000;
    // round corners of the row of the push app in use
    private static final int ROW_CORNER_DP = 9;
    // space around the bell icon in the download rows
    private static final int DOWNLOAD_ICON_PADDING_DP = 7;

    // push apps to install when there is none
    private static final String NTFY_NAME = "ntfy";
    private static final String NTFY_DOWNLOAD_URL = "https://f-droid.org/en/packages/io.heckel.ntfy/";
    private static final String SUNUP_NAME = "Sunup";
    private static final String SUNUP_DOWNLOAD_URL = "https://f-droid.org/en/packages/org.unifiedpush.distributor.sunup/";

    // the servers that the TRIfA app of friends accepts,
    // see HelperRelay.is_valid_pushurl_for_friend_with_whitelist()
    private static final String[] ACCEPTED_SERVERS = {
            NOTIFICATION_NTFY_PUSH_URL_PREFIX,
            NOTIFICATION_SUNUP_PUSH_URL_PREFIX,
            NOTIFICATION_UP_PUSH_URL_PREFIX,
            NOTIFICATION_FCM_PUSH_URL_PREFIX,
            NOTIFICATION_FCM_PUSH_URL_PREFIX_OLD
    };

    /** What the sheet shows. */
    private enum State
    {
        NO_PUSH_APP,        // no push app is installed
        CHOOSE,             // push apps are installed, none is in use
        SET_UP_AGAIN,       // push was set up with the old "Tox ma Notify" app
        WAITING,            // waiting for the push address
        FAILED,             // the push app did not send a push address
        ON,                 // push works
        SERVER_NOT_ACCEPTED // friends can not use the server of this push address
    }

    private final Activity activity;
    private final BottomSheetDialog dialog;
    private final View content;
    private final Handler handler = new Handler(Looper.getMainLooper());
    // what is drawn right now, to draw again only after a change
    private String drawn = "";
    private int waited_ms = 0;

    private PushSetupSheet(final Activity activity)
    {
        this.activity = activity;
        this.dialog = new BottomSheetDialog(activity);
        this.content = LayoutInflater.from(activity).inflate(R.layout.push_setup_sheet, null);
    }

    /** Opens the sheet. */
    static void show(final Activity activity)
    {
        try
        {
            new PushSetupSheet(activity).open();
        }
        catch (Exception e)
        {
            Log.i(TAG, "show:EE:" + e.getMessage());
        }
    }

    private void open()
    {
        draw_if_changed();
        dialog.setContentView(content);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener()
        {
            @Override
            public void onDismiss(DialogInterface d)
            {
                handler.removeCallbacksAndMessages(null);
                // the tip on the main list may have to go away now, or come back
                MainPushTip.update(activity);
            }
        });
        dialog.show();
        ChatMessageSheet.make_sheet_background_transparent(content);
        handler.postDelayed(check_again, CHECK_INTERVAL_MS);
    }

    /** Runs once per second while the sheet is open. */
    private final Runnable check_again = new Runnable()
    {
        @Override
        public void run()
        {
            try
            {
                if ((!dialog.isShowing()) || (activity.isFinishing()))
                {
                    return;
                }

                if (get_g_opts(NOTIFICATION_TOKEN_DB_KEY_NEED_ACK) != null)
                {
                    // the push address is here: close the sheet and ask the user to use it
                    dialog.dismiss();
                    MainActivity.ask_to_use_new_push_token(activity);
                    return;
                }

                if (find_state() == State.WAITING)
                {
                    waited_ms = waited_ms + CHECK_INTERVAL_MS;
                    if (waited_ms >= ANSWER_TIMEOUT_MS)
                    {
                        PushDistributor.set_failed(activity);
                    }
                }
                draw_if_changed();
            }
            catch (Exception e)
            {
                Log.i(TAG, "check_again:EE:" + e.getMessage());
            }
            handler.postDelayed(this, CHECK_INTERVAL_MS);
        }
    };

    // ------------------------------------------------------------------
    // the state
    // ------------------------------------------------------------------

    private State find_state()
    {
        final String address = get_g_opts(NOTIFICATION_TOKEN_DB_KEY);

        if (PushDistributor.app_in_use(activity) != null)
        {
            if (address != null)
            {
                if (is_accepted_server(address))
                {
                    return State.ON;
                }
                return State.SERVER_NOT_ACCEPTED;
            }
            if (PushDistributor.has_failed(activity))
            {
                return State.FAILED;
            }
            return State.WAITING;
        }

        if (PushDistributor.installed_apps(activity).isEmpty())
        {
            return State.NO_PUSH_APP;
        }
        if ((address != null) && (!PushDistributor.was_used_before(activity)))
        {
            return State.SET_UP_AGAIN;
        }
        return State.CHOOSE;
    }

    private static boolean is_accepted_server(final String address)
    {
        for (String server : ACCEPTED_SERVERS)
        {
            if (address.startsWith(server))
            {
                return true;
            }
        }
        return false;
    }

    /** Only the server name of the push address. Never show the full address, it is private. */
    private static String server_name()
    {
        try
        {
            final String host = Uri.parse(get_g_opts(NOTIFICATION_TOKEN_DB_KEY)).getHost();
            if (host != null)
            {
                return host;
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "server_name:EE:" + e.getMessage());
        }
        return "?";
    }

    // ------------------------------------------------------------------
    // drawing
    // ------------------------------------------------------------------

    private void draw_if_changed()
    {
        final State state = find_state();
        final String now = state + ":" + PushDistributor.app_in_use(activity) + ":" +
                           PushDistributor.installed_apps(activity);
        if (now.equals(drawn))
        {
            return;
        }
        drawn = now;

        draw_header_and_text(state);
        draw_rows(state);
        draw_actions(state);
    }

    private void draw_header_and_text(final State state)
    {
        final String app = app_name(PushDistributor.app_in_use(activity));

        if (state == State.NO_PUSH_APP)
        {
            header(activity.getString(R.string.push_status_off), R.color.main_list_metadata, R.color.main_pill_none_bg);
            text(activity.getString(R.string.push_text_what) + "\n\n" + activity.getString(R.string.push_text_none),
                 R.string.push_rows_get);
        }
        else if (state == State.CHOOSE)
        {
            header(activity.getString(R.string.push_status_off), R.color.main_list_metadata, R.color.main_pill_none_bg);
            text(activity.getString(R.string.push_text_what), R.string.push_rows_choose);
        }
        else if (state == State.SET_UP_AGAIN)
        {
            header(activity.getString(R.string.push_status_again), R.color.main_pill_fair_fg, R.color.main_pill_fair_bg);
            text(activity.getString(R.string.push_text_again), R.string.push_rows_choose);
        }
        else if (state == State.WAITING)
        {
            header(activity.getString(R.string.push_status_connecting, app), R.color.main_pill_fair_fg,
                   R.color.main_pill_fair_bg);
            text(activity.getString(R.string.push_text_what), R.string.push_rows_yours);
        }
        else if (state == State.FAILED)
        {
            header(activity.getString(R.string.push_status_failed), R.color.push_bad_fg, R.color.push_bad_bg);
            text(activity.getString(R.string.push_text_failed, app), R.string.push_rows_choose);
        }
        else if (state == State.SERVER_NOT_ACCEPTED)
        {
            header(activity.getString(R.string.push_status_bad_server), R.color.push_bad_fg, R.color.push_bad_bg);
            text(activity.getString(R.string.push_text_bad_server, app, server_name()), R.string.push_rows_yours);
        }
        else
        {
            header(activity.getString(R.string.push_status_on, app), R.color.main_pill_good_fg,
                   R.color.main_pill_good_bg);
            text(activity.getString(R.string.push_text_what), R.string.push_rows_yours);
        }
    }

    /** The bell and the state below the title. */
    private void header(final String status, final int color_res, final int background_res)
    {
        final int color = ContextCompat.getColor(activity, color_res);

        final GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(ContextCompat.getColor(activity, background_res));
        final ImageView icon = content.findViewById(R.id.push_setup_icon);
        icon.setBackground(circle);
        icon.setImageTintList(ColorStateList.valueOf(color));

        final TextView status_view = content.findViewById(R.id.push_setup_status);
        status_view.setText(status);
        status_view.setTextColor(color);
    }

    private void text(final String text, final int rows_title_res)
    {
        ((TextView) content.findViewById(R.id.push_setup_text)).setText(text);
        ((TextView) content.findViewById(R.id.push_setup_rows_title)).setText(rows_title_res);
    }

    private void draw_rows(final State state)
    {
        final LinearLayout rows = content.findViewById(R.id.push_setup_rows);
        rows.removeAllViews();

        if (state == State.NO_PUSH_APP)
        {
            rows.addView(download_row(rows, NTFY_NAME, NTFY_DOWNLOAD_URL));
            rows.addView(download_row(rows, SUNUP_NAME, SUNUP_DOWNLOAD_URL));
            return;
        }

        final String in_use = PushDistributor.app_in_use(activity);
        final List<String> apps = PushDistributor.installed_apps(activity);
        for (String app : apps)
        {
            final View row = app_row(rows, app);
            if (app.equals(in_use))
            {
                mark_row_in_use(row, state);
            }
            else if ((state == State.ON) || (state == State.SERVER_NOT_ACCEPTED))
            {
                set_sub_text(row, activity.getString(R.string.push_row_use_instead));
            }
            rows.addView(row);
        }
    }

    /** A push app to install. A tap opens its download page. */
    private View download_row(final LinearLayout rows, final String name, final String url)
    {
        final View row = LayoutInflater.from(activity).inflate(R.layout.push_setup_row, rows, false);
        final int padding = ChatUI.dp(activity, DOWNLOAD_ICON_PADDING_DP);
        final ImageView icon = row.findViewById(R.id.push_setup_row_app);
        icon.setImageResource(R.drawable.push_ic_bell);
        icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(activity, R.color.main_list_accent)));
        icon.setPadding(padding, padding, padding, padding);
        ((TextView) row.findViewById(R.id.push_setup_row_name)).setText(name);
        set_sub_text(row, activity.getString(R.string.push_row_download));
        set_mark(row, R.drawable.sheet_ic_open, R.color.main_list_metadata);
        row.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                open_url(url);
            }
        });
        return row;
    }

    /** An installed push app. A tap uses it. */
    private View app_row(final LinearLayout rows, final String package_name)
    {
        final View row = LayoutInflater.from(activity).inflate(R.layout.push_setup_row, rows, false);
        try
        {
            final ImageView icon = row.findViewById(R.id.push_setup_row_app);
            icon.setImageDrawable(activity.getPackageManager().getApplicationIcon(package_name));
        }
        catch (Exception e)
        {
            Log.i(TAG, "app_row:icon:EE:" + e.getMessage());
        }
        ((TextView) row.findViewById(R.id.push_setup_row_name)).setText(app_name(package_name));
        // the package name: any app can call itself "ntfy", but this name is unique
        set_sub_text(row, package_name);
        row.findViewById(R.id.push_setup_row_mark).setVisibility(View.GONE);
        row.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if ((find_state() == State.ON) && (package_name.equals(PushDistributor.app_in_use(activity))))
                {
                    // it already works
                    return;
                }
                waited_ms = 0;
                PushDistributor.choose(activity, package_name);
                draw_if_changed();
            }
        });
        return row;
    }

    /** The row of the push app in use: colored, with an icon and a text for the state. */
    private void mark_row_in_use(final View row, final State state)
    {
        if (state == State.ON)
        {
            set_row_background(row, R.color.main_pill_good_bg);
            set_mark(row, R.drawable.pw_ic_check_circle, R.color.main_pill_good_fg);
            set_sub_text(row, activity.getString(R.string.push_row_server, server_name()));
        }
        else if (state == State.WAITING)
        {
            set_row_background(row, R.color.main_pill_fair_bg);
            set_mark(row, R.drawable.pw_ic_autorenew, R.color.main_pill_fair_fg);
            set_sub_text(row, activity.getString(R.string.push_row_waiting));
        }
        else if (state == State.SERVER_NOT_ACCEPTED)
        {
            set_row_background(row, R.color.push_bad_bg);
            set_mark(row, R.drawable.pw_ic_warning, R.color.push_bad_fg);
            set_sub_text(row, activity.getString(R.string.push_row_server, server_name()));
        }
    }

    private void set_row_background(final View row, final int color_res)
    {
        final GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(ChatUI.dp(activity, ROW_CORNER_DP));
        background.setColor(ContextCompat.getColor(activity, color_res));
        row.setBackground(background);
    }

    private void set_mark(final View row, final int icon_res, final int color_res)
    {
        final ImageView mark = row.findViewById(R.id.push_setup_row_mark);
        mark.setImageResource(icon_res);
        mark.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(activity, color_res)));
        mark.setVisibility(View.VISIBLE);
    }

    private static void set_sub_text(final View row, final String text)
    {
        ((TextView) row.findViewById(R.id.push_setup_row_sub)).setText(text);
    }

    /** The name of an app, or its package name if it has none. */
    private String app_name(final String package_name)
    {
        if (package_name == null)
        {
            return "";
        }
        try
        {
            final PackageManager pm = activity.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(package_name, 0)).toString();
        }
        catch (Exception e)
        {
            return package_name;
        }
    }

    // ------------------------------------------------------------------
    // the actions at the bottom
    // ------------------------------------------------------------------

    private void draw_actions(final State state)
    {
        final LinearLayout actions = content.findViewById(R.id.push_setup_actions);
        actions.removeAllViews();

        ChatMessageSheet.add_action(activity, dialog, actions, R.drawable.chat_ic_info, R.string.push_how_to, false,
                                    new Runnable()
                                    {
                                        @Override
                                        public void run()
                                        {
                                            open_url(TOX_PUSH_SETUP_HOWTO_URL);
                                        }
                                    });

        if ((state == State.ON) || (state == State.SERVER_NOT_ACCEPTED))
        {
            ChatMessageSheet.add_action(activity, dialog, actions, R.drawable.chat_ic_delete, R.string.push_turn_off,
                                        true, new Runnable()
                                        {
                                            @Override
                                            public void run()
                                            {
                                                ask_to_turn_off(activity);
                                            }
                                        });
        }
    }

    private static void ask_to_turn_off(final Activity activity)
    {
        final AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle(R.string.push_turn_off);
        builder.setMessage(R.string.info_remove_own_pushurl_confirm_text);
        builder.setNegativeButton(R.string.MainActivity_no_button, null);
        builder.setPositiveButton(R.string.MainActivity_yes_button, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface d, int which)
            {
                PushDistributor.turn_off(activity);
                MainPushTip.update(activity);
            }
        });
        builder.show();
    }

    private void open_url(final String url)
    {
        try
        {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        }
        catch (Exception e)
        {
            // no browser installed
            Log.i(TAG, "open_url:EE:" + e.getMessage());
        }
    }
}
