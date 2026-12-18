/**
 * [TRIfA], Java part of Tox Reference Implementation for Android
 * Copyright (C) 2026 Zoff <zoff@zoff.cc>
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

import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.zoffcc.applications.sorm.GroupMessage;
import com.zoffcc.applications.sorm.Message;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import static com.zoffcc.applications.trifa.TRIFAGlobals.TRIFA_MSG_TYPE.TRIFA_MSG_FILE;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/** @noinspection ExtractMethodRecommender*/
public class ImageviewerActivity extends AppCompatActivity
{

    // ---- named constants (extracted from inline magic numbers) ----
    /**
     * Intent extra (long): set by the chat tabs. When it is there, the
     * viewer shows a "Show in chat" button for the image on screen.
     */
    static final String EXTRA_SHOW_IN_CHAT_MESSAGE_ID = "show_in_chat_message_id";
    /**
     * Intent extra (boolean): the file the viewer is opened for is a video.
     * Set by the chat tabs, which already know the kind of the file.
     */
    static final String EXTRA_OPEN_AS_VIDEO = "open_as_video";
    /** How the viewer shows a chat file: not at all, on an image page or on a video page. */
    private static final int KIND_NONE = 0;
    private static final int KIND_IMAGE = 1;
    private static final int KIND_VIDEO = 2;
    private static final int VALUE_10 = 10;
    private static final int VALUE_8 = 8;
    private static final int VALUE_13 = 13;


    /** All images and videos of the chat, oldest first. One page each. */
    private List<Message_for_img> imageMessages = new ArrayList<>();
    private LinearLayoutManager layoutManager;
    private RecyclerView pager = null;
    /** The page that is on screen (after a swipe has settled). */
    private int current_position = RecyclerView.NO_POSITION;
    /** Plays the video of the page on screen. Images need no player. */
    private ChatVideoPlayback video_playback = null;
    private boolean open_as_video = false;

    // Bottom info views
    private TextView tvFilename;
    private TextView tvDatetime;
    private ImageButton btnInfo;

