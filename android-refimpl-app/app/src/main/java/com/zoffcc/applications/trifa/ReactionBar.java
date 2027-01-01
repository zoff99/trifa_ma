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
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.PopupWindow;

import com.zoffcc.applications.sorm.Message;

import androidx.core.content.ContextCompat;

/**
 * The small bar with emojis that opens when you tap the smiley of a message. It is above the
 * message, or below the smiley if there is not enough space.
 */
final class ReactionBar
{
    private static final String TAG = "trifa.ReactionBar";

    private static final int BAR_WIDTH_DP = 328;
    private static final int BAR_HEIGHT_DP = 52;
    private static final int SCREEN_MARGIN_DP = 8;
    private static final int GAP_DP = 4;
    private static final int SHADOW_DP = 6;

    private ReactionBar()
    {
    }

    /**
     * @param smiley the smiley that was tapped
     * @param bubble the bubble of the message
     * @param list   the message list, the bar is never above it
     */
    static void show(final View smiley, final View bubble, final View list, final Message message)
    {
        try
        {
            final Context context = smiley.getContext();
            final PopupWindow bar = new PopupWindow(context);
            final Runnable close = new Runnable()
            {
                @Override
                public void run()
                {
                    bar.dismiss();
                }
            };
            final View emojis = ReactionSheetRow.make_for_bar(context, close, message);
            if (emojis == null)
            {
                // the friend has an older app now. the smiley is gone when the row is drawn the next time
                MessageReactionMarks.forget();
                return;
            }

            final int screen_width_dp = context.getResources().getConfiguration().screenWidthDp;
            final int width = ChatUI.dp(context, Math.min(BAR_WIDTH_DP, screen_width_dp - (2 * SCREEN_MARGIN_DP)));
            final int height = ChatUI.dp(context, BAR_HEIGHT_DP);
            bar.setContentView(emojis);
            bar.setWidth(width);
            bar.setHeight(height);
            bar.setBackgroundDrawable(ContextCompat.getDrawable(context, R.drawable.chat_reaction_bar_bg));
            bar.setElevation(ChatUI.dp(context, SHADOW_DP));
            // a tap outside or the back button closes it, the keyboard stays as it is
            bar.setFocusable(true);
            bar.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);

            final int x = left_of_bar(bubble, list, width) - position_of(smiley)[0];
            final int y = top_of_bar(smiley, bubble, list, height) - bottom_of(smiley);
            bar.showAsDropDown(smiley, x, y, Gravity.LEFT);
            close_with(smiley, bar);
        }
        catch (Exception e)
        {
            Log.i(TAG, "show:EE:" + e.getMessage());
        }
    }

    /** On the same side of the chat as the bubble. */
    private static int left_of_bar(final View bubble, final View list, final int bar_width)
    {
        final int bubble_left = position_of(bubble)[0];
        final int bubble_right = bubble_left + bubble.getWidth();
        final int space_left = bubble_left - position_of(list)[0];
        final int space_right = (position_of(list)[0] + list.getWidth()) - bubble_right;
        return (space_left > space_right) ? (bubble_right - bar_width) : bubble_left;
    }

    private static int top_of_bar(final View smiley, final View bubble, final View list, final int bar_height)
    {
        final int gap = ChatUI.dp(smiley.getContext(), GAP_DP);
        // HINT: the start of a long message can be above the visible part of the list
        final int top = Math.max(position_of(bubble)[1] - gap - bar_height, position_of(list)[1]);
        if ((top + bar_height) > position_of(smiley)[1])
        {
            return bottom_of(smiley) + gap;
        }
        return top;
    }

    private static int[] position_of(final View view)
    {
        final int[] position = new int[2];
        view.getLocationInWindow(position);
        return position;
    }

    private static int bottom_of(final View view)
    {
        return position_of(view)[1] + view.getHeight();
    }

    /** Closes the bar when the message or the whole chat goes away, for example when the phone is rotated. */
    private static void close_with(final View smiley, final PopupWindow bar)
    {
        final View.OnAttachStateChangeListener listener = new View.OnAttachStateChangeListener()
        {
            @Override
            public void onViewAttachedToWindow(View v)
            {
            }

            @Override
            public void onViewDetachedFromWindow(View v)
            {
                bar.dismiss();
            }
        };
        smiley.addOnAttachStateChangeListener(listener);
        bar.setOnDismissListener(new PopupWindow.OnDismissListener()
        {
            @Override
            public void onDismiss()
            {
                smiley.removeOnAttachStateChangeListener(listener);
            }
        });
    }
}
