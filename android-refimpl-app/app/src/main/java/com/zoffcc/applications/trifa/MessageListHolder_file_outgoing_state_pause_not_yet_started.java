/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2017 Zoff <zoff@zoff.cc>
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
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.zoffcc.applications.sorm.Message;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperFiletransfer.get_filetransfer_filenum_from_id;
import static com.zoffcc.applications.trifa.HelperFiletransfer.remove_ft_from_cache;
import static com.zoffcc.applications.trifa.HelperFiletransfer.set_filetransfer_state_from_id;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperGeneric.long_date_time_format;
import static com.zoffcc.applications.trifa.HelperMessage.set_message_queueing_from_id;
import static com.zoffcc.applications.trifa.HelperMessage.set_message_state_from_id;
import static com.zoffcc.applications.trifa.HelperMessage.update_single_message_from_messge_id;
import static com.zoffcc.applications.trifa.MainActivity.PREF__global_font_size;
import static com.zoffcc.applications.trifa.MainActivity.tox_file_control;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_TEXT_SIZE;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_CANCEL;

/*
 * HINT: this is the START POINT for outgoing FT.
 * A file was selected but nothing has been sent yet.
 *
 * Two looks, both handled by the shared card helper:
 *   - not queued: "Send this file?" hint + Cancel/Send pill buttons
 *   - queued:     clock chip "Queued" + small round cancel button
 */
public class MessageListHolder_file_outgoing_state_pause_not_yet_started extends RecyclerView.ViewHolder implements View.OnClickListener, View.OnLongClickListener
{
    private static final String TAG = "trifa.MessageListHldr01";

    private Context context;

    TextView button_ok;
    TextView button_cancel_pill;
    ImageButton button_cancel;
    ImageButton ft_preview_image;
    ImageView ft_file_icon;
    TextView textView;
    TextView ft_file_meta;
    de.hdodenhof.circleimageview.CircleImageView img_avatar;
    TextView date_time;
    TextView message_text_date_string;
    ViewGroup message_text_date;

    public MessageListHolder_file_outgoing_state_pause_not_yet_started(View itemView, Context c)
    {
        super(itemView);

        this.context = c;

        button_ok = (TextView) itemView.findViewById(R.id.ft_button_ok);
        button_cancel_pill = (TextView) itemView.findViewById(R.id.ft_button_cancel_pill);
        button_cancel = (ImageButton) itemView.findViewById(R.id.ft_button_cancel);
        ft_preview_image = (ImageButton) itemView.findViewById(R.id.ft_preview_image);
        ft_file_icon = (ImageView) itemView.findViewById(R.id.ft_file_icon);
        textView = (TextView) itemView.findViewById(R.id.m_text);
        ft_file_meta = (TextView) itemView.findViewById(R.id.ft_file_meta);
        img_avatar = (de.hdodenhof.circleimageview.CircleImageView) itemView.findViewById(R.id.img_avatar);
        date_time = (TextView) itemView.findViewById(R.id.date_time);
        message_text_date_string = (TextView) itemView.findViewById(R.id.message_text_date_string);
        message_text_date = (ViewGroup) itemView.findViewById(R.id.message_text_date);
    }

    public void bindMessageList(Message m)
    {
        if (m == null)
        {
            // TODO: should never be null!!
            // only afer a crash
            m = new Message();
        }

        final Message message = m;

        date_time.setText(long_date_time_format(message.sent_timestamp));
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, MESSAGE_TEXT_SIZE[PREF__global_font_size]);

        ChatFtOutgoingCard.bind_date_header(this, message_text_date, message_text_date_string);

