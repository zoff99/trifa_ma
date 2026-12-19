/*
 * VFS browser (encrypted storage browser).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

/**
 * The screen that compacts the encrypted storage (frees the space of
 * deleted files). Opened from the menu of the storage browser.
 * <p>
 * The work is done by VfsCompactor on its own thread; this screen only
 * shows the numbers, starts it, and reads its progress every
 * POLL_INTERVAL_MS. So turning the phone or leaving the screen does not
 * disturb the compact: when the screen comes back it shows the progress
 * or the result again.
 * <p>
 * Screens (the "mode"):
 * <ul>
 * <li>MODE_START: the numbers and the "Compact" button</li>
 * <li>MODE_RUNNING: the list of steps</li>
 * <li>MODE_DONE: it worked, with the sizes before and after</li>
 * <li>MODE_NO_SPACE: it did not start, the phone has too little free space</li>
 * <li>MODE_FAILED: it did not work (nothing was changed)</li>
 * </ul>
 */
public class VfsCompactActivity extends AppCompatActivity
{
    private static final String TAG = "trifa.VfsCompactAct";

    private static final int MODE_START = 1;
    private static final int MODE_RUNNING = 2;
    private static final int MODE_DONE = 3;
    private static final int MODE_NO_SPACE = 4;
    private static final int MODE_FAILED = 5;

    /** How often the progress is read while it runs. */
    private static final long POLL_INTERVAL_MS = 300;
    private static final long MS_PER_SECOND = 1000;
    /** Shown while a number is still being read, and if it could not be read. */
    private static final String VALUE_LOADING = "...";
    private static final String VALUE_UNKNOWN = "?";

    private int mode = 0;

    private ImageView icon;
    private TextView title;
    private TextView text;
    private View rows;
    private View row_1;
    private View row_2;
    private View row_3;
    private View row_4;
    private TextView note;
    private View progress;
    private View step_space;
    private View step_pause;
    private View step_rewrite;
    private View rewrite_bar;
    private View step_shrink;
    private View step_resume;
    private TextView elapsed;
    private Button button_primary;
    private Button button_secondary;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean polling = false;

    private final Runnable poll = new Runnable()
    {
        @Override
        public void run()
        {
            if (!polling)
            {
                return;
            }
            check_compactor();
            if (polling)
            {
                handler.postDelayed(this, POLL_INTERVAL_MS);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        try
        {
            setContentView(R.layout.activity_vfs_compact);
            find_views();
            setup_buttons();
            choose_screen();
        }
        catch (Exception e)
        {
            e.printStackTrace();
            finish();
        }
    }

    @Override
    protected void onResume()
    {
        super.onResume();
        if (mode == MODE_RUNNING)
        {
            start_polling();
        }
    }

    @Override
    protected void onPause()
    {
        stop_polling();
        super.onPause();
    }

    @Override
    public void onBackPressed()
    {
        if (mode == MODE_RUNNING)
        {
            // a compact can not be stopped halfway: stay on this screen
            return;
        }
        if ((mode == MODE_DONE) || (mode == MODE_NO_SPACE) || (mode == MODE_FAILED))
        {
            leave_after_result();
            return;
        }
        super.onBackPressed();
    }

    // ---------------- which screen ----------------

    /** The screen that fits what the compactor does now. */
    private void choose_screen()
    {
        final VfsCompactor.Status s = VfsCompactor.get_status();
        if (VfsCompactor.is_running())
        {
            show_running(s);
            start_polling();
        }
        else if (is_result(s.state))
        {
            show_result(s);
        }
        else
        {
            show_start();
        }
    }

    private static boolean is_result(int state)
    {
        return (state == VfsCompactor.STATE_DONE) || (state == VfsCompactor.STATE_NO_SPACE) ||
               (state == VfsCompactor.STATE_FAILED);
    }

    // ---------------- the start screen ----------------

    private void show_start()
    {
        Log.i(TAG, "screen:START");
        mode = MODE_START;
        keep_screen_on(false);
        set_icon(R.drawable.vfs_ic_compress);
        title.setText(R.string.vfs_compact_screen_title);
        text.setText(R.string.vfs_compact_intro);
        text.setVisibility(View.VISIBLE);

        rows.setVisibility(View.VISIBLE);
        set_row(row_1, R.string.vfs_compact_row_storage, VALUE_LOADING, R.color.chat_text);
        set_row(row_2, R.string.vfs_compact_row_can_free, VALUE_LOADING, R.color.chat_accent_text);
        set_row(row_3, R.string.vfs_compact_row_needed, VALUE_LOADING, R.color.chat_text);
        set_row(row_4, R.string.vfs_compact_row_free, VALUE_LOADING, R.color.chat_text);

        note.setText(R.string.vfs_compact_start_note);
        note.setVisibility(View.VISIBLE);
        progress.setVisibility(View.GONE);

        button_primary.setText(R.string.vfs_compact_start);
        button_primary.setVisibility(View.VISIBLE);
        button_secondary.setText(R.string.vfs_cancel);
        button_secondary.setVisibility(View.VISIBLE);

        load_space_info();
    }

    /** Reads the numbers on a background thread (it runs SQL), then shows them. */
    private void load_space_info()
    {
        final Context app_context = getApplicationContext();
        final Thread t = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                VfsCompactor.SpaceInfo info = null;
                try
                {
                    info = VfsCompactor.read_space_info(app_context, "start_screen");
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
                final VfsCompactor.SpaceInfo info_final = info;
                handler.post(new Runnable()
                {
                    @Override
                    public void run()
                    {
                        show_space_info(info_final);
                    }
                });
            }
        });
        t.setName("vfs-compact-info");
        t.start();
    }

