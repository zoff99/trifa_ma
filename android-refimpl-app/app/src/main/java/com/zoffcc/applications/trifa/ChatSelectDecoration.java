package com.zoffcc.applications.trifa;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

/**
 * Select mode look of the friend chat.
 *
 * While messages are selected, every message moves a bit to the right and
 * gets a circle on the left: an empty ring, or a filled check when the
 * message is selected. The selection tint also covers the left gutter, so
 * a selected row is tinted over the full width.
 */
public class ChatSelectDecoration extends RecyclerView.ItemDecoration
{
    /** The adapter of the list: MessagelistAdapter (friend) or GroupMessagelistAdapter (group). */
    private final RecyclerView.Adapter adapter;
    /** true = group chat (group selection lists), false = friend chat. */
    private final boolean group;
    private final int gutter;
    private final int mark_size;
    private final Drawable mark_on;
    private final Drawable mark_off;
    private final Paint tint = new Paint();

    ChatSelectDecoration(Context context, MessagelistAdapter adapter)
    {
        this(context, adapter, false);
    }

    /** Group chat version. */
    ChatSelectDecoration(Context context, GroupMessagelistAdapter adapter)
    {
        this(context, adapter, true);
    }

    private ChatSelectDecoration(Context context, RecyclerView.Adapter adapter, boolean group)
    {
        this.adapter = adapter;
        this.group = group;
        gutter = context.getResources().getDimensionPixelSize(R.dimen.chat_select_gutter);
        mark_size = context.getResources().getDimensionPixelSize(R.dimen.chat_select_mark);
        mark_on = context.getDrawable(R.drawable.chat_ic_select_on).mutate();
        mark_on.setTint(ChatUI.color(context, R.color.chat_accent_text));
        mark_off = context.getDrawable(R.drawable.chat_ic_select_off).mutate();
        mark_off.setTint(ChatUI.color(context, R.color.chat_metadata));
        tint.setColor(ChatUI.color(context, R.color.chat_selection));
    }

    /** True while the user is selecting messages (friend chat). */
    static boolean select_mode_active()
    {
        return (MessageListActivity.amode != null) || (!MainActivity.selected_messages.isEmpty());
    }

    /** True while the user is selecting messages (group chat). */
    static boolean group_select_mode_active()
    {
        return (GroupMessageListActivity.amode != null) || (!MainActivity.selected_group_messages.isEmpty());
    }

    private boolean mode_active()
    {
        return group ? group_select_mode_active() : select_mode_active();
    }

    /** Is the message in this row selected? */
    private boolean row_selected(int position)
    {
        if (group)
        {
            final com.zoffcc.applications.sorm.GroupMessage m = ((GroupMessagelistAdapter) adapter).get_item(position);
            return (m != null) && MainActivity.selected_group_messages.contains(m.id);
        }
        final com.zoffcc.applications.sorm.Message m = ((MessagelistAdapter) adapter).get_message_item(position);
        return (m != null) && MainActivity.selected_messages.contains(m.id);
    }

    /** Message rows can be selected, the paging rows can not. */
    private boolean is_message_row(int position)
    {
        if ((position < 0) || (position >= adapter.getItemCount()))
        {
            return false;
        }
        final int type = adapter.getItemViewType(position);
        return (type != Message_model.PAGING_OLDER) && (type != Message_model.PAGING_NEWER);
    }

    @Override
    public void getItemOffsets(Rect out, View view, RecyclerView parent, RecyclerView.State state)
    {
        out.set(0, 0, 0, 0);
        try
        {
            if (mode_active() && is_message_row(parent.getChildAdapterPosition(view)))
            {
                out.left = gutter;
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    public void onDraw(Canvas canvas, RecyclerView parent, RecyclerView.State state)
    {
        try
        {
            if (!mode_active())
            {
                return;
            }
            for (int i = 0; i < parent.getChildCount(); i++)
            {
                final View child = parent.getChildAt(i);
                final int position = parent.getChildAdapterPosition(child);
                if (!is_message_row(position))
                {
                    continue;
                }
                final boolean selected = row_selected(position);
                final int top = child.getTop();
                final int bottom = child.getBottom();
                if (selected)
                {
                    // the row itself is tinted, this paints the gutter left of it
                    canvas.drawRect(0, top, child.getLeft(), bottom, tint);
                }
                final Drawable mark = selected ? mark_on : mark_off;
                final int left = (gutter - mark_size) / 2;
                final int mark_top = top + ((bottom - top) - mark_size) / 2;
                mark.setBounds(left, mark_top, left + mark_size, mark_top + mark_size);
                mark.draw(canvas);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }
}
