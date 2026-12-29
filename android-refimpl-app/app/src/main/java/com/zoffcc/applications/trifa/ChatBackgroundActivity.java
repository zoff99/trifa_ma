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
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.Date;

import androidx.appcompat.app.AppCompatActivity;

/**
 * The screen to choose the background of the message lists, with a preview.
 * <p>
 * A picked photo is only in memory until the user taps "Save".
 * ChatBackground saves, loads and removes the photo.
 */
public class ChatBackgroundActivity extends AppCompatActivity
{
    private static final String TAG = "trifa.ChatBgActivity";

    private static final int PICK_PHOTO_REQUEST = 8010;
    private static final double PERCENT_MAX = 100.0;
    // in portrait the controls never use more than this part of the screen height
    private static final float CONTROLS_HEIGHT_MAX = 0.65f;
    private static final float DISABLED_ALPHA = 0.5f;

    private LinearLayout content;
    private View preview;
    private MaxHeightScrollView controls;
    private View controls_no_photo;
    private View controls_with_photo;
    private TextView fill;
    private TextView stretch;
    private SeekBar darken;
    private TextView darken_value;
    private View[] buttons;

    // the photo in the preview, null: the default pattern
    private Bitmap photo = null;
    // true: the user has picked this photo, and it is not saved yet
    private boolean photo_is_new = false;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        if (!PasswordChangeRestart.is_vfs_mounted())
        {
            // Android can open this screen again in a new process, without MainActivity.
            // Then the emoji library is not installed (the preview would crash) and the
            // photo can not be read or saved: just close this screen.
            Log.i(TAG, "onCreate:files are not mounted, closing this screen");
            if (!PasswordChangeRestart.continue_restart_now(this))
            {
                finish();
            }
            return;
        }
        setContentView(R.layout.activity_chat_background);
        // same color as the header of this screen
        HelperStatusBar.set_status_bar_color(this, R.color.info_header);

        content = findViewById(R.id.chat_background_content);
        preview = findViewById(R.id.chat_background_preview);
        controls = findViewById(R.id.chat_background_controls);
        controls_no_photo = findViewById(R.id.chat_background_no_photo);
        controls_with_photo = findViewById(R.id.chat_background_with_photo);
        fill = findViewById(R.id.chat_background_fill);
        stretch = findViewById(R.id.chat_background_stretch);
        darken = findViewById(R.id.chat_background_darken);
        darken_value = findViewById(R.id.chat_background_darken_value);
        buttons = new View[]{
                findViewById(R.id.chat_background_choose),
                findViewById(R.id.chat_background_other),
                findViewById(R.id.chat_background_save),
                findViewById(R.id.chat_background_remove)
        };

        arrange_for_screen_shape();
        fill_in_example_messages();

        set_stretch(ChatBackground.is_stretch(this));
        darken.setProgress(ChatBackground.darken_percent(this));
        set_listeners();
        draw();

        final Uri shared_photo = getIntent().getData();
        if (shared_photo != null)
        {
            // another app has shared this photo to us
            read_picked_photo(shared_photo);
        }
        else if (ChatBackground.has_photo(this))
        {
            load_saved_photo();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration new_config)
    {
        super.onConfigurationChanged(new_config);
        arrange_for_screen_shape();
    }

