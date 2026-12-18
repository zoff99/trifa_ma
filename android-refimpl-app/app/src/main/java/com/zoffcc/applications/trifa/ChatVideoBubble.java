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

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

/**
 * A finished video in a chat bubble: one large picture (one frame of the
 * video) with a play mark, in the place where a finished image shows its
 * picture. A tap opens the video in the viewer.
 * <p>
 * How the picture gets there, so that scrolling stays fast:
 * <ul>
 * <li>Drawing a row never reads the video file. It shows a thumbnail only
 * if that is in the RAM cache already, otherwise the loading picture.</li>
 * <li>The thumbnail is asked for THUMB_DELAY_MS after the row came on
 * screen, and only if the row is still on screen then. Rows that only
 * scroll past ask for nothing.</li>
 * <li>ChatVideoThumbnailer makes the frame on a background thread (see
 * there for its safety limits) and tells this class when it is ready.</li>
 * <li>A video that gives no frame goes back to the normal file row.</li>
 * </ul>
 * All methods must be called on the UI thread.
 */
final class ChatVideoBubble
{
    /** The thumbnail fits into a square of this size. The picture area of a bubble is 280dp wide. */
    private static final int THUMB_SIZE_DP = 280;

    /**
     * Upper limit of the thumbnail size in pixels, for screens with very
     * many pixels. A thumbnail of 720 x 720 pixels stays below the 2 MB
     * limit of ChatVideoThumbnailer.
     */
    private static final int THUMB_MAX_PX = 720;

    /** Wait this long, in ms, before the thumbnail of a row is asked for. */
    private static final int THUMB_DELAY_MS = 250;

    /**
     * What the picture view of one row remembers. Each picture view gets
     * one, the first time it shows a video. It is kept as a tag of the view.
     */
    private static final class State
    {
        /** The video this row shows now, null if the row shows no video. */
        String path = null;
        /** The whole row, needed to go back to the file row. */
        View item_view = null;
        /** The play mark above the picture. */
        View play_mark = null;
        /** True once the thumbnail is on screen. */
        boolean thumbnail_shown = false;
        /** The delayed start that still waits, or null. */
        Runnable waiting_load = null;
    }

