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

import android.util.Log;

import com.zoffcc.applications.sorm.Message;
import com.zoffcc.applications.sorm.MessageEdit;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tells the message list which messages of a friend were edited.
 * <p>
 * All edits of the open chat are loaded once, so that the database is not
 * needed again for every row of the list.
 */
final class MessageEditMarks
{
    private static final String TAG = "trifa.MsgEditMarks";

    static final int NOT_EDITED = 0;
    static final int EDIT_DELIVERED = 1;
    static final int EDIT_AT_RELAY = 2;
    static final int EDIT_NOT_DELIVERED = 3;

    private static final int DIRECTION_RECEIVED = 0;

    // which friend the marks belong to, null: load them again
    private static String friend_pubkey = null;
    private static final Map<String, Integer> marks = new HashMap<>();

    private MessageEditMarks()
    {
    }

    /** Call this after the edits in the database have changed. */
    static synchronized void forget()
    {
        friend_pubkey = null;
        marks.clear();
    }

    /** What happened to the newest edit of this message? */
    static synchronized int get(final Message message)
    {
        try
        {
            if ((message.msg_id_hash == null) || (message.msg_id_hash.isEmpty()))
            {
                // not a msgV2 message, or it was not sent yet
                return NOT_EDITED;
            }

            if (!message.tox_friendpubkey.equals(friend_pubkey))
            {
                load(message.tox_friendpubkey);
            }

            final Integer mark = marks.get(key(message.direction, message.msg_id_hash));
            if (mark == null)
            {
                return NOT_EDITED;
            }
            return mark;
        }
        catch (Exception e)
        {
            Log.i(TAG, "get:EE:" + e.getMessage());
            return NOT_EDITED;
        }
    }

    private static void load(final String new_friend_pubkey)
    {
        forget();
        // the oldest edit is first, so in the end only the newest edit of each message is left
        final List<MessageEdit> edits = DBHelperMessageEdit.__db__list_message_edit_states_by_friend_sorted(
                new_friend_pubkey);
        for (MessageEdit edit : edits)
        {
            // HINT: when both are the same, then it is the original text and not an edit
            if (!edit.msg_id_hash.equals(edit.alter_id_hash))
            {
                marks.put(key(edit.direction, edit.alter_id_hash), mark_of(edit));
            }
        }
        friend_pubkey = new_friend_pubkey;
    }

    private static int mark_of(final MessageEdit edit)
    {
        if ((edit.direction == DIRECTION_RECEIVED) || (edit.read))
        {
            return EDIT_DELIVERED;
        }
        if (edit.msg_at_relay)
        {
            return EDIT_AT_RELAY;
        }
        return EDIT_NOT_DELIVERED;
    }

    private static String key(final int direction, final String message_id_hash)
    {
        return direction + ":" + message_id_hash;
    }
}