    /** Portrait: the controls are below the preview. Landscape: they are beside it. */
    private void arrange_for_screen_shape()
    {
        try
        {
            final int match = ViewGroup.LayoutParams.MATCH_PARENT;
            final int wrap = ViewGroup.LayoutParams.WRAP_CONTENT;
            if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE)
            {
                content.setOrientation(LinearLayout.HORIZONTAL);
                controls.setMaxHeight(0); // no limit
                preview.setLayoutParams(new LinearLayout.LayoutParams(0, match, 1f));
                controls.setLayoutParams(new LinearLayout.LayoutParams(0, match, 1f));
            }
            else
            {
                content.setOrientation(LinearLayout.VERTICAL);
                controls.setMaxHeight((int) (getResources().getDisplayMetrics().heightPixels * CONTROLS_HEIGHT_MAX));
                preview.setLayoutParams(new LinearLayout.LayoutParams(match, 0, 1f));
                controls.setLayoutParams(new LinearLayout.LayoutParams(match, wrap));
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "arrange_for_screen_shape:EE:" + e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // the preview
    // ------------------------------------------------------------------

    private void fill_in_example_messages()
    {
        try
        {
            final View incoming = findViewById(R.id.chat_background_sample_in);
            final View outgoing = findViewById(R.id.chat_background_sample_out);
            fill_in_message(incoming, R.string.chat_background_sample_in);
            fill_in_message(outgoing, R.string.chat_background_sample_out);

            final LinearLayout incoming_row = incoming.findViewById(R.id.layout_message_container);
            incoming_row.setGravity(Gravity.START);
            incoming.findViewById(R.id.m_icon).setVisibility(View.GONE);
            final ImageView read_icon = outgoing.findViewById(R.id.m_icon);
            read_icon.setImageResource(R.drawable.chat_ic_checks);
            read_icon.setImageTintList(ColorStateList.valueOf(ChatUI.color(this, R.color.chat_read)));

            incoming.findViewById(R.id.message_text_date).setVisibility(View.VISIBLE);
            final TextView date = incoming.findViewById(R.id.message_text_date_string);
            date.setText(DateFormat.getDateInstance(DateFormat.LONG).format(new Date()));
        }
        catch (Exception e)
        {
            Log.i(TAG, "fill_in_example_messages:EE:" + e.getMessage());
        }
    }

    private void fill_in_message(final View row, final int text_id)
    {
        final TextView text = row.findViewById(R.id.m_text);
        text.setText(text_id);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, TextSizes.get(TextSizes.MESSAGE_TEXT_SP));
        final TextView time = row.findViewById(R.id.date_time);
        time.setText(DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date()));
    }

