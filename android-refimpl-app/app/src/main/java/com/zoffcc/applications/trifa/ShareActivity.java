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

import android.app.SearchManager;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import java.util.ArrayList;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import static com.zoffcc.applications.trifa.GroupMessageListActivity.add_attachment_ngc_unchecked;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.ByteHex.filter_out_non_hex_chars;
import static com.zoffcc.applications.trifa.MainActivity.PREF__allow_file_sharing_to_trifa_via_intent;
import static com.zoffcc.applications.trifa.MainActivity.SelectFriendSingleActivity_ID;
import static com.zoffcc.applications.trifa.MessageListActivity.add_attachment;
import static com.zoffcc.applications.trifa.ToxVars.TOX_ADDRESS_SIZE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_GROUP_CHAT_ID_SIZE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_PUBLIC_KEY_SIZE;

public class ShareActivity extends AppCompatActivity
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int TOX_URI_LEN_MIN = 5;
    private static final int LOG_KEY_LEN = 5;
    private static final int TOX_PREFIX_LEN = 4;
    private static final int CHAT_BACKGROUND_REQUEST = 8011;

    private static final String TAG = "trifa.ShareActivity";

    TextView t1;
    Intent intent;
    String action;
    String type;

    // both are used in onResume(). Android calls it after onActivityResult() and onNewIntent()
    private boolean close_page = false;
    private boolean has_new_share = false;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        on_create_read_share(savedInstanceState);
        handle_share();
    }

    @Override
    protected void onResume()
    {
        super.onResume();
        if (has_new_share)
        {
            has_new_share = false;
            close_page = false;
            read_intent();
            handle_share();
        }
        else if (close_page)
        {
            finish();
        }
    }

    /** Opens the page to pick a friend or group, or handles a tox link. */
    private void handle_share()
    {
        if (!PREF__allow_file_sharing_to_trifa_via_intent)
        {
            return;
        }

        try
        {
            if (Intent.ACTION_SEARCH.equals(action))
            {
                // Log.i(TAG, "onCreate:query=" + query);
            }
            else if (Intent.ACTION_SEND.equals(action) && type != null)
            {
                if (("text/plain".equals(type)) && (intent.getStringExtra(Intent.EXTRA_TEXT) != null))
                {
                    Intent intent_friend_selection = new Intent(this, FriendSelectSingleActivity.class);
                    intent_friend_selection.putExtra("offline", 1);
                    SharePreview.put_extras(this, intent, action, type, intent_friend_selection);
                    startActivityForResult(intent_friend_selection, SelectFriendSingleActivity_ID);
                }
                else
                {
                    Intent intent_friend_selection = new Intent(this, FriendSelectSingleActivity.class);
                    intent_friend_selection.putExtra("offline", 1);
                    intent_friend_selection.putExtra("ngc_groups", 1);
                    SharePreview.put_extras(this, intent, action, type, intent_friend_selection);
                    startActivityForResult(intent_friend_selection, SelectFriendSingleActivity_ID);
                }
            }
            else if (Intent.ACTION_SEND_MULTIPLE.equals(action) && type != null)
            {
                if ("text/plain".equals(type))
                {
                    Intent intent_friend_selection = new Intent(this, FriendSelectSingleActivity.class);
                    intent_friend_selection.putExtra("offline", 1);
                    SharePreview.put_extras(this, intent, action, type, intent_friend_selection);
                    startActivityForResult(intent_friend_selection, SelectFriendSingleActivity_ID);
                }
                else
                {
                    Intent intent_friend_selection = new Intent(this, FriendSelectSingleActivity.class);
                    intent_friend_selection.putExtra("offline", 1);
                    intent_friend_selection.putExtra("ngc_groups", 1);
                    SharePreview.put_extras(this, intent, action, type, intent_friend_selection);
                    startActivityForResult(intent_friend_selection, SelectFriendSingleActivity_ID);
                }
            }
            else if (Intent.ACTION_VIEW.equals(action))
            {
                ClipData cdata = intent.getClipData();
                // Log.i(TAG, "onCreate:cdata=" + cdata);
                if (cdata != null)
                {
                    // Log.i(TAG, "onCreate:item_count=" + item_count);
                    // Log.i(TAG, "onCreate:getDescription=" + cdata.getDescription());
                }

                // Log.i(TAG, "onCreate:data=" + data);
                String dataString = intent.getDataString();
                handle_shared_text(dataString);
            }
            else
            {
                ClipData cdata = intent.getClipData();
                handle_shared_clip(cdata);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "onCreate:EE:" + e.getMessage());
        }
    }

    /** Part of onCreate(): handles shared text and tox links. */
    private void handle_shared_text(final String dataString) throws Exception
    {
        // Log.i(TAG, "onCreate:dataString=" + dataString);
        // Log.i(TAG, "onCreate:shareWith=" + shareWith);

        // handle tox:......... URL
        if ((dataString != null) && (dataString.length() > TOX_URI_LEN_MIN) && (dataString.startsWith("tox:")))
        {
            t1.setText("ToxID:" + dataString.substring(TOX_PREFIX_LEN));

            // TODO:
            // check if app is running and unlocked -> otherwise start and unlock it
            // then open "add" screen and fill in this ToxID
            final String key_only = dataString.replaceFirst("tox:", "");
            final String key_only_sanitzied = filter_out_non_hex_chars(key_only);
            if (key_only_sanitzied.length() == (TOX_ADDRESS_SIZE * 2))
            {
                handleToxFriendInvite(key_only_sanitzied);
            }
            else if (key_only_sanitzied.length() == (TOX_GROUP_CHAT_ID_SIZE * 2))
            {
                handleToxNGCPublicGroupInvite(key_only_sanitzied);
            }
        }
    }

    /** Part of onCreate(): handles shared clip data. */
    private void handle_shared_clip(final ClipData cdata) throws Exception
    {
        // Log.i(TAG, "onCreate:cdata=" + cdata);
        if (cdata != null)
        {
            // Log.i(TAG, "onCreate:item_count=" + item_count);
            // Log.i(TAG, "onCreate:getDescription=" + cdata.getDescription());
        }

        // Log.i(TAG, "onCreate:data=" + data);
        String dataString = intent.getDataString();
        // Log.i(TAG, "onCreate:dataString=" + dataString);
        try
        {
            // Log.i(TAG, "onCreate:shareWith=" + shareWith);
        }
        catch (Exception e2)
        {
        }
    }

    /** Part of onCreate(): reads what is being shared. */
    private void on_create_read_share(final Bundle savedInstanceState)
    {
        try
        {
            super.onCreate(savedInstanceState);

            setContentView(R.layout.activity_share);
            // same color as the header of this screen
            HelperStatusBar.set_status_bar_color(this, R.color.info_header);

            Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
            setSupportActionBar(toolbar);

            t1 = (TextView) findViewById(R.id.text1);
            t1.setText(R.string.share_not_implemented);

            Log.i(TAG, "onCreate");

            read_intent();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void read_intent()
    {
        intent = getIntent();
        // Log.i(TAG, "onCreate:intent=" + intent);
        action = intent.getAction();
        type = intent.getType();
    }

    @Override
    protected void onNewIntent(Intent intent)
    {
        super.onNewIntent(intent);
        // Log.i(TAG, "onNewIntent:intent=" + intent);
        // something else is shared, while this page is still open from the last share.
        // Android closes the friend picker of the last share by itself.
        setIntent(intent);
        has_new_share = true;
    }

    public void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);
        Log.i(TAG, "onActivityResult:intent=" + data);
        if (requestCode == CHAT_BACKGROUND_REQUEST)
        {
            // saved or not, the user is done
            close_page = true;
            return;
        }
        if (requestCode == SelectFriendSingleActivity_ID)
        {
            if (resultCode != RESULT_OK)
            {
                // back was pressed: nothing is shared, and there is nothing to see on this page
                close_page = true;
                return;
            }

            if (resultCode == RESULT_OK)
            {
                if ((data != null) && (data.getBooleanExtra(FriendSelectSingleActivity.RESULT_USE_AS_BACKGROUND, false)))
                {
                    open_chat_background();
                    return;
                }

                try
                {
                    String result_friend_pubkey = data.getData().toString();
                    Log.i(TAG, "onActivityResult:result_friend_pubkey=" + result_friend_pubkey);
                    if (result_friend_pubkey != null)
                    {
                        if (result_friend_pubkey.length() <= 2)
                        {
                            Log.i(TAG, "onActivityResult:result_friend_pubkey.length()=" + result_friend_pubkey.length());
                            return;
                        }

                        int item_type = Integer.parseInt(result_friend_pubkey.substring(0, 1));
                        String item_id = result_friend_pubkey.substring(2);

                        if ((item_id.length() == TOX_PUBLIC_KEY_SIZE * 2) && (item_type == 0))
                        {
                            if (Intent.ACTION_SEND.equals(action) && type != null)
                            {
                                handle_single_share(item_id);
                                return;
                            }
                            else if (Intent.ACTION_SEND_MULTIPLE.equals(action) && type != null)
                            {
                                handle_multiple_share(item_id);
                                return;
                            }
                        }
                        else if (item_type == 2)
                        {
                            if (Intent.ACTION_SEND.equals(action) && type != null)
                            {
                                if (("text/plain".equals(type)) && (intent.getStringExtra(Intent.EXTRA_TEXT) != null))
                                {
                                    // TODO: write me
                                    Log.i(TAG,"handle:011");
                                }
                                else
                                {
                                    Log.i(TAG,"handle:012");
                                    handleSendImage(intent, item_id, 2);
                                }
                                return;
                            }
                            else if (Intent.ACTION_SEND_MULTIPLE.equals(action) && type != null)
                            {
                                if (type.startsWith("image/"))
                                {
                                    Log.i(TAG,"handle:013");
                                    handleSendMultipleImages(intent, item_id, 2);
                                }
                                else
                                {
                                    Log.i(TAG,"handle:014");
                                    handleSendMultipleImages(intent, item_id, 2);
                                }
                                return;
                            }
                        }
                    }
                }
                catch (Exception e)
                {
                    Log.i(TAG, "EE03:"+ e.getMessage());
                    e.printStackTrace();
                    finish();
                }
            }
        }
    }

    /** Part of onActivityResult(): opens the page for the chat background with the shared image. */
    private void open_chat_background()
    {
        try
        {
            final Intent background = new Intent(this, ChatBackgroundActivity.class);
            background.setData(SharePreview.shared_image(intent, action));
            // do not finish() here: Android lets us read the image only while this activity exists
            startActivityForResult(background, CHAT_BACKGROUND_REQUEST);
        }
        catch (Exception e)
        {
            Log.i(TAG, "open_chat_background:EE:" + e.getMessage());
            finish();
        }
    }

    /** Part of onActivityResult(): handles one shared text or image. */
    private void handle_single_share(final String item_id) throws Exception
    {
        if (("text/plain".equals(type)) && (intent.getStringExtra(Intent.EXTRA_TEXT) != null))
        {
            Log.i(TAG,"handle:001");
            handleSendText(intent, item_id);
        }
        else
        {
            Log.i(TAG,"handle:002");
            handleSendImage(intent, item_id, 0);
        }
    }

    /** Part of onActivityResult(): handles several shared images. */
    private void handle_multiple_share(final String item_id) throws Exception
    {
        if (type.startsWith("image/"))
        {
            Log.i(TAG,"handle:003");
            handleSendMultipleImages(intent, item_id, 0);
        }
        else
        {
            Log.i(TAG,"handle:004");
            handleSendMultipleImages(intent, item_id, 0);
        }
    }

    void handleToxFriendInvite(final String friend_pubkey)
    {
        Log.i(TAG, "handleToxFriendInvite:friend_pubkey=" + friend_pubkey);
        // ** // MessageListActivity.show_messagelist_for_friend(this, friend_pubkey);
        // close this share activity
        this.finish();
    }

    void handleToxNGCPublicGroupInvite(final String ngc_group_pubkey)
    {
        try
        {
            Log.i(TAG, "handleToxFriendInvite:ngc_group_pubkey=" + ngc_group_pubkey.substring(0, LOG_KEY_LEN));
        }
        catch(Exception ignored)
        {
        }
        JoinPublicGroupActivity.show_join_public_group_activity(this, ngc_group_pubkey);
        // close this share activity
        this.finish();
    }

    void handleSendText(Intent intent, String friend_pubkey)
    {
        String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (sharedText != null)
        {
            // Log.i(TAG, "handleSendText:sharedText=" + sharedText);
            MessageListActivity.show_messagelist_for_friend(this, friend_pubkey, sharedText);
            // close this share activity
            this.finish();
        }
    }

    void handleSendImage(Intent intent, String id, int type)
    {
        Uri imageUri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (imageUri == null)
        {
            Log.i(TAG, "handleSendImage:the other app did not give us a file");
            finish();
            return;
        }
        if (imageUri != null)
        {
            Intent intent_fixup = new Intent();
            intent_fixup.setData(imageUri);
            if (type == 0)
            {
                // Intent { dat=content://com.android.providers.media.documents/document/image:12345 flg=0x43 }
                add_attachment(this, intent_fixup, intent, tox_friend_by_public_key__wrapper(id), false);
                MessageListActivity.show_messagelist_for_friend(this, id, null);
                // close this share activity
                this.finish();
            }
            else if (type == 2)
            {
                // One confirmation for the shared image before any send.
                final ArrayList<Uri> uris = new ArrayList<>();
                uris.add(imageUri);
                GroupImageSendConfirm.show(this, id, uris,
                                           () ->
                                           {
                                               add_attachment_ngc_unchecked(this, intent_fixup, intent, id, false);
                                               GroupMessageListActivity.show_messagelist_for_id(this, id, null);
                                               this.finish();
                                           },
                                           () -> this.finish());
            }
        }
    }

    void handleSendMultipleImages(Intent intent, String id, int type)
    {
        ArrayList<Uri> imageUris = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
        if ((imageUris == null) || (imageUris.isEmpty()))
        {
            Log.i(TAG, "handleSendMultipleImages:the other app did not give us files");
            finish();
            return;
        }
        if (imageUris != null)
        {
            if (type == 0)
            {
                for (Uri imageUri : imageUris)
                {
                    Intent intent_fixup = new Intent();
                    intent_fixup.setData(imageUri);
                    add_attachment(this, intent_fixup, intent, tox_friend_by_public_key__wrapper(id), false);
                }
                MessageListActivity.show_messagelist_for_friend(this, id, null);
                // close this share activity
                this.finish();
            }
            else if (type == 2)
            {
                // One confirmation for the whole batch; Cancel sends none.
                GroupImageSendConfirm.show(this, id, imageUris,
                                           () ->
                                           {
                                               for (Uri imageUri : imageUris)
                                               {
                                                   Intent intent_fixup = new Intent();
                                                   intent_fixup.setData(imageUri);
                                                   add_attachment_ngc_unchecked(this, intent_fixup, intent, id, false);
                                               }
                                               GroupMessageListActivity.show_messagelist_for_id(this, id, null);
                                               this.finish();
                                           },
                                           () -> this.finish());
            }
        }
    }
}
