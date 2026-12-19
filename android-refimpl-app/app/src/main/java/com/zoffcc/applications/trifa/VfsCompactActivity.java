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
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.textfield.TextInputLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

/**
 * The screen that compacts the encrypted storage (frees the space of
 * deleted files). It is used twice:
 * <ol>
 * <li>In the running app (opened from the storage browser menu): it shows
 * the numbers, and "Restart and compact" stores a request and restarts
 * the app. While the app runs, the storage file can not get smaller:
 * every thread keeps its own connection to the storage open.</li>
 * <li>At the next app start (opened by StartMainActivityWrapper with
 * EXTRA_AT_START, before anything has opened the storage): the phone's
 * screen lock, then the password (only in password mode), then the
 * compact, then the result. "Start TRIfA" goes on into the app.</li>
 * </ol>
 * The work is done by VfsCompactor on its own thread; this screen only
 * starts it and reads its progress every POLL_INTERVAL_MS.
 * <p>
 * Screens (the "mode"):
 * <ul>
 * <li>MODE_START: the numbers and "Restart and compact" (running app)</li>
 * <li>MODE_WAIT_LOCK: the phone's screen lock check is open</li>
 * <li>MODE_PASSWORD: the password, before the compact (password mode only)</li>
 * <li>MODE_RUNNING: the list of steps</li>
 * <li>MODE_DONE: it worked, with the sizes before and after</li>
 * <li>MODE_NO_SPACE: it did not start, the phone has too little free space</li>
 * <li>MODE_FAILED: it did not work (nothing was changed)</li>
 * </ul>
 */
public class VfsCompactActivity extends AppCompatActivity
{
    private static final String TAG = "trifa.VfsCompactAct";

    /** Set by StartMainActivityWrapper: this is the app start with a compact request. */
    static final String EXTRA_AT_START = "vfs_compact_at_start";

    private static final int MODE_START = 1;
    private static final int MODE_WAIT_LOCK = 2;
    private static final int MODE_PASSWORD = 3;
    private static final int MODE_RUNNING = 4;
    private static final int MODE_DONE = 5;
    private static final int MODE_NO_SPACE = 6;
    private static final int MODE_FAILED = 7;

    /** Request code of the phone's screen lock check (the password change uses 4576). */
    private static final int REQUEST_CODE_DEVICE_LOCK = 4577;
    /** Saved over a recreation of this screen (for example when the phone turns). */
    private static final String STATE_LOCK_CONFIRMED = "vfs_compact_lock_confirmed";
    private static final String STATE_LOCK_CHECK_OPEN = "vfs_compact_lock_check_open";

    /** How often the progress is read while it runs. */
    private static final long POLL_INTERVAL_MS = 300;
    private static final long MS_PER_SECOND = 1000;
    // the rewrite bar counts in tenths of a percent (android:max="1000" in the layout)
    private static final int REWRITE_BAR_MAX = 1000;
    // the bar and the percent stop here while the rewrite still runs: SQLite
    // then still copies the data back, so never show "100 %" too early
    private static final int REWRITE_BAR_LIMIT = 990;
    private static final int REWRITE_PERCENT_LIMIT = 99;
    // the result shows the info about the SQLite / SQLCipher 2 GB limit only if
    // the file is still this much bigger than the data that is kept in it
    private static final long NOT_SHRUNK_MARGIN_BYTES = 64L * 1024L * 1024L;
    private static final long PERCENT = 100L;
    private static final String PERCENT_SIGN = " %";
    private static final String AMOUNT_SEPARATOR = " / ~";
    /** Shown while a number is still being read, and if it could not be read. */
    private static final String VALUE_LOADING = "...";
    private static final String VALUE_UNKNOWN = "?";

    private int mode = 0;
    /** True if this is the app start with a compact request (not the running app). */
    private boolean at_start = false;
    private boolean device_lock_confirmed = false;
    private boolean device_lock_check_open = false;
    /**
     * The storage key of this compact. Only in memory, never saved or logged.
     * After the compact it opens the app without asking for the password again.
     */
    private String db_key = null;

