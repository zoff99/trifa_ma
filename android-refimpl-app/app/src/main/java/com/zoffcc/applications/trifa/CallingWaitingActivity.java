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

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;


import androidx.appcompat.app.AppCompatActivity;

import static com.zoffcc.applications.trifa.CallingActivity.initializeScreenshotSecurity;
import static com.zoffcc.applications.trifa.HelperFriend.friend_call_push_url;
import static com.zoffcc.applications.trifa.HelperFriend.is_friend_online_real;
import static com.zoffcc.applications.trifa.HelperFriend.main_get_friend;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.MainActivity.PREF__window_security;

public class CallingWaitingActivity extends AppCompatActivity
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int NAME_LEN_MAX = 80;
    private static final int PING_SLEEP_MS = 60;

    private static final String TAG = "trifa.CallWtActivity";

    String calling_friend_pk = null;
    static boolean running = false;
    static boolean got_online = false;
    static Thread CallWThread = null;
    ImageButton decline_waiting_button = null;
    TextView call_waiting_friend_name = null;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        Log.i(TAG, "onCreate:01");

        calling_friend_pk = null;
        got_online = false;

        try
        {
            ConfGroupAudioService.stop_me(false);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_calling_waiting);

        if (PREF__window_security)
        {
            initializeScreenshotSecurity(this);
        }

        decline_waiting_button = findViewById(R.id.decline_waiting_button);
        call_waiting_friend_name = findViewById(R.id.call_waiting_friend_name);
        call_waiting_friend_name.setText("");

        decline_waiting_button.setImageResource(R.drawable.call_ic_end);
        decline_waiting_button.setBackgroundResource(R.drawable.call_btn_end);
        decline_waiting_button.setColorFilter(Color.WHITE);

        decline_waiting_button.setOnTouchListener(new View.OnTouchListener()
        {
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                Log.i(TAG, "decline_button_pressed:000");

                try
                {
                    if (event.getAction() == MotionEvent.ACTION_DOWN)
                    {
                        Log.i(TAG, "decline_button_pressed:DOWN");
                        try
                        {
                            Log.i(TAG, "decline_button_pressed:stop_me()");
                            stop_me();
                        }
                        catch (Exception e2)
                        {
                            e2.printStackTrace();
                        }
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                return true;
            }
        });

        try
        {
            Bundle extras = getIntent().getExtras();
            if (extras != null)
            {
                calling_friend_pk = extras.getString("calling_friend_pk", null);
                if (calling_friend_pk != null)
                {
                    final String resolve_name = HelperFriend.resolve_name_for_pubkey(calling_friend_pk, "");
                    if ((resolve_name.length() > 0) && (resolve_name.length() < NAME_LEN_MAX))
                    {
                        call_waiting_friend_name.setText(resolve_name);
                    }
                }
            }
        }
        catch (Exception e)
        {
            calling_friend_pk = null;
        }

        if (calling_friend_pk != null)
        {
            load_waiting_avatar(calling_friend_pk);

            running = true;
            CallWThread = new Thread()
            {
                @Override
                public void run()
                {
                    Log.i(TAG, "CallWThread:starting");

                    boolean sent_ping_message = false;
                    while (running)
                    {
                        try
                        {
                            if (is_friend_online_real(tox_friend_by_public_key__wrapper(calling_friend_pk)) != 0)
                            {
                                running = false;
                                got_online = true;
                            }
                            else
                            {
                                if (!sent_ping_message)
                                {
                                    // FLOW push | out | proc | outgoing call triggers wake-up push to friend
                                    friend_call_push_url(calling_friend_pk, System.currentTimeMillis());
                                    Log.i(TAG, "sent ping to push url");
                                    sent_ping_message = true;
                                }
                            }
                            Thread.sleep(PING_SLEEP_MS);
                        }
                        catch (Exception ignored)
                        {
                        }
                    }
                    Log.i(TAG, "finish_me():002");
                    finish_me();
                }
            };

            Log.i(TAG, "onCreate:thread:2");
            CallWThread.start();
            Log.i(TAG, "onCreate:thread:3");
        }
        else
        {
            Log.i(TAG, "stop_me():002");
            stop_me();
            Log.i(TAG, "finish_me():003");
            finish_me();
        }

        Log.i(TAG, "onCreate:99");
    }

    /**
     * Load the friend's avatar into the waiting screen. If the friend has no
     * avatar, keep the layout placeholder. When a photo exists, circle-crop
     * it and remove the placeholder ring/padding so it fills the view.
     */
    void load_waiting_avatar(String friend_pubkey)
    {
        try
        {
            final ImageView avatar = findViewById(R.id.call_waiting_avatar);
            if ((avatar == null) || (friend_pubkey == null))
            {
                return;
            }

            final com.zoffcc.applications.sorm.FriendList fl = main_get_friend(friend_pubkey);
            if ((fl == null) || (fl.avatar_pathname == null) || (fl.avatar_filename == null))
            {
                return;
            }

            final String fname = fl.avatar_pathname + "/" + fl.avatar_filename;
            final Object source;
            if (MainActivity.VFS_ENCRYPT)
            {
                source = new info.guardianproject.iocipher.File(fname);
            }
            else
            {
                source = new java.io.File(fname);
            }

            avatar.setPadding(0, 0, 0, 0);
            avatar.setBackground(null);
            avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);

            GlideApp.with(this)
                    .load(source)
                    .placeholder(avatar.getDrawable())
                    .apply(new com.bumptech.glide.request.RequestOptions().circleCrop())
                    .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.RESOURCE)
                    .signature(new com.bumptech.glide.signature.StringSignatureZ(
                        "_waiting_avatar_" + friend_pubkey + "_" + fname + "_" + fl.avatar_update_timestamp))
                    .skipMemoryCache(true)
                    .into(avatar);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    @Override
    protected void onPause()
    {
        super.onPause();
        Log.i(TAG, "stop_me():004");
        stop_me();
    }

    void finish_me()
    {
        Log.i(TAG, "finish_me:001");
        if (got_online)
        {
            Log.i(TAG, "finish_me:RESULT_OK");
            final Intent data = new Intent();
            data.putExtra("friendnum_pk", calling_friend_pk);
            setResult(Activity.RESULT_OK, data);
        }
        else
        {
            final Intent data = new Intent();
            data.putExtra("friendnum_pk", -1);
            Log.i(TAG, "finish_me:RESULT_CANCELED");
            setResult(Activity.RESULT_CANCELED, data);
        }
        finish();
    }

    public static void stop_me()
    {
        running = false;
        try
        {
            if (CallWThread != null)
            {
                CallWThread.join();
                CallWThread = null;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
