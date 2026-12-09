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
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.content.ContextCompat;

/**
 * Design A waveform strip for voice messages.
 *
 * Draws a fixed number of vertical bars. Bars left of the play position use
 * the "played" color, the rest use the "unplayed" color. While the user drags
 * on the strip a small scrub handle is drawn and the attached listener is
 * notified so the player can seek.
 *
 * The view itself does no I/O and holds no MediaPlayer; it only renders the
 * peak array it is given. That keeps it cheap enough to have many of these
 * visible at once in a long list of audio messages.
 */
public class ChatVoiceWaveformView extends View
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int VALUE_3 = 3;
    private static final float VALUE_0_18F = 0.18f;
    private static final float VALUE_0_12F = 0.12f;
    private static final int VALUE_6 = 6;

    interface OnScrubListener
    {
        void onScrub(float fraction, boolean commit);
    }

    private static final int DEFAULT_BARS = 40;

    private float[] peaks = null;
    private float played = 0f;
    private boolean scrubbing = false;
    private float last_x = 0f;
    private float last_total = 0f;

    private final Paint bar_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handle_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar_rect = new RectF();

    private int played_color;
    private int unplayed_color;
    private int handle_color;

    private OnScrubListener scrub_listener = null;

    public ChatVoiceWaveformView(Context context)
    {
        super(context);
        init(context);
    }

    public ChatVoiceWaveformView(Context context, AttributeSet attrs)
    {
        super(context, attrs);
        init(context);
    }

    public ChatVoiceWaveformView(Context context, AttributeSet attrs, int defStyleAttr)
    {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context)
    {
        played_color = ContextCompat.getColor(context, R.color.chat_ft_fill);
        unplayed_color = ContextCompat.getColor(context, R.color.chat_ft_track);
        handle_color = ContextCompat.getColor(context, R.color.chat_text);
        setClickable(true);
    }

    void setColors(int played_color, int unplayed_color, int handle_color)
    {
        this.played_color = played_color;
        this.unplayed_color = unplayed_color;
        this.handle_color = handle_color;
        invalidate();
    }

    void setPeaks(float[] peaks)
    {
        this.peaks = peaks;
        invalidate();
    }

    void setPlayed(float fraction)
    {
        if (fraction < 0f)
        {
            fraction = 0f;
        }
        if (fraction > 1f)
        {
            fraction = 1f;
        }
        this.played = fraction;
        invalidate();
    }

    void setOnScrubListener(OnScrubListener listener)
    {
        this.scrub_listener = listener;
    }

    private int bar_count()
    {
        if ((peaks != null) && (peaks.length > 0))
        {
            return peaks.length;
        }
        return DEFAULT_BARS;










    }

    @Override
    protected void onDraw(Canvas canvas)
    {
        super.onDraw(canvas);
        final int w = getWidth();
        final int h = getHeight();
        if ((w <= 0) || (h <= 0))
        {
            return;
        }

        final int bars = bar_count();
        float gap = dp(2);
        float bar_w = dp(VALUE_3);
        float total = bars * bar_w + (bars - 1) * gap;
        if (total > w)
        {
            // Scale the strip down so all bars always fit inside the bubble.
            final float scale = w / total;
            gap = gap * scale;
            bar_w = bar_w * scale;
            total = w;
        }
        final float start_x = (w - total) / 2f;
        float x = start_x;
        last_x = start_x;
        last_total = total;
        final float played_x = start_x + played * total;
        final float max_h = h - dp(6);
        final float mid = h / 2f;
        final float radius = Math.min(dp(1.5f), bar_w / 2f);

        for (int i = 0; i < bars; i++)
        {
            float amp = VALUE_0_18F;
            if ((peaks != null) && (i < peaks.length))
            {
                amp = peaks[i];
            }
            if (amp < VALUE_0_12F)
            {
                amp = VALUE_0_12F;
            }
            if (amp > 1f)
            {
                amp = 1f;
            }
            final float bh = Math.max(dp(3), max_h * amp);
            bar_rect.set(x, mid - bh / 2f, x + bar_w, mid + bh / 2f);
            bar_paint.setColor((x + bar_w / 2f) <= played_x ? played_color : unplayed_color);
            canvas.drawRoundRect(bar_rect, radius, radius, bar_paint);
            x = x + bar_w + gap;
        }

        if (scrubbing)
        {
            handle_paint.setColor(handle_color);
            canvas.drawCircle(played_x, mid, dp(VALUE_6), handle_paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event)
    {
        final int w = getWidth();
        if (w <= 0)
        {
            return false;
        }
        float fraction;
        if (last_total > 0f)
        {
            fraction = (event.getX() - last_x) / last_total;
        }
        else
        {
            fraction = event.getX() / (float) w;
        }
        if (fraction < 0f)
        {
            fraction = 0f;
        }
        if (fraction > 1f)
        {
            fraction = 1f;
        }

        switch (event.getActionMasked())
        {
            case MotionEvent.ACTION_DOWN:
                scrubbing = true;
                setPlayed(fraction);
                if (scrub_listener != null)
                {
                    scrub_listener.onScrub(fraction, false);
                }
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;

            case MotionEvent.ACTION_MOVE:
                setPlayed(fraction);
                if (scrub_listener != null)
                {
                    scrub_listener.onScrub(fraction, false);
                }
                return true;

            case MotionEvent.ACTION_UP:
                scrubbing = false;
                setPlayed(fraction);
                if (scrub_listener != null)
                {
                    scrub_listener.onScrub(fraction, true);
                }
                performClick();
                return true;

            case MotionEvent.ACTION_CANCEL:
                scrubbing = false;
                invalidate();
                return true;

            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick()
    {
        return super.performClick();
    }

    private float dp(float value)
    {
        return value * getResources().getDisplayMetrics().density;
    }
}
