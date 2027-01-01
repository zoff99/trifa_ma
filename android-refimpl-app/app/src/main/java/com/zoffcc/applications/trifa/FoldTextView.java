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
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.text.Layout;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.luseen.autolinklibrary.EmojiTextViewLinks;

/**
 * The text of a chat message. A text that is too high is folded: only its first lines are
 * visible, the last of them fade out, and a button below the text can open it.
 * <p>
 * It is decided when the view is measured, because only then the real lines are known. So the
 * font size, line breaks and line wraps are all included.
 * <p>
 * MessageFold sets it up for a message and handles the button.
 */
public class FoldTextView extends EmojiTextViewLinks
{
    private static final String TAG = "trifa.FoldTextView";

    /** Hiding less lines than this is not worth a tap. */
    private static final int HIDDEN_LINES_MIN = 4;
    /** So many lines are always visible, also with a very large font or a low screen. */
    private static final int VISIBLE_LINES_MIN = 3;
    private static final int FADED_LINES = 2;

    private TextView button = null;
    private int fold_height = 0;
    private boolean is_open = false;
    private boolean is_folded = false;
    // takes away the text where it is drawn
    private final Paint fade_paint = new Paint();

    public FoldTextView(final Context context, final AttributeSet attrs)
    {
        super(context, attrs);
        fade_paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
    }

    public FoldTextView(final Context context)
    {
        super(context);
        fade_paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
    }

    /**
     * @param button_      the button below the text, it is only visible when it is needed
     * @param fold_height_ a folded text is not higher than this, in px
     * @param is_open_     the user has opened this message
     */
    void set_fold(final TextView button_, final int fold_height_, final boolean is_open_)
    {
        button = button_;
        fold_height = fold_height_;
        is_open = is_open_;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(final int width_spec, final int height_spec)
    {
        super.onMeasure(width_spec, height_spec);
        if (button == null)
        {
            return;
        }

        try
        {
            int visible_lines = lines_when_folded();
            final boolean is_long = (visible_lines > 0);
            is_folded = (is_long) && (!is_open);
            if (is_long)
            {
                // a long message always has the full width, then the button and the time have enough space
                super.onMeasure(MeasureSpec.makeMeasureSpec(full_width(width_spec), MeasureSpec.EXACTLY), height_spec);
                visible_lines = Math.min(visible_lines, getLayout().getLineCount());
            }
            if (is_folded)
            {
                final int height = height_of_lines(visible_lines);
                setMeasuredDimension(getMeasuredWidth(), height);
                fade_paint.setShader(new LinearGradient(0, height - (FADED_LINES * getLineHeight()), 0, height,
                                                        Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP));
            }
            show_button(is_long);
        }
        catch (Exception e)
        {
            // show the whole text then
            Log.i(TAG, "onMeasure:EE:" + e.getMessage());
            is_folded = false;
            super.onMeasure(width_spec, height_spec);
        }
    }

    /** How many lines are visible when this text is folded? 0: it is not too high, do not fold it. */
    private int lines_when_folded()
    {
        final Layout lines = getLayout();
        if (lines == null)
        {
            return 0;
        }

        final int line_count = lines.getLineCount();
        int visible_lines = Math.min(VISIBLE_LINES_MIN, line_count);
        while ((visible_lines < line_count) && (height_of_lines(visible_lines + 1) <= fold_height))
        {
            visible_lines++;
        }

        if ((line_count - visible_lines) < HIDDEN_LINES_MIN)
        {
            return 0;
        }
        if (is_search_result_after(lines.getLineEnd(visible_lines - 1)))
        {
            return 0;
        }
        return visible_lines;
    }

    private int height_of_lines(final int count)
    {
        return getCompoundPaddingTop() + getLayout().getLineBottom(count - 1) + getCompoundPaddingBottom();
    }

    /** The search marks what it has found with a background color. That must always be visible. */
    private boolean is_search_result_after(final int text_position)
    {
        if (!(getText() instanceof Spanned))
        {
            return false;
        }

        final Spanned text = (Spanned) getText();
        final BackgroundColorSpan[] marks = text.getSpans(text_position, text.length(), BackgroundColorSpan.class);
        for (BackgroundColorSpan mark : marks)
        {
            if (text.getSpanEnd(mark) > text_position)
            {
                return true;
            }
        }
        return false;
    }

    private int full_width(final int width_spec)
    {
        if (MeasureSpec.getMode(width_spec) == MeasureSpec.UNSPECIFIED)
        {
            return getMaxWidth();
        }
        return Math.min(getMaxWidth(), MeasureSpec.getSize(width_spec));
    }

    /** HINT: the line with the button and the time is below this text, so it is measured after this text. */
    private void show_button(final boolean is_long)
    {
        final int visibility = is_long ? View.VISIBLE : View.GONE;
        if (button.getVisibility() != visibility)
        {
            button.setVisibility(visibility);
        }

        final View line = (View) button.getParent();
        final ViewGroup.LayoutParams size = line.getLayoutParams();
        final int width = is_long ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT;
        if (size.width != width)
        {
            size.width = width;
            line.setLayoutParams(size);
        }
    }

    /** The last lines of a folded text fade out. This works on every bubble color. */
    @Override
    public void draw(final Canvas canvas)
    {
        if (!is_folded)
        {
            super.draw(canvas);
            return;
        }

        final int layer = canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
        super.draw(canvas);
        canvas.drawRect(0, 0, getWidth(), getHeight(), fade_paint);
        canvas.restoreToCount(layer);
    }

    /** A folded text is higher than this view, but it must not scroll inside of it. */
    @Override
    public void scrollTo(final int x, final int y)
    {
        super.scrollTo(0, 0);
    }
}
