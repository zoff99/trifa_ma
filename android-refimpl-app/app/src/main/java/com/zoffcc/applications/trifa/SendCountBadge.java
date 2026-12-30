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
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.text.NumberFormat;

/** The small number in the corner of the send button: the text will be sent as so many messages. */
final class SendCountBadge extends Drawable
{
    // the size of the round send button, see ChatUI.setupComposer()
    private static final int BUTTON_DP = 50;
    private static final int HEIGHT_DP = 18;
    private static final int TEXT_DP = 11;
    // left and right of the number
    private static final int TEXT_SPACE_DP = 5;

    private final Paint background = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint number = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final String text;

    SendCountBadge(final Context c, final int count)
    {
        text = NumberFormat.getIntegerInstance().format(count);
        background.setColor(ChatUI.color(c, R.color.chat_surface));
        number.setColor(ChatUI.color(c, R.color.chat_accent_text));
        number.setTextSize(ChatUI.dp(c, TEXT_DP));
        number.setTypeface(Typeface.DEFAULT_BOLD);
        number.setTextAlign(Paint.Align.CENTER);

        final int button = ChatUI.dp(c, BUTTON_DP);
        final int height = ChatUI.dp(c, HEIGHT_DP);
        final float width = Math.max(height, number.measureText(text) + (2 * ChatUI.dp(c, TEXT_SPACE_DP)));
        final boolean right_to_left =
                c.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        final float left = right_to_left ? 0 : (button - width);
        box.set(left, 0, left + width, height);
        setBounds(0, 0, button, button);
    }

    @Override
    public void draw(final Canvas canvas)
    {
        final float radius = box.height() / 2;
        canvas.drawRoundRect(box, radius, radius, background);
        // the middle of the digits is in the middle of the box
        final float base_line = box.centerY() - ((number.ascent() + number.descent()) / 2);
        canvas.drawText(text, box.centerX(), base_line, number);
    }

    @Override
    public void setAlpha(final int alpha)
    {
        // not used
    }

    @Override
    public void setColorFilter(final ColorFilter filter)
    {
        // not used
    }

    @Override
    public int getOpacity()
    {
        return PixelFormat.TRANSLUCENT;
    }
}
