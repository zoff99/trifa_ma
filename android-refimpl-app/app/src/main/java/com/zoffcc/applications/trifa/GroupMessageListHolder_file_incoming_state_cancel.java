package com.zoffcc.applications.trifa;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import com.zoffcc.applications.sorm.GroupMessage;

import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperGeneric.string_is_in_list;
import static com.zoffcc.applications.trifa.HelperGroup.tox_group_peer_get_name__wrapper;
import static com.zoffcc.applications.trifa.Identicon.bytesToHex;
import static com.zoffcc.applications.trifa.MainActivity.PREF__toxirc_muted_peers;
import static com.zoffcc.applications.trifa.MainActivity.VFS_ENCRYPT;
import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOXIRC_NGC_PUBKEY;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOXIRC_TOKTOK_GROUPID;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOXIRC_TOKTOK_IRC_USER_PUBKEY;
import static com.zoffcc.applications.trifa.TrifaToxService.MESSAGE_AUDIO_EXECUTOR;

/**
 * Received group file, shown as the same file card as in the friend chat
 * (layout message_list_ft_incoming_compact):
 * <ul>
 *   <li>image: one large picture, tap opens the viewer (swipe through the group's images)</li>
 *   <li>audio: only the player</li>
 *   <li>any other file: icon tile, name, type and size, tap on the tile opens the file</li>
 * </ul>
 * Group only: the sender name with the short public key above the card
 * (when the sender changes), and the group selection helpers. The color
 * stripe of the sender is painted by ChatUI.decorate in the adapter.
 */
public class GroupMessageListHolder_file_incoming_state_cancel extends RecyclerView.ViewHolder implements View.OnClickListener, View.OnLongClickListener
{
    private static final String TAG = "trifa.GrpFileInHolder";

    /** Used by correct_pubkey() (toxirc names). */
    private static final int VALUE_3 = 3;
    /** Length of the short public key after the peer name. */
    private static final int VALUE_6 = 6;

    private GroupMessage message_;
    private final Context context;

    private final TextView textView;
    private final TextView ft_file_meta;
    private final ImageView ft_file_icon;
    private final ImageButton ft_preview_image;
    private final ViewGroup ft_preview_container;
    private final ChatVoicePlayerView ft_audio_player;
    private final ViewGroup layout_message_container;
    private final TextView peer_name_text;
    boolean is_selected = false;

    public GroupMessageListHolder_file_incoming_state_cancel(View itemView, Context c)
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
        peer_name_text = itemView.findViewById(R.id.peer_name_text);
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

        // stop any audio from a previously bound (recycled) row
        ft_audio_player.setTag(null);

        // ---- sender name with short key, only when the sender changes ----
        bind_sender(message);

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

        // a group file is always complete when it shows up in the chat
        ChatFtIncomingCard.show_state(itemView, ChatFtIncomingCard.STATE_RECEIVED);

        final boolean is_image = (mime != null) && mime.startsWith("image/");
        // MediaDataSource (needed for the audio player) requires Android M+
        final boolean is_audio = (mime != null) && mime.startsWith("audio/") &&
                                 (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M);

