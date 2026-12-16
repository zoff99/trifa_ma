package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

/**
 * Swipe right to reply: a ring around the Material reply icon fills up
 * while the message is dragged. When the ring is full (the swipe is far
 * enough to reply on release) it turns into a filled teal circle.
 */
public class ChatReplyRingView extends View
{
    /** Width of the ring in dp. */
    private static final float RING_WIDTH_DP = 3f;

    /** Size of the reply icon in dp. */
    private static final float ICON_SIZE_DP = 20f;

    /** The ring starts at the top (12 o'clock). */
    private static final float START_ANGLE = -90f;
    private static final float FULL_CIRCLE = 360f;

    private final Paint track_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint progress_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill_paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ring_rect = new RectF();
    private final Drawable icon;
    private final int color_accent;
    private final int color_surface;
    private final int color_on_accent;
    private final float ring_width;
    private final float icon_size;

    /** 0.0 = just started, 1.0 = far enough to reply. */
    private float progress = 0f;

    public ChatReplyRingView(Context context)
    {
        this(context, null);
    }

    public ChatReplyRingView(Context context, AttributeSet attrs)
    {
        super(context, attrs);
        final float density = context.getResources().getDisplayMetrics().density;
        ring_width = RING_WIDTH_DP * density;
        icon_size = ICON_SIZE_DP * density;
        color_accent = ChatUI.color(context, R.color.chat_swipe_accent);
        color_surface = ChatUI.color(context, R.color.chat_surface);
        color_on_accent = ChatUI.color(context, R.color.chat_swipe_on_accent);

        track_paint.setStyle(Paint.Style.STROKE);
        track_paint.setStrokeWidth(ring_width);
        track_paint.setColor(ChatUI.color(context, R.color.chat_ft_track));

        progress_paint.setStyle(Paint.Style.STROKE);
        progress_paint.setStrokeWidth(ring_width);
        progress_paint.setStrokeCap(Paint.Cap.ROUND);
        progress_paint.setColor(color_accent);

        fill_paint.setStyle(Paint.Style.FILL);

        icon = context.getDrawable(R.drawable.chat_ic_am_reply).mutate();
    }

    /** Sets how far the swipe is, 0.0 to 1.0, and redraws. */
    void setProgress(float new_progress)
    {
        final float clamped = Math.max(0f, Math.min(1f, new_progress));
        if (clamped != progress)
        {
            progress = clamped;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas)
    {
        try
        {
            final float size = Math.min(getWidth(), getHeight());
            final float cx = getWidth() / 2f;
            final float cy = getHeight() / 2f;
            final float half = ring_width / 2f;
            ring_rect.set(cx - size / 2f + half, cy - size / 2f + half, cx + size / 2f - half, cy + size / 2f - half);
            final boolean full = (progress >= 1f);

            // inner circle: surface color while dragging, teal when far enough
            fill_paint.setColor(full ? color_accent : color_surface);
            canvas.drawCircle(cx, cy, size / 2f - (full ? 0f : ring_width), fill_paint);

            if (!full)
            {
                // grey track and the teal part that shows the progress
                canvas.drawArc(ring_rect, 0f, FULL_CIRCLE, false, track_paint);
                canvas.drawArc(ring_rect, START_ANGLE, FULL_CIRCLE * progress, false, progress_paint);
            }

            // the reply icon in the middle
            icon.setTint(full ? color_on_accent : color_accent);
            final int left = (int) (cx - icon_size / 2f);
            final int top = (int) (cy - icon_size / 2f);
            icon.setBounds(left, top, left + (int) icon_size, top + (int) icon_size);
            icon.draw(canvas);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
