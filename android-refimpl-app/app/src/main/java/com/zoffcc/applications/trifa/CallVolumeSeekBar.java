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
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import androidx.appcompat.widget.AppCompatSeekBar;

/**
 * Vertical volume slider for the call-screen edge rail (Design C).
 *
 * The framework SeekBar thumb/track positioning does not survive the
 * horizontal->vertical geometry swap, so this view draws the track, fill and
 * thumb itself in vertical coordinates. Touches are also handled directly:
 * bottom = 0, top = max. setProgress() still drives the normal SeekBar
 * listener, so the existing preference / native volume path is unchanged.
 */
public class CallVolumeSeekBar extends AppCompatSeekBar
{

    // ---- named constants (extracted from inline magic numbers) ----
    private static final int PERCENT_MAX = 100;

    private boolean tracking = false;

    private final Paint track_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb_stroke = new Paint(Paint.ANTI_ALIAS_FLAG);

    public CallVolumeSeekBar(Context context)
    {
        super(context);
        init(context);
    }

    public CallVolumeSeekBar(Context context, AttributeSet attrs)
    {
        super(context, attrs);
        init(context);
    }

    public CallVolumeSeekBar(Context context, AttributeSet attrs, int defStyleAttr)
    {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context)
    {
        try
        {
            setMax(PERCENT_MAX);
            final int pad = dp(10);
            setPadding(pad, 0, pad, 0);

            track_paint.setStyle(Paint.Style.FILL);
            track_paint.setColor(context.getResources().getColor(R.color.call_volume_track));
            fill_paint.setStyle(Paint.Style.FILL);
            fill_paint.setColor(context.getResources().getColor(R.color.call_volume_fill));
            thumb_paint.setStyle(Paint.Style.FILL);
            thumb_paint.setColor(context.getResources().getColor(R.color.call_volume_thumb));
            thumb_stroke.setStyle(Paint.Style.STROKE);
            thumb_stroke.setStrokeWidth(dp(1));
            thumb_stroke.setColor(context.getResources().getColor(R.color.call_volume_thumb_stroke));
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    public void setProgress(int progress)
    {
        super.setProgress(progress);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas)
    {
        // Draw vertically ourselves; do not call super, whose thumb/track
        // geometry is still horizontal.
        final float w = getWidth();
        final float h = getHeight();
        if ((w <= 0f) || (h <= 0f))
        {
            return;
        }

        final float pad = dp(10);
        final float top = pad;
        final float bottom = h - pad;
        if (bottom <= top)
        {
            return;
        }

        final float cx = w / 2f;
        final float track_w = dp(6);
        final float radius = dp(3);
        final float left = cx - track_w / 2f;
        final float right = cx + track_w / 2f;

        canvas.drawRoundRect(left, top, right, bottom, radius, radius, track_paint);

        float fraction = 0f;
        if (getMax() > 0)
        {
            fraction = getProgress() / (float) getMax();
        }
        if (fraction < 0f)
        {
            fraction = 0f;
        }
        if (fraction > 1f)
        {
            fraction = 1f;
        }
        final float thumb_y = bottom - fraction * (bottom - top);

        if (fraction > 0f)
        {
            canvas.drawRoundRect(left, thumb_y, right, bottom, radius, radius, fill_paint);
        }

        final float thumb_radius = dp(9);
        canvas.drawCircle(cx, thumb_y, thumb_radius, thumb_paint);
        canvas.drawCircle(cx, thumb_y, thumb_radius, thumb_stroke);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event)
    {
        if (!isEnabled())
        {
            return false;
        }
        if ((getWidth() <= 0) || (getHeight() <= 0))
        {
            return false;
        }

        try
        {
            final int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN)
            {
                tracking = true;
                if (getParent() != null)
                {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                update_from_touch(event.getY());
                return true;
            }
            else if (action == MotionEvent.ACTION_MOVE)
            {
                if (tracking)
                {
                    update_from_touch(event.getY());
                }
                return true;
            }
            else if (action == MotionEvent.ACTION_UP)
            {
                if (tracking)
                {
                    update_from_touch(event.getY());
                }
                tracking = false;
                performClick();
                if (getParent() != null)
                {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            }
            else if (action == MotionEvent.ACTION_CANCEL)
            {
                tracking = false;
                if (getParent() != null)
                {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            }
            return super.onTouchEvent(event);
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return false;
        }
    }

    /** Map a vertical touch position to 0..max (bottom = 0, top = max). */
    private void update_from_touch(float y)
    {
        final int height = getHeight();
        final float pad = dp(10);
        final float usable = height - 2f * pad;
        if (usable <= 0f)
        {
            return;
        }
        float fraction = (height - pad - y) / usable;
        if (fraction < 0f)
        {
            fraction = 0f;
        }
        if (fraction > 1f)
        {
            fraction = 1f;
        }
        final int progress = Math.round(fraction * getMax());
        if (progress != getProgress())
        {
            setProgress(progress);
        }
    }

    @Override
    public boolean performClick()
    {
        return super.performClick();
    }

    private int dp(float value)
    {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                                               getResources().getDisplayMetrics());
    }
}
