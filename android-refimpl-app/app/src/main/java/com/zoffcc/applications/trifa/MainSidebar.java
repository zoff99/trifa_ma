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
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.signature.StringSignatureZ;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.widget.Toolbar;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import de.hdodenhof.circleimageview.CircleImageView;
import info.guardianproject.iocipher.File;

import static com.zoffcc.applications.trifa.HelperGeneric.PUBKEY_SHORT_UI_ID_LEN;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_my_name;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_my_status_message;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_my_toxid;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_self_connection_status;
import static com.zoffcc.applications.trifa.TRIFAGlobals.global_tox_self_status;
import static com.zoffcc.applications.trifa.TrifaToxService.manually_logged_out;

/**
 * The sidebar of the main list. It opens with the button with three lines in the
 * toolbar, or with a swipe from the left edge.
 * <p>
 * The layout is main_sidebar.xml. This class only shows it and tells the listener
 * what was tapped. What an entry does is in MainActivity.
 * All methods must be called on the UI thread.
 */
final class MainSidebar
{
    private static final String TAG = "trifa.MainSidebar";

    // ---- the entries ----
    static final int ENTRY_PROFILE = 0;
    static final int ENTRY_SETTINGS = 1;
    static final int ENTRY_MAINTENANCE = 2;
    static final int ENTRY_JOIN_GROUP = 3;
    static final int ENTRY_ABOUT = 4;
    static final int ENTRY_LOGIN_LOGOUT = 5;
    static final int ENTRY_EXIT = 6;

    private static final int PUBKEY_HEX_LEN = ToxVars.TOX_PUBLIC_KEY_SIZE * 2;
    private static final String INFO_SEPARATOR = " \u00B7 ";
    // the line around the status dot, in the color of the header
    private static final float DOT_LINE_DP = 2f;

    /** Called when the user taps an entry, a button, the avatar or the pencil. */
    interface Listener
    {
        void on_entry(View view, int entry);
    }

    private final Activity activity;
    private final DrawerLayout drawer;
    private final Listener listener;
    // the public key of the generated avatar that is shown now, or "" if there is none
    private String identicon_pubkey = "";

    MainSidebar(final Activity activity, final DrawerLayout drawer, final Toolbar toolbar, final Listener listener)
    {
        this.activity = activity;
        this.drawer = drawer;
        this.listener = listener;

        // the button with three lines in the toolbar opens and closes the sidebar
        final ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(activity, drawer, toolbar,
                                                                       R.string.main_sidebar_menu,
                                                                       R.string.main_sidebar_menu);
        drawer.addDrawerListener(toggle);
        toggle.syncState();

        drawer.addDrawerListener(new DrawerLayout.SimpleDrawerListener()
        {
            @Override
            public void onDrawerStateChanged(final int new_state)
            {
                // the sidebar starts to move: show the newest name, avatar and status
                if (new_state != DrawerLayout.STATE_IDLE)
                {
                    refresh();
                }
            }
        });

        setup_tap(R.id.main_sidebar_avatar, ENTRY_PROFILE);
        setup_tap(R.id.main_sidebar_edit, ENTRY_PROFILE);
        setup_tap(R.id.main_sidebar_profile, ENTRY_PROFILE);
        setup_tap(R.id.main_sidebar_settings, ENTRY_SETTINGS);
        setup_tap(R.id.main_sidebar_maintenance, ENTRY_MAINTENANCE);
        setup_tap(R.id.main_sidebar_join_group, ENTRY_JOIN_GROUP);
        setup_tap(R.id.main_sidebar_about, ENTRY_ABOUT);
        setup_tap(R.id.main_sidebar_login, ENTRY_LOGIN_LOGOUT);
        setup_tap(R.id.main_sidebar_exit, ENTRY_EXIT);
        refresh();
    }

