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

import android.content.Context;
import android.content.DialogInterface;
import android.os.Build;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;

import com.zoffcc.applications.sorm.Message;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.view.ActionMode;
import androidx.core.view.MenuItemCompat;

import static com.zoffcc.applications.trifa.HelperConference.copy_selected_conference_messages;
import static com.zoffcc.applications.trifa.HelperConference.copy_selected_group_messages;
import static com.zoffcc.applications.trifa.HelperConference.delete_selected_conference_messages;
import static com.zoffcc.applications.trifa.HelperConference.delete_selected_group_messages;
import static com.zoffcc.applications.trifa.HelperGroup.save_selected_group_messages;
import static com.zoffcc.applications.trifa.HelperMessage.copy_selected_messages;
import static com.zoffcc.applications.trifa.HelperMessage.delete_selected_messages;
import static com.zoffcc.applications.trifa.HelperMessage.save_selected_messages;
import static com.zoffcc.applications.trifa.HelperMessage.show_select_conference_message_info;
import static com.zoffcc.applications.trifa.HelperMessage.show_select_group_message_info;
import static com.zoffcc.applications.trifa.HelperMessage.show_select_message_info;
import static com.zoffcc.applications.trifa.HelperMessage.show_selected_message_fullscreen;
import static com.zoffcc.applications.trifa.MainActivity.selected_conference_messages;
import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages;
import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages_incoming_file;
import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages_text_only;
import static com.zoffcc.applications.trifa.MainActivity.selected_messages;
import static com.zoffcc.applications.trifa.MainActivity.selected_messages_incoming_file;
import static com.zoffcc.applications.trifa.MainActivity.selected_messages_text_only;
import static com.zoffcc.applications.trifa.MessageListActivity.amode;
import static com.zoffcc.applications.trifa.MessageListActivity.amode_info_menu_item;
import static com.zoffcc.applications.trifa.MessageListActivity.amode_save_menu_item;

