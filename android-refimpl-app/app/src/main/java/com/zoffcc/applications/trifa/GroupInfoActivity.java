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

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import com.zoffcc.applications.sorm.GroupPeerDB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatSpinner;
import androidx.appcompat.widget.Toolbar;

import static com.zoffcc.applications.trifa.HelperGroup.update_group_in_friendlist;
import static com.zoffcc.applications.trifa.HelperGeneric.display_toast;
import static com.zoffcc.applications.trifa.HelperGeneric.update_savedata_file_wrapper;
import static com.zoffcc.applications.trifa.HelperGroup.clear_group_group_we_left;
import static com.zoffcc.applications.trifa.HelperGroup.is_group_we_left;
import static com.zoffcc.applications.trifa.HelperGroup.tox_group_by_groupid__wrapper;
import static com.zoffcc.applications.trifa.MainActivity.main_handler_s;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_founder_set_peer_limit;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_founder_set_voice_state;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_get_peer_limit;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_get_voice_state;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_is_connected;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_offline_peer_count;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_name;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_reconnect;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_savedpeer_get_public_key;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_self_get_peer_id;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_self_get_public_key;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_self_get_role;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_self_set_name;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NGC_NEW_PEERS_TIMEDELTA_IN_MS;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_SYSTEM_MESSAGE_PEER_PUBKEY;
import static com.zoffcc.applications.trifa.ToxVars.GC_MAX_SAVED_PEERS;

