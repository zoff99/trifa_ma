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
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.TouchDelegate;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import com.zoffcc.applications.sorm.Message;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

/**
 * The last line of a text message in the chats, with the time. In a chat with a friend the emoji
 * reactions are also here: they are at the start of the line, and the time stays at the end. A pale
 * smiley is there as long as we can react, but have not reacted yet.
 */
public class ChatBubbleLine extends LinearLayout
{
    private static final String TAG = "trifa.ChatBubbleLine";

    /** The reactions are after the button "Read more". */
    private static final int REACTIONS_POSITION = 1;
    private static final int CLOCK_SIZE_DP = 12;
    // the smiley is small, so a tap beside it is also a tap on it
    private static final int SMILEY_TOUCH_SIDE_DP = 14;
    private static final int SMILEY_TOUCH_ABOVE_DP = 6;
    private static final int SMILEY_TOUCH_BELOW_DP = 10;

    // null: this line never had a reaction or the smiley until now
    private TextView own_reaction = null;
    private TextView friend_reaction = null;
    private View add_button = null;
    private View space = null;

    public ChatBubbleLine(final Context context, final AttributeSet attrs)
    {
        super(context, attrs);
    }

    /** Call this for every text message of a friend chat. The rows are used again for other messages. */
    static void show_reactions(final View row, final Message message)
    {
        try
        {
            final ChatBubbleLine line = row.findViewById(R.id.chat_bubble_line);
            if (line != null)
            {
                line.set_reactions(MessageReactionMarks.get(message), MessageReactionMarks.can_add_reaction(message));
                line.set_smiley_taps(row, message);
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "show_reactions:EE:" + e.getMessage());
        }
    }

    private void set_reactions(final MessageReactionMarks.Mark mark, final boolean can_add)
    {
        final boolean is_empty = (mark.is_empty()) && (!can_add);
        if (own_reaction == null)
        {
            if (is_empty)
            {
                return;
            }
            add_views();
        }
        show_emoji(own_reaction, mark.own_emoji);
        show_emoji(friend_reaction, mark.friend_emoji);
        add_button.setVisibility(can_add ? View.VISIBLE : View.GONE);
        space.setVisibility(is_empty ? View.GONE : View.VISIBLE);

        final Drawable clock = mark.own_is_waiting ? make_clock() : null;
        own_reaction.setCompoundDrawablesRelative(null, null, clock, null);
        // the emoji alone does not tell that it is not sent yet
        own_reaction.setContentDescription(
                mark.own_is_waiting ? mark.own_emoji + ", " + getContext().getString(R.string.chat_pending) : null);
    }

    private void set_smiley_taps(final View row, final Message message)
    {
        if (add_button == null)
        {
            return;
        }

        final View message_view = row.findViewById(R.id.layout_message_container);
        add_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if (!MainActivity.selected_messages.isEmpty())
                {
                    // the user is selecting messages, so select this one too
                    message_view.performClick();
                }
                else if (row.getParent() instanceof View)
                {
                    ReactionBar.show(add_button, (View) getParent(), (View) row.getParent(), message);
                }
            }
        });
        add_button.setOnLongClickListener(new View.OnLongClickListener()
        {
            @Override
            public boolean onLongClick(View v)
            {
                // the same as a long press on the message
                return message_view.performLongClick();
            }
        });
    }

    /** Makes the area bigger where a tap opens the emojis, the smiley itself stays small. */
    @Override
    protected void onLayout(final boolean changed, final int left, final int top, final int right, final int bottom)
    {
        super.onLayout(changed, left, top, right, bottom);
        if ((add_button == null) || (!(getParent() instanceof ViewGroup)))
        {
            return;
        }

        final ViewGroup bubble = (ViewGroup) getParent();
        if (add_button.getVisibility() != View.VISIBLE)
        {
            bubble.setTouchDelegate(null);
            return;
        }
        final Rect area = new Rect(0, 0, add_button.getWidth(), add_button.getHeight());
        bubble.offsetDescendantRectToMyCoords(add_button, area);
        area.left -= ChatUI.dp(getContext(), SMILEY_TOUCH_SIDE_DP);
        area.right += ChatUI.dp(getContext(), SMILEY_TOUCH_SIDE_DP);
        area.top -= ChatUI.dp(getContext(), SMILEY_TOUCH_ABOVE_DP);
        area.bottom += ChatUI.dp(getContext(), SMILEY_TOUCH_BELOW_DP);
        bubble.setTouchDelegate(new TouchDelegate(area, add_button));
    }

    private void add_views()
    {
        final View views = LayoutInflater.from(getContext()).inflate(R.layout.chat_reactions, this, false);
        addView(views, REACTIONS_POSITION);
        // HINT: a normal View would make the line (and the bubble) as wide as possible
        space = new Space(getContext());
        addView(space, REACTIONS_POSITION + 1, new LayoutParams(0, 1));
        friend_reaction = views.findViewById(R.id.chat_reaction_friend);
        add_button = views.findViewById(R.id.chat_reaction_add);
        own_reaction = views.findViewById(R.id.chat_reaction_own);
    }

    private static void show_emoji(final TextView view, final String emoji)
    {
        view.setText(emoji);
        view.setVisibility(emoji.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private Drawable make_clock()
    {
        final Drawable icon = ContextCompat.getDrawable(getContext(), R.drawable.chat_ic_pending);
        if (icon == null)
        {
            return null;
        }
        final Drawable clock = DrawableCompat.wrap(icon.mutate());
        DrawableCompat.setTint(clock, ChatUI.metadataColor(getContext()));
        final int size = ChatUI.dp(getContext(), CLOCK_SIZE_DP);
        clock.setBounds(0, 0, size, size);
        return clock;
    }

    private boolean has_reactions()
    {
        return (space != null) && (space.getVisibility() == View.VISIBLE);
    }

    /**
     * With reactions this line is as wide as the text above it.
     * HINT: the text is measured before this line.
     */
    @Override
    protected int getSuggestedMinimumWidth()
    {
        final int width = super.getSuggestedMinimumWidth();
        if ((!has_reactions()) || (!(getParent() instanceof View)))
        {
            return width;
        }
        final View text = ((View) getParent()).findViewById(R.id.m_text);
        return (text == null) ? width : Math.max(width, text.getMeasuredWidth());
    }

    @Override
    protected void onMeasure(final int width_spec, final int height_spec)
    {
        if (has_reactions())
        {
            // the button "Read more" takes all the free space, if it is there
            final View button = findViewById(R.id.chat_fold_button);
            final boolean is_button = (button != null) && (button.getVisibility() == View.VISIBLE);
            ((LayoutParams) space.getLayoutParams()).weight = is_button ? 0 : 1;
        }
        super.onMeasure(width_spec, height_spec);
    }
}
