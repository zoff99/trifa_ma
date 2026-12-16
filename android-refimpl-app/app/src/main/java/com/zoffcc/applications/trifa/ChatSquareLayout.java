package com.zoffcc.applications.trifa;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.FrameLayout;

/** A FrameLayout that is always as high as it is wide (media grid cells). */
public class ChatSquareLayout extends FrameLayout
{
    public ChatSquareLayout(Context context)
    {
        super(context);
    }

    public ChatSquareLayout(Context context, AttributeSet attrs)
    {
        super(context, attrs);
    }

    public ChatSquareLayout(Context context, AttributeSet attrs, int defStyleAttr)
    {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec)
    {
        super.onMeasure(widthMeasureSpec, widthMeasureSpec);
    }
}
