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
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.zoffcc.applications.sorm.Filetransfer;
import com.zoffcc.applications.sorm.Message;

import java.net.URLConnection;

import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperFiletransfer.format_speed;
import static com.zoffcc.applications.trifa.HelperGeneric.long_date_time_format;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

public class MessageListHolder_file_incoming_state_resume extends RecyclerView.ViewHolder implements View.OnClickListener, View.OnLongClickListener
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final float VALUE_100F = 100f;
    private static final int VALUE_100 = 100;
    private static final float VALUE_1000_0F = 1000.0f;

    private static final String TAG = "trifa.MessageListHolder";

    private Context context;

    ImageButton button_cancel;
    ProgressBar ft_progressbar;
    ImageView ft_file_icon;
    TextView textView;
    TextView ft_file_meta;
    TextView ft_percent;
    TextView ft_status;
    TextView date_time;
    de.hdodenhof.circleimageview.CircleImageView img_avatar;

    public MessageListHolder_file_incoming_state_resume(View itemView, Context c)
    {
        super(itemView);

        this.context = c;

        button_cancel = (ImageButton) itemView.findViewById(R.id.ft_button_cancel);
        ft_progressbar = (ProgressBar) itemView.findViewById(R.id.ft_progressbar);
        ft_file_icon = (ImageView) itemView.findViewById(R.id.ft_file_icon);
        textView = (TextView) itemView.findViewById(R.id.m_text);
        ft_file_meta = (TextView) itemView.findViewById(R.id.ft_file_meta);
        ft_percent = (TextView) itemView.findViewById(R.id.ft_percent);
        ft_status = (TextView) itemView.findViewById(R.id.ft_status);
        date_time = (TextView) itemView.findViewById(R.id.date_time);
        img_avatar = (de.hdodenhof.circleimageview.CircleImageView) itemView.findViewById(R.id.img_avatar);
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

        date_time.setText(long_date_time_format(message.rcvd_timestamp));

        // --------- file name and type ---------
        // The file is still arriving, so there is no local thumbnail yet:
        // always show the original line-art placeholder icon tile.
        final String filename = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath,
                                                               false, message.filetransfer_id);
        String mimeType = null;
        try
        {
            mimeType = URLConnection.guessContentTypeFromName(filename.toLowerCase());
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        textView.setText(filename);
        ChatFtOutgoingCard.apply_text_size(textView, ft_file_meta);
        ChatUI.ftBindIcon(ft_file_icon, mimeType, filename);

        // --------- progress, percent, speed ---------
        long filesize = 0;
        int percent = 0;
        String status = context.getString(R.string.chat_ft_receiving);
        long ft_id = message.filetransfer_id;
        if (ft_id != -1)
        {
            try
            {
                final Filetransfer ft_ = (Filetransfer) orma.selectFromFiletransfer().idEq(ft_id).get(0);
                filesize = ft_.filesize;
                if (filesize > 0)
                {
                    percent = (int) (VALUE_100F * (float) ft_.current_position / (float) filesize);
                }
                percent = Math.max(0, Math.min(VALUE_100, percent));
                long delta_ts_ms = System.currentTimeMillis() - ft_.transfer_start_ts;
                if (delta_ts_ms < 1)
                {
                    delta_ts_ms = 1;
                }
                float speed_bytes_per_second = (((float) ft_.current_position) / (float) delta_ts_ms) * VALUE_1000_0F;
                status = status + " " + format_speed(speed_bytes_per_second);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        ft_progressbar.setMax(VALUE_100);
        ft_progressbar.setProgress(percent);
        ft_percent.setText(percent + "%");
        ft_file_meta.setText(ChatUI.ftTypeLabel(mimeType, filename) + " \u2022 " + ChatUI.ftSize(filesize));
        ft_status.setText(status);

        button_cancel.setVisibility(View.VISIBLE);

        button_cancel.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                FiletransferCancel.confirm_cancel_incoming(v.getContext(), message, button_cancel, ft_progressbar);
            }
        });

        AvatarHelper.fill_friend_avatar_icon(m, context, img_avatar);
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
        Log.i(TAG, "onLongClick");
        return true;
    }
}
