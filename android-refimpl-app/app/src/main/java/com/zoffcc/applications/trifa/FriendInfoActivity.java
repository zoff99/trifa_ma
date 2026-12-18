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
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Html;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.mikepenz.google_material_typeface_library.GoogleMaterial;
import com.mikepenz.iconics.IconicsDrawable;
import com.zoffcc.applications.sorm.FriendList;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import static com.zoffcc.applications.trifa.HelperFriend.get_friend_capabilities_from_pubkey;
import static com.zoffcc.applications.trifa.HelperFriend.main_get_friend;
import static com.zoffcc.applications.trifa.HelperFriend.set_friend_avatar_update;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_get_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperGeneric.darkenColor;
import static com.zoffcc.applications.trifa.HelperGeneric.get_vfs_image_filename_friend_avatar;
import static com.zoffcc.applications.trifa.HelperGeneric.is_nightmode_active;
import static com.zoffcc.applications.trifa.HelperGeneric.long_date_time_format;
import static com.zoffcc.applications.trifa.HelperGeneric.put_vfs_image_on_imageview_real;
import static com.zoffcc.applications.trifa.HelperRelay.get_pushurl_for_friend;
import static com.zoffcc.applications.trifa.HelperRelay.get_relay_for_friend;
import static com.zoffcc.applications.trifa.HelperRelay.is_valid_pushurl_for_friend_with_whitelist;
import static com.zoffcc.applications.trifa.HelperRelay.remove_friend_pushurl_in_db;
import static com.zoffcc.applications.trifa.HelperRelay.remove_friend_relay_in_db;
import static com.zoffcc.applications.trifa.Identicon.create_avatar_identicon_for_pubkey;
import static com.zoffcc.applications.trifa.MainActivity.friend_list_fragment;
import static com.zoffcc.applications.trifa.MainActivity.main_handler_s;
import static com.zoffcc.applications.trifa.MainActivity.tox_friend_get_connection_ip;
import static com.zoffcc.applications.trifa.TRIFAGlobals.LAST_ONLINE_TIMSTAMP_ONLINE_NOW;
import static com.zoffcc.applications.trifa.TRIFAGlobals.LAST_ONLINE_TIMSTAMP_ONLINE_OFFLINE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CAPABILITY_DECODE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CAPABILITY_DECODE_TO_STRING;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

