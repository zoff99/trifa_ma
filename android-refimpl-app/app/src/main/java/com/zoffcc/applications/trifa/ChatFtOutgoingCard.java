/*
 * Original conversation UI for TRIfA.
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute it and/or modify it
 * under the terms of the GNU General Public License, version 2 or (at your
 * option) any later version. Distributed without ANY WARRANTY.
 */
package com.zoffcc.applications.trifa;

import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.bumptech.glide.Priority;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.request.RequestOptions;
import com.zoffcc.applications.sorm.Filetransfer;

import java.net.URLConnection;

import androidx.documentfile.provider.DocumentFile;
import androidx.recyclerview.widget.RecyclerView;

import static com.zoffcc.applications.trifa.HelperGeneric.dp2px;
import static com.zoffcc.applications.trifa.MainActivity.PREF__global_font_size;
import static com.zoffcc.applications.trifa.MainActivity.selected_group_messages;
import static com.zoffcc.applications.trifa.MainActivity.selected_messages;
import static com.zoffcc.applications.trifa.TrifaToxService.orma;

/**
 * Shared binding helpers for the outgoing file-transfer card
 * (message_list_ft_outgoing_compact.xml).
 *
 * The card has one file row (icon tile + name + size) and a status area
 * below it. Which parts of the status area are visible depends on the
 * transfer state:
 *
 *   STATE_ASK      -> "Send this file?" hint + Cancel/Send pill buttons
 *   STATE_QUEUED   -> clock chip "Queued" + small round cancel button
 *   STATE_WAITING  -> "Waiting for friend to accept" + small cancel button
 *   STATE_PAUSED   -> "Paused" + progress track + small cancel button
 *   STATE_CANCELED -> dimmed file row, struck name, red "Canceled" label
 *   STATE_SENT     -> file row and the time only
 *
 * All methods are static and only touch views, so they are safe to call
 * from any of the outgoing file-transfer holders.
 */