    // Metadata for current chat context (used in detail dialog)
    private String currentFriendPubkey;
    private String currentGroupIdentifier;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        if (MainActivity.PREF__window_security)
        {
            // no screenshots, and no picture of the image or video in the recent apps list
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        }
        setContentView(R.layout.activity_imageviewer_swipe);
        // the volume keys change the media volume on this screen, also before a video plays
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);

        try
        {
            video_playback = new ChatVideoPlayback(this);
        }
        catch (Exception e)
        {
            // without the player the viewer still shows images
            e.printStackTrace();
            video_playback = null;
        }

        RecyclerView recyclerView = findViewById(R.id.recycler_view);
        pager = recyclerView;
        ImageButton btnShare = findViewById(R.id.btn_share);

        // Initialize bottom info views
        tvFilename = findViewById(R.id.tv_filename);
        tvDatetime = findViewById(R.id.tv_datetime);
        btnInfo = findViewById(R.id.btn_info);

        String image_filename = null;
        String friend_pubkey = null;
        String group_identifier = null;
        String file_uri_extra = null;
        boolean storage_frame_work = false;

        try
        {
            image_filename = getIntent().getStringExtra("image_filename");
            friend_pubkey = getIntent().getStringExtra("friend_pubkey");
            group_identifier = getIntent().getStringExtra("group_identifier");
            file_uri_extra = getIntent().getStringExtra("file_uri");
            open_as_video = getIntent().getBooleanExtra(EXTRA_OPEN_AS_VIDEO, false);

            String temp = getIntent().getStringExtra("storage_frame_work");
            if (temp != null && temp.equals("1"))
            {
                storage_frame_work = true;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        if (image_filename == null || orma == null)
        {
            finish();
            return;
        }

        // Store chat context for detail popup
        currentFriendPubkey = friend_pubkey;
        currentGroupIdentifier = group_identifier;

        int currentImageIndex = -1;

        currentImageIndex = load_images_of_chat(image_filename, friend_pubkey, group_identifier, currentImageIndex);

        // Fallback: If no images were found in DB but we have a filename, show just that one
        if (imageMessages.isEmpty())
        {
            show_single_image(image_filename, file_uri_extra, storage_frame_work);
            currentImageIndex = 0;
        }

        if (currentImageIndex == -1)
        {
            currentImageIndex = 0;
        }

        setup_pager_and_buttons(recyclerView, btnShare, currentImageIndex);
    }

    /**
     * Says how the viewer shows a chat file: on an image page, on a video page
     * (only videos that can be played here), or not at all.
     *
     * @param opened_path the file the viewer was opened for
     */
    private int viewer_kind_of(final String path, final String opened_path)
    {
        try
        {
            if (path == null)
            {
                return KIND_NONE;
            }
            if (ImageFiles.is_image(this, path))
            {
                return KIND_IMAGE;
            }
            if (ImageFiles.is_video(this, path) && ChatVideoPlayback.can_play(path))
            {
                return KIND_VIDEO;
            }
            // the caller said the opened file is a video: show it, even when its name does not tell
            if (open_as_video && path.equals(opened_path) && ChatVideoPlayback.can_play(path))
            {
                return KIND_VIDEO;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return KIND_NONE;
    }

    /** Part of onCreate(): loads all images and videos of this chat and finds the opened one. */
    private int load_images_of_chat(final String image_filename, final String friend_pubkey, final String group_identifier, int currentImageIndex)
    {
        try
        {
            try
            {
                if (group_identifier != null && !group_identifier.isEmpty())
                {
                    // It's a Group Chat
                    List<GroupMessage> allGroupMessages = orma.selectFromGroupMessage()
                            .group_identifierEq(group_identifier)
                            .TRIFA_MESSAGE_TYPEEq(TRIFA_MSG_FILE.value)
                            .orderBySent_timestampAsc()
                            .toList();

                    for (int i = 0; i < allGroupMessages.size(); i++)
                    {
                        GroupMessage gm = allGroupMessages.get(i);
                        final int kind = viewer_kind_of(gm.filename_fullpath, image_filename);
                        if (kind == KIND_NONE)
                        {
                            continue;
                        }
                        Message_for_img m = new Message_for_img();
                        m.is_video = (kind == KIND_VIDEO);
                        m.filename_fullpath = gm.filename_fullpath;
                        m.id = gm.id;
                        m.sent_timestamp = gm.sent_timestamp;
                        m.sent_timestamp_ms = 0;
                        m.direction = gm.direction;

                        boolean is_uri = gm.filename_fullpath.startsWith("content://")
                                         || gm.filename_fullpath.startsWith("file://");
                        set_group_image_uri(gm, m, is_uri);
                        if (!(gm.filename_fullpath.equals(image_filename)))
                        {
                            continue;
                        }
                        currentImageIndex = imageMessages.size() - 1;


                    }
                }
                else if (friend_pubkey != null && !friend_pubkey.isEmpty())
                {
                    // It's a Friend Chat
                    List<Message> allMessages = orma.selectFromMessage()
                            .tox_friendpubkeyEq(friend_pubkey)
                            .TRIFA_MESSAGE_TYPEEq(TRIFA_MSG_FILE.value)
                            .orderBySent_timestampAsc()
                            .orderBySent_timestamp_msAsc()
                            .toList();

                    for (int i = 0; i < allMessages.size(); i++)
                    {
                        Message msg = allMessages.get(i);
                        final int kind = viewer_kind_of(msg.filename_fullpath, image_filename);
                        if (kind == KIND_NONE)
                        {
                            continue;
                        }
                        add_friend_image(msg, (kind == KIND_VIDEO));
                        if (!(msg.filename_fullpath.equals(image_filename)))
                        {
                            continue;
                        }
                        currentImageIndex = imageMessages.size() - 1;


                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return currentImageIndex;
    }

    /** Part of onCreate(): sets the uri of a group image. */
    private void set_group_image_uri(final GroupMessage gm, final Message_for_img m, final boolean is_uri) throws Exception
    {
        if (is_uri)
        {
            m.setfile_uri(gm.filename_fullpath);
            if (gm.direction == TRIFAGlobals.TRIFA_FT_DIRECTION.TRIFA_FT_DIRECTION_OUTGOING.value)
            {
                m.storage_frame_work = true;
            }
        }
        else if (gm.direction == TRIFAGlobals.TRIFA_FT_DIRECTION.TRIFA_FT_DIRECTION_OUTGOING.value)
        {
            if (gm.filename_fullpath.contains(MainActivity.SD_CARD_FILES_OUTGOING_WRAPPER_DIR))
            {
                m.storage_frame_work = true;
                m.setfile_uri(gm.filename_fullpath);
            }
        }

        imageMessages.add(m);
    }

    /** Part of onCreate(): adds one image or video of a friend chat to the list. */
    private void add_friend_image(final Message msg, final boolean is_video) throws Exception
    {
        Message_for_img m2 = new Message_for_img();
        m2.is_video = is_video;
        m2.filename_fullpath = msg.filename_fullpath;
        m2.id = msg.id;
        m2.sent_timestamp = msg.sent_timestamp;
        m2.sent_timestamp_ms = msg.sent_timestamp_ms;
        m2.direction = msg.direction;
        m2.storage_frame_work = msg.storage_frame_work;

        boolean is_uri = msg.filename_fullpath.startsWith("content://")
                         || msg.filename_fullpath.startsWith("file://");
        if (is_uri)
        {
            m2.setfile_uri(msg.filename_fullpath);
            if (msg.direction == TRIFAGlobals.TRIFA_FT_DIRECTION.TRIFA_FT_DIRECTION_OUTGOING.value)
            {
                m2.storage_frame_work = true;
            }
        }
        else if (msg.storage_frame_work)
        {
            m2.setfile_uri(msg.filename_fullpath);
        }

        imageMessages.add(m2);
    }

    /** Part of onCreate(): sets up the image pager and the share and info buttons. */
    private void setup_pager_and_buttons(final RecyclerView recyclerView, final ImageButton btnShare, final int currentImageIndex)
    {
        try
        {
            layoutManager = new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false);
            recyclerView.setLayoutManager(layoutManager);
            recyclerView.setClipChildren(false);
            recyclerView.setClipToPadding(false);

            PagerSnapHelper snapHelper = new PagerSnapHelper();
            snapHelper.attachToRecyclerView(recyclerView);

            ImageViewerPagerAdapter adapter = new ImageViewerPagerAdapter(this, imageMessages);
            // the page the viewer opens with counts as "on screen" from the start
            current_position = currentImageIndex;
            adapter.set_video_page_listener(new ImageViewerPagerAdapter.VideoPageListener()
            {
                @Override
                public void on_video_page_attached(final int position)
                {
                    // The first page is put on screen without a swipe. A posted call runs
                    // after the layout is done, when the page can be found.
                    if ((position == current_position) && (pager != null))
                    {
                        pager.post(new Runnable()
                        {
                            @Override
                            public void run()
                            {
                                if (position == current_position)
                                {
                                    activate_page(position);
                                }
                            }
                        });
                    }
                }

                @Override
                public void on_video_page_detached(final ChatVideoPlayback.Page page)
                {
                    if ((video_playback != null) && video_playback.is_showing(page))
                    {
                        video_playback.hide();
                    }
                }
            });
            recyclerView.setAdapter(adapter);

            layoutManager.scrollToPositionWithOffset(currentImageIndex, 0);

            // Show info for initial image
            updateBottomInfo(currentImageIndex);

            // Update info when user swipes to a different image
            bindImageScrollListener(recyclerView);

            // --- Share Button Logic ---
            btnShare.setOnClickListener(v ->
                                        {
                                            int currentPosition = layoutManager.findFirstCompletelyVisibleItemPosition();
                                            if (currentPosition == RecyclerView.NO_POSITION)
                                            {
                                                currentPosition = layoutManager.findFirstVisibleItemPosition();
                                            }
                                            if (currentPosition >= 0 && currentPosition < imageMessages.size())
                                            {
                                                Message_for_img msg = imageMessages.get(currentPosition);
                                                shareImage(msg);
                                            }
                                        });

            // --- Show in chat Button Logic ---
            bind_show_in_chat_button();

            // --- Info Button Logic ---
            btnInfo.setOnClickListener(v ->
                                       {
                                           int currentPosition = layoutManager.findFirstCompletelyVisibleItemPosition();
                                           if (currentPosition == RecyclerView.NO_POSITION)
                                           {
                                               currentPosition = layoutManager.findFirstVisibleItemPosition();
                                           }
                                           if (currentPosition >= 0 && currentPosition < imageMessages.size())
                                           {
                                               showImageDetailDialog(imageMessages.get(currentPosition));
                                           }
                                       });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of onCreate(): shows just the one image when nothing was found in the database. */
    private void show_single_image(final String image_filename, final String file_uri_extra, final boolean storage_frame_work)
    {
        try
        {
            Message_for_img singleImg = new Message_for_img();
            singleImg.filename_fullpath = image_filename;
            singleImg.is_video = open_as_video && ChatVideoPlayback.can_play(image_filename);
            singleImg.storage_frame_work = storage_frame_work;

            if (storage_frame_work || (file_uri_extra != null && !file_uri_extra.isEmpty()))
            {
                singleImg.setfile_uri(file_uri_extra != null ? file_uri_extra : image_filename);
                singleImg.storage_frame_work = true;
            }

            if (image_filename.startsWith("content://"))
            {
                singleImg.direction = TRIFAGlobals.TRIFA_FT_DIRECTION.TRIFA_FT_DIRECTION_OUTGOING.value;
            }

            imageMessages.add(singleImg);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * "Show in chat" (only when opened from the chat tabs): closes the viewer
     * and shows the message of the image on screen in the chat.
     */
    private void bind_show_in_chat_button()
    {
        try
        {
            final ImageButton btn_show_in_chat = findViewById(R.id.btn_show_in_chat);
            if (!getIntent().hasExtra(EXTRA_SHOW_IN_CHAT_MESSAGE_ID))
            {
                return;
            }
            btn_show_in_chat.setVisibility(View.VISIBLE);
            btn_show_in_chat.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    int position = layoutManager.findFirstCompletelyVisibleItemPosition();
                    if (position == RecyclerView.NO_POSITION)
                    {
                        position = layoutManager.findFirstVisibleItemPosition();
                    }
                    if ((position >= 0) && (position < imageMessages.size()))
                    {
                        // the image on screen, the user may have swiped to another one
                        ChatTabPanel.show_in_open_chat(imageMessages.get(position).id);
                    }
                    finish();
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void bindImageScrollListener(final RecyclerView recyclerView)
    {
        recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener()
        {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState)
            {
                if (newState == RecyclerView.SCROLL_STATE_IDLE)
                {
                    int pos = layoutManager.findFirstCompletelyVisibleItemPosition();
                    if (pos == RecyclerView.NO_POSITION)
                    {
                        pos = layoutManager.findFirstVisibleItemPosition();
                    }

                    if (pos != RecyclerView.NO_POSITION)
                    {
                        updateBottomInfo(pos);
                        // a video page gets the player and the video controls now
                        activate_page(pos);

                        // --- FORCE RESET OTHER PAGES ---
                        // Loop through all children currently in the RecyclerView's memory.
                        // If a child is NOT the current page, reset its zoom/rotation.
                        for (int i = 0; i < recyclerView.getChildCount(); i++)
                        {
                            View child = recyclerView.getChildAt(i);
                            int childPos = recyclerView.getChildAdapterPosition(child);

                            if (!(childPos != pos))
                            {
                                continue;
                            }
                            GestureImageView img = child.findViewById(R.id.photo_view);
                            if (!(img != null))
                            {
                                continue;
                            }
                            img.resetState();


                        }
                        // -------------------------------
                    }
                }
            }
        });
    }

    /**
     * Updates the bottom filename and date/time display.
     * Called on initial load and after each swipe settles.
     */
    private void updateBottomInfo(int position)
    {
        if (position < 0 || position >= imageMessages.size())
        {
            tvFilename.setText("");
            tvDatetime.setText("");
            return;
        }

        Message_for_img msg = imageMessages.get(position);

        // Filename: extract just the name from full path
        String displayName = msg.filename_fullpath;
        if (displayName != null)
        {
            int lastSep = Math.max(displayName.lastIndexOf('/'), displayName.lastIndexOf('\\'));
            if (lastSep >= 0 && lastSep < displayName.length() - 1)
            {
                displayName = displayName.substring(lastSep + 1);
            }
        }
        else
        {
            displayName = "";
        }
        tvFilename.setText(displayName);

        // Date/time: sent_timestamp is already in milliseconds
        long timestampMs = msg.sent_timestamp;
        if (timestampMs > 0)
        {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
            tvDatetime.setText(sdf.format(new Date(timestampMs)));
        }
        else
        {
            tvDatetime.setText("");
        }
    }

    /**
     * Shows a detail dialog with all available metadata for the current image.
     * Uses a custom ScrollView + TextView for reliable scrolling and text selection.
     */
    private void showImageDetailDialog(Message_for_img msg)
    {
        StringBuilder sb = new StringBuilder();

        add_detail_lines(msg, sb);

        // Extract display name for dialog title
        String displayName = msg.filename_fullpath;
        if (displayName != null)
        {
            int lastSep = Math.max(displayName.lastIndexOf('/'), displayName.lastIndexOf('\\'));
            if (lastSep >= 0 && lastSep < displayName.length() - 1)
            {
                displayName = displayName.substring(lastSep + 1);
            }
        }

        // Build custom scrollable, selectable content view
        android.widget.ScrollView scrollView = new android.widget.ScrollView(this);
        scrollView.setPadding(
                (int) (VALUE_10 * getResources().getDisplayMetrics().density),
                (int) (VALUE_8 * getResources().getDisplayMetrics().density),
                (int) (VALUE_10 * getResources().getDisplayMetrics().density),
                0
        );
        scrollView.setFillViewport(true);

        TextView contentView = new TextView(this);
        contentView.setText(sb.toString());
        contentView.setTextSize(VALUE_13);

        // Use theme-resolved text color instead of hardcoded light/dark
        android.util.TypedValue typedValue = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.textColorPrimary, typedValue, true);
        contentView.setTextColor(typedValue.data);

        contentView.setTextIsSelectable(true);
        contentView.setAutoLinkMask(android.text.util.Linkify.ALL);
        contentView.setTypeface(android.graphics.Typeface.MONOSPACE);

        scrollView.addView(contentView);

        new AlertDialog.Builder(this)
                .setTitle(displayName != null ? displayName : getString(R.string.imageviewer_file_details))
                .setView(scrollView)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.imageviewer_copy_all, (dialog, which) ->
                {
                    android.content.ClipboardManager clipboard =
                            (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("file_info", sb.toString()));
                    android.widget.Toast.makeText(this, R.string.info_copied,
                                                  android.widget.Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    /** Part of showImageDetailDialog(): adds direction, path, time and ids to the details text. */
    private void add_detail_lines(final Message_for_img msg, final StringBuilder sb)
    {
        try
        {
            // Direction
            boolean isOutgoing = msg.direction == TRIFAGlobals.TRIFA_FT_DIRECTION.TRIFA_FT_DIRECTION_OUTGOING.value;
            sb.append("Direction: ").append(isOutgoing ? "Outgoing" : "Incoming").append("\n\n");

            // Full path
            sb.append("Path:\n").append(msg.filename_fullpath != null ? msg.filename_fullpath : "N/A").append("\n\n");

            // File URI (if different from path)
            String uri = msg.getfile_uri();
            if (uri != null && !uri.isEmpty() && !uri.equals(msg.filename_fullpath))
            {
                sb.append("URI:\n").append(uri).append("\n\n");
            }

            // Storage framework flag
            //* this value is not correct *// sb.append("Storage Framework: ").append(msg.storage_frame_work ? "Yes" : "No").append("\n\n");

            // Timestamps
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
            if (msg.sent_timestamp > 0)
            {
                sb.append("Sent: ").append(sdf.format(new Date(msg.sent_timestamp))).append("\n");
            }
            sb.append("\n");

            // Message ID
            sb.append("Message ID: ").append(msg.id).append("\n\n");

            // Chat context
            if (currentGroupIdentifier != null && !currentGroupIdentifier.isEmpty())
            {
                sb.append("Group ID:\n").append(currentGroupIdentifier).append("\n");
            }
            else if (currentFriendPubkey != null && !currentFriendPubkey.isEmpty())
            {
                sb.append("Friend Pubkey:\n").append(currentFriendPubkey).append("\n");
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void shareImage(Message_for_img msg)
    {
        // The share workflow lives in HelperShare so the chat toolbar
        // can use the exact same logic for selected files.
        if (msg.is_video)
        {
            HelperShare.share_file(this, msg.filename_fullpath, msg.getfile_uri(), msg.direction,
                                   "video/*", getString(R.string.share_file_title));
            return;
        }
        HelperShare.share_file(this, msg.filename_fullpath, msg.getfile_uri(), msg.direction,
                               "image/*", getString(R.string.share_image_title));
    }

    /**
     * A page has become the page on screen. A video page gets the player and
     * the video controls. On an image page the player is stopped and hidden.
     */
    private void activate_page(final int position)
    {
        try
        {
            current_position = position;
            if ((video_playback == null) || (pager == null))
            {
                return;
            }
            if ((position < 0) || (position >= imageMessages.size()))
            {
                video_playback.hide();
                return;
            }

            final Message_for_img msg = imageMessages.get(position);
            if ((msg == null) || (!msg.is_video))
            {
                video_playback.hide();
                return;
            }

            final RecyclerView.ViewHolder holder = pager.findViewHolderForAdapterPosition(position);
            if (holder instanceof ImageViewerPagerAdapter.VideoViewHolder)
            {
                video_playback.show(((ImageViewerPagerAdapter.VideoViewHolder) holder).page, msg.filename_fullpath);
            }
            else
            {
                video_playback.hide();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    protected void onPause()
    {
        super.onPause();
        try
        {
            // a video must not go on playing when the viewer is not on screen
            if (video_playback != null)
            {
                video_playback.pause();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    protected void onDestroy()
    {
        try
        {
            if (video_playback != null)
            {
                video_playback.release();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        super.onDestroy();
    }
}
