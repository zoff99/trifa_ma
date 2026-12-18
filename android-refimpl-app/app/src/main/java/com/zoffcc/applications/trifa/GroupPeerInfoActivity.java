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
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.mikepenz.google_material_typeface_library.GoogleMaterial;
import com.mikepenz.iconics.IconicsDrawable;
import com.zoffcc.applications.sorm.GroupPeerDB;


import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.appcompat.widget.AppCompatSpinner;
import androidx.appcompat.widget.Toolbar;

import static com.zoffcc.applications.trifa.HelperGeneric.dp2px;
import static com.zoffcc.applications.trifa.HelperGeneric.long_date_time_format;
import static com.zoffcc.applications.trifa.HelperGeneric.update_savedata_file_wrapper;
import static com.zoffcc.applications.trifa.HelperGroup.get_group_peernum_from_peer_pubkey;
import static com.zoffcc.applications.trifa.HelperGroup.group_notification_silent_peer_get;
import static com.zoffcc.applications.trifa.HelperGroup.group_notification_silent_peer_set;
import static com.zoffcc.applications.trifa.HelperGroup.tox_group_by_groupid__wrapper;
import static com.zoffcc.applications.trifa.HelperGroup.tox_group_peer_get_name__wrapper;
import static com.zoffcc.applications.trifa.HelperGroup.update_group_in_groupmessagelist;
import static com.zoffcc.applications.trifa.HelperGroup.update_group_peer_in_db;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_get_peer_connection_ip;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_mod_kick_peer;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_connection_status;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_mod_set_role;
import static com.zoffcc.applications.trifa.MainActivity.tox_group_peer_get_role;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

