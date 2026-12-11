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
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.zoffcc.applications.sorm.Message;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperFiletransfer.get_filetransfer_filenum_from_id;
import static com.zoffcc.applications.trifa.HelperFiletransfer.remove_vfs_ft_from_cache;
import static com.zoffcc.applications.trifa.HelperFiletransfer.set_filetransfer_accepted_from_id;
import static com.zoffcc.applications.trifa.HelperFiletransfer.set_filetransfer_state_from_id;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperGeneric.set_message_accepted_from_id;
import static com.zoffcc.applications.trifa.HelperMessage.set_message_state_from_id;
import static com.zoffcc.applications.trifa.HelperMessage.update_single_message_from_messge_id;
import static com.zoffcc.applications.trifa.MainActivity.tox_file_control;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_CANCEL;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_RESUME;

/**
 * Incoming file transfer that has not been accepted yet ("Accept this file?").
 *
 * Renders the shared incoming card (Design A): a file row with the name and
 * size, a hint line and full-width Decline / Accept pill buttons. Accepting
 * resumes the transfer, declining asks for confirmation and then cancels it.
 */
public class MessageListHolder_file_incoming_state_pause_not_yet_accepted extends RecyclerView.ViewHolder
{
    private static final String TAG = "trifa.MessageListHolder";

    private final Context context;

    private final TextView textView;
    private final TextView ft_file_meta;
    private final ImageView ft_file_icon;
    private final TextView button_ok;
    private final TextView button_decline;
    private final TextView message_text_date_string;
    private final ViewGroup message_text_date;

    public MessageListHolder_file_incoming_state_pause_not_yet_accepted(View itemView, Context c)
    {
        super(itemView);

        this.context = c;

        textView = (TextView) itemView.findViewById(R.id.m_text);
        ft_file_meta = (TextView) itemView.findViewById(R.id.ft_file_meta);
        ft_file_icon = (ImageView) itemView.findViewById(R.id.ft_file_icon);
        button_ok = (TextView) itemView.findViewById(R.id.ft_button_ok);
        button_decline = (TextView) itemView.findViewById(R.id.ft_button_cancel_pill);
        message_text_date_string = (TextView) itemView.findViewById(R.id.message_text_date_string);
        message_text_date = (ViewGroup) itemView.findViewById(R.id.message_text_date);
    }

    public void bindMessageList(Message m)
    {
        if (m == null)
        {
            // should never be null, only after a crash
            m = new Message();
        }

        final Message message = m;

        // file row: name + "TYPE - size" + type icon
        final String filename = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath, false, message.filetransfer_id);
        final String mime = ChatFtOutgoingCard.mime_of(context, message.filename_fullpath, false, filename);
        final long filesize = ChatFtOutgoingCard.filesize_of(message.filetransfer_id, 0, message.filename_fullpath, false);
        ChatFtOutgoingCard.bind_file_row(textView, ft_file_meta, ft_file_icon, filename, mime, filesize);

        // "Accept this file?" hint + Decline/Accept pills
        ChatFtIncomingCard.show_state(itemView, ChatFtIncomingCard.STATE_ACCEPT);

        // centered date pill above the bubble (first message of its day)
        ChatFtOutgoingCard.bind_date_header(this, message_text_date, message_text_date_string);

        button_ok.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                accept_incoming_filetransfer(message);
            }
        });

        button_decline.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                confirm_decline_incoming_filetransfer(v, message);
            }
        });
    }

    /** Accepts the offer and resumes the incoming transfer. */
    private void accept_incoming_filetransfer(final Message message)
    {
        try
        {
            set_filetransfer_accepted_from_id(message.filetransfer_id);
            set_filetransfer_state_from_id(message.filetransfer_id, TOX_FILE_CONTROL_RESUME.value);
            set_message_accepted_from_id(message.id);
            set_message_state_from_id(message.id, TOX_FILE_CONTROL_RESUME.value);
            // FLOW file-in | in | ui | accept incoming file button -> native tox_file_control RESUME
            tox_file_control(tox_friend_by_public_key__wrapper(message.tox_friendpubkey),
                             get_filetransfer_filenum_from_id(message.filetransfer_id),
                             TOX_FILE_CONTROL_RESUME.value);

            // update message view (switches to the "receiving" holder)
            update_single_message_from_messge_id(message.id, true);

            Log.i(TAG, "accept_incoming_filetransfer:ok");
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Asks for confirmation before declining (canceling) the offer. */
    private void confirm_decline_incoming_filetransfer(View v, final Message message)
    {
        try
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(v.getContext());
            builder.setTitle(v.getContext().getString(R.string.MessageListHolder_file_incoming_cancel_ft_title));
            builder.setMessage(v.getContext().getString(R.string.MessageListHolder_file_incoming_cancel_ft_message));
            builder.setNegativeButton(v.getContext().getString(R.string.MainActivity_no_button), null);
            builder.setPositiveButton(v.getContext().getString(R.string.MainActivity_yes_button),
                                      new DialogInterface.OnClickListener()
                                      {
                                          @Override
                                          public void onClick(DialogInterface dialog, int which)
                                          {
                                              cancel_incoming_filetransfer(message);
                                          }
                                      });
            builder.create().show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void cancel_incoming_filetransfer(final Message message)
    {
        try
        {
            tox_file_control(tox_friend_by_public_key__wrapper(message.tox_friendpubkey),
                             get_filetransfer_filenum_from_id(message.filetransfer_id),
                             TOX_FILE_CONTROL_CANCEL.value);
            set_filetransfer_state_from_id(message.filetransfer_id, TOX_FILE_CONTROL_CANCEL.value);
            set_message_state_from_id(message.id, TOX_FILE_CONTROL_CANCEL.value);

            remove_vfs_ft_from_cache(message);

            // update message view (switches to the "canceled" holder)
            update_single_message_from_messge_id(message.id, true);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
