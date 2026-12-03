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
 *   -> one worker thread converts YUV to RGB and fills one Bitmap
 *   -> the Bitmap is shown in the second video tile.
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
    private static Bitmap bitmap = null;

    private static HandlerThread worker_thread = null;
    private static Handler worker_handler = null;
    private static Runnable worker_runnable = null;

    /** The tile that shows the second call, set by CallingActivity. */
    private static ImageView target_view = null;
    private static volatile boolean render_visible = false;

    static void set_target_view(ImageView view)
    {
        target_view = view;
    }

    static void set_render_visible(boolean visible)
    {
        render_visible = visible;
    }

    /**
     * (Re)allocate the incoming buffer for a new frame size and hand it to
     * native code as call slot 1. Called from the toxav callback thread.
     */
    static void allocate(int width, int height, long ystride, long ustride, long vstride)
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

            int size = (ys * height) + (us * (height / 2)) + (vs * (height / 2));

            if (size <= 0)
            {
                return;
            }

            synchronized (snap_lock)
            {
                buffer = ByteBuffer.allocateDirect(size);
                buffer_size = size;
                logical_width = width;
                logical_height = height;
                y_stride = ys;
                u_stride = us;
                v_stride = vs;
                snap = new byte[size];
                snap_ready = false;
            }

            MainActivity.set_JNI_video_buffer_slot(buffer, ys, height, 1);
            Log.i(TAG, "allocate:slot=1 w=" + width + " h=" + height + " bytes=" + size);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    /** Give the buffer back and forget the frame size. */
    static void release()
    {
        try
        {
            MainActivity.set_JNI_video_buffer_slot(null, 0, 0, 1);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }

        synchronized (snap_lock)
        {
            buffer = null;
            buffer_size = 0;
            logical_width = 0;
            logical_height = 0;
            snap = null;
            snap_ready = false;
        }

        if (bitmap != null)
        {
            try
            {
                if (!bitmap.isRecycled())
                {
                    bitmap.recycle();
                }
            }
            catch (Throwable e)
            {
                e.printStackTrace();
            }

            bitmap = null;
        }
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

            ensure_worker();
            worker_handler.removeCallbacks(worker_runnable);
            worker_handler.post(worker_runnable);
        }
        catch (Throwable e)
        {
            e.printStackTrace();
        }
    }

    private static void ensure_worker()
    {
        if (worker_thread != null)
        {
            return;
        }

        worker_thread = new HandlerThread("call2-video");
        worker_thread.start();
        worker_handler = new Handler(worker_thread.getLooper());
        worker_runnable = new Runnable()
        {
            @Override
            public void run()
            {
                render_one_frame();
            }
        };
    }

    private static void render_one_frame()
    {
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

            if (!render_visible)
            {
                return;
            }

            final ImageView view = target_view;

            if (view == null)
            {
                return;
            }

            if ((w <= 0) || (h <= 0))
            {
                return;
            }

            if ((rgb_pixels == null) || (rgb_pixels.length < (w * h)))
            {
                rgb_pixels = new int[w * h];
            }

            MainActivity.convertYUVtoRGB_native(worker_buf, rgb_pixels, w, h, ys, us, vs);

            if ((bitmap == null) || (bitmap.getWidth() != w) || (bitmap.getHeight() != h) || bitmap.isRecycled())
            {
                if (bitmap != null)
                {
                    try
                    {
                        if (!bitmap.isRecycled())
                        {
                            bitmap.recycle();
                        }
                    }
                    catch (Throwable e)
                    {
                        e.printStackTrace();
                    }
                }

                bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
            }

            bitmap.setPixels(rgb_pixels, 0, w, 0, 0, w, h);

            final Bitmap shown = bitmap;
            view.post(new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        view.setImageBitmap(shown);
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

    /** Stop the worker thread, used when the second call is gone for good. */
    static void shutdown()
    {
        release();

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