    private ImageView icon;
    private TextView title;
    private TextView text;
    private TextInputLayout password_layout;
    private EditText password_field;
    private View rows;
    private View row_1;
    private View row_2;
    private View row_3;
    private View row_4;
    private TextView note;
    private View info_box;
    private View progress;
    private View step_open;
    private View step_space;
    private View step_rewrite;
    private ProgressBar rewrite_bar;
    private View rewrite_numbers;
    private TextView rewrite_amount;
    private TextView rewrite_percent;
    // the most of the write ahead log seen in this run: the bar never goes back
    private long rewrite_bytes_seen = 0L;
    private View step_shrink;
    private View step_close;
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
            at_start = getIntent().getBooleanExtra(EXTRA_AT_START, false);
            if ((!at_start) && PasswordChangeRestart.continue_restart_now(this))
            {
                // shown again by Android after a restart: the start screen is opened now
                return;
            }
            if (at_start)
            {
                // a password is typed here: no screenshots, not in the list of recent apps
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            }
            if (savedInstanceState != null)
            {
                device_lock_confirmed = savedInstanceState.getBoolean(STATE_LOCK_CONFIRMED, false);
                device_lock_check_open = savedInstanceState.getBoolean(STATE_LOCK_CHECK_OPEN, false);
            }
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
    protected void onSaveInstanceState(Bundle out_state)
    {
        super.onSaveInstanceState(out_state);
        out_state.putBoolean(STATE_LOCK_CONFIRMED, device_lock_confirmed);
        out_state.putBoolean(STATE_LOCK_CHECK_OPEN, device_lock_check_open);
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
        if ((mode == MODE_RUNNING) || (mode == MODE_WAIT_LOCK))
        {
            // a compact can not be stopped halfway: stay on this screen
            return;
        }
        if (mode == MODE_PASSWORD)
        {
            skip_and_start_normally();
            return;
        }
        if ((mode == MODE_DONE) || (mode == MODE_NO_SPACE) || (mode == MODE_FAILED))
        {
            open_app();
            return;
        }
        super.onBackPressed();
    }

    // ---------------- which screen ----------------

    /** The screen that fits what is going on now. */
    private void choose_screen()
    {
        final VfsCompactor.Status s = VfsCompactor.get_status();
        if (VfsCompactor.is_running())
        {
            show_running(s);
            start_polling();
            return;
        }
        if (is_result(s.state))
        {
            show_result(s);
            return;
        }
        if (!at_start)
        {
            show_start();
            return;
        }
        // the app start with a compact request
        if (!VfsCompactor.is_request_pending(this))
        {
            Log.i(TAG, "choose_screen:no request (any more), start normally");
            start_app_normally();
            return;
        }
        if ((!device_lock_confirmed) && ask_for_device_lock())
        {
            // the phone's screen lock check is open: onActivityResult() goes on
            return;
        }
        after_device_lock();
    }

    private static boolean is_result(int state)
    {
        return (state == VfsCompactor.STATE_DONE) || (state == VfsCompactor.STATE_NO_SPACE) ||
               (state == VfsCompactor.STATE_FAILED);
    }

    // ---------------- the phone's screen lock ----------------

    /**
     * The compact starts only after the phone's own screen lock (PIN, pattern,
     * password, fingerprint) was confirmed, the same way as the password change.
     * Returns true if the check was opened (then wait for onActivityResult()),
     * false if the phone has no screen lock: then there is nothing to check.
     */
    private boolean ask_for_device_lock()
    {
        if (device_lock_check_open)
        {
            // already open (this screen was recreated meanwhile): wait for its answer
            mode = MODE_WAIT_LOCK;
            return true;
        }
        final int result = DeviceLockCheck.open(this, REQUEST_CODE_DEVICE_LOCK,
                                                getString(R.string.vfs_compact_screen_title),
                                                getString(R.string.vfs_compact_confirm_lock));
        if (result == DeviceLockCheck.RESULT_NO_LOCK)
        {
            device_lock_confirmed = true;
            return false;
        }
        if (result == DeviceLockCheck.RESULT_CHECK_OPENED)
        {
            device_lock_check_open = true;
            mode = MODE_WAIT_LOCK;
            show_waiting_for_lock();
            return true;
        }
        // a lock is set but could not be checked: never skip the check, no compact
        Log.i(TAG, "ask_for_device_lock:the lock could not be checked, no compact");
        VfsCompactor.clear_request(this);
        Toast.makeText(this, R.string.lock_check_failed, Toast.LENGTH_LONG).show();
        start_app_normally();
        return true;
    }

