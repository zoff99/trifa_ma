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

import android.content.Context;
import android.util.Log;

/**
 * Changes the password protection: re-encrypts the Tox profile, the
 * encrypted files and the messages database from the old key to the new key.
 * <p>
 * How it stays safe:
 * <ul>
 * <li>It runs only in a fresh process, before the app has opened anything.</li>
 * <li>Before the first change, every part is opened with the old key and the
 * free space is checked. Nothing changes if a check fails.</li>
 * <li>Each part is changed in one step that SQLite or the native code makes
 * safe: after a crash, each part has either the old or the new key.</li>
 * <li>A marker file (PasswordChangeState) says that a change is running.
 * At the next start the app finds out for each part which key it has
 * (by trying both) and finishes the rest. MainActivity stays blocked
 * meanwhile.</li>
 * <li>A key made from a password is never written anywhere. A new random
 * key is stored as "pending" before anything changes.</li>
 * </ul>
 * One job at a time, on one background thread: the encrypted files must be
 * used from a single thread (see PasswordChangeVfs). The screen reads the
 * progress with get_status().
 */
final class PasswordChangeWorker
{
    private static final String TAG = "trifa.PwChangeWorker";

    /** A new change, started on the change screen. */
    static final int JOB_START = 1;
    /** Finish a change that was interrupted. */
    static final int JOB_FINISH = 2;

    static final int STATE_IDLE = 0;
    static final int STATE_RUNNING = 1;
    /** Finished: the new key is active. */
    static final int STATE_DONE = 2;
    /** Nothing had been changed yet, the change was given up. The old key stays. */
    static final int STATE_CANCELLED = 3;
    /** The typed password is wrong. Nothing was changed by this run. */
    static final int STATE_WRONG_PASSWORD = 4;
    /** Finishing a change to a random key needs the old password. */
    static final int STATE_NEED_OLD_PASSWORD = 5;
    /** Something went wrong. Every part has the old or the new key, the change can be tried again. */
    static final int STATE_FAILED = 6;
    /** Not enough free space. Nothing was changed by this run. */
    static final int STATE_NOT_ENOUGH_SPACE = 7;
    /** This app or this start can not do a change (native library too old, data already open). */
    static final int STATE_NOT_AVAILABLE = 8;

    static final int STEP_NONE = 0;
    static final int STEP_PROFILE = 1;
    static final int STEP_FILES = 2;
    static final int STEP_MESSAGES = 3;
    static final int STEP_CHECK = 4;

    /** Which key a part has right now. */
    private static final int PART_ON_NEW_KEY = 1;
    private static final int PART_ON_OLD_KEY = 2;
    private static final int PART_ON_NO_KNOWN_KEY = 3;
    private static final int PART_MISSING = 4;

    private static final int PART_PROFILE = 0;
    private static final int PART_FILES = 1;
    private static final int PART_MESSAGES = 2;
    private static final int PART_COUNT = 3;

    private static final String THREAD_NAME = "trifa_pw_change";

    /** A copy of the progress, for the screen. */
    static final class Status
    {
        final int state;
        final int step;
        final long started_ms;
        final long free_bytes;
        final long needed_bytes;
        final long files_bytes;
        final long messages_bytes;
        /** Technical detail of an error (English, never a key). Empty if none. */
        final String detail;

        Status(int state, int step, long started_ms, long free_bytes, long needed_bytes, long files_bytes,
               long messages_bytes, String detail)
        {
            this.state = state;
            this.step = step;
            this.started_ms = started_ms;
            this.free_bytes = free_bytes;
            this.needed_bytes = needed_bytes;
            this.files_bytes = files_bytes;
            this.messages_bytes = messages_bytes;
            this.detail = detail;
        }
    }

    private static final Object LOCK = new Object();
    private static int state = STATE_IDLE;
    private static int step = STEP_NONE;
    private static long started_ms = 0;
    private static long free_bytes = 0;
    private static long needed_bytes = 0;
    private static long files_bytes = 0;
    private static long messages_bytes = 0;
    private static String detail = "";
    // for the progress bars: how big the journal of the files and of the
    // messages gets during their rekey. -1 while not known (or no rekey).
    private static long files_journal_expected_bytes = -1L;
    private static long messages_journal_expected_bytes = -1L;

    /** Thrown inside a job to end it with a given state. */
    private static final class JobEnd extends Exception
    {
        final int end_state;

        JobEnd(int end_state, String detail_text)
        {
            super(detail_text);
            this.end_state = end_state;
        }
    }

