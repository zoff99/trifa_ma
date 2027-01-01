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

import com.zoffcc.applications.sorm.FriendList;
import com.zoffcc.applications.sorm.Message;
import com.zoffcc.applications.sorm.MessageEdit;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;

import static com.zoffcc.applications.trifa.MainActivity.main_handler_s;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_EDIT_ACTION.NOTIFICATION_EDIT_ACTION_ADD;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_TYPE_TEXT;
import static com.zoffcc.applications.trifa.ToxVars.TOX_CAPABILITY_MSGV2_CORRECT;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_KIND.TOX_FILE_KIND_MESSAGEV2_ALTER;
import static com.zoffcc.applications.trifa.ToxVars.TOX_HASH_LENGTH;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MESSAGEV2_ALTER_TYPE_CORRECT;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MESSAGEV2_MAX_TEXT_LENGTH;

/**
 * Editing of msgV2 text messages (MessageV2 "correct").
 * <p>
 * Every edit is saved in the table MessageEdit. "Message.text" always has the
 * newest text. At the first edit the original text is also saved in
 * MessageEdit, in that row "msg_id_hash" and "alter_id_hash" are the same.
 */
final class HelperMessageEdit
{
    private static final String TAG = "trifa.Hlp.MsgEdit";

    private static final int DIRECTION_RECEIVED = 0;
    private static final int DIRECTION_SENT = 1;
    private static final int MSG_VERSION_V2 = 1;
    private static final int MAX_RESEND_PER_ROUND = 10;
    private static final int MS_PER_SEC = 1000;
    private static final int MSG_TYPE_DIRECT = 1;
    private static final int MSG_TYPE_RECEIPT_UNKNOWN = 4;

    // the user can delete a message while an edit for it comes in
    private static final Object EDIT_LOCK = new Object();

    // HINT: filled by the UI, emptied by the tox thread
    private static final ConcurrentLinkedQueue<NewText> new_texts = new ConcurrentLinkedQueue<>();

    /** The user wants to change the text of this message. */
    private static final class NewText
    {
        final long message_db_id;
        final String text;

        NewText(final long message_db_id_, final String text_)
        {
            message_db_id = message_db_id_;
            text = text_;
        }
    }

    private HelperMessageEdit()
    {
    }

    /**
     * Can the user edit this message now? Only own text messages that are sent as msgV2, and
     * only if the friend can use edits. A message that was not sent yet can always be edited.
     */
    static boolean can_edit_message(final long message_db_id)
    {
        try
        {
            final Message message = DBHelperMessage.__db__get_message_by_id_row(message_db_id);
            if ((message.direction != DIRECTION_SENT) || (message.msg_version != MSG_VERSION_V2) ||
                (message.TRIFA_MESSAGE_TYPE != TRIFA_MSG_TYPE_TEXT.value))
            {
                return false;
            }
            return is_not_sent_yet(message) || friend_can_use_edits(message.tox_friendpubkey);
        }
        catch (Exception e)
        {
            Log.i(TAG, "can_edit_message:EE:" + e.getMessage());
            return false;
        }
    }

    /**
     * How long can the new text of this message be? An edit is always only one message.
     * A message that was not sent yet is sent later as a normal message, so there it depends on the friend.
     */
    static int max_text_bytes(final long message_db_id)
    {
        final Message message = DBHelperMessage.__db__get_message_by_id_row(message_db_id);
        if (is_not_sent_yet(message))
        {
            return HelperGeneric.max_text_bytes_for_friend(message.tox_friendpubkey);
        }
        return TOX_MESSAGEV2_MAX_TEXT_LENGTH;
    }

    /**
     * Changes the text of an own message. Can be called from the UI, the work is done in the tox
     * thread.
     *
     * @return false if this is not possible, also if the new text is too long: an edit is always
     * only one message and never split
     */
    static boolean edit_message(final long message_db_id, final String new_text)
    {
        final int length_in_bytes = new_text.getBytes(StandardCharsets.UTF_8).length;
        if ((new_text.trim().isEmpty()) || (!can_edit_message(message_db_id)) ||
            (length_in_bytes > max_text_bytes(message_db_id)))
        {
            return false;
        }
        new_texts.add(new NewText(message_db_id, new_text));
        return true;
    }

