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
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.zoffcc.applications.sorm.FileDB;
import com.zoffcc.applications.sorm.Message;


import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperFiletransfer.check_if_incoming_file_was_exported;
import static com.zoffcc.applications.trifa.HelperFiletransfer.try_to_open_incoming_encrypted_file;
import static com.zoffcc.applications.trifa.HelperFiletransfer.try_to_share_incoming_encrypted_file;
import static com.zoffcc.applications.trifa.MainActivity.PREF__allow_open_encrypted_file_via_intent;
import static com.zoffcc.applications.trifa.MainActivity.SD_CARD_FILES_EXPORT_DIR;
import static com.zoffcc.applications.trifa.MainActivity.VFS_ENCRYPT;
import static com.zoffcc.applications.trifa.MainActivity.selected_messages;
import static com.zoffcc.applications.trifa.MessageListActivity.onClick_message_helper;
import static com.zoffcc.applications.trifa.MessageListActivity.onLongClick_message_helper;
import static com.zoffcc.applications.trifa.TrifaToxService.MESSAGE_AUDIO_EXECUTOR;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * Incoming file transfer that has finished: either "canceled" (no file was
 * received, filedb_id == -1) or "received" (the file is stored in the VFS).
 *
 * Renders the shared incoming card (Design A). Canceled transfers show a
 * dimmed, struck-through file row with a red "Canceled" label. Received
 * files show a green "Received" label plus export/share actions, and keep
 * the original open-on-tap, image thumbnail and audio player behavior.
 */
public class MessageListHolder_file_incoming_state_cancel extends RecyclerView.ViewHolder
{
    private static final String TAG = "trifa.MessageListHolder";

    private Message message_;
    private final Context context;

    private final TextView textView;
    private final TextView ft_file_meta;
    private final ImageView ft_file_icon;
    private final ViewGroup ft_preview_container;
    private final ImageButton ft_preview_image;
    private final ImageButton ft_export_button;
    private final ImageButton ft_share_button;
    private final ChatVoicePlayerView ft_audio_player;
    private final ViewGroup layout_message_container;
    private final TextView message_text_date_string;
    private final ViewGroup message_text_date;
    private boolean is_selected = false;

    public MessageListHolder_file_incoming_state_cancel(View itemView, Context c)
    {
        super(itemView);

        this.context = c;

        textView = (TextView) itemView.findViewById(R.id.m_text);
        ft_file_meta = (TextView) itemView.findViewById(R.id.ft_file_meta);
        ft_file_icon = (ImageView) itemView.findViewById(R.id.ft_file_icon);
        ft_preview_container = (ViewGroup) itemView.findViewById(R.id.ft_preview_container);
        ft_preview_image = (ImageButton) itemView.findViewById(R.id.ft_preview_image);
        ft_export_button = (ImageButton) itemView.findViewById(R.id.ft_export_button);
        ft_share_button = (ImageButton) itemView.findViewById(R.id.ft_share_button);
        ft_audio_player = (ChatVoicePlayerView) itemView.findViewById(R.id.ft_audio_player);
        layout_message_container = (ViewGroup) itemView.findViewById(R.id.layout_message_container);
        message_text_date_string = (TextView) itemView.findViewById(R.id.message_text_date_string);
        message_text_date = (ViewGroup) itemView.findViewById(R.id.message_text_date);
    }

    @SuppressLint("ClickableViewAccessibility")
    public void bindMessageList(Message m)
    {
        if (m == null)
        {
            // should never be null, only after a crash
            m = new Message();
        }

        message_ = m;
        final Message message = m;

        // file row: name + "TYPE - size" + type icon
        final String filename = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath, false, message.filetransfer_id);
        final String mime = ChatFtOutgoingCard.mime_of(context, message.filename_fullpath, false, filename);
        // the size lookup needs the database (and sometimes the storage), so it must not
        // run here while the row is drawn: use the remembered size, or load it in the
        // background and fill it in when it arrives
        final long cached_filesize = ChatFtOutgoingCard.cached_filesize(message.id);
        if (cached_filesize != ChatFtOutgoingCard.FILESIZE_NOT_CACHED)
        {
            ChatFtOutgoingCard.bind_file_row(textView, ft_file_meta, ft_file_icon, filename, mime, cached_filesize);
        }
        else
        {
            // size 0 = the meta line shows only the type for now
            ChatFtOutgoingCard.bind_file_row(textView, ft_file_meta, ft_file_icon, filename, mime, 0);
            ChatFtOutgoingCard.load_filesize_async(context, message, new ChatFtOutgoingCard.FilesizeListener()
            {
                @Override
                public void on_filesize(long message_id, long filesize)
                {
                    // the row may show another message by now (recycled): then do nothing
                    if ((message_ != null) && (message_.id == message_id))
                    {
                        // only the meta line: the icon may be a thumbnail by now
                        ChatFtOutgoingCard.bind_file_meta(ft_file_meta, filename, mime, filesize);
                    }
                }
            });
        }

        // selection state (the row tint itself is painted by ChatUI.decorate)
        is_selected = !selected_messages.isEmpty() && selected_messages.contains(message.id);
        layout_message_container.setOnClickListener(onclick_listener);
        layout_message_container.setOnLongClickListener(onlongclick_listener);

        // centered date pill above the bubble (first message of its day)
        ChatFtOutgoingCard.bind_date_header(this, message_text_date, message_text_date_string);

        // stop any audio from a previously bound (recycled) row
        ft_audio_player.setTag(null);

        if (message.filedb_id == -1)
        {
            // ---- canceled: no file was received ----
            ChatFtIncomingCard.show_state(itemView, ChatFtIncomingCard.STATE_CANCELED);
            return;
        }

