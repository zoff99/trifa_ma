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
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import com.zoffcc.applications.sorm.Message;

/**
 * Friend chat: the user changes the text of an own message in the message input.
 * <p>
 * A bar above the input shows which message it is, and the send button saves the new text.
 * What was in the input before comes back when the user is done.
 */
final class ComposerEdit
{
    private static final String TAG = "trifa.ComposerEdit";

    private static final long NO_MESSAGE = -1;
    // the bottom sheet must be gone before the keyboard can open
    private static final long KEYBOARD_DELAY_MS = 250;

    private static final String STATE_MESSAGE = "composer_edit_message";
    private static final String STATE_MAX_BYTES = "composer_edit_max_bytes";
    private static final String STATE_OLD_TEXT = "composer_edit_old_text";
    private static final String STATE_TEXT_BEFORE = "composer_edit_text_before";

    private final MessageListActivity activity;
    private long message_db_id = NO_MESSAGE;
    private int max_bytes = 0;
    private String old_text = "";
    private String text_before = "";

    ComposerEdit(final MessageListActivity activity_)
    {
        activity = activity_;
    }

    boolean is_on()
    {
        return message_db_id != NO_MESSAGE;
    }

    /** The new text can not have more bytes (UTF-8) than this. */
    int get_max_bytes()
    {
        return max_bytes;
    }

    /** Is this the message that the user is changing in the open chat? */
    static boolean is_editing(final long message_db_id_)
    {
        final MessageListActivity open_chat = MainActivity.message_list_activity;
        return (open_chat != null) && (open_chat.composer_edit.is_on()) &&
               (open_chat.composer_edit.message_db_id == message_db_id_);
    }

    void start(final Message message)
    {
        try
        {
            // the user can already be changing another message
            cancel();

            final EditText input = input();
            max_bytes = HelperMessageEdit.max_text_bytes(message.id);
            old_text = (message.text == null) ? "" : message.text;
            text_before = input.getText().toString();
            message_db_id = message.id;

            show_bar();
            input.setText(old_text);
            input.setSelection(input.length());
            redraw_message(message_db_id);
            open_keyboard(input);
        }
        catch (Exception e)
        {
            Log.i(TAG, "start:EE:" + e.getMessage());
        }
    }

    void cancel()
    {
        if (is_on())
        {
            stop();
        }
    }

    /** Call this after messages were deleted. */
    void cancel_if_deleted()
    {
        if (!is_on())
        {
            return;
        }

        boolean is_deleted = false;
        try
        {
            is_deleted = (DBHelperMessage.__db__get_message_by_id_row(message_db_id) == null);
        }
        catch (Exception e)
        {
            // there is no such message in the database
            is_deleted = true;
        }

        if (is_deleted)
        {
            cancel();
        }
    }

    /** Android can make the screen new at any time, for example when dark mode is switched on. */
    void save_state(final Bundle state)
    {
        if (is_on())
        {
            state.putLong(STATE_MESSAGE, message_db_id);
            state.putInt(STATE_MAX_BYTES, max_bytes);
            state.putString(STATE_OLD_TEXT, old_text);
            state.putString(STATE_TEXT_BEFORE, text_before);
        }
    }

    /** HINT: the new text is already in the input, Android does that. */
    void restore_state(final Bundle state)
    {
        try
        {
            message_db_id = state.getLong(STATE_MESSAGE, NO_MESSAGE);
            if (is_on())
            {
                max_bytes = state.getInt(STATE_MAX_BYTES);
                old_text = state.getString(STATE_OLD_TEXT, "");
                text_before = state.getString(STATE_TEXT_BEFORE, "");
                show_bar();
                // the listener of the input updates the send button
                final EditText input = input();
                input.setText(input.getText().toString());
                input.setSelection(input.length());
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "restore_state:EE:" + e.getMessage());
        }
    }

    /** The user has pressed the send button. */
    void save()
    {
        try
        {
            if (!activity.findViewById(R.id.ml_button_01).isEnabled())
            {
                // the text is empty or too long. ComposerLongText tells the user what to do
                return;
            }

            final String new_text = input().getText().toString();
            if ((!new_text.equals(old_text)) && (!HelperMessageEdit.edit_message(message_db_id, new_text)))
            {
                Toast.makeText(activity, R.string.chat_edit_failed, Toast.LENGTH_LONG).show();
                return;
            }
            stop();
            MessageListActivity.stop_self_typing_indicator_s();
        }
        catch (Exception e)
        {
            Log.i(TAG, "save:EE:" + e.getMessage());
        }
    }

    private void stop()
    {
        try
        {
            final long edited_message = message_db_id;
            // HINT: change this first, the listener of the input looks at it
            message_db_id = NO_MESSAGE;
            activity.findViewById(R.id.chat_edit_bar).setVisibility(View.GONE);
            final EditText input = input();
            input.setText(text_before);
            input.setSelection(input.length());
            text_before = "";
            old_text = "";
            redraw_message(edited_message);
        }
        catch (Exception e)
        {
            Log.i(TAG, "stop:EE:" + e.getMessage());
        }
    }

    private void show_bar()
    {
        final View bar = activity.findViewById(R.id.chat_edit_bar);
        ((TextView) bar.findViewById(R.id.chat_edit_bar_text)).setText(old_text.replace('\n', ' '));
        bar.findViewById(R.id.chat_edit_bar_cancel).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                cancel();
            }
        });
        bar.setVisibility(View.VISIBLE);
    }

    private EditText input()
    {
        return activity.findViewById(R.id.ml_new_message);
    }

    /** The message has another background while it is edited. */
    private static void redraw_message(final long message_db_id_)
    {
        if ((MainActivity.message_list_fragment != null) && (MainActivity.message_list_fragment.adapter != null))
        {
            MainActivity.message_list_fragment.adapter.redraw_item(message_db_id_);
        }
    }

    private static void open_keyboard(final EditText input)
    {
        input.requestFocus();
        input.postDelayed(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    final InputMethodManager keyboard = (InputMethodManager) input.getContext().getSystemService(
                            Context.INPUT_METHOD_SERVICE);
                    keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                }
                catch (Exception e)
                {
                    Log.i(TAG, "open_keyboard:EE:" + e.getMessage());
                }
            }
        }, KEYBOARD_DELAY_MS);
    }
}