    /** HINT: only for the tox thread. It is called very often, almost always there is nothing to do. */
    // FLOW msg-out | out | proc | send the edits that the user has made
    static void send_new_edits()
    {
        NewText new_text = new_texts.poll();
        while (new_text != null)
        {
            try
            {
                use_new_text(new_text);
            }
            catch (Exception e)
            {
                Log.i(TAG, "send_new_edits:EE:" + e.getMessage());
            }
            new_text = new_texts.poll();
        }
    }

    private static void use_new_text(final NewText new_text)
    {
        final MessageEdit edit;
        synchronized (EDIT_LOCK)
        {
            final Message message = DBHelperMessage.__db__get_message_by_id_row(new_text.message_db_id);
            if (new_text.text.equals(message.text))
            {
                return;
            }

            if (is_not_sent_yet(message))
            {
                // just send it with the new text later
                show_new_text(message, new_text.text);
                return;
            }

            edit = make_edit(message, new_text.text);
            if (edit == null)
            {
                return;
            }
            save_edit(edit);
            use_newest_edit(edit.tox_friendpubkey, edit.direction, edit.alter_id_hash);
        }
        send_edit(edit);
        wake_up_friend(edit.tox_friendpubkey);
    }

    /**
     * Only once for every edit or reaction, not when it is sent again. If the friend has a relay then
     * the relay wakes him up. This is the same as for new messages.
     */
    // FLOW push | out | proc | an edit or reaction triggers wake-up push to friend
    static void wake_up_friend(final String friend_pubkey)
    {
        final long friend_number = HelperFriend.tox_friend_by_public_key__wrapper(friend_pubkey);
        if ((HelperFriend.is_friend_online_real(friend_number) == 0) &&
            (HelperRelay.get_relay_for_friend(friend_pubkey) == null))
        {
            HelperFriend.friend_call_push_url(friend_pubkey, System.currentTimeMillis());
        }
    }

    private static MessageEdit make_edit(final Message message, final String new_text)
    {
        final ByteBuffer alter_id = HelperGeneric.hexstring_to_bytebuffer(message.msg_id_hash);
        final byte[] text_bytes = new_text.getBytes(StandardCharsets.UTF_8);
        final ByteBuffer text_buffer = ByteBuffer.allocateDirect(text_bytes.length);
        text_buffer.put(text_bytes);

        // HINT: the edit with the newest time wins. If the clock of this phone was changed,
        //       then the new edit must still be newer than the last one
        long time_ms = System.currentTimeMillis();
        final MessageEdit last_edit = DBHelperMessageEdit.__db__get_newest_message_edit_by_friend_direction_and_alter_id(
                message.tox_friendpubkey, message.direction, message.msg_id_hash);
        if (last_edit != null)
        {
            time_ms = Math.max(time_ms, (last_edit.ts_sec * MS_PER_SEC) + last_edit.ts_ms + 1);
        }

        final long raw_size = MainActivity.tox_messagev2_size(text_bytes.length, TOX_FILE_KIND_MESSAGEV2_ALTER.value,
                                                              TOX_MESSAGEV2_ALTER_TYPE_CORRECT);
        final ByteBuffer raw_buffer = ByteBuffer.allocateDirect((int) raw_size);
        final ByteBuffer edit_id = ByteBuffer.allocateDirect(TOX_HASH_LENGTH);
        final long raw_length = MainActivity.tox_messagev2_correct_wrap(text_buffer, text_bytes.length, alter_id,
                                                                        time_ms / MS_PER_SEC, time_ms % MS_PER_SEC,
                                                                        raw_buffer, edit_id);
        if (raw_length < 1)
        {
            Log.i(TAG, "make_edit: error " + raw_length);
            return null;
        }

        final MessageEdit edit = new MessageEdit();
        edit.tox_friendpubkey = message.tox_friendpubkey;
        edit.direction = message.direction;
        edit.alter_id_hash = message.msg_id_hash;
        edit.msg_id_hash = HelperGeneric.bytebuffer_to_hexstring(edit_id, true);
        edit.ts_sec = time_ms / MS_PER_SEC;
        edit.ts_ms = time_ms % MS_PER_SEC;
        edit.text = new_text;
        edit.raw_msgv2_bytes = HelperGeneric.bytebuffer_to_hexstring(raw_buffer, true);
        return edit;
    }

