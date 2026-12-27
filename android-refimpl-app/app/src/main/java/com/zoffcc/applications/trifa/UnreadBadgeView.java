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
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.util.TypedValue;

import androidx.appcompat.widget.AppCompatTextView;

/**
 * The unread badge of the main list: a number exactly in the middle of a circle.
 * A normal TextView centers the whole text line, with the empty space that
 * the font has above and below. Then the number is too low in the circle,
 * and with a big font size it even touches the bottom.
 */
public class UnreadBadgeView extends AppCompatTextView
{
    // a bigger number does not fit into the circle, in dp
    private static final float MAX_TEXT_SIZE_DP = 17f;
    // all digits have the same height as this one, so all badges look the same
    private static final String DIGIT = "0";

    private final Rect digit_bounds = new Rect();

    public UnreadBadgeView(final Context context, final AttributeSet attrs)
    {
        super(context, attrs);

        final float max_text_size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, MAX_TEXT_SIZE_DP,
                                                              getResources().getDisplayMetrics());
        if (getTextSize() > max_text_size)
        {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, max_text_size);
        }
    }

    /** Draws only the number. The circle is the background, it is drawn before this. */
    @Override
    protected void onDraw(final Canvas canvas)
    {
        final String number = getText().toString();
        final Paint paint = getPaint();
        paint.setColor(getCurrentTextColor());
        paint.getTextBounds(DIGIT, 0, DIGIT.length(), digit_bounds);

        final float x = (getWidth() - paint.measureText(number)) / 2f;
        final float y = (getHeight() / 2f) - digit_bounds.exactCenterY();
        canvas.drawText(number, x, y, paint);
    }
}
