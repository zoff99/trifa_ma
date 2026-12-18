package com.zoffcc.applications.trifa;

import android.util.Log;
import com.zoffcc.applications.sorm.ConferenceMessage;
import com.zoffcc.applications.sorm.FriendList;
import com.zoffcc.applications.sorm.Message;
import java.nio.ByteBuffer;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperFriend.update_friend_msgv3_capability;
import static com.zoffcc.applications.trifa.HelperMessage.process_msgv3_high_level_ack;
import static com.zoffcc.applications.trifa.HelperMsgNotification.change_msg_notification;
import static com.zoffcc.applications.trifa.TRIFAGlobals.NOTIFICATION_EDIT_ACTION.NOTIFICATION_EDIT_ACTION_ADD;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_TYPE_TEXT;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_RESUME;
import static com.zoffcc.applications.trifa.ToxVars.TOX_HASH_LENGTH;
import static com.zoffcc.applications.trifa.ToxVars.TOX_MESSAGE_TYPE.TOX_MESSAGE_TYPE_HIGH_LEVEL_ACK;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * Handles incoming text messages (msgV1, msgV2 direct and relayed) and saves
 * them in the database.
 * <p>
 * Moved out of HelperGeneric to keep that class smaller.
 */
public class IncomingTextMessages
{
    private static final String TAG = "trifa.IncomingTextMessages";

    private static final int VALUE_1000 = 1000;