        if (is_image && VFS_ENCRYPT)
        {
            // one large picture instead of the file row, tap opens the full-screen viewer.
            // the group id lets the viewer swipe through all images of this group
            final Intent viewer_intent = new Intent(context, ImageviewerActivity.class);
            viewer_intent.putExtra("image_filename", message.filename_fullpath);
            viewer_intent.putExtra("group_identifier", message.group_identifier);
            ChatFtOutgoingCard.show_big_image(itemView,
                                              new info.guardianproject.iocipher.File(message.filename_fullpath),
                                              viewer_intent, layout_message_container, onclick_listener,
                                              onlongclick_listener, true);
        }
        else if (is_audio && VFS_ENCRYPT)
        {
            // only the player, no file row
            ChatFtOutgoingCard.hide_file_row(itemView);
            bind_audio(message);
        }
        else
        {
            // video or any other file: type icon, tap on the tile opens the file
            ft_file_icon.setVisibility(View.VISIBLE);
            ft_preview_image.setVisibility(View.GONE);
            bind_tile_opens_file(message);
        }
    }

    /** Shows the inline audio player and loads the waveform off the UI thread. */
    private void bind_audio(final GroupMessage message)
    {
        try
        {
            ft_audio_player.setVisibility(View.VISIBLE);

            final String audio_path = message.filename_fullpath;
            final ChatVoicePlayerView player = ft_audio_player;

            // the tag prevents stale updates when the row is recycled
            player.setTag(audio_path);
            player.resetToIdleState();

            MESSAGE_AUDIO_EXECUTOR.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        if (audio_path.equals(player.getTag()))
                        {
                            player.refreshPlayer(audio_path);
                            player.refreshVisualizer();
                            player.post(new Runnable()
                            {
                                @Override
                                public void run()
                                {
                                    if (audio_path.equals(player.getTag()))
                                    {
                                        player.onDataReady();
                                    }
                                }
                            });
                        }
                    }
                    catch (Exception e)
                    {
                        Log.e(TAG, "audio init failed", e);
                    }
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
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

    /** Sender name "Name / abc123" (restyled to "Name <middle dot> abc123" by ChatUI.decorate). */
    private void bind_sender(GroupMessage m)
    {
        try
        {
            String peername = m.tox_group_peername;
            String peerpubkey = m.tox_group_peer_pubkey;
            final name_test_pk res = correct_pubkey(m);
            if (res.changed)
            {
                peername = res.tox_peername;
                peerpubkey = res.tox_peerpubkey;
            }
            bindPeerName(m, peername, peerpubkey);
            peer_name_text.setVisibility(View.GONE);
            bindPeerNameVisibility(this.getAdapterPosition());
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // peer name and toxirc name fix: unchanged from the old group file bubble
    // ------------------------------------------------------------------

    private void bindPeerName(GroupMessage m, String message__tox_peername, String message__tox_peerpubkey)
    {
        try
        {
            String peer_name = tox_group_peer_get_name__wrapper(m.group_identifier, message__tox_peerpubkey);

            if (peer_name == null)
            {
                peer_name = message__tox_peername;

                if ((peer_name == null) || (message__tox_peername.equals("")) || (peer_name.equals("-1")))
                {
                    peer_name = "Unknown";
                }
            }
            else
            {
                if (peer_name.equals("-1"))
                {
                    if ((message__tox_peername == null) || (message__tox_peername.equals("")))
                    {
                        peer_name = "Unknown";
                    }
                    else
                    {
                        peer_name = message__tox_peername;
                    }
                }
            }

            try
            {
                if (message__tox_peerpubkey.compareTo("-1") == 0)
                {
                    peer_name_text.setText("-system-");
                }
                else
                {
                    peer_name_text.setText(peer_name + " / " +
                                           message__tox_peerpubkey.substring((message__tox_peerpubkey.length() - VALUE_6),
                                                                             message__tox_peerpubkey.length()));
                }
            }
            catch (Exception e2)
            {
                e2.printStackTrace();
                peer_name_text.setText(peer_name);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- group peer name chip visibility ----
    private void bindPeerNameVisibility(int my_position)
    {
        if (my_position != RecyclerView.NO_POSITION)
        {
            try
            {
                if (MainActivity.group_message_list_fragment.adapter != null)
                {
                    if (my_position < 1)
                    {
                        peer_name_text.setVisibility(View.VISIBLE);
                    }
                    else
                    {
                        name_test_pk res2 = correct_pubkey(
                                MainActivity.group_message_list_fragment.adapter.get_item(my_position));

                        name_test_pk res3 = correct_pubkey(
                                MainActivity.group_message_list_fragment.adapter.get_item(my_position - 1));

                        String peer_cur = null;
                        String peer_prev = null;

                        if (res2.changed)
                        {
                            peer_cur = res2.tox_peerpubkey;
                        }
                        else
                        {
                            peer_cur = MainActivity.group_message_list_fragment.adapter.get_item(
                                    my_position).tox_group_peer_pubkey;
                        }

                        if (res3.changed)
                        {
                            peer_prev = res3.tox_peerpubkey;
                        }
                        else
                        {
                            peer_prev = MainActivity.group_message_list_fragment.adapter.get_item(
                                    my_position - 1).tox_group_peer_pubkey;
                        }

                        if ((peer_cur == null) || (peer_prev == null))
                        {
                            peer_name_text.setVisibility(View.VISIBLE);
                        }
                        else if (!peer_cur.equals(peer_prev))
                        {
                            peer_name_text.setVisibility(View.VISIBLE);
                        }
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }

    class name_test_pk
    {
        boolean changed;
        String tox_peername;
        String text;
        String tox_peerpubkey;
    }

    name_test_pk correct_pubkey(GroupMessage m)
    {
        name_test_pk ret = new name_test_pk();
        ret.changed = false;

        try
        {
            if (m.group_identifier.equals(TOXIRC_TOKTOK_GROUPID))
            {
                try
                {
                    if (m.tox_group_peer_pubkey.equals(TOXIRC_NGC_PUBKEY))
                    {
                        // toxirc messages will be displayed in a special way
                        if (m.text.length() > (VALUE_3 + 1))
                        {
                            if (m.text.startsWith("<"))
                            {
                                int start_pos = m.text.indexOf("<");
                                int end_pos = m.text.indexOf("> ");

                                if ((start_pos > -1) && (end_pos > -1) && (end_pos > start_pos))
                                {
                                    try
                                    {
                                        String peer_name_corrected = m.text.substring(start_pos + 1, end_pos);

                                        ret.tox_peername = peer_name_corrected;

                                        if (string_is_in_list(peer_name_corrected, PREF__toxirc_muted_peers))
                                        {
                                            ret.text = "** muted **";
                                        }
                                        else
                                        {
                                            ret.text = m.text.substring(end_pos + 2);
                                        }

                                        String new_fake_pubkey = bytesToHex(TrifaSetPatternActivity.sha256(
                                                TrifaSetPatternActivity.StringToBytes2(
                                                        m.tox_group_peer_pubkey + "--" + peer_name_corrected)));

                                        new_fake_pubkey = new_fake_pubkey.substring(1, new_fake_pubkey.length() - 2);
                                        ret.tox_peerpubkey = new_fake_pubkey;
                                        ret.changed = true;
                                    }
                                    catch (Exception e)
                                    {
                                        e.printStackTrace();
                                    }
                                }
                            }
                        }
                    }
                }
                catch (Exception ignored)
                {
                }

                try
                {
                    if (ret.tox_peerpubkey.equals(TOXIRC_TOKTOK_IRC_USER_PUBKEY) && ret.changed)
                    {
                        // toktok irc messages will be displayed in a special way
                        if (ret.text.length() > (VALUE_3 + 1))
                        {
                            if (ret.text.startsWith("<"))
                            {
                                int start_pos = ret.text.indexOf("<");
                                int end_pos = ret.text.indexOf("> ");

                                if ((start_pos > -1) && (end_pos > -1) && (end_pos > start_pos))
                                {
                                    try
                                    {
                                        String peer_name_corrected = ret.text.substring(start_pos + 1, end_pos);

                                        ret.tox_peername = peer_name_corrected;

                                        if (string_is_in_list(peer_name_corrected, PREF__toxirc_muted_peers))
                                        {
                                            ret.text = "** muted **";
                                        }
                                        else
                                        {
                                            ret.text = ret.text.substring(end_pos + 2);
                                        }

                                        String new_fake_pubkey = bytesToHex(TrifaSetPatternActivity.sha256(
                                                TrifaSetPatternActivity.StringToBytes2(
                                                        ret.tox_peerpubkey + "--" + peer_name_corrected)));

                                        new_fake_pubkey = new_fake_pubkey.substring(1, new_fake_pubkey.length() - 2);
                                        ret.tox_peerpubkey = new_fake_pubkey;
                                        ret.changed = true;
                                    }
                                    catch (Exception e)
                                    {
                                        e.printStackTrace();
                                    }
                                }
                            }
                        }
                    }
                }
                catch (Exception ignored)
                {
                }
            }
        }
        catch (Exception ignored)
        {
        }
        return ret;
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
        ft_audio_player.setTag(null);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
        {
            // since we need MediaDataSource which is only available on Android M and higher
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
            is_selected = GroupMessageListActivity.onClick_message_helper(v, is_selected, message_);
        }
    };

    private final View.OnLongClickListener onlongclick_listener = new View.OnLongClickListener()
    {
        @Override
        public boolean onLongClick(final View v)
        {
            GroupMessageListActivity.long_click_message_return res = GroupMessageListActivity.onLongClick_message_helper(
                    context, v, is_selected, message_);
            is_selected = res.is_selected;
            return res.ret_value;
        }
    };
}