    private void show_space_info(VfsCompactor.SpaceInfo info)
    {
        try
        {
            if (isFinishing() || (mode != MODE_START))
            {
                // the screen has changed meanwhile: the numbers are not needed anymore
                return;
            }
            if (info == null)
            {
                info = new VfsCompactor.SpaceInfo();
            }
            Log.i(TAG, "screen:START numbers: storage=" + info.container_bytes + " can_free=" + info.freeable_bytes +
                       " needed=" + info.needed_bytes + " free=" + info.free_bytes);
            set_row_value(row_1, size_text(info.container_bytes), R.color.chat_text);
            set_row_value(row_2, size_text(info.freeable_bytes), R.color.chat_accent_text);
            set_row_value(row_3, size_text(info.needed_bytes), R.color.chat_text);
            // red if there is not enough free space (the compact would not start)
            set_row_value(row_4, size_text(info.free_bytes),
                          info.is_enough_space() ? R.color.chat_text : R.color.pw_error_text);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---------------- the progress screen ----------------

    private void show_running(VfsCompactor.Status s)
    {
        Log.i(TAG, "screen:RUNNING step=" + s.step);
        mode = MODE_RUNNING;
        keep_screen_on(true);
        set_icon(R.drawable.pw_ic_autorenew);
        title.setText(R.string.vfs_compact_running_title);
        text.setVisibility(View.GONE);
        rows.setVisibility(View.GONE);
        note.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        button_primary.setVisibility(View.GONE);
        button_secondary.setVisibility(View.GONE);
        update_progress(s);
    }

    private void update_progress(VfsCompactor.Status s)
    {
        set_step(step_space, getString(R.string.vfs_compact_step_space), VfsCompactor.STEP_CHECK_SPACE, s.step);
        set_step(step_pause, getString(R.string.vfs_compact_step_pause), VfsCompactor.STEP_PAUSE_TOX, s.step);
        String rewrite_name = getString(R.string.vfs_compact_step_rewrite);
        if (s.kept_bytes > 0L)
        {
            rewrite_name = rewrite_name + " (" + VfsFormat.format_size(s.kept_bytes) + ")";
        }
        set_step(step_rewrite, rewrite_name, VfsCompactor.STEP_REWRITE, s.step);
        set_step(step_shrink, getString(R.string.vfs_compact_step_shrink), VfsCompactor.STEP_SHRINK_LOG, s.step);
        set_step(step_resume, getString(R.string.vfs_compact_step_resume), VfsCompactor.STEP_RESUME_TOX, s.step);
        // SQLite tells no progress while it rewrites: only a moving bar during that step
        rewrite_bar.setVisibility((s.step == VfsCompactor.STEP_REWRITE) ? View.VISIBLE : View.GONE);

        long seconds = 0L;
        if (s.started_ms > 0L)
        {
            seconds = Math.max(0L, (System.currentTimeMillis() - s.started_ms) / MS_PER_SECOND);
        }
        elapsed.setText(getString(R.string.pw_change_running_for) + ": " + DateUtils.formatElapsedTime(seconds));
    }

    /** One row of the step list: done, running now, or still waiting. Same look as the password change. */
    private void set_step(View row, String name, int this_step, int current_step)
    {
        final ImageView step_icon = row.findViewById(R.id.pw_step_icon);
        final TextView step_text = row.findViewById(R.id.pw_step_text);
        step_text.setText(name);
        int drawable = R.drawable.chat_ic_select_off;
        int color = R.color.chat_metadata;
        if (current_step > this_step)
        {
            drawable = R.drawable.pw_ic_check_circle;
            color = R.color.chat_accent;
        }
        else if (current_step == this_step)
        {
            drawable = R.drawable.pw_ic_autorenew;
            color = R.color.chat_accent;
        }
        step_icon.setImageResource(drawable);
        ImageViewCompat.setImageTintList(step_icon, ContextCompat.getColorStateList(this, color));
    }

    // ---------------- the result screens ----------------

    private void show_result(VfsCompactor.Status s)
    {
        Log.i(TAG, "screen:RESULT state=" + s.state + " before=" + s.bytes_before + " after=" + s.bytes_after +
                   " freed_shown=" + Math.max(0L, s.bytes_before - s.bytes_after) + " ms=" +
                   (s.finished_ms - s.started_ms) + " needed=" + s.space_needed_bytes + " free=" + s.space_free_bytes);
        keep_screen_on(false);
        text.setVisibility(View.VISIBLE);
        progress.setVisibility(View.GONE);
        note.setVisibility(View.GONE);
        button_primary.setVisibility(View.VISIBLE);
        button_secondary.setVisibility(View.GONE);

        if (s.state == VfsCompactor.STATE_DONE)
        {
            mode = MODE_DONE;
            set_icon(R.drawable.pw_ic_check_circle);
            title.setText(R.string.vfs_compact_done_title);
            text.setText(R.string.vfs_compact_done_text);
            rows.setVisibility(View.VISIBLE);
            set_row(row_1, R.string.vfs_compact_row_before, size_text(s.bytes_before), R.color.chat_text);
            set_row(row_2, R.string.vfs_compact_row_after, size_text(s.bytes_after), R.color.chat_text);
            set_row(row_3, R.string.vfs_compact_row_freed, size_text(Math.max(0L, s.bytes_before - s.bytes_after)),
                    R.color.chat_accent_text);
            long seconds = 0L;
            if ((s.started_ms > 0L) && (s.finished_ms >= s.started_ms))
            {
                seconds = (s.finished_ms - s.started_ms) / MS_PER_SECOND;
            }
            set_row(row_4, R.string.vfs_compact_row_took, DateUtils.formatElapsedTime(seconds), R.color.chat_text);
            button_primary.setText(R.string.vfs_compact_done_button);
        }
        else if (s.state == VfsCompactor.STATE_NO_SPACE)
        {
            mode = MODE_NO_SPACE;
            set_icon(R.drawable.pw_ic_warning);
            title.setText(R.string.vfs_compact_failed_title);
            text.setText(R.string.vfs_compact_no_space_text);
            rows.setVisibility(View.VISIBLE);
            set_row(row_1, R.string.vfs_compact_row_needed, size_text(s.space_needed_bytes), R.color.chat_text);
            set_row(row_2, R.string.vfs_compact_row_free, size_text(s.space_free_bytes), R.color.pw_error_text);
            row_3.setVisibility(View.GONE);
            row_4.setVisibility(View.GONE);
            button_primary.setText(R.string.vfs_ok);
        }
        else
        {
            mode = MODE_FAILED;
            set_icon(R.drawable.pw_ic_warning);
            title.setText(R.string.vfs_compact_failed_title);
            text.setText(R.string.vfs_compact_failed_message);
            rows.setVisibility(View.GONE);
            button_primary.setText(R.string.vfs_compact_try_again);
            button_secondary.setText(R.string.vfs_cancel);
            button_secondary.setVisibility(View.VISIBLE);
        }
    }

    /** Leave a result screen: forget the result, tell the browser to scan again if it worked. */
    private void leave_after_result()
    {
        if (mode == MODE_DONE)
        {
            setResult(RESULT_OK);
        }
        VfsCompactor.reset();
        finish();
    }

    // ---------------- buttons ----------------

    private void setup_buttons()
    {
        button_primary.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    on_primary_button();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
        button_secondary.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    on_secondary_button();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
    }

    private void on_primary_button()
    {
        if (mode == MODE_START)
        {
            start_compact();
        }
        else if (mode == MODE_FAILED)
        {
            // try again: back to the start screen, with fresh numbers
            VfsCompactor.reset();
            show_start();
        }
        else if ((mode == MODE_DONE) || (mode == MODE_NO_SPACE))
        {
            leave_after_result();
        }
    }

    private void on_secondary_button()
    {
        if (mode == MODE_FAILED)
        {
            leave_after_result();
        }
        else if (mode == MODE_START)
        {
            finish();
        }
    }

    private void start_compact()
    {
        if (VfsCompactor.is_running() || VfsCompactor.is_tox_thread_halted_by_someone_else())
        {
            // another job (for example an export) has stopped tox: do not start now
            Log.i(TAG, "start_compact:busy, not started");
            Toast.makeText(this, R.string.vfs_compact_busy, Toast.LENGTH_LONG).show();
            return;
        }
        VfsCompactor.reset();
        if (!VfsCompactor.start(this))
        {
            Toast.makeText(this, R.string.vfs_compact_busy, Toast.LENGTH_LONG).show();
            return;
        }
        Log.i(TAG, "start_compact:started");
        show_running(VfsCompactor.get_status());
        start_polling();
    }

    // ---------------- polling ----------------

    private void start_polling()
    {
        if (polling)
        {
            return;
        }
        polling = true;
        handler.post(poll);
    }

    private void stop_polling()
    {
        polling = false;
        handler.removeCallbacks(poll);
    }

    /** Reads the progress; when the compact has ended, shows the result once. */
    private void check_compactor()
    {
        try
        {
            final VfsCompactor.Status s = VfsCompactor.get_status();
            if (VfsCompactor.is_running())
            {
                if (mode != MODE_RUNNING)
                {
                    show_running(s);
                }
                update_progress(s);
                return;
            }
            stop_polling();
            if (is_result(s.state))
            {
                show_result(s);
            }
            else
            {
                show_start();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---------------- small helpers ----------------

    private void find_views()
    {
        icon = findViewById(R.id.vfs_compact_icon);
        title = findViewById(R.id.vfs_compact_title);
        text = findViewById(R.id.vfs_compact_text);
        rows = findViewById(R.id.vfs_compact_rows);
        row_1 = findViewById(R.id.vfs_compact_row_1);
        row_2 = findViewById(R.id.vfs_compact_row_2);
        row_3 = findViewById(R.id.vfs_compact_row_3);
        row_4 = findViewById(R.id.vfs_compact_row_4);
        note = findViewById(R.id.vfs_compact_note);
        progress = findViewById(R.id.vfs_compact_progress);
        step_space = findViewById(R.id.vfs_compact_step_space);
        step_pause = findViewById(R.id.vfs_compact_step_pause);
        step_rewrite = findViewById(R.id.vfs_compact_step_rewrite);
        rewrite_bar = findViewById(R.id.vfs_compact_rewrite_bar);
        step_shrink = findViewById(R.id.vfs_compact_step_shrink);
        step_resume = findViewById(R.id.vfs_compact_step_resume);
        elapsed = findViewById(R.id.vfs_compact_elapsed);
        button_primary = findViewById(R.id.vfs_compact_button_primary);
        button_secondary = findViewById(R.id.vfs_compact_button_secondary);
    }

    private void set_icon(int drawable)
    {
        icon.setImageResource(drawable);
    }

    /** One row of numbers: shows it and sets name and value. */
    private void set_row(View row, int label_string, String value, int value_color)
    {
        row.setVisibility(View.VISIBLE);
        final TextView label = row.findViewById(R.id.vfs_compact_row_label);
        label.setText(label_string);
        set_row_value(row, value, value_color);
    }

    private void set_row_value(View row, String value, int value_color)
    {
        final TextView value_view = row.findViewById(R.id.vfs_compact_row_value);
        value_view.setText(value);
        value_view.setTextColor(ContextCompat.getColor(this, value_color));
    }

    /** A size like "3.5 GB", or "?" if it is not known (below 0). */
    private static String size_text(long bytes)
    {
        if (bytes < 0L)
        {
            return VALUE_UNKNOWN;
        }
        return VfsFormat.format_size(bytes);
    }

    /** Keep the screen on only while the compact runs. */
    private void keep_screen_on(boolean on)
    {
        if (on)
        {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        else
        {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }
}