public class GroupInfoActivity extends AppCompatActivity
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VOICESTATE_SEL_DEF = 3;
    private static final int PUBKEY_SHORT_LEN = 6;

    static final String TAG = "trifa.GrpInfoActy";
    // tox_group_reconnect() gives this when it worked, and a number below 0 for an error
    private static final int RECONNECT_OK = 1;
    private static final int TOAST_NOW_MS = 0;
    // the page that is on the screen now, or null
    private static volatile GroupInfoActivity open_page = null;
    TextView this_group_id = null;
    EditText this_title = null;
    EditText group_myname_text = null;
    EditText peer_limit_text = null;
    TextView this_privacy_status_text = null;
    TextView group_connection_status_text = null;
    TextView group_myrole_text = null;
    TextView group_mypubkey_text = null;
    static TextView group_num_msgs_text = null;
    static TextView group_num_system_msgs_text = null;
    Button group_reconnect_button = null;
    Button group_dumpofflinepeers_button = null;
    Button group_del_sysmsgs_button = null;
    AppCompatSpinner group_voicestate_select = null;
    private AppCompatButton group_voicestate_set_button = null;
    private String[] tox_ngc_group_voicestate_items;
    String group_id = "-1";

    // own name and peer limit as shown when the screen opened.
    // onPause() only sets them again (and saves) when they were changed.
    private String start_myname = null;
    private String start_peer_limit = null;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        on_create_setup_views(savedInstanceState);
        bind_copy_identifiers();

        long group_num = -1;

        try
        {
            group_num = tox_group_by_groupid__wrapper(group_id);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        fill_group_values(group_num);

        try
        {
            final int myrole = tox_group_self_get_role(group_num);
            // same badge, icon and colors as in the group peer list
            RoleBadge.show_role(group_myrole_text, myrole, RoleBadge.Size.LARGE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): finds the views and the voice state choices. */
    private void on_create_setup_views(final Bundle savedInstanceState)
    {
        try
        {
            super.onCreate(savedInstanceState);
            setContentView(R.layout.activity_groupinfo);
            // same color as the header of this screen
            HelperStatusBar.set_status_bar_color(this, R.color.info_header);

            Intent intent = getIntent();
            group_id = intent.getStringExtra("group_id");

            this_group_id = (TextView) findViewById(R.id.group_id_text);
            group_mypubkey_text = (TextView) findViewById(R.id.group_mypubkey_text);
            this_title = (EditText) findViewById(R.id.group_name_text);
            group_myname_text = (EditText) findViewById(R.id.group_myname_text);
            peer_limit_text = (EditText) findViewById(R.id.peer_limit_text);
            this_privacy_status_text = (TextView) findViewById(R.id.group_privacy_status_text);
            group_connection_status_text = (TextView) findViewById(R.id.group_connection_status_text);
            group_myrole_text = (TextView) findViewById(R.id.group_myrole_text);
            group_num_msgs_text = (TextView) findViewById(R.id.group_num_msgs_text);
            group_num_system_msgs_text = (TextView) findViewById(R.id.group_num_system_msgs_text);
            group_reconnect_button = (Button) findViewById(R.id.group_reconnect_button);
            group_dumpofflinepeers_button = (Button) findViewById(R.id.group_dumpofflinepeers_button);
            group_del_sysmsgs_button = (Button) findViewById(R.id.group_del_sysmsgs_button);
            group_voicestate_select = findViewById(R.id.group_voicestate_select);
            group_voicestate_set_button = findViewById(R.id.group_voicestate_set_button);

            this.tox_ngc_group_voicestate_items = new String[]{"---", "FOUNDER", "MODERATOR", "ALL"};
            ArrayAdapter<CharSequence> adapter = new ArrayAdapter<>(this, R.layout.info_spinner_item,
                                                                    tox_ngc_group_voicestate_items);
            adapter.setDropDownViewResource(R.layout.info_spinner_dropdown_item);
            group_voicestate_select.setAdapter(adapter);

            int current_voicestate = 0;
            try
            {
                current_voicestate = tox_group_get_voice_state(tox_group_by_groupid__wrapper(group_id));
                Log.i(TAG, "current_voicestate:" + current_voicestate);
                if (current_voicestate == ToxVars.Tox_Group_Voice_State.TOX_GROUP_VOICE_STATE_FOUNDER.value)
                {
                    group_voicestate_select.setSelection(1);
                }
                else if (current_voicestate == ToxVars.Tox_Group_Voice_State.TOX_GROUP_VOICE_STATE_MODERATOR.value)
                {
                    group_voicestate_select.setSelection(2);
                }
                else if (current_voicestate == ToxVars.Tox_Group_Voice_State.TOX_GROUP_VOICE_STATE_ALL.value)
                {
                    group_voicestate_select.setSelection(VOICESTATE_SEL_DEF);
                }
                else
                {
                    // nothing valid selected
                    group_voicestate_select.setSelection(0);
                }
            }
            catch(Exception e)
            {
            }

            bindVoiceStateSelectListener();

            bindVoiceStateSetButton();

            Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
            setSupportActionBar(toolbar);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): sets up the copy buttons for the group ids. */
    private void bind_copy_identifiers()
    {
        try
        {
            if (getSupportActionBar() != null)
            {
                getSupportActionBar().setTitle(R.string.info_group_title);
                getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            }

            // copy the long identifiers to the clipboard
            ImageView copy_id = (ImageView) findViewById(R.id.group_copy_id);
            copy_id.setOnClickListener(v -> ClipboardHelper.copy_text(GroupInfoActivity.this, group_id));
            ImageView copy_mypubkey = (ImageView) findViewById(R.id.group_copy_mypubkey);
            copy_mypubkey.setOnClickListener(v -> ClipboardHelper.copy_text(GroupInfoActivity.this, group_mypubkey_text.getText().toString()));

            if ((group_id == null) || (group_id.equals("-1")))
            {
                this_group_id.setText("*error*");
            }
            else
            {
                this_group_id.setText(group_id.toLowerCase());
            }
            this_title.setText("*error*");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): fills peer limit, own name and keys of the group. */
    private void fill_group_values(final long group_num)
    {
        try
        {
            try
            {
                final int peer_limit = tox_group_get_peer_limit(group_num);
                start_peer_limit = "" + peer_limit;
                peer_limit_text.setText(start_peer_limit);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            try
            {
                final String my_name = tox_group_peer_get_name(group_num, tox_group_self_get_peer_id(group_num));
                start_myname = my_name;
                group_myname_text.setText(my_name);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            try
            {
                group_mypubkey_text.setText(tox_group_self_get_public_key(group_num));
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            bindGroupName();

            String privacy_state_text = getString(R.string.group_privacy_unknown);

            try
            {
                final int privacy_state = DBHelperGroup.__db__get_group_by_group_id(group_id.toLowerCase()).privacy_state;

                if (privacy_state == ToxVars.TOX_GROUP_PRIVACY_STATE.TOX_GROUP_PRIVACY_STATE_PUBLIC.value)
                {
                    privacy_state_text = getString(R.string.group_privacy_public);
                }
                else if (privacy_state == ToxVars.TOX_GROUP_PRIVACY_STATE.TOX_GROUP_PRIVACY_STATE_PRIVATE.value)
                {
                    privacy_state_text = getString(R.string.group_privacy_private);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            this_privacy_status_text.setText(privacy_state_text);

            group_update_connected_status_on_groupinfo(group_num);

            final long group_num_ = group_num;
            bindReconnectButton(group_num_);


            bindDumpOfflinePeersButton(group_num_);

            bindDelSysmsgsButton();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void bindDelSysmsgsButton()
    {
        group_del_sysmsgs_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    AlertDialog.Builder builder = new AlertDialog.Builder(v.getContext());
                    builder.setTitle(R.string.group_info_del_sys_title);
                    builder.setMessage(R.string.group_info_del_sys_message);

                    builder.setPositiveButton(R.string.group_info_del_sys_yes, new DialogInterface.OnClickListener()
                    {
                        public void onClick(DialogInterface dialog, int id)
                        {
                            try
                            {
                                final Thread t2 = new Thread()
                                {
                                    @Override
                                    public void run()
                                    {
                                        try
                                        {
                                            Log.i(TAG, "del_group_system_messages:START:");
                                            display_toast(UiFormat.text(R.string.group_info_del_sys_starting), true, 0);
                                            DBHelperGroupMessage.__db__delete_group_messages_by_group_id_and_peer_pubkey(group_id, TRIFA_SYSTEM_MESSAGE_PEER_PUBKEY);
                                            Log.i(TAG, "del_group_system_messages:DONE:");
                                            display_toast(UiFormat.text(R.string.group_info_del_sys_done), true, 0);
                                            reload_message_counts(group_id);
                                        }
                                        catch (Exception e2)
                                        {
                                            e2.printStackTrace();
                                            Log.i(TAG, "del_group_system_messages:EE:" + e2.getMessage());
                                        }
                                    }
                                };
                                t2.start();
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
                    });
                    builder.setNegativeButton(R.string.cancel, null);

                    AlertDialog dialog = builder.create();
                    dialog.show();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void bindDumpOfflinePeersButton(long group_num_)
    {
        group_dumpofflinepeers_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    long offline_num_peers = tox_group_offline_peer_count(group_num_);

                    if (offline_num_peers > 0)
                    {
                        List<GroupMessageListActivity.group_list_peer> group_peers_offline = new ArrayList<>();
                        add_offline_peers(group_peers_offline);

                        StringBuilder logstr = new StringBuilder();
                        for (GroupMessageListActivity.group_list_peer peerloffline : group_peers_offline)
                        {
                            logstr.append(peerloffline.peer_pubkey).append(":").append(peerloffline.peer_num).append("\n");
                        }
                        Log.i(TAG, "\n\nNGC_GROUP_OFFLINE_PEERLIST:\n" + logstr + "\n\n");

                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }

            /** Part of onClick(): adds the offline peers to the list. */
            private void add_offline_peers(final List<GroupMessageListActivity.group_list_peer> group_peers_offline) throws Exception
            {
                long i = 0;
                for (i = 0; i < GC_MAX_SAVED_PEERS; i++)
                {
                    try
                    {
                        String peer_pubkey_temp = tox_group_savedpeer_get_public_key(group_num_, i);
                        if (peer_pubkey_temp.compareToIgnoreCase("-1") == 0)
                        {
                            continue;
                        }
                        String peer_name = "zzzzzoffline " + i;
                        GroupPeerDB peer_from_db = null;
                        try
                        {
                            peer_from_db = (GroupPeerDB) DBHelperGroup.__db__get_group_peer_by_group_id_and_peer_pubkey(group_id, peer_pubkey_temp);
                        }
                        catch (Exception e)
                        {
                        }

                        String peerrole = "";

                        if (peer_from_db != null)
                        {
                            peer_name = peer_from_db.peer_name;
                            if ((peer_from_db.first_join_timestamp + NGC_NEW_PEERS_TIMEDELTA_IN_MS) >
                                System.currentTimeMillis())
                            {
                                peer_name = "_NEW_ " + peer_name;
                            }
                            peerrole = ToxVars.Tox_Group_Role.value_char(peer_from_db.Tox_Group_Role) + " ";
                        }

                        // Log.i(TAG, "groupnum=" + conference_num + " peernum=" + offline_peers[(int) i] + " peer_name=" +
                        //           peer_name);
                        String peer_name_temp =  peerrole + peer_name + " :" + i + ": " + peer_pubkey_temp.substring(0, PUBKEY_SHORT_LEN);

                        GroupMessageListActivity.group_list_peer glp3 = new GroupMessageListActivity.group_list_peer();
                        glp3.peer_pubkey = peer_pubkey_temp;
                        glp3.peer_num = i;
                        glp3.peer_name = peer_name_temp;
                        glp3.peer_connection_status = ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE.value;
                        group_peers_offline.add(glp3);
                    }
                    catch (Exception ignored)
                    {
                    }
                }

                try
                {
                    Collections.sort(group_peers_offline, new Comparator<GroupMessageListActivity.group_list_peer>()
                    {
                        @Override
                        public int compare(GroupMessageListActivity.group_list_peer p1, GroupMessageListActivity.group_list_peer p2)
                        {
                            String name1 = p1.peer_pubkey;
                            String name2 = p2.peer_pubkey;
                            return name1.compareToIgnoreCase(name2);
                        }
                    });
                }
                catch (Exception ignored)
                {
                }
            }
        });
    }

    private void bindReconnectButton(long group_num_)
    {
        group_reconnect_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    // this also works when the group is connected already
                    final int result = tox_group_reconnect(group_num_);
                    Log.i(TAG, "reconnect:group_number=" + group_num_ + " result=" + result);
                    if (result != RECONNECT_OK)
                    {
                        return;
                    }

                    display_toast(getString(R.string.info_reconnecting), false, TOAST_NOW_MS);
                    update_savedata_file_wrapper();
                    clear_group_group_we_left(group_id);
                    group_update_connected_status_on_groupinfo(group_num_);
                    // the group is connecting now, show this on the main list too
                    update_group_in_friendlist(group_id);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void bindGroupName()
    {
        try
        {
            String group_name = DBHelperGroup.__db__get_group_by_group_id(group_id.toLowerCase()).name;
            this_title.setText(group_name);
            ((TextView) findViewById(R.id.group_title_hero)).setText(group_name);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void bindVoiceStateSetButton()
    {
        group_voicestate_set_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View view)
            {
                try
                {
                    String role_str = (String) group_voicestate_select.getSelectedItem();
                    int new_role = ToxVars.Tox_Group_Voice_State.TOX_GROUP_VOICE_STATE_ALL.value;
                    if (role_str.equals("FOUNDER"))
                    {
                        new_role = ToxVars.Tox_Group_Voice_State.TOX_GROUP_VOICE_STATE_FOUNDER.value;
                    }
                    else if (role_str.equals("MODERATOR"))
                    {
                        new_role = ToxVars.Tox_Group_Voice_State.TOX_GROUP_VOICE_STATE_MODERATOR.value;
                    }
                    else if (role_str.equals("ALL"))
                    {
                        new_role = ToxVars.Tox_Group_Voice_State.TOX_GROUP_VOICE_STATE_ALL.value;
                    }
                    else
                    {
                        // nothing valid selected
                        return;
                    }

                    int result = tox_group_founder_set_voice_state(tox_group_by_groupid__wrapper(group_id), new_role);
                    Log.i(TAG, "setting new voicestate to: " + new_role + " result=" + result);
                    update_savedata_file_wrapper();
                }
                catch (Exception ignored)
                {
                }
            }
        });
    }

    private void bindVoiceStateSelectListener()
    {
        group_voicestate_select.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener()
        {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id)
            {
                Log.i(TAG, "selected_new_voicestate:" + parent.getItemAtPosition(position));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent)
            {

            }
        });
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item)
    {
        if (!(item.getItemId() == android.R.id.home))
        {
            return super.onOptionsItemSelected(item);
        }
        finish();
        return true;

    }

    private void group_update_connected_status_on_groupinfo(final long group_num)
    {
        try
        {
            final int is_connected = tox_group_is_connected(group_num);
            if (is_group_we_left(group_id))
            {
                group_connection_status_text.setText(R.string.group_info_left);
            }
            else
            {
                group_connection_status_text.setText(TRIFAGlobals.TOX_GROUP_CONNECTION_STATUS.value_str(is_connected));
            }
        }
        catch(Exception ignored)
        {
        }
    }

    static void reload_message_counts(final String group_id)
    {
        try
        {
            Thread t = new Thread()
            {
                @Override
                public void run()
                {
                    String num_str1 = "*ERROR*";
                    String num_str2 = "*ERROR*";
                    try
                    {
                        num_str1 = "" + DBHelperGroupMessage.__db__count_group_messages_by_group_id_and_peer_pubkey_not(group_id, TRIFA_SYSTEM_MESSAGE_PEER_PUBKEY);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }

                    try
                    {
                        num_str2 = "" + DBHelperGroupMessage.__db__count_group_messages_by_group_id_and_peer_pubkey(group_id, TRIFA_SYSTEM_MESSAGE_PEER_PUBKEY);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }

                    final String num_str_1 = num_str1;
                    final String num_str_2 = num_str2;

                    Runnable myRunnable = new Runnable()
                    {
                        @Override
                        public void run()
                        {
                            try
                            {
                                group_num_msgs_text.setText(UiFormat.text(R.string.info_non_system_messages) + " " + num_str_1);
                                group_num_system_msgs_text.setText(UiFormat.text(R.string.info_system_messages) + " " + num_str_2);
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
                    };

                    if (main_handler_s != null)
                    {
                        main_handler_s.post(myRunnable);
                    }
                }
            };
            t.start();
        }
        catch(Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The connection of a group has changed. Can be called from any thread. */
    static void group_connection_changed(final long group_num)
    {
        try
        {
            final GroupInfoActivity page = open_page;
            if (page == null)
            {
                return;
            }
            page.runOnUiThread(new Runnable()
            {
                @Override
                public void run()
                {
                    page.show_connection_if_this_group(group_num);
                }
            });
        }
        catch (Exception e)
        {
            Log.i(TAG, "group_connection_changed:EE:" + e.getMessage());
        }
    }

    private void show_connection_if_this_group(final long group_num)
    {
        try
        {
            if (tox_group_by_groupid__wrapper(group_id) == group_num)
            {
                group_update_connected_status_on_groupinfo(group_num);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "show_connection_if_this_group:EE:" + e.getMessage());
        }
    }

    @Override
    protected void onResume()
    {
        super.onResume();
        reload_message_counts(group_id);
        open_page = this;
        try
        {
            // it could have changed while this page was not on the screen
            group_update_connected_status_on_groupinfo(tox_group_by_groupid__wrapper(group_id));
        }
        catch (Exception e)
        {
            Log.i(TAG, "onResume:EE:" + e.getMessage());
        }
    }

    @Override
    protected void onPause()
    {
        super.onPause();
        // do not keep this page in memory
        open_page = null;

        // TODO dirty hack, just write "conf title"

        try
        {
            String my_new_name = group_myname_text.getText().toString();
            if (my_new_name != null)
            {
                if ((my_new_name.length() > 0) && (!my_new_name.equals(start_myname)))
                {
                    start_myname = my_new_name;
                    tox_group_self_set_name(tox_group_by_groupid__wrapper(group_id),
                                                      my_new_name);
                    update_savedata_file_wrapper();
                }
            }
        }
        catch (Exception ignored)
        {
        }

        try
        {
            String new_peer_limit = peer_limit_text.getText().toString();
            if (new_peer_limit != null)
            {
                if ((new_peer_limit.length() > 0) && (!new_peer_limit.equals(start_peer_limit)))
                {
                    start_peer_limit = new_peer_limit;

                    tox_group_founder_set_peer_limit(tox_group_by_groupid__wrapper(group_id),
                                                      Integer.parseInt(new_peer_limit));
                    update_savedata_file_wrapper();
                }
            }
        }
        catch (Exception ignored)
        {
        }
    }
}
