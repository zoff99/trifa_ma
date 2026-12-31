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
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.zoffcc.applications.sorm.Message;
import com.zoffcc.applications.sorm.MessageEdit;

import java.util.List;

/**
 * The part of the message info sheet that is only there for edited messages:
 * the time of the newest edit, and all earlier texts (the original text is first).
 */
final class MessageInfoEdits
{
    private static final String TAG = "trifa.MsgInfoEdits";

    // a friend can edit a message very often. only the newest edits are shown, and the original text
    private static final int EDITS_SHOWN_MAX = 50;
    private static final int MS_PER_SEC = 1000;

    private final Context context;
    private final LinearLayout rows;
    private final int mark;
    // the newest edit is first
    private final List<MessageEdit> edits;
    private final MessageEdit original;

    MessageInfoEdits(final Context context_, final LinearLayout rows_, final Message message)
    {
        context = context_;
        rows = rows_;
        mark = MessageEditMarks.get(message);
        if (mark == MessageEditMarks.NOT_EDITED)
        {
            edits = null;
            original = null;
            return;
        }
        edits = DBHelperMessageEdit.__db__list_newest_message_edits_by_friend_direction_and_alter_id(
                message.tox_friendpubkey, message.direction, message.msg_id_hash, EDITS_SHOWN_MAX);
        // HINT: the original text is saved with the id of the message
        original = DBHelperMessageEdit.__db__get_message_edit_by_friend_direction_and_hash(
                message.tox_friendpubkey, message.direction, message.msg_id_hash);
    }

    private boolean is_edited()
    {
        return (edits != null) && (!edits.isEmpty());
    }

    /** The row "Edited" with the time of the newest edit. */
    void add_time_row()
    {
        try
        {
            if (!is_edited())
            {
                return;
            }

            String value = UiFormat.long_date_time_format_or_empty(time_of(edits.get(0)));
            if (mark == MessageEditMarks.EDIT_NOT_DELIVERED)
            {
                value = value + "\n" + context.getString(R.string.chat_info_via_none);
            }
            else if (mark == MessageEditMarks.EDIT_AT_RELAY)
            {
                value = value + "\n" + context.getString(R.string.chat_relayed);
            }
            ChatMessageSheet.add_info_row(context, rows, R.string.chat_info_edited, value);
        }
        catch (Exception e)
        {
            Log.i(TAG, "add_time_row:EE:" + e.getMessage());
        }
    }

    void add_earlier_versions()
    {
        try
        {
            if (!is_edited())
            {
                return;
            }

            final View part = LayoutInflater.from(context).inflate(R.layout.chat_sheet_versions, rows, false);
            final LinearLayout version_rows = part.findViewById(R.id.chat_versions_rows);
            if (original != null)
            {
                add_version(version_rows, original);
            }
            // the text of the newest edit is the text of the message, so it is not an earlier version
            for (int i = edits.size() - 1; i > 0; i--)
            {
                add_version(version_rows, edits.get(i));
            }
            rows.addView(part);
        }
        catch (Exception e)
        {
            Log.i(TAG, "add_earlier_versions:EE:" + e.getMessage());
        }
    }

    private void add_version(final LinearLayout version_rows, final MessageEdit version)
    {
        final View row = LayoutInflater.from(context).inflate(R.layout.chat_sheet_version_row, version_rows, false);
        ((TextView) row.findViewById(R.id.chat_version_text)).setText(version.text);
        // with the date, a message can be edited many days later
        ((TextView) row.findViewById(R.id.chat_version_time)).setText(
                UiFormat.long_date_time_format_or_empty(time_of(version)));
        version_rows.addView(row);
    }

    private static long time_of(final MessageEdit version)
    {
        return (version.ts_sec * MS_PER_SEC) + version.ts_ms;
    }
}
