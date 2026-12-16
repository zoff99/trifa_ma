/*
 * Delete actions of the main conversation list (multi select).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import android.util.Log;

import com.zoffcc.applications.sorm.ConferenceDB;
import com.zoffcc.applications.sorm.FriendList;
import com.zoffcc.applications.sorm.GroupDB;

import java.util.List;

import static com.zoffcc.applications.trifa.HelperConference.delete_conference;
import static com.zoffcc.applications.trifa.HelperConference.delete_conference_all_messages;
import static com.zoffcc.applications.trifa.HelperConference.set_conference_inactive;
import static com.zoffcc.applications.trifa.HelperFriend.delete_friend;
import static com.zoffcc.applications.trifa.HelperFriend.delete_friend_all_files;
import static com.zoffcc.applications.trifa.HelperFriend.delete_friend_all_filetransfers;
import static com.zoffcc.applications.trifa.HelperFriend.delete_friend_all_messages;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperGeneric.del_g_opts;
import static com.zoffcc.applications.trifa.HelperGeneric.update_savedata_file_wrapper;
import static com.zoffcc.applications.trifa.HelperGroup.delete_group;
import static com.zoffcc.applications.trifa.HelperGroup.delete_group_all_files;
import static com.zoffcc.applications.trifa.HelperGroup.delete_group_all_messages;
import static com.zoffcc.applications.trifa.HelperGroup.tox_group_by_groupid__wrapper;
import static com.zoffcc.applications.trifa.MainActivity.cache_confid_confnum;
import static com.zoffcc.applications.trifa.MainActivity.cache_fnum_pubkey;
import static com.zoffcc.applications.trifa.MainActivity.cache_pubkey_fnum;
import static com.zoffcc.applications.trifa.MainActivity.main_handler_s;
import static com.zoffcc.applications.trifa.MainActivity.tox_conference_delete;
import static com.zoffcc.applications.trifa.MainActivity.tox_friend_delete;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_leave;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_mid_announce_leave;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_mid_on_group_delete;
import static com.zoffcc.applications.trifa.TRIFAGlobals.LOGFRIEND_ON_STARTUP_DONE_DB_KEY;
import static com.zoffcc.applications.trifa.TRIFAGlobals.LOGFRIEND_TOXID_DB_KEY;
import static com.zoffcc.applications.trifa.TRIFAGlobals.LOG_FRIEND_TOXID;

/**
 * The two delete actions for the selected rows of the main list:
 *
 * "Delete"                      removes the chat and all its messages and files
 * "Delete messages & files only" keeps the friend, removes the history
 *
 * Every step is the same call the single item menu used before.
 * Each item is wrapped in its own try/catch, so one failing item
 * does not stop the others.
 */
final class MainListDelete
{
    private static final String TAG = "trifa.MainListDelete";
    private static final String LEAVE_GROUP_MESSAGE = "bye";

    private MainListDelete()
    {
    }

    /**
     * Run one of the two actions for all selected rows.
     * Posts the work to the main thread (like the old menu did), reloads
     * the list once at the end and clears the selection.
     */
    static void run_for_selection(final boolean messages_and_files_only)
    {
        final List<String> keys = MainListSelection.keys();
        if ((keys.isEmpty()) || (main_handler_s == null))
        {
            return;
        }
        if ((MainActivity.friend_list_fragment == null) || (MainActivity.friend_list_fragment.adapter == null))
        {
            return;
        }
        final List<CombinedFriendsAndConferences> items = MainActivity.friend_list_fragment.adapter.items_for_keys(keys);

        main_handler_s.post(new Runnable()
        {
            @Override
            public void run()
            {
                for (CombinedFriendsAndConferences item : items)
                {
                    delete_one_item(item, messages_and_files_only);
                }

                MainListSelection.clear();
                reload_list();
            }
        });
    }

    private static void delete_one_item(CombinedFriendsAndConferences item, boolean messages_and_files_only)
    {
        try
        {
            if (item.is_friend == CombinedFriendsAndConferences.COMBINED_IS_FRIEND)
            {
                if (messages_and_files_only)
                {
                    delete_friend_messages_and_files(item.friend_item);
                }
                else
                {
                    delete_friend_everything(item.friend_item);
                }
            }
            else if (messages_and_files_only)
            {
                // groups and conferences have no "messages only" action
                Log.i(TAG, "delete_one_item:skip group/conference for messages only");
            }
            else if (item.is_friend == CombinedFriendsAndConferences.COMBINED_IS_CONFERENCE)
            {
                delete_conference_everything(item.conference_item);
            }
            else if (item.is_friend == CombinedFriendsAndConferences.COMBINED_IS_GROUP)
            {
                delete_group_everything(item.group_item);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "delete_one_item:EE:" + e.getMessage());
        }
    }

    private static void delete_friend_messages_and_files(FriendList friend)
    {
        delete_friend_all_files(friend.tox_public_key_string);
        delete_friend_all_filetransfers(friend.tox_public_key_string);
        delete_friend_all_messages(friend.tox_public_key_string);
    }

    private static void delete_friend_everything(FriendList friend)
    {
        final String pubkey = friend.tox_public_key_string;
        final long friend_num = tox_friend_by_public_key__wrapper(pubkey);

        if ((pubkey != null) && (pubkey.toUpperCase().equals(LOG_FRIEND_TOXID)))
        {
            // removing the log friend
            del_g_opts(LOGFRIEND_ON_STARTUP_DONE_DB_KEY);
            del_g_opts(LOGFRIEND_TOXID_DB_KEY);
        }

        delete_friend_messages_and_files(friend);
        delete_friend(pubkey);

        if (friend_num > -1)
        {
            tox_friend_delete(friend_num);
            cache_pubkey_fnum.clear();
            cache_fnum_pubkey.clear();
            update_savedata_file_wrapper(); // save toxcore datafile (friend removed)
        }
    }

    private static void delete_conference_everything(ConferenceDB conference)
    {
        if ((conference.tox_conference_number > -1) && (conference.conference_active))
        {
            tox_conference_delete(conference.tox_conference_number);
            cache_confid_confnum.clear();
            update_savedata_file_wrapper(); // after deleting a conference
        }

        delete_conference_all_messages(conference.conference_identifier);
        delete_conference(conference.conference_identifier);
        set_conference_inactive(conference.conference_identifier);
    }

    private static void delete_group_everything(GroupDB group)
    {
        if (group.group_identifier != null)
        {
            final long group_num = tox_group_by_groupid__wrapper(group.group_identifier);

            tox_group_mid_announce_leave(group_num);
            tox_group_leave(group_num, LEAVE_GROUP_MESSAGE);
            tox_group_mid_on_group_delete(group.group_identifier);
            update_savedata_file_wrapper(); // after deleting a group
        }

        delete_group_all_files(group.group_identifier);
        delete_group_all_messages(group.group_identifier);
        delete_group(group.group_identifier);
    }

    private static void reload_list()
    {
        try
        {
            if (MainActivity.friend_list_fragment != null)
            {
                MainActivity.friend_list_fragment.add_all_friends_clear(0);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
