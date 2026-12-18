/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2017 Zoff <zoff@zoff.cc>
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

import android.os.SystemClock;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.text.Html;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.mikepenz.google_material_typeface_library.GoogleMaterial;
import com.mikepenz.iconics.IconicsDrawable;
import com.zoffcc.applications.sorm.GroupDB;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.FriendListFragment.fl_loading_progressbar;
import static com.zoffcc.applications.trifa.HelperGeneric.update_savedata_file_wrapper;
import static com.zoffcc.applications.trifa.HelperGroup.delete_group;
import static com.zoffcc.applications.trifa.HelperGroup.delete_group_all_files;
import static com.zoffcc.applications.trifa.HelperGroup.delete_group_all_messages;
import static com.zoffcc.applications.trifa.HelperGroup.group_identifier_short;
import static com.zoffcc.applications.trifa.HelperGroup.is_group_we_left;
import static com.zoffcc.applications.trifa.HelperGroup.set_group_group_we_left;
import static com.zoffcc.applications.trifa.HelperGroup.tox_group_by_groupid__wrapper;
import static com.zoffcc.applications.trifa.MainActivity.PREF__X_persistent_peerlist;
import static com.zoffcc.applications.trifa.MainActivity.PREF__dark_mode_pref;
import static com.zoffcc.applications.trifa.MainActivity.main_handler_s;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_disconnect;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_get_name;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_is_connected;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_leave;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_mid_announce_leave;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_mid_offline_count;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_mid_on_group_delete;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_mid_online_count;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_offline_peer_count;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_count;
import static com.zoffcc.applications.trifa.TRIFAGlobals.FL_NOTIFICATION_ICON_ALPHA_NOT_SELECTED;
import static com.zoffcc.applications.trifa.TRIFAGlobals.FL_NOTIFICATION_ICON_ALPHA_SELECTED;
import static com.zoffcc.applications.trifa.TRIFAGlobals.FL_NOTIFICATION_ICON_SIZE_DP_NOT_SELECTED;
import static com.zoffcc.applications.trifa.TRIFAGlobals.FL_NOTIFICATION_ICON_SIZE_DP_SELECTED;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

