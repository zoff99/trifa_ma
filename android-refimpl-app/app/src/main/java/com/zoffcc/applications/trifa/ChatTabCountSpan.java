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

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.style.ReplacementSpan;

/**
 * Draws the count of a chat tab ("Media 510") as a small rounded pill
 * after the label, on the same line. The text of the pill is a bit smaller
 * than the label, and the pill is centered on the middle of the label.
 * The line height stays the one of the label.
 */
final class ChatTabCountSpan extends ReplacementSpan
{
    // the count text is this much of the label text size
    private static final float TEXT_SCALE = 0.8f;
    // space between the label and the pill
    private static final float GAP_DP = 4f;
    // space left and right of the count inside the pill
    private static final float PADDING_DP = 5f;
    // round ends of the pill
    private static final float CORNER_RADIUS_DP = 8f;
    // the pill is this much taller than the count text
    private static final float HEIGHT_SCALE = 1.1f;
    private static final float HALF = 0.5f;

    private final String count_text;
    private final int pill_color;
    private final int text_color;
    private final float density;

    ChatTabCountSpan(String count_text, int pill_color, int text_color, float density)
    {
        this.count_text = count_text;
        this.pill_color = pill_color;
        this.text_color = text_color;
        this.density = density;
    }

    /** A copy of the label paint with the smaller text size of the count. */
    private TextPaint count_paint(Paint label_paint)
    {
        final TextPaint p = new TextPaint(label_paint);
        p.setTextSize(label_paint.getTextSize() * TEXT_SCALE);
        return p;
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm)
    {
        if (fm != null)
        {
            // keep the line height of the label
            paint.getFontMetricsInt(fm);
        }
        final float text_width = count_paint(paint).measureText(count_text);
        return Math.round((GAP_DP * density) + (2f * PADDING_DP * density) + text_width);
    }

    @Override
    public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom,
                     Paint paint)
    {
        final TextPaint p = count_paint(paint);
        final Paint.FontMetrics label_metrics = paint.getFontMetrics();
        final Paint.FontMetrics count_metrics = p.getFontMetrics();

        // the middle of the label text, measured from its baseline y
        final float center_y = y + ((label_metrics.ascent + label_metrics.descent) * HALF);
        final float pill_height = (count_metrics.descent - count_metrics.ascent) * HEIGHT_SCALE;
        final float text_width = p.measureText(count_text);

        final float left = x + (GAP_DP * density);
        final float right = left + (2f * PADDING_DP * density) + text_width;
        final RectF pill = new RectF(left, center_y - (pill_height * HALF), right, center_y + (pill_height * HALF));
        final float radius = CORNER_RADIUS_DP * density;

        final int old_color = p.getColor();
        p.setColor(pill_color);
        canvas.drawRoundRect(pill, radius, radius, p);

        p.setColor(text_color);
        final float baseline = center_y - ((count_metrics.ascent + count_metrics.descent) * HALF);
        canvas.drawText(count_text, left + (PADDING_DP * density), baseline, p);
        p.setColor(old_color);
    }
}
