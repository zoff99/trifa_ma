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
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.zoffcc.applications.sorm.Filetransfer;
import com.zoffcc.applications.sorm.Message;

import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperGeneric.long_date_time_format;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/*
 * HINT: the friend accepted the file but the transfer is paused.
 * Shows the shared file card with a "Paused" status, the progress track
 * and the small round cancel button.
 */
public class MessageListHolder_file_outgoing_state_pause_has_accepted extends RecyclerView.ViewHolder implements View.OnClickListener, View.OnLongClickListener
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final float VALUE_100F = 100f;
    private static final int VALUE_100 = 100;

    private static final String TAG = "trifa.MessageListHolder";

    private Context context;

    ImageButton button_cancel;
    ProgressBar ft_progressbar;
    ImageButton ft_preview_image;
    ImageView ft_file_icon;
    TextView textView;
    TextView ft_file_meta;
    de.hdodenhof.circleimageview.CircleImageView img_avatar;
    TextView date_time;
    TextView message_text_date_string;
    ViewGroup message_text_date;

    public MessageListHolder_file_outgoing_state_pause_has_accepted(View itemView, Context c)
    {
        super(itemView);

        this.context = c;

        button_cancel = (ImageButton) itemView.findViewById(R.id.ft_button_cancel);
        ft_progressbar = (ProgressBar) itemView.findViewById(R.id.ft_progressbar);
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

        ChatFtOutgoingCard.bind_date_header(this, message_text_date, message_text_date_string);

        // --------- file name, type and size ---------
        String filename = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath,
                                                         message.storage_frame_work, message.filetransfer_id);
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

        // --------- paused state with the progress made so far ---------
        ChatFtOutgoingCard.show_state(itemView, ChatFtOutgoingCard.STATE_PAUSED);

        int percent = 0;
        long ft_id = message.filetransfer_id;
        if (ft_id != -1)
        {
            try
            {
                final Filetransfer ft_ = (Filetransfer) orma.selectFromFiletransfer().idEq(ft_id).get(0);
                if (ft_ != null && ft_.filesize > 0)
                {
                    percent = (int) (VALUE_100F * (float) ft_.current_position / (float) ft_.filesize);
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        percent = Math.max(0, Math.min(VALUE_100, percent));
        ft_progressbar.setMax(VALUE_100);
        ft_progressbar.setProgress(percent);

        button_cancel.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    FiletransferCancel.confirm_cancel_outgoing(v.getContext(), message, button_cancel, ft_progressbar);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });

        AvatarHelper.fill_own_avatar_icon(context, img_avatar);
        AvatarHelper.set_avatar_img_height_in_chat(img_avatar);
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