    /**
     * Sends an edit to the friend, or to his relay if he is offline.
     *
     * @return false if that is not possible now. It is sent again later until we get a receipt
     */
    // FLOW msg-out | out | nat | tox_util_friend_send_correct_message_v2
    private static boolean send_edit(final MessageEdit edit)
    {
        long receiver_number = HelperFriend.tox_friend_by_public_key__wrapper(edit.tox_friendpubkey);
        if (HelperFriend.is_friend_online_real(receiver_number) == 0)
        {
            if (edit.msg_at_relay)
            {
                return false;
            }
            final String relay_pubkey = HelperRelay.get_relay_for_friend(edit.tox_friendpubkey);
            if (relay_pubkey == null)
            {
                return false;
            }
            receiver_number = HelperFriend.tox_friend_by_public_key__wrapper(relay_pubkey);
        }

        // HINT: this is also not 1 if the friend (or relay) is offline
        if (MainActivity.tox_util_friend_can_correct_message_v2(receiver_number) != 1)
        {
            return false;
        }

        final ByteBuffer raw_buffer = HelperGeneric.hexstring_to_bytebuffer(edit.raw_msgv2_bytes);
        if (raw_buffer == null)
        {
            return false;
        }
        return MainActivity.tox_util_friend_send_correct_message_v2(receiver_number, raw_buffer,
                                                                    raw_buffer.capacity()) == 0;
    }

    /** Sends all edits without a receipt again, the oldest first. HINT: only for the tox thread. */
    static void resend_edits()
    {
        try
        {
            final List<MessageEdit> edits = DBHelperMessageEdit.__db__list_message_edits_by_direction_and_read_sorted(
                    DIRECTION_SENT, false);
            int sent_count = 0;
            for (MessageEdit edit : edits)
            {
                if (send_edit(edit))
                {
                    sent_count++;
                }
                if (sent_count >= MAX_RESEND_PER_ROUND)
                {
                    break;
                }
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "resend_edits:EE:" + e.getMessage());
        }
    }

    private static boolean is_not_sent_yet(final Message message)
    {
        return (message.msg_id_hash == null) || (message.msg_id_hash.isEmpty());
    }

    private static boolean friend_can_use_edits(final String friend_pubkey)
    {
        final long friend_number = HelperFriend.tox_friend_by_public_key__wrapper(friend_pubkey);
        if (HelperFriend.is_friend_online_real(friend_number) != 0)
        {
            return MainActivity.tox_util_friend_can_correct_message_v2(friend_number) == 1;
        }

        // the friend is offline. use what was saved when he was online the last time
        final FriendList friend = HelperFriend.main_get_friend(friend_pubkey);
        return (friend != null) && ((friend.capabilities & TOX_CAPABILITY_MSGV2_CORRECT) != 0);
    }

    /**
     * We got a msgV2 receipt.
     *
     * @param sender_pubkey the friend, or the relay that keeps the edit for him until he is online
     * @return true if it was for an edit or a reaction
     */
    // FLOW receipt-in | in | db | receipt for an own edit -> MessageEdit
    static boolean receipt_for_edit(final String sender_pubkey, final String edit_id_hash)
    {
        try
        {
            if (is_waiting_for_receipt(sender_pubkey, edit_id_hash))
            {
                DBHelperMessageEdit.__db__set_message_edit_read_by_friend_direction_and_hash(
                        sender_pubkey, DIRECTION_SENT, edit_id_hash);
                show_receipt(sender_pubkey, edit_id_hash);
                return true;
            }

            final FriendList friend = HelperRelay.get_friend_for_relay(sender_pubkey);
            if ((friend != null) && (is_waiting_for_receipt(friend.tox_public_key_string, edit_id_hash)))
            {
                DBHelperMessageEdit.__db__set_message_edit_at_relay_by_friend_direction_and_hash(
                        friend.tox_public_key_string, DIRECTION_SENT, edit_id_hash);
                show_receipt(friend.tox_public_key_string, edit_id_hash);
                return true;
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "receipt_for_edit:EE:" + e.getMessage());
        }
        return HelperMessageReaction.receipt_for_reaction(sender_pubkey, edit_id_hash);
    }