    private void setup_tap(final int view_id, final int entry)
    {
        drawer.findViewById(view_id).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(@NonNull final View v)
            {
                close();
                listener.on_entry(v, entry);
                if (entry == ENTRY_LOGIN_LOGOUT)
                {
                    show_login_toast();
                }
            }
        });
    }

    // ------------------------------------------------------------------
    // open / close
    // ------------------------------------------------------------------

    void close()
    {
        try
        {
            drawer.closeDrawer(GravityCompat.START);
        }
        catch (Exception e)
        {
            Log.i(TAG, "close:EE:" + e.getMessage());
        }
    }

    boolean is_open()
    {
        try
        {
            return drawer.isDrawerOpen(GravityCompat.START);
        }
        catch (Exception e)
        {
            Log.i(TAG, "is_open:EE:" + e.getMessage());
            return false;
        }
    }

    // ------------------------------------------------------------------
    // content
    // ------------------------------------------------------------------

    /** Shows your current name, avatar and status, and the icon to log out or in. */
    void refresh()
    {
        try
        {
            show_name();
            show_status_dot();
            show_login_button();
            show_avatar();
        }
        catch (Throwable t)
        {
            // also catches OutOfMemoryError
            Log.i(TAG, "refresh:EE:" + t.getMessage());
        }
    }

    private void show_name()
    {
        ((TextView) drawer.findViewById(R.id.main_sidebar_name)).setText(global_my_name);

        String info = UiFormat.pubkey_short_for_ui(global_my_toxid, PUBKEY_SHORT_UI_ID_LEN);
        if ((info.length() > 0) && (global_my_status_message != null) && (global_my_status_message.length() > 0))
        {
            info = info + INFO_SEPARATOR + global_my_status_message;
        }
        ((TextView) drawer.findViewById(R.id.main_sidebar_info)).setText(info);
    }

    private void show_status_dot()
    {
        final float density = activity.getResources().getDisplayMetrics().density;
        final GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(ContextCompat.getColor(activity, status_color()));
        dot.setStroke(Math.round(DOT_LINE_DP * density), ContextCompat.getColor(activity, R.color.main_sidebar_header));
        drawer.findViewById(R.id.main_sidebar_status_dot).setBackground(dot);
    }

    private static int status_color()
    {
        if ((manually_logged_out) ||
            (global_self_connection_status == ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE.value))
        {
            return R.color.main_list_dot_offline;
        }
        if (global_tox_self_status == ToxVars.TOX_USER_STATUS.TOX_USER_STATUS_AWAY.value)
        {
            return R.color.main_list_dot_away;
        }
        if (global_tox_self_status == ToxVars.TOX_USER_STATUS.TOX_USER_STATUS_BUSY.value)
        {
            return R.color.main_list_dot_busy;
        }
        return R.color.main_list_dot_online;
    }

    private void show_login_button()
    {
        final ImageView button = drawer.findViewById(R.id.main_sidebar_login);
        int icon_res = R.drawable.main_ic_side_log_out;
        int tip_res = R.string.main_sidebar_log_out_tip;
        if (manually_logged_out)
        {
            icon_res = R.drawable.main_ic_side_log_in;
            tip_res = R.string.main_sidebar_log_in_tip;
        }
        button.setImageResource(icon_res);
        // a long press shows the tooltip, a screen reader reads the description
        TooltipCompat.setTooltipText(button, activity.getString(tip_res));
        button.setContentDescription(activity.getString(tip_res));
    }

    /** The button is only an icon: say what it has just done. */
    private void show_login_toast()
    {
        int text_res = R.string.main_sidebar_log_in_done;
        if (manually_logged_out)
        {
            text_res = R.string.main_sidebar_log_out_done;
        }
        Toast.makeText(activity, text_res, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------
    // your avatar
    // ------------------------------------------------------------------

    private void show_avatar()
    {
        final CircleImageView avatar = drawer.findViewById(R.id.main_sidebar_avatar);
        final File avatar_file = own_avatar_file();
        if (avatar_file == null)
        {
            show_identicon(avatar);
            return;
        }

        identicon_pubkey = "";
        // the file name is always the same: size and date tell Glide that there is a new picture
        final String version = "_own_avatar_" + avatar_file.length() + "_" + avatar_file.lastModified();
        GlideApp.with(activity).
                load(avatar_file).
                diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                signature(new StringSignatureZ(version)).
                into(avatar);
    }

    /** @return your avatar in the encrypted storage, or null if you have not set one */
    private static File own_avatar_file()
    {
        try
        {
            final String file_name = HelperGeneric.get_vfs_image_filename_own_avatar();
            if (file_name == null)
            {
                return null;
            }
            final File file = new File(file_name);
            if (file.length() > 0)
            {
                return file;
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "own_avatar_file:EE:" + e.getMessage());
        }
        return null;
    }

    /** No own avatar: show the generated one, your friends see the same picture. */
    private void show_identicon(final CircleImageView avatar)
    {
        if ((global_my_toxid == null) || (global_my_toxid.length() < PUBKEY_HEX_LEN))
        {
            // Tox has not started yet
            return;
        }
        final String pubkey = global_my_toxid.substring(0, PUBKEY_HEX_LEN);
        if (pubkey.equals(identicon_pubkey))
        {
            return;
        }
        // stop Glide, or it could put an older avatar over this one
        GlideApp.with(activity).clear(avatar);
        avatar.setImageBitmap(Identicon.create_bitmap(pubkey));
        identicon_pubkey = pubkey;
    }
}
