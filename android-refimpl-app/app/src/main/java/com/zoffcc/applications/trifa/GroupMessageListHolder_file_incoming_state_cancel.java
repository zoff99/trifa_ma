/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2023 Zoff <zoff@zoff.cc>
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
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.Log;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bumptech.glide.Priority;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.luseen.autolinklibrary.AutoLinkMode;
import com.luseen.autolinklibrary.EmojiTextViewLinks;
import com.mikepenz.google_material_typeface_library.GoogleMaterial;
import com.mikepenz.iconics.IconicsDrawable;
import com.zoffcc.applications.sorm.GroupMessage;

import java.io.File;
import java.net.URLConnection;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.GroupMessageListFragment.group_search_messages_text;
import static com.zoffcc.applications.trifa.HelperFiletransfer.try_to_open_incoming_encrypted_file;
import static com.zoffcc.applications.trifa.HelperFiletransfer.try_to_share_incoming_encrypted_file;
import static com.zoffcc.applications.trifa.HelperGeneric.dp2px;
import static com.zoffcc.applications.trifa.HelperGeneric.long_date_time_format;
import static com.zoffcc.applications.trifa.HelperGeneric.string_is_in_list;
import static com.zoffcc.applications.trifa.HelperGroup.tox_group_peer_get_name__wrapper;
import static com.zoffcc.applications.trifa.Identicon.bytesToHex;
import static com.zoffcc.applications.trifa.MainActivity.PREF__allow_open_encrypted_file_via_intent;
import static com.zoffcc.applications.trifa.MainActivity.PREF__global_font_size;
import static com.zoffcc.applications.trifa.MainActivity.PREF__toxirc_muted_peers;
import static com.zoffcc.applications.trifa.MainActivity.SD_CARD_FILES_EXPORT_DIR;
import static com.zoffcc.applications.trifa.MainActivity.VFS_ENCRYPT;
import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_TEXT_SIZE;
import static com.zoffcc.applications.trifa.TRIFAGlobals.MESSAGE_TEXT_SIZE_FT_NORMAL;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOXIRC_NGC_PUBKEY;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOXIRC_TOKTOK_GROUPID;
import static com.zoffcc.applications.trifa.TRIFAGlobals.TOXIRC_TOKTOK_IRC_USER_PUBKEY;
import static com.zoffcc.applications.trifa.TrifaToxService.MESSAGE_AUDIO_EXECUTOR;

/**
 * Incoming group file bubble. Uses the same finished-file layout and binding
 * flow as the one-on-one chat (MessageListHolder_file_incoming_state_finished),
 * plus the group-only peer name chip, group export path and group click helpers.
 */
