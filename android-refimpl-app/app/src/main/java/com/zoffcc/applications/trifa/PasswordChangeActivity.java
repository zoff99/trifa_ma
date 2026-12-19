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

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.textfield.TextInputLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import java.io.File;

/**
 * The screen that changes the password protection (set a password, remove
 * the password, or finish a change that was interrupted).
 * <p>
 * It is only opened by StartMainActivityWrapper, in a fresh process, before
 * anything is opened. The work is done by PasswordChangeWorker on its own
 * thread; this screen only collects the passwords and shows the progress.
 * <p>
 * Screens (the "mode"):
 * <ul>
 * <li>MODE_SET: set a password (new password twice)</li>
 * <li>MODE_REMOVE: remove the password (current password)</li>
 * <li>MODE_FINISH_NEW: finish a change to a password (new password)</li>
 * <li>MODE_FINISH_OLD: finish a change to a random key (old password)</li>
 * <li>MODE_PROGRESS: the work runs</li>
 * <li>MODE_MESSAGE: a message with one button</li>
 * </ul>
 */
public class PasswordChangeActivity extends AppCompatActivity
{
    private static final String TAG = "trifa.PwChangeActivity";

    private static final int MODE_SET = 1;
    private static final int MODE_REMOVE = 2;
    private static final int MODE_FINISH_NEW = 3;
    private static final int MODE_FINISH_OLD = 4;
    private static final int MODE_PROGRESS = 5;
    private static final int MODE_MESSAGE = 6;

    /** What the button of MODE_MESSAGE does. */
    private static final int MESSAGE_ACTION_GO_ON = 1;
    private static final int MESSAGE_ACTION_SHOW_SCREEN_AGAIN = 2;

    /** Request code of the phone's screen lock check. */
    private static final int REQUEST_CODE_DEVICE_LOCK = 4576;
    /** Keys of the saved state, if Android recreates this screen while the lock check is open. */
    private static final String STATE_LOCK_CONFIRMED = "pw_lock_confirmed";
    private static final String STATE_LOCK_CHECK_OPEN = "pw_lock_check_open";

    /** How often the progress is read while the work runs. */
    private static final long POLL_INTERVAL_MS = 300;
    private static final long MS_PER_SECOND = 1000;

    private int mode = 0;
    private int message_action = MESSAGE_ACTION_GO_ON;
    /** The user has confirmed the phone's screen lock (or the phone has none). */
    private boolean device_lock_confirmed = false;
    /** The phone's screen lock check is open right now: wait for its answer. */
    private boolean device_lock_check_open = false;