    /** Cuts the corners of the picture view round, like the corners of an image. */
    private static final ViewOutlineProvider ROUND_CORNERS = new ViewOutlineProvider()
    {
        @Override
        public void getOutline(View view, Outline outline)
        {
            try
            {
                final int radius = ChatUI.dp(view.getContext(), ChatFtOutgoingCard.BIG_IMAGE_CORNER_DP);
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    };

    private ChatVideoBubble()
    {
    }

    /**
     * True if a finished file with this type should show as a video picture.
     * This reads no file, so it is safe to call while a row is drawn.
     */
    static boolean can_show(String mime, String path)
    {
        try
        {
            if ((mime == null) || (path == null))
            {
                return false;
            }
            if (!mime.startsWith("video/"))
            {
                return false;
            }
            // no thumbnails on this Android version, or this video gave none before: file row
            return ChatVideoThumbnailer.supported() && (!ChatVideoThumbnailer.has_failed(path));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return false;
    }

    /**
     * The intent that opens this video in the viewer. The caller adds the
     * chat ("friend_pubkey" or "group_identifier"), so that a swipe in the
     * viewer goes on to the other images and videos of that chat.
     *
     * @param storage_frame_work true if path is a content Uri (a sent file that was not copied)
     */
    static Intent viewer_intent(Context context, String path, boolean storage_frame_work)
    {
        final Intent intent = new Intent(context, ImageviewerActivity.class);
        intent.putExtra(ImageviewerActivity.EXTRA_OPEN_AS_VIDEO, true);
        intent.putExtra("image_filename", path);
        if (storage_frame_work)
        {
            // same extra as the outgoing image bubble uses
            intent.putExtra("storage_frame_work", "1");
        }
        return intent;
    }

    /**
     * Shows a finished video as one large picture instead of the file row.
     * Taps work like on an image, see ChatFtOutgoingCard.show_big_image().
     * <p>
     * The caller must set up the file row first, like for any other file:
     * the row is shown again if the video gives no thumbnail.
     *
     * @param path         the video: a path in the encrypted storage (received),
     *                     a normal path or a content Uri (sent)
     * @param bubble       the bubble view that the tap / long press listeners expect
     * @param group_chat   true in a group chat: it keeps its own list of selected messages
     */
    static void show(final View itemView, final String path, final Intent viewer_intent, final View bubble,
                     final View.OnClickListener bubble_click, final View.OnLongClickListener bubble_long_click,
                     final boolean group_chat)
    {
        try
        {
            final View play_mark = itemView.findViewById(R.id.ft_big_image_play);
            if ((path == null) || (play_mark == null))
            {
                // the file row stays
                return;
            }
            final ImageView big_image = ChatFtOutgoingCard.show_big_picture_area(itemView, viewer_intent, bubble,
                                                                                 bubble_click, bubble_long_click,
                                                                                 group_chat);
            if (big_image == null)
            {
                return;
            }
            big_image.setOutlineProvider(ROUND_CORNERS);
            big_image.setClipToOutline(true);

            final State state = state_of(big_image);
            cancel_waiting_load(big_image, state);
            state.path = path;
            state.item_view = itemView;
            state.play_mark = play_mark;
            state.thumbnail_shown = false;

            final Bitmap ready = ChatVideoThumbnailer.cached(path, thumb_size_px(big_image.getContext()));
            if (ready != null)
            {
                show_thumbnail(big_image, state, ready);
                return;
            }
            // not made yet: the loading picture that an image shows too, the frame comes later
            play_mark.setVisibility(View.GONE);
            big_image.setImageResource(R.drawable.round_loading_animation);
            load_if_needed(big_image, state);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Takes the video picture away from a row: nothing waits any more and
     * the play mark is hidden. ChatFtOutgoingCard.reset_big_content() calls
     * this, so every row starts clean before it is filled again.
     */
    static void reset(View itemView)
    {
        try
        {
            final View play_mark = itemView.findViewById(R.id.ft_big_image_play);
            if (play_mark != null)
            {
                play_mark.setVisibility(View.GONE);
            }
            final ImageView big_image = itemView.findViewById(R.id.ft_big_image);
            if (big_image == null)
            {
                return;
            }
            final Object known = big_image.getTag(R.id.ft_big_image_play);
            if (!(known instanceof State))
            {
                // this row never showed a video
                return;
            }
            final State state = (State) known;
            cancel_waiting_load(big_image, state);
            if (state.path != null)
            {
                // it showed a video until now: take the frame and the round cut away
                big_image.setImageDrawable(null);
                big_image.setClipToOutline(false);
            }
            state.path = null;
            state.thumbnail_shown = false;
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The size of the thumbnail a bubble asks for, in pixels. */
    private static int thumb_size_px(Context context)
    {
        return Math.min(ChatUI.dp(context, THUMB_SIZE_DP), THUMB_MAX_PX);
    }

    /**
     * The state of this picture view. The first call makes it and starts
     * to watch when the view comes on screen and leaves it.
     */
    private static State state_of(final ImageView big_image)
    {
        final Object known = big_image.getTag(R.id.ft_big_image_play);
        if (known instanceof State)
        {
            return (State) known;
        }
        final State state = new State();
        big_image.setTag(R.id.ft_big_image_play, state);
        big_image.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener()
        {
            @Override
            public void onViewAttachedToWindow(View v)
            {
                // the row is on screen (again): go on if its thumbnail is still missing
                load_if_needed(big_image, state);
            }

            @Override
            public void onViewDetachedFromWindow(View v)
            {
                // the row left the screen: it asks for nothing
                cancel_waiting_load(big_image, state);
            }
        });
        return state;
    }

    /** Stops the delayed start of this row, if one waits. */
    private static void cancel_waiting_load(ImageView big_image, State state)
    {
        try
        {
            if (state.waiting_load != null)
            {
                big_image.removeCallbacks(state.waiting_load);
                state.waiting_load = null;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * If this row shows a video without its thumbnail: takes the thumbnail
     * from the cache, or starts the wait before it is asked for. A row that
     * is not on screen does not wait: onViewAttachedToWindow() calls this
     * again when it comes on screen.
     */
    private static void load_if_needed(final ImageView big_image, final State state)
    {
        try
        {
            cancel_waiting_load(big_image, state);
            final String path = state.path;
            if ((path == null) || state.thumbnail_shown)
            {
                return;
            }
            final Bitmap ready = ChatVideoThumbnailer.cached(path, thumb_size_px(big_image.getContext()));
            if (ready != null)
            {
                // another row or an earlier visit made it meanwhile
                show_thumbnail(big_image, state, ready);
                return;
            }
            if (!big_image.isAttachedToWindow())
            {
                return;
            }
            final Runnable load = new Runnable()
            {
                @Override
                public void run()
                {
                    state.waiting_load = null;
                    request_thumbnail(big_image, state, path);
                }
            };
            state.waiting_load = load;
            big_image.postDelayed(load, THUMB_DELAY_MS);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The wait is over: asks for the thumbnail if the row still shows this video on screen. */
    private static void request_thumbnail(final ImageView big_image, final State state, final String path)
    {
        try
        {
            if ((!path.equals(state.path)) || state.thumbnail_shown || (!big_image.isAttachedToWindow()))
            {
                // the row shows something else now, or it left the screen
                return;
            }
            if ((!ChatVideoThumbnailer.supported()) || ChatVideoThumbnailer.has_failed(path))
            {
                // thumbnails got switched off or this video failed meanwhile: there will be no answer
                back_to_file_row(state);
                return;
            }
            // "wanted" is null = always wanted: the wait already sorted out the rows that only scrolled past
            ChatVideoThumbnailer.request(big_image.getContext(), path, thumb_size_px(big_image.getContext()), null,
                                         new ChatVideoThumbnailer.Callback()
                                         {
                                             @Override
                                             public void on_thumbnail(String p, Bitmap bitmap)
                                             {
                                                 on_thumbnail_ready(big_image, state, p, bitmap);
                                             }
                                         });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** The thumbnailer has an answer. bitmap is null if the video gave no frame. */
    private static void on_thumbnail_ready(ImageView big_image, State state, String path, Bitmap bitmap)
    {
        try
        {
            if ((path == null) || (!path.equals(state.path)))
            {
                // the row shows another message by now
                return;
            }
            if (bitmap == null)
            {
                back_to_file_row(state);
                return;
            }
            show_thumbnail(big_image, state, bitmap);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** Puts the frame and the play mark on screen. */
    private static void show_thumbnail(ImageView big_image, State state, Bitmap bitmap)
    {
        state.thumbnail_shown = true;
        big_image.setImageBitmap(bitmap);
        if (state.play_mark != null)
        {
            state.play_mark.setVisibility(View.VISIBLE);
        }
    }

    /** No thumbnail for this video: the row looks like any other finished file again. */
    private static void back_to_file_row(State state)
    {
        if (state.item_view != null)
        {
            // this also calls reset() above
            ChatFtOutgoingCard.reset_big_content(state.item_view);
        }
    }
}