public class GroupPeerInfoActivity extends AppCompatActivity
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final float VALUE_0_70F = 0.70f;
    private static final int VALUE_3 = 3;
    private static final int VALUE_0X33000000 = 0x33000000;
    private static final int VALUE_0X1F000000 = 0x1F000000;
    private static final int VALUE_20 = 20;

    static final String TAG = "trifa.GrpPeerInfoActy";
    ImageView profile_icon = null;
    TextView peer_toxid = null;
    TextView peer_name = null;
    String peer_pubkey = null;
    TextView group_peerrole_text = null;
    TextView peer_first_join_text = null;
    AppCompatButton group_kickpeer_button = null;
    AppCompatButton group_notification_silent_button = null;
    ImageView group_notification_state_icon = null;
    TextView group_notification_state_text = null;
    TextView group_notification_state_hint = null;
    AppCompatSpinner group_peerrole_select = null;
    String group_id = null;
    private String[] tox_ngc_group_role_items;
    private AppCompatButton group_peerrole_set_button = null;
    View pi_presence_dot = null;
    TextView pi_presence_text = null;
    TextView pi_ipaddr_text = null;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_group_peer_info);

        Intent intent = getIntent();
        peer_pubkey = intent.getStringExtra("peer_pubkey");
        group_id = intent.getStringExtra("group_id");
        final long group_num = tox_group_by_groupid__wrapper(group_id);

        bind_kick_button(group_num);

        try
        {
            final int peerrole = tox_group_peer_get_role(group_num,
                                                         get_group_peernum_from_peer_pubkey(group_id, peer_pubkey));
            show_role(peerrole);
            if (peerrole == 1)
            {
                group_peerrole_select.setSelection(1);
            }
            else if (peerrole == 2)
            {
                group_peerrole_select.setSelection(2);
            }
            else if (peerrole == VALUE_3)
            {
                group_peerrole_select.setSelection(VALUE_3);
            }
            else
            {
                group_peerrole_select.setSelection(0);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            try
            {
                group_peerrole_select.setSelection(0);
            }
            catch (Exception e2)
            {
            }
        }

        try
        {
            // Same peer color as the chat bubbles (ChatUI.senderColor is the
            // master palette). The smiley itself is filled with that color,
            // there is no extra circle drawn behind it.
            int peer_color = ChatUI.senderColor(this, peer_pubkey);
            profile_icon.setBackground(null);
            profile_icon.setImageResource(R.drawable.info_ic_smiley_filled);
            profile_icon.setColorFilter(peer_color);
        }
        catch (Exception e2)
        {
            e2.printStackTrace();
        }
    }

    /** Part of onCreate(): sets up the kick button with a confirmation dialog. */
    private void bind_kick_button(final long group_num)
    {
        try
        {
            bind_role_and_avatar(group_num);

            // Kicking is destructive, so the button only opens a confirmation
            // dialog; the real work happens in kick_peer_now().
            group_kickpeer_button.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View view)
                {
                    confirm_kick_peer(group_num);
                }
            });

            Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
            setSupportActionBar(toolbar);
            if (getSupportActionBar() != null)
            {
                getSupportActionBar().setTitle(R.string.info_peer_title);
                getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            }

            pi_presence_dot = findViewById(R.id.pi_presence_dot);
            pi_presence_text = (TextView) findViewById(R.id.pi_presence_text);
            pi_ipaddr_text = (TextView) findViewById(R.id.pi_ipaddr_text);

            ImageView copy_pubkey = (ImageView) findViewById(R.id.pi_copy_pubkey);
            copy_pubkey.setOnClickListener(v -> copy_to_clipboard(peer_pubkey));

            update_presence();
            update_ip_address();

            final Drawable d1 = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_face).color(
                    getResources().getColor(R.color.colorPrimaryDark)).sizeDp(200);
            profile_icon.setImageDrawable(d1);

            String peer_name_txt = tox_group_peer_get_name__wrapper(group_id, peer_pubkey);

            if ((peer_name_txt == null) || (peer_name_txt.equals("")) || (peer_name_txt.equals("-1")))
            {
                peer_name_txt = "Unknown";
            }

            peer_toxid.setText(peer_pubkey);
            peer_name.setText(peer_name_txt);

            peer_first_join_text.setText("unknown");
            try
            {
               GroupPeerDB peer_from_db = (GroupPeerDB) orma.selectFromGroupPeerDB().group_identifierEq(group_id).
                        tox_group_peer_pubkeyEq(peer_pubkey).toList().get(0);
                peer_first_join_text.setText(long_date_time_format(peer_from_db.first_join_timestamp));
            }
            catch (Exception e)
            {
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): sets up the avatar size and the role buttons. */
    private void bind_role_and_avatar(final long group_num)
    {
        try
        {
            profile_icon = (ImageView) findViewById(R.id.pi_profile_icon);

            // size the avatar circle to about 70% of the view width
            int avatar_size = (int) (getResources().getDisplayMetrics().widthPixels * VALUE_0_70F);
            ViewGroup.LayoutParams avatar_lp = profile_icon.getLayoutParams();
            avatar_lp.width = avatar_size;
            avatar_lp.height = avatar_size;
            profile_icon.setLayoutParams(avatar_lp);
            peer_toxid = (TextView) findViewById(R.id.pi_toxprvkey_textview);
            peer_name = (TextView) findViewById(R.id.pi_nick_text);
            group_peerrole_text = (TextView) findViewById(R.id.group_peerrole_text);
            group_kickpeer_button = findViewById(R.id.group_kickpeer_button);
            group_notification_silent_button = findViewById(R.id.group_notification_silent_button);
            group_notification_state_icon = findViewById(R.id.group_notification_state_icon);
            group_notification_state_text = (TextView) findViewById(R.id.group_notification_state_text);
            group_notification_state_hint = (TextView) findViewById(R.id.group_notification_state_hint);
            group_peerrole_select = findViewById(R.id.group_peerrole_select);
            group_peerrole_set_button = findViewById(R.id.group_peerrole_set_button);
            peer_first_join_text = findViewById(R.id.peer_first_join_text);

            this.tox_ngc_group_role_items = new String[]{"---", "MODERATOR", "USER", "OBSERVER"};
            ArrayAdapter<CharSequence> adapter = new ArrayAdapter<>(this, R.layout.info_spinner_item,
                                                                    tox_ngc_group_role_items);
            adapter.setDropDownViewResource(R.layout.info_spinner_dropdown_item);
            group_peerrole_select.setAdapter(adapter);

            group_peerrole_select.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener()
            {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id)
                {
                    Log.i(TAG, "selected_new_role:" + parent.getItemAtPosition(position));
                }

                @Override
                public void onNothingSelected(AdapterView<?> parent)
                {

                }
            });

            // "Apply" sends the role that is currently selected in the spinner.
            group_peerrole_set_button.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View view)
                {
                    apply_selected_role(group_num);
                }
            });

            // Show the current state on the button, and ask before changing it.
            update_notification_button();
            group_notification_silent_button.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View view)
                {
                    confirm_toggle_notifications();
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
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

    private void copy_to_clipboard(String text)
    {
        try
        {
            if (text == null)
            {
                return;
            }
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("tox", text));
            Toast.makeText(this, R.string.info_copied, Toast.LENGTH_SHORT).show();
        }
        catch (Exception e)
        {
            Log.i(TAG, "copy_to_clipboard:" + e.getMessage());
        }
    }

    /**
     * Turn the spinner text into a tox role number.
     * Returns -1 when nothing useful is selected (the "---" entry).
     */
    private int role_from_spinner()
    {
        String role_str = (String) group_peerrole_select.getSelectedItem();

        if (role_str == null)
        {
            return -1;
        }

        if (role_str.equals("MODERATOR"))
        {
            return ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_MODERATOR.value;
        }

        if (role_str.equals("USER"))
        {
            return ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_USER.value;
        }

        if ((((((role_str.equals("OBSERVER")))))))
        {
            return ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_OBSERVER.value;
        }
        return -1;










    }

    /**
     * Apply the role picked in the spinner to this peer.
     * Every outcome is reported with a short toast, so the user always knows
     * whether the change worked.
     */
    private void apply_selected_role(long group_num)
    {
        int new_role = role_from_spinner();
        if (new_role == -1)
        {
            show_toast(getString(R.string.info_role_select_first));
            return;
        }

        if (!is_peer_online())
        {
            // tox can only change the role of a peer that is connected
            show_toast(getString(R.string.info_peer_offline));
            return;
        }

        try
        {
            long peer_num = get_group_peernum_from_peer_pubkey(group_id, peer_pubkey);
            int result = tox_group_mod_set_role(group_num, peer_num, new_role);
            Log.i(TAG, "setting new role to: " + new_role + " result=" + result);

            if (result != 1)
            {
                show_toast(getString(R.string.info_role_change_failed));
                return;
            }

            update_savedata_file_wrapper();
            update_group_peer_in_db(group_num, group_id, peer_num, peer_pubkey, new_role);
            update_group_in_groupmessagelist(group_id);

            // show the new role in the chip right away
            show_role(new_role);
            show_toast(getString(R.string.info_role_changed, group_peerrole_text.getText().toString()));
        }
        catch (Exception e)
        {
            e.printStackTrace();
            show_toast(getString(R.string.info_role_change_failed));
        }
    }

    /**
     * Write the current notification state into the whole row (Design B).
     * The two states differ in icon, icon circle, title, hint, button label
     * and button style, so they are easy to tell apart even without color:
     *
     * not muted -> ringing bell in a teal circle, "Notifications on",
     * outlined "Mute" button
     * muted     -> crossed bell in an amber circle, amber "Muted" title,
     * filled "Unmute" button
     *
     * All colors come from the info palette, which has day and night
     * values, so both themes stay readable.
     */
    private void update_notification_button()
    {
        try
        {
            boolean muted = group_notification_silent_peer_get(group_id, peer_pubkey);

            if (muted)
            {
                group_notification_state_icon.setImageResource(R.drawable.info_ic_bell_off);
                group_notification_state_icon.setBackgroundResource(R.drawable.info_notify_circle_muted);
                group_notification_state_icon.setColorFilter(ChatUI.color(this, R.color.info_muted));

                group_notification_state_text.setText(R.string.info_notify_state_muted);
                group_notification_state_text.setTextColor(ChatUI.color(this, R.color.info_muted));
                group_notification_state_hint.setText(R.string.info_notify_hint_muted);

                group_notification_silent_button.setText(R.string.info_unmute);
                group_notification_silent_button.setBackgroundResource(R.drawable.info_btn_tonal_ripple);
                group_notification_silent_button.setTextColor(ChatUI.color(this, R.color.info_on_accent));
                group_notification_silent_button.setContentDescription(getString(R.string.info_unmute_peer));
            }
            else
            {
                group_notification_state_icon.setImageResource(R.drawable.info_ic_bell);
                group_notification_state_icon.setBackgroundResource(R.drawable.info_notify_circle_on);
                group_notification_state_icon.setColorFilter(ChatUI.color(this, R.color.info_accent));

                group_notification_state_text.setText(R.string.info_notify_state_on);
                group_notification_state_text.setTextColor(ChatUI.color(this, R.color.info_text));
                group_notification_state_hint.setText(R.string.info_notify_hint_on);

                group_notification_silent_button.setText(R.string.info_mute);
                group_notification_silent_button.setBackgroundResource(R.drawable.info_btn_outline_ripple);
                group_notification_silent_button.setTextColor(ChatUI.color(this, R.color.info_accent));
                group_notification_silent_button.setContentDescription(getString(R.string.info_mute_peer));
            }

            // the hint always stays the secondary text color
            group_notification_state_hint.setTextColor(ChatUI.color(this, R.color.info_meta));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Step 1 of the notification toggle: ask the user to confirm. The dialog
     * text depends on the current state, so it always says what will happen.
     */
    private void confirm_toggle_notifications()
    {
        boolean muted = group_notification_silent_peer_get(group_id, peer_pubkey);
        String name = peer_name.getText().toString();

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setNegativeButton(R.string.info_cancel, null);

        if (muted)
        {
            builder.setTitle(R.string.info_unmute_confirm_title);
            builder.setMessage(getString(R.string.info_unmute_confirm_text, name));
            builder.setPositiveButton(R.string.info_unmute, new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface dialog, int which)
                {
                    toggle_notifications_now();
                }
            });
        }
        else
        {
            builder.setTitle(R.string.info_mute_confirm_title);
            builder.setMessage(getString(R.string.info_mute_confirm_text, name));
            builder.setPositiveButton(R.string.info_mute, new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface dialog, int which)
                {
                    toggle_notifications_now();
                }
            });
        }

        builder.show();
    }

    /**
     * Step 2 of the notification toggle: store the new state and refresh the
     * button label.
     */
    private void toggle_notifications_now()
    {
        try
        {
            boolean muted = group_notification_silent_peer_get(group_id, peer_pubkey);
            group_notification_silent_peer_set(group_id, peer_pubkey, !muted);
            update_notification_button();

            if (muted)
            {
                show_toast(getString(R.string.info_notifications_on));
            }
            else
            {
                show_toast(getString(R.string.info_notifications_muted));
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Step 1 of "kick peer": ask the user to confirm.
     */
    private void confirm_kick_peer(final long group_num)
    {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.info_kick_confirm_title);
        builder.setMessage(getString(R.string.info_kick_confirm_text, peer_name.getText().toString()));
        builder.setNegativeButton(R.string.info_cancel, null);
        builder.setPositiveButton(R.string.info_kick, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                kick_peer_now(group_num);
            }
        });
        builder.show();
    }

    /**
     * Step 2 of "kick peer": really remove the peer from the group and tell
     * the user whether it worked.
     */
    private void kick_peer_now(long group_num)
    {
        if (!is_peer_online())
        {
            show_toast(getString(R.string.info_peer_offline));
            return;
        }

        try
        {
            long peer_num = get_group_peernum_from_peer_pubkey(group_id, peer_pubkey);
            int result = tox_group_mod_kick_peer(group_num, peer_num);
            Log.i(TAG, "kicking peer. result=" + result);

            if (result != 1)
            {
                show_toast(getString(R.string.info_kick_failed));
                return;
            }

            update_savedata_file_wrapper();
            update_group_peer_in_db(group_num, group_id, peer_num, peer_pubkey,
                                    ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_OBSERVER.value);
            update_group_in_groupmessagelist(group_id);
            show_toast(getString(R.string.info_peer_kicked));

            // the peer is gone, so this page has nothing left to show
            finish();
        }
        catch (Exception e)
        {
            e.printStackTrace();
            show_toast(getString(R.string.info_kick_failed));
        }
    }

    /** Small helper so all toasts on this page look and behave the same. */
    private void show_toast(String message)
    {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    /**
     * Show the role of the peer as a short, readable chip.
     *
     * tox gives us numbers (0..3). ToxVars.Tox_Group_Role.value_str() turns
     * them into long technical names like "TOX_GROUP_ROLE_MODERATOR", which
     * is far too long for the small chip under the peer name. Here we use
     * plain words instead, and every role gets its own color so it can be
     * recognised at a glance.
     */
    private void show_role(int role)
    {
        int text_resource;
        int color_resource;

        if (role == ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_FOUNDER.value)
        {
            text_resource = R.string.info_role_founder;
            color_resource = R.color.info_role_founder;
        }
        else if (role == ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_MODERATOR.value)
        {
            text_resource = R.string.info_role_moderator;
            color_resource = R.color.info_role_moderator;
        }
        else if (role == ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_USER.value)
        {
            text_resource = R.string.info_role_user;
            color_resource = R.color.info_accent;
        }
        else if (role == ToxVars.Tox_Group_Role.TOX_GROUP_ROLE_OBSERVER.value)
        {
            text_resource = R.string.info_role_observer;
            color_resource = R.color.info_meta;
        }
        else
        {
            text_resource = R.string.info_role_unknown;
            color_resource = R.color.info_meta;
        }

        int role_color = getResources().getColor(color_resource);
        group_peerrole_text.setText(text_resource);
        group_peerrole_text.setTextColor(role_color);

        // A soft version of the same color as chip background: keep the RGB
        // part of the role color and give it a low alpha (light: 0x1F,
        // dark: 0x33) so the chip is visible but never loud.
        int soft_color = (role_color & 0x00FFFFFF) | (ChatUI.night(this) ? VALUE_0X33000000 : VALUE_0X1F000000);
        GradientDrawable chip_background = new GradientDrawable();
        chip_background.setShape(GradientDrawable.RECTANGLE);
        chip_background.setCornerRadius(dp2px(VALUE_20));
        chip_background.setColor(soft_color);
        group_peerrole_text.setBackground(chip_background);
    }

    /**
     * The peer's connection right now: a ToxVars.TOX_CONNECTION value
     * (NONE = offline, TCP or UDP).
     */
    private int get_peer_connection_status()
    {
        long group_num = tox_group_by_groupid__wrapper(group_id);
        long peer_num = get_group_peernum_from_peer_pubkey(group_id, peer_pubkey);

        if (peer_num < 0)
        {
            // peer is not in the live peer list -> offline
            return ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE.value;
        }

        return tox_group_peer_get_connection_status(group_num, peer_num);
    }

    /**
     * Is this peer reachable right now?
     *
     * A peer that has left the group is not in the live tox peer list at all.
     * In that case get_group_peernum_from_peer_pubkey() returns a negative
     * number, and asking tox for the connection status of that invalid peer
     * number returns an error value. The old code treated every value that
     * was not 0 as "online", so an offline peer was shown as online.
     *
     * Now we only say "online" when we really found the peer AND tox reports
     * a TCP (1) or UDP (2) connection.
     */
    private boolean is_peer_online()
    {
        final int connection = get_peer_connection_status();
        return (connection == ToxVars.TOX_CONNECTION.TOX_CONNECTION_TCP.value) ||
               (connection == ToxVars.TOX_CONNECTION.TOX_CONNECTION_UDP.value);
    }

    // reflect the peer's real connection status in the hero:
    // "Online (UDP)", "Online (TCP)" or "Offline"
    private void update_presence()
    {
        try
        {
            final int connection = get_peer_connection_status();
            final boolean udp = (connection == ToxVars.TOX_CONNECTION.TOX_CONNECTION_UDP.value);
            final boolean tcp = (connection == ToxVars.TOX_CONNECTION.TOX_CONNECTION_TCP.value);
            // offline = grey, UDP = green, TCP = orange (as in the peer list)
            int label = R.string.chat_offline;
            int color_res = R.color.info_meta;
            if (udp)
            {
                label = R.string.info_online_udp;
                color_res = R.color.info_online;
            }
            else if (tcp)
            {
                label = R.string.info_online_tcp;
                color_res = R.color.chat_peer_conn_tcp;
            }
            int color = getResources().getColor(color_res);
            pi_presence_text.setText(label);
            pi_presence_text.setTextColor(color);
            if (pi_presence_dot.getBackground() != null)
            {
                pi_presence_dot.getBackground().mutate().setColorFilter(color, PorterDuff.Mode.SRC_IN);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "update_presence:" + e.getMessage());
        }
    }

    /**
     * Shows the peer's IP address and port, like the friend info page does.
     * Empty when the peer is offline or the address is not known.
     */
    private void update_ip_address()
    {
        try
        {
            pi_ipaddr_text.setText("");
            final long group_num = tox_group_by_groupid__wrapper(group_id);
            final long peer_num = get_group_peernum_from_peer_pubkey(group_id, peer_pubkey);
            if (peer_num < 0)
            {
                // peer is not in the live peer list -> no address
                return;
            }
            final String ip_str = tox_group_get_peer_connection_ip(group_num, peer_num);
            if (ip_str == null)
            {
                return;
            }
            // the native text can end with \0 bytes and a last newline
            pi_ipaddr_text.setText(ip_str.replaceAll("\0", "").trim());
        }
        catch (Exception e)
        {
            Log.i(TAG, "update_ip_address:" + e.getMessage());
        }
    }

    @Override
    protected void onResume()
    {
        super.onResume();
        // the peer may have gone offline (or come back) while we were away
        update_presence();
        update_ip_address();
        // and the notification state may have been changed elsewhere
        update_notification_button();
    }
}