    private PasswordChangeWorker()
    {
    }

    // ---------------- for the screen ----------------

    /** The current progress. */
    static Status get_status()
    {
        synchronized (LOCK)
        {
            return new Status(state, step, started_ms, free_bytes, needed_bytes, files_bytes, messages_bytes, detail);
        }
    }

    /**
     * Called by the rekey of the files (STEP_FILES) or of the messages
     * (STEP_MESSAGES): how big its journal will get. Other steps are ignored.
     */
    static void set_journal_expected_bytes(int part_step, long bytes)
    {
        synchronized (LOCK)
        {
            if (part_step == STEP_FILES)
            {
                files_journal_expected_bytes = bytes;
            }
            else if (part_step == STEP_MESSAGES)
            {
                messages_journal_expected_bytes = bytes;
            }
        }
        Log.i(TAG, "journal_expected_bytes:step=" + part_step + " bytes=" + bytes);
    }

    /** For the progress bars: see set_journal_expected_bytes(). -1 if not known. */
    static long get_journal_expected_bytes(int part_step)
    {
        synchronized (LOCK)
        {
            if (part_step == STEP_FILES)
            {
                return files_journal_expected_bytes;
            }
            if (part_step == STEP_MESSAGES)
            {
                return messages_journal_expected_bytes;
            }
        }
        return -1L;
    }

    /** True while a job runs. */
    static boolean is_running()
    {
        synchronized (LOCK)
        {
            return state == STATE_RUNNING;
        }
    }

    /** Back to idle after the screen has shown a result. Does nothing while a job runs. */
    static void reset()
    {
        synchronized (LOCK)
        {
            if (state != STATE_RUNNING)
            {
                state = STATE_IDLE;
                step = STEP_NONE;
                detail = "";
            }
        }
    }

    /**
     * Starts a job on its own thread. Returns false if one is running already.
     *
     * @param typed_password the password from the screen, or null if none was asked for:
     *                       START to a password: the new password,
     *                       START to a random key: the current password,
     *                       FINISH to a password: the new password,
     *                       FINISH to a random key: the old password, or null at first
     */
    static boolean start(final Context context, final int job, final int direction, final String typed_password)
    {
        synchronized (LOCK)
        {
            if (state == STATE_RUNNING)
            {
                return false;
            }
            state = STATE_RUNNING;
            step = STEP_NONE;
            started_ms = System.currentTimeMillis();
            detail = "";
            files_journal_expected_bytes = -1L;
            messages_journal_expected_bytes = -1L;
        }
        final Context app_context = context.getApplicationContext();
        final Thread t = new Thread(new Runnable()
        {
            @Override
            public void run()
            {
                run_job(app_context, job, direction, typed_password);
            }
        }, THREAD_NAME);
        t.start();
        return true;
    }

    // ---------------- the job ----------------

    private static void run_job(Context c, int job, int direction, String typed_password)
    {
        int end_state = STATE_FAILED;
        String end_detail = "";
        try
        {
            do_job(c, job, direction, typed_password);
            end_state = STATE_DONE;
        }
        catch (JobEnd e)
        {
            end_state = e.end_state;
            end_detail = e.getMessage();
        }
        catch (Throwable t)
        {
            // also OutOfMemoryError: every part still has the old or the new key
            t.printStackTrace();
            end_state = STATE_FAILED;
            end_detail = t.getClass().getSimpleName();
        }
        Log.i(TAG, "run_job:end state=" + end_state + " detail=" + end_detail);
        synchronized (LOCK)
        {
            state = end_state;
            detail = (end_detail == null) ? "" : end_detail;
        }
    }

    private static void do_job(Context c, int job, int direction, String typed_password) throws Exception
    {
        check_nothing_is_open();
        if (!PasswordChangeToxSave.is_available())
        {
            throw new JobEnd(STATE_NOT_AVAILABLE, "native library without the passphrase functions");
        }
        remember_sizes(c);

        String old_key = null;
        String new_key = null;
        boolean new_key_is_new_random = false;
        if (direction == PasswordChangeState.DIRECTION_TO_PASSWORD)
        {
            // the stored random key (empty: already removed by a nearly finished run)
            old_key = non_empty_or_null(PasswordChangeState.get_pref(c, PasswordChangeState.PREF_DB_KEY));
            new_key = PasswordKeys.db_key_from_password(typed_password);
        }
        else if (direction == PasswordChangeState.DIRECTION_TO_AUTO_KEY)
        {
            if (typed_password != null)
            {
                old_key = PasswordKeys.db_key_from_password(typed_password);
            }
            if (job == JOB_START)
            {
                new_key = PasswordKeys.new_auto_key();
                new_key_is_new_random = true;
            }
            else
            {
                new_key = non_empty_or_null(PasswordChangeState.get_pref(c, PasswordChangeState.PREF_PENDING_DB_KEY));
            }
        }
        else
        {
            throw new JobEnd(STATE_FAILED, "bad direction");
        }

        if (job == JOB_START)
        {
            start_change(c, direction, old_key, new_key, new_key_is_new_random);
        }
        else
        {
            finish_change(c, direction, old_key, new_key);
        }
    }