public class GroupListHolder extends RecyclerView.ViewHolder implements View.OnClickListener, View.OnLongClickListener
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_99 = 99;

    private static final String TAG = "trifa.GroupLstHldr";

    private GroupDB group;
    private Context context;

    private TextView textView;
    private TextView statusText;
    private TextView unread_count;
    private de.hdodenhof.circleimageview.CircleImageView avatar;
    private ImageView imageView;
    private ImageView imageView2;
    private ImageView f_notification;
    // the whole right part of the row acts as the bell button
    View f_notification_area = null;
    private ViewGroup f_conf_container_parent;

    synchronized static void remove_progress_dialog()
    {
        try
        {
            fl_loading_progressbar.setVisibility(View.GONE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public GroupListHolder(View itemView, Context c)
    {
        super(itemView);

        // Log.i(TAG, "FriendListHolder");

        this.context = c;

        f_conf_container_parent = (ViewGroup) itemView.findViewById(R.id.f_conf_container_parent);

        textView = (TextView) itemView.findViewById(R.id.f_name);
        statusText = (TextView) itemView.findViewById(R.id.f_status_message);
        unread_count = (TextView) itemView.findViewById(R.id.f_unread_count);
        avatar = (de.hdodenhof.circleimageview.CircleImageView) itemView.findViewById(R.id.f_avatar_icon);
        imageView = (ImageView) itemView.findViewById(R.id.f_status_icon);
        imageView2 = (ImageView) itemView.findViewById(R.id.f_user_status_icon);
        f_notification = (ImageView) itemView.findViewById(R.id.f_notification);
        f_notification_area = itemView.findViewById(R.id.f_notification_area);
    }

    public void bindFriendList(GroupDB fl)
    {
        if (fl == null)
        {
            textView.setText("*ERROR*");
            statusText.setText("fl == null");
            return;
        }

        // Log.i(TAG, "bindFriendList:" + fl.tox_conference_number);

        this.group = fl;

        long group_number = tox_group_by_groupid__wrapper(fl.group_identifier);

        bind_group_icons(fl);

        bind_group_peer_counts(fl);

        bind_group_state(fl, group_number);
    }

    /** Part of bindFriendList(): sets up the avatar tap and the icons of a group row. */
    private void bind_group_icons(final GroupDB fl)
    {
        try
        {
            itemView.setOnClickListener(this);
            itemView.setOnLongClickListener(this);

            // a tap on the avatar opens the info page instead of the chat;
            // a long press there still starts the selection like on the row
            avatar.setOnClickListener(this);
            avatar.setOnLongClickListener(this);

            try
            {
                // Tapping anywhere in the right part of the row toggles the
                // notifications, so the small bell does not have to be hit
                // exactly. The left part still opens the chat.
                if (f_notification_area != null)
                {
                    f_notification_area.setOnClickListener(this);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            if (fl.notification_silent)
            {
                final Drawable d_notification = new IconicsDrawable(context).
                        icon(GoogleMaterial.Icon.gmd_notifications_off).
                        color(context.getResources().
                                getColor(R.color.icon_colors)).
                        alpha(FL_NOTIFICATION_ICON_ALPHA_NOT_SELECTED).sizeDp(FL_NOTIFICATION_ICON_SIZE_DP_NOT_SELECTED);
                f_notification.setImageDrawable(d_notification);
                f_notification.setOnClickListener(this);
            }
            else
            {
                final Drawable d_notification = new IconicsDrawable(context).
                        icon(GoogleMaterial.Icon.gmd_notifications_active).
                        color(context.getResources().
                                getColor(R.color.icon_colors)).
                        alpha(FL_NOTIFICATION_ICON_ALPHA_SELECTED).sizeDp(FL_NOTIFICATION_ICON_SIZE_DP_SELECTED);
                f_notification.setImageDrawable(d_notification);
                f_notification.setOnClickListener(this);
            }

            if (fl.privacy_state == ToxVars.TOX_GROUP_PRIVACY_STATE.TOX_GROUP_PRIVACY_STATE_PUBLIC.value)
            {
                f_conf_container_parent.setBackgroundResource(R.drawable.friend_list_conf_round_bg);
                final Drawable d_lock = new IconicsDrawable(context).icon(GoogleMaterial.Icon.gmd_public).
                        color(context.getResources().getColor(R.color.icon_colors)).sizeDp(80);
                avatar.setImageDrawable(d_lock);
            }
            else
            {
                f_conf_container_parent.setBackgroundResource(R.drawable.friend_list_conf_round_bg);
                final Drawable d_lock = new IconicsDrawable(context).icon(GoogleMaterial.Icon.gmd_security).
                        color(context.getResources().getColor(R.color.icon_colors)).sizeDp(80);
                avatar.setImageDrawable(d_lock);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of bindFriendList(): shows the online and offline peer counts. */
    private void bind_group_peer_counts(final GroupDB fl)
    {
        try
        {
            try
            {
                long user_count = 0;
                long offline_user_count = 0;
                if (PREF__X_persistent_peerlist)
                {
                    user_count = tox_group_mid_online_count(fl.group_identifier);
                    offline_user_count = tox_group_mid_offline_count(fl.group_identifier);
                }
                else
                {
                    user_count = tox_group_peer_count(fl.tox_group_number);
                    offline_user_count = tox_group_offline_peer_count(fl.tox_group_number);
                }

                if (user_count < 0)
                {
                    user_count = 0;
                }

                String peer_num_text_color = "#000000";
                if (PREF__dark_mode_pref == 1)
                {
                    peer_num_text_color = "#ffffff";
                }
                String peer_num_text_color_text = "<font color=\"" + peer_num_text_color + "\">";
                String peer_num_text_color_text_end = "</font>";
                peer_num_text_color_text = "";
                peer_num_text_color_text_end = "";

                statusText.setText(Html.fromHtml("#" + fl.tox_group_number + " "
                                                 //
                                                 + group_identifier_short(fl.group_identifier, true)
                                                 //
                                                 + " " + "<b>" + peer_num_text_color_text + user_count + "(" +
                                                 offline_user_count + ")" + peer_num_text_color_text_end + "</b>"));
            }
            catch (Exception e)
            {
                e.printStackTrace();
                statusText.setText("#" + fl.tox_group_number);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of bindFriendList(): shows the privacy, connection and left state. */
    private void bind_group_state(final GroupDB fl, final long group_number)
    {
        try
        {
            try
            {
                if (is_group_we_left(fl.group_identifier))
                {
                    imageView.setImageResource(R.drawable.circle_pink);
                }
                else
                {
                    if (fl.group_active)
                    {
                        if (tox_group_is_connected(tox_group_by_groupid__wrapper(fl.group_identifier)) == TRIFAGlobals.TOX_GROUP_CONNECTION_STATUS.TOX_GROUP_CONNECTION_STATUS_CONNECTED.value)
                        {
                            imageView.setImageResource(R.drawable.circle_green);
                        }
                        else
                        {
                            imageView.setImageResource(R.drawable.circle_orange);
                        }
                    }
                    else
                    {
                        imageView.setImageResource(R.drawable.circle_red);
                    }
                }
            }
            catch(Exception ignored)
            {
            }

            String group_title = tox_group_get_name(group_number);
            if (group_title == null)
            {
                group_title = "";
            }
            textView.setText(group_title);

            imageView2.setVisibility(View.INVISIBLE);

            try
            {
                int new_messages_count = orma.selectFromGroupMessage().
                        group_identifierEq(fl.group_identifier.toLowerCase()).is_newEq(true).count();

                HelperMsgNotification.set_unread_count_for_key(fl.group_identifier.toLowerCase(), new_messages_count);

                if (new_messages_count > 0)
                {
                    if (new_messages_count > VALUE_99)
                    {
                        unread_count.setText("+"); //("∞");
                    }
                    else
                    {
                        unread_count.setText("" + new_messages_count);
                    }
                    unread_count.setVisibility(View.VISIBLE);
                }
                else
                {
                    unread_count.setText("");
                    unread_count.setVisibility(View.INVISIBLE);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();

                unread_count.setText("");
                unread_count.setVisibility(View.INVISIBLE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Ask the user to confirm before the notifications of this group are
     * muted or unmuted.
     */
    private void show_toggle_notification_confirm_dialog(View v)
    {
        AlertDialog.Builder builder = new AlertDialog.Builder(v.getContext());
        builder.setTitle(v.getContext().getString(R.string.main_list_toggle_notification_title));
        builder.setMessage(v.getContext().getString(R.string.main_list_toggle_notification_group));
        builder.setNegativeButton(v.getContext().getString(R.string.MainActivity_no_button), null);
        builder.setPositiveButton(v.getContext().getString(R.string.MainActivity_yes_button), new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                group_toggle_notification_silent();
            }
        });
        builder.create().show();
    }

    /**
     * Really flip the "notifications silent" flag of this group and update
     * the bell icon.
     */
    private void group_toggle_notification_silent()
    {
        if (!this.group.notification_silent)
        {
            this.group.notification_silent = true;
            orma.updateGroupDB().group_identifierEq(this.group.group_identifier.toLowerCase()).
                    notification_silent(this.group.notification_silent).execute();

            final Drawable d_notification = new IconicsDrawable(context).
                    icon(GoogleMaterial.Icon.gmd_notifications_off).
                    color(context.getResources().
                            getColor(R.color.icon_colors)).
                    alpha(FL_NOTIFICATION_ICON_ALPHA_NOT_SELECTED).sizeDp(
                    FL_NOTIFICATION_ICON_SIZE_DP_NOT_SELECTED);
            f_notification.setImageDrawable(d_notification);
        }
        else
        {
            this.group.notification_silent = false;
            orma.updateGroupDB().group_identifierEq(this.group.group_identifier.toLowerCase()).
                    notification_silent(this.group.notification_silent).execute();

            final Drawable d_notification = new IconicsDrawable(context).
                    icon(GoogleMaterial.Icon.gmd_notifications_active).
                    color(context.getResources().
                            getColor(R.color.icon_colors)).
                    alpha(FL_NOTIFICATION_ICON_ALPHA_SELECTED).sizeDp(FL_NOTIFICATION_ICON_SIZE_DP_SELECTED);
            f_notification.setImageDrawable(d_notification);
        }
    }

    /** Opens the group info page (tap on the round icon). */
    private void open_info_page(View v)
    {
        try
        {
            final Intent intent = new Intent(v.getContext(), GroupInfoActivity.class);
            intent.putExtra("group_id", this.group.group_identifier);
            v.getContext().startActivity(intent);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    public void onClick(View v)
    {
        Log.i(TAG, "onClick");
        try
        {
            // while rows are selected, a tap selects or unselects the row
            // (the bell included) and does not open the chat
            if (MainListSelection.is_active())
            {
                MainListUI.toggle_row_selection("group:" + this.group.group_identifier);
                return;
            }

            if (v.equals(avatar))
            {
                open_info_page(v);
                return;
            }

            if (v.equals(f_notification) || v.equals(f_notification_area))
            {
                // Ask first, exactly like the bell on a friend entry.
                show_toggle_notification_confirm_dialog(v);
            }
            else
            {
                HelperGeneric.perf_log(TAG, "group/click:open-group t=" + SystemClock.elapsedRealtime());
                try
                {
                    fl_loading_progressbar.setVisibility(View.VISIBLE);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                if (this.group.privacy_state == ToxVars.TOX_GROUP_PRIVACY_STATE.TOX_GROUP_PRIVACY_STATE_PUBLIC.value)
                {
                    Intent intent = new Intent(v.getContext(), GroupMessageListActivity.class);
                    intent.putExtra("group_id", this.group.group_identifier);
                    v.getContext().startActivity(intent);
                }
                else
                {
                    Intent intent = new Intent(v.getContext(), GroupMessageListActivity.class);
                    intent.putExtra("group_id", this.group.group_identifier);
                    v.getContext().startActivity(intent);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "onClick:EE:" + e.getMessage());
        }
    }

    @Override
    public boolean onLongClick(final View v)
    {
        Log.i(TAG, "onLongClick");

        // a long press starts the selection mode (or selects one more row)
        MainListUI.toggle_row_selection("group:" + this.group.group_identifier);
        return true;
    }

    /**
     * The item menu (info, create group, leave, ...).
     * include_delete_items = false hides the delete entries, because
     * the selection bar already has the delete buttons.
     */
    public boolean show_item_menu(final View v, final boolean include_delete_items)
    {

        final GroupDB f2 = this.group;

        PopupMenu menu = new PopupMenu(v.getContext(), v);
        menu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener()
        {
            @Override
            public boolean onMenuItemClick(MenuItem item)
            {
                int id = item.getItemId();
                switch (id)
                {
                    case R.id.item_info:
                        // show group info page -----------------
                        Intent intent = new Intent(v.getContext(), GroupInfoActivity.class);
                        intent.putExtra("group_id", f2.group_identifier);
                        v.getContext().startActivity(intent);
                        // show group info page -----------------
                        break;
                    case R.id.item_leave:
                        // leave group -----------------
                        show_confirm_group_leave_dialog(v, f2);
                        // leave group -----------------
                        break;
                    case R.id.item_dummy01:
                        break;
                    case R.id.item_delete:
                        // delete group -----------------
                        show_confirm_group_del_dialog(v, f2);
                        // delete group -----------------
                        break;
                }
                return true;
            }
        });
        menu.inflate(R.menu.menu_grouplist_item);

        if (!include_delete_items)
        {
            menu.getMenu().removeItem(R.id.item_delete);
        }

        menu.show();

        return true;

    }

    public void show_confirm_group_leave_dialog(final View view, final GroupDB f2)
    {
        AlertDialog.Builder builder = new AlertDialog.Builder(view.getContext());
        builder.setTitle(R.string.grouplist_leave_title);
        builder.setMessage(R.string.grouplist_leave_text);

        builder.setNegativeButton(android.R.string.cancel, null);
        builder.setPositiveButton(R.string.dialog_yes, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                if (f2.group_identifier != null)
                {
                    final long group_num = tox_group_by_groupid__wrapper(f2.group_identifier);
                    tox_group_disconnect(group_num);
                    update_savedata_file_wrapper(); // after leaving a conference
                    set_group_group_we_left(f2.group_identifier);
                }

                Runnable myRunnable2 = new Runnable()
                {
                    @Override
                    public void run()
                    {
                        try
                        {
                            try
                            {
                                if (MainActivity.friend_list_fragment != null)
                                {
                                    // reload friendlist
                                    MainActivity.friend_list_fragment.add_all_friends_clear(0);
                                }
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                            Log.i(TAG, "onMenuItemClick:8:EE:" + e.getMessage());
                        }
                    }
                };

                // TODO: use own handler
                if (main_handler_s != null)
                {
                    main_handler_s.post(myRunnable2);
                }
            }
        });

        AlertDialog dialog = builder.create();
        dialog.show();
    }

    public void show_confirm_group_del_dialog(final View view, final GroupDB f2)
    {
        AlertDialog.Builder builder = new AlertDialog.Builder(view.getContext());
        builder.setTitle(R.string.grouplist_delete_title);
        builder.setMessage(R.string.grouplist_delete_text);

        builder.setNegativeButton(android.R.string.cancel, null);
        builder.setPositiveButton(R.string.dialog_yes, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                if (f2.group_identifier != null)
                {
                    final long group_num = tox_group_by_groupid__wrapper(f2.group_identifier);

                    tox_group_mid_announce_leave(group_num);
                    tox_group_leave(group_num, "bye");
                    tox_group_mid_on_group_delete(f2.group_identifier);
                    update_savedata_file_wrapper(); // after deleteing a conference
                }

                Log.i(TAG, "onMenuItemClick:info:33");
                delete_group_all_files(f2.group_identifier);
                delete_group_all_messages(f2.group_identifier);
                delete_group(f2.group_identifier);
                Log.i(TAG, "onMenuItemClick:info:34");

                Runnable myRunnable2 = new Runnable()
                {
                    @Override
                    public void run()
                    {
                        try
                        {
                            try
                            {
                                if (MainActivity.friend_list_fragment != null)
                                {
                                    // reload friendlist
                                    // TODO: only remove 1 item, don't clear all!! this can crash
                                    MainActivity.friend_list_fragment.add_all_friends_clear(0);
                                }
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                            Log.i(TAG, "onMenuItemClick:8:EE:" + e.getMessage());
                        }
                    }
                };

                // TODO: use own handler
                if (main_handler_s != null)
                {
                    main_handler_s.post(myRunnable2);
                }
            }
        });

        AlertDialog dialog = builder.create();
        dialog.show();
    }

}
