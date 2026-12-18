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

/*
 *
 * from: https://stackoverflow.com/questions/2353211/hsl-to-rgb-color-conversion
 *
 */

public class HSL_RGB
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final float VALUE_0_5F = 0.5f;
    private static final float VALUE_3F = 3f;
    private static final int VALUE_255 = 255;
    private static final float VALUE_6F = 6f;
    private static final float VALUE_255F = 255f;
    private static final float VALUE_4_0F = 4.0f;

    /**
     * Converts an HSL color value to RGB. Conversion formula
     * adapted from http://en.wikipedia.org/wiki/HSL_color_space.
     * Assumes h, s, and l are contained in the set [0, 1] and
     * returns r, g, and b in the set [0, 255].
     *
     * @param h The hue
     * @param s The saturation
     * @param l The lightness
     * @return int array, the RGB representation
     */
    public static int[] hslToRgb(float h, float s, float l)
    {
        float r, g, b;

        if (s == 0f)
        {
            r = g = b = l; // achromatic
        }
        else
        {
            float q = l < VALUE_0_5F ? l * (1 + s) : l + s - l * s;
            float p = 2 * l - q;
            r = hueToRgb(p, q, h + 1f / VALUE_3F);
            g = hueToRgb(p, q, h);
            b = hueToRgb(p, q, h - 1f / VALUE_3F);
        }
        int[] rgb = {(int) (r * VALUE_255), (int) (g * VALUE_255), (int) (b * VALUE_255)};
        return rgb;
    }

    /**
     * Helper method that converts hue to rgb
     */
    public static float hueToRgb(float p, float q, float t)
    {
        if (t < 0f)
        {
            t += 1f;
        }
        if (t > 1f)
        {
            t -= 1f;
        }
        if (t < 1f / VALUE_6F)
        {
            return p + (q - p) * VALUE_6F * t;
        }
        if (t < 1f / 2f)
        {
            return q;
        }
        if (t < 2f / VALUE_3F)
        {
            return p + (q - p) * (2f / VALUE_3F - t) * VALUE_6F;
        }
        return p;










    }


}
