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
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.zoffcc.applications.sorm.Message;

import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperFiletransfer.open_local_outgoing_file;
import static com.zoffcc.applications.trifa.HelperGeneric.long_date_time_format;
import static com.zoffcc.applications.trifa.MainActivity.selected_messages;
import static com.zoffcc.applications.trifa.MessageListActivity.onClick_message_helper;
import static com.zoffcc.applications.trifa.MessageListActivity.onLongClick_message_helper;

/*
 * HINT: this is used when an outgoing FT is canceled OR has finished.
 *
 *   canceled -> dimmed file row, struck file name, red "Canceled" label
 *   finished -> green check + "Sent" label; images keep a tappable
 *               thumbnail, audio files keep the inline audio player,
 *               other files open on tap.
 */
public class MessageListHolder_file_outgoing_state_cancel extends RecyclerView.ViewHolder implements View.OnClickListener, View.OnLongClickListener
{

    private Message message_;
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
    ChatVoicePlayerView ft_audio_player;

    public MessageListHolder_file_outgoing_state_cancel(View itemView, Context c)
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
    public void bindMessageList(Message m)
    {
        if (m == null)
        {
            // TODO: should never be null!!
            // only afer a crash
            m = new Message();
        }

        message_ = m;
        final Message message = m;

        bind_selection_and_taps(m);

        // --------- file name, type and size ---------
        String filename = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath,
                                                         message.storage_frame_work, message.filetransfer_id);
        String mime = ChatFtOutgoingCard.mime_of(context, message.filename_fullpath,
                                                 message.storage_frame_work, filename);
        long filesize = ChatFtOutgoingCard.filesize_of(message.filetransfer_id, -1,
                                                     message.filename_fullpath, message.storage_frame_work);
        ChatFtOutgoingCard.bind_file_row(textView, ft_file_meta, ft_file_icon, filename, mime, filesize);

        boolean is_image = mime != null && mime.startsWith("image/");
        boolean is_audio = mime != null && mime.startsWith("audio/");
        // true for a video that can show one frame as a large picture
        boolean is_video = ChatVideoBubble.can_show(mime, message.filename_fullpath);

        if (message.filedb_id == -1)
        {
            // --------- transfer was canceled somewhere ---------
            ChatFtOutgoingCard.show_state(itemView, ChatFtOutgoingCard.STATE_CANCELED);

            bind_canceled_image(message, mime, is_image);
        }
        else
        {
            // --------- file transferred OK ---------
            ChatFtOutgoingCard.show_state(itemView, ChatFtOutgoingCard.STATE_SENT);

            bind_canceled_media(message, is_image, is_audio, is_video);
        }

        AvatarHelper.fill_own_avatar_icon(context, img_avatar);
        AvatarHelper.set_avatar_img_height_in_chat(img_avatar);
    }

    /** Part of bindMessageList(): sets up the selection highlight and taps. */
    private void bind_selection_and_taps(final Message m)
    {
        try
        {
            ft_audio_player.setVisibility(View.GONE);

            // --------- selection highlight (same as the text message holders) ---------
            is_selected = false;
            if (!selected_messages.isEmpty())
            {
                is_selected = selected_messages.contains(m.id);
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

            ChatFtOutgoingCard.bind_date_header(this, message_text_date, message_text_date_string);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of bindMessageList(): shows the dimmed picture of a canceled image. */
    private void bind_canceled_image(final Message message, final String mime, final boolean is_image)
    {
        try
        {
            // the local file still exists, so canceled images keep their
            // (dimmed) thumbnail instead of falling back to the type icon
            View tile = itemView.findViewById(R.id.ft_preview_container);
            tile.setOnClickListener(null);
            tile.setOnTouchListener(null);

            if (is_image)
            {
                Intent viewer_intent = new Intent(context, ImageviewerActivity.class);
                viewer_intent.putExtra("image_filename", message.storage_frame_work ?
                        Uri.parse(message.filename_fullpath).toString() : message.filename_fullpath);
                viewer_intent.putExtra("friend_pubkey", message.tox_friendpubkey);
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
                bindMessageList_repeatedBlock1();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of bindMessageList(): shows the player or picture of a canceled file. */
    private void bind_canceled_media(final Message message, final boolean is_image, final boolean is_audio,
                                     final boolean is_video)
    {
        try
        {
            if (is_audio)
            {
                // only the player, no file row
                bindMessageList_repeatedBlock1();
                ChatFtOutgoingCard.hide_file_row(itemView);

                ft_audio_player.setVisibility(View.VISIBLE);
                ft_audio_player.refreshPlayer(message.filename_fullpath);
                ft_audio_player.refreshVisualizer();
            }
            else if (is_image)
            {
                // one large picture instead of the file row, tap opens the full-screen viewer
                Intent viewer_intent = new Intent(context, ImageviewerActivity.class);
                viewer_intent.putExtra("image_filename", message.storage_frame_work ?
                        Uri.parse(message.filename_fullpath).toString() : message.filename_fullpath);
                viewer_intent.putExtra("friend_pubkey", message.tox_friendpubkey);
                if (message.storage_frame_work)
                {
                    viewer_intent.putExtra("storage_frame_work", "1");
                }
                Object image_source;
                if (message.storage_frame_work)
                {
                    image_source = Uri.parse(message.filename_fullpath);
                }
                else
                {
                    image_source = new java.io.File(message.filename_fullpath);
                }
                bindMessageList_repeatedBlock1();
                ChatFtOutgoingCard.show_big_image(itemView, image_source, viewer_intent, layout_message_container,
                                                  onclick_listener, onlongclick_listener, false);
            }
            else
            {
                // other files: type icon, tap opens the local file
                bindMessageList_repeatedBlock1();

                ft_preview_container_tap_opens_file(message);

                if (is_video)
                {
                    // one large picture with a play mark instead of the file row, tap opens the viewer.
                    // The file row above stays set up: it comes back if the video gives no picture
                    final Intent viewer_intent = ChatVideoBubble.viewer_intent(context, message.filename_fullpath,
                                                                               message.storage_frame_work);
                    viewer_intent.putExtra("friend_pubkey", message.tox_friendpubkey);
                    ChatVideoBubble.show(itemView, message.filename_fullpath, viewer_intent,
                                         layout_message_container, onclick_listener, onlongclick_listener, false);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- extracted repeated block (was duplicated 3 times in bindMessageList) ----
    private void bindMessageList_repeatedBlock1()
    {
        ft_preview_image.setVisibility(View.GONE);
        ft_preview_image.setOnTouchListener(null);
        ft_file_icon.setVisibility(View.VISIBLE);
    }

    /** Makes the whole icon tile open a finished non-image, non-audio file. */
    private void ft_preview_container_tap_opens_file(final Message message)
    {
        try
        {
            View tile = itemView.findViewById(R.id.ft_preview_container);
            tile.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    try
                    {
                        if (!message.storage_frame_work)
                        {
                            open_local_outgoing_file(message.filename_fullpath, v.getContext());
                        }
                        else
                        {
                            // TODO: write open outgoing local file with Storage Framework (which is wonky at best)
                        }
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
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
            is_selected = onClick_message_helper(v, is_selected, message_);
        }
    };

    private View.OnLongClickListener onlongclick_listener = new View.OnLongClickListener()
    {
        @Override
        public boolean onLongClick(final View v)
        {
            MessageListActivity.long_click_message_return res = onLongClick_message_helper(context, v, is_selected,
                                                                                           message_);
            is_selected = res.is_selected;
            return res.ret_value;
        }
    };
}
