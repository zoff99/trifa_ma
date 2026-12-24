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

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * Draws a photo so that it covers the whole area.
 * <p>
 * Fill:    the photo keeps its proportions, what does not fit is cut off.
 * Stretch: the whole photo is visible, but its proportions change.
 */
final class ChatBackgroundDrawable extends Drawable
{
    private static final int ALPHA_MAX = 255;
    private static final int PERCENT_MAX = 100;

    private final Bitmap photo;
    private final boolean stretch;
    private final int darken_color;
    private final Matrix matrix = new Matrix();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    // the size that the photo is made for
    private int full_width = 0;
    private int full_height = 0;

    ChatBackgroundDrawable(final Bitmap photo, final boolean stretch, final int darken_percent)
    {
        this.photo = photo;
        this.stretch = stretch;
        final int percent = Math.max(0, Math.min(PERCENT_MAX, darken_percent));
        this.darken_color = Color.argb((percent * ALPHA_MAX) / PERCENT_MAX, 0, 0, 0);
    }

    @Override
    protected void onBoundsChange(final Rect bounds)
    {
        if (bounds.width() != full_width)
        {
            // another width: the phone was rotated, start again
            full_width = bounds.width();
            full_height = bounds.height();
        }
        else
        {
            // the keyboard makes the area smaller: keep the full height,
            // so that the photo does not jump or change its size
            full_height = Math.max(full_height, bounds.height());
        }
        calculate_matrix();
    }

    private void calculate_matrix()
    {
        final float scale_x = (float) full_width / photo.getWidth();
        final float scale_y = (float) full_height / photo.getHeight();
        if (stretch)
        {
            matrix.setScale(scale_x, scale_y);
        }
        else
        {
            // the bigger scale covers the area, then move the photo to the center
            final float scale = Math.max(scale_x, scale_y);
            matrix.setScale(scale, scale);
            matrix.postTranslate((full_width - (photo.getWidth() * scale)) / 2f,
                                 (full_height - (photo.getHeight() * scale)) / 2f);
        }
    }

    @Override
    public void draw(final Canvas canvas)
    {
        if (photo.isRecycled())
        {
            // drawing a recycled bitmap would crash
            return;
        }
        final Rect bounds = getBounds();
        canvas.save();
        canvas.clipRect(bounds);
        canvas.translate(bounds.left, bounds.top);
        canvas.drawBitmap(photo, matrix, paint);
        canvas.drawColor(darken_color);
        canvas.restore();
    }

    @Override
    public void setAlpha(final int alpha)
    {
        // not needed: the background is always fully visible
    }

    @Override
    public void setColorFilter(final ColorFilter color_filter)
    {
        // not needed
    }

    @Override
    public int getOpacity()
    {
        return PixelFormat.OPAQUE;
    }
}