    /** Draws the background and shows the controls that fit to it. */
    private void draw()
    {
        try
        {
            darken_value.setText(NumberFormat.getPercentInstance().format(darken.getProgress() / PERCENT_MAX));
            if (photo == null)
            {
                ChatBackground.show_default(preview);
                controls_no_photo.setVisibility(View.VISIBLE);
                controls_with_photo.setVisibility(View.GONE);
            }
            else
            {
                ChatBackground.show_photo(preview, photo, stretch.isSelected(), darken.getProgress());
                controls_no_photo.setVisibility(View.GONE);
                controls_with_photo.setVisibility(View.VISIBLE);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "draw:EE:" + e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // the controls
    // ------------------------------------------------------------------

    private void set_stretch(final boolean on)
    {
        select(stretch, on);
        select(fill, !on);
    }

    private static void select(final TextView choice, final boolean selected)
    {
        choice.setSelected(selected);
        choice.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
    }

    private void set_listeners()
    {
        final View.OnClickListener listener = new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                on_click(v.getId());
            }
        };
        findViewById(R.id.chat_background_back).setOnClickListener(listener);
        fill.setOnClickListener(listener);
        stretch.setOnClickListener(listener);
        for (View button : buttons)
        {
            button.setOnClickListener(listener);
        }

        darken.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener()
        {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean from_user)
            {
                draw();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar)
            {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar)
            {
            }
        });
    }

    private void on_click(final int id)
    {
        if (id == R.id.chat_background_back)
        {
            finish();
        }
        else if (id == R.id.chat_background_fill)
        {
            set_stretch(false);
            draw();
        }
        else if (id == R.id.chat_background_stretch)
        {
            set_stretch(true);
            draw();
        }
        else if ((id == R.id.chat_background_choose) || (id == R.id.chat_background_other))
        {
            pick_photo();
        }
        else if (id == R.id.chat_background_save)
        {
            save();
        }
        else if (id == R.id.chat_background_remove)
        {
            remove();
        }
    }

    /** While something is read or written the buttons do nothing. */
    private void set_busy(final boolean busy)
    {
        for (View button : buttons)
        {
            button.setEnabled(!busy);
            button.setAlpha(busy ? DISABLED_ALPHA : 1f);
        }
    }

    private void show_error(final int text_id)
    {
        try
        {
            Toast.makeText(this, text_id, Toast.LENGTH_LONG).show();
        }
        catch (Exception e)
        {
            Log.i(TAG, "show_error:EE:" + e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // choose a photo
    // ------------------------------------------------------------------

    private void pick_photo()
    {
        if (!open_picker(Intent.ACTION_OPEN_DOCUMENT))
        {
            // some phones do not have the document picker
            if (!open_picker(Intent.ACTION_GET_CONTENT))
            {
                show_error(R.string.chat_background_open_failed);
            }
        }
    }

    private boolean open_picker(final String action)
    {
        try
        {
            final Intent intent = new Intent(action);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            startActivityForResult(intent, PICK_PHOTO_REQUEST);
            return true;
        }
        catch (Exception e)
        {
            Log.i(TAG, "open_picker:EE:" + e.getMessage());
            return false;
        }
    }

    @Override
    protected void onActivityResult(int request_code, int result_code, Intent data)
    {
        super.onActivityResult(request_code, result_code, data);
        if ((request_code != PICK_PHOTO_REQUEST) || (result_code != Activity.RESULT_OK))
        {
            return;
        }
        if ((data == null) || (data.getData() == null))
        {
            return;
        }
        read_picked_photo(data.getData());
    }

    // ------------------------------------------------------------------
    // the slow work: each one runs in its own thread, then the result
    // is shown on the UI thread
    // ------------------------------------------------------------------

    private void load_saved_photo()
    {
        set_busy(true);
        new Thread()
        {
            @Override
            public void run()
            {
                final Bitmap saved = ChatBackground.load_photo(ChatBackgroundActivity.this);
                runOnUiThread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        set_busy(false);
                        if (!photo_is_new)
                        {
                            photo = saved;
                            draw();
                        }
                    }
                });
            }
        }.start();
    }

    private void read_picked_photo(final Uri uri)
    {
        set_busy(true);
        new Thread()
        {
            @Override
            public void run()
            {
                final Bitmap picked = ChatBackgroundPhoto.read(getContentResolver(), uri);
                runOnUiThread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        set_busy(false);
                        if (picked == null)
                        {
                            show_error(R.string.chat_background_open_failed);
                            if ((photo == null) && (ChatBackground.has_photo(ChatBackgroundActivity.this)))
                            {
                                // a shared photo can not be used: show the saved one
                                load_saved_photo();
                            }
                            return;
                        }
                        photo = picked;
                        photo_is_new = true;
                        draw();
                    }
                });
            }
        }.start();
    }

    private void save()
    {
        final Bitmap photo_to_save = photo;
        final boolean stretch_on = stretch.isSelected();
        final int darken_percent = darken.getProgress();
        if (!photo_is_new)
        {
            ChatBackground.save_look(this, stretch_on, darken_percent);
            finish();
            return;
        }

        set_busy(true);
        new Thread()
        {
            @Override
            public void run()
            {
                final boolean saved = ChatBackground.save_photo(ChatBackgroundActivity.this, photo_to_save);
                if (saved)
                {
                    ChatBackground.save_look(ChatBackgroundActivity.this, stretch_on, darken_percent);
                }
                runOnUiThread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        if (saved)
                        {
                            finish();
                            return;
                        }
                        set_busy(false);
                        show_error(R.string.chat_background_save_failed);
                    }
                });
            }
        }.start();
    }

    private void remove()
    {
        set_busy(true);
        new Thread()
        {
            @Override
            public void run()
            {
                ChatBackground.remove_photo(ChatBackgroundActivity.this);
                runOnUiThread(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        set_busy(false);
                        photo = null;
                        photo_is_new = false;
                        draw();
                    }
                });
            }
        }.start();
    }
}