    /** Redraws the message in the message list, it can have a new check mark now. */
    private static void show_receipt(final String friend_pubkey, final String edit_id_hash)
    {
        MessageEditMarks.forget();
        final MessageEdit edit = DBHelperMessageEdit.__db__get_message_edit_by_friend_direction_and_hash(
                friend_pubkey, DIRECTION_SENT, edit_id_hash);
        if (edit == null)
        {
            return;
        }
        final List<Message> messages = DBHelperMessage.__db__list_messages_by_friend_direction_hash_and_type(
                friend_pubkey, DIRECTION_SENT, edit.alter_id_hash, TRIFA_MSG_TYPE_TEXT.value);
        if ((messages != null) && (!messages.isEmpty()))
        {
            redraw_message(messages.get(0));
        }
    }

    private static boolean is_waiting_for_receipt(final String friend_pubkey, final String edit_id_hash)
    {
        return DBHelperMessageEdit.__db__count_message_edits_by_friend_direction_hash_and_read(
                friend_pubkey, DIRECTION_SENT, edit_id_hash, false) > 0;
    }

    /**
     * A friend has sent a new text for one of his older messages.
     *
     * @return true if the friend should get a receipt. false if the edit could
     * not be saved, then the friend sends it again later
     */
    // FLOW msg-in | in | db | save an edit of a friend -> MessageEdit/Message
    static boolean receive_edit(final String friend_pubkey, final byte[] raw_message)
    {
        if (raw_message.length < TOX_HASH_LENGTH)
        {
            // it has no id, so there can not be a receipt for it
            return false;
        }

        try
        {
            final ByteBuffer raw_buffer = ByteBuffer.allocateDirect(raw_message.length);
            raw_buffer.put(raw_message);
            final ByteBuffer alter_id = ByteBuffer.allocateDirect(TOX_HASH_LENGTH);
            final ByteBuffer text_buffer = ByteBuffer.allocateDirect(raw_message.length);

            final int alter_id_result = MainActivity.tox_messagev2_get_message_alter_id(raw_buffer, raw_message.length,
                                                                                         alter_id);
            final long text_length = MainActivity.tox_messagev2_get_message_text(raw_buffer, raw_message.length, 1,
                                                                                 TOX_MESSAGEV2_ALTER_TYPE_CORRECT,
                                                                                 text_buffer);
            if ((alter_id_result != 0) || (text_length < 1))
            {
                Log.i(TAG, "receive_edit: this edit is broken, ignore it");
                return true;
            }

            final byte[] text_bytes = new byte[(int) text_length];
            text_buffer.rewind();
            text_buffer.get(text_bytes);

            final MessageEdit edit = new MessageEdit();
            edit.tox_friendpubkey = friend_pubkey.toUpperCase(Locale.ROOT);
            edit.direction = DIRECTION_RECEIVED;
            edit.alter_id_hash = HelperGeneric.bytebuffer_to_hexstring(alter_id, true);
            // HINT: the raw message starts with the id of the edit
            edit.msg_id_hash = HelperGeneric.bytesToHex(raw_message, 0, TOX_HASH_LENGTH);
            edit.ts_sec = MainActivity.tox_messagev2_get_ts_sec(raw_buffer);
            edit.ts_ms = MainActivity.tox_messagev2_get_ts_ms(raw_buffer);
            edit.rcvd_timestamp = System.currentTimeMillis();
            edit.text = new String(text_bytes, StandardCharsets.UTF_8);

            final Message message_with_new_text;
            synchronized (EDIT_LOCK)
            {
                message_with_new_text = save_edit(edit) ?
                                        use_newest_edit(edit.tox_friendpubkey, edit.direction, edit.alter_id_hash) :
                                        null;
            }
            if (message_with_new_text != null)
            {
                notify_about_edit(message_with_new_text);
            }
            return true;
        }
        catch (Exception e)
        {
            Log.i(TAG, "receive_edit:EE:" + e.getMessage());
            return false;
        }
    }