    @Override
    protected void onActivityResult(int request_code, int result_code, Intent data)
    {
        super.onActivityResult(request_code, result_code, data);
        if (request_code != REQUEST_CODE_DEVICE_LOCK)
        {
            return;
        }
        device_lock_check_open = false;
        try
        {
            if (result_code == RESULT_OK)
            {
                device_lock_confirmed = true;
                after_device_lock();
            }
            else
            {
                // not confirmed (or cancelled): no compact, start the app as usual
                Log.i(TAG, "onActivityResult:screen lock not confirmed, no compact");
                skip_and_start_normally();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            skip_and_start_normally();
        }
    }

    /** Behind the phone's screen lock check: only the icon and the title. */
    private void show_waiting_for_lock()
    {
        set_icon(R.drawable.vfs_ic_compress);
        title.setText(R.string.vfs_compact_screen_title);
        text.setVisibility(View.GONE);
        password_layout.setVisibility(View.GONE);
        rows.setVisibility(View.GONE);
        note.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        button_primary.setVisibility(View.GONE);
        button_secondary.setVisibility(View.GONE);
    }

    /** The screen lock is confirmed (or there is none): password, or start right away. */
    private void after_device_lock()
    {
        if (PasswordChangeState.is_password_mode(this))
        {
            show_password(null);
            return;
        }
        // "skip" mode: the key is the random key in the preferences
        final String key = PasswordChangeState.get_pref(this, PasswordChangeState.PREF_DB_KEY);
        start_compact(key);
    }

    // ---------------- the start screen (running app) ----------------

    private void show_start()
    {
        Log.i(TAG, "screen:START");
        mode = MODE_START;
        keep_screen_on(false);
        set_icon(R.drawable.vfs_ic_compress);
        title.setText(R.string.vfs_compact_screen_title);
        text.setText(R.string.vfs_compact_intro);
        text.setVisibility(View.VISIBLE);
        password_layout.setVisibility(View.GONE);

        rows.setVisibility(View.VISIBLE);
        set_row(row_1, R.string.vfs_compact_row_storage, VALUE_LOADING, R.color.chat_text);
        set_row(row_2, R.string.vfs_compact_row_can_free, VALUE_LOADING, R.color.chat_accent_text);
        set_row(row_3, R.string.vfs_compact_row_needed, VALUE_LOADING, R.color.chat_text);
        set_row(row_4, R.string.vfs_compact_row_free, VALUE_LOADING, R.color.chat_text);

        note.setText(R.string.vfs_compact_restart_note);
        note.setVisibility(View.VISIBLE);
        progress.setVisibility(View.GONE);

        button_primary.setText(R.string.vfs_compact_restart_button);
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
            // what can be freed: the free pages inside, plus the part of the file after
            // the end of the data (that part is only cut off by the compact at the start)
            long can_free = -1L;
            if ((info.container_bytes >= 0L) && (info.kept_bytes >= 0L))
            {
                can_free = Math.max(0L, info.container_bytes - info.kept_bytes);
            }
            Log.i(TAG, "screen:START numbers: storage=" + info.container_bytes + " can_free=" + can_free +
                       " needed=" + info.needed_bytes + " free=" + info.free_bytes);
            set_row_value(row_1, size_text(info.container_bytes), R.color.chat_text);
            set_row_value(row_2, size_text(can_free), R.color.chat_accent_text);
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

    /** "Restart and compact": store the request, then close everything and restart. */
    private void restart_and_compact()
    {
        if (VfsCompactor.is_tox_thread_halted_by_someone_else())
        {
            // another job (for example an export) has stopped tox: do not restart now
            Log.i(TAG, "restart_and_compact:busy, no restart");
            Toast.makeText(this, R.string.vfs_compact_busy, Toast.LENGTH_LONG).show();
            return;
        }
        try
        {
            VfsCompactor.set_request(this);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Toast.makeText(this, R.string.vfs_compact_failed_message, Toast.LENGTH_LONG).show();
            return;
        }
        Log.i(TAG, "restart_and_compact:request stored, restarting");
        button_primary.setEnabled(false);
        button_secondary.setEnabled(false);
        PasswordChangeRestart.close_and_restart(this);
    }

    // ---------------- the password (app start, password mode) ----------------

    private void show_password(String error_text)
    {
        Log.i(TAG, "screen:PASSWORD error=" + (error_text != null));
        mode = MODE_PASSWORD;
        keep_screen_on(false);
        set_icon(R.drawable.vfs_ic_compress);
        title.setText(R.string.vfs_compact_screen_title);
        text.setText(R.string.vfs_compact_password_text);
        text.setVisibility(View.VISIBLE);
        password_layout.setVisibility(View.VISIBLE);
        password_layout.setError(error_text);
        rows.setVisibility(View.GONE);
        note.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        button_primary.setText(R.string.vfs_compact_now);
        button_primary.setVisibility(View.VISIBLE);
        button_secondary.setText(R.string.vfs_compact_skip_start);
        button_secondary.setVisibility(View.VISIBLE);
    }

    /** "Compact now" with the typed password. The field is emptied right away. */
    private void compact_with_typed_password()
    {
        final String password = password_field.getText().toString();
        password_field.setText("");
        if (!PasswordKeys.is_password_long_enough(password))
        {
            show_password(getString(R.string.pw_change_wrong_password));
            return;
        }
        String key = null;
        try
        {
            key = PasswordKeys.db_key_from_password(password);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        if (key == null)
        {
            show_password(getString(R.string.pw_change_wrong_password));
            return;
        }
        start_compact(key);
    }

    // ---------------- the progress screen ----------------

    /** Starts the compact with this storage key (app start only). */
    private void start_compact(String key)
    {
        if ((key == null) || (key.length() == 0))
        {
            Log.i(TAG, "start_compact:no key, start normally");
            skip_and_start_normally();
            return;
        }
        db_key = key;
        rewrite_bytes_seen = 0L;
        VfsCompactor.reset();
        if (!VfsCompactor.start(this, key))
        {
            Log.i(TAG, "start_compact:a compact runs already");
        }
        show_running(VfsCompactor.get_status());
        start_polling();
    }

    private void show_running(VfsCompactor.Status s)
    {
        Log.i(TAG, "screen:RUNNING step=" + s.step);
        mode = MODE_RUNNING;
        keep_screen_on(true);
        set_icon(R.drawable.pw_ic_autorenew);
        title.setText(R.string.vfs_compact_running_title);
        text.setVisibility(View.GONE);
        password_layout.setVisibility(View.GONE);
        rows.setVisibility(View.GONE);
        note.setVisibility(View.GONE);
        info_box.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        button_primary.setVisibility(View.GONE);
        button_secondary.setVisibility(View.GONE);
        update_progress(s);
    }

    private void update_progress(VfsCompactor.Status s)
    {
        set_step(step_open, getString(R.string.vfs_compact_step_open), VfsCompactor.STEP_OPEN, s.step);
        set_step(step_space, getString(R.string.vfs_compact_step_space), VfsCompactor.STEP_CHECK_SPACE, s.step);
        String rewrite_name = getString(R.string.vfs_compact_step_rewrite);
        if (s.kept_bytes > 0L)
        {
            rewrite_name = rewrite_name + " (" + VfsFormat.format_size(s.kept_bytes) + ")";
        }
        set_step(step_rewrite, rewrite_name, VfsCompactor.STEP_REWRITE, s.step);
        set_step(step_shrink, getString(R.string.vfs_compact_step_shrink_file), VfsCompactor.STEP_SHRINK, s.step);
        set_step(step_close, getString(R.string.vfs_compact_step_close), VfsCompactor.STEP_CLOSE, s.step);
        update_rewrite_bar(s);

        long seconds = 0L;
        if (s.started_ms > 0L)
        {
            seconds = Math.max(0L, (System.currentTimeMillis() - s.started_ms) / MS_PER_SECOND);
        }
        elapsed.setText(getString(R.string.pw_change_running_for) + ": " + DateUtils.formatElapsedTime(seconds));
    }

    /**
     * The bar under "Rewrite storage". VACUUM writes every kept page once into
     * the write ahead log, so its size against the expected end size is the
     * progress. Before the log starts to grow (SQLite builds its temp copy
     * first, which can not be measured) the bar just moves. Never throws.
     */
    private void update_rewrite_bar(VfsCompactor.Status s)
    {
        try
        {
            if (s.step < VfsCompactor.STEP_REWRITE)
            {
                rewrite_bar.setVisibility(View.GONE);
                rewrite_numbers.setVisibility(View.GONE);
                return;
            }
            rewrite_bar.setVisibility(View.VISIBLE);
            if (s.step > VfsCompactor.STEP_REWRITE)
            {
                // the rewrite is done (now "Shrink storage file" and after): a full bar
                show_rewrite_done(s);
                return;
            }

            final long expected_bytes = VfsCompactor.expected_wal_bytes(s);
            if (expected_bytes <= 0L)
            {
                // the size of the kept data is not known yet: no numbers
                set_rewrite_bar_moving(true);
                rewrite_numbers.setVisibility(View.GONE);
                return;
            }
            // the log is emptied at the very end of the step: keep the most seen
            rewrite_bytes_seen = Math.max(rewrite_bytes_seen, VfsCompactor.wal_file_bytes(this));
            rewrite_numbers.setVisibility(View.VISIBLE);
            rewrite_amount.setText(VfsFormat.format_size(rewrite_bytes_seen) + AMOUNT_SEPARATOR +
                                   VfsFormat.format_size(expected_bytes));
            if (rewrite_bytes_seen <= 0L)
            {
                // still building the temp copy: nothing to measure yet
                set_rewrite_bar_moving(true);
                rewrite_percent.setText("");
                return;
            }
            set_rewrite_bar_moving(false);
            final long bar_value = Math.min((long) REWRITE_BAR_LIMIT,
                                            (rewrite_bytes_seen * REWRITE_BAR_MAX) / expected_bytes);
            rewrite_bar.setProgress((int) bar_value);
            final long percent = Math.min((long) REWRITE_PERCENT_LIMIT, (rewrite_bytes_seen * PERCENT) / expected_bytes);
            rewrite_percent.setText(percent + PERCENT_SIGN);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The rewrite step is finished: the bar is full and shows "100 %". */
    private void show_rewrite_done(VfsCompactor.Status s)
    {
        set_rewrite_bar_moving(false);
        rewrite_bar.setProgress(REWRITE_BAR_MAX);
        final long expected_bytes = VfsCompactor.expected_wal_bytes(s);
        if (expected_bytes <= 0L)
        {
            rewrite_numbers.setVisibility(View.GONE);
            return;
        }
        rewrite_numbers.setVisibility(View.VISIBLE);
        // the real written size if it was seen, else the expected size
        final long done_bytes = (rewrite_bytes_seen > 0L) ? rewrite_bytes_seen : expected_bytes;
        rewrite_amount.setText(VfsFormat.format_size(done_bytes) + AMOUNT_SEPARATOR +
                               VfsFormat.format_size(expected_bytes));
        rewrite_percent.setText(PERCENT + PERCENT_SIGN);
    }

    /** Switches the bar between "moving" and "shows the progress", only if it changes. */
    private void set_rewrite_bar_moving(boolean moving)
    {
        if (rewrite_bar.isIndeterminate() != moving)
        {
            rewrite_bar.setIndeterminate(moving);
        }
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
        password_layout.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        note.setVisibility(View.GONE);
        info_box.setVisibility(View.GONE);
        button_primary.setText(R.string.vfs_compact_start_trifa);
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
            if (is_file_still_too_big(s))
            {
                info_box.setVisibility(View.VISIBLE);
            }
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
        }
        else
        {
            mode = MODE_FAILED;
            set_icon(R.drawable.pw_ic_warning);
            title.setText(R.string.vfs_compact_failed_title);
            text.setText(R.string.vfs_compact_failed_message);
            rows.setVisibility(View.GONE);
            if (db_key != null)
            {
                // the key is still known: the compact can run once more right here
                button_secondary.setText(R.string.vfs_compact_try_again);
                button_secondary.setVisibility(View.VISIBLE);
            }
        }
    }

    /**
     * True if the storage file is still much bigger than the data kept in it.
     * On Android, SQLite / SQLCipher never makes a file over 2 GB shorter, so
     * the free space stays inside the file (it is used again for new files).
     */
    private static boolean is_file_still_too_big(VfsCompactor.Status s)
    {
        if ((s.kept_bytes <= 0L) || (s.bytes_after <= 0L))
        {
            return false;
        }
        final boolean too_big = (s.bytes_after > (s.kept_bytes + NOT_SHRUNK_MARGIN_BYTES));
        Log.i(TAG, "is_file_still_too_big:" + too_big + " after=" + s.bytes_after + " kept=" + s.kept_bytes);
        return too_big;
    }

    // ---------------- going on into the app ----------------

    /**
     * After the compact (or a result): open the app. In password mode the key
     * of this compact is handed to MainActivity, the same way as the password
     * change does, so the password is not asked again. Without a key: the
     * normal start (which asks for the password).
     */
    private void open_app()
    {
        VfsCompactor.reset();
        if (!at_start)
        {
            finish();
            return;
        }
        if ((db_key == null) || (!PasswordChangeState.is_password_mode(this)))
        {
            db_key = null;
            start_app_normally();
            return;
        }
        TRIFAGlobals.PREF__DB_secrect_key__user_hash = db_key;
        db_key = null;
        try
        {
            final Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        finish();
    }

    /** No compact now: forget the request and start the app as usual. */
    private void skip_and_start_normally()
    {
        Log.i(TAG, "skip_and_start_normally");
        VfsCompactor.clear_request(this);
        db_key = null;
        start_app_normally();
    }

    /** The normal start (StartMainActivityWrapper: password screen or main screen). */
    private void start_app_normally()
    {
        try
        {
            final Intent intent = new Intent(this, StartMainActivityWrapper.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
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
            restart_and_compact();
        }
        else if (mode == MODE_PASSWORD)
        {
            compact_with_typed_password();
        }
        else if ((mode == MODE_DONE) || (mode == MODE_NO_SPACE) || (mode == MODE_FAILED))
        {
            open_app();
        }
    }

    private void on_secondary_button()
    {
        if (mode == MODE_START)
        {
            finish();
        }
        else if (mode == MODE_PASSWORD)
        {
            skip_and_start_normally();
        }
        else if ((mode == MODE_FAILED) && (db_key != null))
        {
            // try again with the same key
            start_compact(db_key);
        }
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
            if (s.state == VfsCompactor.STATE_WRONG_KEY)
            {
                // nothing was changed, the request is still there: ask again
                db_key = null;
                VfsCompactor.reset();
                show_password(getString(R.string.pw_change_wrong_password));
            }
            else if (is_result(s.state))
            {
                show_result(s);
            }
            else
            {
                choose_screen();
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
        password_layout = findViewById(R.id.vfs_compact_password_layout);
        password_field = findViewById(R.id.vfs_compact_password);
        rows = findViewById(R.id.vfs_compact_rows);
        row_1 = findViewById(R.id.vfs_compact_row_1);
        row_2 = findViewById(R.id.vfs_compact_row_2);
        row_3 = findViewById(R.id.vfs_compact_row_3);
        row_4 = findViewById(R.id.vfs_compact_row_4);
        note = findViewById(R.id.vfs_compact_note);
        progress = findViewById(R.id.vfs_compact_progress);
        info_box = findViewById(R.id.vfs_compact_info);
        step_open = findViewById(R.id.vfs_compact_step_open);
        step_space = findViewById(R.id.vfs_compact_step_space);
        step_rewrite = findViewById(R.id.vfs_compact_step_rewrite);
        rewrite_bar = findViewById(R.id.vfs_compact_rewrite_bar);
        rewrite_numbers = findViewById(R.id.vfs_compact_rewrite_numbers);
        rewrite_amount = findViewById(R.id.vfs_compact_rewrite_amount);
        rewrite_percent = findViewById(R.id.vfs_compact_rewrite_percent);
        step_shrink = findViewById(R.id.vfs_compact_step_shrink);
        step_close = findViewById(R.id.vfs_compact_step_close);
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