public class ToolbarActionMode implements ActionMode.Callback
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_11 = 11;

    private static final String TAG = "trifa.ToolbarActionMode";

    private Context context;
    // true = the clicked action consumes the selection itself (e.g. the
    // delete/save AsyncTask or the copy helper), so onDestroyActionMode must
    // NOT clear it. false = onDestroyActionMode clears the selection and
    // redraws the rows. actions that only SHOW something (info, fullscreen)
    // must use false, otherwise rows stay highlighted after they finish.
    private boolean action_active = false;

    public ToolbarActionMode(Context context)
    {
        this.context = context;
    }

    // show the fullscreen action only when exactly ONE text message is selected.
    // called from the selection handlers right where the info action visibility
    // is updated. conferences carry text only, so there the count is enough.
    public static void update_reply_menu_visibility(ActionMode mode)
    {
        try
        {
            MenuItem reply = mode.getMenu().findItem(R.id.action_reply);
            if (reply == null)
            {
                return;
            }
            boolean visible = false;
            if (MainActivity.message_list_activity != null)
            {
                visible = MainActivity.selected_messages_text_only.size() == 1 && MainActivity.selected_messages.size() == 1;
            }
            else if (MainActivity.group_message_list_activity != null)
            {
                visible = MainActivity.selected_group_messages_text_only.size() == 1 && MainActivity.selected_group_messages.size() == 1;
            }
            else if (MainActivity.conference_message_list_activity != null)
            {
                visible = MainActivity.selected_conference_messages.size() == 1;
            }
            reply.setVisible(visible);
        }
        catch (Exception ignored)
        {
        }
    }

    // show the share action when all selected rows are files (incoming or
    // outgoing). only TEXT and FILE messages are selectable, so "no text
    // selected" means every selected row is a file. conferences carry text
    // only, so the item stays hidden there.
    public static void update_share_menu_visibility(ActionMode mode)
    {
        try
        {
            if (mode == null)
            {
                return;
            }
            MenuItem item = mode.getMenu().findItem(R.id.action_share);
            if (item == null)
            {
                return;
            }

            boolean visible = false;
            if (MainActivity.message_list_activity != null)
            {
                visible = (!selected_messages.isEmpty()) && selected_messages_text_only.isEmpty();
            }
            else if (MainActivity.group_message_list_activity != null)
            {
                visible = (!selected_group_messages.isEmpty()) && selected_group_messages_text_only.isEmpty();
            }
            item.setVisible(visible);
        }
        catch (Exception e)
        {
            Log.i(TAG, "update_share_menu_visibility:" + e.getMessage());
        }
    }

    public static void update_fullscreen_menu_visibility(ActionMode mode)
    {
        try
        {
            if (mode == null)
            {
                return;
            }
            MenuItem item = mode.getMenu().findItem(R.id.action_fullscreen);
            if (item == null)
            {
                return;
            }

            boolean one_text_selected = false;
            if ((selected_conference_messages.isEmpty()) && (MainActivity.conference_message_list_activity == null))
            {
                if ((selected_group_messages.isEmpty()) && (MainActivity.group_message_list_activity == null))
                {
                    // normal chat view
                    one_text_selected = (selected_messages.size() == 1) && (selected_messages_text_only.size() == 1);
                }
                else
                {
                    // group chat view
                    one_text_selected = (selected_group_messages.size() == 1) && (selected_group_messages_text_only.size() == 1);
                }
            }
            else
            {
                // conference view (text only)
                one_text_selected = (selected_conference_messages.size() == 1);
            }
            item.setVisible(one_text_selected);
        }
        catch (Exception e)
        {
            Log.i(TAG, "update_fullscreen_menu_visibility:" + e.getMessage());
        }
        // called at the same places, after every change of the selection
        update_show_in_chat_menu_visibility(mode);
    }

    /**
     * "Show in chat" is only shown while a chat tab (Media, Files, ...) is
     * on screen and exactly one entry is selected.
     */
    public static void update_show_in_chat_menu_visibility(ActionMode mode)
    {
        try
        {
            if (mode == null)
            {
                return;
            }
            final MenuItem item = mode.getMenu().findItem(R.id.action_show_in_chat);
            if (item == null)
            {
                return;
            }
            item.setVisible(get_show_in_chat_message_id() >= 0);
        }
        catch (Exception e)
        {
            Log.i(TAG, "update_show_in_chat_menu_visibility:" + e.getMessage());
        }
    }

    /**
     * The id of the one entry selected in a chat tab, or -1 when no chat tab
     * is on screen or not exactly one entry is selected.
     */
    private static long get_show_in_chat_message_id()
    {
        if (!ChatTabPanel.open_panel_is_showing_tab())
        {
            return -1;
        }
        if (MainActivity.group_message_list_activity != null)
        {
            if (selected_group_messages.size() == 1)
            {
                return selected_group_messages.iterator().next();
            }
            return -1;
        }
        if ((MainActivity.message_list_activity != null) && (selected_messages.size() == 1))
        {
            return selected_messages.iterator().next();
        }
        return -1;
    }

    @Override
    public boolean onCreateActionMode(ActionMode mode, Menu menu)
    {
        Log.i(TAG, "onCreateActionMode");
        mode.getMenuInflater().inflate(R.menu.toolbar_message_activity, menu); // Inflate the menu over action mode
        action_active = false;
        return true;
    }

    @Override
    public boolean onPrepareActionMode(ActionMode mode, Menu menu)
    {
        // Log.i(TAG, "onPrepareActionMode");

        //Sometimes the menu will not be visible so for that we need to set their visibility manually in this method
        //So here show action menu according to SDK Levels
        if (Build.VERSION.SDK_INT < VALUE_11)
        {
            MenuItemCompat.setShowAsAction(menu.findItem(R.id.action_delete), MenuItemCompat.SHOW_AS_ACTION_NEVER);
            MenuItemCompat.setShowAsAction(menu.findItem(R.id.action_copy), MenuItemCompat.SHOW_AS_ACTION_NEVER);
        }
        else
        {
            menu.findItem(R.id.action_delete).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            menu.findItem(R.id.action_copy).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        }

        action_active = false;
        update_reply_menu_visibility(mode);
        update_share_menu_visibility(mode);
        return true;
    }

    @Override
    public boolean onActionItemClicked(ActionMode mode, MenuItem item)
    {
        switch (item.getItemId())
        {
            case R.id.action_delete:
                on_action_delete(mode);
                break;

            case R.id.action_reply:
                on_action_reply(mode);
                break;

            case R.id.action_copy:
                on_action_copy(mode);
                break;

            case R.id.action_save:
                on_action_save(mode);
                break;

            case R.id.action_share:
                on_action_share(mode);
                break;

            case R.id.action_info:
                on_action_info(mode);
                break;

            case R.id.action_show_in_chat:
                on_action_show_in_chat(mode);
                break;

            case R.id.action_fullscreen:
                on_action_fullscreen(mode);
                break;
        }
        return false;
    }

    /** Delete: asks first, then deletes the selected messages. */
    private void on_action_delete(final ActionMode mode)
    {
        try
        {
            // ask for confirmation first: accidental taps must not delete
            // messages. action_active=true keeps the selection alive while
            // the dialog is up (also if the action mode is closed with X
            // in the meantime). the delete itself only runs on confirm.
            action_active = true;
            confirm_and_delete_selected_messages(mode);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Reply: quotes the selected text message in the input field. */
    private void on_action_reply(final ActionMode mode)
    {
        try
        {
            action_active = false;
            if (MainActivity.message_list_activity != null && !MainActivity.selected_messages_text_only.isEmpty())
            {
                long id = MainActivity.selected_messages_text_only.iterator().next();
                Message m = TrifaToxService.orma.selectFromMessage().idEq(id).get(0);
                MessageListActivity.add_quote_message_text(m.text);
            }
            else if (MainActivity.group_message_list_activity != null && !MainActivity.selected_group_messages_text_only.isEmpty())
            {
                long id = MainActivity.selected_group_messages_text_only.iterator().next();
                com.zoffcc.applications.sorm.GroupMessage m = TrifaToxService.orma.selectFromGroupMessage().idEq(id).get(0);
                GroupMessageListActivity.add_quote_group_message_text(m.text);
            }
            else if (MainActivity.conference_message_list_activity != null && !MainActivity.selected_conference_messages.isEmpty())
            {
                long id = MainActivity.selected_conference_messages.iterator().next();
                com.zoffcc.applications.sorm.ConferenceMessage m = TrifaToxService.orma.selectFromConferenceMessage().idEq(id).get(0);
                ConferenceMessageListActivity.add_quote_conf_message_text(m.text);
            }
            mode.finish();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Copy: copies the selected messages to the clipboard. */
    private void on_action_copy(final ActionMode mode)
    {
        try
        {
            action_active = true;
            // Toast.makeText(context, "You selected Copy menu.", Toast.LENGTH_SHORT).show(); // Show toast
            if ((selected_conference_messages.isEmpty()) && (MainActivity.conference_message_list_activity == null))
            {
                if ((selected_group_messages.isEmpty()) && (MainActivity.group_message_list_activity == null))
                {
                    // normal chat view
                    copy_selected_messages(context);
                }
                else
                {
                    // group chat view
                    copy_selected_group_messages(context);
                }
            }
            else
            {
                // conference view
                copy_selected_conference_messages(context);
            }
            mode.finish(); // Finish action mode
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Save: exports the selected messages to a file. */
    private void on_action_save(final ActionMode mode)
    {
        try
        {
            if ((selected_group_messages.isEmpty()) && (MainActivity.group_message_list_activity == null))
            {
                // normal chat view: the SAF export consumes the selection
                // and clears it when the export finishes or is cancelled
                action_active = true;
                save_selected_messages(context);
            }
            else
            {
                // group chat view: the SAF export consumes the selection
                // and clears it when the export finishes or is cancelled
                action_active = true;
                save_selected_group_messages(context);
            }

            mode.finish(); // Finish action mode
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Share: shares the selected messages with another app. */
    private void on_action_share(final ActionMode mode)
    {
        try
        {
            // sharing does not consume the selection: let the action mode
            // cleanup clear it, so no rows stay highlighted
            action_active = false;
            if (MainActivity.message_list_activity != null)
            {
                HelperShare.share_selected_messages(MainActivity.message_list_activity);
            }
            else if (MainActivity.group_message_list_activity != null)
            {
                HelperShare.share_selected_group_messages(MainActivity.group_message_list_activity);
            }
            mode.finish(); // Finish action mode
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Info: shows the details of the selected messages. */
    private void on_action_info(final ActionMode mode)
    {
        try
        {
            // the info dialog does not consume the selection: let the
            // action mode cleanup clear it, so no rows stay highlighted
            // after the dialog is dismissed
            action_active = false;

            if ((selected_conference_messages.isEmpty()) && (MainActivity.conference_message_list_activity == null))
            {
                if ((selected_group_messages.isEmpty()) && (MainActivity.group_message_list_activity == null))
                {
                    // normal chat view: one message gets the Info sheet
                    if (MainActivity.selected_messages.size() == 1)
                    {
                        final long info_id = MainActivity.selected_messages.iterator().next();
                        final Message info_message = TrifaToxService.orma.selectFromMessage().
                                idEq(info_id).get(0);
                        ChatMessageSheet.show_info(context, info_message);
                    }
                    else
                    {
                        show_select_message_info(context);
                    }
                }
                else
                {
                    // group chat view: one message gets the Info sheet
                    if (MainActivity.selected_group_messages.size() == 1)
                    {
                        final long info_id = MainActivity.selected_group_messages.iterator().next();
                        final com.zoffcc.applications.sorm.GroupMessage info_message =
                                TrifaToxService.orma.selectFromGroupMessage().idEq(info_id).get(0);
                        ChatMessageSheet.show_group_info(context, info_message);
                    }
                    else
                    {
                        show_select_group_message_info(context);
                    }
                }
            }
            else
            {
                // conference view
                show_select_conference_message_info(context);
            }
            mode.finish(); // Finish action mode
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Show in chat: jumps to the selected entry in the chat. */
    private void on_action_show_in_chat(final ActionMode mode)
    {
        try
        {
            // jumping does not consume the selection: let the action
            // mode cleanup clear it, so no rows stay highlighted
            action_active = false;
            final long show_id = get_show_in_chat_message_id();
            mode.finish(); // Finish action mode
            if (show_id >= 0)
            {
                ChatTabPanel.show_in_open_chat(show_id);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Fullscreen: shows the selected text message full screen. */
    private void on_action_fullscreen(final ActionMode mode)
    {
        try
        {
            // the fullscreen reader does not consume the selection: let
            // the action mode cleanup clear it, so no rows stay
            // highlighted when coming back
            action_active = false;
            // show the single selected text message full screen for reading
            show_selected_message_fullscreen(context);
            mode.finish(); // Finish action mode
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ask the user before deleting: accidental taps on the delete icon must
    // not destroy messages. the action mode (and the selection) stays alive
    // while the dialog is up; only a confirmed "Delete" runs the real delete.
    private void confirm_and_delete_selected_messages(final ActionMode mode)
    {
        try
        {
            // how many messages are selected in the currently active list?
            int count = 0;
            if ((selected_conference_messages.isEmpty()) && (MainActivity.conference_message_list_activity == null))
            {
                if ((selected_group_messages.isEmpty()) && (MainActivity.group_message_list_activity == null))
                {
                    // normal chat view
                    count = selected_messages.size();
                }
                else
                {
                    // group chat view
                    count = selected_group_messages.size();
                }
            }
            else
            {
                // conference view
                count = selected_conference_messages.size();
            }

            if (count <= 0)
            {
                // nothing selected: just close everything cleanly
                cancel_selection_and_finish(mode);
                return;
            }

            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle(R.string.delete_messages_confirm_title);
            // the same text for 1 or many: the count is shown in the selection bar
            builder.setMessage(R.string.delete_messages_confirm_text);
            builder.setCancelable(true);
            builder.setPositiveButton(R.string.layout___delete, new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface dialog, int which)
                {
                    // confirmed: run the real delete. action_active stays true so
                    // mode.finish() does NOT clear the selection -- the delete
                    // AsyncTask consumes it and cleans up afterwards (as before).
                    action_active = true;
                    delete_selected_messages_dispatch();
                    mode.finish();
                }
            });
            builder.setNegativeButton(R.string.cancel, new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface dialog, int which)
                {
                    cancel_selection_and_finish(mode);
                }
            });
            builder.setOnCancelListener(new DialogInterface.OnCancelListener()
            {
                @Override
                public void onCancel(DialogInterface dialog)
                {
                    // dismissed via back button or outside tap: same as "Cancel"
                    cancel_selection_and_finish(mode);
                }
            });
            builder.show();
        }
        catch (Exception e)
        {
            Log.i(TAG, "confirm_and_delete_selected_messages:" + e.getMessage());
        }
    }

    // the actual delete dispatch over the three message lists (unchanged logic)
    private void delete_selected_messages_dispatch()
    {
        if ((selected_conference_messages.isEmpty()) && (MainActivity.conference_message_list_activity == null))
        {
            if ((selected_group_messages.isEmpty()) && (MainActivity.group_message_list_activity == null))
            {
                // normal chat view
                delete_selected_messages(context, true, false, UiFormat.text(context, R.string.chat_deleting_messages));
            }
            else
            {
                // group chat view
                delete_selected_group_messages(context, true, UiFormat.text(context, R.string.chat_deleting_messages));
            }
        }
        else
        {
            // conference view
            delete_selected_conference_messages(context, true, UiFormat.text(context, R.string.chat_deleting_messages));
        }
    }

    // "Cancel" path: drop the selection, redraw the rows, end the action mode.
    // the explicit clear also covers the case where the action mode was already
    // closed (X button) while the dialog was still open.
    private void cancel_selection_and_finish(ActionMode mode)
    {
        action_active = false;
        clear_all_message_selections();
        mode.finish();
    }

    // clear all message selections and redraw the rows in all three lists
    static void clear_all_message_selections()
    {
        selected_conference_messages.clear();

        selected_group_messages.clear();
        selected_group_messages_incoming_file.clear();
        selected_group_messages_text_only.clear();

        selected_messages.clear();
        selected_messages_incoming_file.clear();
        selected_messages_text_only.clear();

        try
        {
            if (MainActivity.conference_message_list_fragment != null)
            {
                // need to redraw all items again here, to remove the selections
                MainActivity.conference_message_list_fragment.adapter.redraw_all_items();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            if (MainActivity.group_message_list_fragment != null)
            {
                // need to redraw all items again here, to remove the selections
                MainActivity.group_message_list_fragment.adapter.redraw_all_items();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        try
        {
            if (MainActivity.message_list_fragment != null)
            {
                // need to redraw all items again here, to remove the selections
                MainActivity.message_list_fragment.adapter.redraw_all_items();
            }
            // also the select circles and the Media, Files and Voice lists
            MessageListFragment.refresh_selection_marks();
            GroupMessageListActivity.refresh_group_tab_panel(false);
            GroupMessageListFragment.refresh_selection_marks();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    public void onDestroyActionMode(ActionMode mode)
    {
        try
        {
            if (action_active == false)
            {
                clear_all_message_selections();
            }

            // friend chat: leave the select look (circles, dimmed composer)
            if (MainActivity.message_list_activity != null)
            {
                ChatUI.dimComposer(MainActivity.message_list_activity, false);
            }

            try
            {
                if (amode != null)
                {
                    amode = null;
                    amode_save_menu_item = null;
                    amode_info_menu_item = null;
                }
                MessageListFragment.refresh_selection_marks();
            }
            catch (Exception ignored)
            {
            }

            try
            {
                if (GroupMessageListActivity.amode != null)
                {
                    GroupMessageListActivity.amode = null;
                    GroupMessageListActivity.amode_save_menu_item = null;
                    GroupMessageListActivity.amode_info_menu_item = null;
                    GroupMessageListActivity.refresh_group_tab_panel(false);
                    GroupMessageListFragment.refresh_selection_marks();
                    if (MainActivity.group_message_list_activity != null)
                    {
                        ChatUI.dimComposer(MainActivity.group_message_list_activity, false);
                    }
                }
            }
            catch (Exception ignored)
            {
            }

            try
            {
                if (ConferenceMessageListActivity.amode != null)
                {
                    ConferenceMessageListActivity.amode = null;
                    ConferenceMessageListActivity.amode_save_menu_item = null;
                    ConferenceMessageListActivity.amode_info_menu_item = null;
                }
            }
            catch (Exception ignored)
            {
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Runs one button of the select action bar, as if the user had tapped it.
     * Does nothing when the action bar is not open. Used by the message sheet.
     */
    static void run_item(final ActionMode mode, final ToolbarActionMode callback, final int item_id)
    {
        try
        {
            if ((mode != null) && (callback != null))
            {
                callback.onActionItemClicked(mode, mode.getMenu().findItem(item_id));
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}