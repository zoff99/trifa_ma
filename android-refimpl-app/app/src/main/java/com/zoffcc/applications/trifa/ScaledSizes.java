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

/**
 * All sizes that are not text but still follow the setting "Font size", in one place.
 * <p>
 * Same idea as TextSizes: every size is a table with one value per step
 * of the setting (step 0 .. 6, default 2). Change a table here, nothing else.
 * Read a size with get(TABLE). It never throws.
 */
final class ScaledSizes
{
    /** height of the small avatar next to a message in the compact layout, in dp */
    static final int[] MESSAGE_AVATAR_HEIGHT_COMPACT_DP = {17, 17, 22, 30, 30, 30, 30};

    private ScaledSizes()
    {
    }

    /** the value of this table for the current setting "Font size" */
    static int get(final int[] table)
    {
        return table[TextSizes.step(table.length)];
    }

    /** the value of this table for the current setting "Font size" */
    static float get(final float[] table)
    {
        return table[TextSizes.step(table.length)];
    }
}