public class GroupMessageListHolder_file_incoming_state_cancel extends RecyclerView.ViewHolder implements View.OnClickListener, View.OnLongClickListener
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_150 = 150;
    private static final int VALUE_60 = 60;
    private static final int VALUE_6 = 6;
    private static final int VALUE_3 = 3;

    private static final String TAG = "trifa.MessageListHolder";

    private GroupMessage message_;
    private Context context;

    ImageButton button_ok;
    ImageButton button_cancel;
    com.daimajia.numberprogressbar.NumberProgressBar ft_progressbar;
    ViewGroup ft_preview_container;
    ViewGroup ft_export_button_container;
    ViewGroup ft_buttons_container;
    ImageButton ft_preview_image;
    ImageButton ft_export_button;
    ImageButton ft_share_button;
    EmojiTextViewLinks textView;
    ImageView imageView;
    de.hdodenhof.circleimageview.CircleImageView img_avatar;
    TextView date_time;
    ViewGroup layout_message_container;
    ViewGroup rounded_bg_container;
    boolean is_selected = false;
    TextView message_text_date_string;
    ViewGroup message_text_date;
    ChatVoicePlayerView ft_audio_player;
    ViewGroup layout_peer_name_container;
    TextView peer_name_text;

    public GroupMessageListHolder_file_incoming_state_cancel(View itemView, Context c)
    {
        super(itemView);

        this.context = c;

        button_ok = (ImageButton) itemView.findViewById(R.id.ft_button_ok);
        button_cancel = (ImageButton) itemView.findViewById(R.id.ft_button_cancel);
        ft_progressbar = (com.daimajia.numberprogressbar.NumberProgressBar) itemView.findViewById(R.id.ft_progressbar);
        ft_preview_container = (ViewGroup) itemView.findViewById(R.id.ft_preview_container);
        ft_buttons_container = (ViewGroup) itemView.findViewById(R.id.ft_buttons_container);
        ft_preview_image = (ImageButton) itemView.findViewById(R.id.ft_preview_image);
        rounded_bg_container = (ViewGroup) itemView.findViewById(R.id.ft_incoming_rounded_bg);
        textView = (EmojiTextViewLinks) itemView.findViewById(R.id.m_text);
        imageView = (ImageView) itemView.findViewById(R.id.m_icon);
        img_avatar = (de.hdodenhof.circleimageview.CircleImageView) itemView.findViewById(R.id.img_avatar);
        date_time = (TextView) itemView.findViewById(R.id.date_time);
        layout_message_container = (ViewGroup) itemView.findViewById(R.id.layout_message_container);
        message_text_date_string = (TextView) itemView.findViewById(R.id.message_text_date_string);
        message_text_date = (ViewGroup) itemView.findViewById(R.id.message_text_date);
        ft_export_button_container = (ViewGroup) itemView.findViewById(R.id.ft_export_button_container);
        ft_export_button = (ImageButton) itemView.findViewById(R.id.ft_export_button);
        ft_share_button = (ImageButton) itemView.findViewById(R.id.ft_share_button);
        ft_audio_player = itemView.findViewById(R.id.ft_audio_player);
        layout_peer_name_container = (ViewGroup) itemView.findViewById(R.id.layout_peer_name_container);
        peer_name_text = (TextView) itemView.findViewById(R.id.peer_name_text);
    }

    public void bindMessageList(GroupMessage m)
    {
        if (m == null)
        {
            // only after a crash
            m = new GroupMessage();
        }

        message_ = m;

        ft_audio_player.setVisibility(View.GONE);
        ft_preview_image.getLayoutParams().height = (int) dp2px(VALUE_150);

        try
        {
            rounded_bg_container.setBackground(ContextCompat.getDrawable(context, R.drawable.rounded_orange_bg));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        is_selected = false;
        if (selected_group_messages.isEmpty())
        {
            is_selected = false;
        }
        else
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

        resize_viewgroup(ft_preview_container, VALUE_150);
        resize_view(ft_preview_image, VALUE_150);
        reset_preview_width();

        // --------- message date header (show only if different from previous message) ---------
        message_text_date.setVisibility(View.GONE);
        int my_position = this.getAdapterPosition();
        bindDateHeader(my_position);

        itemView.setOnClickListener(this);
        itemView.setOnLongClickListener(this);

        layout_message_container.setOnClickListener(onclick_listener);
        layout_message_container.setOnLongClickListener(onlongclick_listener);

        date_time.setText(long_date_time_format(m.sent_timestamp));

        textView.addAutoLinkMode(AutoLinkMode.MODE_URL, AutoLinkMode.MODE_EMAIL, AutoLinkMode.MODE_HASHTAG,
                                 AutoLinkMode.MODE_MENTION);

        button_ok.setVisibility(View.GONE);
        button_cancel.setVisibility(View.GONE);
        ft_progressbar.setVisibility(View.GONE);
        ft_buttons_container.setVisibility(View.GONE);
        textView.setVisibility(View.VISIBLE);
        imageView.setVisibility(View.VISIBLE);

        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, MESSAGE_TEXT_SIZE[PREF__global_font_size]);

        // --------- peer name (group only, show only if different from previous message) ---------
        String message__text = m.text;
        if (m.private_message == 1)
        {
            message__text = "Private Message:\n" + m.text;
        }

        String message__tox_peername = m.tox_group_peername;
        String message__tox_peerpubkey = m.tox_group_peer_pubkey;

        name_test_pk res = correct_pubkey(m);
        if (res.changed)
        {
            try
            {
                message__tox_peername = res.tox_peername;
                message__text = res.text;
                if (m.private_message == 1)
                {
                    message__text = "Private Message:\n" + res.text;
                }
                message__tox_peerpubkey = res.tox_peerpubkey;
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        bindPeerName(m, message__tox_peername, message__tox_peerpubkey);
        peer_name_text.setVisibility(View.GONE);
        bindPeerNameVisibility(my_position);

        bindFinishedFileText(message__text);

        bindFinishedFileOkBody(m);
    }

    // ---- extracted from bindMessageList ----
    private void bindDateHeader(int my_position)
    {
        if (my_position != RecyclerView.NO_POSITION)
        {
            try
            {
                if (MainActivity.group_message_list_fragment != null)
                {
                    if (MainActivity.group_message_list_fragment.adapter != null)
                    {
                        if (my_position < 1)
                        {
                            showDateHeader(my_position);
                        }
                        else
                        {
                            if (!MainActivity.group_message_list_fragment.adapter.getDateHeaderText(my_position).equals(
                                    MainActivity.group_message_list_fragment.adapter.getDateHeaderText(my_position - 1)))
                            {
                                showDateHeader(my_position);
                            }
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

    // ---- extracted from bindDateHeader ----
    private void showDateHeader(int my_position)
    {
        message_text_date_string.setText(
                MainActivity.group_message_list_fragment.adapter.getDateHeaderText(my_position));
        message_text_date.setVisibility(View.VISIBLE);
    }

    // ---- extracted from bindMessageList ----
    private void bindFinishedFileText(String message__text)
    {
        if ((group_search_messages_text == null) || (group_search_messages_text.length() == 0))
        {
            textView.setAutoLinkText(message__text + "\n OK");
        }
        else
        {
            textView.setAutoLinkTextHighlight(message__text + "\n OK", group_search_messages_text);
        }

        if (MESSAGE_TEXT_SIZE[PREF__global_font_size] > MESSAGE_TEXT_SIZE_FT_NORMAL)
        {
            textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, MESSAGE_TEXT_SIZE_FT_NORMAL);
        }
    }

    // ---- extracted from bindMessageList ----
    private void bindFinishedFileOkBody(GroupMessage m)
    {
        boolean is_image = false;
        boolean is_video = false;
        boolean is_audio = false;
        try
        {
            String mimeType = URLConnection.guessContentTypeFromName(m.filename_fullpath.toLowerCase());
            if (mimeType.startsWith("image/"))
            {
                is_image = true;
            }
        }
        catch (Exception e)
        {
            // e.printStackTrace();
        }

        if (!is_image)
        {
            try
            {
                String mimeType = URLConnection.guessContentTypeFromName(m.filename_fullpath.toLowerCase());
                if (mimeType.startsWith("video/"))
                {
                    is_video = true;
                }

                if (mimeType.startsWith("audio/"))
                {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                    {
                        // since we need MediaDataSource which is only available on Android M and higher
                        is_audio = true;
                    }
                }
            }
            catch (Exception e)
            {
                // e.printStackTrace();
            }
        }

        bindFinishedFilePreviewByType(m, is_image, is_video, is_audio);

        ft_export_button_container.setVisibility(View.VISIBLE);
        ft_export_button.setVisibility(View.VISIBLE);
        ft_share_button.setVisibility(View.GONE);

        // group files have no FileDB entry, so the exported-state check of the
        // one-on-one holder does not apply here
        ft_export_button.setImageResource(android.R.drawable.ic_menu_save);

        if (PREF__allow_open_encrypted_file_via_intent)
        {
            ft_share_button.setVisibility(View.VISIBLE);
        }
        else
        {
            ft_share_button.setVisibility(View.GONE);
        }

        bindExportTouch(m);
        bindShareTouch();

        ft_preview_container.setVisibility(View.VISIBLE);
        ft_preview_image.setVisibility(View.VISIBLE);
    }

    // ---- extracted from bindFinishedFileOkBody ----
    private void bindFinishedFilePreviewByType(GroupMessage m, boolean is_image, boolean is_video, boolean is_audio)
    {
        if (is_image)
        {
            ft_preview_image.setImageResource(R.drawable.round_loading_animation);

            textView.setVisibility(View.GONE);
            imageView.setVisibility(View.GONE);

            // fixed 150dp height in a full-bubble-width box; fitCenter then
            // shows the whole photo at its correct aspect ratio, centered,
            // exactly like the one-on-one incoming finished bubble
            ft_preview_image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            resize_viewgroup(ft_preview_container, VALUE_150);
            resize_view(ft_preview_image, VALUE_150);

            // let the image measure its own aspect-correct width at the fixed
            // height, so the bubble wraps the photo instead of spanning the screen
            try
            {
                ft_preview_image.setAdjustViewBounds(true);

                LinearLayout.LayoutParams container_params = (LinearLayout.LayoutParams) ft_preview_container.getLayoutParams();
                container_params.width = LinearLayout.LayoutParams.WRAP_CONTENT;
                ft_preview_container.setLayoutParams(container_params);

                LinearLayout.LayoutParams image_params = (LinearLayout.LayoutParams) ft_preview_image.getLayoutParams();
                image_params.width = LinearLayout.LayoutParams.WRAP_CONTENT;
                ft_preview_image.setLayoutParams(image_params);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }

            if (VFS_ENCRYPT)
            {
                ft_preview_image.setOnTouchListener(new View.OnTouchListener()
                {
                    @Override
                    public boolean onTouch(View v, MotionEvent event)
                    {
                        if (event.getAction() == MotionEvent.ACTION_UP)
                        {
                            try
                            {
                                Intent intent = new Intent(v.getContext(), ImageviewerActivity.class);
                                intent.putExtra("image_filename", message_.filename_fullpath);
                                intent.putExtra("group_identifier", message_.group_identifier);
                                v.getContext().startActivity(intent);
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                                Log.i(TAG, "open_attachment_intent:EE:" + e.getMessage());
                            }
                        }
                        else
                        {
                        }
                        return true;
                    }
                });

                info.guardianproject.iocipher.File f2 = new info.guardianproject.iocipher.File(
                        m.filename_fullpath);
                try
                {
                    // no override() and no centerCrop(): decode at the preview
                    // view size and let fitCenter keep the whole photo
                    GlideApp.
                            with(context).
                            load(f2).
                            diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                            skipMemoryCache(false).
                            priority(Priority.LOW).
                            placeholder(R.drawable.round_loading_animation).
                            into(ft_preview_image);
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
            }
        }
        else if (is_video)  // ---- a video ----
        {
            try
            {
                final Drawable d4 = new IconicsDrawable(context).
                        icon(GoogleMaterial.Icon.gmd_ondemand_video).
                        backgroundColor(Color.TRANSPARENT).
                        color(Color.parseColor("#AA000000")).sizeDp(50);

                resize_viewgroup(ft_preview_container, VALUE_60);
                resize_view(ft_preview_image, VALUE_60);

                GlideApp.
                        with(context).
                        load(d4).
                        diskCacheStrategy(DiskCacheStrategy.NONE).
                        skipMemoryCache(false).
                        priority(Priority.LOW).
                        into(ft_preview_image);

                try_to_open_incoming_encrypted_file(m, ft_preview_image);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        else if (is_audio) // ---- an audio file ----
        {
            textView.setVisibility(View.GONE);
            imageView.setVisibility(View.GONE);

            ft_progressbar.setVisibility(View.GONE);
            ft_buttons_container.setVisibility(View.GONE);
            button_ok.setVisibility(View.GONE);
            button_cancel.setVisibility(View.GONE);

            ft_preview_container.setVisibility(View.VISIBLE);
            ft_preview_image.setVisibility(View.GONE);

            ft_audio_player.setVisibility(View.VISIBLE);

            // the voice player is taller than the old preview strip;
            // let the preview container wrap it instead of clipping
            try
            {
                final ViewGroup.LayoutParams audio_params = ft_preview_container.getLayoutParams();
                audio_params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                ft_preview_container.setLayoutParams(audio_params);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            resize_view(ft_preview_image, 1);

            // Defer heavy init to background, only update UI reference
            final String audioPath = m.filename_fullpath;
            final ChatVoicePlayerView playerRef = ft_audio_player;

            // Tag prevents stale updates when ViewHolder is recycled
            playerRef.setTag(audioPath);

            // Show lightweight placeholder state immediately
            playerRef.resetToIdleState();

            if (VFS_ENCRYPT)
            {
                // Offload to background thread
                MESSAGE_AUDIO_EXECUTOR.execute(() ->
                {
                    try
                    {
                        // Only proceed if this ViewHolder hasn't been recycled
                        if (audioPath.equals(playerRef.getTag()))
                        {
                            playerRef.refreshPlayer(audioPath);
                            playerRef.refreshVisualizer();

                            // Post UI update back to main thread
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
                        Log.e(TAG, "Group audio init failed", e);
                    }
                });
            }
        }
        else // ---- not an image or a video ----
        {
            final Drawable d3 = new IconicsDrawable(this.context).
                    icon(GoogleMaterial.Icon.gmd_attachment).
                    backgroundColor(Color.TRANSPARENT).
                    color(Color.parseColor("#AA000000")).sizeDp(50);

            resize_viewgroup(ft_preview_container, VALUE_60);
            resize_view(ft_preview_image, VALUE_60);

            GlideApp.
                    with(context).
                    load(d3).
                    diskCacheStrategy(DiskCacheStrategy.NONE).
                    skipMemoryCache(false).
                    priority(Priority.LOW).
                    placeholder(R.drawable.round_loading_animation).
                    into(ft_preview_image);

            try_to_open_incoming_encrypted_file(m, ft_preview_image);
        }
    }

    // ---- extracted from bindFinishedFileOkBody ----
    private void bindShareTouch()
    {
        ft_share_button.setOnTouchListener(new View.OnTouchListener()
        {
            @Override
            public boolean onTouch(View v, MotionEvent event)
            {
                if (event.getAction() == MotionEvent.ACTION_UP)
                {
                    try
                    {
                        try_to_share_incoming_encrypted_file(message_, v.getContext());
                    }
                    catch (Exception ignored)
                    {
                    }
                }
                return true;
            }
        });
    }

    // ---- extracted from bindFinishedFileOkBody ----
    private void bindExportTouch(GroupMessage m)
    {
        try
        {
            ft_export_button.setOnTouchListener(new View.OnTouchListener()
            {
                @Override
                public boolean onTouch(View v, MotionEvent event)
                {
                    if (event.getAction() == MotionEvent.ACTION_UP)
                    {
                        try
                        {
                            new AlertDialog.Builder(v.getContext()).setIcon(R.mipmap.ic_launcher).setTitle(
                                    "Export File to unencrypted Storage?").setCancelable(true).setNeutralButton("Export", new DialogInterface.OnClickListener()
                            {
                                @Override
                                public void onClick(DialogInterface dialog, int which)
                                {
                                    try
                                    {
                                        final String export_dst_pathname =
                                                SD_CARD_FILES_EXPORT_DIR + "/" + m.group_identifier + "/";
                                        try
                                        {
                                            File dir = new File(export_dst_pathname);
                                            dir.mkdirs();
                                        }
                                        catch (Exception e)
                                        {
                                            e.printStackTrace();
                                        }

                                        new MainActivity.save_selected_group_message_custom_asynchtask(v.getContext(),
                                                                                                       m.path_name,
                                                                                                       m.file_name,
                                                                                                       export_dst_pathname,
                                                                                                       v).execute();
                                    }
                                    catch (Exception e)
                                    {
                                        e.printStackTrace();
                                    }
                                }
                            }).setNegativeButton("Cancel", new DialogInterface.OnClickListener()
                            {
                                @Override
                                public void onClick(DialogInterface dialog, int id)
                                {
                                }
                            }).show();
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }
                    return true;
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ---- group peer name chip ----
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

            layout_peer_name_container.setVisibility(View.VISIBLE);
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
        // Log.i(TAG, "onClick");
    }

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

    @Override
    public boolean onLongClick(final View v)
    {
        // Log.i(TAG, "onLongClick");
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
            GroupMessageListActivity.long_click_message_return res = GroupMessageListActivity.onLongClick_message_helper(
                    context, v, is_selected, message_);
            is_selected = res.is_selected;
            return res.ret_value;
        }
    };

    // Non-image rows keep the full-width preview; the image branch switches
    // to wrap_content so the bubble can wrap the photo's aspect width.
    private void reset_preview_width()
    {
        try
        {
            ft_preview_image.setAdjustViewBounds(false);

            LinearLayout.LayoutParams container_params = (LinearLayout.LayoutParams) ft_preview_container.getLayoutParams();
            container_params.width = LinearLayout.LayoutParams.MATCH_PARENT;
            ft_preview_container.setLayoutParams(container_params);

            LinearLayout.LayoutParams image_params = (LinearLayout.LayoutParams) ft_preview_image.getLayoutParams();
            image_params.width = LinearLayout.LayoutParams.MATCH_PARENT;
            ft_preview_image.setLayoutParams(image_params);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void resize_viewgroup(ViewGroup vg, int height_in_dp)
    {
        try
        {
            float pixels = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, height_in_dp,
                                                     vg.getResources().getDisplayMetrics());
            LinearLayout.LayoutParams params3 = (LinearLayout.LayoutParams) vg.getLayoutParams();
            if (params3.height != (int) pixels)
            {
                params3.height = (int) pixels;
                vg.setLayoutParams(params3);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void resize_view(View vg, int height_in_dp)
    {
        try
        {
            float pixels = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, height_in_dp,
                                                     vg.getResources().getDisplayMetrics());
            LinearLayout.LayoutParams params3 = (LinearLayout.LayoutParams) vg.getLayoutParams();
            if (params3.height != (int) pixels)
            {
                params3.height = (int) pixels;
                vg.setLayoutParams(params3);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