    /** Our own relay has sent us an edit or a reaction that a friend has made while we were offline. */
    // FLOW toxproxy | in | proc | edit or reaction of a friend, forwarded by our Toxproxy
    static void receive_edit_from_own_relay(final long relay_number, final byte[] raw_data, final long raw_data_length,
                                            final ByteBuffer sync_id_buffer, final String friend_pubkey)
    {
        // HINT: an edit from somebody who is not a friend is ignored, but the relay
        //       still needs the receipt. or else it will send us this edit forever
        final long friend_number = HelperFriend.tox_friend_by_public_key__wrapper(friend_pubkey);
        if ((friend_number > -1) && (raw_data_length >= TOX_HASH_LENGTH) && (raw_data_length <= raw_data.length))
        {
            // HINT: the array can be larger than the edit
            final byte[] raw_edit = Arrays.copyOf(raw_data, (int) raw_data_length);
            final boolean is_done = HelperMessageReaction.is_reaction(raw_edit) ?
                                    HelperMessageReaction.receive_reaction(friend_pubkey, raw_edit) :
                                    receive_edit(friend_pubkey, raw_edit);
            if (!is_done)
            {
                return;
            }
            send_edit_receipt(friend_number, raw_edit);
        }
        HelperFriend.send_friend_msg_receipt_v2_wrapper(relay_number, MSG_TYPE_RECEIPT_UNKNOWN, sync_id_buffer,
                                                        System.currentTimeMillis() / MS_PER_SEC);
    }

    /**
     * Tells the friend that we have his edit. If he is offline, he gets the
     * receipt when he sends the edit again.
     */
    // FLOW receipt-out | out | proc | receipt for an edit of a friend
    static void send_edit_receipt(final long friend_number, final byte[] raw_message)
    {
        final ByteBuffer edit_id = ByteBuffer.allocateDirect(TOX_HASH_LENGTH);
        edit_id.put(raw_message, 0, TOX_HASH_LENGTH);
        HelperFriend.send_friend_msg_receipt_v2_wrapper(friend_number, MSG_TYPE_DIRECT, edit_id,
                                                        System.currentTimeMillis() / MS_PER_SEC);
    }

    /**
     * We have just saved a new message. An edit can be faster than its message, for example
     * if the message comes from our relay and the edit directly from the friend.
     */
    static void use_waiting_edits(final String friend_pubkey, final String message_id_hash)
    {
        try
        {
            synchronized (EDIT_LOCK)
            {
                use_newest_edit(friend_pubkey.toUpperCase(Locale.ROOT), DIRECTION_RECEIVED, message_id_hash);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "use_waiting_edits:EE:" + e.getMessage());
        }
    }

    /** The user has deleted a message. HINT: call this after the message is deleted, not before. */
    static void delete_edits_of_message(final Message message)
    {
        if ((message.msg_id_hash == null) || (message.msg_id_hash.isEmpty()))
        {
            // not a msgV2 message, or it was not sent yet. so there are no edits
            return;
        }

        synchronized (EDIT_LOCK)
        {
            DBHelperMessageEdit.__db__delete_message_edits_by_friend_direction_and_alter_id(
                    message.tox_friendpubkey, message.direction, message.msg_id_hash);
        }
    }

    /** All messages of this friend were deleted. HINT: call this after the messages are deleted, not before. */
    static void delete_edits_of_friend(final String friend_pubkey)
    {
        synchronized (EDIT_LOCK)
        {
            DBHelperMessageEdit.__db__delete_message_edits_by_friend_pubkey(friend_pubkey);
        }
    }