        // --------- file name, type and size ---------
        String filename = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath,
                                                         message.storage_frame_work, message.text);
        String mime = ChatFtOutgoingCard.mime_of(context, message.filename_fullpath,
                                                 message.storage_frame_work, filename);
        long filesize = ChatFtOutgoingCard.filesize_of(message.filetransfer_id, -1,
                                                     message.filename_fullpath, message.storage_frame_work);
        ChatFtOutgoingCard.bind_file_row(textView, ft_file_meta, ft_file_icon, filename, mime, filesize);

        // --------- image thumbnail in the small icon tile ---------
        Intent viewer_intent = new Intent(context, ImageviewerActivity.class);
        viewer_intent.putExtra("image_filename", message.storage_frame_work ?
                Uri.parse(message.filename_fullpath).toString() : message.filename_fullpath);
        viewer_intent.putExtra("friend_pubkey", message.tox_friendpubkey);
        if (message.storage_frame_work)
        {
            viewer_intent.putExtra("storage_frame_work", "1");
        }
        ChatFtOutgoingCard.bind_thumbnail(context, ft_preview_image, ft_file_icon, mime,
                                          message.filename_fullpath, message.storage_frame_work, viewer_intent);

        // --------- queued or "send this file?" ---------
        if (message.ft_outgoing_queued)
        {
            ChatFtOutgoingCard.show_state(itemView, ChatFtOutgoingCard.STATE_QUEUED);
        }
        else
        {
            ChatFtOutgoingCard.show_state(itemView, ChatFtOutgoingCard.STATE_ASK);
        }

        // Send pill: queue the file for sending.
        button_ok.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    Log.i(TAG, "button_ok:queue:mid=" + message.id + " ftid:" + message.filetransfer_id);

                    set_message_queueing_from_id(message.id, true);
                    update_single_message_from_messge_id(message.id, true);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    Log.i(TAG, "button_ok:EE:" + e.getMessage());
                }
            }
        });

        // Both cancel controls (pill in the ask state, small round button in
        // the queued state) ask for confirmation and then cancel the transfer.
        View.OnTouchListener cancel_touch = new View.OnTouchListener()
        {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent event)
            {
                if (event.getAction() == android.view.MotionEvent.ACTION_DOWN)
                {
                    confirm_cancel(v.getContext(), message);
                }
                return true;
            }
        };
        button_cancel_pill.setOnTouchListener(cancel_touch);
        button_cancel.setOnTouchListener(cancel_touch);

        HelperGeneric.fill_own_avatar_icon(context, img_avatar);
        HelperGeneric.set_avatar_img_height_in_chat(img_avatar);
    }

    /** Asks "really cancel?" before canceling the outgoing transfer. */
    private void confirm_cancel(Context dialog_context, final Message message)
    {
        try
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(dialog_context);
            builder.setTitle(dialog_context.getString(R.string.MessageListHolder_file_outgoing_cancel_ft_title));
            builder.setMessage(dialog_context.getString(R.string.MessageListHolder_file_outgoing_cancel_ft_message));

            builder.setNegativeButton(dialog_context.getString(R.string.MainActivity_no_button), null);
            builder.setPositiveButton(dialog_context.getString(R.string.MainActivity_yes_button),
                                      new DialogInterface.OnClickListener()
                                      {
                                          @Override
                                          public void onClick(DialogInterface dialog, int which)
                                          {
                                              cancel_outgoing_filetransfer(message);
                                          }
                                      });

            AlertDialog dialog = builder.create();
            dialog.show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void cancel_outgoing_filetransfer(final Message message)
    {
        try
        {
            set_filetransfer_state_from_id(message.filetransfer_id, TOX_FILE_CONTROL_CANCEL.value);
            if (message.ft_outgoing_queued)
            {
                set_message_queueing_from_id(message.id, false);
            }
            else
            {
                int res = tox_file_control(tox_friend_by_public_key__wrapper(message.tox_friendpubkey),
                                           get_filetransfer_filenum_from_id(message.filetransfer_id),
                                           TOX_FILE_CONTROL_CANCEL.value);
                Log.i(TAG, "button_cancel:OnTouch:res=" + res);
            }

            set_message_state_from_id(message.id, TOX_FILE_CONTROL_CANCEL.value);

            // TODO: cleanup duplicated outgoing files from provider here ************
            remove_ft_from_cache(message);

            // update message view
            update_single_message_from_messge_id(message.id, true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.i(TAG, "cancel_outgoing_filetransfer:EE:" + e.getMessage());
        }
    }

    @Override
    public void onClick(View v)
    {
        Log.i(TAG, "onClick");
    }

    @Override
    public boolean onLongClick(final View v)
    {
        return true;
    }
}