final class ChatFtOutgoingCard
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final float VALUE_0_55F = 0.55f;

    static final int STATE_ASK = 0;
    static final int STATE_QUEUED = 1;
    static final int STATE_WAITING = 2;
    static final int STATE_PAUSED = 3;
    static final int STATE_CANCELED = 4;
    static final int STATE_SENT = 5;

    private ChatFtOutgoingCard()
    {
    }

    /**
     * Reads the display name of an attachment. For Storage-Access-Framework
     * files the real name is asked from the DocumentFile, otherwise the
     * name is taken from the full path. Falls back to the file_name column
     * of the Filetransfer row, and to "file" when nothing is known. The
     * message text is never used as a name.
     */
    static String filename_of(Context context, String fullpath, boolean storage_frame_work, long filetransfer_id)
    {
        try
        {
            if (storage_frame_work)
            {
                Uri uri = Uri.parse(fullpath);
                DocumentFile documentFile = DocumentFile.fromSingleUri(context, uri);
                if (documentFile != null)
                {
                    String name = documentFile.getName();
                    if (name != null && name.length() > 0)
                    {
                        return name;
                    }
                }
            }
            else if (fullpath != null && fullpath.length() > 0)
            {
                String name = new java.io.File(fullpath).getName();
                if (name.length() > 0)
                {
                    return name;
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        // structured fallback: the name stored with the file transfer
        try
        {
            if (filetransfer_id != -1)
            {
                final Filetransfer ft = (Filetransfer) orma.selectFromFiletransfer().idEq(filetransfer_id).get(0);
                if (ft != null && ft.file_name != null && ft.file_name.length() > 0)
                {
                    return ft.file_name;
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return "file";
    }

    /** Guesses the MIME type of an attachment, never throws. */
    static String mime_of(Context context, String fullpath, boolean storage_frame_work, String filename)
    {
        try
        {
            if (storage_frame_work)
            {
                Uri uri = Uri.parse(fullpath);
                DocumentFile documentFile = DocumentFile.fromSingleUri(context, uri);
                if (documentFile != null && documentFile.getName() != null)
                {
                    return URLConnection.guessContentTypeFromName(documentFile.getName().toLowerCase());
                }
            }
            if (fullpath != null)
            {
                return URLConnection.guessContentTypeFromName(fullpath.toLowerCase());
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return null;
    }

    /**
     * File size for the meta line. Prefers the size stored in the
     * Filetransfer table, then the size passed in (group messages store
     * it on the message itself), then the real file length on disk.
     */
    static long filesize_of(long filetransfer_id, long known_size, String fullpath, boolean storage_frame_work)
    {
        if (filetransfer_id != -1)
        {
            try
            {
                final Filetransfer ft = (Filetransfer) orma.selectFromFiletransfer().idEq(filetransfer_id).get(0);
                if (ft != null && ft.filesize > 0)
                {
                    return ft.filesize;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        if (known_size > 0)
        {
            return known_size;
        }
        try
        {
            if (!storage_frame_work && fullpath != null)
            {
                java.io.File file = new java.io.File(fullpath);
                if (file.exists())
                {
                    return file.length();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return 0;
    }

    /**
     * File size of a file message, for all kinds of storage.
     *
     * A finished transfer has no Filetransfer row any more, and a received
     * file lives in the encrypted storage, so filesize_of() alone gives 0
     * for received files. This also asks the FileDB row, the encrypted
     * storage and the storage framework.
     */
    static long filesize_of_message(Context context, com.zoffcc.applications.sorm.Message m)
    {
        long size = filesize_of(m.filetransfer_id, 0, m.filename_fullpath, m.storage_frame_work);
        if (size > 0)
        {
            return size;
        }
        // 1) the FileDB row keeps the size of a finished file
        if (m.filedb_id != -1)
        {
            try
            {
                final com.zoffcc.applications.sorm.FileDB file_db =
                        (com.zoffcc.applications.sorm.FileDB) orma.selectFromFileDB().idEq(m.filedb_id).get(0);
                if ((file_db != null) && (file_db.filesize > 0))
                {
                    return file_db.filesize;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
        // 2) the real length of the file
        try
        {
            if (m.filename_fullpath == null)
            {
                return 0;
            }
            if (m.storage_frame_work)
            {
                final DocumentFile document = DocumentFile.fromSingleUri(context, Uri.parse(m.filename_fullpath));
                if (document != null)
                {
                    size = document.length();
                }
            }
            else if (MainActivity.VFS_ENCRYPT)
            {
                final info.guardianproject.iocipher.File vfs_file =
                        new info.guardianproject.iocipher.File(m.filename_fullpath);
                if (vfs_file.exists())
                {
                    size = vfs_file.length();
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return Math.max(size, 0);
    }

    // ------------------------------------------------------------------
    // file size without blocking the UI thread
    // ------------------------------------------------------------------

    /** How many file sizes are remembered (message id -> size in bytes). */
    private static final int FILESIZE_CACHE_ENTRIES = 500;
    /** Returned by cached_filesize() when the size is not known yet. */
    static final long FILESIZE_NOT_CACHED = -1;

    private static final android.util.LruCache<Long, Long> filesize_cache =
            new android.util.LruCache<Long, Long>(FILESIZE_CACHE_ENTRIES);
    /** One background thread for all size lookups, so they run one after the other. */
    private static final java.util.concurrent.ExecutorService filesize_executor =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final android.os.Handler filesize_ui_handler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    /** Gets the result of load_filesize_async(), on the UI thread. */
    interface FilesizeListener
    {
        void on_filesize(long message_id, long filesize);
    }

    /** The remembered size of a file message, or FILESIZE_NOT_CACHED. Never blocks. */
    static long cached_filesize(long message_id)
    {
        try
        {
            final Long size = filesize_cache.get(message_id);
            if (size != null)
            {
                return size;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return FILESIZE_NOT_CACHED;
    }

    /**
     * Looks up the size of a file message in a background thread (see
     * filesize_of_message), remembers it and then calls the listener on
     * the UI thread. Use this while drawing list rows.
     */
    static void load_filesize_async(final Context context, final com.zoffcc.applications.sorm.Message m,
                                    final FilesizeListener listener)
    {
        try
        {
            final Context app_context = context.getApplicationContext();
            filesize_executor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        final long size = filesize_of_message(app_context, m);
                        if (size > 0)
                        {
                            filesize_cache.put(m.id, size);
                        }
                        filesize_ui_handler.post(new Runnable()
                        {
                            @Override
                            public void run()
                            {
                                try
                                {
                                    listener.on_filesize(m.id, size);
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
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // text size of the file name and the "TYPE - size" line, the same in every card
    // ------------------------------------------------------------------

    /**
     * File name size in sp, one value per step of the text size setting
     * (PREF__global_font_size 0..6, text messages use 9, 11, 15, 20, 25, 30, 45).
     * Follows the setting, but grows slower, so a file name still fits.
     */
    private static final int[] FILE_NAME_TEXT_SIZE_SP = {12, 13, 15, 17, 19, 21, 23};
    /** The "TYPE - size" line is this much smaller than the file name, in sp. */
    private static final int FILE_META_SMALLER_SP = 3;
    /** The "TYPE - size" line is never smaller than this, in sp. */
    private static final int FILE_META_MIN_SP = 10;

    /** File name size in sp for the current text size setting. */
    static int file_name_text_size_sp()
    {
        int step = PREF__global_font_size;
        if (step < 0)
        {
            step = 0;
        }
        if (step >= FILE_NAME_TEXT_SIZE_SP.length)
        {
            step = FILE_NAME_TEXT_SIZE_SP.length - 1;
        }
        return FILE_NAME_TEXT_SIZE_SP[step];
    }

    /** Size in sp of the "TYPE - size" line (and other small text next to a file name). */
    static int file_meta_text_size_sp()
    {
        return Math.max(FILE_META_MIN_SP, file_name_text_size_sp() - FILE_META_SMALLER_SP);
    }

    /** Sets the text size of the file name and the "TYPE - size" line from the text size setting. */
    static void apply_text_size(TextView name_view, TextView meta_view)
    {
        try
        {
            final int name_sp = file_name_text_size_sp();
            final int meta_sp = file_meta_text_size_sp();
            if (name_view != null)
            {
                name_view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, name_sp);
            }
            if (meta_view != null)
            {
                meta_view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, meta_sp);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Fills the file row: name, "TYPE - size" meta line and type icon. */
    static void bind_file_row(TextView name_view, TextView meta_view, ImageView icon_view,
                              String filename, String mime, long filesize)
    {
        try
        {
            apply_text_size(name_view, meta_view);
            name_view.setText(filename);
            ChatUI.ftBindIcon(icon_view, mime, filename);
            bind_file_meta(meta_view, filename, mime, filesize);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Fills only the "TYPE - size" meta line (size 0 = type only). */
    static void bind_file_meta(TextView meta_view, String filename, String mime, long filesize)
    {
        try
        {
            String meta = ChatUI.ftTypeLabel(mime, filename);
            if (filesize > 0)
            {
                meta = meta + " \u2022 " + ChatUI.ftSize(filesize);
            }
            meta_view.setText(meta);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Shows exactly the widgets that belong to the given state and hides
     * everything else. Also applies the dimmed/struck look for canceled
     * transfers and restores the normal look for all other states.
     */
    static void show_state(View itemView, int state)
    {
        try
        {
            // file row visible, no large picture (a finished image or audio file changes this later)
            ChatFtOutgoingCard.reset_big_content(itemView);
            TextView name = itemView.findViewById(R.id.m_text);
            TextView meta = itemView.findViewById(R.id.ft_file_meta);
            View ask_hint = itemView.findViewById(R.id.ft_ask_hint);
            ViewGroup buttons = itemView.findViewById(R.id.ft_buttons_container);
            View queued_chip = itemView.findViewById(R.id.ft_queued_chip);
            ImageView status_icon = itemView.findViewById(R.id.ft_status_icon);
            TextView status = itemView.findViewById(R.id.ft_status);
            ProgressBar progress = itemView.findViewById(R.id.ft_progressbar);
            ImageButton cancel_small = itemView.findViewById(R.id.ft_button_cancel);
            ImageView file_icon = itemView.findViewById(R.id.ft_file_icon);
            ImageButton preview = itemView.findViewById(R.id.ft_preview_image);

            reset_outgoing_card_views(itemView, name, meta, ask_hint, buttons, queued_chip, status_icon, status, progress, cancel_small, file_icon, preview);

            show_outgoing_state_views(itemView, state, name, meta, ask_hint, buttons, queued_chip, status_icon, status, progress, cancel_small, file_icon, preview);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Part of show_state(): resets the outgoing file card to its normal look. */
    private static void reset_outgoing_card_views(final View itemView, final TextView name, final TextView meta, final View ask_hint, final ViewGroup buttons, final View queued_chip, final ImageView status_icon, final TextView status, final ProgressBar progress, final ImageButton cancel_small, final ImageView file_icon, final ImageButton preview) throws Exception
    {
        // start from a clean slate
        ask_hint.setVisibility(View.GONE);
        buttons.setVisibility(View.GONE);
        queued_chip.setVisibility(View.GONE);
        status_icon.setVisibility(View.GONE);
        status.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        cancel_small.setVisibility(View.GONE);

        // normal (not canceled) look
        name.setPaintFlags(name.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
        name.setAlpha(1f);
        meta.setAlpha(1f);
        file_icon.setAlpha(1f);
        if (preview != null)
        {
            preview.setAlpha(1f);
        }
        status.setTextColor(ChatUI.metadataColor(itemView.getContext()));
    }

    /** Part of show_state(): shows the views for the state of an outgoing file. */
    private static void show_outgoing_state_views(final View itemView, final int state, final TextView name, final TextView meta, final View ask_hint, final ViewGroup buttons, final View queued_chip, final ImageView status_icon, final TextView status, final ProgressBar progress, final ImageButton cancel_small, final ImageView file_icon, final ImageButton preview) throws Exception
    {
        if (state == STATE_ASK)
        {
            ask_hint.setVisibility(View.VISIBLE);
            buttons.setVisibility(View.VISIBLE);
        }
        else if (state == STATE_QUEUED)
        {
            queued_chip.setVisibility(View.VISIBLE);
            cancel_small.setVisibility(View.VISIBLE);
        }
        else if (state == STATE_WAITING)
        {
            status_icon.setVisibility(View.VISIBLE);
            status_icon.setImageResource(R.drawable.chat_ic_ft_clock);
            status_icon.setColorFilter(ChatUI.metadataColor(itemView.getContext()));
            status.setVisibility(View.VISIBLE);
            status.setText(R.string.chat_ft_waiting_accept);
            cancel_small.setVisibility(View.VISIBLE);
        }
        else if (state == STATE_PAUSED)
        {
            status_icon.setVisibility(View.VISIBLE);
            status_icon.setImageResource(R.drawable.chat_ic_ft_clock);
            status_icon.setColorFilter(ChatUI.metadataColor(itemView.getContext()));
            status.setVisibility(View.VISIBLE);
            status.setText(R.string.chat_ft_paused);
            progress.setVisibility(View.VISIBLE);
            cancel_small.setVisibility(View.VISIBLE);
        }
        else if (state == STATE_CANCELED)
        {
            status_icon.setVisibility(View.VISIBLE);
            status_icon.setImageResource(R.drawable.chat_ic_ft_ban);
            status_icon.setColorFilter(ChatUI.color(itemView.getContext(), R.color.chat_ft_cancel));
            status.setVisibility(View.VISIBLE);
            status.setText(R.string.chat_ft_canceled);
            status.setTextColor(ChatUI.color(itemView.getContext(), R.color.chat_ft_cancel));

            // dim the file row and strike through the file name
            name.setPaintFlags(name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            name.setAlpha(VALUE_0_55F);
            meta.setAlpha(VALUE_0_55F);
            file_icon.setAlpha(VALUE_0_55F);
            if (preview != null)
            {
                preview.setAlpha(VALUE_0_55F);
            }
        }
        else if (state == STATE_SENT)
        {
            // No "Sent" text and no check mark. The status stays visible
            // but empty, so the time is pushed to the right edge.
            status.setVisibility(View.VISIBLE);
            status.setText("");
        }
    }

    /**
     * Loads an image thumbnail into the small icon tile and opens the
     * image viewer when it is tapped. For non-images the tile keeps the
     * type icon and the thumbnail view is hidden.
     *
     * The caller builds the viewer intent because friend chats and group
     * chats need different extras.
     */
    static void bind_thumbnail(Context context, ImageButton preview, ImageView file_icon,
                               String mime, String fullpath, boolean storage_frame_work,
                               final Intent viewer_intent)
    {
        try
        {
            boolean is_image = mime != null && mime.startsWith("image/");
            if (!is_image)
            {
                preview.setVisibility(View.GONE);
                preview.setOnTouchListener(null);
                file_icon.setVisibility(View.VISIBLE);
                return;
            }

            preview.setVisibility(View.VISIBLE);
            file_icon.setVisibility(View.GONE);

            preview.setOnTouchListener(new View.OnTouchListener()
            {
                @Override
                public boolean onTouch(View v, android.view.MotionEvent event)
                {
                    if (event.getAction() == android.view.MotionEvent.ACTION_UP)
                    {
                        try
                        {
                            v.getContext().startActivity(viewer_intent);
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                        }
                    }
                    return true;
                }
            });

            final RequestOptions glide_options = new RequestOptions().centerCrop().optionalTransform(
                    new RoundedCorners((int) dp2px(12)));

            GlideApp.
                    with(context).
                    load(storage_frame_work ? Uri.parse(fullpath) : new java.io.File(fullpath)).
                    apply(glide_options).
                    diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                    skipMemoryCache(false).
                    priority(Priority.LOW).
                    into(preview);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // finished image / audio: large picture or player instead of the file row
    // (blueprint sheet 07: "Received: image", "Sent: audio", ...)
    // ------------------------------------------------------------------

    /** Corner radius of the large picture, in dp. */
    static final int BIG_IMAGE_CORNER_DP = 12;

    /**
     * Puts a card back into its normal look: file row visible, no large
     * picture, no play mark. show_state() calls this, so a recycled row
     * starts clean.
     */
    static void reset_big_content(View itemView)
    {
        try
        {
            final View file_row = itemView.findViewById(R.id.ft_file_row);
            if (file_row != null)
            {
                file_row.setVisibility(View.VISIBLE);
            }
            final ImageView big_image = itemView.findViewById(R.id.ft_big_image);
            if (big_image != null)
            {
                big_image.setOnClickListener(null);
                big_image.setOnLongClickListener(null);
                big_image.setVisibility(View.GONE);
                // stop a load that is still running for the message shown before
                GlideApp.with(big_image.getContext()).clear(big_image);
            }
            // the same for the thumbnail and the play mark of a video
            ChatVideoBubble.reset(itemView);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Hides the file row (name, type, size), for finished audio files that show only the player. */
    static void hide_file_row(View itemView)
    {
        try
        {
            final View file_row = itemView.findViewById(R.id.ft_file_row);
            if (file_row != null)
            {
                file_row.setVisibility(View.GONE);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Shows a finished image as one large picture instead of the file row.
     * <p>
     * A tap opens the full-screen viewer, or, while messages are being
     * selected, selects this message like a tap on the bubble. A long press
     * starts the selection like a long press on the bubble.
     *
     * @param image_source what Glide loads: an iocipher File (received, encrypted),
     *                     a java.io.File or a content Uri (sent)
     * @param bubble       the bubble view that the tap / long press listeners expect
     * @param group_chat   true in a group chat: it keeps its own list of selected messages
     */
    static void show_big_image(View itemView, Object image_source, final Intent viewer_intent, final View bubble,
                               final View.OnClickListener bubble_click,
                               final View.OnLongClickListener bubble_long_click, final boolean group_chat)
    {
        try
        {
            final ImageView big_image = show_big_picture_area(itemView, viewer_intent, bubble, bubble_click,
                                                              bubble_long_click, group_chat);
            if (big_image == null)
            {
                return;
            }

            // crop to fill the picture area first, then round the corners of what is shown
            final RequestOptions glide_options = new RequestOptions().transform(
                    new com.bumptech.glide.load.resource.bitmap.CenterCrop(),
                    new RoundedCorners((int) dp2px(BIG_IMAGE_CORNER_DP)));

            GlideApp.
                    with(big_image.getContext()).
                    load(image_source).
                    apply(glide_options).
                    diskCacheStrategy(DiskCacheStrategy.RESOURCE).
                    skipMemoryCache(false).
                    priority(Priority.NORMAL).
                    placeholder(R.drawable.round_loading_animation).
                    into(big_image);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Shows the (still empty) large picture area instead of the file row and
     * sets its taps, see show_big_image(). Used for images and for videos.
     *
     * @return the picture view, or null if this card has none or something went wrong
     */
    static ImageView show_big_picture_area(View itemView, final Intent viewer_intent, final View bubble,
                                           final View.OnClickListener bubble_click,
                                           final View.OnLongClickListener bubble_long_click,
                                           final boolean group_chat)
    {
        try
        {
            final ImageView big_image = itemView.findViewById(R.id.ft_big_image);
            if (big_image == null)
            {
                return null;
            }
            hide_file_row(itemView);
            big_image.setVisibility(View.VISIBLE);

            big_image.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    try
                    {
                        boolean select_mode;
                        if (group_chat)
                        {
                            select_mode = !selected_group_messages.isEmpty();
                        }
                        else
                        {
                            select_mode = !selected_messages.isEmpty();
                        }
                        if (select_mode)
                        {
                            // select mode: a tap selects or unselects, it does not open
                            bubble_click.onClick(bubble);
                        }
                        else
                        {
                            v.getContext().startActivity(viewer_intent);
                        }
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                }
            });
            big_image.setOnLongClickListener(new View.OnLongClickListener()
            {
                @Override
                public boolean onLongClick(View v)
                {
                    try
                    {
                        return bubble_long_click.onLongClick(bubble);
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                    }
                    return false;
                }
            });
            return big_image;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return null;
    }

    /**
     * Shows the centered date pill above the bubble when this message is
     * the first one of its day. Same rule the text message holders use.
     */
    static void bind_date_header(RecyclerView.ViewHolder holder, ViewGroup date_container, TextView date_text)
    {
        try
        {
            date_container.setVisibility(View.GONE);
            int my_position = holder.getAdapterPosition();
            if (my_position == RecyclerView.NO_POSITION)
            {
                return;
            }
            if (MainActivity.message_list_fragment == null)
            {
                return;
            }
            if (MainActivity.message_list_fragment.adapter == null)
            {
                return;
            }

            if (my_position < 1)
            {
                date_text.setText(MainActivity.message_list_fragment.adapter.getDateHeaderText(my_position));
                date_container.setVisibility(View.VISIBLE);
            }
            else
            {
                String here = MainActivity.message_list_fragment.adapter.getDateHeaderText(my_position);
                String before = MainActivity.message_list_fragment.adapter.getDateHeaderText(my_position - 1);
                if (!here.equals(before))
                {
                    date_text.setText(here);
                    date_container.setVisibility(View.VISIBLE);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
