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

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.zoffcc.applications.sorm.GroupMessage;

import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperGeneric.long_date_time_format;
import static com.zoffcc.applications.trifa.MainActivity.PREF__global_font_size;
import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_TEXT_SIZE;

/*
 * HINT: group chat version of the finished outgoing file card.
 * Groups send files as custom packets, so there is no ask/queued/paused
 * or canceled flow here; group outgoing files always show as sent, with
 * a thumbnail for images or the inline audio player for audio.
 */
public class GroupMessageListHolder_file_outgoing_state_cancel extends RecyclerView.ViewHolder implements View.OnClickListener, View.OnLongClickListener
{
    private static final String TAG = "trifa.MessageListHolder";

    private GroupMessage message_;
    private Context context;

    ImageButton ft_preview_image;
    ImageView ft_file_icon;
    TextView textView;
    TextView ft_file_meta;
    de.hdodenhof.circleimageview.CircleImageView img_avatar;
    TextView date_time;
    ViewGroup layout_message_container;
    boolean is_selected = false;
    TextView message_text_date_string;
    ViewGroup message_text_date;
    me.jagar.chatvoiceplayerlibrary.VoicePlayerView ft_audio_player;

    public GroupMessageListHolder_file_outgoing_state_cancel(View itemView, Context c)
    {
        super(itemView);

        this.context = c;

        ft_preview_image = (ImageButton) itemView.findViewById(R.id.ft_preview_image);
        ft_file_icon = (ImageView) itemView.findViewById(R.id.ft_file_icon);
        textView = (TextView) itemView.findViewById(R.id.m_text);
        ft_file_meta = (TextView) itemView.findViewById(R.id.ft_file_meta);
        img_avatar = (de.hdodenhof.circleimageview.CircleImageView) itemView.findViewById(R.id.img_avatar);
        date_time = (TextView) itemView.findViewById(R.id.date_time);
        layout_message_container = (ViewGroup) itemView.findViewById(R.id.layout_message_container);
        message_text_date_string = (TextView) itemView.findViewById(R.id.message_text_date_string);
        message_text_date = (ViewGroup) itemView.findViewById(R.id.message_text_date);
        ft_audio_player = itemView.findViewById(R.id.ft_audio_player);
    }

    @SuppressLint("ClickableViewAccessibility")
    public void bindMessageList(GroupMessage m)
    {
        if (m == null)
        {
            // TODO: should never be null!!
            // only afer a crash
            m = new GroupMessage();
        }

        message_ = m;
        final GroupMessage message = m;

        ft_audio_player.setVisibility(View.GONE);

        // --------- selection highlight (same as the group text holders) ---------
        is_selected = false;
        if (!selected_group_messages.isEmpty())
        {
            is_selected = selected_group_messages.contains(m.id);
        }

        if (is_selected)
        {
            layout_message_container.setBackgroundColor(Color.GRAY);
        }
        else
        {
            layout_message_container.setBackgroundColor(Color.TRANSPARENT);
        }

        itemView.setOnClickListener(this);
        itemView.setOnLongClickListener(this);

        layout_message_container.setOnClickListener(onclick_listener);
        layout_message_container.setOnLongClickListener(onlongclick_listener);

        date_time.setText(long_date_time_format(m.sent_timestamp));
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, MESSAGE_TEXT_SIZE[PREF__global_font_size]);

        ChatFtOutgoingCard.bind_date_header(this, message_text_date, message_text_date_string);

        // --------- file name, type and size ---------
        String filename = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath,
                                                         message.storage_frame_work, message.text);
        String mime = ChatFtOutgoingCard.mime_of(context, message.filename_fullpath,
                                                 message.storage_frame_work, filename);
        long filesize = ChatFtOutgoingCard.filesize_of(-1, message.filesize,
                                                     message.filename_fullpath, message.storage_frame_work);
        ChatFtOutgoingCard.bind_file_row(textView, ft_file_meta, ft_file_icon, filename, mime, filesize);

        boolean is_image = mime != null && mime.startsWith("image/");
        boolean is_audio = mime != null && mime.startsWith("audio/");

        // Group outgoing files are sent as custom packets; there is no
        // canceled state stored for them, so they always show as sent.
        ChatFtOutgoingCard.show_state(itemView, ChatFtOutgoingCard.STATE_SENT);

        if (is_audio)
        {
            ft_preview_image.setVisibility(View.GONE);
            ft_preview_image.setOnTouchListener(null);
            ft_file_icon.setVisibility(View.VISIBLE);

            ft_audio_player.setVisibility(View.VISIBLE);
            ft_audio_player.refreshPlayer(message.filename_fullpath);
            ft_audio_player.refreshVisualizer();
        }
        else if (is_image)
        {
            Intent viewer_intent = new Intent(context, ImageviewerActivity.class);
            viewer_intent.putExtra("image_filename", message.storage_frame_work ?
                    Uri.parse(message.filename_fullpath).toString() : message.filename_fullpath);
            viewer_intent.putExtra("group_identifier", message.group_identifier);
            if (message.storage_frame_work)
            {
                viewer_intent.putExtra("storage_frame_work", "1");
            }
            ChatFtOutgoingCard.bind_thumbnail(context, ft_preview_image, ft_file_icon, mime,
                                              message.filename_fullpath, message.storage_frame_work,
                                              viewer_intent);
        }
        else
        {
            // video and other files keep the type icon
            ft_preview_image.setVisibility(View.GONE);
            ft_preview_image.setOnTouchListener(null);
            ft_file_icon.setVisibility(View.VISIBLE);
        }

        HelperGeneric.fill_own_avatar_icon(context, img_avatar);
        HelperGeneric.set_avatar_img_height_in_chat(img_avatar);
    }

    @Override
    public void onClick(View v)
    {
        // Log.i(TAG, "onClick");
    }

    void DetachedFromWindow(boolean release)
    {
        ft_audio_player.onPause();
        if (release)
        {
            ft_audio_player.onStop();
        }
    }

    @Override
    public boolean onLongClick(final View v)
    {
        return true;
    }

    private View.OnClickListener onclick_listener = new View.OnClickListener()
    {
        @Override
        public void onClick(final View v)
        {
            is_selected = GroupMessageListActivity.onClick_message_helper(v, is_selected, message_);
        }
    };

    private View.OnLongClickListener onlongclick_listener = new View.OnLongClickListener()
    {
        @Override
        public boolean onLongClick(final View v)
        {
            GroupMessageListActivity.long_click_message_return res =
                    GroupMessageListActivity.onLongClick_message_helper(context, v, is_selected, message_);
            is_selected = res.is_selected;
            return res.ret_value;
        }
    };
}
