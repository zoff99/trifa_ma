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
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.widget.SeekBar;

import androidx.core.content.ContextCompat;

/**
 * Vertical SeekBar used by the call-screen volume rail (Design C).
 *
 * It is a normal horizontal SeekBar internally: the canvas is rotated for
 * drawing, while touches are handled directly in vertical coordinates.
 * (Calling super.onTouchEvent with remapped coordinates does not work here
 * because the internal horizontal geometry is swapped for drawing.)
 * The existing SeekBar listener / preference / native volume code keeps
 * working unchanged. Minimum is at the bottom, maximum at the top.
 */
public class CallVolumeSeekBar extends SeekBar
{
    private boolean tracking = false;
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
            setMax(100);
            setProgressDrawable(ContextCompat.getDrawable(context, R.drawable.call_volume_progress));
            setThumb(ContextCompat.getDrawable(context, R.drawable.call_volume_thumb));
            setSplitTrack(false);
            final int pad = dp(10);
            setPadding(pad, 0, pad, 0);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec)
    {
        super.onMeasure(heightMeasureSpec, widthMeasureSpec);
        setMeasuredDimension(getMeasuredHeight(), getMeasuredWidth());
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh)
    {
        // Keep the internal horizontal ProgressBar geometry swapped as well,
        // so the progress drawable gets the long dimension as its width.
        super.onSizeChanged(h, w, oldh, oldw);
    }

    @Override
    protected void onDraw(Canvas canvas)
    {
        canvas.save();
        canvas.rotate(-90);
        canvas.translate(-getHeight(), 0);
        super.onDraw(canvas);
        canvas.restore();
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
        int pad = getPaddingLeft();
        if (pad <= 0)
        {
            pad = dp(10);
        }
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
