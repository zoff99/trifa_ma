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
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.zoffcc.applications.sorm.Filetransfer;
import com.zoffcc.applications.sorm.Message;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperFiletransfer.get_filetransfer_filenum_from_id;
import static com.zoffcc.applications.trifa.HelperFiletransfer.remove_vfs_ft_from_cache;
import static com.zoffcc.applications.trifa.HelperFiletransfer.set_filetransfer_state_from_id;
import static com.zoffcc.applications.trifa.HelperFriend.tox_friend_by_public_key__wrapper;
import static com.zoffcc.applications.trifa.HelperMessage.set_message_state_from_id;
import static com.zoffcc.applications.trifa.HelperMessage.update_single_message_from_messge_id;
import static com.zoffcc.applications.trifa.MainActivity.tox_file_control;
import static com.zoffcc.applications.trifa.ToxVars.TOX_FILE_CONTROL.TOX_FILE_CONTROL_CANCEL;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * Incoming file transfer that was accepted but is currently paused.
 *
 * Renders the shared incoming card (Design A): a file row with the name and
 * size, a progress track, a "Paused" status line and a small round cancel
 * button. Canceling asks for confirmation first.
 */
public class MessageListHolder_file_incoming_state_pause_has_accepted extends RecyclerView.ViewHolder
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final float VALUE_100F = 100f;
    private static final int VALUE_100 = 100;

    private static final String TAG = "trifa.MessageListHolder";

    private final Context context;

    private final TextView textView;
    private final TextView ft_file_meta;
    private final ImageView ft_file_icon;
    private final ProgressBar ft_progressbar;
    private final ImageButton button_cancel;
    private final TextView message_text_date_string;
    private final ViewGroup message_text_date;

    public MessageListHolder_file_incoming_state_pause_has_accepted(View itemView, Context c)
    {
        super(itemView);

        this.context = c;

        textView = (TextView) itemView.findViewById(R.id.m_text);
        ft_file_meta = (TextView) itemView.findViewById(R.id.ft_file_meta);
        ft_file_icon = (ImageView) itemView.findViewById(R.id.ft_file_icon);
        ft_progressbar = (ProgressBar) itemView.findViewById(R.id.ft_progressbar);
        button_cancel = (ImageButton) itemView.findViewById(R.id.ft_button_cancel);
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

        // "Paused" status + progress track + small cancel button
        ChatFtIncomingCard.show_state(itemView, ChatFtIncomingCard.STATE_PAUSED);

        // progress from the Filetransfer row (guard against a missing row / zero size)
        int percent = 0;
        try
        {
            if (message.filetransfer_id != -1)
            {
                final Filetransfer ft = (Filetransfer) orma.selectFromFiletransfer().idEq(message.filetransfer_id).get(0);
                if (ft != null && ft.filesize > 0)
                {
                    percent = (int) (VALUE_100F * (float) ft.current_position / (float) ft.filesize);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        ft_progressbar.setMax(VALUE_100);
        ft_progressbar.setProgress(Math.max(0, Math.min(VALUE_100, percent)));

        // centered date pill above the bubble (first message of its day)
        ChatFtOutgoingCard.bind_date_header(this, message_text_date, message_text_date_string);

        button_cancel.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                confirm_cancel_incoming_filetransfer(v, message);
            }
        });
    }

    /** Asks for confirmation before canceling the paused transfer. */
    private void confirm_cancel_incoming_filetransfer(View v, final Message message)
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
            Log.i(TAG, "cancel_incoming_filetransfer");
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