    private ImageView icon;
    private TextView title;
    private TextView text;
    private View form;
    private TextInputLayout field_1_layout;
    private View field_2_layout;
    private EditText field_1;
    private EditText field_2;
    private TextView warning;
    private TextView space_needed;
    private TextView space_free;
    private TextView error;
    private Button button_primary;
    private Button button_secondary;
    private View progress;
    private View step_profile;
    private View step_files;
    private View step_messages;
    // the progress bars under "Files" and "Messages"
    private SizeProgressRow files_bar;
    private SizeProgressRow messages_bar;
    private View step_check;
    private TextView elapsed;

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
            check_worker();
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
            // passwords are typed here: no screenshots, no picture in the recent apps list
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            // a big change can take minutes: do not let the screen go off meanwhile
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            setContentView(R.layout.activity_password_change);
            find_views();
            setup_buttons();
            if (savedInstanceState != null)
            {
                device_lock_confirmed = savedInstanceState.getBoolean(STATE_LOCK_CONFIRMED, false);
                device_lock_check_open = savedInstanceState.getBoolean(STATE_LOCK_CHECK_OPEN, false);
            }
            choose_first_screen();
        }
        catch (Exception e)
        {
            // never go back to the start screen from here: it would open this screen again and again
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
        start_polling();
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
        // back is only "cancel" before a change has started; otherwise the change must finish
        if ((mode == MODE_SET) || (mode == MODE_REMOVE))
        {
            cancel_request();
        }
    }

    // ---------------- which screen ----------------

    /** The first screen, from what is remembered on disk. */
    private void choose_first_screen()
    {
        PasswordChangeState.remove_stale_pending_key(this);
        if (PasswordChangeWorker.is_running())
        {
            show_progress();
            return;
        }
        final int direction = PasswordChangeState.get_change_in_progress(this);
        if (direction == PasswordChangeState.DIRECTION_TO_AUTO_KEY)
        {
            // maybe every part has the new random key already: then no password is needed
            start_work(PasswordChangeWorker.JOB_FINISH, direction, null);
            return;
        }
        if (direction == PasswordChangeState.DIRECTION_TO_PASSWORD)
        {
            show_form(MODE_FINISH_NEW, null);
            return;
        }
        if (PasswordChangeState.has_change_in_progress_file(this))
        {
            // the state file exists but can not be read: never open the data, show the problem
            show_message(getString(R.string.pw_change_failed), MESSAGE_ACTION_SHOW_SCREEN_AGAIN);
            return;
        }
        if (PasswordChangeState.is_request_pending(this))
        {
            if (!PasswordChangeToxSave.is_available())
            {
                PasswordChangeState.clear_request(this);
                show_message(getString(R.string.pw_change_not_available), MESSAGE_ACTION_GO_ON);
                return;
            }
            if ((!device_lock_confirmed) && ask_for_device_lock())
            {
                // the phone's screen lock check is open: onActivityResult() goes on
                return;
            }
            if (PasswordChangeState.is_password_mode(this))
            {
                show_form(MODE_REMOVE, null);
            }
            else
            {
                show_form(MODE_SET, null);
            }
            return;
        }
        // nothing to do here
        go_on_normally();
    }

    // ---------------- the phone's screen lock ----------------

    /**
     * A new change starts only after the phone's own screen lock (PIN, pattern,
     * password, fingerprint) was confirmed, so that nobody who just picks up the
     * unlocked phone can set or remove the password.
     * <p>
     * Returns true if the check was opened (then wait for onActivityResult()),
     * false if the phone has no screen lock: then there is nothing to check, and
     * whoever holds the phone has full access anyway.
     */
    private boolean ask_for_device_lock()
    {
        if (device_lock_check_open)
        {
            // already open (this screen was recreated meanwhile): wait for its answer
            return true;
        }
        final int result = DeviceLockCheck.open(this, REQUEST_CODE_DEVICE_LOCK,
                                                getString(R.string.pw_protection_title),
                                                getString(R.string.pw_change_confirm_lock));
        if (result == DeviceLockCheck.RESULT_NO_LOCK)
        {
            device_lock_confirmed = true;
            return false;
        }
        if (result == DeviceLockCheck.RESULT_CHECK_OPENED)
        {
            device_lock_check_open = true;
            return true;
        }
        // a lock is set but could not be checked: never skip the check then, refuse the change
        refuse_without_lock_check();
        return true;
    }

    /** The screen lock is set, but could not be checked: no change. */
    private void refuse_without_lock_check()
    {
        PasswordChangeState.clear_request(this);
        show_message(getString(R.string.lock_check_failed), MESSAGE_ACTION_GO_ON);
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
                choose_first_screen();
            }
            else
            {
                // not confirmed (or cancelled): no change, start the app as usual
                Log.i(TAG, "onActivityResult:screen lock not confirmed");
                cancel_request();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            cancel_request();
        }
    }

    /** After a result that needs the user again: the form that fits what is on disk now. */
    private void show_screen_again(String error_text)
    {
        final int direction = PasswordChangeState.get_change_in_progress(this);
        if (direction == PasswordChangeState.DIRECTION_TO_PASSWORD)
        {
            show_form(MODE_FINISH_NEW, error_text);
        }
        else if (direction == PasswordChangeState.DIRECTION_TO_AUTO_KEY)
        {
            show_form(MODE_FINISH_OLD, error_text);
        }
        else if (PasswordChangeState.has_change_in_progress_file(this))
        {
            show_message(getString(R.string.pw_change_failed), MESSAGE_ACTION_SHOW_SCREEN_AGAIN);
        }
        else if (PasswordChangeState.is_request_pending(this))
        {
            show_form(PasswordChangeState.is_password_mode(this) ? MODE_REMOVE : MODE_SET, error_text);
        }
        else
        {
            go_on_normally();
        }
    }

    // ---------------- the screens ----------------

    private void show_form(int form_mode, String error_text)
    {
        mode = form_mode;
        form.setVisibility(View.VISIBLE);
        progress.setVisibility(View.GONE);
        field_1_layout.setVisibility(View.VISIBLE);
        field_1.setText("");
        field_2.setText("");
        field_1.setError(null);
        field_2.setError(null);

        boolean show_second_field = false;
        boolean show_warning = true;
        boolean show_cancel = true;
        if (form_mode == MODE_SET)
        {
            set_icon(R.drawable.chat_ic_private_lock);
            title.setText(R.string.pw_change_set_title);
            text.setText(R.string.pw_change_set_text);
            field_1_layout.setHint(getString(R.string.pw_change_new_password));
            show_second_field = true;
            warning.setText(R.string.pw_change_no_recovery);
            button_primary.setText(R.string.pw_change_set_button);
        }
        else if (form_mode == MODE_REMOVE)
        {
            set_icon(R.drawable.pw_ic_lock_open);
            title.setText(R.string.pw_change_remove_title);
            text.setText(R.string.pw_change_remove_text);
            field_1_layout.setHint(getString(R.string.pw_change_current_password));
            warning.setText(R.string.pw_change_remove_warning);
            button_primary.setText(R.string.pw_change_remove_button);
        }
        else
        {
            set_icon(R.drawable.pw_ic_warning);
            title.setText(R.string.pw_change_finish_title);
            if (form_mode == MODE_FINISH_NEW)
            {
                text.setText(R.string.pw_change_finish_text_new);
                field_1_layout.setHint(getString(R.string.pw_change_new_password));
            }
            else
            {
                text.setText(R.string.pw_change_finish_text_old);
                field_1_layout.setHint(getString(R.string.pw_change_old_password));
            }
            show_warning = false;
            // a started change must be finished: no cancel
            show_cancel = false;
            button_primary.setText((error_text == null) ? R.string.pw_change_continue : R.string.pw_change_try_again);
        }
        text.setVisibility(View.VISIBLE);
        field_2_layout.setVisibility(show_second_field ? View.VISIBLE : View.GONE);
        warning.setVisibility(show_warning ? View.VISIBLE : View.GONE);
        button_secondary.setVisibility(show_cancel ? View.VISIBLE : View.GONE);
        show_free_space();
        show_error(error_text);
        field_1.requestFocus();
    }

    private void show_message(String message, int action)
    {
        mode = MODE_MESSAGE;
        message_action = action;
        form.setVisibility(View.VISIBLE);
        progress.setVisibility(View.GONE);
        set_icon(R.drawable.pw_ic_warning);
        title.setText(R.string.pw_protection_title);
        text.setText(message);
        text.setVisibility(View.VISIBLE);
        field_1_layout.setVisibility(View.GONE);
        field_2_layout.setVisibility(View.GONE);
        warning.setVisibility(View.GONE);
        space_needed.setVisibility(View.GONE);
        space_free.setVisibility(View.GONE);
        show_error(null);
        button_primary.setText((action == MESSAGE_ACTION_SHOW_SCREEN_AGAIN) ? R.string.pw_change_try_again :
                               R.string.pw_change_continue);
        button_secondary.setVisibility(View.GONE);
    }

    private void show_progress()
    {
        mode = MODE_PROGRESS;
        form.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        set_icon(R.drawable.pw_ic_autorenew);
        title.setText(R.string.pw_change_progress_title);
        text.setVisibility(View.GONE);
        update_progress(PasswordChangeWorker.get_status());
    }

    private void update_progress(PasswordChangeWorker.Status s)
    {
        set_step(step_profile, getString(R.string.pw_change_step_profile), PasswordChangeWorker.STEP_PROFILE, s.step);
        set_step(step_files, with_size(getString(R.string.pw_change_step_files), s.files_bytes),
                 PasswordChangeWorker.STEP_FILES, s.step);
        set_step(step_messages, with_size(getString(R.string.pw_change_step_messages), s.messages_bytes),
                 PasswordChangeWorker.STEP_MESSAGES, s.step);
        set_step(step_check, getString(R.string.pw_change_step_check), PasswordChangeWorker.STEP_CHECK, s.step);
        update_part_bar(files_bar, PasswordChangeWorker.STEP_FILES, s.step, PasswordChangeVfs.vfs_file(this));
        update_part_bar(messages_bar, PasswordChangeWorker.STEP_MESSAGES, s.step, PasswordChangeDb.db_file(this));
        final long seconds = Math.max(0, (System.currentTimeMillis() - s.started_ms) / MS_PER_SECOND);
        elapsed.setText(getString(R.string.pw_change_running_for) + ": " + DateUtils.formatElapsedTime(seconds));
    }

    /**
     * The bar under "Files" or "Messages": the rekey of that part writes its
     * journal (the old pages) next to the database file. Its size against the
     * expected end size is the progress. Never throws.
     */
    private void update_part_bar(SizeProgressRow row, int part_step, int current_step, File db_file)
    {
        try
        {
            final long expected_bytes = PasswordChangeWorker.get_journal_expected_bytes(part_step);
            if (current_step < part_step)
            {
                row.hide();
            }
            else if (current_step == part_step)
            {
                row.show_running(expected_bytes, JournalSize.file_bytes(db_file));
            }
            else
            {
                row.show_done(expected_bytes);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** One row of the progress list: done, running now, or still waiting. */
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

    private void show_free_space()
    {
        try
        {
            final long needed = PasswordChangeSpace.needed_bytes(PasswordChangeDb.size_bytes(this),
                                                                 PasswordChangeVfs.size_bytes(this));
            final long free = PasswordChangeSpace.free_bytes(getFilesDir());
            space_needed.setText(getString(R.string.pw_change_space_needed) + ": " +
                                 Formatter.formatShortFileSize(this, needed));
            space_free.setText(getString(R.string.pw_change_space_free) + ": " +
                               Formatter.formatShortFileSize(this, free));
            space_needed.setVisibility(View.VISIBLE);
            space_free.setVisibility(View.VISIBLE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            space_needed.setVisibility(View.GONE);
            space_free.setVisibility(View.GONE);
        }
    }

    private void show_error(String error_text)
    {
        if ((error_text == null) || (error_text.length() == 0))
        {
            error.setVisibility(View.GONE);
        }
        else
        {
            error.setText(error_text);
            error.setVisibility(View.VISIBLE);
        }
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
                cancel_request();
            }
        });
    }

    private void on_primary_button()
    {
        if (mode == MODE_MESSAGE)
        {
            if (message_action == MESSAGE_ACTION_SHOW_SCREEN_AGAIN)
            {
                choose_first_screen();
            }
            else
            {
                go_on_normally();
            }
            return;
        }
        final String password = field_1.getText().toString();
        if (mode == MODE_SET)
        {
            if (!check_new_password(password, field_2.getText().toString()))
            {
                return;
            }
            start_work(PasswordChangeWorker.JOB_START, PasswordChangeState.DIRECTION_TO_PASSWORD, password);
        }
        else if (mode == MODE_REMOVE)
        {
            if (!check_typed_password(password))
            {
                return;
            }
            start_work(PasswordChangeWorker.JOB_START, PasswordChangeState.DIRECTION_TO_AUTO_KEY, password);
        }
        else if (mode == MODE_FINISH_NEW)
        {
            if (!check_typed_password(password))
            {
                return;
            }
            start_work(PasswordChangeWorker.JOB_FINISH, PasswordChangeState.DIRECTION_TO_PASSWORD, password);
        }
        else if (mode == MODE_FINISH_OLD)
        {
            if (!check_typed_password(password))
            {
                return;
            }
            start_work(PasswordChangeWorker.JOB_FINISH, PasswordChangeState.DIRECTION_TO_AUTO_KEY, password);
        }
    }

    /** A new password: not empty, long enough, typed the same twice. Same rules as at the first start. */
    private boolean check_new_password(String password_1, String password_2)
    {
        field_1.setError(null);
        field_2.setError(null);
        if (password_1.length() == 0)
        {
            field_1.setError(getString(R.string.set_password_message_empty));
            field_1.requestFocus();
            return false;
        }
        if (!PasswordKeys.is_password_long_enough(password_1))
        {
            field_1.setError(getString(R.string.set_password_message_password_invalid));
            field_1.requestFocus();
            return false;
        }
        if (!password_1.equals(password_2))
        {
            field_2.setError(getString(R.string.set_password_message_password_dont_match));
            field_2.requestFocus();
            return false;
        }
        return true;
    }

    /** An existing password: a too short one can never be right. */
    private boolean check_typed_password(String password)
    {
        field_1.setError(null);
        if (password.length() == 0)
        {
            field_1.setError(getString(R.string.set_password_message_empty));
            field_1.requestFocus();
            return false;
        }
        if (!PasswordKeys.is_password_long_enough(password))
        {
            show_error(getString(R.string.pw_change_wrong_password));
            return false;
        }
        return true;
    }

    /** The user does not want to change anything: forget the request, start the app as usual. */
    private void cancel_request()
    {
        PasswordChangeState.clear_request(this);
        go_on_normally();
    }

    // ---------------- the work ----------------

    private void start_work(int job, int direction, String password)
    {
        // the password stays only in the worker; the fields are emptied right away
        field_1.setText("");
        field_2.setText("");
        files_bar.reset();
        messages_bar.reset();
        if (!PasswordChangeWorker.start(this, job, direction, password))
        {
            Log.i(TAG, "start_work:a job runs already");
        }
        show_progress();
        start_polling();
    }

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

    /** Reads the progress; when the work has ended, shows the result once. */
    private void check_worker()
    {
        try
        {
            final PasswordChangeWorker.Status s = PasswordChangeWorker.get_status();
            if (s.state == PasswordChangeWorker.STATE_RUNNING)
            {
                if (mode != MODE_PROGRESS)
                {
                    show_progress();
                }
                update_progress(s);
                return;
            }
            if (s.state == PasswordChangeWorker.STATE_IDLE)
            {
                // nothing runs: no need to keep asking
                stop_polling();
                return;
            }
            stop_polling();
            PasswordChangeWorker.reset();
            show_result(s);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void show_result(PasswordChangeWorker.Status s)
    {
        Log.i(TAG, "show_result:state=" + s.state);
        if (s.state == PasswordChangeWorker.STATE_DONE)
        {
            Toast.makeText(this, R.string.pw_change_done, Toast.LENGTH_LONG).show();
            open_main_activity();
        }
        else if (s.state == PasswordChangeWorker.STATE_CANCELLED)
        {
            show_message(getString(R.string.pw_change_cancelled), MESSAGE_ACTION_GO_ON);
        }
        else if (s.state == PasswordChangeWorker.STATE_NEED_OLD_PASSWORD)
        {
            show_form(MODE_FINISH_OLD, null);
        }
        else if (s.state == PasswordChangeWorker.STATE_WRONG_PASSWORD)
        {
            show_screen_again(getString(R.string.pw_change_wrong_password));
        }
        else if (s.state == PasswordChangeWorker.STATE_NOT_ENOUGH_SPACE)
        {
            show_screen_again(getString(R.string.pw_change_not_enough_space));
        }
        else if (s.state == PasswordChangeWorker.STATE_NOT_AVAILABLE)
        {
            if (PasswordChangeState.has_change_in_progress_file(this))
            {
                show_screen_again(getString(R.string.pw_change_not_available));
            }
            else
            {
                PasswordChangeState.clear_request(this);
                show_message(getString(R.string.pw_change_not_available), MESSAGE_ACTION_GO_ON);
            }
        }
        else
        {
            // the technical detail (English, never a key) helps when the user reports the problem
            show_screen_again(getString(R.string.pw_change_failed) + "\n(" + s.detail + ")");
        }
    }

    // ---------------- leaving ----------------

    /** The usual start (unlock screen or main screen). */
    private void go_on_normally()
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

    /** The change is done: the new key is already known to MainActivity (preferences or memory). */
    private void open_main_activity()
    {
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

    // ---------------- small helpers ----------------

    private void find_views()
    {
        icon = findViewById(R.id.pw_icon);
        title = findViewById(R.id.pw_title);
        text = findViewById(R.id.pw_text);
        form = findViewById(R.id.pw_form);
        field_1_layout = findViewById(R.id.pw_field_1_layout);
        field_2_layout = findViewById(R.id.pw_field_2_layout);
        field_1 = findViewById(R.id.pw_field_1);
        field_2 = findViewById(R.id.pw_field_2);
        warning = findViewById(R.id.pw_warning);
        space_needed = findViewById(R.id.pw_space_needed);
        space_free = findViewById(R.id.pw_space_free);
        error = findViewById(R.id.pw_error);
        button_primary = findViewById(R.id.pw_button_primary);
        button_secondary = findViewById(R.id.pw_button_secondary);
        progress = findViewById(R.id.pw_progress);
        step_profile = findViewById(R.id.pw_step_profile);
        step_files = findViewById(R.id.pw_step_files);
        step_messages = findViewById(R.id.pw_step_messages);
        step_check = findViewById(R.id.pw_step_check);
        files_bar = new SizeProgressRow(this, R.id.pw_files_bar, R.id.pw_files_numbers, R.id.pw_files_amount,
                                        R.id.pw_files_percent);
        messages_bar = new SizeProgressRow(this, R.id.pw_messages_bar, R.id.pw_messages_numbers,
                                           R.id.pw_messages_amount, R.id.pw_messages_percent);
        elapsed = findViewById(R.id.pw_elapsed);
    }

    private void set_icon(int drawable)
    {
        icon.setImageResource(drawable);
    }

    private String with_size(String name, long bytes)
    {
        if (bytes <= 0)
        {
            return name;
        }
        return name + " (" + Formatter.formatShortFileSize(this, bytes) + ")";
    }
}
