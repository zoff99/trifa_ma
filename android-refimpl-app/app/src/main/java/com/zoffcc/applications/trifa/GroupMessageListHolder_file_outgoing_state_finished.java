package com.zoffcc.applications.trifa;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.zoffcc.applications.sorm.GroupMessage;

import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages;

/**
 * Sent group file, shown as the same file card as in the friend chat
 * (layout message_list_ft_outgoing_compact):
 * <ul>
 *   <li>image: one large picture, tap opens the viewer (swipe through the group's images)</li>
 *   <li>audio: only the player</li>
 *   <li>any other file: icon tile, name, type and size, tap on the tile opens the file</li>
 * </ul>
 * Group files are sent in one piece, so there is no progress or cancel state.
 */
public class GroupMessageListHolder_file_outgoing_state_finished extends RecyclerView.ViewHolder implements View.OnClickListener, View.OnLongClickListener
{
    private static final String TAG = "trifa.GrpFileOutHolder";

    private GroupMessage message_;
    private final Context context;

    private final TextView textView;
    private final TextView ft_file_meta;
    private final ImageView ft_file_icon;
    private final ImageButton ft_preview_image;
    private final ViewGroup ft_preview_container;
    private final ChatVoicePlayerView ft_audio_player;
    private final ViewGroup layout_message_container;
    boolean is_selected = false;

    public GroupMessageListHolder_file_outgoing_state_finished(View itemView, Context c)
    {
        super(itemView);

        this.context = c;

        textView = itemView.findViewById(R.id.m_text);
        ft_file_meta = itemView.findViewById(R.id.ft_file_meta);
        ft_file_icon = itemView.findViewById(R.id.ft_file_icon);
        ft_preview_image = itemView.findViewById(R.id.ft_preview_image);
        ft_preview_container = itemView.findViewById(R.id.ft_preview_container);
        ft_audio_player = itemView.findViewById(R.id.ft_audio_player);
        layout_message_container = itemView.findViewById(R.id.layout_message_container);
    }

    public void bindMessageList(GroupMessage m)
    {
        if (m == null)
        {
            // only after a crash
            m = new GroupMessage();
        }

        message_ = m;
        final GroupMessage message = m;

        // selection state (the row tint itself is painted by ChatUI.decorate)
        is_selected = !selected_group_messages.isEmpty() && selected_group_messages.contains(message.id);
        itemView.setOnClickListener(this);
        itemView.setOnLongClickListener(this);
        layout_message_container.setOnClickListener(onclick_listener);
        layout_message_container.setOnLongClickListener(onlongclick_listener);

        // ---- file row: name + "TYPE - size" + type icon ----
        String filename = message.file_name;
        if ((filename == null) || (filename.length() == 0))
        {
            filename = ChatFtOutgoingCard.filename_of(context, message.filename_fullpath, message.storage_frame_work,
                                                      -1);
        }
        final String mime = ChatFtOutgoingCard.mime_of(context, message.filename_fullpath,
                                                       message.storage_frame_work, filename);
        // group messages store the size on the message, so this needs no database
        final long filesize = ChatFtOutgoingCard.filesize_of(-1, message.filesize, message.filename_fullpath,
                                                             message.storage_frame_work);
        ChatFtOutgoingCard.bind_file_row(textView, ft_file_meta, ft_file_icon, filename, mime, filesize);

        // a group file is sent in one piece, so it is always "sent" here
        ChatFtOutgoingCard.show_state(itemView, ChatFtOutgoingCard.STATE_SENT);
        ft_audio_player.setVisibility(View.GONE);

        final boolean is_image = (mime != null) && mime.startsWith("image/");
        final boolean is_audio = (mime != null) && mime.startsWith("audio/");

        if (is_image)
        {
            // one large picture instead of the file row, tap opens the full-screen viewer.
            // the group id lets the viewer swipe through all images of this group
            final Intent viewer_intent = new Intent(context, ImageviewerActivity.class);
            viewer_intent.putExtra("group_identifier", message.group_identifier);
            Object image_source;
            if (message.storage_frame_work)
            {
                final Uri uri = Uri.parse(message.filename_fullpath);
                viewer_intent.putExtra("image_filename", uri.toString());
                viewer_intent.putExtra("storage_frame_work", "1");
                image_source = uri;
            }
            else
            {
                viewer_intent.putExtra("image_filename", message.filename_fullpath);
                image_source = new java.io.File(message.filename_fullpath);
            }
            ft_preview_image.setVisibility(View.GONE);
            ChatFtOutgoingCard.show_big_image(itemView, image_source, viewer_intent, layout_message_container,
                                              onclick_listener, onlongclick_listener, true);
        }
        else if (is_audio)
        {
            // only the player, no file row
            ChatFtOutgoingCard.hide_file_row(itemView);
            ft_audio_player.setVisibility(View.VISIBLE);
            ft_audio_player.refreshPlayer(message.filename_fullpath);
            ft_audio_player.refreshVisualizer();
        }
        else
        {
            // video or any other file: type icon, tap on the tile opens the file
            ft_file_icon.setVisibility(View.VISIBLE);
            ft_preview_image.setVisibility(View.GONE);
            bind_tile_opens_file(message);
        }
    }

    /**
     * Tap on the icon tile opens the file (same dialog as in the tab lists).
     * While messages are selected, the tap selects instead.
     */
    private void bind_tile_opens_file(final GroupMessage message)
    {
        ft_preview_container.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                try
                {
                    if (!selected_group_messages.isEmpty())
                    {
                        onclick_listener.onClick(layout_message_container);
                    }
                    else
                    {
                        HelperFiletransfer.open_file_message(v.getContext(), ChatTabPanel.message_from_group(message));
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        });
        ft_preview_container.setOnLongClickListener(onlongclick_listener);
    }

    @Override
    public void onClick(View v)
    {
        // the bubble has its own listener (onclick_listener)
    }

    @Override
    public boolean onLongClick(final View v)
    {
        // the bubble has its own listener (onlongclick_listener)
        return true;
    }

    /** Stops the audio player when the row leaves the screen. */
    void DetachedFromWindow(boolean release)
    {
        ft_audio_player.onPause();
        if (release)
        {
            ft_audio_player.onStop();
        }
    }

    private final View.OnClickListener onclick_listener = new View.OnClickListener()
    {
        @Override
        public void onClick(final View v)
        {
            is_selected = GroupMessageListActivity.onClick_message_helper(v, is_selected, message_);
        }
    };

    private final View.OnLongClickListener onlongclick_listener = new View.OnLongClickListener()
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