    /** Part of HelperGeneric.conference_message_add_from_sync(): saves a synced conference message. */
    static void save_synced_conference_message(final String peer_pubkey, final String message, final long sent_timestamp_in_ms, final String message_id, final boolean do_notification, final boolean do_badge_update, final String conf_id, final String conference_name)
    {
        try
        {
            ConferenceMessage m = new ConferenceMessage();
            m.is_new = do_badge_update;
            // m.tox_friendnum = friend_number;
            m.tox_peerpubkey = peer_pubkey;
            m.direction = 0; // msg received
            m.TOX_MESSAGE_TYPE = 0;
            m.read = false;
            m.tox_peername = null;
            m.conference_identifier = conf_id;
            m.TRIFA_MESSAGE_TYPE = TRIFA_MSG_TYPE_TEXT.value;
            m.sent_timestamp = sent_timestamp_in_ms;
            m.rcvd_timestamp = System.currentTimeMillis();
            m.text = message;
            m.message_id_tox = message_id;
            m.was_synced = true;

            try
            {
                m.tox_peername = HelperConference.tox_conference_peer_get_name__wrapper(m.conference_identifier,
                                                                                        m.tox_peerpubkey);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            if (MainActivity.conference_message_list_activity != null)
            {
                if (MainActivity.conference_message_list_activity.get_current_conf_id().equals(conf_id))
                {
                    HelperConference.insert_into_conference_message_db(m, true);
                }
                else
                {
                    HelperConference.insert_into_conference_message_db(m, false);
                }
            }
            else
            {
                HelperConference.insert_into_conference_message_db(m, false);  // kept for side effects (was assigned to unused variable "new_msg_id")
                // Log.i(TAG, "conference_message_add_from_sync:new_msg_id=" + new_msg_id);
            }

            // HelperConference.update_single_conference_in_friendlist_view(conf_temp);
            HelperFriend.add_all_friends_clear_wrapper(0);

            if (do_notification)
            {
                change_msg_notification(NOTIFICATION_EDIT_ACTION_ADD.value, m.conference_identifier, conference_name, m.text);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- extracted from HelperGeneric.receive_incoming_message(else branch) ----
    static void handleMsgV2Relay(int msg_type, long friend_number, String friend_message_text_utf8, byte[] raw_message, long raw_message_length, String original_sender_pubkey)
    {
        if (msg_type == 1)
                {
            handleMsgV2Direct(msg_type, friend_number, friend_message_text_utf8, raw_message, raw_message_length);
        }
                else
        {
            handleMsgV2Relayed(msg_type, friend_message_text_utf8, raw_message, raw_message_length, original_sender_pubkey);
        }
    }

    // ---- extracted from handleMsgV2Relay (else branch) ----
    private static void handleMsgV2Relayed(int msg_type, String friend_message_text_utf8, byte[] raw_message, long raw_message_length, String original_sender_pubkey)
    {
        if (msg_type == 2)
                        {
                            // msgV2 relay message
                            long friend_number_real_sender = tox_friend_by_public_key__wrapper(original_sender_pubkey);
                            boolean do_notification = true;
                            boolean do_badge_update = true;

                            // Log.i(TAG, "noti_and_badge:001:" + message_list_activity);
                            if (MainActivity.message_list_activity != null)
                            {
                                // Log.i(TAG, "noti_and_badge:002:" + message_list_activity.get_current_friendnum() + ":" + friend_number);
                                if (MainActivity.message_list_activity.get_current_friendnum() == friend_number_real_sender)
                                {
                                    // Log.i(TAG, "noti_and_badge:003:");
                                    // no notifcation and no badge update
                                    do_notification = false;
                                    do_badge_update = false;
                                }
                            }

                            ByteBuffer raw_message_buf = ByteBuffer.allocateDirect((int) raw_message_length);
                            raw_message_buf.put(raw_message, 0, (int) raw_message_length);
                            ByteBuffer msg_id_buffer = ByteBuffer.allocateDirect(TOX_HASH_LENGTH);
                            MainActivity.tox_messagev2_get_message_id(raw_message_buf, msg_id_buffer);
                            long ts_sec = MainActivity.tox_messagev2_get_ts_sec(raw_message_buf);
                            long ts_ms = MainActivity.tox_messagev2_get_ts_ms(raw_message_buf);
                            Log.i(TAG, "receive_incoming_message:TOX_FILE_KIND_MESSAGEV2_SEND:raw_msg=" + HelperGeneric.bytes_to_hex(raw_message));
                            String msg_id_as_hex_string = HelperGeneric.bytesToHex(msg_id_buffer.array(), msg_id_buffer.arrayOffset(),
                                                                     msg_id_buffer.limit());
                            Log.i(TAG, "receive_incoming_message:TOX_FILE_KIND_MESSAGEV2_SEND:MSGv2HASH:2=" + msg_id_as_hex_string);
                            int already_have_message = orma.selectFromMessage().tox_friendpubkeyEq(
                                    HelperFriend.tox_friend_get_public_key__wrapper(friend_number_real_sender)).msg_id_hashEq(
                                    msg_id_as_hex_string).count();

                            long pin_timestamp = System.currentTimeMillis();

                            if (already_have_message > 0)
                            {
                                // it's a double send, ignore it
                                // send message receipt v2, most likely the other party did not get it yet
                                // Log.i(TAG,
                                //      "receive_incoming_message:ACK1:" + get_friend_name_from_num(friend_number_real_sender) + " " +
                                //      msg_id_as_hex_string);
                                // FLOW receipt-out | out | proc | auto read-receipt back to sender on incoming message
                                HelperFriend.send_friend_msg_receipt_v2_wrapper(friend_number_real_sender, msg_type, msg_id_buffer,
                                                                                (pin_timestamp / VALUE_1000));
                                return;
                            }

                            do_notification = save_relayed_and_update_new(msg_type, friend_message_text_utf8, original_sender_pubkey, friend_number_real_sender, do_notification, do_badge_update, msg_id_buffer, ts_sec, ts_ms, msg_id_as_hex_string, pin_timestamp);
                        }
    }

    /** Part of handleMsgV2Relayed(): saves a relayed message and updates the "new" mark. */
    private static boolean save_relayed_and_update_new(final int msg_type, final String friend_message_text_utf8, final String original_sender_pubkey, final long friend_number_real_sender, boolean do_notification, final boolean do_badge_update, final ByteBuffer msg_id_buffer, final long ts_sec, final long ts_ms, final String msg_id_as_hex_string, final long pin_timestamp)
    {
        try
        {
            // add FT message to UI
            Message m = new Message();

            save_relayed_message(msg_type, friend_message_text_utf8, original_sender_pubkey, friend_number_real_sender, do_badge_update, msg_id_buffer, ts_sec, ts_ms, msg_id_as_hex_string, pin_timestamp, m);

            String friendname = null;
            try
            {
                // update "new" status on friendlist fragment
                FriendList f = (FriendList) orma.selectFromFriendList().tox_public_key_stringEq(m.tox_friendpubkey).toList().get(0);
                // HelperFriend.update_single_friend_in_friendlist_view(f);
                HelperFriend.add_all_friends_clear_wrapper(0);

                if (f.notification_silent)
                {
                    do_notification = false;
                }

                if (f.alias_name == null)
                {
                    friendname = f.name;
                }
                else if (f.alias_name.length() < 1)
                {
                    friendname = f.name;
                }
                else
                {
                    friendname = f.alias_name;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
                Log.i(TAG, "update *new* status:EE1:" + e.getMessage());
            }

            if (do_notification)
            {
                change_msg_notification(NOTIFICATION_EDIT_ACTION_ADD.value, m.tox_friendpubkey, friendname, m.text);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return do_notification;
    }

    /** Part of handleMsgV2Relayed(): saves a message that came through a relay. */
    private static void save_relayed_message(final int msg_type, final String friend_message_text_utf8, final String original_sender_pubkey, final long friend_number_real_sender, final boolean do_badge_update, final ByteBuffer msg_id_buffer, final long ts_sec, final long ts_ms, final String msg_id_as_hex_string, final long pin_timestamp, final Message m)
    {
        try
        {
            if (!do_badge_update)
            {
                Log.i(TAG, "noti_and_badge:004a:");
                m.is_new = false;
            }
            else
            {
                Log.i(TAG, "noti_and_badge:004b:");
                m.is_new = true;
            }

            m.tox_friendpubkey = original_sender_pubkey;
            m.direction = 0; // msg received
            m.TOX_MESSAGE_TYPE = 0;
            m.TRIFA_MESSAGE_TYPE = TRIFA_MSG_TYPE_TEXT.value;
            m.filetransfer_id = -1;
            m.filedb_id = -1;
            m.state = TOX_FILE_CONTROL_RESUME.value;
            m.ft_accepted = false;
            m.ft_outgoing_started = false;
            m.ft_outgoing_queued = false;
            m.sent_timestamp = (ts_sec * VALUE_1000); // sent time as unix timestamp -> convert to milliseconds
            m.sent_timestamp_ms = ts_ms; // "ms" part of timestamp (could be just an increasing number)
            m.rcvd_timestamp = pin_timestamp;
            m.rcvd_timestamp_ms = 0;
            m.text = friend_message_text_utf8;
            m.msg_version = 1;
            m.msg_id_hash = msg_id_as_hex_string;
            m.sent_push = 0;
            Log.i(TAG,
                  "receive_incoming_message:TOX_FILE_KIND_MESSAGEV2_SEND:" + HelperGeneric.long_date_time_format(m.rcvd_timestamp));

            if (MainActivity.message_list_activity != null)
            {
                if (MainActivity.message_list_activity.get_current_friendnum() == friend_number_real_sender)
                {
                    HelperMessage.insert_into_message_db(m, true);
                }
                else
                {
                    HelperMessage.insert_into_message_db(m, false);
                }
            }
            else
            {
                HelperMessage.insert_into_message_db(m, false);
            }

            // send message receipt v2 to the relay
            // Log.i(TAG, "receive_incoming_message:ACK2:" + get_friend_name_from_num(friend_number_real_sender) + " " +
            //           msg_id_as_hex_string);
            HelperFriend.send_friend_msg_receipt_v2_wrapper(friend_number_real_sender, msg_type, msg_id_buffer,
                                                            (pin_timestamp / VALUE_1000));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- extracted from handleMsgV2Relay (then branch) ----
    private static void handleMsgV2Direct(int msg_type, long friend_number, String friend_message_text_utf8, byte[] raw_message, long raw_message_length)
    {
        boolean do_notification = true;
        boolean do_badge_update = true;

        // Log.i(TAG, "noti_and_badge:001:" + message_list_activity);
        if (MainActivity.message_list_activity != null)
        {
            // Log.i(TAG, "noti_and_badge:002:" + message_list_activity.get_current_friendnum() + ":" + friend_number);
            if (MainActivity.message_list_activity.get_current_friendnum() == friend_number)
            {
                // Log.i(TAG, "noti_and_badge:003:");
                // no notifcation and no badge update
                do_notification = false;
                do_badge_update = false;
            }
        }

        ByteBuffer raw_message_buf = ByteBuffer.allocateDirect((int) raw_message_length);
        raw_message_buf.put(raw_message, 0, (int) raw_message_length);
        ByteBuffer msg_id_buffer = ByteBuffer.allocateDirect(TOX_HASH_LENGTH);
        MainActivity.tox_messagev2_get_message_id(raw_message_buf, msg_id_buffer);
        long ts_sec = MainActivity.tox_messagev2_get_ts_sec(raw_message_buf);
        long ts_ms = MainActivity.tox_messagev2_get_ts_ms(raw_message_buf);
        String msg_id_as_hex_string = HelperGeneric.bytesToHex(msg_id_buffer.array(), msg_id_buffer.arrayOffset(),
                                                 msg_id_buffer.limit());
        // Log.i(TAG, "TOX_FILE_KIND_MESSAGEV2_SEND:MSGv2HASH:2=" + msg_id_as_hex_string + " len=" +
        //           msg_id_as_hex_string.length());
        int already_have_message = orma.selectFromMessage().tox_friendpubkeyEq(
                HelperFriend.tox_friend_get_public_key__wrapper(friend_number)).msg_id_hashEq(
                msg_id_as_hex_string).count();

        long pin_timestamp = System.currentTimeMillis();

        if (already_have_message > 0)
        {
            // it's a double send, ignore it
            // send message receipt v2, most likely the other party did not get it yet
            // TODO: use received timstamp, not "now" here!
            HelperFriend.send_friend_msg_receipt_v2_wrapper(friend_number, msg_type, msg_id_buffer,
                                                            (pin_timestamp / VALUE_1000));
            return;
        }

        do_notification = save_direct_and_update_new(msg_type, friend_number, friend_message_text_utf8, do_notification, do_badge_update, msg_id_buffer, ts_sec, ts_ms, msg_id_as_hex_string, pin_timestamp);
    }

    /** Part of handleMsgV2Direct(): saves a direct message and updates the "new" mark. */
    private static boolean save_direct_and_update_new(final int msg_type, final long friend_number, final String friend_message_text_utf8, boolean do_notification, final boolean do_badge_update, final ByteBuffer msg_id_buffer, final long ts_sec, final long ts_ms, final String msg_id_as_hex_string, final long pin_timestamp)
    {
        try
        {
            // add FT message to UI
            Message m = new Message();

            save_direct_message(msg_type, friend_number, friend_message_text_utf8, do_badge_update, msg_id_buffer, ts_sec, ts_ms, msg_id_as_hex_string, pin_timestamp, m);
            String friendname = null;
            try
            {
                // update "new" status on friendlist fragment
                FriendList f = (FriendList) orma.selectFromFriendList().tox_public_key_stringEq(m.tox_friendpubkey).toList().get(0);
                // HelperFriend.update_single_friend_in_friendlist_view(f);
                HelperFriend.add_all_friends_clear_wrapper(0);

                if (f.notification_silent)
                {
                    do_notification = false;
                }

                if (f.alias_name == null)
                {
                    friendname = f.name;
                }
                else if (f.alias_name.length() < 1)
                {
                    friendname = f.name;
                }
                else
                {
                    friendname = f.alias_name;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
                Log.i(TAG, "update *new* status:EE1:" + e.getMessage());
            }

            if (do_notification)
            {
                change_msg_notification(NOTIFICATION_EDIT_ACTION_ADD.value, m.tox_friendpubkey, friendname, m.text);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return do_notification;
    }

    /** Part of handleMsgV2Direct(): saves a message that came directly. */
    private static void save_direct_message(final int msg_type, final long friend_number, final String friend_message_text_utf8, final boolean do_badge_update, final ByteBuffer msg_id_buffer, final long ts_sec, final long ts_ms, final String msg_id_as_hex_string, final long pin_timestamp, final Message m)
    {
        try
        {
            if (!do_badge_update)
            {
                Log.i(TAG, "noti_and_badge:004a:");
                m.is_new = false;
            }
            else
            {
                Log.i(TAG, "noti_and_badge:004b:");
                m.is_new = true;
            }

            m.tox_friendpubkey = HelperFriend.tox_friend_get_public_key__wrapper(friend_number);
            m.direction = 0; // msg received
            m.TOX_MESSAGE_TYPE = 0;
            m.TRIFA_MESSAGE_TYPE = TRIFA_MSG_TYPE_TEXT.value;
            m.filetransfer_id = -1;
            m.filedb_id = -1;
            m.state = TOX_FILE_CONTROL_RESUME.value;
            m.ft_accepted = false;
            m.ft_outgoing_started = false;
            m.ft_outgoing_queued = false;
            m.sent_timestamp = (ts_sec * VALUE_1000); // sent time as unix timestamp -> convert to milliseconds
            m.sent_timestamp_ms = ts_ms; // "ms" part of timestamp (could be just an increasing number)
            m.rcvd_timestamp = pin_timestamp;
            m.rcvd_timestamp_ms = 0;
            m.text = friend_message_text_utf8;
            m.msg_version = 1;
            m.msg_id_hash = msg_id_as_hex_string;
            m.sent_push = 0;
            // Log.i(TAG, "TOX_FILE_KIND_MESSAGEV2_SEND:" + HelperGeneric.long_date_time_format(m.rcvd_timestamp));

            if (MainActivity.message_list_activity != null)
            {
                if (MainActivity.message_list_activity.get_current_friendnum() == friend_number)
                {
                    HelperMessage.insert_into_message_db(m, true);
                }
                else
                {
                    HelperMessage.insert_into_message_db(m, false);
                }
            }
            else
            {
                HelperMessage.insert_into_message_db(m, false);
            }

            HelperFriend.send_friend_msg_receipt_v2_wrapper(friend_number, msg_type, msg_id_buffer,
                                                            (pin_timestamp / VALUE_1000));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- extracted from HelperGeneric.receive_incoming_message(then branch) ----
    static void handleMsgV1Text(int tox_message_type, long friend_number, String friend_message_text_utf8, byte[] msgV3hash_bin, long message_timestamp)
    {
        // msgV1 text only message
        // Log.i(TAG, "friend_message:friend:" + friend_number + " msgV3hash:" + msgV3hash_bin);

        String msgV3hash_hex_string = null;
        if (msgV3hash_bin != null)
        {
            msgV3hash_hex_string = HelperGeneric.bytesToHex(msgV3hash_bin, 0, msgV3hash_bin.length);

            int got_messages = orma.selectFromMessage().tox_friendpubkeyEq(
                    HelperFriend.tox_friend_get_public_key__wrapper(friend_number)).directionEq(0).msg_idv3_hashEq(
                    msgV3hash_hex_string).count();

            // Log.i(TAG, "friend_message:friend:" + friend_number + " msgV3hash_hex_string:" + msgV3hash_hex_string +
            //           " got_messages=" + got_messages);

            if (got_messages > 0)
            {
                // HINT: we already have received a message with this hash
                // still send the msgV3 high level ACK, and then ignore
                HelperMessage.send_msgv3_high_level_ack(friend_number, msgV3hash_hex_string);
                return;
            }
        }

        if (tox_message_type == TOX_MESSAGE_TYPE_HIGH_LEVEL_ACK.value)
        {
            // TODO: ack message in database and update messagelist UI
            process_msgv3_high_level_ack(friend_number, msgV3hash_hex_string, message_timestamp);
            return;
        }

        update_msgv3_capability(friend_number, msgV3hash_bin, msgV3hash_hex_string);

        // if message list for this friend is open, then don't do notification and "new" badge
        boolean do_notification = true;
        boolean do_badge_update = true;

        // Log.i(TAG, "noti_and_badge:001:" + message_list_activity);
        if (MainActivity.message_list_activity != null)
        {
            // Log.i(TAG, "noti_and_badge:002:" + message_list_activity.get_current_friendnum() + ":" + friend_number);
            if (MainActivity.message_list_activity.get_current_friendnum() == friend_number)
            {
                // Log.i(TAG, "noti_and_badge:003:");
                // no notifcation and no badge update
                do_notification = false;
                do_badge_update = false;
            }
        }

        Message m = new Message();

        long db_result = save_v1_message_to_db(friend_number, friend_message_text_utf8, message_timestamp, msgV3hash_hex_string, do_badge_update, m);

        if (db_result == -1)
        {
            // error on inserting message into db, most likely msgV3 double message
            return;
        }

        do_notification = update_new_status_v1(friend_number, msgV3hash_hex_string, do_notification, m);
    }

    /** Part of handleMsgV1Text(): saves the msgV1 message in the database. */
    private static long save_v1_message_to_db(final long friend_number, final String friend_message_text_utf8, final long message_timestamp, final String msgV3hash_hex_string, final boolean do_badge_update, final Message m)
    {
        save_v1_message(friend_number, friend_message_text_utf8, message_timestamp, msgV3hash_hex_string, do_badge_update, m);

        long db_result = -1;

        if (MainActivity.message_list_activity != null)
        {
            if (MainActivity.message_list_activity.get_current_friendnum() == friend_number)
            {
                db_result = HelperMessage.insert_into_message_db(m, true);
            }
            else
            {
                db_result = HelperMessage.insert_into_message_db(m, false);
            }
        }
        else
        {
            db_result = HelperMessage.insert_into_message_db(m, false);
        }
        return db_result;
    }

    /** Part of handleMsgV1Text(): updates the "new" mark of the friend. */
    private static boolean update_new_status_v1(final long friend_number, final String msgV3hash_hex_string, boolean do_notification, final Message m)
    {
        try
        {
            String friendname = null;
            try
            {
                // update "new" status on friendlist fragment
                FriendList f = (FriendList) orma.selectFromFriendList().tox_public_key_stringEq(m.tox_friendpubkey).toList().get(0);
                // HelperFriend.update_single_friend_in_friendlist_view(f);
                HelperFriend.add_all_friends_clear_wrapper(0);

                if (f.notification_silent)
                {
                    do_notification = false;
                }

                if (f.alias_name == null)
                {
                    friendname = f.name;
                }
                else if (f.alias_name.length() < 1)
                {
                    friendname = f.name;
                }
                else
                {
                    friendname = f.alias_name;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
                Log.i(TAG, "update *new* status:EE1:" + e.getMessage());
            }

            if (do_notification)
            {
                change_msg_notification(NOTIFICATION_EDIT_ACTION_ADD.value, m.tox_friendpubkey, friendname, m.text);
            }

            if (msgV3hash_hex_string != null)
            {
                HelperMessage.send_msgv3_high_level_ack(friend_number, msgV3hash_hex_string);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return do_notification;
    }

    /** Part of handleMsgV1Text(): remembers that the friend can do msgV3. */
    private static void update_msgv3_capability(final long friend_number, final byte[] msgV3hash_bin, final String msgV3hash_hex_string)
    {
        try
        {
            if (msgV3hash_bin != null)
            {
                int got_messages_mirrored = orma.selectFromMessage().tox_friendpubkeyEq(
                        HelperFriend.tox_friend_get_public_key__wrapper(friend_number)).directionEq(1).msg_idv3_hashEq(
                        msgV3hash_hex_string).count();

                //Log.i(TAG, "update_friend_msgv3_capability:got_messages_mirrored=" + got_messages_mirrored + " hash1=" +
                //           msgV3hash_bin + " " + msgV3hash_hex_string);
                if (got_messages_mirrored > 0)
                {
                    update_friend_msgv3_capability(friend_number, 0);
                }
                else
                {
                    update_friend_msgv3_capability(friend_number, 1);
                }
            }
            else
            {
                // Log.i(TAG, "update_friend_msgv3_capability:hash0=" + msgV3hash_bin + " " + msgV3hash_hex_string);
                update_friend_msgv3_capability(friend_number, 0);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of handleMsgV1Text(): saves a msgV1 text message. */
    private static void save_v1_message(final long friend_number, final String friend_message_text_utf8, final long message_timestamp, final String msgV3hash_hex_string, final boolean do_badge_update, final Message m)
    {
        try
        {
            if (!do_badge_update)
            {
                Log.i(TAG, "noti_and_badge:004a:");
                m.is_new = false;
            }
            else
            {
                Log.i(TAG, "noti_and_badge:004b:");
                m.is_new = true;
            }

            // m.tox_friendnum = friend_number;
            m.tox_friendpubkey = HelperFriend.tox_friend_get_public_key__wrapper(friend_number);
            m.direction = 0; // msg received
            m.TOX_MESSAGE_TYPE = 0;
            m.read = false;
            m.TRIFA_MESSAGE_TYPE = TRIFA_MSG_TYPE_TEXT.value;
            m.rcvd_timestamp = System.currentTimeMillis();
            m.rcvd_timestamp_ms = 0;
            if (message_timestamp > 0)
            {
                m.sent_timestamp = message_timestamp * VALUE_1000;
            }
            else
            {
                m.sent_timestamp = System.currentTimeMillis();
            }
            m.sent_timestamp_ms = 0;
            m.text = friend_message_text_utf8;
            m.msg_version = 0;
            m.msg_idv3_hash = msgV3hash_hex_string;
            m.sent_push = 0;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