    /** A new change: every part must open with the old key before anything changes. */
    private static void start_change(Context c, int direction, String old_key, String new_key,
                                     boolean new_key_is_new_random) throws Exception
    {
        if ((old_key == null) || (new_key == null))
        {
            throw new JobEnd(STATE_FAILED, "start: missing key");
        }
        final int[] parts = find_keys_of_parts(c, old_key, new_key_is_new_random ? null : new_key);
        int on_old = 0;
        for (int i = 0; i < PART_COUNT; i++)
        {
            if (parts[i] == PART_ON_OLD_KEY)
            {
                on_old++;
            }
            else if (parts[i] != PART_MISSING)
            {
                if (direction == PasswordChangeState.DIRECTION_TO_AUTO_KEY)
                {
                    // the current password the user typed does not open the data
                    throw new JobEnd(STATE_WRONG_PASSWORD, "start: part " + i + " does not open");
                }
                throw new JobEnd(STATE_FAILED, "start: part " + i + " does not open with the stored key");
            }
        }
        if (on_old == 0)
        {
            // nothing proves the old key (or the typed current password): never change anything then
            if (direction == PasswordChangeState.DIRECTION_TO_AUTO_KEY)
            {
                throw new JobEnd(STATE_WRONG_PASSWORD, "start: nothing opens with the typed password");
            }
            throw new JobEnd(STATE_FAILED, "start: nothing opens with the stored key");
        }
        check_free_space(c);

        // from here on things change: first remember what is going on
        if (direction == PasswordChangeState.DIRECTION_TO_AUTO_KEY)
        {
            PasswordChangeState.set_pref(c, PasswordChangeState.PREF_PENDING_DB_KEY, new_key);
        }
        PasswordChangeState.set_change_in_progress(c, direction);
        Log.i(TAG, "start_change:started direction=" + direction);
        change_parts(c, direction, old_key, new_key, parts);
    }

    /** Finishes an interrupted change: finds out which part has which key, then changes the rest. */
    private static void finish_change(Context c, int direction, String old_key, String new_key) throws Exception
    {
        if (new_key == null)
        {
            // only possible for "to a random key" when the pending key was never stored:
            // then nothing can have been changed
            give_up_unchanged(c);
            throw new JobEnd(STATE_CANCELLED, "finish: no pending key");
        }
        final int[] parts = find_keys_of_parts(c, old_key, new_key);
        int on_new = 0;
        int on_old = 0;
        int on_none = 0;
        for (int i = 0; i < PART_COUNT; i++)
        {
            if (parts[i] == PART_ON_NEW_KEY)
            {
                on_new++;
            }
            else if (parts[i] == PART_ON_OLD_KEY)
            {
                on_old++;
            }
            else if (parts[i] == PART_ON_NO_KNOWN_KEY)
            {
                on_none++;
            }
        }
        Log.i(TAG, "finish_change:new=" + on_new + " old=" + on_old + " none=" + on_none);

        if (direction == PasswordChangeState.DIRECTION_TO_PASSWORD)
        {
            if ((on_new == 0) && (on_none == 0))
            {
                // nothing has the new key yet: nothing was changed. Give up safely,
                // the typed password is never used without a part that proves it.
                give_up_unchanged(c);
                throw new JobEnd(STATE_CANCELLED, "finish: nothing was changed yet");
            }
            if ((on_new == 0) && (on_none > 0))
            {
                throw new JobEnd(STATE_WRONG_PASSWORD, "finish: typed password opens nothing");
            }
            if (on_none > 0)
            {
                throw new JobEnd(STATE_FAILED, "finish: a part opens with no known key");
            }
        }
        else
        {
            if (on_new == 0)
            {
                /*
                 * No part has the pending random key yet, so nothing proves that this
                 * app really started the change. Never convert the data to a key that
                 * only the preferences know then: somebody who can write into the app's
                 * folder could have put a marker and a key of his own there. Give up,
                 * the password stays active and the user can start a change again.
                 */
                give_up_unchanged(c);
                throw new JobEnd(STATE_CANCELLED, "finish: no part has the pending key yet");
            }
            if (on_none > 0)
            {
                if (old_key == null)
                {
                    throw new JobEnd(STATE_NEED_OLD_PASSWORD, "finish: old password needed");
                }
                throw new JobEnd(STATE_WRONG_PASSWORD, "finish: a part opens with no known key");
            }
        }
        if (on_old > 0)
        {
            check_free_space(c);
        }
        change_parts(c, direction, old_key, new_key, parts);
    }

