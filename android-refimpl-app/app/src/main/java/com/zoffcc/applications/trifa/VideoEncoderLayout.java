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

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.util.Log;

import java.nio.ByteBuffer;

/**
 * Puts an NV12 video frame into the input buffer of the video encoder.
 * <p>
 * NV12 is the Y plane (brightness), and after it the UV plane (color).
 * Some encoders want longer rows (stride), or some unused rows between the
 * 2 planes (slice height). For example 1280x720 can need 736 rows for Y.
 * If we ignore that, the colors are shifted up in the video.
 */
final class VideoEncoderLayout
{
    private static final String TAG = "trifa.VideoEncLayout";

    // the UV plane has half as many rows as the Y plane
    private static final int UV_ROWS_DIV = 2;

    // bytes from one row to the next row
    private final int stride;
    // rows from the start of the Y plane to the start of the UV plane
    private final int slice_height;

    VideoEncoderLayout(final int stride, final int slice_height)
    {
        this.stride = stride;
        this.slice_height = slice_height;
    }

    /** Asks the encoder for its layout. Call this after the encoder is started. */
    static VideoEncoderLayout read_from(final MediaCodec encoder, final int width, final int height)
    {
        int stride = width;
        int slice_height = height;
        try
        {
            final MediaFormat format = encoder.getInputFormat();
            stride = read_value(format, MediaFormat.KEY_STRIDE, width);
            slice_height = read_value(format, MediaFormat.KEY_SLICE_HEIGHT, height);
        }
        catch (Exception e)
        {
            Log.i(TAG, "read_from:EE:" + e.getMessage());
        }
        Log.i(TAG, "read_from:w=" + width + " h=" + height + " stride=" + stride + " slice_height=" + slice_height);
        return new VideoEncoderLayout(stride, slice_height);
    }

    /** Not all encoders set these values. Then the plane has no extra bytes: use the minimum. */
    private static int read_value(final MediaFormat format, final String key, final int minimum)
    {
        if (!format.containsKey(key))
        {
            return minimum;
        }
        return Math.max(minimum, format.getInteger(key));
    }

    /**
     * Copies the frame into the encoder buffer.
     *
     * @param nv12 the frame without any extra bytes
     * @return how many bytes of the encoder buffer are used
     */
    int put_frame(final ByteBuffer encoder_buffer, final byte[] nv12, final int width, final int height)
    {
        final int y_size = width * height;
        final int uv_rows = height / UV_ROWS_DIV;
        final int frame_size = y_size + (width * uv_rows);
        final int uv_start = stride * slice_height;
        final int needed_size = uv_start + (stride * uv_rows);

        encoder_buffer.clear();
        final boolean no_extra_bytes = (stride == width) && (slice_height == height);
        if ((no_extra_bytes) || (needed_size > encoder_buffer.capacity()))
        {
            encoder_buffer.put(nv12, 0, frame_size);
            return frame_size;
        }

        put_plane(encoder_buffer, 0, nv12, 0, width, height);
        put_plane(encoder_buffer, uv_start, nv12, y_size, width, uv_rows);

        // some encoders expect that the UV plane also has its unused rows
        final int full_size = uv_start + (stride * (slice_height / UV_ROWS_DIV));
        return Math.min(full_size, encoder_buffer.capacity());
    }

    private void put_plane(final ByteBuffer encoder_buffer, final int buffer_start, final byte[] nv12,
                           final int nv12_start, final int width, final int rows)
    {
        for (int row = 0; row < rows; row++)
        {
            encoder_buffer.position(buffer_start + (row * stride));
            encoder_buffer.put(nv12, nv12_start + (row * width), width);
        }
    }
}
