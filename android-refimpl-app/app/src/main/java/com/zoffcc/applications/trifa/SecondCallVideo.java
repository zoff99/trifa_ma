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

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.widget.ImageView;

import java.nio.ByteBuffer;

/**
 * Incoming video of the SECOND call (call slot 1).
 *
 * The first call keeps using the existing pipeline in MainActivity, this
 * class is a small self contained copy of it for the second call only:
 *
 *   native code writes into our own direct ByteBuffer (slot 1)
 *   -> on_frame() copies the newest frame into a snapshot (conflation,
 *      older pending frames are dropped)
 *   -> one worker thread converts YUV to RGB and fills a Bitmap
 *   -> the Bitmap is shown in the second video tile.
 *
 * Bitmap lifetime rules (this is what keeps the UI from crashing):
 *
 *   1. a Bitmap is NEVER recycled here. Once a Bitmap has been handed to
 *      an ImageView, the view (and the render thread) may still draw it
 *      at any time. Recycling it produces
 *      "Canvas: trying to use a recycled bitmap". We only drop our own
 *      references and let the garbage collector free the memory.
 *   2. the worker never fills the Bitmap that is on screen right now,
 *      and not the one that is already on its way to the screen. Two
 *      Bitmaps are enough: worker and view take turns. If both are busy
 *      the frame is dropped (conflation).
 *   3. every release() bumps a generation counter. Work that was already
 *      queued for the UI thread checks the counter and does nothing if
 *      the call is gone.
 *
 * Nothing here is used until a second call is accepted, so a single call
 * is completely unaffected.
 */
public class SecondCallVideo
{
    private static final String TAG = "trifa.SecondCallVideo";

    /** Direct buffer that native code fills, registered as slot 1. */
    private static ByteBuffer buffer = null;
    private static int buffer_size = 0;

    private static int logical_width = 0;
    private static int logical_height = 0;
    private static int y_stride = 0;
    private static int u_stride = 0;
    private static int v_stride = 0;

    private static final Object snap_lock = new Object();
    private static byte[] snap = null;
    private static int snap_w = 0;
    private static int snap_h = 0;
    private static int snap_ys = 0;
    private static int snap_us = 0;
    private static int snap_vs = 0;
    private static int snap_len = 0;
    private static boolean snap_ready = false;

    private static byte[] worker_buf = null;
    private static int[] rgb_pixels = null;

    /** Guards the two render Bitmaps and the "who owns what" state. */
    private static final Object bitmap_lock = new Object();
    private static Bitmap bitmap_a = null;
    private static Bitmap bitmap_b = null;
    /** Set by the UI thread only, the Bitmap the view shows right now. */
    private static Bitmap bitmap_displayed = null;
    /** The Bitmap that is on its way to the view (worker wrote it). */
    private static Bitmap bitmap_pending = null;
    private static long bitmap_pending_since = 0;
    /** If the view never picks a frame up, do not block forever. */
    private static final long PENDING_TIMEOUT_MS = 500;

    /** Bumped on every release, so old queued UI work is ignored. */
    private static volatile int generation = 0;

    /** Diagnostics: how many frames we rendered and how many we dropped. */
    private static long frames_shown = 0;
    private static long frames_dropped = 0;

    private static final Object worker_lock = new Object();
    private static HandlerThread worker_thread = null;
    private static Handler worker_handler = null;
    private static Runnable worker_runnable = null;

    /** The tile that shows the second call, set by CallingActivity. */
    private static volatile ImageView target_view = null;
    private static volatile boolean render_visible = false;

    static void set_target_view(ImageView view)
    {
        final ImageView old = target_view;
        target_view = view;

        if ((old != null) && (old != view))
        {
            // the old tile must not keep showing a frame of a call that
            // is gone. Clear it on the UI thread, never recycle anything.
            clear_view(old);
        }
    }

    static void set_render_visible(boolean visible)
    {
        render_visible = visible;
    }