    /**
     * Changes every part that still has the old key, checks that every part
     * opens with the new key, then makes the new key the active one.
     */
    private static void change_parts(Context c, int direction, String old_key, String new_key, int[] parts)
            throws Exception
    {
        set_step(STEP_PROFILE);
        // always called, also when the profile has the new key already or is missing: the native
        // function first removes every older copy (temp files) of the profile and its mid file
        final String profile_from_key = (parts[PART_PROFILE] == PART_ON_OLD_KEY) ? old_key : new_key;
        final int res = PasswordChangeToxSave.change(c, profile_from_key, new_key);
        if (!PasswordChangeToxSave.change_worked(res))
        {
            throw new JobEnd(STATE_FAILED, "profile: result " + res);
        }

        set_step(STEP_FILES);
        if (parts[PART_FILES] == PART_ON_OLD_KEY)
        {
            PasswordChangeVfs.rekey(c, old_key, new_key);
        }

        set_step(STEP_MESSAGES);
        if (parts[PART_MESSAGES] == PART_ON_OLD_KEY)
        {
            PasswordChangeDb.rekey(c, old_key, new_key);
        }

        set_step(STEP_CHECK);
        final int[] after = find_keys_of_parts(c, null, new_key);
        for (int i = 0; i < PART_COUNT; i++)
        {
            if ((after[i] != PART_ON_NEW_KEY) && (after[i] != PART_MISSING))
            {
                throw new JobEnd(STATE_FAILED, "check: part " + i + " does not open with the new key");
            }
        }
        make_new_key_active(c, direction, new_key);
    }

    /**
     * The order matters after a crash: the preferences first, the marker
     * last. Until the marker is gone, the next start finishes this again.
     */
    private static void make_new_key_active(Context c, int direction, String new_key) throws Exception
    {
        if (direction == PasswordChangeState.DIRECTION_TO_PASSWORD)
        {
            PasswordChangeState.remove_pref(c, PasswordChangeState.PREF_DB_KEY);
            // MainActivity opens the data with this (like after CheckPasswordActivity)
            TRIFAGlobals.PREF__DB_secrect_key__user_hash = new_key;
            PasswordChangeState.clear_change_in_progress(c);
        }
        else
        {
            PasswordChangeState.set_pref(c, PasswordChangeState.PREF_DB_KEY, new_key);
            TRIFAGlobals.PREF__DB_secrect_key__user_hash = "";
            PasswordChangeState.clear_change_in_progress(c);
            PasswordChangeState.remove_pref(c, PasswordChangeState.PREF_PENDING_DB_KEY);
        }
        PasswordChangeState.clear_request(c);
        Log.i(TAG, "make_new_key_active:done direction=" + direction);
    }

    /** Nothing was changed: forget the change, the old key stays active. */
    private static void give_up_unchanged(Context c) throws Exception
    {
        PasswordChangeState.clear_change_in_progress(c);
        PasswordChangeState.remove_pref(c, PasswordChangeState.PREF_PENDING_DB_KEY);
        PasswordChangeState.clear_request(c);
        Log.i(TAG, "give_up_unchanged:done");
    }

    // ---------------- which part has which key ----------------

    /** For each part: PART_ON_NEW_KEY, _ON_OLD_KEY, _ON_NO_KNOWN_KEY or _MISSING. A null key is not tried. */
    private static int[] find_keys_of_parts(Context c, String old_key, String new_key) throws Exception
    {
        final int[] parts = new int[PART_COUNT];
        parts[PART_PROFILE] = key_of_profile(c, old_key, new_key);
        parts[PART_FILES] = key_of_files(c, old_key, new_key);
        parts[PART_MESSAGES] = key_of_messages(c, old_key, new_key);
        Log.i(TAG, "find_keys_of_parts:profile=" + parts[PART_PROFILE] + " files=" + parts[PART_FILES] +
                   " messages=" + parts[PART_MESSAGES]);
        return parts;
    }