public class FriendInfoActivity extends AppCompatActivity
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final float VALUE_0_70F = 0.70f;
    private static final float VALUE_0_3F = 0.3f;

    static final String TAG = "trifa.FriendInfoActy";
    de.hdodenhof.circleimageview.CircleImageView profile_icon = null;
    TextView mytoxid = null;
    TextView mynick = null;
    TextView mystatus_message = null;
    EditText alias_text = null;
    TextView fi_relay_pubkey_textview = null;
    TextView fi_toxcapabilities_textview = null;
    TextView fi_relay_text = null;
    TextView fi_ipaddr_text = null;
    TextView friend_num_msgs_text = null;
    Button remove_friend_relay_button = null;
    TextView fi_pushurl_textview = null;
    TextView fi_pushurl_text = null;
    Button remove_friend_pushurl_button = null;
    String friend_pubkey = null;
    View fi_presence_dot = null;
    TextView fi_presence_text = null;
    TextView fi_last_seen_text = null;

    long friendnum = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        on_create_setup_views(savedInstanceState);

        on_create_fill_values();

        final Drawable d1 = new IconicsDrawable(this).icon(GoogleMaterial.Icon.gmd_face).color(
                getResources().getColor(R.color.colorPrimaryDark)).sizeDp(200);
        profile_icon.setImageDrawable(d1);

        startFriendInfoBackgroundLoad();


        bindFriendAvatarImage(d1);

    }

    /** Part of onCreate(): finds the views and sizes the avatar. */
    private void on_create_setup_views(final Bundle savedInstanceState)
    {
        try
        {
            super.onCreate(savedInstanceState);
            setContentView(R.layout.activity_friendinfo);

            Intent intent = getIntent();
            friendnum = intent.getLongExtra("friendnum", -1);
            friend_pubkey = tox_friend_get_public_key__wrapper(friendnum);

            profile_icon = (de.hdodenhof.circleimageview.CircleImageView) findViewById(R.id.fi_profile_icon);

            // size the avatar circle to about 70% of the view width
            int avatar_size = (int) (getResources().getDisplayMetrics().widthPixels * VALUE_0_70F);
            ViewGroup.LayoutParams avatar_lp = profile_icon.getLayoutParams();
            avatar_lp.width = avatar_size;
            avatar_lp.height = avatar_size;
            profile_icon.setLayoutParams(avatar_lp);
            mytoxid = (TextView) findViewById(R.id.fi_toxprvkey_textview);
            mynick = (TextView) findViewById(R.id.fi_nick_text);
            mystatus_message = (TextView) findViewById(R.id.fi_status_message_text);
            alias_text = (EditText) findViewById(R.id.fi_alias_text);
            fi_relay_pubkey_textview = (TextView) findViewById(R.id.fi_relay_pubkey_textview);
            fi_relay_text = (TextView) findViewById(R.id.fi_relay_text);
            fi_ipaddr_text = (TextView) findViewById(R.id.fi_ipaddr_text);
            remove_friend_relay_button = (Button) findViewById(R.id.remove_friend_relay_button);
            fi_pushurl_textview = (TextView) findViewById(R.id.fi_pushurl_textview);
            fi_pushurl_text = (TextView) findViewById(R.id.fi_pushurl_text);
            remove_friend_pushurl_button = (Button) findViewById(R.id.remove_friend_pushurl_button);
            fi_toxcapabilities_textview = (TextView) findViewById(R.id.fi_toxcapabilities_textview);
            friend_num_msgs_text = (TextView) findViewById(R.id.friend_num_msgs_text);

            Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
            setSupportActionBar(toolbar);
            if (getSupportActionBar() != null)
            {
                getSupportActionBar().setTitle(R.string.info_friend_title);
                getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            }

            // Keep the OS status bar the same color as the info screen header,
            // instead of the old blue theme colorPrimaryDark.
            HelperStatusBar.set_status_bar_color(this, R.color.info_header);

            fi_presence_dot = findViewById(R.id.fi_presence_dot);
            fi_presence_text = (TextView) findViewById(R.id.fi_presence_text);
            fi_last_seen_text = (TextView) findViewById(R.id.fi_last_seen_text);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): fills the friend values and copy buttons. */
    private void on_create_fill_values()
    {
        try
        {
            // copy-to-clipboard helpers for the long monospace values
            ImageView copy_pubkey = (ImageView) findViewById(R.id.fi_copy_pubkey);
            ImageView copy_relay = (ImageView) findViewById(R.id.fi_copy_relay);
            ImageView copy_push = (ImageView) findViewById(R.id.fi_copy_push);
            copy_pubkey.setOnClickListener(v -> copy_to_clipboard(friend_pubkey));
            copy_relay.setOnClickListener(v -> copy_to_clipboard(get_relay_for_friend(friend_pubkey)));
            copy_push.setOnClickListener(v -> copy_to_clipboard(get_pushurl_for_friend(friend_pubkey)));

            mytoxid.setText("*error*");
            mynick.setText("*error*");
            mystatus_message.setText("*error*");

            alias_text.setText("");

            fi_ipaddr_text.setText("");
            try
            {
                final String ip_str = tox_friend_get_connection_ip(tox_friend_by_public_key__wrapper(friend_pubkey));
                final String f_ip_str = ip_str.replaceAll("\0", "");
                fi_ipaddr_text.setText(f_ip_str);
            }
            catch(Exception ignored)
            {
            }

            try
            {
                alias_text.setText(orma.selectFromFriendList().
                        tox_public_key_stringEq(friend_pubkey).
                        toList().get(0).alias_name);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            String msgv3_single_cap = "";

            try
            {
                final FriendList f = (FriendList) orma.selectFromFriendList().tox_public_key_stringEq(
                        friend_pubkey).toList().get(0);

                if (f.msgv3_capability == 1)
                {
                    msgv3_single_cap = " MSGV3-lite";
                }
            }
            catch (Exception e)
            {
            }

            fi_toxcapabilities_textview.setText(TOX_CAPABILITY_DECODE_TO_STRING(TOX_CAPABILITY_DECODE(
                    get_friend_capabilities_from_pubkey(friend_pubkey))) +
                                                msgv3_single_cap);

            String friend_relay_pubkey = get_relay_for_friend(friend_pubkey);

            fi_relay_pubkey_textview.setText("");

            bindFriendRelayViews(copy_relay, friend_relay_pubkey);

            String pushurl_for_friend = get_pushurl_for_friend(friend_pubkey);

            fi_pushurl_textview.setText("");

            bindFriendPushUrlViews(copy_push, pushurl_for_friend);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- extracted from onCreate ----
    private void bindFriendAvatarImage(Drawable d1)
    {
        try
        {
            String fname = get_vfs_image_filename_friend_avatar(friendnum);
            // Log.i(TAG, "fname=" + fname);
            if (fname != null)
            {
                put_vfs_image_on_imageview_real(this, profile_icon, d1, fname, false, true, main_get_friend(friendnum));
            }
            else
            {
                // Log.i(TAG, "indenticon:001");

                final FriendList f = (FriendList) orma.selectFromFriendList().
                        tox_public_key_stringEq(friend_pubkey).
                        toList().get(0);

                create_avatar_identicon_for_pubkey(f.tox_public_key_string);
                set_friend_avatar_update(friend_pubkey, true);

                String fname3 = get_vfs_image_filename_friend_avatar(friendnum);
                if (fname3 != null)
                {
                    put_vfs_image_on_imageview_real(this, profile_icon, d1, fname3, false, true, f);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "EE2:" + e.getMessage());
        }
    }

    // ---- extracted from onCreate ----
    private void startFriendInfoBackgroundLoad()
    {
        try
        {
            final long friendnum_ = friendnum;
            Thread t = new Thread()
            {
                @Override
                public void run()
                {
                    try
                    {
                        final FriendList f = (FriendList) orma.selectFromFriendList().tox_public_key_stringEq(
                                tox_friend_get_public_key__wrapper(friendnum_)).toList().get(0);

                        Runnable myRunnable = new Runnable()
                        {
                            @Override
                            public void run()
                            {
                                try
                                {
                                    String pubkey_temp = f.tox_public_key_string;
                                    String color_pkey = "<font color=\"#331bc5\">";
                                    String ec = "</font>";

                                    if (is_nightmode_active(getApplicationContext()))
                                    {
                                        color_pkey = "<font color=\"#8affffff\">";
                                    }

                                    mytoxid.setText(Html.fromHtml(color_pkey + pubkey_temp + ec));

                                    mynick.setText(f.name);
                                    mystatus_message.setText(f.status_message);
                                    update_presence(f);
                                }
                                catch (Exception e)
                                {
                                    e.printStackTrace();
                                    Log.i(TAG, "CALL:start:EE:" + e.getMessage());
                                }
                            }
                        };
                        main_handler_s.post(myRunnable);
                    }
                    catch (Exception e2)
                    {
                        e2.printStackTrace();
                    }
                }
            };
            t.start();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- extracted from onCreate ----
    private void bindFriendPushUrlViews(ImageView copy_push, String pushurl_for_friend)
    {
        try
        {
            if (pushurl_for_friend == null)
            {
                fi_pushurl_text.setVisibility(View.GONE);
                fi_pushurl_textview.setVisibility(View.GONE);
                copy_push.setVisibility(View.GONE);
                remove_friend_pushurl_button.setVisibility(View.GONE);
            }
            else
            {
                fi_pushurl_text.setVisibility(View.VISIBLE);
                fi_pushurl_textview.setVisibility(View.VISIBLE);
                copy_push.setVisibility(View.VISIBLE);
                fi_pushurl_textview.setText(pushurl_for_friend);

                boolean is_valid = false;
                if (pushurl_for_friend.length() > "https://".length())
                {
                    if (is_valid_pushurl_for_friend_with_whitelist(pushurl_for_friend))
                    {
                        is_valid = true;
                    }
                }

                if (!is_valid)
                {
                    Spannable spannable = new SpannableString(pushurl_for_friend + "\n" + "(*invalid*)");
                    spannable.setSpan(new ForegroundColorSpan(Color.RED), pushurl_for_friend.length(),
                                      (pushurl_for_friend + "\n" + "(*invalid*)").length(),
                                      Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    fi_pushurl_textview.setText(spannable, TextView.BufferType.SPANNABLE);
                }
                else
                {
                    Spannable spannable = new SpannableString(pushurl_for_friend + "\n" + "( OK )");
                    spannable.setSpan(new ForegroundColorSpan(darkenColor(Color.GREEN, VALUE_0_3F)),
                                      pushurl_for_friend.length(), (pushurl_for_friend + "\n" + "( OK )").length(),
                                      Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    fi_pushurl_textview.setText(spannable, TextView.BufferType.SPANNABLE);
                }

                remove_friend_pushurl_button.setText("remove Friend Push URL");
                // Removing the push URL stops push wake-ups for this friend,
                // so ask the user before doing it.
                remove_friend_pushurl_button.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        confirm_remove_pushurl();
                    }
                });
                remove_friend_pushurl_button.setVisibility(View.VISIBLE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- extracted from onCreate ----
    private void bindFriendRelayViews(ImageView copy_relay, String friend_relay_pubkey)
    {
        try
        {
            if (friend_relay_pubkey == null)
            {
                fi_relay_text.setVisibility(View.GONE);
                fi_relay_pubkey_textview.setVisibility(View.GONE);
                copy_relay.setVisibility(View.GONE);
                remove_friend_relay_button.setVisibility(View.GONE);
            }
            else
            {
                fi_relay_text.setVisibility(View.VISIBLE);
                fi_relay_pubkey_textview.setVisibility(View.VISIBLE);
                copy_relay.setVisibility(View.VISIBLE);
                fi_relay_pubkey_textview.setText(friend_relay_pubkey);

                remove_friend_relay_button.setText("remove Friends Relay");
                // Removing a relay cannot be undone here, so ask first.
                remove_friend_relay_button.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        confirm_remove_relay();
                    }
                });
                remove_friend_relay_button.setVisibility(View.VISIBLE);
            }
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

    /**
     * Step 1 of "remove Friends Relay": show a yes/no dialog.
     * Nothing is deleted until the user taps the positive button.
     */
    private void confirm_remove_relay()
    {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.info_remove_relay_confirm_title);
        builder.setMessage(R.string.info_remove_relay_confirm_text);
        builder.setNegativeButton(R.string.info_cancel, null);
        builder.setPositiveButton(R.string.info_remove, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                remove_relay_now();
            }
        });
        builder.show();
    }

    /**
     * Step 2 of "remove Friends Relay": really delete the relay from the
     * database and hide the relay row on this screen.
     */
    private void remove_relay_now()
    {
        try
        {
            remove_friend_relay_in_db(friend_pubkey);
            remove_friend_relay_button.setVisibility(View.GONE);
            fi_relay_text.setVisibility(View.GONE);
            fi_relay_pubkey_textview.setVisibility(View.GONE);
            findViewById(R.id.fi_copy_relay).setVisibility(View.GONE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        // update friendlist on screen
        try
        {
            friend_list_fragment.add_all_friends_clear(0);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Step 1 of "remove Friend Push URL": show a yes/no dialog.
     * Nothing is deleted until the user taps the positive button.
     */
    private void confirm_remove_pushurl()
    {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.info_remove_pushurl_confirm_title);
        builder.setMessage(R.string.info_remove_pushurl_confirm_text);
        builder.setNegativeButton(R.string.info_cancel, null);
        builder.setPositiveButton(R.string.info_remove, new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                remove_pushurl_now();
            }
        });
        builder.show();
    }

    /**
     * Step 2 of "remove Friend Push URL": really delete the push URL from
     * the database and hide the push URL row on this screen.
     */
    private void remove_pushurl_now()
    {
        try
        {
            remove_friend_pushurl_in_db(friend_pubkey);
            remove_friend_pushurl_button.setVisibility(View.GONE);
            fi_pushurl_text.setVisibility(View.GONE);
            fi_pushurl_textview.setVisibility(View.GONE);
            findViewById(R.id.fi_copy_push).setVisibility(View.GONE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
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

    // reflect the friend's real connection / user status in the hero
    private void update_presence(FriendList f)
    {
        try
        {
            final int connection = (f == null) ? ToxVars.TOX_CONNECTION.TOX_CONNECTION_NONE.value
                                               : f.TOX_CONNECTION_real;
            final boolean udp = (connection == ToxVars.TOX_CONNECTION.TOX_CONNECTION_UDP.value);
            final boolean tcp = (connection == ToxVars.TOX_CONNECTION.TOX_CONNECTION_TCP.value);
            final boolean online = udp || tcp;
            int status = (f == null) ? 0 : f.TOX_USER_STATUS;
            // label: status and connection type, e.g. "Away (TCP)"
            // color: offline = grey, UDP = green, TCP = orange (as in the peer list)
            int label = R.string.chat_offline;
            int color_res = R.color.info_meta;
            if (udp)
            {
                color_res = R.color.info_online;
                if (status == 1)
                {
                    label = R.string.info_away_udp;
                }
                else if (status == 2)
                {
                    label = R.string.info_busy_udp;
                }
                else
                {
                    label = R.string.info_online_udp;
                }
            }
            else if (tcp)
            {
                color_res = R.color.chat_peer_conn_tcp;
                if (status == 1)
                {
                    label = R.string.info_away_tcp;
                }
                else if (status == 2)
                {
                    label = R.string.info_busy_tcp;
                }
                else
                {
                    label = R.string.info_online_tcp;
                }
            }
            int color = getResources().getColor(color_res);
            fi_presence_text.setText(label);
            fi_presence_text.setTextColor(color);
            if (fi_presence_dot.getBackground() != null)
            {
                fi_presence_dot.getBackground().mutate().setColorFilter(color, PorterDuff.Mode.SRC_IN);
            }

            update_last_seen(f, online);
        }
        catch (Exception e)
        {
            Log.i(TAG, "update_presence:" + e.getMessage());
        }
    }

    /**
     * Show "Last online: ..." under the presence text, but only while the
     * friend is offline. While the friend is online the line is hidden,
     * because "last online" would always be "now" and says nothing new.
     */
    private void update_last_seen(FriendList f, boolean online)
    {
        if (online || (f == null))
        {
            fi_last_seen_text.setVisibility(View.GONE);
            return;
        }

        String when;
        if (f.last_online_timestamp_real == LAST_ONLINE_TIMSTAMP_ONLINE_NOW)
        {
            // the database still says "online now", but tox says offline
            when = getString(R.string.info_last_online_never);
        }
        else if (f.last_online_timestamp_real > LAST_ONLINE_TIMSTAMP_ONLINE_OFFLINE)
        {
            when = long_date_time_format(f.last_online_timestamp_real);
        }
        else
        {
            // -1 means we have never seen this friend online
            when = getString(R.string.info_last_online_never);
        }

        fi_last_seen_text.setText(getString(R.string.info_last_online, when));
        fi_last_seen_text.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onResume()
    {
        super.onResume();

        Thread t = new Thread()
        {
            @Override
            public void run()
            {
                String num_str1 = "*ERROR*";
                try
                {
                    num_str1 = "" + orma.selectFromMessage().
                    tox_friendpubkeyEq(friend_pubkey).count();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                final String num_str_1 = num_str1;

                Runnable myRunnable = new Runnable()
                {
                    @Override
                    public void run()
                    {
                        try
                        {
                            friend_num_msgs_text.setText("Messages: " + num_str_1);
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

    @Override
    protected void onPause()
    {
        super.onPause();
        // TODO dirty hack, just write "alias"

        try
        {
            String alias_name = alias_text.getText().toString();
            if (alias_name != null)
            {
                if (alias_name.length() > 0)
                {
                    orma.updateFriendList().
                            tox_public_key_stringEq(friend_pubkey).
                            alias_name(alias_name).execute();
                }
                else
                {
                    orma.updateFriendList().
                            tox_public_key_stringEq(friend_pubkey).
                            alias_name("").execute();
                }
            }
            else
            {
                orma.updateFriendList().
                        tox_public_key_stringEq(friend_pubkey).
                        alias_name("").execute();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            try
            {
            }
            catch (Exception e1)
            {
                e1.printStackTrace();
                orma.updateFriendList().
                        tox_public_key_stringEq(friend_pubkey).
                        alias_name("").execute();
            }
        }
    }
}
