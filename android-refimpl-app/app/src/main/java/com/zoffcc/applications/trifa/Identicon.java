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
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

/**
 * Creates the default avatar (the "identicon") of a Tox public key.
 * <p>
 * This is the whole algorithm. The same public key always gives the same picture,
 * and other Tox clients show the same picture too.
 * IDENTICON.md explains every step, with an example to check your own code against.
 * <pre>
 * 1. hash       = SHA-256 of the 32 bytes of the public key (this gives 32 new bytes)
 * 2. dark color = from hash bytes 26 to 31
 * 3. light color = from hash bytes 20 to 25
 * 4. dots       = from hash bytes 0 to 14: even byte -> dark dot, odd byte -> light dot
 * 5. draw 5 x 5 square dots, the left side is the mirror image of the right side
 * </pre>
 */
public class Identicon
{
    // the picture has 5 x 5 dots
    private static final int GRID_SIZE = 5;
    private static final int CENTER_COLUMN = 2;
    // only 3 columns come from the hash, the other 2 columns are mirrored
    private static final int COLUMNS_FROM_HASH = 3;

    // where in the hash the 2 colors are
    private static final int DARK_COLOR_FIRST_BYTE = 26;
    private static final int LIGHT_COLOR_FIRST_BYTE = 20;
    private static final int BYTES_PER_COLOR = 6;
    // the biggest number that fits into 6 bytes
    private static final long COLOR_NUMBER_MAX = 0xFFFFFFFFFFFFL;

    // both colors have the same saturation, only the lightness is different
    private static final float SATURATION = 0.5f;
    private static final float DARK_LIGHTNESS = 0.3f;
    private static final float LIGHT_LIGHTNESS = 0.8f;

    // size of the picture in pixels
    private static final int IMAGE_PX = 275;
    private static final int DOT_PX = 40;
    private static final int BORDER_PX = (IMAGE_PX - (GRID_SIZE * DOT_PX)) / 2;

    private static final int HEX_BASE = 16;
    private static final int HEX_CHARS_PER_BYTE = 2;
    private static final int BITS_PER_BYTE = 8;
    private static final int BYTE_MASK = 0xFF;
    private static final int RGB_MAX = 255;

    /**
     * Creates the picture.
     *
     * @param pubkey_hex the public key as 64 hex characters (NOT the longer Tox ID)
     */
    static Bitmap create_bitmap(final String pubkey_hex)
    {
        final byte[] hash = TrifaSetPatternActivity.sha256(hex_to_bytes(pubkey_hex));

        final int dark_color = color_from_hash(hash, DARK_COLOR_FIRST_BYTE, DARK_LIGHTNESS);
        final int light_color = color_from_hash(hash, LIGHT_COLOR_FIRST_BYTE, LIGHT_LIGHTNESS);

        final Bitmap bitmap = Bitmap.createBitmap(IMAGE_PX, IMAGE_PX, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        final Paint light_paint = new Paint();
        light_paint.setColor(light_color);
        light_paint.setStyle(Paint.Style.FILL);

        // fill everything with the dark color, then only the light dots must be drawn
        canvas.drawColor(dark_color);

        for (int row = 0; row < GRID_SIZE; row++)
        {
            for (int column = 0; column < GRID_SIZE; column++)
            {
                if (is_light_dot(hash, row, column))
                {
                    final int left = BORDER_PX + (column * DOT_PX);
                    final int top = BORDER_PX + (row * DOT_PX);
                    canvas.drawRect(left, top, left + DOT_PX, top + DOT_PX, light_paint);
                }
            }
        }

        return bitmap;
    }

    /** One hash byte decides about one dot: even number -> dark, odd number -> light. */
    static boolean is_light_dot(final byte[] hash, final int row, final int column)
    {
        // columns 0 1 2 3 4 have the distance 2 1 0 1 2, so left and right are the same
        final int distance_from_center = Math.abs(column - CENTER_COLUMN);
        final int hash_position = (row * COLUMNS_FROM_HASH) + distance_from_center;
        return (hash[hash_position] & 1) == 1;
    }

    /** 6 bytes of the hash choose the hue (which color it is: red, green, blue ...). */
    static int color_from_hash(final byte[] hash, final int first_byte, final float lightness)
    {
        // read the 6 bytes as 1 big number, the first byte is the most significant one
        long number = 0;
        for (int i = 0; i < BYTES_PER_COLOR; i++)
        {
            // Java bytes are signed (-128 to 127), the mask makes it 0 to 255
            number = (number << BITS_PER_BYTE) | (hash[first_byte + i] & BYTE_MASK);
        }

        // scale it to 0.0 ... 1.0
        final float hue = (float) ((double) number / (double) COLOR_NUMBER_MAX);
        return hsl_to_rgb(hue, SATURATION, lightness);
    }

    /**
     * Converts hue, saturation and lightness (each 0.0 to 1.0) to a normal RGB color.
     * see: https://stackoverflow.com/questions/2353211/hsl-to-rgb-color-conversion
     */
    private static int hsl_to_rgb(final float hue, final float saturation, final float lightness)
    {
        // the strongest and the weakest value that red, green and blue can have
        final float high;
        if (lightness < 0.5f)
        {
            high = lightness * (1 + saturation);
        }
        else
        {
            high = lightness + saturation - lightness * saturation;
        }
        final float low = 2 * lightness - high;

        // red, green and blue are each 1/3 of the color wheel apart
        final float red = rgb_part(low, high, hue + 1f / 3f);
        final float green = rgb_part(low, high, hue);
        final float blue = rgb_part(low, high, hue - 1f / 3f);

        // cut off the digits after the point, do NOT round
        return Color.rgb((int) (red * RGB_MAX), (int) (green * RGB_MAX), (int) (blue * RGB_MAX));
    }

    /** How strong red, green or blue is at this position of the color wheel. */
    private static float rgb_part(final float low, final float high, final float wheel_position)
    {
        // the color wheel is a circle: after 1.0 it starts again at 0.0
        float position = wheel_position;
        if (position < 0f)
        {
            position += 1f;
        }
        if (position > 1f)
        {
            position -= 1f;
        }

        if (position < 1f / 6f)
        {
            // going up
            return low + (high - low) * 6f * position;
        }
        if (position < 1f / 2f)
        {
            return high;
        }
        if (position < 2f / 3f)
        {
            // going down
            return low + (high - low) * (2f / 3f - position) * 6f;
        }
        return low;
    }

    /** "0A1B..." to bytes, 2 hex characters are 1 byte. */
    private static byte[] hex_to_bytes(final String hex)
    {
        final byte[] bytes = new byte[hex.length() / HEX_CHARS_PER_BYTE];
        for (int i = 0; i < bytes.length; i++)
        {
            final int start = i * HEX_CHARS_PER_BYTE;
            bytes[i] = (byte) Integer.parseInt(hex.substring(start, start + HEX_CHARS_PER_BYTE), HEX_BASE);
        }
        return bytes;
    }
}