    private static int key_of_profile(Context c, String old_key, String new_key) throws Exception
    {
        if (new_key != null)
        {
            final int res = PasswordChangeToxSave.check(c, new_key);
            if (res == PasswordChangeToxSave.RESULT_OK)
            {
                return PART_ON_NEW_KEY;
            }
            if (is_profile_missing(res))
            {
                return PART_MISSING;
            }
            check_profile_result(res);
        }
        if (old_key != null)
        {
            final int res = PasswordChangeToxSave.check(c, old_key);
            if (res == PasswordChangeToxSave.RESULT_OK)
            {
                return PART_ON_OLD_KEY;
            }
            if (is_profile_missing(res))
            {
                return PART_MISSING;
            }
            check_profile_result(res);
        }
        return PART_ON_NO_KNOWN_KEY;
    }

    /** No file, or a file without encryption: nothing to change. */
    private static boolean is_profile_missing(int res)
    {
        return (res == PasswordChangeToxSave.RESULT_NO_FILE) || (res == PasswordChangeToxSave.RESULT_NOT_ENCRYPTED);
    }

    /** Stops on results that are not about the key (read error, too old library, ...). */
    private static void check_profile_result(int res) throws Exception
    {
        if (res == PasswordChangeToxSave.RESULT_WRONG_PASSPHRASE)
        {
            return;
        }
        if (res == PasswordChangeToxSave.RESULT_NOT_AVAILABLE)
        {
            throw new JobEnd(STATE_NOT_AVAILABLE, "profile check: not available");
        }
        throw new JobEnd(STATE_FAILED, "profile check: result " + res);
    }

    private static int key_of_files(Context c, String old_key, String new_key)
    {
        if (!PasswordChangeVfs.exists(c))
        {
            return PART_MISSING;
        }
        if ((new_key != null) && PasswordChangeVfs.opens_with(c, new_key))
        {
            return PART_ON_NEW_KEY;
        }
        if ((old_key != null) && PasswordChangeVfs.opens_with(c, old_key))
        {
            return PART_ON_OLD_KEY;
        }
        return PART_ON_NO_KNOWN_KEY;
    }

    private static int key_of_messages(Context c, String old_key, String new_key)
    {
        if (!PasswordChangeDb.exists(c))
        {
            return PART_MISSING;
        }
        if ((new_key != null) && PasswordChangeDb.opens_with(c, new_key))
        {
            return PART_ON_NEW_KEY;
        }
        if ((old_key != null) && PasswordChangeDb.opens_with(c, old_key))
        {
            return PART_ON_OLD_KEY;
        }
        return PART_ON_NO_KNOWN_KEY;
    }

    // ---------------- checks ----------------

    /** The app must not have opened anything: otherwise a second connection could hold the old key. */
    private static void check_nothing_is_open() throws Exception
    {
        if (PasswordChangeVfs.is_mounted() || (TrifaToxService.orma != null) || TrifaToxService.is_tox_started)
        {
            throw new JobEnd(STATE_NOT_AVAILABLE, "the data is already open in this process");
        }
    }

    private static void remember_sizes(Context c)
    {
        final long files = PasswordChangeVfs.size_bytes(c);
        final long messages = PasswordChangeDb.size_bytes(c);
        final long needed = PasswordChangeSpace.needed_bytes(messages, files);
        final long free = PasswordChangeSpace.free_bytes(c.getFilesDir());
        synchronized (LOCK)
        {
            files_bytes = files;
            messages_bytes = messages;
            needed_bytes = needed;
            free_bytes = free;
        }
    }

    private static void check_free_space(Context c) throws Exception
    {
        remember_sizes(c);
        final Status s = get_status();
        if (s.free_bytes < s.needed_bytes)
        {
            throw new JobEnd(STATE_NOT_ENOUGH_SPACE, "free=" + s.free_bytes + " needed=" + s.needed_bytes);
        }
    }

    private static void set_step(int new_step)
    {
        synchronized (LOCK)
        {
            step = new_step;
        }
        Log.i(TAG, "set_step:" + new_step);
    }

    private static String non_empty_or_null(String s)
    {
        if ((s == null) || (s.length() == 0))
        {
            return null;
        }
        return s;
    }
}
