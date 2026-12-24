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

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.net.Uri;
import android.util.Log;

import java.io.InputStream;

import androidx.exifinterface.media.ExifInterface;

/**
 * Reads the photo that the user has picked: turned the right way up, and not
 * bigger than needed. It is only in memory, nothing is written to the phone.
 */
final class ChatBackgroundPhoto
{
    private static final String TAG = "trifa.ChatBgPhoto";

    // the longer side of the photo is never bigger than this
    static final int PHOTO_SIDE_MAX_PX = 2048;

    private ChatBackgroundPhoto()
    {
    }

    /**
     * Do not call this on the UI thread, a big photo takes some time.
     *
     * @return the photo, or null if it can not be read
     */
    static Bitmap read(final ContentResolver resolver, final Uri uri)
    {
        try
        {
            final Bitmap picked = decode_small_enough(resolver, uri);
            if (picked == null)
            {
                return null;
            }
            return turn_and_scale(picked, read_rotation(resolver, uri));
        }
        catch (Throwable t)
        {
            // also catches OutOfMemoryError
            Log.i(TAG, "read:EE:" + t.getMessage());
            return null;
        }
    }

    /** Decodes the photo. Big photos are made smaller while decoding, to save memory. */
    private static Bitmap decode_small_enough(final ContentResolver resolver, final Uri uri) throws Exception
    {
        // first only read the size
        final BitmapFactory.Options size = new BitmapFactory.Options();
        size.inJustDecodeBounds = true;
        try (InputStream in = resolver.openInputStream(uri))
        {
            BitmapFactory.decodeStream(in, null, size);
        }
        if ((size.outWidth <= 0) || (size.outHeight <= 0))
        {
            // not an image
            return null;
        }

        final BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample_size(Math.max(size.outWidth, size.outHeight));
        try (InputStream in = resolver.openInputStream(uri))
        {
            return BitmapFactory.decodeStream(in, null, options);
        }
    }

    /** 1, 2, 4, 8 ...: the photo is decoded with 1/1, 1/2, 1/4, 1/8 ... of its size. */
    static int sample_size(final int longer_side)
    {
        int sample = 1;
        while ((longer_side / (sample * 2)) >= PHOTO_SIDE_MAX_PX)
        {
            sample = sample * 2;
        }
        return sample;
    }

    /** Cameras often save photos sideways, and write into the file how to turn them. */
    private static int read_rotation(final ContentResolver resolver, final Uri uri)
    {
        try (InputStream in = resolver.openInputStream(uri))
        {
            return new ExifInterface(in).getRotationDegrees();
        }
        catch (Exception e)
        {
            // no such information in this file
            return 0;
        }
    }

    private static Bitmap turn_and_scale(final Bitmap picked, final int degrees)
    {
        final int longer_side = Math.max(picked.getWidth(), picked.getHeight());
        // never make a small photo bigger here
        final float scale = Math.min(1f, (float) PHOTO_SIDE_MAX_PX / longer_side);

        final Matrix matrix = new Matrix();
        matrix.postScale(scale, scale);
        matrix.postRotate(degrees);
        final Bitmap turned = Bitmap.createBitmap(picked, 0, 0, picked.getWidth(), picked.getHeight(), matrix, true);
        if (!turned.hasAlpha())
        {
            return turned;
        }

        // see-through parts of an image become white, JPEG would make them black
        final Bitmap result = Bitmap.createBitmap(turned.getWidth(), turned.getHeight(), Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(result);
        canvas.drawColor(Color.WHITE);
        canvas.drawBitmap(turned, 0, 0, new Paint());
        return result;
    }
}