    /**
     * Saves an edit. The same edit is saved only once, even if we get it from
     * the friend and also from our relay.
     *
     * @return false if we already have it
     */
    private static boolean save_edit(final MessageEdit edit)
    {
        final int already_saved = DBHelperMessageEdit.__db__count_message_edits_by_friend_direction_and_hash(
                edit.tox_friendpubkey, edit.direction, edit.msg_id_hash);
        if (already_saved > 0)
        {
            return false;
        }
        DBHelperMessageEdit.__db__insert_message_edit(edit);
        MessageEditMarks.forget();
        return true;
    }

    /**
     * Shows the newest text of a message, if there are edits for it.
     * <p>
     * HINT: does nothing if we do not have the message. It can still come later,
     * or the user has deleted it.
     *
     * @return the message if it has a new text now, or null
     */
    private static Message use_newest_edit(final String friend_pubkey, final int direction, final String message_id_hash)
    {
        final MessageEdit newest_edit = DBHelperMessageEdit.__db__get_newest_message_edit_by_friend_direction_and_alter_id(
                friend_pubkey, direction, message_id_hash);
        if (newest_edit == null)
        {
            return null;
        }

        // HINT: files have no text that can be edited
        final List<Message> messages = DBHelperMessage.__db__list_messages_by_friend_direction_hash_and_type(
                friend_pubkey, direction, message_id_hash, TRIFA_MSG_TYPE_TEXT.value);
        if ((messages == null) || (messages.isEmpty()))
        {
            return null;
        }

        final Message message = messages.get(0);
        final boolean is_new_text = !newest_edit.text.equals(message.text);
        save_original_text(message);
        show_new_text(message, newest_edit.text);
        return is_new_text ? message : null;
    }

    /**
     * A friend has changed a message: the user gets the same notification as for a new message,
     * and the message counts as unread again.
     */
    // FLOW msg-in | in | ui | notification for an edit of a friend
    private static void notify_about_edit(final Message message)
    {
        try
        {
            final MessageListActivity open_chat = MainActivity.message_list_activity;
            final long friend_number = HelperFriend.tox_friend_by_public_key__wrapper(message.tox_friendpubkey);
            if ((open_chat != null) && (open_chat.get_current_friendnum() == friend_number))
            {
                // the user sees it already
                return;
            }
            if (message.is_new)
            {
                // the user has not read this message yet, so there was already a notification for it
                return;
            }

            message.is_new = true;
            DBHelperMessage.__db__set_message_is_new_by_id(message.id, true);
            // update the number of unread messages in the friend list
            HelperFriend.add_all_friends_clear_wrapper(0);

            final FriendList friend = HelperFriend.main_get_friend(message.tox_friendpubkey);
            if ((friend != null) && (!friend.notification_silent))
            {
                HelperMsgNotification.change_msg_notification(
                        NOTIFICATION_EDIT_ACTION_ADD.value, message.tox_friendpubkey,
                        HelperFriend.get_friend_name_from_pubkey(message.tox_friendpubkey), message.text);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "notify_about_edit:EE:" + e.getMessage());
        }
    }

    /** Before the text of a message is changed for the first time, the original text is saved. */
    private static void save_original_text(final Message message)
    {
        final MessageEdit original = new MessageEdit();
        original.tox_friendpubkey = message.tox_friendpubkey;
        original.direction = message.direction;
        original.alter_id_hash = message.msg_id_hash;
        original.msg_id_hash = message.msg_id_hash;
        original.ts_sec = message.sent_timestamp / MS_PER_SEC;
        original.ts_ms = message.sent_timestamp % MS_PER_SEC;
        original.rcvd_timestamp = message.rcvd_timestamp;
        original.text = (message.text == null) ? "" : message.text;
        // this is never sent again
        original.read = true;
        save_edit(original);
    }

    private static void show_new_text(final Message message, final String new_text)
    {
        DBHelperMessage.__db__set_message_text_by_id(message.id, new_text);
        message.text = new_text;
        redraw_message(message);
    }

    static void redraw_message(final Message message)
    {
        if (main_handler_s == null)
        {
            return;
        }
        main_handler_s.post(new Runnable()
        {
            @Override
            public void run()
            {
                HelperMessage.update_single_message(message, true);
            }
        });
    }
}