        // ---- received: the file is stored in the encrypted VFS ----
        ChatFtIncomingCard.show_state(itemView, ChatFtIncomingCard.STATE_RECEIVED);

        final boolean is_image = mime != null && mime.startsWith("image/");
        final boolean is_video = mime != null && mime.startsWith("video/");
        // MediaDataSource (needed for the audio player) requires Android M+
        final boolean is_audio = mime != null && mime.startsWith("audio/")
                                 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M;

        if (is_image && VFS_ENCRYPT)
        {
            // one large picture instead of the file row, tap opens the full-screen viewer
            Intent viewer_intent = new Intent(context, ImageviewerActivity.class);
            viewer_intent.putExtra("image_filename", message.filename_fullpath);
            viewer_intent.putExtra("friend_pubkey", message.tox_friendpubkey);
            ChatFtOutgoingCard.show_big_image(itemView,
                                              new info.guardianproject.iocipher.File(message.filename_fullpath),
                                              viewer_intent, layout_message_container, onclick_listener,
                                              onlongclick_listener, false);
        }
        else if (is_audio && VFS_ENCRYPT)
        {
            // only the player, no file row
            ChatFtOutgoingCard.hide_file_row(itemView);
            bind_received_audio(message);
        }
        else
        {
            // video or any other file: keep the type icon, tap the tile to open
            ft_file_icon.setVisibility(View.VISIBLE);
            ft_preview_image.setVisibility(View.GONE);
            try_to_open_incoming_encrypted_file(message, ft_preview_container);
        }
    }

    /** Shows the inline audio player and loads the waveform off the UI thread. */
    private void bind_received_audio(final Message message)
    {
        try
        {
            ft_audio_player.setVisibility(View.VISIBLE);

            final String audioPath = message.filename_fullpath;
            final ChatVoicePlayerView playerRef = ft_audio_player;

            // tag prevents stale updates when the ViewHolder is recycled
            playerRef.setTag(audioPath);
            playerRef.resetToIdleState();

            MESSAGE_AUDIO_EXECUTOR.execute(() ->
            {
                try
                {
                    if (audioPath.equals(playerRef.getTag()))
                    {
                        playerRef.refreshPlayer(audioPath);
                        playerRef.refreshVisualizer();
                        playerRef.post(() ->
                        {
                            if (audioPath.equals(playerRef.getTag()))
                            {
                                playerRef.onDataReady();
                            }
                        });
                    }
                }
                catch (Exception e)
                {
                    Log.e(TAG, "Audio init failed", e);
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Wires the export (to unencrypted storage) and share actions. */
    private void bind_export_and_share(final Message message)
    {
        final String export_filename_with_path = check_if_incoming_file_was_exported(message);
        if (export_filename_with_path == null)
        {
            ft_export_button.setImageResource(android.R.drawable.ic_menu_save);
        }
        else
        {
            ft_export_button.setImageResource(android.R.drawable.ic_menu_set_as);
        }

        if (PREF__allow_open_encrypted_file_via_intent)
        {
            ft_share_button.setVisibility(View.VISIBLE);
        }
        else
        {
            ft_share_button.setVisibility(View.GONE);
        }

        ft_export_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                confirm_export(v, message);
            }
        });

        ft_share_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    try_to_share_incoming_encrypted_file(message, v.getContext());
                }
                catch (Exception ignored)
                {
                }
            }
        });
    }

    /** Asks for confirmation, then exports the received file in the background. */
    private void confirm_export(final View v, final Message message)
    {
        try
        {
            new AlertDialog.Builder(v.getContext()).setIcon(R.mipmap.ic_launcher).
                    setTitle(v.getContext().getString(R.string.chat_ft_export)).
                    setCancelable(true).
                    setNeutralButton(v.getContext().getString(R.string.chat_ft_export_action),
                                     new DialogInterface.OnClickListener()
                                     {
                                         @Override
                                         public void onClick(DialogInterface dialog, int which)
                                         {
                                             export_received_file(v, message);
                                         }
                                     }).
                    setNegativeButton(v.getContext().getString(R.string.cancel),
                                      new DialogInterface.OnClickListener()
                                      {
                                          @Override
                                          public void onClick(DialogInterface dialog, int id)
                                          {
                                          }
                                      }).
                    show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void export_received_file(final View v, final Message message)
    {
        try
        {
            final int view_position_in_adapter = getAbsoluteAdapterPosition();
            final RecyclerView.Adapter<? extends RecyclerView.ViewHolder> adapter = getBindingAdapter();

            final String export_filename = SD_CARD_FILES_EXPORT_DIR + "/" + message.tox_friendpubkey + "/";
            final FileDB file_ = (FileDB) orma.selectFromFileDB().idEq(message.filedb_id).get(0);

            ProgressDialog progressDialog2 = null;
            try
            {
                progressDialog2 = ProgressDialog.show(v.getContext(), "",
                                                      v.getContext().getString(R.string.chat_ft_exporting));
                progressDialog2.setCanceledOnTouchOutside(false);
            }
            catch (Exception e3)
            {
                e3.printStackTrace();
            }

            new MainActivity.save_selected_message_custom_asynchtask(v.getContext(), progressDialog2, file_,
                                                                     export_filename, adapter,
                                                                     view_position_in_adapter, v).execute();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    void DetachedFromWindow(boolean release)
    {
        ft_audio_player.setTag(null);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
        {
            ft_audio_player.onPause();
            if (release)
            {
                ft_audio_player.onStop();
            }
        }
    }

    private final View.OnClickListener onclick_listener = new View.OnClickListener()
    {
        @Override
        public void onClick(final View v)
        {
            is_selected = onClick_message_helper(v, is_selected, message_);
        }
    };

    private final View.OnLongClickListener onlongclick_listener = new View.OnLongClickListener()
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