    /** Remove the picture from a tile, always on the UI thread. */
    private static void clear_view(final ImageView view)
    {
        if (view == null)
        {
            return;
        }

        try
        {
            view.post(new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        view.setImageDrawable(null);
                    }
                    catch (Throwable e)
                    {
                        e.printStackTrace();
                    }
                }
            });
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /** Read this BEFORE looking up the call that a frame belongs to. */
    static int current_generation()
    {
        return generation;
    }

    /**
     * (Re)allocate the incoming buffer for a new frame size and hand it to
     * native code as call slot 1. Called from the toxav callback thread.
     */
    static void allocate(int expected_generation, int width, int height, long ystride, long ustride, long vstride)
    {
        try
        {
            if ((width <= 0) || (height <= 0))
            {
                return;
            }

            int ys = (int) Math.max(width, Math.abs(ystride));
            int us = (int) Math.max((width / 2), Math.abs(ustride));
            int vs = (int) Math.max((width / 2), Math.abs(vstride));

            long size_long = ((long) ys * height) + ((long) us * (height / 2)) + ((long) vs * (height / 2));

            if ((size_long <= 0) || (size_long > (32L * 1024L * 1024L)))
            {
                Log.w(TAG, "allocate:implausible frame size w=" + width + " h=" + height);
                return;
            }

            int size = (int) size_long;

            // Native code gets the buffer inside the lock too. Otherwise a
            // release() on the main thread could come in between, and the
            // buffer of an ended call would be registered again.
            synchronized (snap_lock)
            {
                if (expected_generation != generation)
                {
                    // the second call changed while this frame was handled
                    return;
                }

                buffer = ByteBuffer.allocateDirect(size);
                buffer_size = size;
                logical_width = width;
                logical_height = height;
                y_stride = ys;
                u_stride = us;
                v_stride = vs;
                snap = new byte[size];
                snap_ready = false;
                MainActivity.set_JNI_video_buffer_slot(buffer, ys, height, 1);
            }

            Log.i(TAG, "allocate:slot=1 w=" + width + " h=" + height + " bytes=" + size);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Give the buffer back and forget the frame size. The Bitmaps are only
     * dropped, never recycled: the view may still be drawing them.
     */
    static void release()
    {
        synchronized (snap_lock)
        {
            generation++;

            try
            {
                MainActivity.set_JNI_video_buffer_slot(null, 0, 0, 1);
            }
            catch (Throwable e)
            {
                e.printStackTrace();
            }

            buffer = null;
            buffer_size = 0;
            logical_width = 0;
            logical_height = 0;
            snap = null;
            snap_ready = false;
        }

        final ImageView view = target_view;

        synchronized (bitmap_lock)
        {
            bitmap_a = null;
            bitmap_b = null;
            bitmap_displayed = null;
            bitmap_pending = null;
            bitmap_pending_since = 0;
            frames_shown = 0;
            frames_dropped = 0;
        }

        clear_view(view);
    }

    /** Do we already have a buffer that fits this frame? */
    static boolean matches(int width, int height, long ystride, long ustride, long vstride)
    {
        synchronized (snap_lock)
        {
            if (buffer == null)
            {
                return false;
            }

            int ys = (int) Math.max(width, Math.abs(ystride));
            int us = (int) Math.max((width / 2), Math.abs(ustride));
            int vs = (int) Math.max((width / 2), Math.abs(vstride));

            return (logical_width == width) && (logical_height == height) &&
                   (y_stride == ys) && (u_stride == us) && (v_stride == vs);
        }
    }

    /**
     * A decoded frame of the second call arrived. Copy it into the snapshot
     * and let the worker render it. Only the newest frame is kept.
     */
    static void on_frame()
    {
        try
        {
            synchronized (snap_lock)
            {
                if ((buffer == null) || (snap == null) || (buffer_size <= 0))
                {
                    return;
                }

                if (snap.length < buffer_size)
                {
                    return;
                }

                buffer.position(0);
                buffer.get(snap, 0, buffer_size);
                snap_w = logical_width;
                snap_h = logical_height;
                snap_ys = y_stride;
                snap_us = u_stride;
                snap_vs = v_stride;
                snap_len = buffer_size;
                snap_ready = true;
            }

            final Handler handler = ensure_worker();

            if ((handler == null) || (worker_runnable == null))
            {
                return;
            }

            handler.removeCallbacks(worker_runnable);
            handler.post(worker_runnable);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    private static Handler ensure_worker()
    {
        synchronized (worker_lock)
        {
            if (worker_handler != null)
            {
                return worker_handler;
            }

            worker_thread = new HandlerThread("call2-video");
            worker_thread.start();
            worker_runnable = new Runnable()
            {
                @Override
                public void run()
                {
                    render_one_frame();
                }
            };
            worker_handler = new Handler(worker_thread.getLooper());

            return worker_handler;
        }
    }

    /**
     * Pick the Bitmap the worker may fill: neither the one on screen nor
     * the one already queued for the screen. Returns null if both are
     * busy, the caller then drops the frame.
     */
    private static Bitmap acquire_render_bitmap(int w, int h)
    {
        synchronized (bitmap_lock)
        {
            final long now = System.currentTimeMillis();

            if ((bitmap_pending != null) && ((now - bitmap_pending_since) > PENDING_TIMEOUT_MS))
            {
                // the view never showed this frame (tile hidden or gone),
                // the Bitmap is free again. It is NOT recycled.
                bitmap_pending = null;
            }

            Bitmap candidate;
            boolean use_a;

            /* An EMPTY slot is free. This test must come first: at the
             * very first frame bitmap_a, bitmap_b and bitmap_displayed
             * are all null, and "null != null" is false, so without this
             * check both slots looked busy and every frame was dropped
             * (the tile stayed black). */
            if (bitmap_a == null)
            {
                candidate = null;
                use_a = true;
            }
            else if (bitmap_b == null)
            {
                candidate = null;
                use_a = false;
            }
            else if ((bitmap_a != bitmap_displayed) && (bitmap_a != bitmap_pending))
            {
                candidate = bitmap_a;
                use_a = true;
            }
            else if ((bitmap_b != bitmap_displayed) && (bitmap_b != bitmap_pending))
            {
                candidate = bitmap_b;
                use_a = false;
            }
            else
            {
                /* both Bitmaps really are with the UI right now */
                frames_dropped++;
                return null;
            }

            if ((candidate == null) || (candidate.getWidth() != w) || (candidate.getHeight() != h) ||
                candidate.isRecycled())
            {
                // the old Bitmap is NOT recycled, the view may still draw it
                candidate = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);

                if (use_a)
                {
                    bitmap_a = candidate;
                }
                else
                {
                    bitmap_b = candidate;
                }
            }

            bitmap_pending = candidate;
            bitmap_pending_since = now;

            return candidate;
        }
    }

    private static void render_one_frame()
    {
        final int my_generation = generation;

        try
        {
            int w;
            int h;
            int ys;
            int us;
            int vs;
            int len;

            synchronized (snap_lock)
            {
                if (!snap_ready)
                {
                    return;
                }

                w = snap_w;
                h = snap_h;
                ys = snap_ys;
                us = snap_us;
                vs = snap_vs;
                len = snap_len;

                if ((worker_buf == null) || (worker_buf.length < len))
                {
                    worker_buf = new byte[len];
                }

                System.arraycopy(snap, 0, worker_buf, 0, len);
                snap_ready = false;
            }

            if ((!render_visible) || (my_generation != generation))
            {
                return;
            }

            final ImageView view = target_view;

            if (view == null)
            {
                return;
            }

            if ((w <= 0) || (h <= 0) || (((long) w * h) > (16L * 1024L * 1024L)))
            {
                return;
            }

            if ((rgb_pixels == null) || (rgb_pixels.length < (w * h)))
            {
                rgb_pixels = new int[w * h];
            }

            MainActivity.convertYUVtoRGB_native(worker_buf, rgb_pixels, w, h, ys, us, vs);

            if (my_generation != generation)
            {
                return;
            }

            final Bitmap shown = acquire_render_bitmap(w, h);

            if (shown == null)
            {
                // both Bitmaps are with the UI right now, drop this frame
                return;
            }

            show_frame_on_ui(w, h, view, shown, my_generation);
        }
        catch (Throwable e)
        {
            e.printStackTrace();

            synchronized (bitmap_lock)
            {
                bitmap_pending = null;
            }
        }
    }

    /** Part of render_one_frame(): shows a decoded frame of the second call. */
    private static void show_frame_on_ui(final int w, final int h, final ImageView view, final Bitmap shown, final int my_generation) throws Throwable
    {
        shown.setPixels(rgb_pixels, 0, w, 0, 0, w, h);

        final boolean posted = view.post(new Runnable()
        {
            @Override
            public void run()
            {
                try
                {
                    if (my_generation != generation)
                    {
                        return;
                    }

                    if (shown.isRecycled())
                    {
                        return;
                    }

                    if (target_view != view)
                    {
                        return;
                    }

                    view.setImageBitmap(shown);

                    synchronized (bitmap_lock)
                    {
                        bitmap_displayed = shown;
                    }

                    frames_shown++;

                    if (frames_shown == 1)
                    {
                        Log.i(TAG, "first frame shown w=" + shown.getWidth() + " h=" + shown.getHeight());
                    }
                    else if ((frames_shown % 300) == 0)
                    {
                        Log.i(TAG, "frames shown=" + frames_shown + " dropped=" + frames_dropped);
                    }
                }
                catch (Throwable e)
                {
                    e.printStackTrace();
                }
                finally
                {
                    synchronized (bitmap_lock)
                    {
                        if (bitmap_pending == shown)
                        {
                            bitmap_pending = null;
                        }
                    }
                }
            }
        });

        if (!posted)
        {
            // the view is gone, nobody will ever show this frame
            synchronized (bitmap_lock)
            {
                if (bitmap_pending == shown)
                {
                    bitmap_pending = null;
                }
            }
        }
    }

    /** Stop the worker thread, used when the second call is gone for good. */
    static void shutdown()
    {
        release();

        synchronized (worker_lock)
        {
            try
            {
                if (worker_thread != null)
                {
                    worker_thread.quitSafely();
                }
            }
            catch (Throwable e)
            {
                e.printStackTrace();
            }

            worker_thread = null;
            worker_handler = null;
            worker_runnable = null;
        }
    }
}
